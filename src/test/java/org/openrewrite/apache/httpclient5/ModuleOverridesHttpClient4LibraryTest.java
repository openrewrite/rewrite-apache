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

import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.openrewrite.DocumentExample;
import org.openrewrite.InMemoryExecutionContext;
import org.openrewrite.java.JavaParser;
import org.openrewrite.test.RecipeSpec;
import org.openrewrite.test.RewriteTest;

import static org.openrewrite.java.Assertions.java;
import static org.openrewrite.java.Assertions.mavenProject;

class ModuleOverridesHttpClient4LibraryTest implements RewriteTest {

    @Override
    public void defaults(RecipeSpec spec) {
        spec
          .parser(JavaParser.fromJavaVersion()
            .classpathFromResources(new InMemoryExecutionContext(), "httpclient-4", "httpcore-4")
            .dependsOn(
              //language=java
              """
                package org.example.lib;

                import org.apache.http.client.config.RequestConfig;
                import org.apache.http.impl.client.CloseableHttpClient;
                import org.apache.http.impl.client.HttpClientBuilder;

                public class SessionManager {
                    public RequestConfig requestConfig() {
                        return RequestConfig.DEFAULT;
                    }

                    public CloseableHttpClient client() {
                        return null;
                    }

                    public void customize(HttpClientBuilder builder) {
                    }
                }
                """,
              //language=java
              """
                package org.example.lib;

                import org.apache.http.impl.client.CloseableHttpClient;

                public abstract class TracingHttpClient extends CloseableHttpClient {
                }
                """))
          .recipe(new ModuleOverridesHttpClient4Library(null));
    }

    @DocumentExample
    @Test
    void marksEveryFileOfModuleWithOverride() {
        rewriteRun(
          mavenProject("overriding",
            //language=java
            java(
              """
                import org.apache.http.client.config.RequestConfig;
                import org.example.lib.SessionManager;

                class CustomSessionManager extends SessionManager {
                    @Override
                    public RequestConfig requestConfig() {
                        return RequestConfig.custom().build();
                    }
                }
                """,
              """
                /*~~(This module overrides a library method that uses HttpClient 4.)~~>*/import org.apache.http.client.config.RequestConfig;
                import org.example.lib.SessionManager;

                class CustomSessionManager extends SessionManager {
                    @Override
                    public RequestConfig requestConfig() {
                        return RequestConfig.custom().build();
                    }
                }
                """
            ),
            //language=java
            java(
              """
                class Sibling {
                }
                """,
              """
                /*~~(This module overrides a library method that uses HttpClient 4.)~~>*/class Sibling {
                }
                """
            )
          ),
          mavenProject("other",
            //language=java
            java(
              """
                import org.apache.http.client.config.RequestConfig;

                class Other {
                    RequestConfig config = RequestConfig.DEFAULT;
                }
                """
            )
          )
        );
    }

    @Test
    void invertedMarksModuleWithoutOverride() {
        rewriteRun(
          spec -> spec.recipe(new ModuleOverridesHttpClient4Library(true)),
          mavenProject("overriding",
            //language=java
            java(
              """
                import org.apache.http.client.config.RequestConfig;
                import org.example.lib.SessionManager;

                class CustomSessionManager extends SessionManager {
                    @Override
                    public RequestConfig requestConfig() {
                        return RequestConfig.custom().build();
                    }
                }
                """
            )
          ),
          mavenProject("other",
            //language=java
            java(
              """
                class Other {
                }
                """,
              """
                /*~~(This module does not override a library method that uses HttpClient 4.)~~>*/class Other {
                }
                """
            )
          )
        );
    }

    @Test
    void overrideTakingHttpClient4Type() {
        rewriteRun(
          mavenProject("proj",
            //language=java
            java(
              """
                import org.apache.http.impl.client.HttpClientBuilder;
                import org.example.lib.SessionManager;

                class CustomSessionManager extends SessionManager {
                    @Override
                    public void customize(HttpClientBuilder builder) {
                        builder.disableCookieManagement();
                    }
                }
                """,
              """
                /*~~(This module overrides a library method that uses HttpClient 4.)~~>*/import org.apache.http.impl.client.HttpClientBuilder;
                import org.example.lib.SessionManager;

                class CustomSessionManager extends SessionManager {
                    @Override
                    public void customize(HttpClientBuilder builder) {
                        builder.disableCookieManagement();
                    }
                }
                """
            )
          )
        );
    }

    @Test
    void overrideNarrowingReturnTypeToLibrarySubtype() {
        rewriteRun(
          mavenProject("proj",
            //language=java
            java(
              """
                import org.example.lib.SessionManager;
                import org.example.lib.TracingHttpClient;

                abstract class TracingSessionManager extends SessionManager {
                    @Override
                    public abstract TracingHttpClient client();
                }
                """,
              """
                /*~~(This module overrides a library method that uses HttpClient 4.)~~>*/import org.example.lib.SessionManager;
                import org.example.lib.TracingHttpClient;

                abstract class TracingSessionManager extends SessionManager {
                    @Override
                    public abstract TracingHttpClient client();
                }
                """
            )
          )
        );
    }

    @Nested
    class NoChange {

        @Test
        void overriddenMethodDeclaredInSources() {
            rewriteRun(
              mavenProject("proj",
                //language=java
                java(
                  """
                    import org.apache.http.client.config.RequestConfig;

                    class Base {
                        RequestConfig config() {
                            return RequestConfig.DEFAULT;
                        }
                    }
                    """
                ),
                //language=java
                java(
                  """
                    import org.apache.http.client.config.RequestConfig;

                    class Derived extends Base {
                        @Override
                        RequestConfig config() {
                            return RequestConfig.custom().build();
                        }
                    }
                    """
                )
              )
            );
        }

        @Test
        void implementationOfHttpClient4Interface() {
            rewriteRun(
              mavenProject("proj",
                //language=java
                java(
                  """
                    import org.apache.http.HttpRequest;
                    import org.apache.http.HttpRequestInterceptor;
                    import org.apache.http.protocol.HttpContext;

                    class HeaderInterceptor implements HttpRequestInterceptor {
                        @Override
                        public void process(HttpRequest request, HttpContext context) {
                            request.addHeader("name", "value");
                        }
                    }
                    """
                )
              )
            );
        }
    }
}
