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
package org.openrewrite.apache.pdfbox;

import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.openrewrite.DocumentExample;
import org.openrewrite.test.RecipeSpec;
import org.openrewrite.test.RewriteTest;

import static org.openrewrite.java.Assertions.java;

class MigrateCharsetsTest implements RewriteTest {

    @Override
    public void defaults(RecipeSpec spec) {
        PdfBoxTestParsers.pdfBox2To3(spec).recipe(new MigrateCharsets());
    }

    @DocumentExample
    @Test
    void pdfBoxWindows1252() {
        rewriteRun(
          //language=java
          java(
            """
              import org.apache.pdfbox.util.Charsets;

              class A {
                  byte[] encode(String text) {
                      return text.getBytes(Charsets.WINDOWS_1252);
                  }
              }
              """,
            """
              import java.nio.charset.Charset;

              class A {
                  byte[] encode(String text) {
                      return text.getBytes(Charset.forName("Windows-1252"));
                  }
              }
              """
          )
        );
    }

    @Test
    void fontBoxIso10646() {
        rewriteRun(
          //language=java
          java(
            """
              import org.apache.fontbox.util.Charsets;

              class A {
                  byte[] encode(String text) {
                      return text.getBytes(Charsets.ISO_10646);
                  }
              }
              """,
            """
              import java.nio.charset.Charset;

              class A {
                  byte[] encode(String text) {
                      return text.getBytes(Charset.forName("ISO-10646-UCS-2"));
                  }
              }
              """
          )
        );
    }

    @Test
    void staticImport() {
        rewriteRun(
          //language=java
          java(
            """
              import static org.apache.pdfbox.util.Charsets.WINDOWS_1252;

              class A {
                  byte[] encode(String text) {
                      return text.getBytes(WINDOWS_1252);
                  }
              }
              """,
            """
              import java.nio.charset.Charset;

              class A {
                  byte[] encode(String text) {
                      return text.getBytes(Charset.forName("Windows-1252"));
                  }
              }
              """
          )
        );
    }

    @Test
    void fullyQualified() {
        rewriteRun(
          //language=java
          java(
            """
              class A {
                  byte[] encode(String text) {
                      return text.getBytes(org.apache.pdfbox.util.Charsets.WINDOWS_1252);
                  }
              }
              """,
            """
              import java.nio.charset.Charset;

              class A {
                  byte[] encode(String text) {
                      return text.getBytes(Charset.forName("Windows-1252"));
                  }
              }
              """
          )
        );
    }

    @Nested
    class NoChange {

        @Test
        void charsetsInStandardCharsets() {
            rewriteRun(
              //language=java
              java(
                """
                  import org.apache.pdfbox.util.Charsets;

                  class A {
                      byte[] encode(String text) {
                          return text.getBytes(Charsets.ISO_8859_1);
                      }
                  }
                  """
              )
            );
        }
    }
}
