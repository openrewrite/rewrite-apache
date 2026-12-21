/*
 * Copyright 2024 the original author or authors.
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
package org.openrewrite.apache.cassandra;

import lombok.EqualsAndHashCode;
import lombok.Value;
import org.openrewrite.ExecutionContext;
import org.openrewrite.Preconditions;
import org.openrewrite.Recipe;
import org.openrewrite.TreeVisitor;
import org.openrewrite.internal.ListUtils;
import org.openrewrite.java.JavaIsoVisitor;
import org.openrewrite.java.search.UsesType;
import org.openrewrite.java.tree.J;
import org.openrewrite.java.tree.JavaType;
import org.openrewrite.java.tree.NameTree;
import org.openrewrite.java.tree.TypeTree;
import org.openrewrite.java.tree.TypeUtils;

import java.util.ArrayList;
import java.util.List;

@EqualsAndHashCode(callSuper = false)
@Value
public class ReorderCodecNotFoundCatch extends Recipe {

    private static final String CODEC_NOT_FOUND = "com.datastax.oss.driver.api.core.type.codec.CodecNotFoundException";
    private static final String DRIVER_EXCEPTION = "com.datastax.oss.driver.api.core.DriverException";

    String displayName = "Catch `CodecNotFoundException` before `DriverException`";

    String description = "Since driver 4.15.0 `CodecNotFoundException` extends `DriverException` instead of `RuntimeException`. " +
            "A `catch (DriverException e)` placed before a `catch (CodecNotFoundException e)` no longer compiles because " +
            "the second clause is unreachable, so the `CodecNotFoundException` clause is moved ahead of the `DriverException` one. " +
            "A `catch (DriverException | CodecNotFoundException e)` no longer compiles either, as its alternatives are now " +
            "related by subclassing, so the redundant `CodecNotFoundException` alternative is removed.";

    @Override
    public TreeVisitor<?, ExecutionContext> getVisitor() {
        return Preconditions.check(new UsesType<>(CODEC_NOT_FOUND, false), new JavaIsoVisitor<ExecutionContext>() {
            @Override
            public J.Try.Catch visitCatch(J.Try.Catch tryCatch, ExecutionContext ctx) {
                J.Try.Catch c = super.visitCatch(tryCatch, ctx);
                J.VariableDeclarations parameter = c.getParameter().getTree();
                if (!(parameter.getTypeExpression() instanceof J.MultiCatch)) {
                    return c;
                }
                J.MultiCatch multiCatch = (J.MultiCatch) parameter.getTypeExpression();
                List<NameTree> alternatives = multiCatch.getAlternatives();
                if (alternatives.stream().noneMatch(alternative -> TypeUtils.isOfClassType(alternative.getType(), DRIVER_EXCEPTION))) {
                    return c;
                }
                List<NameTree> kept = ListUtils.map(alternatives, alternative ->
                        TypeUtils.isOfClassType(alternative.getType(), CODEC_NOT_FOUND) ? null : alternative);
                if (kept.size() == alternatives.size()) {
                    return c;
                }
                maybeRemoveImport(CODEC_NOT_FOUND);
                if (kept.size() > 1) {
                    return c.withParameter(c.getParameter().withTree(parameter.withTypeExpression(multiCatch.withAlternatives(
                            ListUtils.mapFirst(kept, first -> first.withPrefix(alternatives.get(0).getPrefix()))))));
                }
                return retype(c, ((TypeTree) kept.get(0)).withPrefix(multiCatch.getPrefix()));
            }

            private J.Try.Catch retype(J.Try.Catch c, TypeTree typeExpression) {
                J.VariableDeclarations parameter = c.getParameter().getTree();
                JavaType type = typeExpression.getType();
                JavaType.Variable oldVariableType = parameter.getVariables().get(0).getVariableType();
                if (oldVariableType == null) {
                    return c.withParameter(c.getParameter().withTree(parameter.withTypeExpression(typeExpression)));
                }
                JavaType.Variable newVariableType = oldVariableType.withType(type);
                J.VariableDeclarations retyped = parameter.withTypeExpression(typeExpression)
                        .withVariables(ListUtils.mapFirst(parameter.getVariables(), v -> v
                                .withName(v.getName().withType(type).withFieldType(newVariableType))
                                .withVariableType(newVariableType)));
                J.Block body = (J.Block) new JavaIsoVisitor<Integer>() {
                    @Override
                    public J.Identifier visitIdentifier(J.Identifier identifier, Integer p) {
                        return oldVariableType.equals(identifier.getFieldType()) ?
                                identifier.withType(type).withFieldType(newVariableType) : identifier;
                    }
                }.visitNonNull(c.getBody(), 0);
                return c.withParameter(c.getParameter().withTree(retyped)).withBody(body);
            }

            @Override
            public J.Try visitTry(J.Try tryable, ExecutionContext ctx) {
                J.Try t = super.visitTry(tryable, ctx);
                List<J.Try.Catch> catches = t.getCatches();
                int driver = indexOfCatch(catches, DRIVER_EXCEPTION);
                int codec = indexOfCatch(catches, CODEC_NOT_FOUND);
                if (driver < 0 || codec <= driver) {
                    return t;
                }
                List<J.Try.Catch> reordered = new ArrayList<>(catches);
                reordered.remove(codec);
                reordered.add(driver, catches.get(codec).withPrefix(catches.get(driver).getPrefix()));
                reordered.set(driver + 1, catches.get(driver).withPrefix(catches.get(codec).getPrefix()));
                return t.withCatches(reordered);
            }

            private int indexOfCatch(List<J.Try.Catch> catches, String fqn) {
                for (int i = 0; i < catches.size(); i++) {
                    if (isCatchOf(catches.get(i), fqn)) {
                        return i;
                    }
                }
                return -1;
            }

            private boolean isCatchOf(J.Try.Catch c, String fqn) {
                JavaType type = c.getParameter().getTree().getType();
                if (type instanceof JavaType.MultiCatch) {
                    return ((JavaType.MultiCatch) type).getThrowableTypes().stream()
                            .anyMatch(alternative -> TypeUtils.isOfClassType(alternative, fqn));
                }
                return TypeUtils.isOfClassType(type, fqn);
            }
        });
    }
}
