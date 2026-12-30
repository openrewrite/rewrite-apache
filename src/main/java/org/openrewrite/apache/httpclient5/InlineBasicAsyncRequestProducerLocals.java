/*
 * Copyright 2026 the original author or authors.
 * <p>
 * Licensed under the Moderne Source Available License (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 * <p>
 * https://docs.moderne.io/licensing/moderne-source-available-license
 * <p>
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */
package org.openrewrite.apache.httpclient5;

import lombok.EqualsAndHashCode;
import lombok.Value;
import org.jspecify.annotations.Nullable;
import org.openrewrite.Cursor;
import org.openrewrite.ExecutionContext;
import org.openrewrite.Preconditions;
import org.openrewrite.Recipe;
import org.openrewrite.TreeVisitor;
import org.openrewrite.internal.ListUtils;
import org.openrewrite.java.JavaVisitor;
import org.openrewrite.java.MethodMatcher;
import org.openrewrite.java.search.UsesType;
import org.openrewrite.java.tree.*;

import java.util.*;
import java.util.concurrent.atomic.AtomicBoolean;

@EqualsAndHashCode(callSuper = false)
@Value
public class InlineBasicAsyncRequestProducerLocals extends Recipe {

    private static final String FQN_PRODUCER = "org.apache.http.nio.protocol.BasicAsyncRequestProducer";
    private static final MethodMatcher NEW_PRODUCER = new MethodMatcher(FQN_PRODUCER + " <constructor>(..)");
    private static final MethodMatcher SET_ENTITY = new MethodMatcher("org.apache.http.HttpEntityEnclosingRequest setEntity(org.apache.http.HttpEntity)", true);

    private static final Set<String> INLINABLE_TYPES = new HashSet<>(Arrays.asList(
            "org.apache.http.nio.entity.NStringEntity",
            "org.apache.http.nio.entity.NByteArrayEntity",
            "org.apache.http.nio.entity.NFileEntity",
            "org.apache.http.client.methods.HttpGet",
            "org.apache.http.client.methods.HttpPost",
            "org.apache.http.client.methods.HttpPut",
            "org.apache.http.client.methods.HttpDelete"));

    String displayName = "Inline hoisted locals used by `new BasicAsyncRequestProducer(...)`";

    String description = "Normalizes hoisted entity and request locals into the inline " +
            "`new BasicAsyncRequestProducer(HttpHost.create(uri), new HttpMethod(path).setEntity(new N*Entity(...)))` " +
            "form so that `MigrateBasicAsyncRequestProducer` can rewrite the call site.";

    @Override
    public TreeVisitor<?, ExecutionContext> getVisitor() {
        return Preconditions.check(new UsesType<>(FQN_PRODUCER, false), new JavaVisitor<ExecutionContext>() {

            @Override
            public J visitMethodDeclaration(J.MethodDeclaration method, ExecutionContext ctx) {
                J.MethodDeclaration md = (J.MethodDeclaration) super.visitMethodDeclaration(method, ctx);
                if (md.getBody() == null || !methodContainsProducer(md)) {
                    return md;
                }
                // `findCandidate` returning null is the real exit condition, reached once every inlinable
                // local is consumed. The counter is only a termination backstop: each pass deletes at least
                // its declaration statement and never adds one, so passes cannot exceed the initial statement count.
                int maxPasses = md.getBody().getStatements().size();
                for (int guard = 0; guard < maxPasses; guard++) {
                    Candidate candidate = findCandidate(md);
                    if (candidate == null) {
                        break;
                    }
                    md = md.withBody(rewriteBlock(md.getBody(), candidate));
                }
                return md;
            }

            private boolean methodContainsProducer(J.MethodDeclaration md) {
                return new JavaVisitor<AtomicBoolean>() {
                    @Override
                    public J visitNewClass(J.NewClass newClass, AtomicBoolean found) {
                        if (TypeUtils.isOfClassType(newClass.getType(), FQN_PRODUCER)) {
                            found.set(true);
                        } else if (newClass.getClazz() != null) {
                            JavaType.FullyQualified fq = TypeUtils.asFullyQualified(newClass.getClazz().getType());
                            if (fq != null && FQN_PRODUCER.equals(fq.getFullyQualifiedName())) {
                                found.set(true);
                            }
                        }
                        return super.visitNewClass(newClass, found);
                    }
                }.reduce(md, new AtomicBoolean()).get();
            }

            private @Nullable Candidate findCandidate(J.MethodDeclaration md) {
                List<Statement> statements = md.getBody().getStatements();
                for (int i = 0; i < statements.size(); i++) {
                    Statement stmt = statements.get(i);
                    if (!(stmt instanceof J.VariableDeclarations)) {
                        continue;
                    }
                    J.VariableDeclarations vd = (J.VariableDeclarations) stmt;
                    if (vd.getVariables().size() != 1) {
                        continue;
                    }
                    J.VariableDeclarations.NamedVariable nv = vd.getVariables().get(0);
                    if (!(nv.getInitializer() instanceof J.NewClass)) {
                        continue;
                    }
                    JavaType.FullyQualified fq = TypeUtils.asFullyQualified(nv.getType());
                    if (fq == null || !INLINABLE_TYPES.contains(fq.getFullyQualifiedName()) || nv.getVariableType() == null) {
                        continue;
                    }
                    J.MethodInvocation setEntityStmt = findSetEntityOn(statements, i, nv.getVariableType());
                    Expression replacement = setEntityStmt == null ? nv.getInitializer() :
                            setEntityStmt.withSelect(nv.getInitializer().withPrefix(Space.EMPTY));
                    Candidate candidate = new Candidate(nv.getVariableType(), replacement, stmt, setEntityStmt);
                    List<Cursor> references = findReferences(md, candidate);
                    if (references.size() == 1 && isInlinable(references.get(0), candidate)) {
                        return candidate;
                    }
                }
                return null;
            }

            private List<Cursor> findReferences(J.MethodDeclaration md, Candidate c) {
                List<Cursor> references = new ArrayList<>();
                for (Statement statement : md.getBody().getStatements()) {
                    if (statement == c.declStmt || statement == c.setEntityStmt) {
                        continue;
                    }
                    new JavaVisitor<List<Cursor>>() {
                        @Override
                        public J visitIdentifier(J.Identifier identifier, List<Cursor> found) {
                            if (c.variable.equals(identifier.getFieldType())) {
                                found.add(getCursor());
                            }
                            return identifier;
                        }
                    }.visit(statement, references);
                }
                return references;
            }

            private boolean isInlinable(Cursor reference, Candidate c) {
                // A lambda, loop or nested class can evaluate the inlined expression later, or more than once
                if (reference.getPath(t -> t instanceof J.Lambda || t instanceof Loop || t instanceof J.MethodDeclaration).hasNext()) {
                    return false;
                }
                J parent = reference.getParentTreeCursor().getValue();
                if (parent instanceof J.NewClass && NEW_PRODUCER.matches((J.NewClass) parent)) {
                    J.NewClass producer = (J.NewClass) parent;
                    // `setEntity` returns void, so the code only compiles once `MigrateBasicAsyncRequestProducer` has replaced it
                    return c.setEntityStmt == null || MigrateBasicAsyncRequestProducer.isMigratable(producer.withArguments(
                            ListUtils.map(producer.getArguments(), arg -> arg == reference.getValue() ? c.replacement : arg)));
                }
                return c.setEntityStmt == null &&
                       parent instanceof J.MethodInvocation && SET_ENTITY.matches((J.MethodInvocation) parent) &&
                       ((J.MethodInvocation) parent).getSelect() != reference.getValue();
            }

            private J.@Nullable MethodInvocation findSetEntityOn(List<Statement> statements, int declIndex, JavaType.Variable variable) {
                if (declIndex + 1 >= statements.size() || !(statements.get(declIndex + 1) instanceof J.MethodInvocation)) {
                    return null;
                }
                J.MethodInvocation mi = (J.MethodInvocation) statements.get(declIndex + 1);
                return SET_ENTITY.matches(mi) && mi.getSelect() instanceof J.Identifier &&
                       variable.equals(((J.Identifier) mi.getSelect()).getFieldType()) ? mi : null;
            }

            private J.Block rewriteBlock(J.Block body, Candidate c) {
                return body.withStatements(ListUtils.map(body.getStatements(), s -> {
                    if (s == c.declStmt || s == c.setEntityStmt) {
                        return null;
                    }
                    return (Statement) new JavaVisitor<Integer>() {
                        @Override
                        public J visitIdentifier(J.Identifier identifier, Integer p) {
                            return c.variable.equals(identifier.getFieldType()) ?
                                    c.replacement.withPrefix(identifier.getPrefix()) : identifier;
                        }
                    }.visit(s, 0);
                }));
            }
        });
    }

    @Value
    private static class Candidate {
        JavaType.Variable variable;
        Expression replacement;
        Statement declStmt;
        J.@Nullable MethodInvocation setEntityStmt;
    }
}
