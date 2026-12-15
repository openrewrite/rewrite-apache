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
import org.openrewrite.java.MethodMatcher;
import org.openrewrite.java.search.UsesType;
import org.openrewrite.java.tree.J;

@EqualsAndHashCode(callSuper = false)
@Value
public class UseCSVParserBuilder extends Recipe {

    private static final String CSV_PARSER = "org.apache.commons.csv.CSVParser";
    private static final MethodMatcher TWO_ARG_CONSTRUCTOR =
            new MethodMatcher(CSV_PARSER + " <constructor>(java.io.Reader, org.apache.commons.csv.CSVFormat)");
    private static final MethodMatcher FOUR_ARG_CONSTRUCTOR =
            new MethodMatcher(CSV_PARSER + " <constructor>(java.io.Reader, org.apache.commons.csv.CSVFormat, long, long)");

    String displayName = "Use `CSVParser.builder()` instead of deprecated `CSVParser` constructors";

    String description = "The public `CSVParser` constructors are deprecated since Commons CSV 1.13.0. " +
            "`new CSVParser(reader, format)` becomes `CSVParser.builder().setReader(reader).setFormat(format).get()`, " +
            "and the `characterOffset` and `recordNumber` arguments map to `setCharacterOffset` and `setRecordNumber`.";

    @Override
    public TreeVisitor<?, ExecutionContext> getVisitor() {
        return Preconditions.check(new UsesType<>(CSV_PARSER, false), new JavaVisitor<ExecutionContext>() {
            @Override
            public J visitNewClass(J.NewClass newClass, ExecutionContext ctx) {
                J.NewClass n = (J.NewClass) super.visitNewClass(newClass, ctx);
                if (n.getBody() != null) {
                    return n;
                }
                String code;
                if (TWO_ARG_CONSTRUCTOR.matches(n)) {
                    code = "CSVParser.builder().setReader(#{any(java.io.Reader)}).setFormat(#{any(org.apache.commons.csv.CSVFormat)}).get()";
                } else if (FOUR_ARG_CONSTRUCTOR.matches(n)) {
                    code = "CSVParser.builder().setReader(#{any(java.io.Reader)}).setFormat(#{any(org.apache.commons.csv.CSVFormat)})" +
                           ".setCharacterOffset(#{any(long)}).setRecordNumber(#{any(long)}).get()";
                } else {
                    return n;
                }
                maybeAddImport(CSV_PARSER);
                return JavaTemplate.builder(code)
                        .imports(CSV_PARSER)
                        .javaParser(JavaParser.fromJavaVersion().classpathFromResources(ctx, "commons-csv-1", "commons-io-2"))
                        .build()
                        .apply(getCursor(), n.getCoordinates().replace(), n.getArguments().toArray());
            }
        });
    }
}
