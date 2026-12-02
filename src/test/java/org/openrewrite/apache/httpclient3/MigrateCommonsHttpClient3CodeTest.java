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
package org.openrewrite.apache.httpclient3;

import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.openrewrite.DocumentExample;
import org.openrewrite.InMemoryExecutionContext;
import org.openrewrite.apache.httpclient3.table.CommonsHttpClient3Unmigrated;
import org.openrewrite.java.JavaParser;
import org.openrewrite.test.RecipeSpec;
import org.openrewrite.test.RewriteTest;

import static org.assertj.core.api.Assertions.assertThat;
import static org.openrewrite.java.Assertions.java;

class MigrateCommonsHttpClient3CodeTest implements RewriteTest {

    @Override
    public void defaults(RecipeSpec spec) {
        spec
          .parser(JavaParser.fromJavaVersion().classpathFromResources(new InMemoryExecutionContext(), "commons-httpclient-3"))
          .afterParser(JavaParser.fromJavaVersion().classpathFromResources(new InMemoryExecutionContext(), "httpclient-4", "httpcore-4"))
          .recipe(new MigrateCommonsHttpClient3Code());
    }

    @DocumentExample
    @Test
    void getWithStatusBodyAndRelease() {
        rewriteRun(
          //language=java
          java(
            """
              import org.apache.commons.httpclient.HttpClient;
              import org.apache.commons.httpclient.HttpStatus;
              import org.apache.commons.httpclient.methods.GetMethod;

              import java.io.IOException;

              class A {
                  private final HttpClient client = new HttpClient();

                  String get(String url) throws IOException {
                      GetMethod get = new GetMethod(url);
                      get.setRequestHeader("Accept", "application/json");
                      try {
                          int status = client.executeMethod(get);
                          if (status != HttpStatus.SC_OK) {
                              throw new IOException("Unexpected status " + get.getStatusLine());
                          }
                          return get.getResponseBodyAsString();
                      } finally {
                          get.releaseConnection();
                      }
                  }
              }
              """,
            """
              import org.apache.http.HttpResponse;
              import org.apache.http.HttpStatus;
              import org.apache.http.client.HttpClient;
              import org.apache.http.client.methods.HttpGet;
              import org.apache.http.impl.client.HttpClients;
              import org.apache.http.util.EntityUtils;

              import java.io.IOException;

              class A {
                  private final HttpClient client = HttpClients.createDefault();

                  String get(String url) throws IOException {
                      HttpGet get = new HttpGet(url);
                      get.setHeader("Accept", "application/json");
                      try {
                          HttpResponse response = client.execute(get);
                          int status = response.getStatusLine().getStatusCode();
                          if (status != HttpStatus.SC_OK) {
                              throw new IOException("Unexpected status " + response.getStatusLine());
                          }
                          return EntityUtils.toString(response.getEntity());
                      } finally {
                          get.releaseConnection();
                      }
                  }
              }
              """
          )
        );
    }

    @Test
    void postWithStringEntityAndHeaders() {
        rewriteRun(
          //language=java
          java(
            """
              import org.apache.commons.httpclient.Header;
              import org.apache.commons.httpclient.HttpClient;
              import org.apache.commons.httpclient.methods.PostMethod;
              import org.apache.commons.httpclient.methods.StringRequestEntity;

              import java.io.IOException;
              import java.io.InputStream;

              class A {
                  private InputStream post(HttpClient client, String url, String json) throws IOException {
                      PostMethod post = new PostMethod(url);
                      post.addRequestHeader(new Header("X-Trace", "1"));
                      post.setRequestEntity(new StringRequestEntity(json, "application/json", "UTF-8"));
                      client.executeMethod(post);
                      Header location = post.getResponseHeader("Location");
                      System.out.println(location.getName() + location.getValue());
                      return post.getResponseBodyAsStream();
                  }
              }
              """,
            """
              import org.apache.http.Header;
              import org.apache.http.HttpResponse;
              import org.apache.http.client.HttpClient;
              import org.apache.http.client.methods.HttpPost;
              import org.apache.http.entity.ContentType;
              import org.apache.http.entity.StringEntity;
              import org.apache.http.message.BasicHeader;

              import java.io.IOException;
              import java.io.InputStream;

              class A {
                  private InputStream post(HttpClient client, String url, String json) throws IOException {
                      HttpPost post = new HttpPost(url);
                      post.addHeader(new BasicHeader("X-Trace", "1"));
                      post.setEntity(new StringEntity(json, ContentType.create("application/json", "UTF-8")));
                      HttpResponse response = client.execute(post);
                      Header location = response.getFirstHeader("Location");
                      System.out.println(location.getName() + location.getValue());
                      return response.getEntity().getContent();
                  }
              }
              """
          )
        );
    }

    @Test
    void executeInIfCondition() {
        rewriteRun(
          //language=java
          java(
            """
              import org.apache.commons.httpclient.HttpClient;
              import org.apache.commons.httpclient.HttpStatus;
              import org.apache.commons.httpclient.methods.DeleteMethod;

              import java.io.IOException;

              class A {
                  private boolean delete(HttpClient client, String url) throws IOException {
                      DeleteMethod delete = new DeleteMethod(url);
                      if (client.executeMethod(delete) == HttpStatus.SC_NO_CONTENT) {
                          return true;
                      }
                      System.err.println(delete.getStatusText());
                      return false;
                  }
              }
              """,
            """
              import org.apache.http.HttpResponse;
              import org.apache.http.HttpStatus;
              import org.apache.http.client.HttpClient;
              import org.apache.http.client.methods.HttpDelete;

              import java.io.IOException;

              class A {
                  private boolean delete(HttpClient client, String url) throws IOException {
                      HttpDelete delete = new HttpDelete(url);
                      HttpResponse response = client.execute(delete);
                      if (response.getStatusLine().getStatusCode() == HttpStatus.SC_NO_CONTENT) {
                          return true;
                      }
                      System.err.println(response.getStatusLine().getReasonPhrase());
                      return false;
                  }
              }
              """
          )
        );
    }

    @Test
    void executeWithoutReadingTheResponse() {
        rewriteRun(
          //language=java
          java(
            """
              import org.apache.commons.httpclient.HttpClient;
              import org.apache.commons.httpclient.HttpException;
              import org.apache.commons.httpclient.HttpMethod;
              import org.apache.commons.httpclient.methods.PutMethod;

              import java.io.IOException;

              class A {
                  private void put(HttpClient client, String url) {
                      HttpMethod put = new PutMethod(url);
                      try {
                          client.executeMethod(put);
                      } catch (HttpException e) {
                          e.printStackTrace();
                      } catch (IOException e) {
                          throw new IllegalStateException(e);
                      } finally {
                          put.releaseConnection();
                      }
                  }
              }
              """,
            """
              import org.apache.http.client.ClientProtocolException;
              import org.apache.http.client.HttpClient;
              import org.apache.http.client.methods.HttpPut;
              import org.apache.http.client.methods.HttpRequestBase;

              import java.io.IOException;

              class A {
                  private void put(HttpClient client, String url) {
                      HttpRequestBase put = new HttpPut(url);
                      try {
                          client.execute(put);
                      } catch (ClientProtocolException e) {
                          e.printStackTrace();
                      } catch (IOException e) {
                          throw new IllegalStateException(e);
                      } finally {
                          put.releaseConnection();
                      }
                  }
              }
              """
          )
        );
    }

    @Test
    void nameValuePairs() {
        rewriteRun(
          //language=java
          java(
            """
              import org.apache.commons.httpclient.NameValuePair;

              class A {
                  String query() {
                      NameValuePair[] pairs = {new NameValuePair("a", "1"), new NameValuePair("b", "2")};
                      StringBuilder sb = new StringBuilder();
                      for (NameValuePair pair : pairs) {
                          sb.append(pair.getName()).append('=').append(pair.getValue());
                      }
                      return sb.toString();
                  }
              }
              """,
            """
              import org.apache.http.NameValuePair;
              import org.apache.http.message.BasicNameValuePair;

              class A {
                  String query() {
                      NameValuePair[] pairs = {new BasicNameValuePair("a", "1"), new BasicNameValuePair("b", "2")};
                      StringBuilder sb = new StringBuilder();
                      for (NameValuePair pair : pairs) {
                          sb.append(pair.getName()).append('=').append(pair.getValue());
                      }
                      return sb.toString();
                  }
              }
              """
          )
        );
    }

    @Test
    void privateHelperTakingAMethodObject() {
        rewriteRun(
          //language=java
          java(
            """
              import org.apache.commons.httpclient.HttpClient;
              import org.apache.commons.httpclient.HttpMethod;
              import org.apache.commons.httpclient.methods.GetMethod;

              import java.io.IOException;

              class A {
                  private final HttpClient client = new HttpClient();

                  String get(String url) throws IOException {
                      GetMethod get = new GetMethod(url);
                      try {
                          return execute(get);
                      } finally {
                          get.releaseConnection();
                      }
                  }

                  private String execute(HttpMethod method) throws IOException {
                      client.executeMethod(method);
                      return method.getResponseBodyAsString();
                  }
              }
              """,
            """
              import org.apache.http.HttpResponse;
              import org.apache.http.client.HttpClient;
              import org.apache.http.client.methods.HttpGet;
              import org.apache.http.client.methods.HttpRequestBase;
              import org.apache.http.impl.client.HttpClients;
              import org.apache.http.util.EntityUtils;

              import java.io.IOException;

              class A {
                  private final HttpClient client = HttpClients.createDefault();

                  String get(String url) throws IOException {
                      HttpGet get = new HttpGet(url);
                      try {
                          return execute(get);
                      } finally {
                          get.releaseConnection();
                      }
                  }

                  private String execute(HttpRequestBase method) throws IOException {
                      HttpResponse response = client.execute(method);
                      return EntityUtils.toString(response.getEntity());
                  }
              }
              """
          )
        );
    }

    @Nested
    class NoChange {

        @Test
        void unsupportedMethod() {
            rewriteRun(
              spec -> spec.dataTable(CommonsHttpClient3Unmigrated.Row.class, rows -> assertThat(rows)
                .extracting(CommonsHttpClient3Unmigrated.Row::getReason)
                .containsExactly("Calls `HttpMethodBase.setQueryString`")),
              //language=java
              java(
                """
                  import org.apache.commons.httpclient.HttpClient;
                  import org.apache.commons.httpclient.methods.GetMethod;

                  class A {
                      private int get(HttpClient client, String url) throws Exception {
                          GetMethod get = new GetMethod(url);
                          get.setQueryString("a=1");
                          return client.executeMethod(get);
                      }
                  }
                  """
              )
            );
        }

        @Test
        void responseReadOutsideTheBlockThatExecutes() {
            rewriteRun(
              //language=java
              java(
                """
                  import org.apache.commons.httpclient.HttpClient;
                  import org.apache.commons.httpclient.methods.GetMethod;

                  class A {
                      String get(HttpClient client, String url) throws Exception {
                          GetMethod get = new GetMethod(url);
                          try {
                              client.executeMethod(get);
                          } catch (Exception e) {
                              return null;
                          }
                          return get.getResponseBodyAsString();
                      }
                  }
                  """
              )
            );
        }

        @Test
        void responseBodyReadTwice() {
            rewriteRun(
              //language=java
              java(
                """
                  import org.apache.commons.httpclient.HttpClient;
                  import org.apache.commons.httpclient.methods.GetMethod;

                  class A {
                      String get(HttpClient client, String url) throws Exception {
                          GetMethod get = new GetMethod(url);
                          int status = client.executeMethod(get);
                          if (status != 200) {
                              throw new IllegalStateException(get.getResponseBodyAsString());
                          }
                          return get.getResponseBodyAsString();
                      }
                  }
                  """
              )
            );
        }

        @Test
        void methodObjectInNonPrivateSignature() {
            rewriteRun(
              //language=java
              java(
                """
                  import org.apache.commons.httpclient.methods.GetMethod;

                  class A {
                      GetMethod create(String url) {
                          return new GetMethod(url);
                      }
                  }
                  """
              )
            );
        }

        @Test
        void contentTypeWithParameters() {
            rewriteRun(
              //language=java
              java(
                """
                  import org.apache.commons.httpclient.methods.StringRequestEntity;

                  class A {
                      Object entity(String xml) throws Exception {
                          return new StringRequestEntity(xml, "text/xml; charset=UTF-8", "UTF-8");
                      }
                  }
                  """
              )
            );
        }

        @Test
        void executeInLoopCondition() {
            rewriteRun(
              //language=java
              java(
                """
                  import org.apache.commons.httpclient.HttpClient;
                  import org.apache.commons.httpclient.methods.GetMethod;

                  class A {
                      void poll(HttpClient client, String url) throws Exception {
                          GetMethod get = new GetMethod(url);
                          while (client.executeMethod(get) != 200) {
                              Thread.sleep(1000);
                          }
                      }
                  }
                  """
              )
            );
        }
        @Test
        void alreadyOnHttpClient4() {
            rewriteRun(
              spec -> spec.parser(JavaParser.fromJavaVersion().classpathFromResources(new InMemoryExecutionContext(), "httpclient-4", "httpcore-4")),
              //language=java
              java(
                """
                  import org.apache.http.client.methods.HttpGet;

                  class A {
                      Object get(String url) {
                          return new HttpGet(url);
                      }
                  }
                  """
              )
            );
        }

        @Test
        void methodObjectReassigned() {
            rewriteRun(
              //language=java
              java(
                """
                  import org.apache.commons.httpclient.HttpClient;
                  import org.apache.commons.httpclient.methods.GetMethod;

                  class A {
                      private String get(HttpClient client, String url) throws Exception {
                          GetMethod get = new GetMethod(url);
                          client.executeMethod(get);
                          get = new GetMethod(url + "/next");
                          return get.getResponseBodyAsString();
                      }
                  }
                  """
              )
            );
        }

        @Test
        void methodObjectExecutedTwice() {
            rewriteRun(
              //language=java
              java(
                """
                  import org.apache.commons.httpclient.HttpClient;
                  import org.apache.commons.httpclient.methods.GetMethod;

                  class A {
                      private int get(HttpClient client, String url) throws Exception {
                          GetMethod get = new GetMethod(url);
                          client.executeMethod(get);
                          return client.executeMethod(get);
                      }
                  }
                  """
              )
            );
        }

        @Test
        void methodObjectIsAField() {
            rewriteRun(
              //language=java
              java(
                """
                  import org.apache.commons.httpclient.HttpClient;
                  import org.apache.commons.httpclient.methods.GetMethod;

                  class A {
                      private final GetMethod get = new GetMethod("https://example.com");

                      private int get(HttpClient client) throws Exception {
                          return client.executeMethod(get);
                      }
                  }
                  """
              )
            );
        }

        @Test
        void nonPrivateField() {
            rewriteRun(
              //language=java
              java(
                """
                  import org.apache.commons.httpclient.HttpClient;

                  class A {
                      protected HttpClient client = new HttpClient();
                  }
                  """
              )
            );
        }

        @Test
        void subclassOfMethodClass() {
            rewriteRun(
              //language=java
              java(
                """
                  import org.apache.commons.httpclient.methods.GetMethod;

                  class A extends GetMethod {
                      A(String url) {
                          super(url);
                      }
                  }
                  """
              )
            );
        }

        @Test
        void methodReference() {
            rewriteRun(
              //language=java
              java(
                """
                  import org.apache.commons.httpclient.NameValuePair;

                  import java.util.function.Function;

                  class A {
                      private final Function<NameValuePair, String> name = NameValuePair::getName;
                  }
                  """
              )
            );
        }
    }
}
