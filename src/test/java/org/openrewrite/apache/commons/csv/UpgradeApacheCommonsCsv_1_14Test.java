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

import org.junit.jupiter.api.Test;
import org.openrewrite.DocumentExample;
import org.openrewrite.InMemoryExecutionContext;
import org.openrewrite.java.JavaParser;
import org.openrewrite.test.RecipeSpec;
import org.openrewrite.test.RewriteTest;

import static org.openrewrite.java.Assertions.java;

class UpgradeApacheCommonsCsv_1_14Test implements RewriteTest {
    @Override
    public void defaults(RecipeSpec spec) {
        spec
                .parser(JavaParser.fromJavaVersion().classpathFromResources(new InMemoryExecutionContext(), "commons-csv-1", "commons-io-2"))
                .recipeFromResources("org.openrewrite.apache.commons.csv.UpgradeApacheCommonsCsv_1_14");
    }

    @DocumentExample
    @Test
    void chainedWithMethods() {
        rewriteRun(
                //language=java
                java(
                        """
                                import org.apache.commons.csv.CSVFormat;

                                class Test {
                                    CSVFormat format = CSVFormat.DEFAULT.withDelimiter(';').withQuote('"').withTrim().withNullString("NULL");
                                }
                                """,
                        """
                                import org.apache.commons.csv.CSVFormat;

                                class Test {
                                    CSVFormat format = CSVFormat.DEFAULT.builder().setDelimiter(';').setQuote('"').setTrim(true).setNullString("NULL").get();
                                }
                                """
                )
        );
    }

    @Test
    void singleCall() {
        rewriteRun(
                //language=java
                java(
                        """
                                import org.apache.commons.csv.CSVFormat;

                                class Test {
                                    CSVFormat format(CSVFormat base) {
                                        return base.withIgnoreEmptyLines(false);
                                    }
                                }
                                """,
                        """
                                import org.apache.commons.csv.CSVFormat;

                                class Test {
                                    CSVFormat format(CSVFormat base) {
                                        return base.builder().setIgnoreEmptyLines(false).get();
                                    }
                                }
                                """
                )
        );
    }

    @Test
    void headerVariants() {
        rewriteRun(
                //language=java
                java(
                        """
                                import org.apache.commons.csv.CSVFormat;

                                class Test {
                                    CSVFormat a = CSVFormat.DEFAULT.withHeader("id", "name");
                                    CSVFormat b = CSVFormat.DEFAULT.withHeader(new String[] {"id", "name"});
                                    CSVFormat c = CSVFormat.DEFAULT.withFirstRecordAsHeader();
                                    CSVFormat d = CSVFormat.EXCEL.withSystemRecordSeparator().withSkipHeaderRecord();
                                }
                                """,
                        """
                                import org.apache.commons.csv.CSVFormat;

                                class Test {
                                    CSVFormat a = CSVFormat.DEFAULT.builder().setHeader("id", "name").get();
                                    CSVFormat b = CSVFormat.DEFAULT.builder().setHeader(new String[] {"id", "name"}).get();
                                    CSVFormat c = CSVFormat.DEFAULT.builder().setHeader().setSkipHeaderRecord(true).get();
                                    CSVFormat d = CSVFormat.EXCEL.builder().setRecordSeparator(System.lineSeparator()).setSkipHeaderRecord(true).get();
                                }
                                """
                )
        );
    }

    @Test
    void emptyVarargs() {
        rewriteRun(
                //language=java
                java(
                        """
                                import org.apache.commons.csv.CSVFormat;

                                class Test {
                                    CSVFormat a = CSVFormat.DEFAULT.withHeader();
                                    CSVFormat b = CSVFormat.DEFAULT.withHeaderComments();
                                    CSVFormat c = CSVFormat.DEFAULT.withHeaderComments("generated", 1);
                                }
                                """,
                        """
                                import org.apache.commons.csv.CSVFormat;

                                class Test {
                                    CSVFormat a = CSVFormat.DEFAULT.builder().setHeader().get();
                                    CSVFormat b = CSVFormat.DEFAULT.builder().setHeaderComments().get();
                                    CSVFormat c = CSVFormat.DEFAULT.builder().setHeaderComments("generated", 1).get();
                                }
                                """
                )
        );
    }

    @Test
    void nullableCharacterArguments() {
        rewriteRun(
                //language=java
                java(
                        """
                                import org.apache.commons.csv.CSVFormat;

                                class Test {
                                    CSVFormat format = CSVFormat.DEFAULT.withQuote(null).withCommentMarker('#');
                                }
                                """,
                        """
                                import org.apache.commons.csv.CSVFormat;

                                class Test {
                                    CSVFormat format = CSVFormat.DEFAULT.builder().setQuote(null).setCommentMarker('#').get();
                                }
                                """
                )
        );
    }

    @Test
    void allowDuplicateHeaderNames() {
        rewriteRun(
                //language=java
                java(
                        """
                                import org.apache.commons.csv.CSVFormat;

                                class Test {
                                    CSVFormat a = CSVFormat.DEFAULT.withTrim().withAllowDuplicateHeaderNames().withIgnoreHeaderCase();
                                    CSVFormat b = CSVFormat.DEFAULT.withAllowDuplicateHeaderNames(false);
                                    CSVFormat c = CSVFormat.DEFAULT.withAllowDuplicateHeaderNames(true);
                                    CSVFormat d(boolean allow) {
                                        return CSVFormat.DEFAULT.withAllowDuplicateHeaderNames(allow);
                                    }
                                }
                                """,
                        """
                                import org.apache.commons.csv.CSVFormat;

                                import static org.apache.commons.csv.DuplicateHeaderMode.ALLOW_ALL;
                                import static org.apache.commons.csv.DuplicateHeaderMode.ALLOW_EMPTY;

                                class Test {
                                    CSVFormat a = CSVFormat.DEFAULT.builder().setTrim(true).setDuplicateHeaderMode(ALLOW_ALL).setIgnoreHeaderCase(true).get();
                                    CSVFormat b = CSVFormat.DEFAULT.builder().setDuplicateHeaderMode(ALLOW_EMPTY).get();
                                    CSVFormat c = CSVFormat.DEFAULT.builder().setDuplicateHeaderMode(ALLOW_ALL).get();
                                    CSVFormat d(boolean allow) {
                                        return CSVFormat.DEFAULT.builder().setDuplicateHeaderMode(allow ? ALLOW_ALL : ALLOW_EMPTY).get();
                                    }
                                }
                                """
                )
        );
    }

    @Test
    void builderAllowDuplicateHeaderNames() {
        rewriteRun(
                //language=java
                java(
                        """
                                import org.apache.commons.csv.CSVFormat;

                                class Test {
                                    CSVFormat a = CSVFormat.DEFAULT.builder().setAllowDuplicateHeaderNames(false).get();
                                    CSVFormat b(boolean allow) {
                                        return CSVFormat.DEFAULT.builder()
                                                .setAllowDuplicateHeaderNames(allow)
                                                .get();
                                    }
                                }
                                """,
                        """
                                import org.apache.commons.csv.CSVFormat;

                                import static org.apache.commons.csv.DuplicateHeaderMode.ALLOW_ALL;
                                import static org.apache.commons.csv.DuplicateHeaderMode.ALLOW_EMPTY;

                                class Test {
                                    CSVFormat a = CSVFormat.DEFAULT.builder().setDuplicateHeaderMode(ALLOW_EMPTY).get();
                                    CSVFormat b(boolean allow) {
                                        return CSVFormat.DEFAULT.builder()
                                                .setDuplicateHeaderMode(allow ? ALLOW_ALL : ALLOW_EMPTY)
                                                .get();
                                    }
                                }
                                """
                )
        );
    }

    @Test
    void enumHeader() {
        rewriteRun(
                //language=java
                java(
                        """
                                import org.apache.commons.csv.CSVFormat;

                                class Test {
                                    enum Column { ID, NAME }
                                    CSVFormat format = CSVFormat.DEFAULT.withHeader(Column.class);
                                }
                                """,
                        """
                                import org.apache.commons.csv.CSVFormat;

                                class Test {
                                    enum Column { ID, NAME }
                                    CSVFormat format = CSVFormat.DEFAULT.builder().setHeader(Column.class).get();
                                }
                                """
                )
        );
    }

    @Test
    void formatBuilderOnItsOwnUsesBuild() {
        rewriteRun(
                spec -> spec.recipe(new UseCSVFormatBuilder()),
                //language=java
                java(
                        """
                                import org.apache.commons.csv.CSVFormat;

                                class Test {
                                    CSVFormat format = CSVFormat.DEFAULT.withTrim().withAllowDuplicateHeaderNames(false);
                                }
                                """,
                        """
                                import org.apache.commons.csv.CSVFormat;

                                class Test {
                                    CSVFormat format = CSVFormat.DEFAULT.builder().setTrim(true).setAllowDuplicateHeaderNames(false).build();
                                }
                                """
                )
        );
    }

    @Test
    void parserConstructors() {
        rewriteRun(
                //language=java
                java(
                        """
                                import org.apache.commons.csv.CSVFormat;
                                import org.apache.commons.csv.CSVParser;

                                import java.io.IOException;
                                import java.io.Reader;

                                class Test {
                                    CSVParser a(Reader reader) throws IOException {
                                        return new CSVParser(reader, CSVFormat.DEFAULT);
                                    }
                                    CSVParser b(Reader reader) throws IOException {
                                        return new CSVParser(reader, CSVFormat.DEFAULT, 10L, 2L);
                                    }
                                }
                                """,
                        """
                                import org.apache.commons.csv.CSVFormat;
                                import org.apache.commons.csv.CSVParser;

                                import java.io.IOException;
                                import java.io.Reader;

                                class Test {
                                    CSVParser a(Reader reader) throws IOException {
                                        return CSVParser.builder().setReader(reader).setFormat(CSVFormat.DEFAULT).get();
                                    }
                                    CSVParser b(Reader reader) throws IOException {
                                        return CSVParser.builder().setReader(reader).setFormat(CSVFormat.DEFAULT).setCharacterOffset(10L).setRecordNumber(2L).get();
                                    }
                                }
                                """
                )
        );
    }

    @Test
    void builderBuildBecomesGet() {
        rewriteRun(
                //language=java
                java(
                        """
                                import org.apache.commons.csv.CSVFormat;

                                class Test {
                                    CSVFormat format = CSVFormat.builder().setDelimiter(';').build();
                                }
                                """,
                        """
                                import org.apache.commons.csv.CSVFormat;

                                class Test {
                                    CSVFormat format = CSVFormat.builder().setDelimiter(';').get();
                                }
                                """
                )
        );
    }

    @Test
    void alreadyMigratedIsUnchanged() {
        rewriteRun(
                //language=java
                java(
                        """
                                import org.apache.commons.csv.CSVFormat;

                                class Test {
                                    CSVFormat format = CSVFormat.DEFAULT.builder().setDelimiter(';').setTrim(true).get();
                                }
                                """
                )
        );
    }

    @Test
    void multiLineChain() {
        rewriteRun(
                //language=java
                java(
                        """
                                import org.apache.commons.csv.CSVFormat;

                                class Test {
                                    CSVFormat format = CSVFormat.DEFAULT
                                            // semicolon separated
                                            .withDelimiter(';')
                                            .withTrim();
                                }
                                """,
                        """
                                import org.apache.commons.csv.CSVFormat;

                                class Test {
                                    CSVFormat format = CSVFormat.DEFAULT.builder()
                                            // semicolon separated
                                            .setDelimiter(';')
                                            .setTrim(true).get();
                                }
                                """
                )
        );
    }
}
