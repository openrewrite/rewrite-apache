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
package org.openrewrite.apache.commons.configuration;

import lombok.EqualsAndHashCode;
import lombok.Value;
import org.jspecify.annotations.Nullable;
import org.openrewrite.ExecutionContext;
import org.openrewrite.Preconditions;
import org.openrewrite.Recipe;
import org.openrewrite.TreeVisitor;
import org.openrewrite.internal.ListUtils;
import org.openrewrite.java.JavaIsoVisitor;
import org.openrewrite.java.JavaParser;
import org.openrewrite.java.JavaTemplate;
import org.openrewrite.java.search.SemanticallyEqual;
import org.openrewrite.java.search.UsesType;
import org.openrewrite.java.tree.Expression;
import org.openrewrite.java.tree.J;
import org.openrewrite.java.tree.JavaType;
import org.openrewrite.java.tree.Statement;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Predicate;

import static org.openrewrite.apache.commons.configuration.CommonsConfiguration2.*;

@EqualsAndHashCode(callSuper = false)
@Value
public class MigrateListDelimiterMethods extends Recipe {

    String displayName = "Replace the Commons Configuration 1.x list delimiter methods";

    String description = "Configuration 2 splits values into lists with a `ListDelimiterHandler`. This replaces " +
            "`setDelimiterParsingDisabled(true)` with a `DisabledListDelimiterHandler`, and " +
            "`setDelimiterParsingDisabled(false)` and `setListDelimiter(char)` with a `DefaultListDelimiterHandler`. " +
            "This recipe matches the 1.x API by the names the move to the `org.apache.commons.configuration2` " +
            "package gives it, and is meant to run as part of `UpgradeApacheCommonsConfiguration_1_2`.";

    @Override
    public TreeVisitor<?, ExecutionContext> getVisitor() {
        return Preconditions.check(new UsesType<>(PACKAGE + "*", true), new JavaIsoVisitor<ExecutionContext>() {
            @Override
            public J.@Nullable MethodInvocation visitMethodInvocation(J.MethodInvocation method, ExecutionContext ctx) {
                J.MethodInvocation m = super.visitMethodInvocation(method, ctx);
                JavaType.Method type = m.getMethodType();
                if (type == null || !type.getDeclaringType().getFullyQualifiedName().startsWith(PACKAGE) ||
                    type.getParameterTypes().size() != 1) {
                    return m;
                }
                Expression argument = m.getArguments().get(0);
                // 1.x keeps the delimiter and whether it is used apart, where a handler stands for both
                String handler;
                List<Expression> parameters = new ArrayList<>();
                if (isSetDelimiterParsingDisabled(type)) {
                    Expression delimiter = earlierArgument(MigrateListDelimiterMethods::isSetListDelimiter);
                    String enabled = "new DefaultListDelimiterHandler(" + (delimiter == null ? "','" : "#{any(char)}") + ")";
                    if (J.Literal.isLiteralValue(argument, true)) {
                        handler = "DisabledListDelimiterHandler.INSTANCE";
                    } else {
                        if (delimiter != null && !isRepeatable(delimiter)) {
                            return m;
                        }
                        if (J.Literal.isLiteralValue(argument, false)) {
                            handler = enabled;
                        } else {
                            handler = "#{any(boolean)} ? DisabledListDelimiterHandler.INSTANCE : " + enabled;
                            parameters.add(argument);
                        }
                        if (delimiter != null) {
                            parameters.add(delimiter);
                        }
                    }
                } else if (isSetListDelimiter(type)) {
                    Expression disabled = earlierArgument(MigrateListDelimiterMethods::isSetDelimiterParsingDisabled);
                    if (J.Literal.isLiteralValue(disabled, true)) {
                        // The delimiter isn't used, unless a later call enables it
                        return null;
                    }
                    handler = "new DefaultListDelimiterHandler(#{any(char)})";
                    if (disabled != null && !J.Literal.isLiteralValue(disabled, false)) {
                        if (!isRepeatable(disabled)) {
                            return m;
                        }
                        handler = "#{any(boolean)} ? DisabledListDelimiterHandler.INSTANCE : " + handler;
                        parameters.add(disabled);
                    }
                    parameters.add(argument);
                } else {
                    return m;
                }
                maybeAddImport(DEFAULT_LIST_DELIMITER_HANDLER);
                maybeAddImport(DISABLED_LIST_DELIMITER_HANDLER);
                J.MethodInvocation replaced;
                if (m.getSelect() == null) {
                    replaced = JavaTemplate.builder("setListDelimiterHandler(" + handler + ")")
                            .contextSensitive()
                            .javaParser(JavaParser.fromJavaVersion().classpathFromResources(ctx, "commons-configuration2"))
                            .imports(DEFAULT_LIST_DELIMITER_HANDLER, DISABLED_LIST_DELIMITER_HANDLER)
                            .build()
                            .apply(getCursor(), m.getCoordinates().replace(), parameters.toArray());
                } else {
                    replaced = JavaTemplate.builder("#{any(" + PACKAGE + "AbstractConfiguration)}.setListDelimiterHandler(" + handler + ")")
                            .javaParser(JavaParser.fromJavaVersion().classpathFromResources(ctx, "commons-configuration2"))
                            .imports(DEFAULT_LIST_DELIMITER_HANDLER, DISABLED_LIST_DELIMITER_HANDLER)
                            .build()
                            .apply(getCursor(), m.getCoordinates().replace(), ListUtils.concat(m.getSelect(), parameters).toArray());
                }
                return replaced;
            }

            // The argument of the last such call on the same configuration, in the statements before this one
            private @Nullable Expression earlierArgument(Predicate<JavaType.Method> setter) {
                J.MethodInvocation current = getCursor().getValue();
                Object parent = getCursor().getParentTreeCursor().getValue();
                Expression argument = null;
                if (parent instanceof J.Block) {
                    for (Statement statement : ((J.Block) parent).getStatements()) {
                        if (statement == current) {
                            break;
                        }
                        if (statement instanceof J.MethodInvocation) {
                            J.MethodInvocation earlier = (J.MethodInvocation) statement;
                            if (earlier.getMethodType() != null && setter.test(earlier.getMethodType()) &&
                                isSameConfiguration(earlier.getSelect(), current.getSelect())) {
                                argument = earlier.getArguments().get(0);
                            }
                        }
                    }
                }
                return argument;
            }

            private boolean isSameConfiguration(@Nullable Expression a, @Nullable Expression b) {
                return a == null || b == null ? a == b : SemanticallyEqual.areEqual(a, b);
            }

            private boolean isRepeatable(Expression argument) {
                return argument instanceof J.Literal || argument instanceof J.Identifier || argument instanceof J.FieldAccess;
            }
        });
    }

    private static boolean isSetListDelimiter(JavaType.Method type) {
        return isSetter(type, "setListDelimiter", JavaType.Primitive.Char);
    }

    private static boolean isSetDelimiterParsingDisabled(JavaType.Method type) {
        return isSetter(type, "setDelimiterParsingDisabled", JavaType.Primitive.Boolean);
    }

    private static boolean isSetter(JavaType.Method type, String name, JavaType parameterType) {
        return name.equals(type.getName()) && type.getDeclaringType().getFullyQualifiedName().startsWith(PACKAGE) &&
               type.getParameterTypes().size() == 1 && type.getParameterTypes().get(0) == parameterType;
    }
}
