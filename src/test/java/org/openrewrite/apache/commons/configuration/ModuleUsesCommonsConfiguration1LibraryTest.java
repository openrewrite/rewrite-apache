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
                """,
              """
                package org.example.config;
                public class Config {
                    public static org.apache.commons.configuration.Configuration getInstance() {
                        return null;
                    }
                }
                """,
              """
                package org.example.pool;
                public class ClusterPool {
                    public static Object open(String path) throws org.apache.commons.configuration.ConfigurationException {
                        return null;
                    }
                }
                """,
              """
                package org.example.graph;
                public abstract class GraphRule {
                    protected GraphRule(org.apache.commons.configuration.Configuration configuration) {
                    }
                    public abstract String name();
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
    void configurationPassedToLibraryByOtherModule() {
        rewriteRun(
          mavenProject("store",
            //language=java
            java(
              """
                package org.example.store;

                import org.apache.commons.configuration.BaseConfiguration;

                public class StoreConfiguration extends BaseConfiguration {
                }
                """,
              """
                /*~~(This module exchanges Commons Configuration 1.x types with `org.example.store.StoreConfiguration`.)~~>*/package org.example.store;

                import org.apache.commons.configuration.BaseConfiguration;

                public class StoreConfiguration extends BaseConfiguration {
                }
                """
            )
          ),
          mavenProject("graph",
            //language=java
            java(
              """
                import org.example.graph.GraphFactory;
                import org.example.store.StoreConfiguration;

                class Graphs {
                    Object open() {
                        return GraphFactory.open(new StoreConfiguration());
                    }
                }
                """,
              """
                /*~~(This module exchanges Commons Configuration 1.x types with `org.example.graph.GraphFactory`.)~~>*/import org.example.graph.GraphFactory;
                import org.example.store.StoreConfiguration;

                class Graphs {
                    Object open() {
                        return GraphFactory.open(new StoreConfiguration());
                    }
                }
                """
            )
          )
        );
    }

    @Test
    void callsMethodOnWhatLibraryReturns() {
        rewriteRun(
          mavenProject("example",
            //language=java
            java(
              """
                import org.example.config.Config;

                class Paths {
                    String apiPath() {
                        return Config.getInstance().getString("api.path", "api");
                    }
                }
                """,
              """
                /*~~(This module exchanges Commons Configuration 1.x types with `org.example.config.Config`.)~~>*/import org.example.config.Config;

                class Paths {
                    String apiPath() {
                        return Config.getInstance().getString("api.path", "api");
                    }
                }
                """
            )
          )
        );
    }

    @Test
    void catchesWhatLibraryThrows() {
        rewriteRun(
          mavenProject("example",
            //language=java
            java(
              """
                import org.apache.commons.configuration.ConfigurationException;
                import org.example.pool.ClusterPool;

                class Clusters {
                    Object open(String path) {
                        try {
                            return ClusterPool.open(path);
                        } catch (ConfigurationException e) {
                            throw new IllegalStateException(e);
                        }
                    }
                }
                """,
              """
                /*~~(This module exchanges Commons Configuration 1.x types with `org.example.pool.ClusterPool`.)~~>*/import org.apache.commons.configuration.ConfigurationException;
                import org.example.pool.ClusterPool;

                class Clusters {
                    Object open(String path) {
                        try {
                            return ClusterPool.open(path);
                        } catch (ConfigurationException e) {
                            throw new IllegalStateException(e);
                        }
                    }
                }
                """
            )
          )
        );
    }

    @Test
    void anonymousSubclassOfLibraryClass() {
        rewriteRun(
          mavenProject("example",
            //language=java
            java(
              """
                import org.apache.commons.configuration.BaseConfiguration;
                import org.example.graph.GraphRule;

                class Rules {
                    static final GraphRule RULE = new GraphRule(new BaseConfiguration()) {
                        @Override
                        public String name() {
                            return "test";
                        }
                    };
                }
                """,
              """
                /*~~(This module exchanges Commons Configuration 1.x types with `org.example.graph.GraphRule`.)~~>*/import org.apache.commons.configuration.BaseConfiguration;
                import org.example.graph.GraphRule;

                class Rules {
                    static final GraphRule RULE = new GraphRule(new BaseConfiguration()) {
                        @Override
                        public String name() {
                            return "test";
                        }
                    };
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

        /// The constructor of an anonymous class takes what its supertype's does, and no class declaration names it.
        @Test
        void anonymousSubclassOfOwnClass() {
            rewriteRun(
              mavenProject("example",
                //language=java
                java(
                  """
                    import org.apache.commons.configuration.BaseConfiguration;
                    import org.apache.commons.configuration.Configuration;

                    class Realms {
                        static final Configuration CONFIGURATION = new BaseConfiguration();
                        static final Realm REALM = new Realm(CONFIGURATION) {
                            @Override
                            String name() {
                                return "test";
                            }
                        };
                    }

                    abstract class Realm {
                        Realm(Configuration configuration) {
                        }

                        abstract String name();
                    }
                    """
                )
              )
            );
        }
    }
}
