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
package org.openrewrite.apache.poi;

import lombok.Getter;
import org.jspecify.annotations.Nullable;
import org.openrewrite.ExecutionContext;
import org.openrewrite.Preconditions;
import org.openrewrite.Recipe;
import org.openrewrite.TreeVisitor;
import org.openrewrite.internal.ListUtils;
import org.openrewrite.java.JavaIsoVisitor;
import org.openrewrite.java.JavaParser;
import org.openrewrite.java.JavaTemplate;
import org.openrewrite.java.MethodMatcher;
import org.openrewrite.java.search.UsesMethod;
import org.openrewrite.java.tree.Expression;
import org.openrewrite.java.tree.J;

import java.util.Arrays;

public class ReplaceSetBoldweightWithSetBold extends Recipe {
    @Getter
    final String displayName = "Replace `Font.setBoldweight(short)` with `Font.setBold(boolean)`";

    @Getter
    final String description = "Replace `Font.setBoldweight(short)` or equivalent with `Font.setBold(boolean)`.";

    private static final MethodMatcher SET_BOLDWEIGHT = new MethodMatcher("org.apache.poi.ss.usermodel.Font setBoldweight(short)");

    @Override
    public TreeVisitor<?, ExecutionContext> getVisitor() {

        return Preconditions.check(new UsesMethod<>(SET_BOLDWEIGHT), new JavaIsoVisitor<ExecutionContext>() {
            @Override
            public J.MethodInvocation visitMethodInvocation(J.MethodInvocation method, ExecutionContext ctx) {
                J.MethodInvocation m = super.visitMethodInvocation(method, ctx);
                if(!SET_BOLDWEIGHT.matches(m) || m.getSelect() == null) {
                    return m;
                }
                Expression weight = unwrap(m.getArguments().get(0));
                Boolean bold = isBold(weight);
                if (bold != null) {
                    return setBold(m, bold.toString(), ctx);
                }
                if (weight instanceof J.Ternary) {
                    J.Ternary ternary = (J.Ternary) weight;
                    Boolean whenTrue = isBold(unwrap(ternary.getTruePart()));
                    Boolean whenFalse = isBold(unwrap(ternary.getFalsePart()));
                    if (whenTrue != null && whenFalse != null && !whenTrue.equals(whenFalse)) {
                        return setBold(m, (whenTrue ? "" : "!") + "#{any(boolean)}", ctx, ternary.getCondition());
                    }
                }
                return m;
            }

            private J.MethodInvocation setBold(J.MethodInvocation m, String bold, ExecutionContext ctx, Expression... condition) {
                return JavaTemplate.builder("#{any(org.apache.poi.ss.usermodel.Font)}.setBold(" + bold + ")")
                        .javaParser(JavaParser.fromJavaVersion().classpathFromResources(ctx, "poi"))
                        .build()
                        .apply(getCursor(), m.getCoordinates().replace(), ListUtils.concat(m.getSelect(), Arrays.asList(condition)).toArray());
            }

            private Expression unwrap(Expression expression) {
                Expression unwrapped = expression.unwrap();
                return unwrapped instanceof J.TypeCast ? unwrap(((J.TypeCast) unwrapped).getExpression()) : unwrapped;
            }

            private @Nullable Boolean isBold(Expression weight) {
                String name = weight instanceof J.Identifier ? ((J.Identifier) weight).getSimpleName() :
                        weight instanceof J.FieldAccess ? ((J.FieldAccess) weight).getSimpleName() : null;
                if (J.Literal.isLiteralValue(weight, 700) || "BOLDWEIGHT_BOLD".equals(name)) {
                    return true;
                }
                return J.Literal.isLiteralValue(weight, 400) || "BOLDWEIGHT_NORMAL".equals(name) ? false : null;
            }
        });
    }
}
