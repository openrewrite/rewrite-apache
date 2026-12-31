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
    void getAllowDuplicateHeaderNames() {
        rewriteRun(
          //language=java
          java(
            """
              import org.apache.commons.csv.CSVFormat;

              class Test {
                  boolean allowsDuplicates(CSVFormat format) {
                      return format.getAllowDuplicateHeaderNames();
                  }
              }
              """,
            """
              import org.apache.commons.csv.CSVFormat;
              import org.apache.commons.csv.DuplicateHeaderMode;

              class Test {
                  boolean allowsDuplicates(CSVFormat format) {
                      return format.getDuplicateHeaderMode() == DuplicateHeaderMode.ALLOW_ALL;
                  }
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
}
