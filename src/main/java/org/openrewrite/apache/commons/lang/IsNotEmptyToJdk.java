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
package org.openrewrite.apache.commons.lang;

import lombok.Getter;
import org.jspecify.annotations.Nullable;
import org.openrewrite.ExecutionContext;
import org.openrewrite.Preconditions;
import org.openrewrite.Recipe;
import org.openrewrite.TreeVisitor;
import org.openrewrite.java.JavaTemplate;
import org.openrewrite.java.MethodMatcher;
import org.openrewrite.java.search.UsesMethod;
import org.openrewrite.java.template.Semantics;
import org.openrewrite.java.template.internal.AbstractRefasterJavaVisitor;
import org.openrewrite.java.tree.Expression;
import org.openrewrite.java.tree.J;
import org.openrewrite.java.tree.TypeUtils;
import org.openrewrite.staticanalysis.UnnecessaryParentheses;

import java.time.Duration;
import java.util.Arrays;
import java.util.HashSet;
import java.util.Set;

import static org.openrewrite.apache.commons.lang.RepeatableArgumentMatcher.isRepeatableArgument;

public class IsNotEmptyToJdk extends Recipe {

    @Getter
    final String displayName = "Replace any StringUtils#isEmpty(String) and #isNotEmpty(String)";

    @Getter
    final String description = "Replace any `StringUtils#isEmpty(String)` and `#isNotEmpty(String)` with `s == null || s.isEmpty()` and `s != null && !s.isEmpty()`.";

    @Getter
    final Duration estimatedEffortPerOccurrence = Duration.ofMinutes(1);

    @Getter
    final Set<String> tags = new HashSet<>(Arrays.asList("apache", "commons"));

    @Override
    public TreeVisitor<?, ExecutionContext> getVisitor() {
        TreeVisitor<?, ExecutionContext> precondition = Preconditions.or(
                new UsesMethod<>("org.apache.commons.lang3.StringUtils isEmpty(..)"),
                new UsesMethod<>("org.apache.commons.lang3.StringUtils isNotEmpty(..)"),
                new UsesMethod<>("org.apache.maven.shared.utils.StringUtils isEmpty(..)"),
                new UsesMethod<>("org.apache.maven.shared.utils.StringUtils isNotEmpty(..)"),
                new UsesMethod<>("org.codehaus.plexus.util.StringUtils isEmpty(..)"),
                new UsesMethod<>("org.codehaus.plexus.util.StringUtils isNotEmpty(..)"));

        return Preconditions.check(precondition, new AbstractRefasterJavaVisitor() {
            private final MethodMatcher isEmptyMatcher = new MethodMatcher("org.apache.commons.lang3.StringUtils isEmpty(..)");
            private final MethodMatcher mavenIsEmptyMatcher = new MethodMatcher("org.apache.maven.shared.utils.StringUtils isEmpty(..)");
            private final MethodMatcher plexusIsEmptyMatcher = new MethodMatcher("org.codehaus.plexus.util.StringUtils isEmpty(..)");
            private final MethodMatcher isNotEmptyMatcher = new MethodMatcher("org.apache.commons.lang3.StringUtils isNotEmpty(..)");
            private final MethodMatcher mavenIsNotEmptyMatcher = new MethodMatcher("org.apache.maven.shared.utils.StringUtils isNotEmpty(..)");
            private final MethodMatcher plexusIsNotEmptyMatcher = new MethodMatcher("org.codehaus.plexus.util.StringUtils isNotEmpty(..)");
            private final MethodMatcher trimMatcher = new MethodMatcher("java.lang.String trim()");

            // No need to use context here, as there are no classpath dependencies needed for these replacements
            private final JavaTemplate isEmptyReplacement = Semantics.expression(this, "IsEmpty", (@Nullable String s) -> (s == null || s.isEmpty())).build();
            private final JavaTemplate isEmptyOrWhitespaceReplacement = Semantics.expression(this, "IsEmptyOrWhitespace", (@Nullable String s) -> (s == null || s.trim().isEmpty())).build();
            private final JavaTemplate isNotEmptyReplacement = Semantics.expression(this, "IsNotEmpty", (@Nullable String s) -> (s != null && !s.isEmpty())).build();
            private final JavaTemplate isEmptyTrimmed = Semantics.expression(this, "IsEmptyTrimmed", (String s) -> s.trim().isEmpty()).build();
            private final JavaTemplate isNotEmptyTrimmed = Semantics.expression(this, "IsNotEmptyTrimmed", (String s) -> !s.trim().isEmpty()).build();

            @Override
            public J visitMethodInvocation(J.MethodInvocation mi, ExecutionContext ctx) {
                boolean isMavenIsEmpty = mavenIsEmptyMatcher.matches(mi);
                boolean isPlexusIsEmpty = plexusIsEmptyMatcher.matches(mi);
                boolean isEmptyCall = isEmptyMatcher.matches(mi) || isMavenIsEmpty || isPlexusIsEmpty;
                if (!isEmptyCall && !isNotEmptyMatcher.matches(mi) &&
                        !mavenIsNotEmptyMatcher.matches(mi) && !plexusIsNotEmptyMatcher.matches(mi)) {
                    return super.visitMethodInvocation(mi, ctx);
                }
                // The replacement is no statement
                if (isStatementRequired()) {
                    return super.visitMethodInvocation(mi, ctx);
                }

                Expression arg = mi.getArguments().get(0);

                // Replace StringUtils.isEmpty(var) with var == null || var.isEmpty()
                // Maven's `isEmpty` trims, and so does Plexus' in some releases only, which leaves no replacement that is right in all
                if (!isPlexusIsEmpty && isRepeatableArgument(arg) && TypeUtils.isString(arg.getType())) {
                    JavaTemplate replacementTemplate = isMavenIsEmpty ? isEmptyOrWhitespaceReplacement :
                            isEmptyCall ? isEmptyReplacement : isNotEmptyReplacement;
                    // Maybe remove imports
                    maybeRemoveImport("org.apache.commons.lang3.StringUtils");
                    maybeRemoveImport("org.apache.maven.shared.utils.StringUtils");
                    maybeRemoveImport("org.codehaus.plexus.util.StringUtils");
                    // Remove excess parentheses inserted in lambda that may be required depending on the context
                    doAfterVisit(new UnnecessaryParentheses().getVisitor());
                    return replacementTemplate.apply(updateCursor(mi), mi.getCoordinates().replace(), arg);
                }

                // Replace StringUtils.isEmpty(var.trim()) with var.trim().isEmpty()
                if (trimMatcher.matches(arg) &&
                        (((J.MethodInvocation) arg).getSelect() instanceof J.Identifier || ((J.MethodInvocation) arg).getSelect() instanceof J.FieldAccess)) {
                    JavaTemplate replacementTemplate = isEmptyCall ? isEmptyTrimmed : isNotEmptyTrimmed;
                    // Maybe remove imports
                    maybeRemoveImport("org.apache.commons.lang3.StringUtils");
                    maybeRemoveImport("org.apache.maven.shared.utils.StringUtils");
                    maybeRemoveImport("org.codehaus.plexus.util.StringUtils");
                    return replacementTemplate.apply(updateCursor(mi), mi.getCoordinates().replace(), ((J.MethodInvocation) arg).getSelect());
                }

                return super.visitMethodInvocation(mi, ctx);
            }
        });
    }
}
