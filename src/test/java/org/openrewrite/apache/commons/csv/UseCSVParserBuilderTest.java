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

class UseCSVParserBuilderTest implements RewriteTest {

    @Override
    public void defaults(RecipeSpec spec) {
        spec
          .parser(JavaParser.fromJavaVersion().classpathFromResources(new InMemoryExecutionContext(), "commons-csv-1", "commons-io-2"))
          .recipe(new UseCSVParserBuilderRecipes());
    }

    @DocumentExample
    @Test
    void readerAndFormat() {
        rewriteRun(
          //language=java
          java(
            """
              import org.apache.commons.csv.CSVFormat;
              import org.apache.commons.csv.CSVParser;

              import java.io.IOException;
              import java.io.Reader;

              class Test {
                  CSVParser parser(Reader reader) throws IOException {
                      return new CSVParser(reader, CSVFormat.DEFAULT);
                  }
              }
              """,
            """
              import org.apache.commons.csv.CSVFormat;
              import org.apache.commons.csv.CSVParser;

              import java.io.IOException;
              import java.io.Reader;

              class Test {
                  CSVParser parser(Reader reader) throws IOException {
                      return CSVParser.builder().setReader(reader).setFormat(CSVFormat.DEFAULT).get();
                  }
              }
              """
          )
        );
    }

    @Test
    void readerFormatOffsetAndRecordNumber() {
        rewriteRun(
          //language=java
          java(
            """
              import org.apache.commons.csv.CSVFormat;
              import org.apache.commons.csv.CSVParser;

              import java.io.IOException;
              import java.io.Reader;

              class Test {
                  CSVParser parser(Reader reader, long offset) throws IOException {
                      return new CSVParser(reader, CSVFormat.DEFAULT, offset, 2);
                  }
              }
              """,
            """
              import org.apache.commons.csv.CSVFormat;
              import org.apache.commons.csv.CSVParser;

              import java.io.IOException;
              import java.io.Reader;

              class Test {
                  CSVParser parser(Reader reader, long offset) throws IOException {
                      return CSVParser.builder().setReader(reader).setFormat(CSVFormat.DEFAULT).setCharacterOffset(offset).setRecordNumber(2).get();
                  }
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
                  import org.apache.commons.csv.CSVParser;

                  import java.io.IOException;
                  import java.io.Reader;

                  class Test {
                      CSVParser parser(Reader reader) throws IOException {
                          return CSVParser.builder().setReader(reader).setFormat(CSVFormat.DEFAULT).get();
                      }
                  }
                  """
              )
            );
        }
    }
}
