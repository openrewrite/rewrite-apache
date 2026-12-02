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
import org.openrewrite.InMemoryExecutionContext;
import org.openrewrite.java.JavaParser;
import org.openrewrite.test.RecipeSpec;
import org.openrewrite.test.RewriteTest;

import static org.assertj.core.api.Assertions.assertThat;
import static org.openrewrite.java.Assertions.*;
import static org.openrewrite.maven.Assertions.pomXml;

class MigrateCommonsHttpClient3To5Test implements RewriteTest {

    @Override
    public void defaults(RecipeSpec spec) {
        spec
          .parser(JavaParser.fromJavaVersion().classpathFromResources(new InMemoryExecutionContext(),
            "commons-httpclient-3"))
          .afterParser(JavaParser.fromJavaVersion().classpathFromResources(new InMemoryExecutionContext(),
            "httpclient5", "httpcore5"))
          .recipeFromResources("org.openrewrite.apache.httpclient3.MigrateCommonsHttpClient3To5");
    }

    @Test
    void migratesCodeAndDependencyThroughToHttpClient5() {
        rewriteRun(
          mavenProject("proj",
            srcMainJava(
              //language=java
              java(
                """
                  import org.apache.commons.httpclient.methods.GetMethod;

                  class A {
                      Object get(String url) {
                          return new GetMethod(url);
                      }
                  }
                  """,
                """
                  import org.apache.hc.client5.http.classic.methods.HttpGet;

                  class A {
                      Object get(String url) {
                          return new HttpGet(url);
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
}
