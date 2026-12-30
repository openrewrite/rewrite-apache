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
import org.openrewrite.groovy.GroovyParser;
import org.openrewrite.java.JavaParser;
import org.openrewrite.kotlin.KotlinParser;
import org.openrewrite.test.RecipeSpec;
import org.openrewrite.test.RewriteTest;

import static org.openrewrite.groovy.Assertions.groovy;
import static org.openrewrite.java.Assertions.java;
import static org.openrewrite.java.Assertions.mavenProject;
import static org.openrewrite.kotlin.Assertions.kotlin;
import static org.openrewrite.maven.Assertions.pomXml;

class ReplaceDeprecatedMethodsTest implements RewriteTest {

    @Override
    public void defaults(RecipeSpec spec) {
        spec
          .parser(JavaParser.fromJavaVersion().classpathFromResources(new InMemoryExecutionContext(), "commons-configuration2"))
          .parser(KotlinParser.builder().classpathFromResources(new InMemoryExecutionContext(), "commons-configuration2"))
          .recipeFromResources("org.openrewrite.apache.commons.configuration2.ReplaceDeprecatedMethods");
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
    void assignment() {
        rewriteRun(
          java(
            """
              import org.apache.commons.configuration2.interpol.EnvironmentLookup;
              import org.apache.commons.configuration2.interpol.Lookup;

              class Test {
                  Lookup lookup;

                  Test() {
                      this.lookup = new EnvironmentLookup();
                  }
              }
              """,
            """
              import org.apache.commons.configuration2.interpol.DefaultLookups;
              import org.apache.commons.configuration2.interpol.Lookup;

              class Test {
                  Lookup lookup;

                  Test() {
                      this.lookup = DefaultLookups.ENVIRONMENT.getLookup();
                  }
              }
              """
          )
        );
    }

    @Test
    void kotlinLookups() {
        rewriteRun(
          kotlin(
            """
              import org.apache.commons.configuration2.interpol.ConfigurationInterpolator
              import org.apache.commons.configuration2.interpol.EnvironmentLookup

              class Test {
                  fun register(interpolator: ConfigurationInterpolator) {
                      interpolator.registerLookup("env", EnvironmentLookup())
                  }
              }
              """,
            """
              import org.apache.commons.configuration2.interpol.ConfigurationInterpolator
              import org.apache.commons.configuration2.interpol.DefaultLookups

              class Test {
                  fun register(interpolator: ConfigurationInterpolator) {
                      interpolator.registerLookup("env", DefaultLookups.ENVIRONMENT.getLookup())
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
    void overriddenDataSource() {
        rewriteRun(
          java(
            """
              import org.apache.commons.configuration2.DatabaseConfiguration;

              import javax.sql.DataSource;

              class TenantConfiguration extends DatabaseConfiguration {
                  DataSource tenant;

                  @Override
                  public DataSource getDatasource() {
                      return tenant == null ? super.getDatasource() : tenant;
                  }

                  static DataSource dataSource(DatabaseConfiguration configuration, TenantConfiguration tenant) {
                      return configuration == null ? tenant.getDatasource() : configuration.getDatasource();
                  }
              }
              """,
            """
              import org.apache.commons.configuration2.DatabaseConfiguration;

              import javax.sql.DataSource;

              class TenantConfiguration extends DatabaseConfiguration {
                  DataSource tenant;

                  @Override
                  public DataSource getDataSource() {
                      return tenant == null ? super.getDataSource() : tenant;
                  }

                  static DataSource dataSource(DatabaseConfiguration configuration, TenantConfiguration tenant) {
                      return configuration == null ? tenant.getDataSource() : configuration.getDataSource();
                  }
              }
              """
          )
        );
    }

    @Test
    void blankLinesBefore() {
        rewriteRun(
          mavenProject("app",
            pomXml(
              """
                <project>
                    <groupId>com.example</groupId>
                    <artifactId>app</artifactId>
                    <version>1</version>
                    <dependencies>
                        <dependency>
                            <groupId>org.apache.commons</groupId>
                            <artifactId>commons-configuration2</artifactId>
                            <version>2.15.1</version>
                        </dependency>
                    </dependencies>
                </project>
                """
            ),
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
              mavenProject("app",
                pomXml(
                  """
                    <project>
                        <groupId>com.example</groupId>
                        <artifactId>app</artifactId>
                        <version>1</version>
                        <dependencies>
                            <dependency>
                                <groupId>org.apache.commons</groupId>
                                <artifactId>commons-configuration2</artifactId>
                                <version>2.7</version>
                            </dependency>
                        </dependencies>
                    </project>
                    """
                ),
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

        @Test
        void kotlinExtensionFunctionExpectingEnvironmentLookup() {
            rewriteRun(
              kotlin(
                """
                  import org.apache.commons.configuration2.interpol.EnvironmentLookup
                  import org.apache.commons.configuration2.interpol.Lookup

                  fun Lookup.orElse(fallback: EnvironmentLookup, key: String) = lookup(key) ?: fallback.lookup(key)

                  class Test {
                      fun find(lookup: Lookup) {
                          lookup.orElse(EnvironmentLookup(), "key")
                      }
                  }
                  """
              )
            );
        }

        @Test
        void kotlinSmartCastAfterAssignment() {
            rewriteRun(
              kotlin(
                """
                  import org.apache.commons.configuration2.interpol.EnvironmentLookup
                  import org.apache.commons.configuration2.interpol.Lookup

                  fun home(): String? {
                      var lookup: Lookup
                      lookup = EnvironmentLookup()
                      return lookup.lookup("HOME")
                  }
                  """
              )
            );
        }

        @Test
        void groovyScriptReturn() {
            rewriteRun(
              spec -> spec.parser(GroovyParser.builder()
                .classpath(JavaParser.dependenciesFromResources(new InMemoryExecutionContext(), "commons-configuration2"))),
              groovy(
                """
                  import org.apache.commons.configuration2.interpol.EnvironmentLookup

                  return new EnvironmentLookup()
                  """
              )
            );
        }

        @Test
        void expectsObject() {
            rewriteRun(
              java(
                """
                  import org.apache.commons.configuration2.interpol.EnvironmentLookup;

                  import java.util.Set;

                  class Test {
                      void register(Set<Object> lookups) {
                          lookups.add(new EnvironmentLookup());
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
                  import org.apache.commons.configuration2.interpol.Lookup;

                  class Test {
                      Lookup lookup = new EnvironmentLookup();

                      String home() {
                          return ((EnvironmentLookup) lookup).lookup("HOME");
                      }
                  }
                  """
              )
            );
        }

        @Test
        void instanceOfSystemPropertiesLookup() {
            rewriteRun(
              java(
                """
                  import org.apache.commons.configuration2.interpol.Lookup;
                  import org.apache.commons.configuration2.interpol.SystemPropertiesLookup;

                  class Test {
                      Lookup lookup = new SystemPropertiesLookup();

                      boolean isSystem() {
                          return lookup instanceof SystemPropertiesLookup;
                      }
                  }
                  """
              )
            );
        }

        @Test
        void overridesBothDataSourceGetters() {
            rewriteRun(
              java(
                """
                  import org.apache.commons.configuration2.DatabaseConfiguration;

                  import javax.sql.DataSource;

                  class TenantConfiguration extends DatabaseConfiguration {
                      DataSource tenant;

                      @Override
                      public DataSource getDatasource() {
                          return tenant;
                      }

                      @Override
                      public DataSource getDataSource() {
                          return tenant;
                      }
                  }
                  """
              )
            );
        }

        @Test
        void lambdaReturningEnvironmentLookup() {
            rewriteRun(
              java(
                """
                  import org.apache.commons.configuration2.interpol.EnvironmentLookup;
                  import org.apache.commons.configuration2.interpol.Lookup;

                  import java.util.function.Supplier;

                  class Test {
                      Lookup lookup() {
                          Supplier<EnvironmentLookup> supplier = () -> {
                              return new EnvironmentLookup();
                          };
                          return supplier.get();
                      }
                  }
                  """
              )
            );
        }

        @Test
        void anonymousSubclass() {
            rewriteRun(
              java(
                """
                  import org.apache.commons.configuration2.interpol.EnvironmentLookup;
                  import org.apache.commons.configuration2.interpol.Lookup;

                  class Test {
                      Lookup lookup = new EnvironmentLookup() {
                          @Override
                          public String lookup(String key) {
                              return super.lookup(key.toUpperCase());
                          }
                      };
                  }
                  """
              )
            );
        }
    }
}
