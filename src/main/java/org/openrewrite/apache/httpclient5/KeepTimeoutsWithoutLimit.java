/*
 * Copyright 2027 the original author or authors.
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
import org.openrewrite.Cursor;
import org.openrewrite.ExecutionContext;
import org.openrewrite.Preconditions;
import org.openrewrite.Recipe;
import org.openrewrite.TreeVisitor;
import org.openrewrite.internal.ListUtils;
import org.openrewrite.java.JavaIsoVisitor;
import org.openrewrite.java.JavaTemplate;
import org.openrewrite.java.MethodMatcher;
import org.openrewrite.java.search.UsesMethod;
import org.openrewrite.java.tree.Expression;
import org.openrewrite.java.tree.J;

@EqualsAndHashCode(callSuper = false)
@Value
public class KeepTimeoutsWithoutLimit extends Recipe {

    private static final String BUILDER = "org.apache.hc.client5.http.config.RequestConfig.Builder";
    private static final MethodMatcher CONNECTION_REQUEST = new MethodMatcher(BUILDER + " setConnectionRequestTimeout(int)");
    private static final MethodMatcher CONNECT = new MethodMatcher(BUILDER + " setConnectTimeout(int)");
    private static final MethodMatcher RESPONSE = new MethodMatcher(BUILDER + " setResponseTimeout(int)");

    String displayName = "Keep `RequestConfig` timeouts that set no limit";

    String description = "HttpClient 4 waits without a limit for a timeout of `0` or less. HttpClient 5 throws an exception for a " +
                         "negative timeout, and for a connection request timeout of `0` it fails as soon as no connection is free. " +
                         "This recipe writes a negative connect or response timeout as `0`, and a connection request timeout of `0` " +
                         "or less as `Integer.MAX_VALUE`. Only literal values are changed.";

    @Override
    public TreeVisitor<?, ExecutionContext> getVisitor() {
        return Preconditions.check(
                Preconditions.or(new UsesMethod<>(CONNECTION_REQUEST), new UsesMethod<>(CONNECT), new UsesMethod<>(RESPONSE)),
                new JavaIsoVisitor<ExecutionContext>() {
                    @Override
                    public J.MethodInvocation visitMethodInvocation(J.MethodInvocation method, ExecutionContext ctx) {
                        J.MethodInvocation m = super.visitMethodInvocation(method, ctx);
                        if (CONNECTION_REQUEST.matches(m)) {
                            return withTimeout(m, isNegative(m.getArguments().get(0)) ||
                                                  J.Literal.isLiteralValue(m.getArguments().get(0), 0), "Integer.MAX_VALUE");
                        }
                        if (CONNECT.matches(m) || RESPONSE.matches(m)) {
                            return withTimeout(m, isNegative(m.getArguments().get(0)), "0");
                        }
                        return m;
                    }

                    private J.MethodInvocation withTimeout(J.MethodInvocation m, boolean change, String timeout) {
                        return !change ? m : m.withArguments(ListUtils.mapFirst(m.getArguments(), argument ->
                                JavaTemplate.apply(timeout, new Cursor(getCursor(), argument), argument.getCoordinates().replace())));
                    }

                    private boolean isNegative(Expression argument) {
                        if (argument instanceof J.Unary) {
                            J.Unary unary = (J.Unary) argument;
                            return unary.getOperator() == J.Unary.Type.Negative && unary.getExpression() instanceof J.Literal &&
                                   !J.Literal.isLiteralValue(unary.getExpression(), 0);
                        }
                        return argument instanceof J.Literal && ((J.Literal) argument).getValue() instanceof Integer &&
                               (Integer) ((J.Literal) argument).getValue() < 0;
                    }
                });
    }
}
