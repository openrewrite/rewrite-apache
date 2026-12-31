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

import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.openrewrite.DocumentExample;
import org.openrewrite.InMemoryExecutionContext;
import org.openrewrite.java.JavaParser;
import org.openrewrite.test.RecipeSpec;
import org.openrewrite.test.RewriteTest;

import static org.openrewrite.java.Assertions.java;

class UseCSVFormatBuilderTest implements RewriteTest {

    @Override
    public void defaults(RecipeSpec spec) {
        spec
          .parser(JavaParser.fromJavaVersion().classpathFromResources(new InMemoryExecutionContext(), "commons-csv-1", "commons-io-2"))
          .recipe(new UseCSVFormatBuilder());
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
                  CSVFormat format = CSVFormat.DEFAULT.withDelimiter(';').withTrim().withAllowDuplicateHeaderNames(false);
              }
              """,
            """
              import org.apache.commons.csv.CSVFormat;

              class Test {
                  CSVFormat format = CSVFormat.DEFAULT.builder().setDelimiter(';').setTrim(true).setAllowDuplicateHeaderNames(false).build();
              }
              """
          )
        );
    }

    @Test
    void methodsWithoutSetterOfTheSameName() {
        rewriteRun(
          //language=java
          java(
            """
              import org.apache.commons.csv.CSVFormat;

              class Test {
                  CSVFormat a = CSVFormat.DEFAULT.withFirstRecordAsHeader();
                  CSVFormat b = CSVFormat.DEFAULT.withSystemRecordSeparator();
              }
              """,
            """
              import org.apache.commons.csv.CSVFormat;

              class Test {
                  CSVFormat a = CSVFormat.DEFAULT.builder().setHeader().setSkipHeaderRecord(true).build();
                  CSVFormat b = CSVFormat.DEFAULT.builder().setRecordSeparator(System.lineSeparator()).build();
              }
              """
          )
        );
    }

    @Test
    void overloadedSetters() {
        rewriteRun(
          //language=java
          java(
            """
              import org.apache.commons.csv.CSVFormat;

              class Test {
                  enum Column { ID, NAME }
                  CSVFormat a = CSVFormat.DEFAULT.withHeader();
                  CSVFormat b = CSVFormat.DEFAULT.withHeader("id", "name");
                  CSVFormat c = CSVFormat.DEFAULT.withHeader(new String[] {"id", "name"});
                  CSVFormat d = CSVFormat.DEFAULT.withHeader(Column.class);
                  CSVFormat e = CSVFormat.DEFAULT.withHeaderComments("generated");
                  CSVFormat f = CSVFormat.DEFAULT.withHeaderComments("generated", 1);
                  CSVFormat g = CSVFormat.DEFAULT.withHeaderComments();
                  CSVFormat h = CSVFormat.DEFAULT.withQuote(null);
              }
              """,
            """
              import org.apache.commons.csv.CSVFormat;

              class Test {
                  enum Column { ID, NAME }
                  CSVFormat a = CSVFormat.DEFAULT.builder().setHeader().build();
                  CSVFormat b = CSVFormat.DEFAULT.builder().setHeader("id", "name").build();
                  CSVFormat c = CSVFormat.DEFAULT.builder().setHeader(new String[] {"id", "name"}).build();
                  CSVFormat d = CSVFormat.DEFAULT.builder().setHeader(Column.class).build();
                  CSVFormat e = CSVFormat.DEFAULT.builder().setHeaderComments("generated").build();
                  CSVFormat f = CSVFormat.DEFAULT.builder().setHeaderComments("generated", 1).build();
                  CSVFormat g = CSVFormat.DEFAULT.builder().setHeaderComments().build();
                  CSVFormat h = CSVFormat.DEFAULT.builder().setQuote(null).build();
              }
              """
          )
        );
    }

    @Test
    void charAndCharacterOverloads() {
        rewriteRun(
          //language=java
          java(
            """
              import org.apache.commons.csv.CSVFormat;

              class Test {
                  CSVFormat a = CSVFormat.DEFAULT.withQuote('|').withEscape('\\\\').withCommentMarker('#');
                  CSVFormat b(Character quote, Character escape, Character commentMarker) {
                      return CSVFormat.DEFAULT.withQuote(quote).withEscape(escape).withCommentMarker(commentMarker);
                  }
              }
              """,
            """
              import org.apache.commons.csv.CSVFormat;

              class Test {
                  CSVFormat a = CSVFormat.DEFAULT.builder().setQuote('|').setEscape('\\\\').setCommentMarker('#').build();
                  CSVFormat b(Character quote, Character escape, Character commentMarker) {
                      return CSVFormat.DEFAULT.builder().setQuote(quote).setEscape(escape).setCommentMarker(commentMarker).build();
                  }
              }
              """
          )
        );
    }

    @Test
    void recordSeparatorOverloads() {
        rewriteRun(
          //language=java
          java(
            """
              import org.apache.commons.csv.CSVFormat;

              class Test {
                  CSVFormat a = CSVFormat.DEFAULT.withRecordSeparator('\\n');
                  CSVFormat b = CSVFormat.DEFAULT.withRecordSeparator("\\r\\n");
              }
              """,
            """
              import org.apache.commons.csv.CSVFormat;

              class Test {
                  CSVFormat a = CSVFormat.DEFAULT.builder().setRecordSeparator('\\n').build();
                  CSVFormat b = CSVFormat.DEFAULT.builder().setRecordSeparator("\\r\\n").build();
              }
              """
          )
        );
    }

    @Test
    void headerFromResultSet() {
        rewriteRun(
          //language=java
          java(
            """
              import org.apache.commons.csv.CSVFormat;

              import java.sql.ResultSet;
              import java.sql.SQLException;

              class Test {
                  CSVFormat a(ResultSet resultSet) throws SQLException {
                      return CSVFormat.DEFAULT.withHeader(resultSet);
                  }
                  CSVFormat b(ResultSet resultSet) throws SQLException {
                      return CSVFormat.DEFAULT.withHeader(resultSet.getMetaData());
                  }
              }
              """,
            """
              import org.apache.commons.csv.CSVFormat;

              import java.sql.ResultSet;
              import java.sql.SQLException;

              class Test {
                  CSVFormat a(ResultSet resultSet) throws SQLException {
                      return CSVFormat.DEFAULT.builder().setHeader(resultSet).build();
                  }
                  CSVFormat b(ResultSet resultSet) throws SQLException {
                      return CSVFormat.DEFAULT.builder().setHeader(resultSet.getMetaData()).build();
                  }
              }
              """
          )
        );
    }

    @Test
    void noArgumentFormsSetTrue() {
        rewriteRun(
          //language=java
          java(
            """
              import org.apache.commons.csv.CSVFormat;

              class Test {
                  CSVFormat format = CSVFormat.DEFAULT.withIgnoreEmptyLines().withSkipHeaderRecord().withTrailingDelimiter()
                          .withAllowMissingColumnNames().withIgnoreSurroundingSpaces();
              }
              """,
            """
              import org.apache.commons.csv.CSVFormat;

              class Test {
                  CSVFormat format = CSVFormat.DEFAULT.builder().setIgnoreEmptyLines(true).setSkipHeaderRecord(true).setTrailingDelimiter(true)
                          .setAllowMissingColumnNames(true).setIgnoreSurroundingSpaces(true).build();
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
                          .withFirstRecordAsHeader()
                          .withSystemRecordSeparator();
              }
              """,
            """
              import org.apache.commons.csv.CSVFormat;

              class Test {
                  CSVFormat format = CSVFormat.DEFAULT.builder()
                          // semicolon separated
                          .setDelimiter(';')
                          .setHeader().setSkipHeaderRecord(true)
                          .setRecordSeparator(System.lineSeparator()).build();
              }
              """
          )
        );
    }

    @Nested
    class NoChange {

        @Test
        void alreadyUsesBuilder() {
            rewriteRun(
              //language=java
              java(
                """
                  import org.apache.commons.csv.CSVFormat;

                  class Test {
                      CSVFormat format = CSVFormat.DEFAULT.builder().setDelimiter(';').setTrim(true).build();
                  }
                  """
              )
            );
        }
    }
}
