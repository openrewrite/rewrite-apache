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

class MigrateFileBasedConfigurationsTest implements RewriteTest {

    /// The package move leaves references to the `FileConfiguration` interface of 1.x, which 2.x doesn't have.
    @Override
    public void defaults(RecipeSpec spec) {
        spec
          .parser(JavaParser.fromJavaVersion()
            .classpathFromResources(new InMemoryExecutionContext(), "commons-configuration2")
            //language=java
            .dependsOn(
              """
                package org.apache.commons.configuration2;
                import org.apache.commons.configuration2.ex.ConfigurationException;
                public interface FileConfiguration extends FileBasedConfiguration {
                    void load(String fileName) throws ConfigurationException;
                    void save() throws ConfigurationException;
                    void save(String fileName) throws ConfigurationException;
                }
                """
            ))
          .recipe(new MigrateFileBasedConfigurations());
    }

    @DocumentExample
    @Test
    void emptyConfiguration() {
        rewriteRun(
          //language=java
          java(
            """
              import org.apache.commons.configuration2.PropertiesConfiguration;

              class Backend {
                  PropertiesConfiguration configure(String host) {
                      PropertiesConfiguration config = new PropertiesConfiguration();
                      config.setProperty("host", host);
                      return config;
                  }
              }
              """,
            """
              import org.apache.commons.configuration2.PropertiesConfiguration;
              import org.apache.commons.configuration2.convert.DefaultListDelimiterHandler;

              class Backend {
                  PropertiesConfiguration configure(String host) {
                      PropertiesConfiguration config = new PropertiesConfiguration();
                      config.setListDelimiterHandler(new DefaultListDelimiterHandler(','));
                      config.setProperty("host", host);
                      return config;
                  }
              }
              """
          )
        );
    }

    @Test
    void emptyConfigurationHeldAsInterface() {
        rewriteRun(
          //language=java
          java(
            """
              import org.apache.commons.configuration2.Configuration;
              import org.apache.commons.configuration2.PropertiesConfiguration;

              class Backend {
                  Configuration configure() {
                      Configuration config = new PropertiesConfiguration();
                      return config;
                  }
              }
              """,
            """
              import org.apache.commons.configuration2.Configuration;
              import org.apache.commons.configuration2.PropertiesConfiguration;
              import org.apache.commons.configuration2.convert.DefaultListDelimiterHandler;

              class Backend {
                  Configuration configure() {
                      Configuration config = new PropertiesConfiguration();
                      ((PropertiesConfiguration) config).setListDelimiterHandler(new DefaultListDelimiterHandler(','));
                      return config;
                  }
              }
              """
          )
        );
    }

    @Test
    void emptyConfigurationAssignedToField() {
        rewriteRun(
          //language=java
          java(
            """
              import org.apache.commons.configuration2.XMLConfiguration;

              class Backend {
                  final XMLConfiguration config;

                  Backend() {
                      this.config = new XMLConfiguration();
                  }
              }
              """,
            """
              import org.apache.commons.configuration2.XMLConfiguration;
              import org.apache.commons.configuration2.convert.DefaultListDelimiterHandler;

              class Backend {
                  final XMLConfiguration config;

                  Backend() {
                      this.config = new XMLConfiguration();
                      this.config.setListDelimiterHandler(new DefaultListDelimiterHandler(','));
                  }
              }
              """
          )
        );
    }

    @Test
    void loadAndSaveGivenFile() {
        rewriteRun(
          //language=java
          java(
            """
              import org.apache.commons.configuration2.FileConfiguration;
              import org.apache.commons.configuration2.ex.ConfigurationException;

              class Settings {
                  void copy(FileConfiguration config, String from, String to) throws ConfigurationException {
                      config.load(from);
                      config.save(to);
                  }
              }
              """,
            """
              import org.apache.commons.configuration2.FileConfiguration;
              import org.apache.commons.configuration2.ex.ConfigurationException;
              import org.apache.commons.configuration2.io.FileHandler;

              class Settings {
                  void copy(FileConfiguration config, String from, String to) throws ConfigurationException {
                      new FileHandler(config).load(from);
                      new FileHandler(config).save(to);
                  }
              }
              """
          )
        );
    }

    @Nested
    class NoChange {

        @Test
        void listDelimiterHandlerSet() {
            rewriteRun(
              //language=java
              java(
                """
                  import org.apache.commons.configuration2.PropertiesConfiguration;
                  import org.apache.commons.configuration2.convert.DisabledListDelimiterHandler;

                  class Backend {
                      PropertiesConfiguration configure() {
                          PropertiesConfiguration config = new PropertiesConfiguration();
                          config.setListDelimiterHandler(DisabledListDelimiterHandler.INSTANCE);
                          return config;
                      }
                  }
                  """
              )
            );
        }

        @Test
        void emptyConfigurationInFieldInitializer() {
            rewriteRun(
              //language=java
              java(
                """
                  import org.apache.commons.configuration2.PropertiesConfiguration;

                  class Backend {
                      final PropertiesConfiguration config = new PropertiesConfiguration();
                  }
                  """
              )
            );
        }

        @Test
        void saveFieldWithoutLocation() {
            rewriteRun(
              //language=java
              java(
                """
                  import org.apache.commons.configuration2.FileConfiguration;
                  import org.apache.commons.configuration2.ex.ConfigurationException;

                  class Settings {
                      FileConfiguration config;

                      void save() throws ConfigurationException {
                          config.save();
                      }
                  }
                  """
              )
            );
        }
    }
}
