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
package org.openrewrite.apache.httpclient5;

import org.junit.jupiter.api.Test;
import org.openrewrite.DocumentExample;
import org.openrewrite.InMemoryExecutionContext;
import org.openrewrite.java.JavaParser;
import org.openrewrite.test.RecipeQualityValidation;
import org.openrewrite.test.RecipeSpec;
import org.openrewrite.test.RewriteTest;

import static org.openrewrite.java.Assertions.java;

class MigrateDefaultHttpRequestRetryHandlerTest implements RewriteTest {

    @Override
    public void defaults(RecipeSpec spec) {
        spec
                .parser(JavaParser.fromJavaVersion().classpathFromResources(new InMemoryExecutionContext(),
                        "httpclient-4",
                        "httpcore-4",
                        "httpclient5",
                        "httpcore5"))
                .recipeFromResources("org.openrewrite.apache.httpclient5.UpgradeApacheHttpClient_5")
                // ChangeMethodName keeps HttpClient 4's HttpRequestRetryHandler as the parameter type of setRetryStrategy
                .recipeQualityValidation(RecipeQualityValidation.builder().parserTypedTrees(false).build());
    }

    @DocumentExample
    @Test
    void defaultConstructorKeepsThreeRetries() {
        rewriteRun(
                //language=java
                java(
                        """
                                import org.apache.http.impl.client.CloseableHttpClient;
                                import org.apache.http.impl.client.DefaultHttpRequestRetryHandler;
                                import org.apache.http.impl.client.HttpClients;

                                class A {
                                    CloseableHttpClient open() {
                                        return HttpClients.custom()
                                            .setRetryHandler(new DefaultHttpRequestRetryHandler())
                                            .build();
                                    }
                                }
                                """,
                        """
                                import org.apache.hc.client5.http.impl.DefaultHttpRequestRetryStrategy;
                                import org.apache.hc.client5.http.impl.classic.CloseableHttpClient;
                                import org.apache.hc.client5.http.impl.classic.HttpClients;
                                import org.apache.hc.core5.util.TimeValue;

                                class A {
                                    CloseableHttpClient open() {
                                        return HttpClients.custom()
                                            .setRetryStrategy(new DefaultHttpRequestRetryStrategy(3, TimeValue.ofSeconds(1L)))
                                            .build();
                                    }
                                }
                                """
                )
        );
    }

    @Test
    void retryCountConstructor() {
        rewriteRun(
                //language=java
                java(
                        """
                                import org.apache.http.impl.client.DefaultHttpRequestRetryHandler;
                                import org.apache.http.impl.client.HttpClientBuilder;
                                import org.apache.http.impl.client.StandardHttpRequestRetryHandler;

                                class A {
                                    static final int RETRIES = 5;

                                    void configure(HttpClientBuilder builder, HttpClientBuilder other) {
                                        builder.setRetryHandler(new DefaultHttpRequestRetryHandler(RETRIES, false));
                                        other.setRetryHandler(new StandardHttpRequestRetryHandler(2, true));
                                    }
                                }
                                """,
                        """
                                import org.apache.hc.client5.http.impl.DefaultHttpRequestRetryStrategy;
                                import org.apache.hc.client5.http.impl.classic.HttpClientBuilder;
                                import org.apache.hc.core5.util.TimeValue;

                                class A {
                                    static final int RETRIES = 5;

                                    void configure(HttpClientBuilder builder, HttpClientBuilder other) {
                                        builder.setRetryStrategy(new DefaultHttpRequestRetryStrategy(RETRIES, TimeValue.ofSeconds(1L)));
                                        other.setRetryStrategy(new DefaultHttpRequestRetryStrategy(2, TimeValue.ofSeconds(1L)));
                                    }
                                }
                                """
                )
        );
    }

    @Test
    void instanceConstantAndDeclaredType() {
        rewriteRun(
                //language=java
                java(
                        """
                                import org.apache.http.impl.client.DefaultHttpRequestRetryHandler;
                                import org.apache.http.impl.client.HttpClientBuilder;

                                class A {
                                    void configure(HttpClientBuilder builder) {
                                        DefaultHttpRequestRetryHandler retryHandler = DefaultHttpRequestRetryHandler.INSTANCE;
                                        builder.setRetryHandler(retryHandler);
                                    }
                                }
                                """,
                        """
                                import org.apache.hc.client5.http.impl.DefaultHttpRequestRetryStrategy;
                                import org.apache.hc.client5.http.impl.classic.HttpClientBuilder;
                                import org.apache.hc.core5.util.TimeValue;

                                class A {
                                    void configure(HttpClientBuilder builder) {
                                        DefaultHttpRequestRetryStrategy retryHandler = new DefaultHttpRequestRetryStrategy(3, TimeValue.ofSeconds(1L));
                                        builder.setRetryStrategy(retryHandler);
                                    }
                                }
                                """
                )
        );
    }

    @Test
    void anonymousSubclassKeepsItsRetryLogic() {
        rewriteRun(
                // Own retry logic has no HttpClient 5 counterpart to map to, so it is kept for the compiler to point out
                spec -> spec.recipeQualityValidation(RecipeQualityValidation.builder().parserTypedTrees(false).compilableOutput(false).build()),
                //language=java
                java(
                        """
                                import org.apache.http.impl.client.DefaultHttpRequestRetryHandler;
                                import org.apache.http.impl.client.HttpClientBuilder;
                                import org.apache.http.protocol.HttpContext;

                                import java.io.IOException;

                                class A {
                                    void configure(HttpClientBuilder builder) {
                                        builder.setRetryHandler(new DefaultHttpRequestRetryHandler(5, false) {
                                            @Override
                                            public boolean retryRequest(IOException exception, int executionCount, HttpContext context) {
                                                return executionCount < 2;
                                            }
                                        });
                                    }
                                }
                                """,
                        """
                                import org.apache.hc.client5.http.impl.DefaultHttpRequestRetryStrategy;
                                import org.apache.hc.client5.http.impl.classic.HttpClientBuilder;
                                import org.apache.hc.core5.http.protocol.HttpContext;

                                import java.io.IOException;

                                class A {
                                    void configure(HttpClientBuilder builder) {
                                        builder.setRetryStrategy(new DefaultHttpRequestRetryStrategy(5, false) {
                                            @Override
                                            public boolean retryRequest(IOException exception, int executionCount, HttpContext context) {
                                                return executionCount < 2;
                                            }
                                        });
                                    }
                                }
                                """
                )
        );
    }

    @Test
    void staticImportOfInstance() {
        rewriteRun(
                //language=java
                java(
                        """
                                import org.apache.http.impl.client.HttpClientBuilder;

                                import static org.apache.http.impl.client.DefaultHttpRequestRetryHandler.INSTANCE;

                                class A {
                                    void configure(HttpClientBuilder builder) {
                                        builder.setRetryHandler(INSTANCE);
                                    }
                                }
                                """,
                        """
                                import org.apache.hc.client5.http.impl.DefaultHttpRequestRetryStrategy;
                                import org.apache.hc.client5.http.impl.classic.HttpClientBuilder;
                                import org.apache.hc.core5.util.TimeValue;

                                class A {
                                    void configure(HttpClientBuilder builder) {
                                        builder.setRetryStrategy(new DefaultHttpRequestRetryStrategy(3, TimeValue.ofSeconds(1L)));
                                    }
                                }
                                """
                )
        );
    }

    @Test
    void staticImportOfInstanceInheritedByStandardHandler() {
        rewriteRun(
                //language=java
                java(
                        """
                                import org.apache.http.impl.client.HttpClientBuilder;

                                import static org.apache.http.impl.client.StandardHttpRequestRetryHandler.INSTANCE;

                                class A {
                                    void configure(HttpClientBuilder builder) {
                                        builder.setRetryHandler(INSTANCE);
                                    }
                                }
                                """,
                        """
                                import org.apache.hc.client5.http.impl.DefaultHttpRequestRetryStrategy;
                                import org.apache.hc.client5.http.impl.classic.HttpClientBuilder;
                                import org.apache.hc.core5.util.TimeValue;

                                class A {
                                    void configure(HttpClientBuilder builder) {
                                        builder.setRetryStrategy(new DefaultHttpRequestRetryStrategy(3, TimeValue.ofSeconds(1L)));
                                    }
                                }
                                """
                )
        );
    }

    @Test
    void instanceInheritedByStandardHandler() {
        rewriteRun(
                //language=java
                java(
                        """
                                import org.apache.http.impl.client.HttpClientBuilder;
                                import org.apache.http.impl.client.StandardHttpRequestRetryHandler;

                                class A {
                                    void configure(HttpClientBuilder builder) {
                                        builder.setRetryHandler(StandardHttpRequestRetryHandler.INSTANCE);
                                    }
                                }
                                """,
                        """
                                import org.apache.hc.client5.http.impl.DefaultHttpRequestRetryStrategy;
                                import org.apache.hc.client5.http.impl.classic.HttpClientBuilder;
                                import org.apache.hc.core5.util.TimeValue;

                                class A {
                                    void configure(HttpClientBuilder builder) {
                                        builder.setRetryStrategy(new DefaultHttpRequestRetryStrategy(3, TimeValue.ofSeconds(1L)));
                                    }
                                }
                                """
                )
        );
    }
}
