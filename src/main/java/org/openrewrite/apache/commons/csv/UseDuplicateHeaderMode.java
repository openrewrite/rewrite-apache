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
package org.openrewrite.apache.commons.csv;

import lombok.EqualsAndHashCode;
import lombok.Value;
import org.openrewrite.ExecutionContext;
import org.openrewrite.Preconditions;
import org.openrewrite.Recipe;
import org.openrewrite.TreeVisitor;
import org.openrewrite.java.JavaParser;
import org.openrewrite.java.JavaTemplate;
import org.openrewrite.java.JavaVisitor;
import org.openrewrite.java.MethodMatcher;
import org.openrewrite.java.search.UsesMethod;
import org.openrewrite.java.tree.Expression;
import org.openrewrite.java.tree.J;

@EqualsAndHashCode(callSuper = false)
@Value
public class UseDuplicateHeaderMode extends Recipe {

    private static final String DUPLICATE_HEADER_MODE = "org.apache.commons.csv.DuplicateHeaderMode";

    private static final MethodMatcher SET_ALLOW_DUPLICATE_HEADER_NAMES =
            new MethodMatcher("org.apache.commons.csv.CSVFormat.Builder setAllowDuplicateHeaderNames(boolean)");

    String displayName = "Use `CSVFormat.Builder.setDuplicateHeaderMode` instead of deprecated `setAllowDuplicateHeaderNames`";

    String description = "Since Commons CSV 1.10.0 `CSVFormat.Builder.setAllowDuplicateHeaderNames(boolean)` is deprecated in favor of " +
            "`setDuplicateHeaderMode(DuplicateHeaderMode)`. As in the deprecated method, `true` maps to `DuplicateHeaderMode.ALLOW_ALL` " +
            "and `false` to `DuplicateHeaderMode.ALLOW_EMPTY`.";

    @Override
    public TreeVisitor<?, ExecutionContext> getVisitor() {
        return Preconditions.check(new UsesMethod<>(SET_ALLOW_DUPLICATE_HEADER_NAMES), new JavaVisitor<ExecutionContext>() {
            @Override
            public J visitMethodInvocation(J.MethodInvocation method, ExecutionContext ctx) {
                J.MethodInvocation m = (J.MethodInvocation) super.visitMethodInvocation(method, ctx);
                if (!SET_ALLOW_DUPLICATE_HEADER_NAMES.matches(m) || m.getSelect() == null) {
                    return m;
                }
                Expression allow = m.getArguments().get(0);
                String mode;
                Object[] parameters;
                if (J.Literal.isLiteralValue(allow, true)) {
                    mode = "ALLOW_ALL";
                    parameters = new Object[]{m.getSelect()};
                } else if (J.Literal.isLiteralValue(allow, false)) {
                    mode = "ALLOW_EMPTY";
                    parameters = new Object[]{m.getSelect()};
                } else {
                    mode = "#{any(boolean)} ? ALLOW_ALL : ALLOW_EMPTY";
                    parameters = new Object[]{m.getSelect(), allow};
                }
                maybeAddImport(DUPLICATE_HEADER_MODE, "ALLOW_ALL");
                maybeAddImport(DUPLICATE_HEADER_MODE, "ALLOW_EMPTY");
                J.MethodInvocation replaced = JavaTemplate.builder("#{any(org.apache.commons.csv.CSVFormat.Builder)}.setDuplicateHeaderMode(" + mode + ")")
                        .staticImports(DUPLICATE_HEADER_MODE + ".ALLOW_ALL", DUPLICATE_HEADER_MODE + ".ALLOW_EMPTY")
                        .javaParser(JavaParser.fromJavaVersion().classpathFromResources(ctx, "commons-csv-1"))
                        .build()
                        .apply(getCursor(), m.getCoordinates().replace(), parameters);
                return replaced.getPadding().withSelect(replaced.getPadding().getSelect().withAfter(m.getPadding().getSelect().getAfter()));
            }
        });
    }
}
