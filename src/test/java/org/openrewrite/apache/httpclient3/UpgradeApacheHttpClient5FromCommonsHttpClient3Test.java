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

import org.junit.jupiter.api.Test;
import org.openrewrite.DocumentExample;
import org.openrewrite.InMemoryExecutionContext;
import org.openrewrite.java.JavaParser;
import org.openrewrite.test.RecipeQualityValidation;
import org.openrewrite.test.RecipeSpec;
import org.openrewrite.test.RewriteTest;

import static org.assertj.core.api.Assertions.assertThat;
import static org.openrewrite.java.Assertions.*;
import static org.openrewrite.maven.Assertions.pomXml;

class UpgradeApacheHttpClient5FromCommonsHttpClient3Test implements RewriteTest {

    @Override
    public void defaults(RecipeSpec spec) {
        spec
                .parser(JavaParser.fromJavaVersion().classpathFromResources(new InMemoryExecutionContext(),
                        "commons-httpclient-3"))
                .afterParser(JavaParser.fromJavaVersion().classpathFromResources(new InMemoryExecutionContext(),
                        "httpclient5", "httpcore5"))
                .recipeFromResources("org.openrewrite.apache.httpclient5.UpgradeApacheHttpClient_5");
    }

    @DocumentExample
    @Test
    void migratesResponseHandlingThroughToHttpClient5() {
        rewriteRun(
                // ChangePackage and ChangeType keep HttpClient 4's members on the types they rename
                spec -> spec.recipeQualityValidation(RecipeQualityValidation.builder().parserTypedTrees(false).build()),
                mavenProject("proj",
                        srcMainJava(
                                //language=java
                                java(
                                        """
                                                import org.apache.commons.httpclient.HttpClient;
                                                import org.apache.commons.httpclient.methods.GetMethod;

                                                import java.io.IOException;

                                                class A {
                                                    private final HttpClient client = new HttpClient();

                                                    String get(String url) {
                                                        GetMethod get = new GetMethod(url);
                                                        try {
                                                            int status = client.executeMethod(get);
                                                            return status + " " + get.getResponseBodyAsString();
                                                        } catch (IOException e) {
                                                            return null;
                                                        } finally {
                                                            get.releaseConnection();
                                                        }
                                                    }
                                                }
                                                """,
                                        """
                                                import org.apache.hc.core5.http.ClassicHttpResponse;
                                                import org.apache.hc.core5.http.ParseException;
                                                import org.apache.hc.core5.http.io.entity.EntityUtils;
                                                import org.apache.hc.client5.http.classic.HttpClient;
                                                import org.apache.hc.client5.http.classic.methods.HttpGet;
                                                import org.apache.hc.client5.http.impl.classic.HttpClients;

                                                import java.io.IOException;
                                                import java.nio.charset.StandardCharsets;

                                                class A {
                                                    private final HttpClient client = HttpClients.custom().disableContentCompression().build();

                                                    String get(String url) {
                                                        HttpGet get = new HttpGet(url);
                                                        try {
                                                            ClassicHttpResponse response = client.executeOpen(null, get, null);
                                                            int status = response.getCode();
                                                            return status + " " + (response.getEntity() == null ? null : EntityUtils.toString(response.getEntity(), StandardCharsets.ISO_8859_1));
                                                        } catch (IOException | ParseException e) {
                                                            return null;
                                                        } finally {
                                                            get.reset();
                                                        }
                                                    }
                                                }
                                                """
                                )
                        )
                )
        );
    }

    @Test
    void migratesDependencyThroughToHttpClient5() {
        rewriteRun(
                // ChangePackage and ChangeType keep HttpClient 4's members on the types they rename
                spec -> spec.recipeQualityValidation(RecipeQualityValidation.builder().parserTypedTrees(false).build()),
                mavenProject("proj",
                        srcMainJava(
                                //language=java
                                java(
                                        """
                                                import org.apache.commons.httpclient.methods.GetMethod;

                                                class A {
                                                    private GetMethod get(String url) {
                                                        GetMethod get = new GetMethod(url);
                                                        get.setRequestHeader("Accept", "text/plain");
                                                        return get;
                                                    }
                                                }
                                                """,
                                        """
                                                import org.apache.hc.client5.http.classic.methods.HttpGet;

                                                class A {
                                                    private HttpGet get(String url) {
                                                        HttpGet get = new HttpGet(url);
                                                        get.setHeader("Accept", "text/plain");
                                                        return get;
                                                    }
                                                }
                                                """
                                )
                        ),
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
                                                    <groupId>commons-httpclient</groupId>
                                                    <artifactId>commons-httpclient</artifactId>
                                                    <version>3.1</version>
                                                </dependency>
                                            </dependencies>
                                        </project>
                                        """,
                                spec -> spec.after(pom -> assertThat(pom)
                                        .contains("<artifactId>httpclient5</artifactId>")
                                        .doesNotContain("<artifactId>commons-httpclient</artifactId>")
                                        .doesNotContain("<artifactId>httpclient</artifactId>")
                                        .actual())
                        )
                )
        );
    }

    @Test
    void keepsCommonsCodecThatCommonsHttpClient3BroughtAlong() {
        rewriteRun(
                spec -> spec
                        .parser(JavaParser.fromJavaVersion().classpathFromResources(new InMemoryExecutionContext(),
                                "commons-httpclient-3", "commons-codec"))
                        .afterParser(JavaParser.fromJavaVersion().classpathFromResources(new InMemoryExecutionContext(),
                                "httpclient5",
                                "httpcore5",
                                "commons-codec"))
                        .recipeQualityValidation(RecipeQualityValidation.builder().parserTypedTrees(false).build()),
                mavenProject("proj",
                        srcMainJava(
                                //language=java
                                java(
                                        """
                                                import org.apache.commons.codec.binary.Base64;
                                                import org.apache.commons.httpclient.methods.GetMethod;

                                                class A {
                                                    private GetMethod get(String url) {
                                                        GetMethod get = new GetMethod(url);
                                                        get.setRequestHeader("Authorization", "Basic " + Base64.encodeBase64String("u:p".getBytes()));
                                                        return get;
                                                    }
                                                }
                                                """,
                                        """
                                                import org.apache.commons.codec.binary.Base64;
                                                import org.apache.hc.client5.http.classic.methods.HttpGet;

                                                class A {
                                                    private HttpGet get(String url) {
                                                        HttpGet get = new HttpGet(url);
                                                        get.setHeader("Authorization", "Basic " + Base64.encodeBase64String("u:p".getBytes()));
                                                        return get;
                                                    }
                                                }
                                                """
                                )
                        ),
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
                                                    <groupId>commons-httpclient</groupId>
                                                    <artifactId>commons-httpclient</artifactId>
                                                    <version>3.1</version>
                                                </dependency>
                                            </dependencies>
                                        </project>
                                        """,
                                spec -> spec.after(pom -> assertThat(pom)
                                        .contains("<artifactId>httpclient5</artifactId>")
                                        .containsPattern("<groupId>commons-codec</groupId>\\s*<artifactId>commons-codec</artifactId>\\s*<version>1\\.\\d+(\\.\\d+)?</version>")
                                        .doesNotContain("<artifactId>commons-httpclient</artifactId>")
                                        .actual())
                        )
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
                                                import org.apache.commons.httpclient.methods.GetMethod;

                                                class A {
                                                    private GetMethod get(String url) {
                                                        GetMethod get = new GetMethod(url);
                                                        get.setRequestHeader("Accept", "text/plain");
                                                        return get;
                                                    }
                                                }
                                                """
                                )
                        ),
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
                                                    <groupId>commons-httpclient</groupId>
                                                    <artifactId>commons-httpclient</artifactId>
                                                    <version>3.1</version>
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
    void readsResponseHeadersThroughToHttpClient5() {
        rewriteRun(
                // ChangePackage and ChangeType keep HttpClient 4's members on the types they rename
                spec -> spec.recipeQualityValidation(RecipeQualityValidation.builder().parserTypedTrees(false).build()),
                mavenProject("proj",
                        srcMainJava(
                                //language=java
                                java(
                                        """
                                                import org.apache.commons.httpclient.Header;
                                                import org.apache.commons.httpclient.HttpClient;
                                                import org.apache.commons.httpclient.methods.GetMethod;

                                                import java.io.IOException;

                                                class A {
                                                    private final HttpClient client = new HttpClient();

                                                    int headers(String url) throws IOException {
                                                        GetMethod get = new GetMethod(url);
                                                        try {
                                                            client.executeMethod(get);
                                                            Header[] headers = get.getResponseHeaders();
                                                            return headers.length;
                                                        } finally {
                                                            get.releaseConnection();
                                                        }
                                                    }
                                                }
                                                """,
                                        """
                                                import org.apache.hc.core5.http.ClassicHttpResponse;
                                                import org.apache.hc.core5.http.Header;
                                                import org.apache.hc.client5.http.classic.HttpClient;
                                                import org.apache.hc.client5.http.classic.methods.HttpGet;
                                                import org.apache.hc.client5.http.impl.classic.HttpClients;

                                                import java.io.IOException;

                                                class A {
                                                    private final HttpClient client = HttpClients.custom().disableContentCompression().build();

                                                    int headers(String url) throws IOException {
                                                        HttpGet get = new HttpGet(url);
                                                        try {
                                                            ClassicHttpResponse response = client.executeOpen(null, get, null);
                                                            Header[] headers = response.getHeaders();
                                                            return headers.length;
                                                        } finally {
                                                            get.reset();
                                                        }
                                                    }
                                                }
                                                """
                                )
                        )
                )
        );
    }

    @Test
    void keepsParentDependencyThatAModuleSkippedForRestAssuredUses() {
        rewriteRun(
                spec -> spec
                        // ChangePackage and ChangeType keep HttpClient 4's members on the types they rename
                        .recipeQualityValidation(RecipeQualityValidation.builder().parserTypedTrees(false).build())
                        // The module with REST Assured stays on 3.x
                        .afterParser(JavaParser.fromJavaVersion().classpathFromResources(new InMemoryExecutionContext(),
                                "commons-httpclient-3",
                                "httpclient5",
                                "httpcore5")),
                mavenProject("parent",
                        //language=xml
                        pomXml(
                                """
                                        <project>
                                            <modelVersion>4.0.0</modelVersion>
                                            <groupId>org.example</groupId>
                                            <artifactId>parent</artifactId>
                                            <version>1.0.0</version>
                                            <packaging>pom</packaging>
                                            <modules>
                                                <module>rest</module>
                                                <module>service</module>
                                            </modules>
                                            <dependencies>
                                                <dependency>
                                                    <groupId>commons-httpclient</groupId>
                                                    <artifactId>commons-httpclient</artifactId>
                                                    <version>3.1</version>
                                                </dependency>
                                            </dependencies>
                                        </project>
                                        """
                        ),
                        mavenProject("rest",
                                srcMainJava(
                                        //language=java
                                        java(
                                                """
                                                        import org.apache.commons.httpclient.methods.GetMethod;

                                                        class A {
                                                            private GetMethod get(String url) {
                                                                GetMethod get = new GetMethod(url);
                                                                get.setRequestHeader("Accept", "text/plain");
                                                                return get;
                                                            }
                                                        }
                                                        """
                                        )
                                ),
                                //language=xml
                                pomXml(
                                        """
                                                <project>
                                                    <modelVersion>4.0.0</modelVersion>
                                                    <parent>
                                                        <groupId>org.example</groupId>
                                                        <artifactId>parent</artifactId>
                                                        <version>1.0.0</version>
                                                    </parent>
                                                    <artifactId>rest</artifactId>
                                                    <dependencies>
                                                        <dependency>
                                                            <groupId>io.rest-assured</groupId>
                                                            <artifactId>rest-assured</artifactId>
                                                            <version>5.5.0</version>
                                                        </dependency>
                                                    </dependencies>
                                                </project>
                                                """
                                )
                        ),
                        mavenProject("service",
                                srcMainJava(
                                        //language=java
                                        java(
                                                """
                                                        import org.apache.commons.httpclient.methods.GetMethod;

                                                        class B {
                                                            private GetMethod get(String url) {
                                                                GetMethod get = new GetMethod(url);
                                                                get.setRequestHeader("Accept", "text/plain");
                                                                return get;
                                                            }
                                                        }
                                                        """,
                                                """
                                                        import org.apache.hc.client5.http.classic.methods.HttpGet;

                                                        class B {
                                                            private HttpGet get(String url) {
                                                                HttpGet get = new HttpGet(url);
                                                                get.setHeader("Accept", "text/plain");
                                                                return get;
                                                            }
                                                        }
                                                        """
                                        )
                                ),
                                //language=xml
                                pomXml(
                                        """
                                                <project>
                                                    <modelVersion>4.0.0</modelVersion>
                                                    <parent>
                                                        <groupId>org.example</groupId>
                                                        <artifactId>parent</artifactId>
                                                        <version>1.0.0</version>
                                                    </parent>
                                                    <artifactId>service</artifactId>
                                                </project>
                                                """,
                                        spec -> spec.after(pom -> assertThat(pom)
                                                .contains("<artifactId>httpclient5</artifactId>")
                                                .actual())
                                )
                        )
                )
        );
    }
}
