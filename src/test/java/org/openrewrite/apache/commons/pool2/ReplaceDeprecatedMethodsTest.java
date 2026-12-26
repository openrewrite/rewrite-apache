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
package org.openrewrite.apache.commons.pool2;

import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.openrewrite.DocumentExample;
import org.openrewrite.java.JavaParser;
import org.openrewrite.test.RecipeSpec;
import org.openrewrite.test.RewriteTest;
import org.openrewrite.test.SourceSpecs;

import static org.openrewrite.java.Assertions.*;
import static org.openrewrite.maven.Assertions.pomXml;

class ReplaceDeprecatedMethodsTest implements RewriteTest {

    @Override
    public void defaults(RecipeSpec spec) {
        spec
                .parser(JavaParser.fromJavaVersion().classpath("commons-pool2"))
                .recipeFromResources("org.openrewrite.apache.commons.pool2.ReplaceDeprecatedMethods");
    }

    private static SourceSpecs commonsPool(String version, SourceSpecs... sources) {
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
                                    <artifactId>commons-pool2</artifactId>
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
    void poolConfig() {
        rewriteRun(
                commonsPool("2.12.0",
                        java(
                                """
                                        import org.apache.commons.pool2.impl.GenericObjectPoolConfig;

                                        class Test {
                                            GenericObjectPoolConfig<String> config(long maxWait) {
                                                GenericObjectPoolConfig<String> config = new GenericObjectPoolConfig<>();
                                                config.setMaxTotal(8);
                                                config.setMaxWaitMillis(maxWait);
                                                config.setMinEvictableIdleTimeMillis(60000);
                                                config.setSoftMinEvictableIdleTimeMillis(-1);
                                                config.setTimeBetweenEvictionRunsMillis(30 * 1000L);
                                                config.setEvictorShutdownTimeoutMillis(1000);
                                                return config;
                                            }
                                        }
                                        """,
                                """
                                        import org.apache.commons.pool2.impl.GenericObjectPoolConfig;

                                        import java.time.Duration;

                                        class Test {
                                            GenericObjectPoolConfig<String> config(long maxWait) {
                                                GenericObjectPoolConfig<String> config = new GenericObjectPoolConfig<>();
                                                config.setMaxTotal(8);
                                                config.setMaxWait(Duration.ofMillis(maxWait));
                                                config.setMinEvictableIdleDuration(Duration.ofMillis(60000));
                                                config.setSoftMinEvictableIdleDuration(Duration.ofMillis(-1));
                                                config.setTimeBetweenEvictionRuns(Duration.ofMillis(30 * 1000L));
                                                config.setEvictorShutdownTimeout(Duration.ofMillis(1000));
                                                return config;
                                            }
                                        }
                                        """
                        )
                )
        );
    }

    @Test
    void pool() {
        rewriteRun(
                commonsPool("2.13.0",
                        java(
                                """
                                        import org.apache.commons.pool2.impl.AbandonedConfig;
                                        import org.apache.commons.pool2.impl.GenericObjectPool;

                                        class Test {
                                            String borrow(GenericObjectPool<String> pool, AbandonedConfig abandoned) throws Exception {
                                                pool.setMaxWaitMillis(100);
                                                pool.setMinEvictableIdleTimeMillis(200);
                                                pool.setSoftMinEvictableIdleTimeMillis(300);
                                                pool.setTimeBetweenEvictionRunsMillis(400);
                                                pool.setEvictorShutdownTimeoutMillis(500);
                                                abandoned.setRemoveAbandonedTimeout(60);
                                                return pool.borrowObject(1000);
                                            }
                                        }
                                        """,
                                """
                                        import org.apache.commons.pool2.impl.AbandonedConfig;
                                        import org.apache.commons.pool2.impl.GenericObjectPool;

                                        import java.time.Duration;

                                        class Test {
                                            String borrow(GenericObjectPool<String> pool, AbandonedConfig abandoned) throws Exception {
                                                pool.setMaxWait(Duration.ofMillis(100));
                                                pool.setMinEvictableIdleDuration(Duration.ofMillis(200));
                                                pool.setSoftMinEvictableIdleDuration(Duration.ofMillis(300));
                                                pool.setDurationBetweenEvictionRuns(Duration.ofMillis(400));
                                                pool.setEvictorShutdownTimeout(Duration.ofMillis(500));
                                                abandoned.setRemoveAbandonedTimeout(Duration.ofSeconds(60));
                                                return pool.borrowObject(Duration.ofMillis(1000));
                                            }
                                        }
                                        """
                        )
                )
        );
    }

    @Test
    void configSubclass() {
        rewriteRun(
                commonsPool("2.12.0",
                        java(
                                """
                                        import org.apache.commons.pool2.impl.GenericObjectPoolConfig;

                                        class CustomConfig extends GenericObjectPoolConfig<String> {
                                            CustomConfig() {
                                                setMinEvictableIdleTimeMillis(60000);
                                                setTimeBetweenEvictionRunsMillis(30000);
                                            }
                                        }
                                        """,
                                """
                                        import org.apache.commons.pool2.impl.GenericObjectPoolConfig;

                                        import java.time.Duration;

                                        class CustomConfig extends GenericObjectPoolConfig<String> {
                                            CustomConfig() {
                                                setMinEvictableIdleDuration(Duration.ofMillis(60000));
                                                setTimeBetweenEvictionRuns(Duration.ofMillis(30000));
                                            }
                                        }
                                        """
                        )
                )
        );
    }

    @Nested
    class NoChange {
        @Test
        void borrowObjectBefore213() {
            rewriteRun(
                    commonsPool("2.12.1",
                            java(
                                    """
                                            import org.apache.commons.pool2.impl.GenericObjectPool;

                                            class Test {
                                                String borrow(GenericObjectPool<String> pool) throws Exception {
                                                    return pool.borrowObject(1000);
                                                }
                                            }
                                            """
                            )
                    )
            );
        }

        @Test
        void before212() {
            rewriteRun(
                    commonsPool("2.11.1",
                            java(
                                    """
                                            import org.apache.commons.pool2.impl.GenericObjectPoolConfig;

                                            class Test {
                                                void configure(GenericObjectPoolConfig<String> config) {
                                                    config.setMinEvictableIdleTimeMillis(60000);
                                                }
                                            }
                                            """
                            )
                    )
            );
        }
    }
}
