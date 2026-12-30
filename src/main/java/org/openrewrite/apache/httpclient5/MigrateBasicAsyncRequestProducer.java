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
import org.openrewrite.ExecutionContext;
import org.openrewrite.Preconditions;
import org.openrewrite.Recipe;
import org.openrewrite.TreeVisitor;
import org.openrewrite.java.JavaParser;
import org.openrewrite.java.JavaTemplate;
import org.openrewrite.java.JavaVisitor;
import org.openrewrite.java.MethodMatcher;
import org.openrewrite.java.search.UsesType;
import org.openrewrite.java.tree.*;

import java.util.*;

import static java.util.Objects.requireNonNull;

@EqualsAndHashCode(callSuper = false)
@Value
public class MigrateBasicAsyncRequestProducer extends Recipe {

    private static final String FQN_PRODUCER = "org.apache.http.nio.protocol.BasicAsyncRequestProducer";
    private static final String FQN_HTTP_HOST = "org.apache.http.HttpHost";
    private static final String FQN_ASYNC_REQUEST_BUILDER = "org.apache.hc.core5.http.nio.support.AsyncRequestBuilder";
    private static final String FQN_ASYNC_REQUEST_PRODUCER = "org.apache.hc.core5.http.nio.AsyncRequestProducer";
    private static final String FQN_ASYNC_ENTITY_PRODUCERS = "org.apache.hc.core5.http.nio.entity.AsyncEntityProducers";

    private static final String FQN_N_STRING_ENTITY = "org.apache.http.nio.entity.NStringEntity";
    private static final String FQN_N_BYTE_ARRAY_ENTITY = "org.apache.http.nio.entity.NByteArrayEntity";
    private static final String FQN_N_FILE_ENTITY = "org.apache.http.nio.entity.NFileEntity";

    private static final MethodMatcher NEW_PRODUCER = new MethodMatcher(FQN_PRODUCER + " <constructor>(org.apache.http.HttpHost, org.apache.http.HttpRequest)");
    private static final MethodMatcher HTTP_HOST_CREATE = new MethodMatcher(FQN_HTTP_HOST + " create(String)");
    private static final MethodMatcher SET_ENTITY = new MethodMatcher("org.apache.http.HttpEntityEnclosingRequest setEntity(org.apache.http.HttpEntity)", true);

    // 4.x defaults to ISO-8859-1 for text, and to no content type for bytes and files
    private static final Map<MethodMatcher, String> PRODUCER_BY_ENTITY = new LinkedHashMap<MethodMatcher, String>() {{
        put(new MethodMatcher(FQN_N_STRING_ENTITY + " <constructor>(String)"), "#{any(java.lang.String)}, StandardCharsets.ISO_8859_1");
        put(new MethodMatcher(FQN_N_STRING_ENTITY + " <constructor>(String, String)"), "#{any(java.lang.String)}, Charset.forName(#{any(java.lang.String)})");
        put(new MethodMatcher(FQN_N_STRING_ENTITY + " <constructor>(String, java.nio.charset.Charset)"), "#{any(java.lang.String)}, #{any(java.nio.charset.Charset)}");
        put(new MethodMatcher(FQN_N_STRING_ENTITY + " <constructor>(String, org.apache.http.entity.ContentType)"), "#{any()}, #{any()}");
        put(new MethodMatcher(FQN_N_BYTE_ARRAY_ENTITY + " <constructor>(byte[])"), "#{any(byte[])}, null");
        put(new MethodMatcher(FQN_N_BYTE_ARRAY_ENTITY + " <constructor>(byte[], org.apache.http.entity.ContentType)"), "#{any()}, #{any()}");
        put(new MethodMatcher(FQN_N_FILE_ENTITY + " <constructor>(java.io.File)"), "#{any(java.io.File)}, null");
        put(new MethodMatcher(FQN_N_FILE_ENTITY + " <constructor>(java.io.File, org.apache.http.entity.ContentType)"), "#{any()}, #{any()}");
    }};

    private static final Map<String, String> VERB_BY_HTTP_METHOD = new HashMap<String, String>() {{
        put("org.apache.http.client.methods.HttpGet", "get");
        put("org.apache.http.client.methods.HttpPost", "post");
        put("org.apache.http.client.methods.HttpPut", "put");
        put("org.apache.http.client.methods.HttpDelete", "delete");
    }};

    String displayName = "Migrate `BasicAsyncRequestProducer` to `AsyncRequestBuilder`";

    String description = "Rewrites `new BasicAsyncRequestProducer(HttpHost.create(uri), new HttpMethod(path).setEntity(new N*Entity(...)))` " +
            "to `AsyncRequestBuilder.<verb>(uri).setEntity(AsyncEntityProducers.create(...)).build()`. " +
            "Sites that do not match this specific shape are left alone for later migration steps.";

    @Override
    public TreeVisitor<?, ExecutionContext> getVisitor() {
        return Preconditions.check(
                Preconditions.and(
                        new UsesType<>(FQN_PRODUCER, false),
                        Preconditions.or(
                                new UsesType<>(FQN_N_STRING_ENTITY, false),
                                new UsesType<>(FQN_N_BYTE_ARRAY_ENTITY, false),
                                new UsesType<>(FQN_N_FILE_ENTITY, false))),
                new JavaVisitor<ExecutionContext>() {

                    @Override
                    public J visitNewClass(J.NewClass newClass, ExecutionContext ctx) {
                        J.NewClass nc = (J.NewClass) super.visitNewClass(newClass, ctx);
                        if (!isMigratable(nc)) {
                            return nc;
                        }
                        Expression uri = ((J.MethodInvocation) nc.getArguments().get(0)).getArguments().get(0);
                        J.MethodInvocation setEntity = (J.MethodInvocation) nc.getArguments().get(1);
                        J.NewClass request = (J.NewClass) requireNonNull(setEntity.getSelect());
                        J.NewClass entity = (J.NewClass) setEntity.getArguments().get(0);

                        maybeRemoveImport(FQN_PRODUCER);
                        maybeRemoveImport(FQN_HTTP_HOST);
                        maybeRemoveImport(TypeUtils.asFullyQualified(request.getType()));
                        maybeRemoveImport(FQN_N_STRING_ENTITY);
                        maybeRemoveImport(FQN_N_BYTE_ARRAY_ENTITY);
                        maybeRemoveImport(FQN_N_FILE_ENTITY);
                        maybeAddImport(FQN_ASYNC_REQUEST_BUILDER);
                        maybeAddImport(FQN_ASYNC_ENTITY_PRODUCERS);
                        maybeAddImport("java.nio.charset.Charset");
                        maybeAddImport("java.nio.charset.StandardCharsets");

                        List<Expression> templateArgs = new ArrayList<>();
                        templateArgs.add(uri);
                        templateArgs.add(request.getArguments().get(0));
                        templateArgs.addAll(entity.getArguments());
                        return JavaTemplate.builder("AsyncRequestBuilder." + verbFor(request) +
                                        "(#{any(java.lang.String)} + #{any(java.lang.String)})" +
                                        ".setEntity(AsyncEntityProducers.create(" + entityProducerArguments(entity) + ")).build()")
                                .javaParser(JavaParser.fromJavaVersion().classpathFromResources(ctx, "httpclient5", "httpcore5"))
                                .imports(FQN_ASYNC_REQUEST_BUILDER, FQN_ASYNC_ENTITY_PRODUCERS,
                                        "java.nio.charset.Charset", "java.nio.charset.StandardCharsets")
                                .build()
                                .apply(getCursor(), nc.getCoordinates().replace(), templateArgs.toArray());
                    }

                    @Override
                    public J visitVariableDeclarations(J.VariableDeclarations multiVariable, ExecutionContext ctx) {
                        J.VariableDeclarations vd = (J.VariableDeclarations) super.visitVariableDeclarations(multiVariable, ctx);
                        J.VariableDeclarations.NamedVariable v = vd.getVariables().get(0);
                        if (vd.getVariables().size() != 1 || vd.getTypeExpression() == null || v.getVariableType() == null ||
                            !TypeUtils.isOfClassType(vd.getType(), FQN_PRODUCER) ||
                            !(multiVariable.getVariables().get(0).getInitializer() instanceof J.NewClass) ||
                            !(v.getInitializer() instanceof J.MethodInvocation)) {
                            return vd;
                        }
                        JavaType type = JavaType.ShallowClass.build(FQN_ASYNC_REQUEST_PRODUCER);
                        doAfterVisit(new RetypeVariable(v.getVariableType(), type));
                        if (vd.getTypeExpression().getMarkers().findFirst(JavaVarKeyword.class).isPresent()) {
                            return vd.withTypeExpression(vd.getTypeExpression().withType(type));
                        }
                        maybeAddImport(FQN_ASYNC_REQUEST_PRODUCER);
                        return vd.withTypeExpression(TypeTree.<J.Identifier>build("AsyncRequestProducer")
                                .withType(type)
                                .withPrefix(vd.getTypeExpression().getPrefix()));
                    }
                });
    }

    static boolean isMigratable(J.NewClass producer) {
        if (!NEW_PRODUCER.matches(producer) || !HTTP_HOST_CREATE.matches(producer.getArguments().get(0)) ||
            !SET_ENTITY.matches(producer.getArguments().get(1))) {
            return false;
        }
        J.MethodInvocation hostCreate = (J.MethodInvocation) producer.getArguments().get(0);
        J.MethodInvocation setEntity = (J.MethodInvocation) producer.getArguments().get(1);
        if (!isStringLiteral(hostCreate.getArguments().get(0)) || !(setEntity.getSelect() instanceof J.NewClass)) {
            return false;
        }
        J.NewClass request = (J.NewClass) setEntity.getSelect();
        return verbFor(request) != null &&
               request.getArguments().size() == 1 && isStringLiteral(request.getArguments().get(0)) &&
               entityProducerArguments(setEntity.getArguments().get(0)) != null;
    }

    private static @Nullable String verbFor(J.NewClass request) {
        JavaType.FullyQualified fq = TypeUtils.asFullyQualified(request.getType());
        return fq == null ? null : VERB_BY_HTTP_METHOD.get(fq.getFullyQualifiedName());
    }

    private static @Nullable String entityProducerArguments(Expression entity) {
        for (Map.Entry<MethodMatcher, String> entry : PRODUCER_BY_ENTITY.entrySet()) {
            if (entry.getKey().matches(entity)) {
                return entry.getValue();
            }
        }
        return null;
    }

    private static boolean isStringLiteral(Expression expr) {
        return expr instanceof J.Literal && ((J.Literal) expr).getValue() instanceof String;
    }
}
