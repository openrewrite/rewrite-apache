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
package org.openrewrite.apache.cassandra;

import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.openrewrite.DocumentExample;
import org.openrewrite.InMemoryExecutionContext;
import org.openrewrite.java.JavaParser;
import org.openrewrite.test.RecipeSpec;
import org.openrewrite.test.RewriteTest;

import static org.openrewrite.java.Assertions.java;

class ReorderCodecNotFoundCatchTest implements RewriteTest {
    @Override
    public void defaults(RecipeSpec spec) {
        spec
                .parser(JavaParser.fromJavaVersion().classpathFromResources(new InMemoryExecutionContext(), "java-driver-core-4"))
                .recipe(new ReorderCodecNotFoundCatch());
    }

    @DocumentExample
    @Test
    void codecNotFoundCaughtBeforeDriverException() {
        rewriteRun(
                //language=java
                java(
                        """
                                import com.datastax.oss.driver.api.core.CqlSession;
                                import com.datastax.oss.driver.api.core.DriverException;
                                import com.datastax.oss.driver.api.core.type.codec.CodecNotFoundException;

                                class A {
                                    void run(CqlSession session) {
                                        try {
                                            session.execute("SELECT 1");
                                        } catch (DriverException e) {
                                            System.out.println("driver");
                                        } catch (CodecNotFoundException e) {
                                            System.out.println("codec");
                                        }
                                    }
                                }
                                """,
                        """
                                import com.datastax.oss.driver.api.core.CqlSession;
                                import com.datastax.oss.driver.api.core.DriverException;
                                import com.datastax.oss.driver.api.core.type.codec.CodecNotFoundException;

                                class A {
                                    void run(CqlSession session) {
                                        try {
                                            session.execute("SELECT 1");
                                        } catch (CodecNotFoundException e) {
                                            System.out.println("codec");
                                        } catch (DriverException e) {
                                            System.out.println("driver");
                                        }
                                    }
                                }
                                """
                )
        );
    }

    @Test
    void codecNotFoundAfterAnUnrelatedCatch() {
        rewriteRun(
                //language=java
                java(
                        """
                                import com.datastax.oss.driver.api.core.CqlSession;
                                import com.datastax.oss.driver.api.core.DriverException;
                                import com.datastax.oss.driver.api.core.type.codec.CodecNotFoundException;

                                class A {
                                    void run(CqlSession session) {
                                        try {
                                            session.execute("SELECT 1");
                                        } catch (DriverException e) {
                                            System.out.println("driver");
                                        } catch (IllegalArgumentException e) {
                                            System.out.println("argument");
                                        } catch (CodecNotFoundException e) {
                                            System.out.println("codec");
                                        }
                                    }
                                }
                                """,
                        """
                                import com.datastax.oss.driver.api.core.CqlSession;
                                import com.datastax.oss.driver.api.core.DriverException;
                                import com.datastax.oss.driver.api.core.type.codec.CodecNotFoundException;

                                class A {
                                    void run(CqlSession session) {
                                        try {
                                            session.execute("SELECT 1");
                                        } catch (CodecNotFoundException e) {
                                            System.out.println("codec");
                                        } catch (DriverException e) {
                                            System.out.println("driver");
                                        } catch (IllegalArgumentException e) {
                                            System.out.println("argument");
                                        }
                                    }
                                }
                                """
                )
        );
    }

    @Test
    void multiCatchOfCodecNotFound() {
        rewriteRun(
                //language=java
                java(
                        """
                                import com.datastax.oss.driver.api.core.CqlSession;
                                import com.datastax.oss.driver.api.core.DriverException;
                                import com.datastax.oss.driver.api.core.type.codec.CodecNotFoundException;

                                class A {
                                    void run(CqlSession session) {
                                        try {
                                            session.execute("SELECT 1");
                                        } catch (DriverException e) {
                                            System.out.println("driver");
                                        } catch (CodecNotFoundException | IllegalStateException e) {
                                            System.out.println("codec");
                                        }
                                    }
                                }
                                """,
                        """
                                import com.datastax.oss.driver.api.core.CqlSession;
                                import com.datastax.oss.driver.api.core.DriverException;
                                import com.datastax.oss.driver.api.core.type.codec.CodecNotFoundException;

                                class A {
                                    void run(CqlSession session) {
                                        try {
                                            session.execute("SELECT 1");
                                        } catch (CodecNotFoundException | IllegalStateException e) {
                                            System.out.println("codec");
                                        } catch (DriverException e) {
                                            System.out.println("driver");
                                        }
                                    }
                                }
                                """
                )
        );
    }

    @Test
    void removeCodecNotFoundFromMultiCatchWithDriverException() {
        rewriteRun(
                //language=java
                java(
                        """
                                import com.datastax.oss.driver.api.core.CqlSession;
                                import com.datastax.oss.driver.api.core.DriverException;
                                import com.datastax.oss.driver.api.core.type.codec.CodecNotFoundException;

                                class A {
                                    void run(CqlSession session) {
                                        try {
                                            session.execute("SELECT 1");
                                        } catch (DriverException | CodecNotFoundException e) {
                                            System.out.println(e.getMessage());
                                        }
                                    }
                                }
                                """,
                        """
                                import com.datastax.oss.driver.api.core.CqlSession;
                                import com.datastax.oss.driver.api.core.DriverException;

                                class A {
                                    void run(CqlSession session) {
                                        try {
                                            session.execute("SELECT 1");
                                        } catch (DriverException e) {
                                            System.out.println(e.getMessage());
                                        }
                                    }
                                }
                                """
                )
        );
    }

    @Test
    void removeCodecNotFoundFromLongerMultiCatch() {
        rewriteRun(
                //language=java
                java(
                        """
                                import com.datastax.oss.driver.api.core.CqlSession;
                                import com.datastax.oss.driver.api.core.DriverException;
                                import com.datastax.oss.driver.api.core.type.codec.CodecNotFoundException;

                                class A {
                                    void run(CqlSession session) {
                                        try {
                                            session.execute("SELECT 1");
                                        } catch (CodecNotFoundException | DriverException | IllegalStateException e) {
                                            System.out.println("failed");
                                        }
                                    }
                                }
                                """,
                        """
                                import com.datastax.oss.driver.api.core.CqlSession;
                                import com.datastax.oss.driver.api.core.DriverException;

                                class A {
                                    void run(CqlSession session) {
                                        try {
                                            session.execute("SELECT 1");
                                        } catch (DriverException | IllegalStateException e) {
                                            System.out.println("failed");
                                        }
                                    }
                                }
                                """
                )
        );
    }

    @Nested
    class NoChange {
        @Test
        void alreadyInTheRightOrder() {
            rewriteRun(
                    //language=java
                    java(
                            """
                                    import com.datastax.oss.driver.api.core.CqlSession;
                                    import com.datastax.oss.driver.api.core.DriverException;
                                    import com.datastax.oss.driver.api.core.type.codec.CodecNotFoundException;

                                    class A {
                                        void run(CqlSession session) {
                                            try {
                                                session.execute("SELECT 1");
                                            } catch (CodecNotFoundException e) {
                                                System.out.println("codec");
                                            } catch (DriverException e) {
                                                System.out.println("driver");
                                            }
                                        }
                                    }
                                    """
                    )
            );
        }
    }
}
