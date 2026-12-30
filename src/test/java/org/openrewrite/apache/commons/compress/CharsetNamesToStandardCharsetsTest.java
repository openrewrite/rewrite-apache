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
package org.openrewrite.apache.commons.compress;

import org.intellij.lang.annotations.Language;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.openrewrite.DocumentExample;
import org.openrewrite.java.JavaParser;
import org.openrewrite.test.RecipeSpec;
import org.openrewrite.test.RewriteTest;

import static org.openrewrite.java.Assertions.java;

class CharsetNamesToStandardCharsetsTest implements RewriteTest {

    @Override
    public void defaults(RecipeSpec spec) {
        spec
          .parser(JavaParser.fromJavaVersion().classpath("commons-compress"))
          .recipe(new CharsetNamesToStandardCharsets());
    }

    @DocumentExample
    @Test
    void charsetNames() {
        rewriteRun(
          java(
            """
              import org.apache.commons.compress.utils.CharsetNames;

              class Test {
                  String encoding = CharsetNames.UTF_8;

                  byte[] encode(String text) throws Exception {
                      return text.getBytes(CharsetNames.ISO_8859_1);
                  }
              }
              """,
            """
              import java.nio.charset.StandardCharsets;

              class Test {
                  String encoding = StandardCharsets.UTF_8.name();

                  byte[] encode(String text) throws Exception {
                      return text.getBytes(StandardCharsets.ISO_8859_1.name());
                  }
              }
              """
          )
        );
    }

    @Test
    void staticImport() {
        rewriteRun(
          java(
            """
              import static org.apache.commons.compress.utils.CharsetNames.UTF_16LE;

              class Test {
                  String describe() {
                      return "Encoding: " + UTF_16LE;
                  }
              }
              """,
            """
              import java.nio.charset.StandardCharsets;

              class Test {
                  String describe() {
                      return "Encoding: " + StandardCharsets.UTF_16LE.name();
                  }
              }
              """
          )
        );
    }

    @Test
    void argumentInFinalVariableInitializer() {
        rewriteRun(
          java(
            """
              import org.apache.commons.compress.utils.CharsetNames;

              class Test {
                  static final String LOWER_CASE = CharsetNames.US_ASCII.toLowerCase();
              }
              """,
            """
              import java.nio.charset.StandardCharsets;

              class Test {
                  static final String LOWER_CASE = StandardCharsets.US_ASCII.name().toLowerCase();
              }
              """
          )
        );
    }

    @Test
    void switchBody() {
        rewriteRun(
          java(
            """
              import org.apache.commons.compress.utils.CharsetNames;

              class Test {
                  String encoding(int width) {
                      return switch (width) {
                          case 8 -> CharsetNames.UTF_8;
                          default -> CharsetNames.UTF_16;
                      };
                  }
              }
              """,
            """
              import java.nio.charset.StandardCharsets;

              class Test {
                  String encoding(int width) {
                      return switch (width) {
                          case 8 -> StandardCharsets.UTF_8.name();
                          default -> StandardCharsets.UTF_16.name();
                      };
                  }
              }
              """
          )
        );
    }

    @Test
    void keepImportForConstantLeftAlone() {
        rewriteRun(
          java(
            """
              import org.apache.commons.compress.utils.CharsetNames;

              class Test {
                  static final String CONSTANT = CharsetNames.UTF_8;
                  String encoding = CharsetNames.UTF_8;
              }
              """,
            """
              import org.apache.commons.compress.utils.CharsetNames;

              import java.nio.charset.StandardCharsets;

              class Test {
                  static final String CONSTANT = CharsetNames.UTF_8;
                  String encoding = StandardCharsets.UTF_8.name();
              }
              """
          )
        );
    }

    /// The names are constant expressions up to Commons Compress 1.25 only.
    @Nested
    class NoChange implements RewriteTest {
        @Language("java")
        private static final String CONSTANT_CHARSET_NAMES =
          """
            package org.apache.commons.compress.utils;

            public class CharsetNames {
                public static final String UTF_8 = "UTF-8";
            }
            """;

        @Override
        public void defaults(RecipeSpec spec) {
            spec
              .parser(JavaParser.fromJavaVersion().dependsOn(CONSTANT_CHARSET_NAMES))
              .recipe(new CharsetNamesToStandardCharsets());
        }

        @Test
        void declaration() {
            rewriteRun(
              spec -> spec.parser(JavaParser.fromJavaVersion()),
              java(CONSTANT_CHARSET_NAMES)
            );
        }

        @Test
        void annotationArgument() {
            rewriteRun(
              java(
                """
                  import org.apache.commons.compress.utils.CharsetNames;

                  class Test {
                      @interface Encoding {
                          String value();
                      }

                      @Encoding(CharsetNames.UTF_8)
                      void read() {
                      }
                  }
                  """
              )
            );
        }

        @Test
        void annotationMemberDefault() {
            rewriteRun(
              java(
                """
                  import org.apache.commons.compress.utils.CharsetNames;

                  @interface Encoding {
                      String value() default CharsetNames.UTF_8;

                      String[] alternatives() default {CharsetNames.UTF_8};
                  }
                  """
              )
            );
        }

        @Test
        void caseLabel() {
            rewriteRun(
              java(
                """
                  import org.apache.commons.compress.utils.CharsetNames;

                  class Test {
                      boolean isUtf8(String encoding) {
                          switch (encoding) {
                              case CharsetNames.UTF_8:
                                  return true;
                              default:
                                  return false;
                          }
                      }
                  }
                  """
              )
            );
        }

        @Test
        void constantVariable() {
            rewriteRun(
              java(
                """
                  import org.apache.commons.compress.utils.CharsetNames;

                  class Test {
                      static final String CONTENT_TYPE = "text/plain; charset=" + CharsetNames.UTF_8;

                      @interface Produces {
                          String value();
                      }

                      @Produces(CONTENT_TYPE)
                      void read() {
                      }
                  }
                  """
              )
            );
        }
    }
}
