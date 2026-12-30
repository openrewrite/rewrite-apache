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
import static org.openrewrite.java.Assertions.mavenProject;

class ModuleUsesCommonsConfiguration1LibraryTest implements RewriteTest {

    @Override
    public void defaults(RecipeSpec spec) {
        spec
          .parser(JavaParser.fromJavaVersion()
            .classpathFromResources(new InMemoryExecutionContext(), "commons-configuration-1", "commons-lang-2")
            //language=java
            .dependsOn(
              """
                package org.example.graph;
                public class GraphFactory {
                    public static Object open(org.apache.commons.configuration.Configuration configuration) {
                        return null;
                    }
                }
                """,
              """
                package org.example.metrics;
                public interface MetricsSink {
                    void init(org.apache.commons.configuration.SubsetConfiguration configuration);
                }
                """,
              """
                package org.example.config;
                public class DynamicConfiguration extends org.apache.commons.configuration.BaseConfiguration {
                }
                """
            ))
          .recipe(new ModuleUsesCommonsConfiguration1Library(null));
    }

    @DocumentExample
    @Test
    void callsLibrary() {
        rewriteRun(
          mavenProject("example",
            //language=java
            java(
              """
                import org.apache.commons.configuration.BaseConfiguration;
                import org.example.graph.GraphFactory;

                class Graphs {
                    Object open() {
                        return GraphFactory.open(new BaseConfiguration());
                    }
                }
                """,
              """
                /*~~(This module exchanges Commons Configuration 1.x types with `org.example.graph.GraphFactory`.)~~>*/import org.apache.commons.configuration.BaseConfiguration;
                import org.example.graph.GraphFactory;

                class Graphs {
                    Object open() {
                        return GraphFactory.open(new BaseConfiguration());
                    }
                }
                """
            )
          )
        );
    }

    @Test
    void overridesLibraryMethod() {
        rewriteRun(
          mavenProject("example",
            //language=java
            java(
              """
                import org.apache.commons.configuration.SubsetConfiguration;
                import org.example.metrics.MetricsSink;

                class LoggingSink implements MetricsSink {
                    @Override
                    public void init(SubsetConfiguration configuration) {
                    }
                }
                """,
              """
                /*~~(This module exchanges Commons Configuration 1.x types with `org.example.metrics.MetricsSink`.)~~>*/import org.apache.commons.configuration.SubsetConfiguration;
                import org.example.metrics.MetricsSink;

                class LoggingSink implements MetricsSink {
                    @Override
                    public void init(SubsetConfiguration configuration) {
                    }
                }
                """
            )
          )
        );
    }

    @Test
    void extendsLibraryConfiguration() {
        rewriteRun(
          mavenProject("example",
            //language=java
            java(
              """
                import org.example.config.DynamicConfiguration;

                class Settings extends DynamicConfiguration {
                }
                """,
              """
                /*~~(This module exchanges Commons Configuration 1.x types with `org.example.config.DynamicConfiguration`.)~~>*/import org.example.config.DynamicConfiguration;

                class Settings extends DynamicConfiguration {
                }
                """
            )
          )
        );
    }

    @Test
    void callsModuleCallingLibrary() {
        rewriteRun(
          mavenProject("store",
            //language=java
            java(
              """
                package org.example.store;

                import org.apache.commons.configuration.Configuration;
                import org.example.graph.GraphFactory;

                public class Store {
                    public static Object open(Configuration configuration) {
                        return GraphFactory.open(configuration);
                    }
                }
                """,
              """
                /*~~(This module exchanges Commons Configuration 1.x types with `org.example.graph.GraphFactory`.)~~>*/package org.example.store;

                import org.apache.commons.configuration.Configuration;
                import org.example.graph.GraphFactory;

                public class Store {
                    public static Object open(Configuration configuration) {
                        return GraphFactory.open(configuration);
                    }
                }
                """
            )
          ),
          mavenProject("application",
            //language=java
            java(
              """
                import org.apache.commons.configuration.BaseConfiguration;
                import org.example.store.Store;

                class Application {
                    Object store = Store.open(new BaseConfiguration());
                }
                """,
              """
                /*~~(This module exchanges Commons Configuration 1.x types with `org.example.store.Store`.)~~>*/import org.apache.commons.configuration.BaseConfiguration;
                import org.example.store.Store;

                class Application {
                    Object store = Store.open(new BaseConfiguration());
                }
                """
            )
          )
        );
    }

    @Test
    void invertMarking() {
        rewriteRun(
          spec -> spec.recipe(new ModuleUsesCommonsConfiguration1Library(true)),
          mavenProject("graph",
            //language=java
            java(
              """
                import org.apache.commons.configuration.BaseConfiguration;
                import org.example.graph.GraphFactory;

                class Graphs {
                    Object open() {
                        return GraphFactory.open(new BaseConfiguration());
                    }
                }
                """
            )
          ),
          mavenProject("settings",
            //language=java
            java(
              """
                import org.apache.commons.configuration.BaseConfiguration;

                class Settings {
                    BaseConfiguration configuration = new BaseConfiguration();
                }
                """,
              """
                /*~~(This module does not exchange Commons Configuration 1.x types with a library.)~~>*/import org.apache.commons.configuration.BaseConfiguration;

                class Settings {
                    BaseConfiguration configuration = new BaseConfiguration();
                }
                """
            )
          )
        );
    }

    @Nested
    class NoChange {

        @Test
        void callsOwnMethod() {
            rewriteRun(
              mavenProject("example",
                //language=java
                java(
                  """
                    import org.apache.commons.configuration.BaseConfiguration;
                    import org.apache.commons.configuration.Configuration;

                    class Settings {
                        Object open() {
                            return read(new BaseConfiguration());
                        }

                        Object read(Configuration configuration) {
                            return configuration.getProperty("name");
                        }
                    }
                    """
                )
              )
            );
        }

        @Test
        void libraryMethodTakingTypeVariable() {
            rewriteRun(
              mavenProject("example",
                //language=java
                java(
                  """
                    import org.apache.commons.configuration.Configuration;

                    import java.util.List;

                    class Settings {
                        void register(List<Configuration> configurations, Configuration configuration) {
                            configurations.add(configuration);
                        }
                    }
                    """
                )
              )
            );
        }
    }
}
