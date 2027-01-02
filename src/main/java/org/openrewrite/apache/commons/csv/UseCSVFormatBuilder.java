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
import org.jspecify.annotations.Nullable;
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
import org.openrewrite.marker.Markers;

import java.util.ArrayList;
import java.util.List;

import static java.util.Collections.reverse;
import static java.util.Collections.singletonList;
import static org.openrewrite.Tree.randomId;

@EqualsAndHashCode(callSuper = false)
@Value
public class UseCSVFormatBuilder extends Recipe {

    private static final String CSV_FORMAT = "org.apache.commons.csv.CSVFormat";

    private static final String BUILDER = CSV_FORMAT + ".Builder";

    private static final MethodMatcher WITH = new MethodMatcher(CSV_FORMAT + " with*(..)");

    String displayName = "Use `CSVFormat.Builder` instead of deprecated `CSVFormat.withXxx` methods";

    String description = "Since Commons CSV 1.9.0 the `CSVFormat.withXxx(..)` methods are deprecated in favor of `CSVFormat.Builder`. " +
            "A chain such as `CSVFormat.DEFAULT.withDelimiter(';').withTrim()` becomes " +
            "`CSVFormat.DEFAULT.builder().setDelimiter(';').setTrim(true).build()`.";

    @Override
    public TreeVisitor<?, ExecutionContext> getVisitor() {
        return Preconditions.check(new UsesMethod<>(WITH), new JavaVisitor<ExecutionContext>() {
            @Override
            public J visitMethodInvocation(J.MethodInvocation method, ExecutionContext ctx) {
                J.MethodInvocation m = (J.MethodInvocation) super.visitMethodInvocation(method, ctx);
                if (!isDeprecatedWith(m)) {
                    return m;
                }
                Object parent = getCursor().getParentTreeCursor().getValue();
                if (parent instanceof J.MethodInvocation &&
                    ((J.MethodInvocation) parent).getSelect() == method &&
                    isDeprecatedWith((J.MethodInvocation) parent)) {
                    // Not the outermost call of the chain; the outermost call rewrites the whole chain
                    return m;
                }

                List<J.MethodInvocation> chain = new ArrayList<>();
                Expression current = m;
                while (current instanceof J.MethodInvocation && isDeprecatedWith((J.MethodInvocation) current)) {
                    chain.add((J.MethodInvocation) current);
                    current = ((J.MethodInvocation) current).getSelect();
                }
                reverse(chain);

                J.MethodInvocation builder = template("#{any(" + CSV_FORMAT + ")}.builder()", m, ctx, current).withPrefix(Space.EMPTY);
                JavaType.FullyQualified builderType = TypeUtils.asFullyQualified(builder.getType());
                if (builderType == null) {
                    return m;
                }
                J.MethodInvocation setters = builder;
                for (J.MethodInvocation call : chain) {
                    J.MethodInvocation setter = toSetter(call, setters, builderType, m, ctx);
                    if (setter == null) {
                        return m;
                    }
                    setters = setter;
                }
                return template("#{any(" + BUILDER + ")}.build()", m, ctx, setters.withPrefix(Space.EMPTY));
            }

            private J.@Nullable MethodInvocation toSetter(J.MethodInvocation call, J.MethodInvocation select,
                                                          JavaType.FullyQualified builderType, J.MethodInvocation m, ExecutionContext ctx) {
                String name = call.getSimpleName();
                if ("withFirstRecordAsHeader".equals(name)) {
                    J.MethodInvocation skipHeaderRecord = template("#{any(" + BUILDER + ")}.setHeader().setSkipHeaderRecord(true)", m, ctx, select);
                    J.MethodInvocation setHeader = keepSpaceBeforeDot((J.MethodInvocation) skipHeaderRecord.getSelect(), call);
                    return skipHeaderRecord.withPrefix(call.getPrefix())
                            .getPadding().withSelect(skipHeaderRecord.getPadding().getSelect().withElement(setHeader));
                }
                if ("withSystemRecordSeparator".equals(name)) {
                    return keepSpaceBeforeDot(template("#{any(" + BUILDER + ")}.setRecordSeparator(System.lineSeparator())", m, ctx, select), call)
                            .withPrefix(call.getPrefix());
                }

                J.MethodInvocation setter = call;
                if (call.getMethodType() != null && call.getMethodType().getParameterTypes().isEmpty()) {
                    setter = setter.withArguments(singletonList(
                            new J.Literal(randomId(), Space.EMPTY, Markers.EMPTY, true, "true", null, JavaType.Primitive.Boolean)));
                }
                JavaType.Method setterType = mostSpecificApplicable(builderType, "set" + name.substring("with".length()), setter.getArguments());
                if (setterType == null) {
                    return null;
                }
                setter = setter
                        .withName(call.getName().withSimpleName(setterType.getName()).withType(setterType))
                        .withMethodType(setterType);
                return setter.getPadding().withSelect(setter.getPadding().getSelect().withElement(select));
            }

            private J.MethodInvocation template(String code, J.MethodInvocation m, ExecutionContext ctx, Object... params) {
                return JavaTemplate.builder(code)
                        .javaParser(JavaParser.fromJavaVersion().classpathFromResources(ctx, "commons-csv-1"))
                        .build()
                        .apply(getCursor(), m.getCoordinates().replace(), params);
            }
        });
    }

    private static J.MethodInvocation keepSpaceBeforeDot(J.MethodInvocation invocation, J.MethodInvocation original) {
        JRightPadded<Expression> select = invocation.getPadding().getSelect();
        return invocation.getPadding().withSelect(select.withAfter(original.getPadding().getSelect().getAfter()));
    }

    // The builder has overloads the `with` methods lack, such as `setHeaderComments(String...)`, so resolve again like javac does
    private static JavaType.@Nullable Method mostSpecificApplicable(JavaType.FullyQualified builderType, String name, List<Expression> arguments) {
        List<JavaType> argumentTypes = new ArrayList<>();
        for (Expression argument : arguments) {
            if (!(argument instanceof J.Empty)) {
                argumentTypes.add(argument.getType());
            }
        }
        // As javac does: first without boxing, then with boxing, then with varargs
        for (Phase phase : Phase.values()) {
            JavaType.Method mostSpecific = null;
            for (JavaType.Method candidate : builderType.getMethods()) {
                if (candidate.getName().equals(name) && isApplicable(candidate, argumentTypes, phase) &&
                    (mostSpecific == null || isAssignable(mostSpecific.getParameterTypes(), candidate.getParameterTypes(), false))) {
                    mostSpecific = candidate;
                }
            }
            if (mostSpecific != null) {
                return mostSpecific;
            }
        }
        return null;
    }

    private enum Phase {STRICT, LOOSE, VARARGS}

    private static boolean isApplicable(JavaType.Method method, List<JavaType> argumentTypes, Phase phase) {
        List<JavaType> parameterTypes = method.getParameterTypes();
        if (phase != Phase.VARARGS) {
            return isAssignable(parameterTypes, argumentTypes, phase == Phase.STRICT);
        }
        if (!method.hasFlags(Flag.Varargs) || argumentTypes.size() < parameterTypes.size() - 1) {
            return false;
        }
        List<JavaType> expanded = new ArrayList<>(parameterTypes.subList(0, parameterTypes.size() - 1));
        JavaType element = ((JavaType.Array) parameterTypes.get(parameterTypes.size() - 1)).getElemType();
        while (expanded.size() < argumentTypes.size()) {
            expanded.add(element);
        }
        return isAssignable(expanded, argumentTypes, false);
    }

    private static boolean isAssignable(List<JavaType> to, List<JavaType> from, boolean withoutBoxing) {
        if (to.size() != from.size()) {
            return false;
        }
        for (int i = 0; i < to.size(); i++) {
            if (withoutBoxing && isPrimitive(to.get(i)) != isPrimitive(from.get(i)) ||
                !TypeUtils.isAssignableTo(to.get(i), from.get(i))) {
                return false;
            }
        }
        return true;
    }

    private static boolean isPrimitive(JavaType type) {
        return type instanceof JavaType.Primitive &&
               type != JavaType.Primitive.String && type != JavaType.Primitive.Null && type != JavaType.Primitive.None;
    }

    private static boolean isDeprecatedWith(J.MethodInvocation m) {
        return WITH.matches(m) && m.getSelect() != null;
    }
}
