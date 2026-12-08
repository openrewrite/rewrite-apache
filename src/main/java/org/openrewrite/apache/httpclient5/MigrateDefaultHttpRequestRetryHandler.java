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

import lombok.Getter;
import org.jspecify.annotations.Nullable;
import org.openrewrite.ExecutionContext;
import org.openrewrite.Preconditions;
import org.openrewrite.Recipe;
import org.openrewrite.Tree;
import org.openrewrite.TreeVisitor;
import org.openrewrite.java.JavaParser;
import org.openrewrite.java.JavaTemplate;
import org.openrewrite.java.JavaVisitor;
import org.openrewrite.java.MethodMatcher;
import org.openrewrite.java.search.UsesType;
import org.openrewrite.java.tree.Expression;
import org.openrewrite.java.tree.J;
import org.openrewrite.java.tree.JavaType;
import org.openrewrite.java.tree.Space;
import org.openrewrite.java.tree.TypeUtils;
import org.openrewrite.marker.Markers;

public class MigrateDefaultHttpRequestRetryHandler extends Recipe {

    // The class mapping moves these to `org.apache.hc.client5.http.impl.classic`, where HttpClient 5 has no such classes
    private static final String RETRY_HANDLERS = "org.apache.hc.client5.http.impl.classic.*HttpRequestRetryHandler";
    private static final String DEFAULT_HANDLER = "org.apache.hc.client5.http.impl.classic.DefaultHttpRequestRetryHandler";
    private static final String STANDARD_HANDLER = "org.apache.hc.client5.http.impl.classic.StandardHttpRequestRetryHandler";
    private static final String STRATEGY = "org.apache.hc.client5.http.impl.DefaultHttpRequestRetryStrategy";
    private static final String TIME_VALUE = "org.apache.hc.core5.util.TimeValue";

    // HttpClient 4 retries three times by default
    private static final int DEFAULT_RETRY_COUNT = 3;

    private static final MethodMatcher NO_ARGS = new MethodMatcher(RETRY_HANDLERS + " <constructor>()");
    private static final MethodMatcher WITH_COUNT = new MethodMatcher(RETRY_HANDLERS + " <constructor>(int, boolean)");

    @Getter
    final String displayName = "Migrate `DefaultHttpRequestRetryHandler` to `DefaultHttpRequestRetryStrategy`";

    @Getter
    final String description = "HttpClient 5 replaces `DefaultHttpRequestRetryHandler` and `StandardHttpRequestRetryHandler` " +
            "with `DefaultHttpRequestRetryStrategy`, whose no-argument constructor retries once instead of three times. " +
            "This recipe keeps the retry count of HttpClient 4 and the one second interval of HttpClient 5, which also " +
            "applies to the 429 and 503 responses that HttpClient 5 retries. " +
            "HttpClient 5 has no counterpart of `requestSentRetryEnabled`, so that argument is dropped. " +
            "Anonymous subclasses that override `retryRequest` keep their body for the compiler to point out.";

    private static boolean isHandlerInstance(JavaType.@Nullable Variable field) {
        // A statically imported `StandardHttpRequestRetryHandler.INSTANCE` is owned by the importing type
        return field != null && "INSTANCE".equals(field.getName()) &&
               (TypeUtils.isOfClassType(field.getOwner(), DEFAULT_HANDLER) || TypeUtils.isOfClassType(field.getOwner(), STANDARD_HANDLER));
    }

    private static J.Literal defaultRetryCount() {
        return new J.Literal(Tree.randomId(), Space.EMPTY, Markers.EMPTY, DEFAULT_RETRY_COUNT,
                String.valueOf(DEFAULT_RETRY_COUNT), null, JavaType.Primitive.Int);
    }

    @Override
    public TreeVisitor<?, ExecutionContext> getVisitor() {
        return Preconditions.check(
                new UsesType<>(RETRY_HANDLERS, false),
                new JavaVisitor<ExecutionContext>() {
                    @Override
                    public J visitNewClass(J.NewClass newClass, ExecutionContext ctx) {
                        J j = super.visitNewClass(newClass, ctx);
                        if (!(j instanceof J.NewClass) || ((J.NewClass) j).getBody() != null) {
                            return j;
                        }
                        J.NewClass nc = (J.NewClass) j;
                        if (NO_ARGS.matches(nc)) {
                            return newStrategy(defaultRetryCount(), ctx);
                        }
                        if (WITH_COUNT.matches(nc)) {
                            return newStrategy(nc.getArguments().get(0), ctx);
                        }
                        return nc;
                    }

                    @Override
                    public J visitFieldAccess(J.FieldAccess fieldAccess, ExecutionContext ctx) {
                        if (isHandlerInstance(fieldAccess.getName().getFieldType())) {
                            return newStrategy(defaultRetryCount(), ctx);
                        }
                        return super.visitFieldAccess(fieldAccess, ctx);
                    }

                    @Override
                    public J visitIdentifier(J.Identifier identifier, ExecutionContext ctx) {
                        if (isHandlerInstance(identifier.getFieldType())) {
                            return newStrategy(defaultRetryCount(), ctx);
                        }
                        return super.visitIdentifier(identifier, ctx);
                    }

                    private J newStrategy(Expression retryCount, ExecutionContext ctx) {
                        updateImports();
                        return JavaTemplate.builder("new DefaultHttpRequestRetryStrategy(#{any(int)}, TimeValue.ofSeconds(1L))")
                                .javaParser(JavaParser.fromJavaVersion().classpathFromResources(ctx, "httpclient5", "httpcore5"))
                                .imports(STRATEGY, TIME_VALUE)
                                .build()
                                .apply(getCursor(), ((Expression) getCursor().getValue()).getCoordinates().replace(), retryCount);
                    }

                    private void updateImports() {
                        maybeRemoveImport(DEFAULT_HANDLER);
                        maybeRemoveImport(STANDARD_HANDLER);
                        maybeAddImport(STRATEGY);
                        maybeAddImport(TIME_VALUE);
                    }
                });
    }
}
