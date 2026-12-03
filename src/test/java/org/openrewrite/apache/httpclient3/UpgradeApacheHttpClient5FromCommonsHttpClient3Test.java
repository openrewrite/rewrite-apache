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
          // The 4.x to 5.x step does not yet turn `execute` that returns an `HttpResponse` into `executeOpen`
          // (openrewrite/rewrite-apache#172) or add the checked `ParseException` of `EntityUtils.toString` to a
          // `catch` of `IOException` (openrewrite/rewrite-apache#173), so this output does not compile until those are
          // merged; with both, it does. ChangePackage and ChangeType keep HttpClient 4's members on the types they rename
          spec -> spec.recipeQualityValidation(RecipeQualityValidation.builder().compilableOutput(false).parserTypedTrees(false).build()),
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
                  import org.apache.hc.core5.http.io.entity.EntityUtils;
                  import org.apache.hc.client5.http.classic.HttpClient;
                  import org.apache.hc.client5.http.classic.methods.HttpGet;
                  import org.apache.hc.client5.http.impl.classic.HttpClients;

                  import java.io.IOException;

                  class A {
                      private final HttpClient client = HttpClients.createDefault();

                      String get(String url) {
                          HttpGet get = new HttpGet(url);
                          try {
                              ClassicHttpResponse response = client.execute(get);
                              int status = response.getCode();
                              return status + " " + EntityUtils.toString(response.getEntity());
                          } catch (IOException e) {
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
                      private Object get(String url) {
                          GetMethod get = new GetMethod(url);
                          get.setRequestHeader("Accept", "text/plain");
                          return get;
                      }
                  }
                  """,
                """
                  import org.apache.hc.client5.http.classic.methods.HttpGet;

                  class A {
                      private Object get(String url) {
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
    void skipsModulesThatDependOnRestAssured() {
        rewriteRun(
          mavenProject("proj",
            srcMainJava(
              //language=java
              java(
                """
                  import org.apache.commons.httpclient.methods.GetMethod;

                  class A {
                      private Object get(String url) {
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
}
