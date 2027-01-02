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
package org.openrewrite.apache.commons.configuration;

import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.openrewrite.DocumentExample;
import org.openrewrite.InMemoryExecutionContext;
import org.openrewrite.java.JavaParser;
import org.openrewrite.test.RecipeSpec;
import org.openrewrite.test.RewriteTest;

import static org.openrewrite.java.Assertions.java;

class MigrateListDelimiterMethodsTest implements RewriteTest {

    /// The package move leaves calls to list delimiter methods, which the configurations of 2.x don't have.
    @Override
    public void defaults(RecipeSpec spec) {
        spec
          .parser(JavaParser.fromJavaVersion()
            .classpathFromResources(new InMemoryExecutionContext(), "commons-configuration2")
            //language=java
            .dependsOn(
              """
                package org.apache.commons.configuration2;
                public class LegacyConfiguration extends BaseConfiguration {
                    public void setListDelimiter(char listDelimiter) {
                    }
                    public void setDelimiterParsingDisabled(boolean delimiterParsingDisabled) {
                    }
                }
                """
            ))
          .recipe(new MigrateListDelimiterMethods());
    }

    @DocumentExample
    @Test
    void listDelimiter() {
        rewriteRun(
          //language=java
          java(
            """
              import org.apache.commons.configuration2.LegacyConfiguration;

              class Settings {
                  void configure(LegacyConfiguration config) {
                      config.setListDelimiter(';');
                  }
              }
              """,
            """
              import org.apache.commons.configuration2.LegacyConfiguration;
              import org.apache.commons.configuration2.convert.DefaultListDelimiterHandler;

              class Settings {
                  void configure(LegacyConfiguration config) {
                      config.setListDelimiterHandler(new DefaultListDelimiterHandler(';'));
                  }
              }
              """
          )
        );
    }

    @Test
    void delimiterParsingDisabled() {
        rewriteRun(
          //language=java
          java(
            """
              import org.apache.commons.configuration2.LegacyConfiguration;

              class Settings {
                  void configure(LegacyConfiguration config) {
                      config.setDelimiterParsingDisabled(true);
                  }
              }
              """,
            """
              import org.apache.commons.configuration2.LegacyConfiguration;
              import org.apache.commons.configuration2.convert.DisabledListDelimiterHandler;

              class Settings {
                  void configure(LegacyConfiguration config) {
                      config.setListDelimiterHandler(DisabledListDelimiterHandler.INSTANCE);
                  }
              }
              """
          )
        );
    }

    @Test
    void delimiterParsingEnabled() {
        rewriteRun(
          //language=java
          java(
            """
              import org.apache.commons.configuration2.LegacyConfiguration;

              class Settings {
                  void configure(LegacyConfiguration config) {
                      config.setDelimiterParsingDisabled(false);
                  }
              }
              """,
            """
              import org.apache.commons.configuration2.LegacyConfiguration;
              import org.apache.commons.configuration2.convert.DefaultListDelimiterHandler;

              class Settings {
                  void configure(LegacyConfiguration config) {
                      config.setListDelimiterHandler(new DefaultListDelimiterHandler(','));
                  }
              }
              """
          )
        );
    }

    @Test
    void delimiterParsingDisabledByVariable() {
        rewriteRun(
          //language=java
          java(
            """
              import org.apache.commons.configuration2.LegacyConfiguration;

              class Settings {
                  void configure(LegacyConfiguration config, boolean disabled) {
                      config.setDelimiterParsingDisabled(disabled);
                  }
              }
              """,
            """
              import org.apache.commons.configuration2.LegacyConfiguration;
              import org.apache.commons.configuration2.convert.DefaultListDelimiterHandler;
              import org.apache.commons.configuration2.convert.DisabledListDelimiterHandler;

              class Settings {
                  void configure(LegacyConfiguration config, boolean disabled) {
                      config.setListDelimiterHandler(disabled ? DisabledListDelimiterHandler.INSTANCE : new DefaultListDelimiterHandler(','));
                  }
              }
              """
          )
        );
    }

    @Test
    void delimiterParsingEnabledAfterListDelimiter() {
        rewriteRun(
          //language=java
          java(
            """
              import org.apache.commons.configuration2.LegacyConfiguration;

              class Settings {
                  void configure(LegacyConfiguration config) {
                      config.setListDelimiter(';');
                      config.setDelimiterParsingDisabled(false);
                  }
              }
              """,
            """
              import org.apache.commons.configuration2.LegacyConfiguration;
              import org.apache.commons.configuration2.convert.DefaultListDelimiterHandler;

              class Settings {
                  void configure(LegacyConfiguration config) {
                      config.setListDelimiterHandler(new DefaultListDelimiterHandler(';'));
                      config.setListDelimiterHandler(new DefaultListDelimiterHandler(';'));
                  }
              }
              """
          )
        );
    }

    @Test
    void listDelimiterAfterDelimiterParsingDisabled() {
        rewriteRun(
          //language=java
          java(
            """
              import org.apache.commons.configuration2.LegacyConfiguration;

              class Settings {
                  void configure(LegacyConfiguration config) {
                      config.setDelimiterParsingDisabled(true);
                      config.setListDelimiter(';');
                  }
              }
              """,
            """
              import org.apache.commons.configuration2.LegacyConfiguration;
              import org.apache.commons.configuration2.convert.DisabledListDelimiterHandler;

              class Settings {
                  void configure(LegacyConfiguration config) {
                      config.setListDelimiterHandler(DisabledListDelimiterHandler.INSTANCE);
                  }
              }
              """
          )
        );
    }

    @Test
    void listDelimiterAfterDelimiterParsingDisabledByVariable() {
        rewriteRun(
          //language=java
          java(
            """
              import org.apache.commons.configuration2.LegacyConfiguration;

              class Settings {
                  void configure(LegacyConfiguration config, boolean disabled) {
                      config.setDelimiterParsingDisabled(disabled);
                      config.setListDelimiter(';');
                  }
              }
              """,
            """
              import org.apache.commons.configuration2.LegacyConfiguration;
              import org.apache.commons.configuration2.convert.DefaultListDelimiterHandler;
              import org.apache.commons.configuration2.convert.DisabledListDelimiterHandler;

              class Settings {
                  void configure(LegacyConfiguration config, boolean disabled) {
                      config.setListDelimiterHandler(disabled ? DisabledListDelimiterHandler.INSTANCE : new DefaultListDelimiterHandler(','));
                      config.setListDelimiterHandler(disabled ? DisabledListDelimiterHandler.INSTANCE : new DefaultListDelimiterHandler(';'));
                  }
              }
              """
          )
        );
    }

    @Nested
    class NoChange {

        @Test
        void methodOfOtherClass() {
            rewriteRun(
              //language=java
              java(
                """
                  import org.apache.commons.configuration2.BaseConfiguration;

                  class Settings {
                      BaseConfiguration config;

                      void setListDelimiter(char delimiter) {
                      }

                      void configure() {
                          setListDelimiter(';');
                      }
                  }
                  """
              )
            );
        }
    }
}
