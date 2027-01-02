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
package org.openrewrite.apache.commons.lang;

import lombok.EqualsAndHashCode;
import lombok.Getter;
import lombok.Value;
import org.openrewrite.ExecutionContext;
import org.openrewrite.Preconditions;
import org.openrewrite.Recipe;
import org.openrewrite.TreeVisitor;
import org.openrewrite.java.JavaTemplate;
import org.openrewrite.java.MethodMatcher;
import org.openrewrite.java.search.UsesJavaVersion;
import org.openrewrite.java.search.UsesMethod;
import org.openrewrite.java.template.internal.AbstractRefasterJavaVisitor;
import org.openrewrite.java.tree.Expression;
import org.openrewrite.java.tree.J;
import org.openrewrite.java.tree.TypeUtils;

import java.time.Duration;
import java.util.Arrays;
import java.util.HashSet;
import java.util.Set;

import static org.openrewrite.apache.commons.lang.RepeatableArgumentMatcher.isRepeatableArgument;

@EqualsAndHashCode(callSuper = false)
@Value
public class StripToJdk extends Recipe {

    private static final MethodMatcher COMMONS_STRIP = new MethodMatcher("org.apache.commons.lang3.StringUtils strip(java.lang.String)");
    private static final MethodMatcher MAVEN_STRIP = new MethodMatcher("org.apache.maven.shared.utils.StringUtils strip(java.lang.String)");
    private static final MethodMatcher PLEXUS_STRIP = new MethodMatcher("org.codehaus.plexus.util.StringUtils strip(java.lang.String)");

    @Getter
    final String displayName = "Replace `StringUtils.strip(String)` with JDK provided API";

    @Getter
    final String description = "Replace `StringUtils.strip(s)` of Commons Lang, Maven Shared Utils or Plexus with `s == null ? null : s.strip()`. " +
            "Both remove the characters that `Character.isWhitespace` accepts. Requires Java 11 or later.";

    @Getter
    final Duration estimatedEffortPerOccurrence = Duration.ofMinutes(1);

    @Getter
    final Set<String> tags = new HashSet<>(Arrays.asList("apache", "commons", "plexus"));

    @Override
    public TreeVisitor<?, ExecutionContext> getVisitor() {
        TreeVisitor<?, ExecutionContext> precondition = Preconditions.and(
                new UsesJavaVersion<>(11),
                Preconditions.or(new UsesMethod<>(COMMONS_STRIP), new UsesMethod<>(MAVEN_STRIP), new UsesMethod<>(PLEXUS_STRIP)));

        return Preconditions.check(precondition, new AbstractRefasterJavaVisitor() {
            @Override
            public J visitMethodInvocation(J.MethodInvocation mi, ExecutionContext ctx) {
                if (!COMMONS_STRIP.matches(mi) && !MAVEN_STRIP.matches(mi) && !PLEXUS_STRIP.matches(mi)) {
                    return super.visitMethodInvocation(mi, ctx);
                }
                // The replacement is no statement
                if (isStatementRequired()) {
                    return super.visitMethodInvocation(mi, ctx);
                }

                Expression arg = mi.getArguments().get(0);
                if (!isRepeatableArgument(arg) || !TypeUtils.isString(arg.getType())) {
                    return super.visitMethodInvocation(mi, ctx);
                }
                maybeRemoveImport("org.apache.commons.lang3.StringUtils");
                maybeRemoveImport("org.apache.maven.shared.utils.StringUtils");
                maybeRemoveImport("org.codehaus.plexus.util.StringUtils");
                return JavaTemplate.apply("#{any(String)} == null ? null : #{any(String)}.strip()",
                        updateCursor(mi), mi.getCoordinates().replace(), arg, arg);
            }
        });
    }
}
