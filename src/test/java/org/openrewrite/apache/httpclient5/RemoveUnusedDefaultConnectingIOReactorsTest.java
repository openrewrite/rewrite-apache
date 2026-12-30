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

class RemoveUnusedDefaultConnectingIOReactorsTest implements RewriteTest {

    @Override
    public void defaults(RecipeSpec spec) {
        spec
          .parser(JavaParser.fromJavaVersion().classpathFromResources(new InMemoryExecutionContext(),
            "httpcore-4", "httpcore-nio-4", "httpasyncclient-4", "httpclient-4", "httpclient5", "httpcore5"))
          .recipe(new RemoveUnusedDefaultConnectingIOReactors());
    }

    @DocumentExample
    @Test
    void unusedReactor() {
        rewriteRun(
          //language=java
          java(
            """
              import org.apache.hc.client5.http.impl.nio.PoolingAsyncClientConnectionManager;
              import org.apache.hc.client5.http.impl.nio.PoolingAsyncClientConnectionManagerBuilder;
              import org.apache.http.impl.nio.reactor.DefaultConnectingIOReactor;
              import org.apache.http.nio.reactor.ConnectingIOReactor;

              class A {
                  PoolingAsyncClientConnectionManager connectionManager() throws Exception {
                      ConnectingIOReactor ioReactor = new DefaultConnectingIOReactor();
                      return PoolingAsyncClientConnectionManagerBuilder.create().build();
                  }
              }
              """,
            """
              import org.apache.hc.client5.http.impl.nio.PoolingAsyncClientConnectionManager;
              import org.apache.hc.client5.http.impl.nio.PoolingAsyncClientConnectionManagerBuilder;

              class A {
                  PoolingAsyncClientConnectionManager connectionManager() throws Exception {
                      return PoolingAsyncClientConnectionManagerBuilder.create().build();
                  }
              }
              """
          )
        );
    }

    @Test
    void keepsReactorStillInUse() {
        rewriteRun(
          //language=java
          java(
            """
              import org.apache.http.impl.nio.conn.PoolingNHttpClientConnectionManager;
              import org.apache.http.impl.nio.reactor.DefaultConnectingIOReactor;
              import org.apache.http.nio.reactor.ConnectingIOReactor;

              class A {
                  PoolingNHttpClientConnectionManager connectionManager() throws Exception {
                      ConnectingIOReactor unused = new DefaultConnectingIOReactor();
                      ConnectingIOReactor used = new DefaultConnectingIOReactor();
                      return new PoolingNHttpClientConnectionManager(used);
                  }
              }
              """,
            """
              import org.apache.http.impl.nio.conn.PoolingNHttpClientConnectionManager;
              import org.apache.http.impl.nio.reactor.DefaultConnectingIOReactor;
              import org.apache.http.nio.reactor.ConnectingIOReactor;

              class A {
                  PoolingNHttpClientConnectionManager connectionManager() throws Exception {
                      ConnectingIOReactor used = new DefaultConnectingIOReactor();
                      return new PoolingNHttpClientConnectionManager(used);
                  }
              }
              """
          )
        );
    }

    @Nested
    class NoChange {

        @Test
        void usedInNestedBlock() {
            rewriteRun(
              //language=java
              java(
                """
                  import org.apache.http.impl.nio.reactor.DefaultConnectingIOReactor;
                  import org.apache.http.nio.reactor.ConnectingIOReactor;

                  class A {
                      void method(boolean stop) throws Exception {
                          ConnectingIOReactor ioReactor = new DefaultConnectingIOReactor();
                          if (stop) {
                              ioReactor.shutdown();
                          }
                      }
                  }
                  """
              )
            );
        }

        @Test
        void constructorWithArguments() {
            rewriteRun(
              //language=java
              java(
                """
                  import org.apache.http.impl.nio.reactor.DefaultConnectingIOReactor;
                  import org.apache.http.impl.nio.reactor.IOReactorConfig;
                  import org.apache.http.nio.reactor.ConnectingIOReactor;

                  class A {
                      void method(IOReactorConfig config) throws Exception {
                          ConnectingIOReactor ioReactor = new DefaultConnectingIOReactor(config);
                      }
                  }
                  """
              )
            );
        }

        @Test
        void field() {
            rewriteRun(
              //language=java
              java(
                """
                  import org.apache.http.impl.nio.reactor.DefaultConnectingIOReactor;
                  import org.apache.http.nio.reactor.ConnectingIOReactor;
                  import org.apache.http.nio.reactor.IOReactorException;

                  class A {
                      final ConnectingIOReactor ioReactor = new DefaultConnectingIOReactor();

                      A() throws IOReactorException {
                      }
                  }
                  """
              )
            );
        }

        @Test
        void exceptionCaught() {
            rewriteRun(
              //language=java
              java(
                """
                  import org.apache.http.impl.nio.reactor.DefaultConnectingIOReactor;
                  import org.apache.http.nio.reactor.ConnectingIOReactor;
                  import org.apache.http.nio.reactor.IOReactorException;

                  import java.io.IOException;

                  class A {
                      void ioReactorException() {
                          try {
                              ConnectingIOReactor ioReactor = new DefaultConnectingIOReactor();
                          } catch (IOReactorException e) {
                              throw new IllegalStateException(e);
                          }
                      }

                      void ioException() {
                          try {
                              ConnectingIOReactor ioReactor = new DefaultConnectingIOReactor();
                          } catch (IllegalStateException | IOException e) {
                              throw new IllegalStateException(e);
                          }
                      }
                  }
                  """
              )
            );
        }
    }
}
