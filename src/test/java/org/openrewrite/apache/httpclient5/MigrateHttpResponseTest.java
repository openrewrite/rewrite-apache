/*
 * Copyright 2025 the original author or authors.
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
import org.openrewrite.test.RecipeQualityValidation.ParserTypes;
import org.openrewrite.test.RecipeSpec;
import org.openrewrite.test.RewriteTest;

import static org.openrewrite.java.Assertions.java;

class MigrateHttpResponseTest implements RewriteTest {
    @Override
    public void defaults(RecipeSpec spec) {
        spec.parser(JavaParser.fromJavaVersion()
                .classpathFromResources(new InMemoryExecutionContext(),
                        "httpclient-4",
                        "httpcore-4",
                        "httpclient5",
                        "httpcore5"))
                .recipeFromResources("org.openrewrite.apache.httpclient5.UpgradeApacheHttpClient_5");
    }

    @DocumentExample
    @Test
    void migratesHttpResponseToClassicHttpResponse() {
        rewriteRun(
                // ChangePackage and ChangeType keep HttpClient 4's members on the types they rename
                spec -> spec.recipeQualityValidation(RecipeQualityValidation.builder().parserTypedTrees(false).build()),
                //language=java
                java(
                        """
                                import org.apache.http.HttpEntity;
                                import org.apache.http.HttpResponse;
                                import org.apache.http.client.methods.HttpGet;
                                import org.apache.http.impl.client.CloseableHttpClient;
                                import org.apache.http.impl.client.HttpClients;

                                import java.io.IOException;

                                class HttpClientManager {
                                    void getEntity() throws IOException {
                                        CloseableHttpClient httpClient = HttpClients.createDefault();
                                        HttpGet httpGet = new HttpGet("https://example.com");
                                        HttpResponse response = httpClient.execute(httpGet);
                                        HttpEntity entity = response.getEntity();
                                    }
                                }
                                """,
                        """
                                import org.apache.hc.core5.http.ClassicHttpResponse;
                                import org.apache.hc.core5.http.HttpEntity;
                                import org.apache.hc.client5.http.classic.methods.HttpGet;
                                import org.apache.hc.client5.http.impl.classic.CloseableHttpClient;
                                import org.apache.hc.client5.http.impl.classic.HttpClients;

                                import java.io.IOException;

                                class HttpClientManager {
                                    void getEntity() throws IOException {
                                        CloseableHttpClient httpClient = HttpClients.createDefault();
                                        HttpGet httpGet = new HttpGet("https://example.com");
                                        ClassicHttpResponse response = httpClient.execute(httpGet);
                                        HttpEntity entity = response.getEntity();
                                    }
                                }
                                """
                )
        );
    }

    @Test
    void migratesCloseableHttpResponse() {
        rewriteRun(
                // ChangePackage and ChangeType keep HttpClient 4's members on the types they rename
                spec -> spec.recipeQualityValidation(RecipeQualityValidation.builder().parserTypedTrees(false).build()),
                //language=java
                java(
                        """
                                import org.apache.http.HttpEntity;
                                import org.apache.http.client.methods.CloseableHttpResponse;
                                import org.apache.http.client.methods.HttpGet;
                                import org.apache.http.impl.client.CloseableHttpClient;
                                import org.apache.http.impl.client.HttpClients;

                                import java.io.IOException;

                                class HttpClientManager {
                                    void getEntity() throws IOException {
                                        CloseableHttpClient httpClient = HttpClients.createDefault();
                                        HttpGet httpGet = new HttpGet("https://example.com");
                                        CloseableHttpResponse response = httpClient.execute(httpGet);
                                        HttpEntity entity = response.getEntity();
                                    }
                                }
                                """,
                        """
                                import org.apache.hc.client5.http.impl.classic.CloseableHttpResponse;
                                import org.apache.hc.core5.http.HttpEntity;
                                import org.apache.hc.client5.http.classic.methods.HttpGet;
                                import org.apache.hc.client5.http.impl.classic.CloseableHttpClient;
                                import org.apache.hc.client5.http.impl.classic.HttpClients;

                                import java.io.IOException;

                                class HttpClientManager {
                                    void getEntity() throws IOException {
                                        CloseableHttpClient httpClient = HttpClients.createDefault();
                                        HttpGet httpGet = new HttpGet("https://example.com");
                                        CloseableHttpResponse response = httpClient.execute(httpGet);
                                        HttpEntity entity = response.getEntity();
                                    }
                                }
                                """
                )
        );
    }

    @Test
    void migratesResponseHandlerToHttpClientResponseHandler() {
        rewriteRun(
                // ChangePackage and ChangeType keep HttpClient 4's members on the types they rename
                spec -> spec.recipeQualityValidation(RecipeQualityValidation.builder().parserTypedTrees(ParserTypes.Off).build()),
                //language=java
                java(
                        """
                                import java.io.IOException;
                                import java.nio.charset.Charset;

                                import org.apache.http.HttpEntity;
                                import org.apache.http.HttpResponse;
                                import org.apache.http.client.ClientProtocolException;
                                import org.apache.http.util.EntityUtils;
                                import org.apache.http.client.ResponseHandler;

                                public class StringResponseHandler implements ResponseHandler<String> {
                                    private static final String DEFAULT_CHAR_SET = "UTF-8";
                                    public String handleResponse(
                                            final HttpResponse response) throws IOException {
                                        HttpEntity entity = response.getEntity();
                                        return entity == null ? null : EntityUtils.toString(entity, Charset.forName(DEFAULT_CHAR_SET));
                                    }
                                }
                                """,
                        """
                                import java.io.IOException;
                                import java.nio.charset.Charset;
                                import org.apache.hc.core5.http.ClassicHttpResponse;
                                import org.apache.hc.core5.http.HttpException;
                                import org.apache.hc.core5.http.io.HttpClientResponseHandler;
                                import org.apache.hc.core5.http.io.entity.EntityUtils;
                                import org.apache.hc.core5.http.HttpEntity;
                                import org.apache.hc.client5.http.ClientProtocolException;

                                public class StringResponseHandler implements HttpClientResponseHandler<String> {
                                    private static final String DEFAULT_CHAR_SET = "UTF-8";
                                    public String handleResponse(
                                            final ClassicHttpResponse response) throws IOException, HttpException {
                                        HttpEntity entity = response.getEntity();
                                        return entity == null ? null : EntityUtils.toString(entity, Charset.forName(DEFAULT_CHAR_SET));
                                    }
                                }
                                """
                )
        );
    }
}
