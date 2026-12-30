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
package org.openrewrite.apache.commons.configuration2;

import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.openrewrite.DocumentExample;
import org.openrewrite.InMemoryExecutionContext;
import org.openrewrite.java.JavaParser;
import org.openrewrite.test.RecipeSpec;
import org.openrewrite.test.RewriteTest;
import org.openrewrite.test.SourceSpecs;

import static org.openrewrite.java.Assertions.java;
import static org.openrewrite.java.Assertions.mavenProject;
import static org.openrewrite.maven.Assertions.pomXml;

class ReplaceDeprecatedMethodsTest implements RewriteTest {

    @Override
    public void defaults(RecipeSpec spec) {
        spec
          .parser(JavaParser.fromJavaVersion().classpathFromResources(new InMemoryExecutionContext(), "commons-configuration2"))
          .recipeFromResources("org.openrewrite.apache.commons.configuration2.ReplaceDeprecatedMethods");
    }

    private static SourceSpecs commonsConfiguration(String version, SourceSpecs... sources) {
        SourceSpecs[] all = new SourceSpecs[sources.length + 1];
        all[0] = pomXml(
          """
            <project>
                <groupId>com.example</groupId>
                <artifactId>app</artifactId>
                <version>1</version>
                <dependencies>
                    <dependency>
                        <groupId>org.apache.commons</groupId>
                        <artifactId>commons-configuration2</artifactId>
                        <version>%s</version>
                    </dependency>
                </dependencies>
            </project>
            """.formatted(version));
        System.arraycopy(sources, 0, all, 1, sources.length);
        return mavenProject("app", all);
    }

    @DocumentExample
    @Test
    void defaultLookups() {
        rewriteRun(
          java(
            """
              import org.apache.commons.configuration2.interpol.ConfigurationInterpolator;
              import org.apache.commons.configuration2.interpol.EnvironmentLookup;
              import org.apache.commons.configuration2.interpol.Lookup;
              import org.apache.commons.configuration2.interpol.SystemPropertiesLookup;

              import java.util.Map;

              class Test {
                  void register(ConfigurationInterpolator interpolator, Map<String, Lookup> lookups) {
                      interpolator.registerLookup("env", new EnvironmentLookup());
                      Lookup system = new SystemPropertiesLookup();
                      interpolator.registerLookup("sys", system);
                      lookups.put("env", new EnvironmentLookup());
                  }

                  Lookup systemProperties() {
                      return new SystemPropertiesLookup();
                  }
              }
              """,
            """
              import org.apache.commons.configuration2.interpol.ConfigurationInterpolator;
              import org.apache.commons.configuration2.interpol.DefaultLookups;
              import org.apache.commons.configuration2.interpol.Lookup;

              import java.util.Map;

              class Test {
                  void register(ConfigurationInterpolator interpolator, Map<String, Lookup> lookups) {
                      interpolator.registerLookup("env", DefaultLookups.ENVIRONMENT.getLookup());
                      Lookup system = DefaultLookups.SYSTEM_PROPERTIES.getLookup();
                      interpolator.registerLookup("sys", system);
                      lookups.put("env", DefaultLookups.ENVIRONMENT.getLookup());
                  }

                  Lookup systemProperties() {
                      return DefaultLookups.SYSTEM_PROPERTIES.getLookup();
                  }
              }
              """
          )
        );
    }

    @Test
    void dataSource() {
        rewriteRun(
          java(
            """
              import org.apache.commons.configuration2.DatabaseConfiguration;

              import javax.sql.DataSource;

              class Test {
                  DataSource dataSource(DatabaseConfiguration configuration) {
                      return configuration.getDatasource();
                  }
              }
              """,
            """
              import org.apache.commons.configuration2.DatabaseConfiguration;

              import javax.sql.DataSource;

              class Test {
                  DataSource dataSource(DatabaseConfiguration configuration) {
                      return configuration.getDataSource();
                  }
              }
              """
          )
        );
    }

    @Test
    void blankLinesBefore() {
        rewriteRun(
          commonsConfiguration("2.15.1",
            java(
              """
                import org.apache.commons.configuration2.PropertiesConfigurationLayout;

                class Test {
                    int lines(PropertiesConfigurationLayout layout) {
                        layout.setBlancLinesBefore("key", 2);
                        return layout.getBlancLinesBefore("key");
                    }
                }
                """,
              """
                import org.apache.commons.configuration2.PropertiesConfigurationLayout;

                class Test {
                    int lines(PropertiesConfigurationLayout layout) {
                        layout.setBlankLinesBefore("key", 2);
                        return layout.getBlankLinesBefore("key");
                    }
                }
                """
            )
          )
        );
    }

    @Nested
    class NoChange {
        /// `getBlankLinesBefore` was added in Commons Configuration 2.8.
        @Test
        void blankLinesBefore28() {
            rewriteRun(
              commonsConfiguration("2.7",
                java(
                  """
                    import org.apache.commons.configuration2.PropertiesConfigurationLayout;

                    class Test {
                        int lines(PropertiesConfigurationLayout layout) {
                            return layout.getBlancLinesBefore("key");
                        }
                    }
                    """
                )
              )
            );
        }

        /// `DefaultLookups.ENVIRONMENT.getLookup()` is a `Lookup`, not an `EnvironmentLookup`.
        @Test
        void expectsEnvironmentLookup() {
            rewriteRun(
              java(
                """
                  import org.apache.commons.configuration2.interpol.EnvironmentLookup;

                  import java.util.Map;

                  class Test {
                      EnvironmentLookup lookup = new EnvironmentLookup();

                      void register(Map<String, EnvironmentLookup> lookups) {
                          lookups.put("env", new EnvironmentLookup());
                      }
                  }
                  """
              )
            );
        }

        /// From 2.4 on, `DefaultLookups.ENVIRONMENT.getLookup()` can't be cast to an `EnvironmentLookup`.
        @Test
        void castToEnvironmentLookup() {
            rewriteRun(
              java(
                """
                  import org.apache.commons.configuration2.interpol.EnvironmentLookup;

                  class Test {
                      String home() {
                          Object lookup = new EnvironmentLookup();
                          return ((EnvironmentLookup) lookup).lookup("HOME");
                      }
                  }
                  """
              )
            );
        }
    }
}
