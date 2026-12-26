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

import java.util.function.Consumer;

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
                                import java.nio.charset.StandardCharsets;

                                class A {
                                    private final HttpClient client = HttpClients.custom().disableContentCompression().build();

                                    String get(String url) throws IOException {
                                        HttpGet get = new HttpGet(url);
                                        get.setHeader("Accept", "application/json");
                                        try {
                                            HttpResponse response = client.execute(get);
                                            int status = response.getStatusLine().getStatusCode();
                                            if (status != HttpStatus.SC_OK) {
                                                throw new IOException("Unexpected status " + response.getStatusLine());
                                            }
                                            return (response.getEntity() == null ? null : EntityUtils.toString(response.getEntity(), StandardCharsets.ISO_8859_1));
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
    void preservesMissingBodiesForBytesAndStreams() {
        rewriteRun(
                //language=java
                java(
                        """
                                import org.apache.commons.httpclient.HttpClient;
                                import org.apache.commons.httpclient.methods.GetMethod;

                                import java.io.IOException;
                                import java.io.InputStream;

                                class A {
                                    private byte[] bytes(HttpClient client, String url) throws IOException {
                                        GetMethod get = new GetMethod(url);
                                        try {
                                            client.executeMethod(get);
                                            return get.getResponseBody();
                                        } finally {
                                            get.releaseConnection();
                                        }
                                    }

                                    private InputStream stream(HttpClient client, String url) throws IOException {
                                        GetMethod get = new GetMethod(url);
                                        try {
                                            client.executeMethod(get);
                                            return get.getResponseBodyAsStream();
                                        } finally {
                                            get.releaseConnection();
                                        }
                                    }
                                }
                                """,
                        """
                                import org.apache.http.HttpResponse;
                                import org.apache.http.client.HttpClient;
                                import org.apache.http.client.methods.HttpGet;
                                import org.apache.http.util.EntityUtils;

                                import java.io.IOException;
                                import java.io.InputStream;

                                class A {
                                    private byte[] bytes(HttpClient client, String url) throws IOException {
                                        HttpGet get = new HttpGet(url);
                                        try {
                                            HttpResponse response = client.execute(get);
                                            return (response.getEntity() == null ? null : EntityUtils.toByteArray(response.getEntity()));
                                        } finally {
                                            get.releaseConnection();
                                        }
                                    }

                                    private InputStream stream(HttpClient client, String url) throws IOException {
                                        HttpGet get = new HttpGet(url);
                                        try {
                                            HttpResponse response = client.execute(get);
                                            return (response.getEntity() == null ? null : response.getEntity().getContent());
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

                                class A {
                                    private String post(HttpClient client, String url, String json) throws IOException {
                                        PostMethod post = new PostMethod(url);
                                        post.addRequestHeader(new Header("X-Trace", "1"));
                                        post.setRequestEntity(new StringRequestEntity(json, "application/json", "UTF-8"));
                                        try {
                                            client.executeMethod(post);
                                            Header location = post.getResponseHeader("Location");
                                            System.out.println(location.getName() + location.getValue());
                                            return post.getResponseBodyAsString();
                                        } finally {
                                            post.releaseConnection();
                                        }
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
                                import org.apache.http.util.EntityUtils;

                                import java.io.IOException;
                                import java.nio.charset.StandardCharsets;

                                class A {
                                    private String post(HttpClient client, String url, String json) throws IOException {
                                        HttpPost post = new HttpPost(url);
                                        post.addHeader(new BasicHeader("X-Trace", "1"));
                                        post.setEntity(new StringEntity(json, ContentType.create("application/json", "UTF-8")));
                                        try {
                                            HttpResponse response = client.execute(post);
                                            Header location = response.getFirstHeader("Location");
                                            System.out.println(location.getName() + location.getValue());
                                            return (response.getEntity() == null ? null : EntityUtils.toString(response.getEntity(), StandardCharsets.ISO_8859_1));
                                        } finally {
                                            post.releaseConnection();
                                        }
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
                                        try {
                                            if (client.executeMethod(delete) == HttpStatus.SC_NO_CONTENT) {
                                                return true;
                                            }
                                            System.err.println(delete.getStatusText());
                                            return false;
                                        } finally {
                                            delete.releaseConnection();
                                        }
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
                                        try {
                                            HttpResponse response = client.execute(delete);
                                            if (response.getStatusLine().getStatusCode() == HttpStatus.SC_NO_CONTENT) {
                                                return true;
                                            }
                                            System.err.println(response.getStatusLine().getReasonPhrase());
                                            return false;
                                        } finally {
                                            delete.releaseConnection();
                                        }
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
                                        return execute(new GetMethod(url));
                                    }

                                    private String execute(HttpMethod method) throws IOException {
                                        try {
                                            client.executeMethod(method);
                                            return method.getResponseBodyAsString();
                                        } finally {
                                            method.releaseConnection();
                                        }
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
                                import java.nio.charset.StandardCharsets;

                                class A {
                                    private final HttpClient client = HttpClients.custom().disableContentCompression().build();

                                    String get(String url) throws IOException {
                                        return execute(new HttpGet(url));
                                    }

                                    private String execute(HttpRequestBase method) throws IOException {
                                        try {
                                            HttpResponse response = client.execute(method);
                                            return (response.getEntity() == null ? null : EntityUtils.toString(response.getEntity(), StandardCharsets.ISO_8859_1));
                                        } finally {
                                            method.releaseConnection();
                                        }
                                    }
                                }
                                """
                )
        );
    }

    @Test
    void responseNamesDoNotCollide() {
        rewriteRun(
                //language=java
                java(
                        """
                                import org.apache.commons.httpclient.HttpClient;
                                import org.apache.commons.httpclient.methods.GetMethod;

                                import java.io.IOException;

                                class A {
                                    private String get(HttpClient client, String u1, String u2, boolean f) throws IOException {
                                        GetMethod a = new GetMethod(u1);
                                        GetMethod b = new GetMethod(u2);
                                        GetMethod c = new GetMethod(u2);
                                        try {
                                            client.executeMethod(a);
                                            String x = a.getResponseBodyAsString();
                                            client.executeMethod(b);
                                            x += b.getResponseBodyAsString();
                                            if (f) {
                                                client.executeMethod(c);
                                                String response = c.getResponseBodyAsString();
                                                x += response;
                                            }
                                            return x;
                                        } finally {
                                            a.releaseConnection();
                                            b.releaseConnection();
                                            c.releaseConnection();
                                        }
                                    }
                                }
                                """,
                        """
                                import org.apache.http.HttpResponse;
                                import org.apache.http.client.HttpClient;
                                import org.apache.http.client.methods.HttpGet;
                                import org.apache.http.util.EntityUtils;

                                import java.io.IOException;
                                import java.nio.charset.StandardCharsets;

                                class A {
                                    private String get(HttpClient client, String u1, String u2, boolean f) throws IOException {
                                        HttpGet a = new HttpGet(u1);
                                        HttpGet b = new HttpGet(u2);
                                        HttpGet c = new HttpGet(u2);
                                        try {
                                            HttpResponse response2 = client.execute(a);
                                            String x = (response2.getEntity() == null ? null : EntityUtils.toString(response2.getEntity(), StandardCharsets.ISO_8859_1));
                                            HttpResponse response3 = client.execute(b);
                                            x += (response3.getEntity() == null ? null : EntityUtils.toString(response3.getEntity(), StandardCharsets.ISO_8859_1));
                                            if (f) {
                                                HttpResponse response1 = client.execute(c);
                                                String response = (response1.getEntity() == null ? null : EntityUtils.toString(response1.getEntity(), StandardCharsets.ISO_8859_1));
                                                x += response;
                                            }
                                            return x;
                                        } finally {
                                            a.releaseConnection();
                                            b.releaseConnection();
                                            c.releaseConnection();
                                        }
                                    }
                                }
                                """
                )
        );
    }

    @Test
    void keepsCommentOnExecution() {
        rewriteRun(
                //language=java
                java(
                        """
                                import org.apache.commons.httpclient.HttpClient;
                                import org.apache.commons.httpclient.methods.GetMethod;

                                import java.io.IOException;

                                class A {
                                    private String get(HttpClient client, String url) throws IOException {
                                        GetMethod get = new GetMethod(url);
                                        try {
                                            // send the request
                                            client.executeMethod(get);
                                            return get.getResponseBodyAsString();
                                        } finally {
                                            get.releaseConnection();
                                        }
                                    }
                                }
                                """,
                        """
                                import org.apache.http.HttpResponse;
                                import org.apache.http.client.HttpClient;
                                import org.apache.http.client.methods.HttpGet;
                                import org.apache.http.util.EntityUtils;

                                import java.io.IOException;
                                import java.nio.charset.StandardCharsets;

                                class A {
                                    private String get(HttpClient client, String url) throws IOException {
                                        HttpGet get = new HttpGet(url);
                                        try {
                                            // send the request
                                            HttpResponse response = client.execute(get);
                                            return (response.getEntity() == null ? null : EntityUtils.toString(response.getEntity(), StandardCharsets.ISO_8859_1));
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
    void removesCatchOfEncodingExceptionThatOnlyTheRequestEntityThrew() {
        rewriteRun(
                //language=java
                java(
                        """
                                import org.apache.commons.httpclient.HttpClient;
                                import org.apache.commons.httpclient.methods.PostMethod;
                                import org.apache.commons.httpclient.methods.StringRequestEntity;

                                import java.io.IOException;
                                import java.io.UnsupportedEncodingException;

                                class A {
                                    private String post(HttpClient client, String url, String json) throws IOException {
                                        PostMethod post = new PostMethod(url);
                                        try {
                                            post.setRequestEntity(new StringRequestEntity(json, "application/json", "UTF-8"));
                                        } catch (UnsupportedEncodingException e) {
                                            throw new IllegalArgumentException(e);
                                        }
                                        try {
                                            client.executeMethod(post);
                                            return post.getResponseBodyAsString();
                                        } finally {
                                            post.releaseConnection();
                                        }
                                    }
                                }
                                """,
                        """
                                import org.apache.http.HttpResponse;
                                import org.apache.http.client.HttpClient;
                                import org.apache.http.client.methods.HttpPost;
                                import org.apache.http.entity.ContentType;
                                import org.apache.http.entity.StringEntity;
                                import org.apache.http.util.EntityUtils;

                                import java.io.IOException;
                                import java.nio.charset.StandardCharsets;

                                class A {
                                    private String post(HttpClient client, String url, String json) throws IOException {
                                        HttpPost post = new HttpPost(url);
                                        post.setEntity(new StringEntity(json, ContentType.create("application/json", "UTF-8")));
                                        try {
                                            HttpResponse response = client.execute(post);
                                            return (response.getEntity() == null ? null : EntityUtils.toString(response.getEntity(), StandardCharsets.ISO_8859_1));
                                        } finally {
                                            post.releaseConnection();
                                        }
                                    }
                                }
                                """
                )
        );
    }

    @Test
    void keepsCatchOfEncodingExceptionThatTheExecutionStillThrows() {
        rewriteRun(
                //language=java
                java(
                        """
                                import org.apache.commons.httpclient.HttpClient;
                                import org.apache.commons.httpclient.methods.PostMethod;
                                import org.apache.commons.httpclient.methods.StringRequestEntity;

                                import java.io.IOException;
                                import java.io.UnsupportedEncodingException;

                                class A {
                                    private int post(HttpClient client, String url, String json) {
                                        PostMethod post = new PostMethod(url);
                                        try {
                                            post.setRequestEntity(new StringRequestEntity(json, "application/json", "UTF-8"));
                                            return client.executeMethod(post);
                                        } catch (UnsupportedEncodingException e) {
                                            throw new IllegalArgumentException(e);
                                        } catch (IOException e) {
                                            return -1;
                                        } finally {
                                            post.releaseConnection();
                                        }
                                    }
                                }
                                """,
                        """
                                import org.apache.http.HttpResponse;
                                import org.apache.http.client.HttpClient;
                                import org.apache.http.client.methods.HttpPost;
                                import org.apache.http.entity.ContentType;
                                import org.apache.http.entity.StringEntity;

                                import java.io.IOException;
                                import java.io.UnsupportedEncodingException;

                                class A {
                                    private int post(HttpClient client, String url, String json) {
                                        HttpPost post = new HttpPost(url);
                                        try {
                                            post.setEntity(new StringEntity(json, ContentType.create("application/json", "UTF-8")));
                                            HttpResponse response = client.execute(post);
                                            return response.getStatusLine().getStatusCode();
                                        } catch (UnsupportedEncodingException e) {
                                            throw new IllegalArgumentException(e);
                                        } catch (IOException e) {
                                            return -1;
                                        } finally {
                                            post.releaseConnection();
                                        }
                                    }
                                }
                                """
                )
        );
    }

    @Test
    void removesAlternativeOfMultiCatchThatOnlyTheRequestEntityThrew() {
        rewriteRun(
                //language=java
                java(
                        """
                                import org.apache.commons.httpclient.methods.PostMethod;
                                import org.apache.commons.httpclient.methods.StringRequestEntity;

                                import java.io.UnsupportedEncodingException;

                                class A {
                                    private PostMethod post(String url, String json) {
                                        PostMethod post = new PostMethod(url);
                                        try {
                                            post.setRequestEntity(new StringRequestEntity(json, "application/json", "UTF-8"));
                                        } catch (UnsupportedEncodingException | IllegalStateException e) {
                                            throw new IllegalArgumentException(e);
                                        }
                                        return post;
                                    }
                                }
                                """,
                        """
                                import org.apache.http.client.methods.HttpPost;
                                import org.apache.http.entity.ContentType;
                                import org.apache.http.entity.StringEntity;

                                class A {
                                    private HttpPost post(String url, String json) {
                                        HttpPost post = new HttpPost(url);
                                        try {
                                            post.setEntity(new StringEntity(json, ContentType.create("application/json", "UTF-8")));
                                        } catch (IllegalStateException e) {
                                            throw new IllegalArgumentException(e);
                                        }
                                        return post;
                                    }
                                }
                                """
                )
        );
    }

    @Test
    void keepsBlockOfTryWhoseVariableALaterStatementDeclaresToo() {
        rewriteRun(
                //language=java
                java(
                        """
                                import org.apache.commons.httpclient.methods.PostMethod;
                                import org.apache.commons.httpclient.methods.StringRequestEntity;

                                import java.io.IOException;

                                class A {
                                    private PostMethod post(String url, String json) {
                                        PostMethod post = new PostMethod(url);
                                        try {
                                            StringRequestEntity entity = new StringRequestEntity(json, "application/json", "UTF-8");
                                            post.setRequestEntity(entity);
                                        } catch (IOException e) {
                                            throw new IllegalArgumentException(e);
                                        }
                                        for (String entity : new String[]{json}) {
                                            System.out.println(entity);
                                        }
                                        return post;
                                    }
                                }
                                """,
                        """
                                import org.apache.http.client.methods.HttpPost;
                                import org.apache.http.entity.ContentType;
                                import org.apache.http.entity.StringEntity;

                                class A {
                                    private HttpPost post(String url, String json) {
                                        HttpPost post = new HttpPost(url);
                                        {
                                            StringEntity entity = new StringEntity(json, ContentType.create("application/json", "UTF-8"));
                                            post.setEntity(entity);
                                        }
                                        for (String entity : new String[]{json}) {
                                            System.out.println(entity);
                                        }
                                        return post;
                                    }
                                }
                                """
                )
        );
    }

    @Test
    void keepsLineBreaksOfFileWhoseLinesEndWithCrLf() {
        //language=java
        var before = """
                import org.apache.commons.httpclient.HttpClient;
                import org.apache.commons.httpclient.methods.GetMethod;

                class A {
                    private String get(HttpClient client, String url) throws Exception {
                        GetMethod get = new GetMethod(url);
                        try {
                            int status = client.executeMethod(get);
                            return status + get.getResponseBodyAsString();
                        } finally {
                            get.releaseConnection();
                        }
                    }
                }
                """;
        //language=java
        var after = """
                import org.apache.http.HttpResponse;
                import org.apache.http.client.HttpClient;
                import org.apache.http.client.methods.HttpGet;
                import org.apache.http.util.EntityUtils;

                import java.nio.charset.StandardCharsets;

                class A {
                    private String get(HttpClient client, String url) throws Exception {
                        HttpGet get = new HttpGet(url);
                        try {
                            HttpResponse response = client.execute(get);
                            int status = response.getStatusLine().getStatusCode();
                            return status + (response.getEntity() == null ? null : EntityUtils.toString(response.getEntity(), StandardCharsets.ISO_8859_1));
                        } finally {
                            get.releaseConnection();
                        }
                    }
                }
                """;
        rewriteRun(
                java(before.replace("\n", "\r\n"), after.replace("\n", "\r\n"))
        );
    }

    @Test
    void listOfNameValuePairs() {
        rewriteRun(
                //language=java
                java(
                        """
                                import org.apache.commons.httpclient.NameValuePair;

                                import java.util.ArrayList;
                                import java.util.List;

                                class A {
                                    private List<NameValuePair> pairs() {
                                        List<NameValuePair> pairs = new ArrayList<>();
                                        pairs.add(new NameValuePair("a", "1"));
                                        return pairs;
                                    }
                                }
                                """,
                        """
                                import org.apache.http.NameValuePair;
                                import org.apache.http.message.BasicNameValuePair;

                                import java.util.ArrayList;
                                import java.util.List;

                                class A {
                                    private List<NameValuePair> pairs() {
                                        List<NameValuePair> pairs = new ArrayList<>();
                                        pairs.add(new BasicNameValuePair("a", "1"));
                                        return pairs;
                                    }
                                }
                                """
                )
        );
    }

    @Test
    void exceptionHandedOnAsCause() {
        rewriteRun(
                //language=java
                java(
                        """
                                import org.apache.commons.httpclient.HttpClient;
                                import org.apache.commons.httpclient.HttpException;
                                import org.apache.commons.httpclient.methods.GetMethod;

                                import java.io.IOException;

                                class A {
                                    private int get(HttpClient client, String url) throws IOException {
                                        GetMethod get = new GetMethod(url);
                                        try {
                                            return client.executeMethod(get);
                                        } catch (HttpException e) {
                                            throw new IllegalStateException(e);
                                        } finally {
                                            get.releaseConnection();
                                        }
                                    }
                                }
                                """,
                        """
                                import org.apache.http.HttpResponse;
                                import org.apache.http.client.ClientProtocolException;
                                import org.apache.http.client.HttpClient;
                                import org.apache.http.client.methods.HttpGet;

                                import java.io.IOException;

                                class A {
                                    private int get(HttpClient client, String url) throws IOException {
                                        HttpGet get = new HttpGet(url);
                                        try {
                                            HttpResponse response = client.execute(get);
                                            return response.getStatusLine().getStatusCode();
                                        } catch (ClientProtocolException e) {
                                            throw new IllegalStateException(e);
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
    void executeInSwitchSelector() {
        rewriteRun(
                //language=java
                java(
                        """
                                import org.apache.commons.httpclient.HttpClient;
                                import org.apache.commons.httpclient.methods.GetMethod;

                                class A {
                                    private String get(HttpClient client, String url) throws Exception {
                                        GetMethod get = new GetMethod(url);
                                        try {
                                            switch (client.executeMethod(get)) {
                                                case 200:
                                                    return get.getResponseBodyAsString();
                                                default:
                                                    return get.getResponseHeader("Location").getValue();
                                            }
                                        } finally {
                                            get.releaseConnection();
                                        }
                                    }
                                }
                                """,
                        """
                                import org.apache.http.HttpResponse;
                                import org.apache.http.client.HttpClient;
                                import org.apache.http.client.methods.HttpGet;
                                import org.apache.http.util.EntityUtils;

                                import java.nio.charset.StandardCharsets;

                                class A {
                                    private String get(HttpClient client, String url) throws Exception {
                                        HttpGet get = new HttpGet(url);
                                        try {
                                            HttpResponse response = client.execute(get);
                                            switch (response.getStatusLine().getStatusCode()) {
                                                case 200:
                                                    return (response.getEntity() == null ? null : EntityUtils.toString(response.getEntity(), StandardCharsets.ISO_8859_1));
                                                default:
                                                    return response.getFirstHeader("Location").getValue();
                                            }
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
    void staticImportsOfStatusConstants() {
        rewriteRun(
                //language=java
                java(
                        """
                                import static org.apache.commons.httpclient.HttpStatus.*;
                                import static org.apache.commons.httpclient.HttpStatus.SC_OK;

                                class A {
                                    boolean ok(int status) {
                                        return status == SC_OK || status == SC_NO_CONTENT;
                                    }
                                }
                                """,
                        """
                                import static org.apache.http.HttpStatus.*;
                                import static org.apache.http.HttpStatus.SC_OK;

                                class A {
                                    boolean ok(int status) {
                                        return status == SC_OK || status == SC_NO_CONTENT;
                                    }
                                }
                                """
                )
        );
    }

    @Test
    void removesUnusedImports() {
        rewriteRun(
                //language=java
                java(
                        """
                                import org.apache.commons.httpclient.*;
                                import org.apache.commons.httpclient.methods.GetMethod;

                                class A {
                                }
                                """,
                        """
                                class A {
                                }
                                """
                )
        );
    }

    @Test
    void importsCounterpartOfTypeImportedOnDemand() {
        rewriteRun(
                //language=java
                java(
                        """
                                import org.apache.commons.httpclient.HttpClient;
                                import org.apache.commons.httpclient.HttpMethod;
                                import org.apache.commons.httpclient.methods.*;

                                import java.io.IOException;

                                class A {
                                    private void put(HttpClient client, String url) throws IOException {
                                        HttpMethod put = new PutMethod(url);
                                        try {
                                            client.executeMethod(put);
                                        } finally {
                                            put.releaseConnection();
                                        }
                                    }
                                }
                                """,
                        """
                                import org.apache.http.client.HttpClient;
                                import org.apache.http.client.methods.HttpPut;
                                import org.apache.http.client.methods.HttpRequestBase;

                                import java.io.IOException;

                                class A {
                                    private void put(HttpClient client, String url) throws IOException {
                                        HttpRequestBase put = new HttpPut(url);
                                        try {
                                            client.execute(put);
                                        } finally {
                                            put.releaseConnection();
                                        }
                                    }
                                }
                                """
                )
        );
    }

    @Nested
    class NoChange {

        private Consumer<RecipeSpec> because(String reason) {
            return spec -> spec.dataTable(CommonsHttpClient3Unmigrated.Row.class, rows -> assertThat(rows)
                    .extracting(CommonsHttpClient3Unmigrated.Row::getReason)
                    .anySatisfy(r -> assertThat(r).startsWith(reason)));
        }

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
                                            try {
                                                return client.executeMethod(get);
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
        void unusedImportOfUnsupportedType() {
            rewriteRun(
                    because("Uses `org.apache.commons.httpclient.Cookie`"),
                    //language=java
                    java(
                            """
                                    import org.apache.commons.httpclient.Cookie;

                                    class A {
                                    }
                                    """
                    )
            );
        }

        @Test
        void responseReadOutsideTheBlockThatExecutes() {
            rewriteRun(
                    because("Reads the response of `get` outside of the statements that follow its execution"),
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
                    because("Reads the response body of `get` more than once"),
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
                    because("Method `create` is not private"),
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
                    because("Creates a `StringRequestEntity` whose content type is not a literal MIME type"),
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
        void blankContentType() {
            rewriteRun(
                    because("Creates a `StringRequestEntity` whose content type is not a literal MIME type"),
                    //language=java
                    java(
                            """
                                    import org.apache.commons.httpclient.methods.StringRequestEntity;

                                    class A {
                                        Object entity(String xml) throws Exception {
                                            return new StringRequestEntity(xml, "", "UTF-8");
                                        }
                                    }
                                    """
                    )
            );
        }

        @Test
        void executeInLoopCondition() {
            rewriteRun(
                    because("Executes a method in an expression that cannot be split into statements"),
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
        void preservesAssignmentTargetEvaluationOrder() {
            rewriteRun(
                    because("Executes a method in an expression that cannot be split into statements"),
                    //language=java
                    java(
                            """
                                    import org.apache.commons.httpclient.HttpClient;
                                    import org.apache.commons.httpclient.methods.PostMethod;

                                    import java.io.IOException;
                                    import java.util.function.IntSupplier;

                                    class A {
                                        void send(String url, int[] statuses, IntSupplier index) throws IOException {
                                            HttpClient client = new HttpClient();
                                            PostMethod post = new PostMethod(url);
                                            try {
                                                statuses[index.getAsInt()] = client.executeMethod(post);
                                            } finally {
                                                post.releaseConnection();
                                            }
                                        }
                                    }
                                    """
                    )
            );
        }

        @Test
        void methodObjectReassigned() {
            rewriteRun(
                    because("Assigns another method object to `get`"),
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
                    because("Executes `get` more than once"),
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
                    because("Executes a method object that is not a local variable"),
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
                    because("Field `client` is not private"),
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
                    because("Extends `"),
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
                    because("Refers to `"),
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

        @Test
        void twoExecutionsInOneDeclaration() {
            rewriteRun(
                    because("Executes a method in an expression that cannot be split into statements"),
                    //language=java
                    java(
                            """
                                    import org.apache.commons.httpclient.HttpClient;
                                    import org.apache.commons.httpclient.methods.GetMethod;

                                    class A {
                                        private int get(HttpClient client, String u1, String u2) throws Exception {
                                            GetMethod a = new GetMethod(u1);
                                            GetMethod b = new GetMethod(u2);
                                            int x = client.executeMethod(a), y = client.executeMethod(b);
                                            return x + y;
                                        }
                                    }
                                    """
                    )
            );
        }

        @Test
        void headerAsNameValuePair() {
            rewriteRun(
                    because("Declares a `NameValuePair` beside a `Header`"),
                    //language=java
                    java(
                            """
                                    import org.apache.commons.httpclient.HttpClient;
                                    import org.apache.commons.httpclient.NameValuePair;
                                    import org.apache.commons.httpclient.methods.GetMethod;

                                    class A {
                                        private String get(HttpClient client, String url) throws Exception {
                                            GetMethod get = new GetMethod(url);
                                            client.executeMethod(get);
                                            NameValuePair pair = get.getResponseHeader("X");
                                            return pair.getValue();
                                        }
                                    }
                                    """
                    )
            );
        }

        @Test
        void nonPrivateMethodThrowsHttpException() {
            rewriteRun(
                    because("Method `fail` is not private"),
                    //language=java
                    java(
                            """
                                    import org.apache.commons.httpclient.HttpException;

                                    class A {
                                        void fail() throws HttpException {
                                            throw new HttpException("failed");
                                        }
                                    }
                                    """
                    )
            );
        }

        @Test
        void nonPrivateMethodBoundByMethodClass() {
            rewriteRun(
                    because("Method `accept` is not private"),
                    //language=java
                    java(
                            """
                                    import org.apache.commons.httpclient.HttpMethod;

                                    class A {
                                        <T extends HttpMethod> T accept(T method) {
                                            method.setRequestHeader("Accept", "application/json");
                                            return method;
                                        }
                                    }
                                    """
                    )
            );
        }

        @Test
        void subclassOfMethodClassDeclaredElsewhere() {
            rewriteRun(
                    because("Uses `PatchMethod`, which extends an HttpClient 3 type"),
                    //language=java
                    java(
                            """
                                    import org.apache.commons.httpclient.methods.PostMethod;

                                    public class PatchMethod extends PostMethod {
                                        public PatchMethod(String url) {
                                            super(url);
                                        }
                                    }
                                    """
                    ),
                    //language=java
                    java(
                            """
                                    import org.apache.commons.httpclient.HttpClient;

                                    class A {
                                        private int patch(HttpClient client, String url) throws Exception {
                                            PatchMethod patch = new PatchMethod(url);
                                            client.executeMethod(patch);
                                            return patch.getStatusCode();
                                        }
                                    }
                                    """
                    )
            );
        }

        @Test
        void inheritedClientField() {
            rewriteRun(
                    because("Refers to field `client` of `Base`"),
                    //language=java
                    java(
                            """
                                    import org.apache.commons.httpclient.HttpClient;

                                    public class Base {
                                        protected HttpClient client = new HttpClient();
                                    }
                                    """
                    ),
                    //language=java
                    java(
                            """
                                    import org.apache.commons.httpclient.methods.GetMethod;

                                    class B extends Base {
                                        private int get(String url) throws Exception {
                                            GetMethod get = new GetMethod(url);
                                            client.executeMethod(get);
                                            return get.getStatusCode();
                                        }
                                    }
                                    """
                    )
            );
        }

        @Test
        void charsetMayBeNull() {
            rewriteRun(
                    because("Creates a `StringRequestEntity` whose charset is not a literal or a constant"),
                    //language=java
                    java(
                            """
                                    import org.apache.commons.httpclient.methods.RequestEntity;
                                    import org.apache.commons.httpclient.methods.StringRequestEntity;

                                    class A {
                                        private RequestEntity entity(String json, String charset) throws Exception {
                                            return new StringRequestEntity(json, "application/json", charset);
                                        }
                                    }
                                    """
                    )
            );
        }

        @Test
        void connectionNotReleasedInFinally() {
            rewriteRun(
                    because("Does not release the connection of `get` in a `finally` block"),
                    //language=java
                    java(
                            """
                                    import org.apache.commons.httpclient.HttpClient;
                                    import org.apache.commons.httpclient.methods.GetMethod;

                                    class A {
                                        private String get(HttpClient client, String url) throws Exception {
                                            GetMethod get = new GetMethod(url);
                                            client.executeMethod(get);
                                            String body = get.getResponseBodyAsString();
                                            get.releaseConnection();
                                            return body;
                                        }
                                    }
                                    """
                    )
            );
        }

        @Test
        void moduleCompilesHttpClient3FromSource() {
            rewriteRun(
                    because("Is in a module that compiles Commons HttpClient 3.x from its own sources"),
                    //language=java
                    java(
                            """
                                    package org.apache.commons.httpclient.util;

                                    public class DateUtil {
                                    }
                                    """
                    ),
                    //language=java
                    java(
                            """
                                    import org.apache.commons.httpclient.HttpClient;
                                    import org.apache.commons.httpclient.methods.GetMethod;

                                    class A {
                                        private int get(HttpClient client, String url) throws Exception {
                                            GetMethod get = new GetMethod(url);
                                            try {
                                                return client.executeMethod(get);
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
        void lombokGeneratesConstructorFromClientField() {
            rewriteRun(
                    because("Has Lombok generate members of `A` from field `client`").andThen(spec -> spec.parser(JavaParser.fromJavaVersion()
                            .classpathFromResources(new InMemoryExecutionContext(), "commons-httpclient-3")
                            //language=java
                            .dependsOn("package lombok; public @interface RequiredArgsConstructor {}"))),
                    //language=java
                    java(
                            """
                                    import lombok.RequiredArgsConstructor;
                                    import org.apache.commons.httpclient.HttpClient;
                                    import org.apache.commons.httpclient.methods.GetMethod;

                                    @RequiredArgsConstructor
                                    class A {
                                        private final HttpClient client;

                                        private int get(String url) throws Exception {
                                            GetMethod get = new GetMethod(url);
                                            try {
                                                return client.executeMethod(get);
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
        void lombokGeneratesGetterOfClientField() {
            rewriteRun(
                    because("Has Lombok generate members of `A` from field `client`").andThen(spec -> spec.parser(JavaParser.fromJavaVersion()
                            .classpathFromResources(new InMemoryExecutionContext(), "commons-httpclient-3")
                            //language=java
                            .dependsOn("package lombok; public @interface Getter {}"))),
                    //language=java
                    java(
                            """
                                    import lombok.Getter;
                                    import org.apache.commons.httpclient.HttpClient;
                                    import org.apache.commons.httpclient.methods.GetMethod;

                                    class A {
                                        @Getter
                                        private final HttpClient client = new HttpClient();

                                        private int get(String url) throws Exception {
                                            GetMethod get = new GetMethod(url);
                                            try {
                                                return client.executeMethod(get);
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
        void injectedClientField() {
            rewriteRun(
                    because("Field `client` has an HttpClient 3 type and is annotated with `@Autowired`").andThen(spec -> spec.parser(JavaParser.fromJavaVersion()
                            .classpathFromResources(new InMemoryExecutionContext(), "commons-httpclient-3")
                            //language=java
                            .dependsOn("package org.springframework.beans.factory.annotation; public @interface Autowired {}"))),
                    //language=java
                    java(
                            """
                                    import org.apache.commons.httpclient.HttpClient;
                                    import org.apache.commons.httpclient.methods.GetMethod;
                                    import org.springframework.beans.factory.annotation.Autowired;

                                    class A {
                                        @Autowired
                                        private HttpClient client;

                                        private int get(String url) throws Exception {
                                            GetMethod get = new GetMethod(url);
                                            try {
                                                return client.executeMethod(get);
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
        void catchesHttpExceptionThatCodeElsewhereThrows() {
            rewriteRun(
                    because("Catches `HttpException` in a `try` block that does not execute a method"),
                    //language=java
                    java(
                            """
                                    import java.io.IOException;

                                    public class Helper {
                                        public void request() throws IOException {
                                        }
                                    }
                                    """
                    ),
                    //language=java
                    java(
                            """
                                    import org.apache.commons.httpclient.HttpException;

                                    import java.io.IOException;

                                    class A {
                                        void call(Helper helper) {
                                            try {
                                                helper.request();
                                            } catch (HttpException e) {
                                                System.out.println("protocol " + e.getMessage());
                                            } catch (IOException e) {
                                                System.out.println("io " + e.getMessage());
                                            }
                                        }
                                    }
                                    """
                    )
            );
        }

        @Test
        void recordComponent() {
            rewriteRun(
                    because("Record `A` has component `client` with an HttpClient 3 type"),
                    //language=java
                    java(
                            """
                                    import org.apache.commons.httpclient.HttpClient;
                                    import org.apache.commons.httpclient.methods.GetMethod;

                                    record A(HttpClient client) {
                                        private int get(String url) throws Exception {
                                            GetMethod get = new GetMethod(url);
                                            try {
                                                return client.executeMethod(get);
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
        void annotatedPrivateMethod() {
            rewriteRun(
                    because("Method `httpClient` takes, returns or throws an HttpClient 3 type and is annotated with `@Bean`")
                            .andThen(spec -> spec.parser(JavaParser.fromJavaVersion()
                                    .classpathFromResources(new InMemoryExecutionContext(), "commons-httpclient-3")
                                    //language=java
                                    .dependsOn("package org.springframework.context.annotation; public @interface Bean {}"))),
                    //language=java
                    java(
                            """
                                    import org.apache.commons.httpclient.HttpClient;
                                    import org.springframework.context.annotation.Bean;

                                    class A {
                                        @Bean
                                        private HttpClient httpClient() {
                                            return new HttpClient();
                                        }
                                    }
                                    """
                    )
            );
        }

        @Test
        void instanceOfHttpException() {
            rewriteRun(
                    because("Checks whether an exception is an `HttpException`, which code outside this file may throw"),
                    //language=java
                    java(
                            """
                                    import org.apache.commons.httpclient.HttpException;

                                    class A {
                                        boolean protocolError(Exception e) {
                                            return e instanceof HttpException;
                                        }
                                    }
                                    """
                    )
            );
        }

        @Test
        void headerHandedToRawList() {
            rewriteRun(
                    because("Hands an HttpClient 3 object to `List.add` as"),
                    //language=java
                    java(
                            """
                                    import org.apache.commons.httpclient.Header;

                                    import java.util.ArrayList;
                                    import java.util.List;
                                    import java.util.Map;

                                    class A {
                                        private void headers(Map<String, Object> context) {
                                            List headers = new ArrayList();
                                            headers.add(new Header("activityID", "1"));
                                            context.put("headers", headers);
                                        }
                                    }
                                    """
                    )
            );
        }

        @Test
        void methodObjectHandedToMapOfObjects() {
            rewriteRun(
                    because("Hands an HttpClient 3 object to `Map.put` as `Object`"),
                    //language=java
                    java(
                            """
                                    import org.apache.commons.httpclient.methods.GetMethod;

                                    import java.util.Map;

                                    class A {
                                        private void request(Map<String, Object> context, String url) {
                                            context.put("request", new GetMethod(url));
                                        }
                                    }
                                    """
                    )
            );
        }
    }
}
