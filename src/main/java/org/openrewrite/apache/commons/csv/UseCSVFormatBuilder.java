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
import org.openrewrite.java.search.UsesMethod;
import org.openrewrite.java.tree.Expression;
import org.openrewrite.java.tree.J;
import org.openrewrite.java.tree.JRightPadded;
import org.openrewrite.java.tree.JavaType;
import org.openrewrite.java.tree.Space;

import java.util.*;

import static java.util.Collections.reverse;

@EqualsAndHashCode(callSuper = false)
@Value
public class UseCSVFormatBuilder extends Recipe {

    private static final String CSV_FORMAT = "org.apache.commons.csv.CSVFormat";

    private static final String DUPLICATE_HEADER_MODE = "org.apache.commons.csv.DuplicateHeaderMode";

    private static final Set<String> SIMPLE_WITH_METHODS = new HashSet<>(Arrays.asList(
            "withAllowDuplicateHeaderNames", "withAllowMissingColumnNames", "withAutoFlush", "withCommentMarker", "withDelimiter", "withEscape",
            "withHeader", "withHeaderComments", "withIgnoreEmptyLines", "withIgnoreHeaderCase",
            "withIgnoreSurroundingSpaces", "withNullString", "withQuote", "withQuoteMode", "withRecordSeparator",
            "withSkipHeaderRecord", "withTrailingDelimiter", "withTrim"));

    String displayName = "Use `CSVFormat.Builder` instead of deprecated `CSVFormat.withXxx` methods";

    String description = "Since Commons CSV 1.9.0 the `CSVFormat.withXxx(..)` methods are deprecated in favor of `CSVFormat.Builder`. " +
            "A chain such as `CSVFormat.DEFAULT.withDelimiter(';').withTrim()` becomes " +
            "`CSVFormat.DEFAULT.builder().setDelimiter(';').setTrim(true).get()`, " +
            "and `withAllowDuplicateHeaderNames` becomes `setDuplicateHeaderMode`.";

    @Override
    public TreeVisitor<?, ExecutionContext> getVisitor() {
        return Preconditions.check(new UsesMethod<>(CSV_FORMAT + " with*(..)"), new JavaVisitor<ExecutionContext>() {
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

                StringBuilder code = new StringBuilder("#{any(" + CSV_FORMAT + ")}.builder()");
                List<Object> params = new ArrayList<>();
                params.add(current);
                for (J.MethodInvocation call : chain) {
                    appendBuilderCall(call, code, params);
                }
                code.append(".get()");

                if (code.indexOf("DuplicateHeaderMode") >= 0) {
                    maybeAddImport(DUPLICATE_HEADER_MODE);
                }
                J.MethodInvocation get = JavaTemplate.builder(code.toString())
                        .imports(DUPLICATE_HEADER_MODE)
                        .javaParser(JavaParser.fromJavaVersion().classpathFromResources(ctx, "commons-csv-1"))
                        .build()
                        .apply(getCursor(), m.getCoordinates().replace(), params.toArray());
                return keepWhitespaceBeforeDots(get, chain);
            }
        });
    }

    private static J.MethodInvocation keepWhitespaceBeforeDots(J.MethodInvocation get, List<J.MethodInvocation> chain) {
        List<Space> beforeDots = new ArrayList<>();
        for (J.MethodInvocation call : chain) {
            beforeDots.add(call.getPadding().getSelect().getAfter());
            if ("withFirstRecordAsHeader".equals(call.getSimpleName())) {
                beforeDots.add(Space.EMPTY);
            }
        }
        return withWhitespaceBeforeDots(get, beforeDots, beforeDots.size());
    }

    private static J.MethodInvocation withWhitespaceBeforeDots(J.MethodInvocation call, List<Space> beforeDots, int setters) {
        if (setters == 0) {
            return call;
        }
        JRightPadded<Expression> select = call.getPadding().getSelect();
        J.MethodInvocation setter = (J.MethodInvocation) select.getElement();
        JRightPadded<Expression> setterSelect = setter.getPadding().getSelect().withAfter(beforeDots.get(setters - 1));
        return call.getPadding().withSelect(select.withElement(
                withWhitespaceBeforeDots(setter.getPadding().withSelect(setterSelect), beforeDots, setters - 1)));
    }

    private static boolean isDeprecatedWith(J.MethodInvocation m) {
        JavaType.Method type = m.getMethodType();
        if (type == null || m.getSelect() == null || !(m.getSelect().getType() instanceof JavaType.FullyQualified) ||
            !CSV_FORMAT.equals(type.getDeclaringType().getFullyQualifiedName())) {
            return false;
        }
        String name = m.getSimpleName();
        return SIMPLE_WITH_METHODS.contains(name) || "withFirstRecordAsHeader".equals(name) ||
               "withSystemRecordSeparator".equals(name);
    }

    private static void appendBuilderCall(J.MethodInvocation call, StringBuilder code, List<Object> params) {
        String name = call.getSimpleName();
        if ("withFirstRecordAsHeader".equals(name)) {
            code.append(".setHeader().setSkipHeaderRecord(true)");
            return;
        }
        if ("withSystemRecordSeparator".equals(name)) {
            code.append(".setRecordSeparator(System.lineSeparator())");
            return;
        }
        if ("withAllowDuplicateHeaderNames".equals(name)) {
            appendDuplicateHeaderMode(call, code, params);
            return;
        }
        code.append(".set").append(name.substring("with".length())).append('(');
        List<Expression> args = call.getArguments();
        List<JavaType> paramTypes = call.getMethodType().getParameterTypes();
        if (paramTypes.isEmpty()) {
            // no-arg flag variants, e.g. withTrim(), mean true
            code.append("true");
        } else if (!(args.get(0) instanceof J.Empty)) {
            boolean varargs = paramTypes.get(paramTypes.size() - 1) instanceof JavaType.Array &&
                              !(args.size() == 1 && args.get(0).getType() instanceof JavaType.Array);
            for (int i = 0; i < args.size(); i++) {
                JavaType expected = varargs ?
                        ((JavaType.Array) paramTypes.get(paramTypes.size() - 1)).getElemType() :
                        paramTypes.get(i);
                if (i > 0) {
                    code.append(", ");
                }
                code.append("#{any(").append(typeName(expected)).append(")}");
                params.add(args.get(i));
            }
        }
        code.append(')');
    }

    // Builder.setAllowDuplicateHeaderNames(boolean) itself maps true to ALLOW_ALL and false to ALLOW_EMPTY
    private static void appendDuplicateHeaderMode(J.MethodInvocation call, StringBuilder code, List<Object> params) {
        code.append(".setDuplicateHeaderMode(");
        Expression arg = call.getArguments().get(0);
        if (arg instanceof J.Empty) {
            code.append("DuplicateHeaderMode.ALLOW_ALL");
        } else if (arg instanceof J.Literal && Boolean.TRUE.equals(((J.Literal) arg).getValue())) {
            code.append("DuplicateHeaderMode.ALLOW_ALL");
        } else if (arg instanceof J.Literal && Boolean.FALSE.equals(((J.Literal) arg).getValue())) {
            code.append("DuplicateHeaderMode.ALLOW_EMPTY");
        } else {
            code.append("#{any(boolean)} ? DuplicateHeaderMode.ALLOW_ALL : DuplicateHeaderMode.ALLOW_EMPTY");
            params.add(arg);
        }
        code.append(')');
    }

    private static String typeName(JavaType type) {
        if (type instanceof JavaType.Primitive) {
            return ((JavaType.Primitive) type).getKeyword();
        }
        if (type instanceof JavaType.Array) {
            return typeName(((JavaType.Array) type).getElemType()) + "[]";
        }
        if (type instanceof JavaType.Parameterized) {
            return ((JavaType.Parameterized) type).getType().getFullyQualifiedName();
        }
        if (type instanceof JavaType.FullyQualified) {
            return ((JavaType.FullyQualified) type).getFullyQualifiedName();
        }
        return "java.lang.Object";
    }
}
