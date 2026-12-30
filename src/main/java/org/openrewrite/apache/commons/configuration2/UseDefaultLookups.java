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
package org.openrewrite.apache.commons.configuration2;

import lombok.EqualsAndHashCode;
import lombok.Value;
import org.jspecify.annotations.Nullable;
import org.openrewrite.Cursor;
import org.openrewrite.ExecutionContext;
import org.openrewrite.Preconditions;
import org.openrewrite.Recipe;
import org.openrewrite.TreeVisitor;
import org.openrewrite.java.JavaParser;
import org.openrewrite.java.JavaTemplate;
import org.openrewrite.java.JavaVisitor;
import org.openrewrite.java.MethodMatcher;
import org.openrewrite.java.search.UsesMethod;
import org.openrewrite.java.tree.*;

import java.util.List;

@EqualsAndHashCode(callSuper = false)
@Value
public class UseDefaultLookups extends Recipe {

    private static final String PACKAGE = "org.apache.commons.configuration2.interpol.";
    private static final String ENVIRONMENT_LOOKUP = PACKAGE + "EnvironmentLookup";
    private static final String SYSTEM_PROPERTIES_LOOKUP = PACKAGE + "SystemPropertiesLookup";
    private static final String DEFAULT_LOOKUPS = PACKAGE + "DefaultLookups";
    private static final String LOOKUP = PACKAGE + "Lookup";

    private static final MethodMatcher NEW_ENVIRONMENT_LOOKUP = new MethodMatcher(ENVIRONMENT_LOOKUP + " <constructor>()");
    private static final MethodMatcher NEW_SYSTEM_PROPERTIES_LOOKUP = new MethodMatcher(SYSTEM_PROPERTIES_LOOKUP + " <constructor>()");

    String displayName = "Use `DefaultLookups` instead of the deprecated lookup classes";

    String description = "Replace `new EnvironmentLookup()` and `new SystemPropertiesLookup()`, which Commons " +
            "Configuration 2.4 deprecated, with `DefaultLookups.ENVIRONMENT.getLookup()` and " +
            "`DefaultLookups.SYSTEM_PROPERTIES.getLookup()`. As those are a `Lookup`, a lookup is only replaced where " +
            "the code expects a `Lookup`, such as an argument to `ConfigurationInterpolator.registerLookup(..)`.";

    @Override
    public TreeVisitor<?, ExecutionContext> getVisitor() {
        return Preconditions.check(
                Preconditions.or(new UsesMethod<>(NEW_ENVIRONMENT_LOOKUP), new UsesMethod<>(NEW_SYSTEM_PROPERTIES_LOOKUP)),
                new JavaVisitor<ExecutionContext>() {
                    @Override
                    public J visitNewClass(J.NewClass newClass, ExecutionContext ctx) {
                        J j = super.visitNewClass(newClass, ctx);
                        if (!(j instanceof J.NewClass)) {
                            return j;
                        }
                        J.NewClass n = (J.NewClass) j;
                        String constant;
                        String lookupClass;
                        if (NEW_ENVIRONMENT_LOOKUP.matches(n)) {
                            constant = "ENVIRONMENT";
                            lookupClass = ENVIRONMENT_LOOKUP;
                        } else if (NEW_SYSTEM_PROPERTIES_LOOKUP.matches(n)) {
                            constant = "SYSTEM_PROPERTIES";
                            lookupClass = SYSTEM_PROPERTIES_LOOKUP;
                        } else {
                            return n;
                        }
                        if (n.getBody() != null || !isLookupOrObject(expectedType(getCursor().getParentTreeCursor(), n))) {
                            return n;
                        }
                        maybeRemoveImport(lookupClass);
                        maybeAddImport(DEFAULT_LOOKUPS);
                        return JavaTemplate.builder("DefaultLookups." + constant + ".getLookup()")
                                .javaParser(JavaParser.fromJavaVersion().classpathFromResources(ctx, "commons-configuration2"))
                                .imports(DEFAULT_LOOKUPS)
                                .build()
                                .apply(getCursor(), n.getCoordinates().replace());
                    }

                    private @Nullable JavaType expectedType(Cursor parent, J.NewClass n) {
                        Object tree = parent.getValue();
                        if (tree instanceof MethodCall) {
                            MethodCall call = (MethodCall) tree;
                            JavaType.Method method = call.getMethodType();
                            int index = call.getArguments().indexOf(n);
                            if (method == null || index < 0) {
                                return null;
                            }
                            List<JavaType> parameters = method.getParameterTypes();
                            if (index < parameters.size() - 1 || index == parameters.size() - 1 && !method.hasFlags(Flag.Varargs)) {
                                return parameters.get(index);
                            }
                            return null;
                        }
                        if (tree instanceof J.VariableDeclarations.NamedVariable &&
                            ((J.VariableDeclarations.NamedVariable) tree).getInitializer() == n) {
                            return ((J.VariableDeclarations.NamedVariable) tree).getType();
                        }
                        if (tree instanceof J.Assignment && ((J.Assignment) tree).getAssignment() == n) {
                            return ((J.Assignment) tree).getVariable().getType();
                        }
                        if (tree instanceof J.Return) {
                            Object enclosing = parent.dropParentUntil(t -> t instanceof J.MethodDeclaration ||
                                                                           t instanceof J.Lambda ||
                                                                           t instanceof J.ClassDeclaration).getValue();
                            if (enclosing instanceof J.MethodDeclaration && ((J.MethodDeclaration) enclosing).getMethodType() != null) {
                                return ((J.MethodDeclaration) enclosing).getMethodType().getReturnType();
                            }
                        }
                        return null;
                    }

                    private boolean isLookupOrObject(@Nullable JavaType type) {
                        return TypeUtils.isOfClassType(type, LOOKUP) || TypeUtils.isObject(type);
                    }
                });
    }
}
