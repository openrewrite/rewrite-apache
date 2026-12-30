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

class UseDuplicateHeaderModeTest implements RewriteTest {

    @Override
    public void defaults(RecipeSpec spec) {
        spec
          .parser(JavaParser.fromJavaVersion().classpathFromResources(new InMemoryExecutionContext(), "commons-csv-1", "commons-io-2"))
          .recipe(new UseDuplicateHeaderMode());
    }

    @DocumentExample
    @Test
    void literals() {
        rewriteRun(
          //language=java
          java(
            """
              import org.apache.commons.csv.CSVFormat;

              class Test {
                  CSVFormat a = CSVFormat.DEFAULT.builder().setAllowDuplicateHeaderNames(true).build();
                  CSVFormat b = CSVFormat.DEFAULT.builder().setAllowDuplicateHeaderNames(false).build();
              }
              """,
            """
              import org.apache.commons.csv.CSVFormat;

              import static org.apache.commons.csv.DuplicateHeaderMode.ALLOW_ALL;
              import static org.apache.commons.csv.DuplicateHeaderMode.ALLOW_EMPTY;

              class Test {
                  CSVFormat a = CSVFormat.DEFAULT.builder().setDuplicateHeaderMode(ALLOW_ALL).build();
                  CSVFormat b = CSVFormat.DEFAULT.builder().setDuplicateHeaderMode(ALLOW_EMPTY).build();
              }
              """
          )
        );
    }

    @Test
    void variable() {
        rewriteRun(
          //language=java
          java(
            """
              import org.apache.commons.csv.CSVFormat;

              class Test {
                  CSVFormat format(boolean allow) {
                      return CSVFormat.DEFAULT.builder().setAllowDuplicateHeaderNames(allow).build();
                  }
              }
              """,
            """
              import org.apache.commons.csv.CSVFormat;

              import static org.apache.commons.csv.DuplicateHeaderMode.ALLOW_ALL;
              import static org.apache.commons.csv.DuplicateHeaderMode.ALLOW_EMPTY;

              class Test {
                  CSVFormat format(boolean allow) {
                      return CSVFormat.DEFAULT.builder().setDuplicateHeaderMode(allow ? ALLOW_ALL : ALLOW_EMPTY).build();
                  }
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
                  CSVFormat format = CSVFormat.DEFAULT.builder()
                          // blank headers only
                          .setAllowDuplicateHeaderNames(false)
                          .build();
              }
              """,
            """
              import org.apache.commons.csv.CSVFormat;

              import static org.apache.commons.csv.DuplicateHeaderMode.ALLOW_EMPTY;

              class Test {
                  CSVFormat format = CSVFormat.DEFAULT.builder()
                          // blank headers only
                          .setDuplicateHeaderMode(ALLOW_EMPTY)
                          .build();
              }
              """
          )
        );
    }

    @Test
    void twiceInOneChain() {
        rewriteRun(
          //language=java
          java(
            """
              import org.apache.commons.csv.CSVFormat;

              class Test {
                  CSVFormat format = CSVFormat.DEFAULT.builder().setAllowDuplicateHeaderNames(true).setTrim(true).setAllowDuplicateHeaderNames(false).build();
              }
              """,
            """
              import org.apache.commons.csv.CSVFormat;

              import static org.apache.commons.csv.DuplicateHeaderMode.ALLOW_ALL;
              import static org.apache.commons.csv.DuplicateHeaderMode.ALLOW_EMPTY;

              class Test {
                  CSVFormat format = CSVFormat.DEFAULT.builder().setDuplicateHeaderMode(ALLOW_ALL).setTrim(true).setDuplicateHeaderMode(ALLOW_EMPTY).build();
              }
              """
          )
        );
    }

    @Nested
    class NoChange {

        @Test
        void alreadyUsesDuplicateHeaderMode() {
            rewriteRun(
              //language=java
              java(
                """
                  import org.apache.commons.csv.CSVFormat;
                  import org.apache.commons.csv.DuplicateHeaderMode;

                  class Test {
                      CSVFormat format = CSVFormat.DEFAULT.builder().setDuplicateHeaderMode(DuplicateHeaderMode.DISALLOW).build();
                  }
                  """
              )
            );
        }
    }
}
