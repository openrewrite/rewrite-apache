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

    @DocumentExample
    @Test
    void replaceDeprecatedMethods() {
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
                import org.apache.commons.configuration2.DatabaseConfiguration;
                import org.apache.commons.configuration2.PropertiesConfigurationLayout;
                import org.apache.commons.configuration2.interpol.EnvironmentLookup;

                import javax.sql.DataSource;

                class Test {
                    DataSource dataSource(DatabaseConfiguration configuration) {
                        configuration.getInterpolator().registerLookup("env", new EnvironmentLookup());
                        return configuration.getDatasource();
                    }

                    int lines(PropertiesConfigurationLayout layout) {
                        return layout.getBlancLinesBefore("key");
                    }
                }
                """,
              """
                import org.apache.commons.configuration2.DatabaseConfiguration;
                import org.apache.commons.configuration2.PropertiesConfigurationLayout;
                import org.apache.commons.configuration2.interpol.DefaultLookups;

                import javax.sql.DataSource;

                class Test {
                    DataSource dataSource(DatabaseConfiguration configuration) {
                        configuration.getInterpolator().registerLookup("env", DefaultLookups.ENVIRONMENT.getLookup());
                        return configuration.getDataSource();
                    }

                    int lines(PropertiesConfigurationLayout layout) {
                        return layout.getBlankLinesBefore("key");
                    }
                }
                """
            )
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
    void dataSourceGetter() {
        rewriteRun(
          //language=java
          java(
            """
              import org.apache.commons.configuration2.DatabaseConfiguration;

              import javax.sql.DataSource;

              class Test {
                  DataSource source(DatabaseConfiguration configuration) {
                      return configuration.getDatasource();
                  }
              }
              """,
            """
              import org.apache.commons.configuration2.DatabaseConfiguration;

              import javax.sql.DataSource;

              class Test {
                  DataSource source(DatabaseConfiguration configuration) {
                      return configuration.getDataSource();
                  }
              }
              """
          )
        );
    }

    @Nested
    class Version2_8 {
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
                                <version>2.8.0</version>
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

        /// `getBlankLinesBefore` was added in Commons Configuration 2.8.
        @Test
        void noChangeBefore28() {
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
    }
}
