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
import org.openrewrite.InMemoryExecutionContext;
import org.openrewrite.java.JavaParser;
import org.openrewrite.test.RecipeSpec;
import org.openrewrite.test.RewriteTest;

import static org.openrewrite.java.Assertions.java;

class MigrateRequestConfigTest implements RewriteTest {

    @Override
    public void defaults(RecipeSpec spec) {
        spec
          .parser(JavaParser.fromJavaVersion().classpathFromResources(new InMemoryExecutionContext(),
            "httpclient-4",
            "httpcore-4"))
          .recipe(new MigrateRequestConfig());
    }

    @Nested
    class NoChange {

        @Test
        void staleConnectionCheckEnabled() {
            rewriteRun(
              //language=java
              java(
                """
                  import org.apache.http.client.config.RequestConfig;
                  import org.apache.http.impl.client.CloseableHttpClient;
                  import org.apache.http.impl.client.HttpClientBuilder;

                  class A {
                      CloseableHttpClient client() {
                          RequestConfig config = RequestConfig.custom().setStaleConnectionCheckEnabled(true).build();
                          return HttpClientBuilder.create().setDefaultRequestConfig(config).build();
                      }
                  }
                  """
              )
            );
        }

        @Test
        void staleConnectionCheckFromParameter() {
            rewriteRun(
              //language=java
              java(
                """
                  import org.apache.http.client.config.RequestConfig;
                  import org.apache.http.impl.client.CloseableHttpClient;
                  import org.apache.http.impl.client.HttpClientBuilder;

                  class A {
                      CloseableHttpClient client(boolean staleCheck) {
                          RequestConfig config = RequestConfig.custom().setStaleConnectionCheckEnabled(staleCheck).build();
                          return HttpClientBuilder.create().setDefaultRequestConfig(config).build();
                      }
                  }
                  """
              )
            );
        }

        @Test
        void staleConnectionCheckEnabledBesideDisabled() {
            rewriteRun(
              //language=java
              java(
                """
                  import org.apache.http.client.config.RequestConfig;

                  class A {
                      RequestConfig disabled() {
                          return RequestConfig.custom().setStaleConnectionCheckEnabled(false).build();
                      }

                      RequestConfig enabled() {
                          return RequestConfig.custom().setStaleConnectionCheckEnabled(true).build();
                      }
                  }
                  """
              )
            );
        }

        @Test
        void noClientBuilderToSetConnectionManagerOn() {
            rewriteRun(
              //language=java
              java(
                """
                  import org.apache.http.client.config.RequestConfig;

                  class A {
                      RequestConfig config() {
                          return RequestConfig.custom().setStaleConnectionCheckEnabled(false).build();
                      }
                  }
                  """
              )
            );
        }

        @Test
        void staleConnectionCheckDisabledInField() {
            rewriteRun(
              //language=java
              java(
                """
                  import org.apache.http.client.config.RequestConfig;

                  class A {
                      RequestConfig config = RequestConfig.custom().setStaleConnectionCheckEnabled(false).build();
                  }
                  """
              )
            );
        }

        @Test
        void clientBuilderHasConnectionManager() {
            rewriteRun(
              //language=java
              java(
                """
                  import org.apache.http.client.config.RequestConfig;
                  import org.apache.http.conn.HttpClientConnectionManager;
                  import org.apache.http.impl.client.CloseableHttpClient;
                  import org.apache.http.impl.client.HttpClientBuilder;

                  class A {
                      CloseableHttpClient client(HttpClientConnectionManager manager) {
                          RequestConfig config = RequestConfig.custom().setStaleConnectionCheckEnabled(false).build();
                          return HttpClientBuilder.create().setConnectionManager(manager).setDefaultRequestConfig(config).build();
                      }
                  }
                  """
              )
            );
        }

        @Test
        void clientBuilderHasPoolFromParameter() {
            rewriteRun(
              //language=java
              java(
                """
                  import org.apache.http.client.config.RequestConfig;
                  import org.apache.http.impl.client.CloseableHttpClient;
                  import org.apache.http.impl.client.HttpClientBuilder;
                  import org.apache.http.impl.conn.PoolingHttpClientConnectionManager;

                  class A {
                      CloseableHttpClient client(PoolingHttpClientConnectionManager manager) {
                          RequestConfig config = RequestConfig.custom().setStaleConnectionCheckEnabled(false).build();
                          return HttpClientBuilder.create().setConnectionManager(manager).setDefaultRequestConfig(config).build();
                      }
                  }
                  """
              )
            );
        }
    }
}
