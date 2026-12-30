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

class InlineBasicAsyncRequestProducerLocalsTest implements RewriteTest {

    @Override
    public void defaults(RecipeSpec spec) {
        spec
          .parser(JavaParser.fromJavaVersion().classpathFromResources(new InMemoryExecutionContext(),
            "httpclient-4", "httpcore-4", "httpcore-nio-4"))
          .recipe(new InlineBasicAsyncRequestProducerLocals());
    }

    @DocumentExample
    @Test
    void request() {
        rewriteRun(
          //language=java
          java(
            """
              import org.apache.http.HttpHost;
              import org.apache.http.client.methods.HttpGet;
              import org.apache.http.nio.protocol.BasicAsyncRequestProducer;

              class A {
                  BasicAsyncRequestProducer producer() {
                      HttpGet get = new HttpGet("/api");
                      return new BasicAsyncRequestProducer(HttpHost.create("http://example.com"), get);
                  }
              }
              """,
            """
              import org.apache.http.HttpHost;
              import org.apache.http.client.methods.HttpGet;
              import org.apache.http.nio.protocol.BasicAsyncRequestProducer;

              class A {
                  BasicAsyncRequestProducer producer() {
                      return new BasicAsyncRequestProducer(HttpHost.create("http://example.com"), new HttpGet("/api"));
                  }
              }
              """
          )
        );
    }

    @Test
    void entityOfRequestUsedMoreThanOnce() {
        rewriteRun(
          //language=java
          java(
            """
              import org.apache.http.HttpHost;
              import org.apache.http.client.methods.HttpPost;
              import org.apache.http.entity.ContentType;
              import org.apache.http.nio.entity.NStringEntity;
              import org.apache.http.nio.protocol.BasicAsyncRequestProducer;

              class A {
                  BasicAsyncRequestProducer producer(String body) {
                      NStringEntity stringEntity = new NStringEntity(body, ContentType.APPLICATION_JSON);
                      HttpPost post = new HttpPost("/api");
                      post.setEntity(stringEntity);
                      post.addHeader("X-Extra", "1");
                      return new BasicAsyncRequestProducer(HttpHost.create("http://example.com"), post);
                  }
              }
              """,
            """
              import org.apache.http.HttpHost;
              import org.apache.http.client.methods.HttpPost;
              import org.apache.http.entity.ContentType;
              import org.apache.http.nio.entity.NStringEntity;
              import org.apache.http.nio.protocol.BasicAsyncRequestProducer;

              class A {
                  BasicAsyncRequestProducer producer(String body) {
                      HttpPost post = new HttpPost("/api");
                      post.setEntity(new NStringEntity(body, ContentType.APPLICATION_JSON));
                      post.addHeader("X-Extra", "1");
                      return new BasicAsyncRequestProducer(HttpHost.create("http://example.com"), post);
                  }
              }
              """
          )
        );
    }

    @Test
    void severalRequests() {
        rewriteRun(
          //language=java
          java(
            """
              import org.apache.http.HttpHost;
              import org.apache.http.client.methods.HttpGet;
              import org.apache.http.nio.protocol.BasicAsyncRequestProducer;

              class A {
                  BasicAsyncRequestProducer producer(HttpHost host, boolean first) {
                      HttpGet one = new HttpGet("/one");
                      HttpGet two = new HttpGet("/two");
                      if (first) {
                          return new BasicAsyncRequestProducer(host, one);
                      }
                      return new BasicAsyncRequestProducer(host, two);
                  }
              }
              """,
            """
              import org.apache.http.HttpHost;
              import org.apache.http.client.methods.HttpGet;
              import org.apache.http.nio.protocol.BasicAsyncRequestProducer;

              class A {
                  BasicAsyncRequestProducer producer(HttpHost host, boolean first) {
                      if (first) {
                          return new BasicAsyncRequestProducer(host, new HttpGet("/one"));
                      }
                      return new BasicAsyncRequestProducer(host, new HttpGet("/two"));
                  }
              }
              """
          )
        );
    }

    @Nested
    class NoChange {

        @Test
        void requestUsedMoreThanOnce() {
            rewriteRun(
              //language=java
              java(
                """
                  import org.apache.http.HttpHost;
                  import org.apache.http.client.methods.HttpGet;
                  import org.apache.http.nio.protocol.BasicAsyncRequestProducer;

                  class A {
                      BasicAsyncRequestProducer producer(HttpHost host) {
                          HttpGet get = new HttpGet("/api");
                          get.addHeader("X-Extra", "1");
                          return new BasicAsyncRequestProducer(host, get);
                      }
                  }
                  """
              )
            );
        }

        @Test
        void requestNotCreatedByConstructor() {
            rewriteRun(
              //language=java
              java(
                """
                  import org.apache.http.HttpHost;
                  import org.apache.http.client.methods.HttpGet;
                  import org.apache.http.nio.protocol.BasicAsyncRequestProducer;

                  class A {
                      BasicAsyncRequestProducer producer(HttpHost host) {
                          HttpGet get = request();
                          return new BasicAsyncRequestProducer(host, get);
                      }

                      HttpGet request() {
                          return new HttpGet("/api");
                      }
                  }
                  """
              )
            );
        }

        @Test
        void methodWithoutProducer() {
            rewriteRun(
              //language=java
              java(
                """
                  import org.apache.http.HttpHost;
                  import org.apache.http.client.methods.HttpGet;
                  import org.apache.http.nio.protocol.BasicAsyncRequestProducer;

                  class A {
                      HttpGet request() {
                          HttpGet get = new HttpGet("/api");
                          return get;
                      }

                      BasicAsyncRequestProducer producer(HttpHost host) {
                          return new BasicAsyncRequestProducer(host, request());
                      }
                  }
                  """
              )
            );
        }
    }
}
