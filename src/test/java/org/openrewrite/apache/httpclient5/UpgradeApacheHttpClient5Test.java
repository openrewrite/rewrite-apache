/*
 * Copyright 2024 the original author or authors.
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
import org.openrewrite.Issue;
import org.openrewrite.java.JavaParser;
import org.openrewrite.test.*;
import org.openrewrite.test.RecipeQualityValidation.ParserTypes;

import static org.assertj.core.api.Assertions.assertThat;
import static org.openrewrite.gradle.Assertions.buildGradle;
import static org.openrewrite.gradle.toolingapi.Assertions.withToolingApi;
import static org.openrewrite.java.Assertions.*;
import static org.openrewrite.maven.Assertions.pomXml;

class UpgradeApacheHttpClient5Test implements RewriteTest {

    @Override
    public void defaults(RecipeSpec spec) {
        spec
                .parser(JavaParser.fromJavaVersion().classpathFromResources(new InMemoryExecutionContext(),
                        "httpclient-4",
                        "httpcore-4",
                        "httpmime-4",
                        "httpclient5",
                        "httpcore5"))
                .recipeFromResources("org.openrewrite.apache.httpclient5.UpgradeApacheHttpClient_5");
    }

    @DocumentExample
    @Test
    void importReplacementsInGroupsWithSomeSpecificMappings() {
        rewriteRun(
                //language=java
                java(
                        """
                                import org.apache.http.HttpEntity;
                                import org.apache.http.client.methods.HttpGet;
                                import org.apache.http.client.methods.HttpUriRequest;
                                import org.apache.http.entity.ContentType;
                                import org.apache.http.entity.mime.MinimalField;
                                import org.apache.http.entity.mime.MultipartEntityBuilder;
                                import org.apache.http.entity.mime.content.StringBody;
                                import org.apache.http.util.EntityUtils;

                                class A {
                                    void method(HttpEntity entity, String urlStr) throws Exception {
                                        HttpUriRequest getRequest = new HttpGet(urlStr);
                                        MultipartEntityBuilder builder = MultipartEntityBuilder.create();
                                        StringBody body = new StringBody("stringbody", ContentType.TEXT_PLAIN);
                                        MinimalField field = new MinimalField("A", "B");
                                        EntityUtils.consume(entity);
                                    }
                                }
                                """,
                        """
                                import org.apache.hc.core5.http.ContentType;
                                import org.apache.hc.core5.http.io.entity.EntityUtils;
                                import org.apache.hc.core5.http.HttpEntity;
                                import org.apache.hc.client5.http.classic.methods.HttpGet;
                                import org.apache.hc.client5.http.classic.methods.HttpUriRequest;
                                import org.apache.hc.client5.http.entity.mime.MimeField;
                                import org.apache.hc.client5.http.entity.mime.MultipartEntityBuilder;
                                import org.apache.hc.client5.http.entity.mime.StringBody;

                                class A {
                                    void method(HttpEntity entity, String urlStr) throws Exception {
                                        HttpUriRequest getRequest = new HttpGet(urlStr);
                                        MultipartEntityBuilder builder = MultipartEntityBuilder.create();
                                        StringBody body = new StringBody("stringbody", ContentType.TEXT_PLAIN);
                                        MimeField field = new MimeField("A", "B");
                                        EntityUtils.consume(entity);
                                    }
                                }
                                """
                )
        );
    }

    @Test
    void preventsChangingOfParamsPackageAndAddsNotice() {
        rewriteRun(
                //language=java
                java(
                        """
                                import org.apache.http.HttpEntity;
                                import org.apache.http.params.HttpParams;
                                class A {}
                                """,
                        """
                                import org.apache.hc.core5.http.HttpEntity;
                                /* No generic migration for classes in the `org.apache.http.params` package exists, please migrate manually */
                                import org.apache.http.params.HttpParams;
                                class A {}
                                """
                )
        );
    }

    @Test
    void ensureEntityMimeAloneMigrated() {
        rewriteRun(
                //language=java
                java(
                        """
                                import org.apache.http.entity.mime.MultipartEntityBuilder;

                                class A {
                                    MultipartEntityBuilder builder = MultipartEntityBuilder.create();
                                }
                                """,
                        """
                                import org.apache.hc.client5.http.entity.mime.MultipartEntityBuilder;

                                class A {
                                    MultipartEntityBuilder builder = MultipartEntityBuilder.create();
                                }
                                """
                )
        );
    }

    @Test
    void doesNotMigrateAlreadyCorrectPackage() {
        rewriteRun(
                //language=java
                java(
                        """
                                import org.apache.hc.core5.http.ContentType;
                                import org.apache.hc.core5.http.io.entity.EntityUtils;
                                import org.apache.hc.core5.http.HttpEntity;
                                import org.apache.hc.client5.http.classic.methods.HttpGet;
                                import org.apache.hc.client5.http.classic.methods.HttpUriRequest;
                                import org.apache.hc.client5.http.entity.mime.MultipartEntityBuilder;
                                import org.apache.hc.client5.http.entity.mime.StringBody;

                                class A {
                                    void method(HttpEntity entity, String urlStr) throws Exception {
                                        HttpUriRequest getRequest = new HttpGet(urlStr);
                                        MultipartEntityBuilder builder = MultipartEntityBuilder.create();
                                        StringBody body = new StringBody("stringbody", ContentType.TEXT_PLAIN);
                                        EntityUtils.consume(entity);
                                    }
                                }
                                """
                )
        );
    }

    @Test
    void addTimeUnitsToTimeoutAndDurationMethods() {
        rewriteRun(
                // ChangeType keeps HttpClient 4's RequestConfig.Builder, which has no setConnectTimeout(long, TimeUnit) for AddTimeUnitArgument to find
                spec -> spec.recipeQualityValidation(RecipeQualityValidation.builder().parserTypedTrees(false).build()),
                //language=java
                java(
                        """
                                import org.apache.http.client.config.RequestConfig;
                                import org.apache.http.config.SocketConfig;

                                class A {
                                    void method() {
                                        int connectTimeout = 500;
                                        RequestConfig.custom()
                                            .setConnectionRequestTimeout(300)
                                            .setConnectTimeout(connectTimeout)
                                            .setSocketTimeout(connectTimeout * 10);

                                        long linger = 420;
                                        SocketConfig.custom()
                                            .setSoTimeout(1000)
                                            .setSoLinger((int) linger);
                                    }
                                }
                                """,
                        """
                                import org.apache.hc.client5.http.config.RequestConfig;
                                import org.apache.hc.core5.http.io.SocketConfig;

                                import java.util.concurrent.TimeUnit;

                                class A {
                                    void method() {
                                        int connectTimeout = 500;
                                        RequestConfig.custom()
                                            .setConnectionRequestTimeout(300, TimeUnit.MILLISECONDS)
                                            .setConnectTimeout(connectTimeout, TimeUnit.MILLISECONDS)
                                            .setResponseTimeout(connectTimeout * 10, TimeUnit.MILLISECONDS);

                                        long linger = 420;
                                        SocketConfig.custom()
                                            .setSoTimeout(1000, TimeUnit.MILLISECONDS)
                                            .setSoLinger((int) linger, TimeUnit.MILLISECONDS);
                                    }
                                }
                                """
                )
        );
    }

    @Test
    void convertRequestBuilderToClassicRequestBuilder() {
        rewriteRun(
                // ChangePackage and ChangeType keep HttpClient 4's members on the types they rename
                spec -> spec.recipeQualityValidation(RecipeQualityValidation.builder().parserTypedTrees(ParserTypes.Off).build()),
                //language=java
                java(
                        """
                                import org.apache.http.client.methods.CloseableHttpResponse;
                                import org.apache.http.client.methods.HttpUriRequest;
                                import org.apache.http.impl.client.CloseableHttpClient;
                                import org.apache.http.impl.client.HttpClientBuilder;
                                import org.apache.http.client.methods.RequestBuilder;

                                import java.io.IOException;

                                class A {
                                    void method() throws IOException {
                                        RequestBuilder requestBuilder = RequestBuilder.get("https://moderne.io");
                                        HttpUriRequest request = requestBuilder.build();
                                        CloseableHttpClient instance = HttpClientBuilder.create().build();
                                        CloseableHttpResponse response = instance.execute(request);
                                    }
                                }
                                """,
                        """
                                import org.apache.hc.client5.http.impl.classic.CloseableHttpResponse;
                                import org.apache.hc.client5.http.impl.classic.CloseableHttpClient;
                                import org.apache.hc.client5.http.impl.classic.HttpClientBuilder;
                                import org.apache.hc.core5.http.ClassicHttpRequest;
                                import org.apache.hc.core5.http.io.support.ClassicRequestBuilder;

                                import java.io.IOException;

                                class A {
                                    void method() throws IOException {
                                        ClassicRequestBuilder requestBuilder = ClassicRequestBuilder.get("https://moderne.io");
                                        ClassicHttpRequest request = requestBuilder.build();
                                        CloseableHttpClient instance = HttpClientBuilder.create().build();
                                        CloseableHttpResponse response = instance.execute(request);
                                    }
                                }
                                """
                )
        );
    }

    @Test
    void changeUsernamePasswordCredentials() {
        rewriteRun(
                //language=java
                java(
                        """
                                import org.apache.http.auth.UsernamePasswordCredentials;

                                class Example {
                                    void method() {
                                        UsernamePasswordCredentials credentials = new UsernamePasswordCredentials("username", "password");
                                    }
                                }
                                """,
                        """
                                import org.apache.hc.client5.http.auth.UsernamePasswordCredentials;

                                class Example {
                                    void method() {
                                        UsernamePasswordCredentials credentials = new UsernamePasswordCredentials("username", "password".toCharArray());
                                    }
                                }
                                """
                )
        );
    }

    // For `setStaleConnectionCheckEnabled(true)`, keep unchanged, need another PR to migrate it
    // Packages are changed because of other recipes
    @Test
    void setStaleConnectionCheckEnabledTrue() {
        rewriteRun(
                // Keeps setStaleConnectionCheckEnabled, which HttpClient 5 removed
                spec -> spec.recipeQualityValidation(RecipeQualityValidation.builder().compilableOutput(false).build()),
                //language=java
                java(
                        """
                                import org.apache.http.client.config.RequestConfig;
                                import org.apache.http.impl.client.CloseableHttpClient;
                                import org.apache.http.impl.client.HttpClientBuilder;

                                class Example {
                                    CloseableHttpClient client() {
                                        RequestConfig requestConfig = RequestConfig.custom().setStaleConnectionCheckEnabled(true).build();

                                        return HttpClientBuilder.create()
                                            .setDefaultRequestConfig(requestConfig)
                                            .build();
                                    }
                                }
                                """,
                        """
                                import org.apache.hc.client5.http.config.RequestConfig;
                                import org.apache.hc.client5.http.impl.classic.CloseableHttpClient;
                                import org.apache.hc.client5.http.impl.classic.HttpClientBuilder;

                                class Example {
                                    CloseableHttpClient client() {
                                        RequestConfig requestConfig = RequestConfig.custom().setStaleConnectionCheckEnabled(true).build();

                                        return HttpClientBuilder.create()
                                            .setDefaultRequestConfig(requestConfig)
                                            .build();
                                    }
                                }
                                """
                )
        );
    }

    // For `setStaleConnectionCheckEnabled(false)`, with an existing `connManager`, just call `connManager.setValidateAfterInactivity(TimeValue.NEG_ONE_MILLISECOND);`
    @Test
    void setStaleConnectionCheckEnabledFalseWithConnManager() {
        rewriteRun(
                // ChangePackage and ChangeType keep HttpClient 4's members on the types they rename
                spec -> spec.recipeQualityValidation(RecipeQualityValidation.builder().parserTypedTrees(false).build()),
                //language=java
                java(
                        """
                                import org.apache.http.client.config.RequestConfig;
                                import org.apache.http.impl.client.CloseableHttpClient;
                                import org.apache.http.impl.client.HttpClientBuilder;
                                import org.apache.http.impl.conn.PoolingHttpClientConnectionManager;

                                class Example {
                                    CloseableHttpClient client() {
                                        RequestConfig requestConfig = RequestConfig.custom().setStaleConnectionCheckEnabled(false).build();

                                        PoolingHttpClientConnectionManager connManager = new PoolingHttpClientConnectionManager();

                                        return HttpClientBuilder.create()
                                            .setConnectionManager(connManager)
                                            .setDefaultRequestConfig(requestConfig)
                                            .build();
                                    }
                                }
                                """,
                        """
                                import org.apache.hc.core5.util.TimeValue;
                                import org.apache.hc.client5.http.config.RequestConfig;
                                import org.apache.hc.client5.http.impl.classic.CloseableHttpClient;
                                import org.apache.hc.client5.http.impl.classic.HttpClientBuilder;
                                import org.apache.hc.client5.http.impl.io.PoolingHttpClientConnectionManager;

                                class Example {
                                    CloseableHttpClient client() {
                                        RequestConfig requestConfig = RequestConfig.custom().build();

                                        PoolingHttpClientConnectionManager connManager = new PoolingHttpClientConnectionManager();
                                        connManager.setValidateAfterInactivity(TimeValue.NEG_ONE_MILLISECOND);

                                        return HttpClientBuilder.create()
                                            .setConnectionManager(connManager)
                                            .setDefaultRequestConfig(requestConfig)
                                            .build();
                                    }
                                }
                                """
                )
        );
    }

    // For `setStaleConnectionCheckEnabled(false)`, without an existing `connManager`, have to create one first, then call `setConnectionManager(connManager)`
    @Test
    void setStaleConnectionCheckEnabledFalseWithoutConnManager() {
        rewriteRun(
                // We call `setConnectionManager` on a HC4 client builder, with a HC5 connection manager argument
                spec -> spec.recipeQualityValidation(RecipeQualityValidation.builder().types(TypeValidation.all().methodInvocations(false)).build()),
                //language=java
                java(
                        """
                                import org.apache.http.client.config.RequestConfig;
                                import org.apache.http.impl.client.CloseableHttpClient;
                                import org.apache.http.impl.client.HttpClientBuilder;

                                class Example {
                                    CloseableHttpClient client() {
                                        RequestConfig requestConfig = RequestConfig.custom().setStaleConnectionCheckEnabled(false).build();

                                        return HttpClientBuilder.create()
                                            .setDefaultRequestConfig(requestConfig)
                                            .build();
                                    }
                                }
                                """,
                        """
                                import org.apache.hc.client5.http.impl.io.PoolingHttpClientConnectionManager;
                                import org.apache.hc.core5.util.TimeValue;
                                import org.apache.hc.client5.http.config.RequestConfig;
                                import org.apache.hc.client5.http.impl.classic.CloseableHttpClient;
                                import org.apache.hc.client5.http.impl.classic.HttpClientBuilder;

                                class Example {
                                    CloseableHttpClient client() {
                                        PoolingHttpClientConnectionManager poolingHttpClientConnectionManager = new PoolingHttpClientConnectionManager();
                                        poolingHttpClientConnectionManager.setValidateAfterInactivity(TimeValue.NEG_ONE_MILLISECOND);
                                        RequestConfig requestConfig = RequestConfig.custom().build();

                                        return HttpClientBuilder.create()
                                            .setDefaultRequestConfig(requestConfig).setConnectionManager(poolingHttpClientConnectionManager)
                                            .build();
                                    }
                                }
                                """
                )
        );
    }

    @Issue("https://github.com/openrewrite/rewrite-apache/issues/58")
    @Test
    void setRetryHandlerToSetRetryStrategy() {
        rewriteRun(
                //language=java
                java(
                        """
                                import org.apache.http.client.HttpRequestRetryHandler;
                                import org.apache.http.impl.client.HttpClientBuilder;

                                class A {
                                    void method(HttpRequestRetryHandler retryHandler) throws Exception {
                                        HttpClientBuilder builder = HttpClientBuilder.create()
                                            .setRetryHandler(retryHandler);
                                    }
                                }
                                """,
                        """
                                import org.apache.hc.client5.http.HttpRequestRetryStrategy;
                                import org.apache.hc.client5.http.impl.classic.HttpClientBuilder;

                                class A {
                                    void method(HttpRequestRetryStrategy retryHandler) throws Exception {
                                        HttpClientBuilder builder = HttpClientBuilder.create()
                                            .setRetryStrategy(retryHandler);
                                    }
                                }
                                """
                )
        );
    }

    @Test
    void evictIdleConnectionsWithTimeUnit() {
        rewriteRun(
                //language=java
                java(
                        """
                                import org.apache.http.impl.client.CloseableHttpClient;
                                import org.apache.http.impl.client.HttpClients;

                                import java.util.concurrent.TimeUnit;

                                class A {
                                    CloseableHttpClient open(long idleSeconds) {
                                        return HttpClients.custom()
                                            .evictIdleConnections(idleSeconds, TimeUnit.SECONDS)
                                            .build();
                                    }
                                }
                                """,
                        """
                                import org.apache.hc.client5.http.impl.classic.CloseableHttpClient;
                                import org.apache.hc.client5.http.impl.classic.HttpClients;
                                import org.apache.hc.core5.util.TimeValue;

                                import java.util.concurrent.TimeUnit;

                                class A {
                                    CloseableHttpClient open(long idleSeconds) {
                                        return HttpClients.custom()
                                            .evictIdleConnections(TimeValue.of(idleSeconds, TimeUnit.SECONDS))
                                            .build();
                                    }
                                }
                                """
                )
        );
    }

    @Test
    void getAllHeadersToGetHeaders() {
        rewriteRun(
                // ChangePackage and ChangeType keep HttpClient 4's members on the types they rename
                spec -> spec.recipeQualityValidation(RecipeQualityValidation.builder().parserTypedTrees(false).build()),
                //language=java
                java(
                        """
                                import org.apache.http.client.methods.CloseableHttpResponse;

                                class A {

                                    private void a() {
                                        CloseableHttpResponse httpResponse = null;
                                        httpResponse.getAllHeaders();
                                    }
                                }
                                """,
                        """
                                import org.apache.hc.client5.http.impl.classic.CloseableHttpResponse;

                                class A {

                                    private void a() {
                                        CloseableHttpResponse httpResponse = null;
                                        httpResponse.getHeaders();
                                    }
                                }
                                """
                )
        );
    }

    @Test
    void getAllHeadersToGetHeadersWhenRootPackageTypesAreUsed() {
        rewriteRun(
                // ChangePackage and ChangeType keep HttpClient 4's members on the types they rename
                spec -> spec.recipeQualityValidation(RecipeQualityValidation.builder().parserTypedTrees(false).build()),
                //language=java
                java(
                        """
                                import org.apache.http.Header;
                                import org.apache.http.HttpResponse;
                                import org.apache.http.client.methods.HttpGet;

                                import java.util.HashMap;
                                import java.util.Map;

                                class A {
                                    Map<String, String> headers(HttpResponse httpResponse) {
                                        Map<String, String> headers = new HashMap<>();
                                        Header[] allHeaders = httpResponse.getAllHeaders();
                                        for (Header header : allHeaders) {
                                            headers.put(header.getName(), header.getValue());
                                        }
                                        return headers;
                                    }

                                    int requestHeaders(HttpGet get) {
                                        return get.getAllHeaders().length;
                                    }
                                }
                                """,
                        """
                                import org.apache.hc.core5.http.ClassicHttpResponse;
                                import org.apache.hc.core5.http.Header;
                                import org.apache.hc.client5.http.classic.methods.HttpGet;

                                import java.util.HashMap;
                                import java.util.Map;

                                class A {
                                    Map<String, String> headers(ClassicHttpResponse httpResponse) {
                                        Map<String, String> headers = new HashMap<>();
                                        Header[] allHeaders = httpResponse.getHeaders();
                                        for (Header header : allHeaders) {
                                            headers.put(header.getName(), header.getValue());
                                        }
                                        return headers;
                                    }

                                    int requestHeaders(HttpGet get) {
                                        return get.getHeaders().length;
                                    }
                                }
                                """
                )
        );
    }

    @Test
    void getURIToGetUri() {
        rewriteRun(
                // ChangePackage and ChangeType keep HttpClient 4's members on the types they rename
                spec -> spec.recipeQualityValidation(RecipeQualityValidation.builder().parserTypedTrees(false).build()),
                //language=java
                java(
                        """
                                import java.net.URISyntaxException;
                                import org.apache.http.client.methods.HttpPost;

                                class A {

                                    private void a() throws URISyntaxException {
                                        HttpPost httpPost = new HttpPost("");
                                        httpPost.getURI();
                                    }
                                }
                                """,
                        """
                                import java.net.URISyntaxException;
                                import org.apache.hc.client5.http.classic.methods.HttpPost;

                                class A {

                                    private void a() throws URISyntaxException {
                                        HttpPost httpPost = new HttpPost("");
                                        httpPost.getUri();
                                    }
                                }
                                """
                )
        );
    }

    @Test
    void releaseConnectionToReset() {
        rewriteRun(
                //language=java
                java(
                        """
                                import java.net.URISyntaxException;
                                import org.apache.http.client.methods.HttpPost;

                                class A {

                                    private void a() throws URISyntaxException {
                                        HttpPost httpPost = new HttpPost("");
                                        httpPost.releaseConnection();
                                    }
                                }
                                """,
                        """
                                import java.net.URISyntaxException;
                                import org.apache.hc.client5.http.classic.methods.HttpPost;

                                class A {

                                    private void a() throws URISyntaxException {
                                        HttpPost httpPost = new HttpPost("");
                                        httpPost.reset();
                                    }
                                }
                                """
                )
        );
    }

    @Nested
    class NoChange {
        @Test
        void unrelatedTypesWithSameMethodNames() {
            rewriteRun(
                    //language=java
                    java(
                            """
                                    import java.net.URI;

                                    class Unrelated {
                                        Object[] getAllHeaders() { return new Object[0]; }
                                        URI getURI() { return null; }
                                        void releaseConnection() {}
                                        String getSchemeName() { return ""; }
                                        Unrelated setSocketTimeout(int timeout) { return this; }
                                        Unrelated setRetryHandler(Object handler) { return this; }
                                    }

                                    class A {
                                        void method(Unrelated unrelated) {
                                            unrelated.getAllHeaders();
                                            unrelated.getURI();
                                            unrelated.releaseConnection();
                                            unrelated.getSchemeName();
                                            unrelated.setSocketTimeout(10).setRetryHandler(null);
                                        }
                                    }
                                    """
                    )
            );
        }
    }

    @Issue("https://github.com/openrewrite/rewrite-apache/issues/67")
    @Test
    void credentialsProviderToStore() {
        rewriteRun(
                // ChangePackage and ChangeType keep HttpClient 4's members on the types they rename
                spec -> spec.recipeQualityValidation(RecipeQualityValidation.builder().parserTypedTrees(false).build()),
                java(
                        """
                                import org.apache.http.client.CredentialsProvider;
                                import org.apache.http.impl.client.BasicCredentialsProvider;

                                class ChangeSet {
                                    void foo() {
                                        CredentialsProvider cred = new BasicCredentialsProvider();
                                        cred.setCredentials(null, null);
                                    }
                                }
                                """,
                        """
                                import org.apache.hc.client5.http.auth.CredentialsStore;
                                import org.apache.hc.client5.http.impl.auth.BasicCredentialsProvider;

                                class ChangeSet {
                                    void foo() {
                                        CredentialsStore cred = new BasicCredentialsProvider();
                                        cred.setCredentials(null, null);
                                    }
                                }
                                """
                ),
                java(
                        """
                                import org.apache.http.client.CredentialsProvider;

                                class ChangeClear {
                                    void foo(CredentialsProvider cred) {
                                        cred.clear();
                                    }
                                }
                                """,
                        """
                                import org.apache.hc.client5.http.auth.CredentialsStore;

                                class ChangeClear {
                                    void foo(CredentialsStore cred) {
                                        cred.clear();
                                    }
                                }
                                """
                ),
                java(
                        """
                                import org.apache.http.client.CredentialsProvider;

                                class KeepProviderForGet {
                                    void foo(CredentialsProvider cred) {
                                        cred.getCredentials(null, null);
                                    }
                                }
                                """,
                        """
                                import org.apache.hc.client5.http.auth.CredentialsProvider;

                                class KeepProviderForGet {
                                    void foo(CredentialsProvider cred) {
                                        cred.getCredentials(null, null);
                                    }
                                }
                                """
                )
        );
    }

    @Test
    void authSchemeMigrations() {
        rewriteRun(
                //language=java
                java(
                        """
                                import org.apache.http.auth.AuthScheme;
                                import org.apache.http.auth.AuthSchemeProvider;
                                import org.apache.http.client.config.AuthSchemes;
                                import org.apache.http.impl.auth.BasicScheme;
                                import org.apache.http.impl.auth.BasicSchemeFactory;
                                import org.apache.http.impl.auth.DigestSchemeFactory;
                                import org.apache.http.protocol.HttpContext;

                                import java.nio.charset.StandardCharsets;

                                class A {
                                    boolean method(HttpContext context) {
                                        AuthSchemeProvider provider = new BasicSchemeFactory(StandardCharsets.UTF_16);
                                        AuthSchemeProvider provider2 = new DigestSchemeFactory(StandardCharsets.ISO_8859_1);
                                        AuthScheme scheme = provider.create(context);
                                        return scheme instanceof BasicScheme && scheme.getSchemeName().equals(AuthSchemes.BASIC);
                                    }
                                }
                                """,
                        """
                                import org.apache.hc.client5.http.auth.AuthScheme;
                                import org.apache.hc.client5.http.auth.AuthSchemeFactory;
                                import org.apache.hc.client5.http.auth.StandardAuthScheme;
                                import org.apache.hc.client5.http.impl.auth.BasicScheme;
                                import org.apache.hc.client5.http.impl.auth.BasicSchemeFactory;
                                import org.apache.hc.client5.http.impl.auth.DigestSchemeFactory;
                                import org.apache.hc.core5.http.protocol.HttpContext;

                                class A {
                                    boolean method(HttpContext context) {
                                        AuthSchemeFactory provider = new BasicSchemeFactory();
                                        AuthSchemeFactory provider2 = new DigestSchemeFactory();
                                        AuthScheme scheme = provider.create(context);
                                        return scheme instanceof BasicScheme && scheme.getName().equals(StandardAuthScheme.BASIC);
                                    }
                                }
                                """
                )
        );
    }

    @Test
    void proxyAuthenticationStrategyToDefaultAuthenticationStrategy() {
        rewriteRun(
                //language=java
                java(
                        """
                                import org.apache.http.impl.client.ProxyAuthenticationStrategy;

                                class A {
                                    ProxyAuthenticationStrategy strategy = new ProxyAuthenticationStrategy();
                                }
                                """,
                        """
                                import org.apache.hc.client5.http.impl.DefaultAuthenticationStrategy;

                                class A {
                                    DefaultAuthenticationStrategy strategy = new DefaultAuthenticationStrategy();
                                }
                                """
                )
        );
    }

    @Test
    void httpConstantsAndTypes() {
        rewriteRun(
                //language=java
                java(
                        """
                                import org.apache.http.entity.mime.HttpMultipartMode;
                                import org.apache.http.protocol.HTTP;

                                class A {
                                    void method() {
                                        HttpMultipartMode a = HttpMultipartMode.BROWSER_COMPATIBLE;
                                        HttpMultipartMode b = HttpMultipartMode.STRICT;

                                        String c = HTTP.CONN_KEEP_ALIVE;
                                        String d = HTTP.CONTENT_LEN;
                                        String e = HTTP.CONTENT_ENCODING;
                                    }
                                }
                                """,
                        """
                                import org.apache.hc.client5.http.entity.mime.HttpMultipartMode;
                                import org.apache.hc.core5.http.HttpHeaders;

                                class A {
                                    void method() {
                                        HttpMultipartMode a = HttpMultipartMode.LEGACY;
                                        HttpMultipartMode b = HttpMultipartMode.STRICT;

                                        String c = HttpHeaders.KEEP_ALIVE;
                                        String d = HttpHeaders.CONTENT_LENGTH;
                                        String e = HttpHeaders.CONTENT_ENCODING;
                                    }
                                }
                                """
                )
        );
    }

    @Issue("https://github.com/moderneinc/customer-requests/issues/1561")
    @Test
    void migratesGetDefaultHostnameVerifier() {
        rewriteRun(
                //language=java
                java(
                        """
                                import javax.net.ssl.HostnameVerifier;

                                import org.apache.http.conn.ssl.SSLConnectionSocketFactory;

                                class A {
                                    HostnameVerifier getVerifier() {
                                        return SSLConnectionSocketFactory.getDefaultHostnameVerifier();
                                    }
                                }
                                """,
                        """
                                import org.apache.hc.client5.http.ssl.HttpsSupport;

                                import javax.net.ssl.HostnameVerifier;

                                class A {
                                    HostnameVerifier getVerifier() {
                                        return HttpsSupport.getDefaultHostnameVerifier();
                                    }
                                }
                                """
                )
        );
    }

    @Nested
    class Dependencies {

        private static final String HTTPCLIENT5_DEPENDENCY =
                "<groupId>org\\.apache\\.httpcomponents\\.client5</groupId>\\s*<artifactId>httpclient5</artifactId>\\s*<version>5\\.\\d+\\.\\d+</version>";

        @Test
        void migrateGradleDependencies() {
            rewriteRun(
                    spec -> spec.beforeRecipe(withToolingApi()),
                    mavenProject("proj",
                            srcMainJava(
                                    //language=java
                                    java(
                                            """
                                                    import org.apache.http.impl.client.CloseableHttpClient;
                                                    import org.apache.http.impl.client.HttpClients;

                                                    public class A {
                                                        CloseableHttpClient getClient() {
                                                            return HttpClients.createDefault();
                                                        }
                                                    }
                                                    """,
                                            """
                                                    import org.apache.hc.client5.http.impl.classic.CloseableHttpClient;
                                                    import org.apache.hc.client5.http.impl.classic.HttpClients;

                                                    public class A {
                                                        CloseableHttpClient getClient() {
                                                            return HttpClients.createDefault();
                                                        }
                                                    }
                                                    """
                                    )
                            ),
                            buildGradle(
                                    //language=groovy
                                    """
                                            plugins {
                                                id 'java-library'
                                            }

                                            repositories {
                                                mavenCentral()
                                            }

                                            dependencies {
                                                implementation 'org.apache.httpcomponents:httpclient:4.5.14'
                                                implementation 'org.apache.httpcomponents:httpmime:4.5.14'
                                            }
                                            """,
                                    spec -> spec.after(gradle -> assertThat(gradle)
                                            .containsPattern("implementation 'org\\.apache\\.httpcomponents\\.client5:httpclient5:5\\.\\d+\\.\\d+'")
                                            .doesNotContain("org.apache.httpcomponents:httpclient:")
                                            .doesNotContain("httpmime")
                                            .actual())
                            )
                    )
            );
        }

        @Test
        void migrateDependencies() {
            rewriteRun(
                    mavenProject("proj",
                            srcMainJava(
                                    //language=java
                                    java(
                                            """
                                                    import org.apache.http.impl.client.CloseableHttpClient;
                                                    import org.apache.http.impl.client.HttpClients;

                                                    public class A {
                                                        CloseableHttpClient getClient() {
                                                            return HttpClients.createDefault();
                                                        }
                                                    }
                                                    """,
                                            """
                                                    import org.apache.hc.client5.http.impl.classic.CloseableHttpClient;
                                                    import org.apache.hc.client5.http.impl.classic.HttpClients;

                                                    public class A {
                                                        CloseableHttpClient getClient() {
                                                            return HttpClients.createDefault();
                                                        }
                                                    }
                                                    """
                                    )
                            ),
                            pomXml(
                                    //language=xml
                                    """
                                            <project>
                                                <modelVersion>4.0.0</modelVersion>
                                                <groupId>org.example</groupId>
                                                <artifactId>example</artifactId>
                                                <version>1.0.0</version>
                                                <dependencies>
                                                    <dependency>
                                                        <groupId>org.apache.httpcomponents</groupId>
                                                        <artifactId>httpmime</artifactId>
                                                        <version>4.5.14</version>
                                                    </dependency>
                                                    <dependency>
                                                        <groupId>org.apache.httpcomponents</groupId>
                                                        <artifactId>httpclient</artifactId>
                                                        <version>4.5.14</version>
                                                    </dependency>
                                                </dependencies>
                                            </project>
                                            """,
                                    spec -> spec.after(pom -> assertThat(pom)
                                            .containsPattern(HTTPCLIENT5_DEPENDENCY)
                                            .doesNotContain("<artifactId>httpclient</artifactId>")
                                            .doesNotContain("<artifactId>httpmime</artifactId>")
                                            .actual()))
                    )
            );
        }

        @Test
        void keepCommonsCodecThatHttpClient4BroughtAlong() {
            rewriteRun(
                    spec -> spec.parser(JavaParser.fromJavaVersion().classpathFromResources(new InMemoryExecutionContext(),
                            "httpclient-4",
                            "httpcore-4",
                            "httpclient5",
                            "httpcore5",
                            "commons-codec")),
                    mavenProject("proj",
                            srcMainJava(
                                    //language=java
                                    java(
                                            """
                                                    import org.apache.commons.codec.binary.Base64;
                                                    import org.apache.http.client.methods.HttpGet;

                                                    public class A {
                                                        String encode(byte[] bytes) {
                                                            return Base64.encodeBase64String(bytes);
                                                        }

                                                        HttpGet get(String url) {
                                                            return new HttpGet(url);
                                                        }
                                                    }
                                                    """,
                                            """
                                                    import org.apache.commons.codec.binary.Base64;
                                                    import org.apache.hc.client5.http.classic.methods.HttpGet;

                                                    public class A {
                                                        String encode(byte[] bytes) {
                                                            return Base64.encodeBase64String(bytes);
                                                        }

                                                        HttpGet get(String url) {
                                                            return new HttpGet(url);
                                                        }
                                                    }
                                                    """
                                    )
                            ),
                            pomXml(
                                    //language=xml
                                    """
                                            <project>
                                                <modelVersion>4.0.0</modelVersion>
                                                <groupId>org.example</groupId>
                                                <artifactId>example</artifactId>
                                                <version>1.0.0</version>
                                                <dependencies>
                                                    <dependency>
                                                        <groupId>org.apache.httpcomponents</groupId>
                                                        <artifactId>httpclient</artifactId>
                                                        <version>4.5.14</version>
                                                    </dependency>
                                                </dependencies>
                                            </project>
                                            """,
                                    spec -> spec.after(pom -> assertThat(pom)
                                            .containsPattern(HTTPCLIENT5_DEPENDENCY)
                                            .containsPattern("<groupId>commons-codec</groupId>\\s*<artifactId>commons-codec</artifactId>\\s*<version>1\\.\\d+(\\.\\d+)?</version>")
                                            .doesNotContain("<artifactId>httpclient</artifactId>")
                                            .actual())
                            )
                    )
            );
        }

        @Test
        void keepTheCommonsCodecVersionAMavenProjectDeclares() {
            rewriteRun(
                    spec -> spec.parser(JavaParser.fromJavaVersion().classpathFromResources(new InMemoryExecutionContext(),
                            "httpclient-4",
                            "httpcore-4",
                            "httpclient5",
                            "httpcore5",
                            "commons-codec")),
                    mavenProject("proj",
                            srcMainJava(
                                    //language=java
                                    java(
                                            """
                                                    import org.apache.commons.codec.binary.Base64;
                                                    import org.apache.http.client.methods.HttpGet;

                                                    public class A {
                                                        String encode(byte[] bytes) {
                                                            return Base64.encodeBase64String(bytes);
                                                        }

                                                        HttpGet get(String url) {
                                                            return new HttpGet(url);
                                                        }
                                                    }
                                                    """,
                                            """
                                                    import org.apache.commons.codec.binary.Base64;
                                                    import org.apache.hc.client5.http.classic.methods.HttpGet;

                                                    public class A {
                                                        String encode(byte[] bytes) {
                                                            return Base64.encodeBase64String(bytes);
                                                        }

                                                        HttpGet get(String url) {
                                                            return new HttpGet(url);
                                                        }
                                                    }
                                                    """
                                    )
                            ),
                            pomXml(
                                    //language=xml
                                    """
                                            <project>
                                                <modelVersion>4.0.0</modelVersion>
                                                <groupId>org.example</groupId>
                                                <artifactId>example</artifactId>
                                                <version>1.0.0</version>
                                                <dependencies>
                                                    <dependency>
                                                        <groupId>org.apache.httpcomponents</groupId>
                                                        <artifactId>httpclient</artifactId>
                                                        <version>4.5.14</version>
                                                    </dependency>
                                                    <dependency>
                                                        <groupId>commons-codec</groupId>
                                                        <artifactId>commons-codec</artifactId>
                                                        <version>1.15</version>
                                                    </dependency>
                                                </dependencies>
                                            </project>
                                            """,
                                    spec -> spec.after(pom -> assertThat(pom)
                                            .containsPattern(HTTPCLIENT5_DEPENDENCY)
                                            .containsPattern("<groupId>commons-codec</groupId>\\s*<artifactId>commons-codec</artifactId>\\s*<version>1\\.15</version>")
                                            .actual())
                            )
                    )
            );
        }

        @Test
        void keepTheCommonsCodecVersionAGradleProjectDeclares() {
            rewriteRun(
                    spec -> spec.beforeRecipe(withToolingApi())
                            .parser(JavaParser.fromJavaVersion().classpathFromResources(new InMemoryExecutionContext(),
                                    "httpclient-4",
                                    "httpcore-4",
                                    "httpclient5",
                                    "httpcore5",
                                    "commons-codec")),
                    mavenProject("proj",
                            srcMainJava(
                                    //language=java
                                    java(
                                            """
                                                    import org.apache.commons.codec.binary.Base64;
                                                    import org.apache.http.client.methods.HttpGet;

                                                    public class A {
                                                        String encode(byte[] bytes) {
                                                            return Base64.encodeBase64String(bytes);
                                                        }

                                                        HttpGet get(String url) {
                                                            return new HttpGet(url);
                                                        }
                                                    }
                                                    """,
                                            """
                                                    import org.apache.commons.codec.binary.Base64;
                                                    import org.apache.hc.client5.http.classic.methods.HttpGet;

                                                    public class A {
                                                        String encode(byte[] bytes) {
                                                            return Base64.encodeBase64String(bytes);
                                                        }

                                                        HttpGet get(String url) {
                                                            return new HttpGet(url);
                                                        }
                                                    }
                                                    """
                                    )
                            ),
                            buildGradle(
                                    //language=groovy
                                    """
                                            plugins {
                                                id 'java-library'
                                            }

                                            repositories {
                                                mavenCentral()
                                            }

                                            dependencies {
                                                implementation 'org.apache.httpcomponents:httpclient:4.5.14'
                                                implementation 'commons-codec:commons-codec:1.15'
                                            }
                                            """,
                                    spec -> spec.after(gradle -> assertThat(gradle)
                                            .containsPattern("implementation 'org\\.apache\\.httpcomponents\\.client5:httpclient5:5\\.\\d+\\.\\d+'")
                                            .contains("implementation 'commons-codec:commons-codec:1.15'")
                                            .actual())
                            )
                    )
            );
        }

        @Test
        void keepCommonsCodecThatHttpClient4BroughtAlongInGradle() {
            rewriteRun(
                    spec -> spec.beforeRecipe(withToolingApi())
                            .parser(JavaParser.fromJavaVersion().classpathFromResources(new InMemoryExecutionContext(),
                                    "httpclient-4",
                                    "httpcore-4",
                                    "httpclient5",
                                    "httpcore5",
                                    "commons-codec")),
                    mavenProject("proj",
                            srcMainJava(
                                    //language=java
                                    java(
                                            """
                                                    import org.apache.commons.codec.binary.Base64;
                                                    import org.apache.http.client.methods.HttpGet;

                                                    public class A {
                                                        String encode(byte[] bytes) {
                                                            return Base64.encodeBase64String(bytes);
                                                        }

                                                        HttpGet get(String url) {
                                                            return new HttpGet(url);
                                                        }
                                                    }
                                                    """,
                                            """
                                                    import org.apache.commons.codec.binary.Base64;
                                                    import org.apache.hc.client5.http.classic.methods.HttpGet;

                                                    public class A {
                                                        String encode(byte[] bytes) {
                                                            return Base64.encodeBase64String(bytes);
                                                        }

                                                        HttpGet get(String url) {
                                                            return new HttpGet(url);
                                                        }
                                                    }
                                                    """
                                    )
                            ),
                            buildGradle(
                                    //language=groovy
                                    """
                                            plugins {
                                                id 'java-library'
                                            }

                                            repositories {
                                                mavenCentral()
                                            }

                                            dependencies {
                                                implementation 'org.apache.httpcomponents:httpclient:4.5.14'
                                            }
                                            """,
                                    spec -> spec.after(gradle -> assertThat(gradle)
                                            .containsPattern("implementation 'org\\.apache\\.httpcomponents\\.client5:httpclient5:5\\.\\d+\\.\\d+'")
                                            .containsPattern("implementation 'commons-codec:commons-codec:1\\.\\d+(\\.\\d+)?'")
                                            .doesNotContain("org.apache.httpcomponents:httpclient:")
                                            .actual())
                            )
                    )
            );
        }

        @Test
        void migrateDependenciesForTransitive() {
            rewriteRun(
                    mavenProject("project",
                            srcMainJava(
                                    //language=java
                                    java(
                                            """
                                                    import org.apache.http.impl.client.CloseableHttpClient;
                                                    import org.apache.http.impl.client.HttpClients;
                                                    public class A {
                                                        CloseableHttpClient getClient() {
                                                            return HttpClients.createDefault();
                                                        }
                                                    }
                                                    """,
                                            """
                                                    import org.apache.hc.client5.http.impl.classic.CloseableHttpClient;
                                                    import org.apache.hc.client5.http.impl.classic.HttpClients;
                                                    public class A {
                                                        CloseableHttpClient getClient() {
                                                            return HttpClients.createDefault();
                                                        }
                                                    }
                                                    """
                                    )
                            ),
                            pomXml(
                                    //language=xml
                                    """
                                            <project>
                                                <modelVersion>4.0.0</modelVersion>
                                                <groupId>org.example</groupId>
                                                <artifactId>example</artifactId>
                                                <version>1.0.0</version>
                                                <dependencies>
                                                    <dependency>
                                                        <groupId>org.apache.solr</groupId>
                                                        <artifactId>solr-solrj</artifactId>
                                                        <version>8.11.3</version>
                                                    </dependency>
                                                </dependencies>
                                            </project>
                                            """,
                                    spec -> spec.after(pom -> assertThat(pom)
                                            .containsPattern(HTTPCLIENT5_DEPENDENCY)
                                            .contains("<artifactId>solr-solrj</artifactId>")
                                            .actual()))));
        }

        @Test
        void ignoresExistingDependency() {
            rewriteRun(
                    //language=xml
                    pomXml(
                            """
                                    <project>
                                        <modelVersion>4.0.0</modelVersion>
                                        <groupId>org.example</groupId>
                                        <artifactId>example</artifactId>
                                        <version>1.0.0</version>
                                        <dependencies>
                                            <dependency>
                                                <groupId>org.apache.httpcomponents.client5</groupId>
                                                <artifactId>httpclient5</artifactId>
                                                <version>5.1</version>
                                            </dependency>
                                        </dependencies>
                                    </project>
                                    """
                    ));
        }

        @Test
        void migrateTransitiveParent() {
            rewriteRun(
                    mavenProject("parent",
                            pomXml(
                                    //language=xml
                                    """
                                            <project>
                                                <modelVersion>4.0.0</modelVersion>
                                                <groupId>org.example</groupId>
                                                <artifactId>parent</artifactId>
                                                <version>1.0.0</version>
                                                <packaging>pom</packaging>
                                                <dependencies>
                                                    <dependency>
                                                        <groupId>org.apache.httpcomponents</groupId>
                                                        <artifactId>httpmime</artifactId>
                                                        <version>4.5.14</version>
                                                    </dependency>
                                                    <dependency>
                                                        <groupId>org.apache.httpcomponents</groupId>
                                                        <artifactId>httpclient</artifactId>
                                                        <version>4.5.14</version>
                                                    </dependency>
                                                    <dependency>
                                                        <groupId>org.apache.httpcomponents</groupId>
                                                        <artifactId>httpcore</artifactId>
                                                        <version>4.4.16</version>
                                                    </dependency>
                                                </dependencies>
                                            </project>
                                            """,
                                    SourceSpec::skip
                            )
                    ),
                    mavenProject("child",
                            srcMainJava(
                                    //language=java
                                    java(
                                            """
                                                    import org.apache.http.impl.client.CloseableHttpClient;
                                                    import org.apache.http.impl.client.HttpClients;
                                                    public class A {
                                                        CloseableHttpClient getClient() {
                                                            return HttpClients.createDefault();
                                                        }
                                                    }
                                                    """,
                                            """
                                                    import org.apache.hc.client5.http.impl.classic.CloseableHttpClient;
                                                    import org.apache.hc.client5.http.impl.classic.HttpClients;
                                                    public class A {
                                                        CloseableHttpClient getClient() {
                                                            return HttpClients.createDefault();
                                                        }
                                                    }
                                                    """
                                    )
                            ),
                            pomXml(
                                    //language=xml
                                    """
                                            <project>
                                                <modelVersion>4.0.0</modelVersion>
                                                <groupId>org.example</groupId>
                                                <artifactId>example</artifactId>
                                                <version>1.0.0</version>
                                                <parent>
                                                    <groupId>org.example</groupId>
                                                    <artifactId>parent</artifactId>
                                                    <version>1.0.0</version>
                                                    <relativePath>../pom.xml</relativePath>
                                                </parent>
                                            </project>
                                            """,
                                    spec -> spec.after(pom -> assertThat(pom)
                                            .containsPattern(HTTPCLIENT5_DEPENDENCY)
                                            .contains("<relativePath>../pom.xml</relativePath>")
                                            .actual())
                            )
                    )
            );
        }

        @Issue("https://github.com/openrewrite/rewrite-apache/issues/89")
        @Test
        void shouldNotAddDependencyWhenOnlyAwsSdkIsUsed() {
            rewriteRun(
                    pomXml(
                            //language=xml
                            """
                                    <project>
                                        <modelVersion>4.0.0</modelVersion>
                                        <groupId>org.example</groupId>
                                        <artifactId>example</artifactId>
                                        <version>1.0.0</version>
                                        <dependencies>
                                            <dependency>
                                                <groupId>com.amazonaws</groupId>
                                                <artifactId>aws-java-sdk-s3</artifactId>
                                                <version>1.12.565</version>
                                            </dependency>
                                        </dependencies>
                                    </project>
                                    """
                    )
            );
        }

        @Test
        void skipsModulesThatDependOnRestAssured() {
            rewriteRun(
                    mavenProject("proj",
                            srcMainJava(
                                    //language=java
                                    java(
                                            """
                                                    import org.apache.http.impl.client.CloseableHttpClient;
                                                    import org.apache.http.impl.client.HttpClients;

                                                    public class A {
                                                        CloseableHttpClient getClient() {
                                                            return HttpClients.createDefault();
                                                        }
                                                    }
                                                    """
                                    )
                            ),
                            pomXml(
                                    //language=xml
                                    """
                                            <project>
                                                <modelVersion>4.0.0</modelVersion>
                                                <groupId>org.example</groupId>
                                                <artifactId>example</artifactId>
                                                <version>1.0.0</version>
                                                <dependencies>
                                                    <dependency>
                                                        <groupId>org.apache.httpcomponents</groupId>
                                                        <artifactId>httpclient</artifactId>
                                                        <version>4.5.14</version>
                                                    </dependency>
                                                    <dependency>
                                                        <groupId>io.rest-assured</groupId>
                                                        <artifactId>rest-assured</artifactId>
                                                        <version>5.5.0</version>
                                                    </dependency>
                                                </dependencies>
                                            </project>
                                            """
                            )
                    )
            );
        }

        @Test
        void stillMigratesWhenRestAssuredIsTestScopeOnly() {
            rewriteRun(
                    mavenProject("proj",
                            srcMainJava(
                                    //language=java
                                    java(
                                            """
                                                    import org.apache.http.impl.client.CloseableHttpClient;
                                                    import org.apache.http.impl.client.HttpClients;

                                                    public class A {
                                                        CloseableHttpClient getClient() {
                                                            return HttpClients.createDefault();
                                                        }
                                                    }
                                                    """,
                                            """
                                                    import org.apache.hc.client5.http.impl.classic.CloseableHttpClient;
                                                    import org.apache.hc.client5.http.impl.classic.HttpClients;

                                                    public class A {
                                                        CloseableHttpClient getClient() {
                                                            return HttpClients.createDefault();
                                                        }
                                                    }
                                                    """
                                    )
                            ),
                            pomXml(
                                    //language=xml
                                    """
                                            <project>
                                                <modelVersion>4.0.0</modelVersion>
                                                <groupId>org.example</groupId>
                                                <artifactId>example</artifactId>
                                                <version>1.0.0</version>
                                                <dependencies>
                                                    <dependency>
                                                        <groupId>org.apache.httpcomponents</groupId>
                                                        <artifactId>httpclient</artifactId>
                                                        <version>4.5.14</version>
                                                    </dependency>
                                                    <dependency>
                                                        <groupId>io.rest-assured</groupId>
                                                        <artifactId>rest-assured</artifactId>
                                                        <version>5.5.0</version>
                                                        <scope>test</scope>
                                                    </dependency>
                                                </dependencies>
                                            </project>
                                            """,
                                    spec -> spec.after(pom -> assertThat(pom)
                                            .containsPattern(HTTPCLIENT5_DEPENDENCY)
                                            .doesNotContain("<artifactId>httpclient</artifactId>")
                                            .contains("<artifactId>rest-assured</artifactId>")
                                            .actual())
                            )
                    )
            );
        }

        @Test
        void skipsModulesOverridingALibraryMethodThatUsesHttpClient4() {
            rewriteRun(
                    spec -> spec.parser(JavaParser.fromJavaVersion()
                            .classpathFromResources(new InMemoryExecutionContext(),
                                    "httpclient-4",
                                    "httpcore-4",
                                    "httpmime-4",
                                    "httpclient5",
                                    "httpcore5")
                            .dependsOn(
                                    //language=java
                                    """
                                            package org.example.lib;

                                            import org.apache.http.client.config.RequestConfig;

                                            public class SessionManager {
                                                public RequestConfig getDefaultRequestConfig() {
                                                    return RequestConfig.DEFAULT;
                                                }
                                            }
                                            """)),
                    mavenProject("proj",
                            srcMainJava(
                                    //language=java
                                    java(
                                            """
                                                    import org.apache.http.client.config.RequestConfig;
                                                    import org.example.lib.SessionManager;

                                                    class TimeoutSessionManager extends SessionManager {
                                                        @Override
                                                        public RequestConfig getDefaultRequestConfig() {
                                                            return RequestConfig.copy(super.getDefaultRequestConfig())
                                                              .setSocketTimeout(1000)
                                                              .build();
                                                        }
                                                    }
                                                    """
                                    )
                            )
                    )
            );
        }

        @Test
        void skipsModulesNarrowingTheReturnTypeOfALibraryMethodThatUsesHttpClient4() {
            rewriteRun(
                    spec -> spec.parser(JavaParser.fromJavaVersion()
                            .classpathFromResources(new InMemoryExecutionContext(),
                                    "httpclient-4",
                                    "httpcore-4",
                                    "httpmime-4",
                                    "httpclient5",
                                    "httpcore5")
                            .dependsOn(
                                    //language=java
                                    """
                                            package org.example.lib;

                                            import org.apache.http.impl.client.CloseableHttpClient;

                                            public abstract class ClientFactory {
                                                public abstract CloseableHttpClient create();
                                            }
                                            """,
                                    //language=java
                                    """
                                            package org.example.app;

                                            import org.apache.http.impl.client.CloseableHttpClient;

                                            public abstract class TracingHttpClient extends CloseableHttpClient {
                                            }
                                            """)),
                    mavenProject("proj",
                            srcMainJava(
                                    //language=java
                                    java(
                                            """
                                                    import org.example.app.TracingHttpClient;
                                                    import org.example.lib.ClientFactory;

                                                    abstract class TracingClientFactory extends ClientFactory {
                                                        @Override
                                                        public abstract TracingHttpClient create();
                                                    }
                                                    """
                                    ),
                                    //language=java
                                    java(
                                            """
                                                    import org.apache.http.client.config.RequestConfig;

                                                    class Config {
                                                        RequestConfig config = RequestConfig.DEFAULT;
                                                    }
                                                    """
                                    )
                            )
                    )
            );
        }

        @Test
        void stillMigratesAnOverrideOfAMethodDeclaredInTheSources() {
            rewriteRun(
                    mavenProject("proj",
                            srcMainJava(
                                    //language=java
                                    java(
                                            """
                                                    import org.apache.http.client.config.RequestConfig;

                                                    class Base {
                                                        RequestConfig config() {
                                                            return RequestConfig.DEFAULT;
                                                        }
                                                    }
                                                    """,
                                            """
                                                    import org.apache.hc.client5.http.config.RequestConfig;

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
                                                            return RequestConfig.DEFAULT;
                                                        }
                                                    }
                                                    """,
                                            """
                                                    import org.apache.hc.client5.http.config.RequestConfig;

                                                    class Derived extends Base {
                                                        @Override
                                                        RequestConfig config() {
                                                            return RequestConfig.DEFAULT;
                                                        }
                                                    }
                                                    """
                                    )
                            )
                    )
            );
        }
    }
}
