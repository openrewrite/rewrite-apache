/*
 * Copyright 2027 the original author or authors.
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
import org.openrewrite.test.RecipeSpec;
import org.openrewrite.test.RewriteTest;

import static org.openrewrite.java.Assertions.java;

class KeepTimeoutsWithoutLimitTest implements RewriteTest {

    @Override
    public void defaults(RecipeSpec spec) {
        spec
          .parser(JavaParser.fromJavaVersion().classpathFromResources(new InMemoryExecutionContext(), "httpclient-4", "httpcore-4", "httpclient5", "httpcore5"))
          .recipeFromResources("org.openrewrite.apache.httpclient5.UpgradeApacheHttpClient_5");
    }

    @DocumentExample
    @Test
    void timeoutsWithoutLimit() {
        rewriteRun(
          // ChangeType keeps HttpClient 4's RequestConfig.Builder, which has no setConnectTimeout(long, TimeUnit) for AddTimeUnitArgument to find
          spec -> spec.recipeQualityValidation(RecipeQualityValidation.builder().parserTypedTrees(false).build()),
          //language=java
          java(
            """
              import org.apache.http.client.config.RequestConfig;

              class A {
                  RequestConfig zero = RequestConfig.custom()
                          .setConnectionRequestTimeout(0)
                          .setConnectTimeout(0)
                          .setSocketTimeout(0)
                          .build();
                  RequestConfig negative = RequestConfig.custom()
                          .setConnectionRequestTimeout(-1)
                          .setConnectTimeout(-1)
                          .setSocketTimeout(-1)
                          .build();
              }
              """,
            """
              import org.apache.hc.client5.http.config.RequestConfig;

              import java.util.concurrent.TimeUnit;

              class A {
                  RequestConfig zero = RequestConfig.custom()
                          .setConnectionRequestTimeout(Integer.MAX_VALUE, TimeUnit.MILLISECONDS)
                          .setConnectTimeout(0, TimeUnit.MILLISECONDS)
                          .setResponseTimeout(0, TimeUnit.MILLISECONDS)
                          .build();
                  RequestConfig negative = RequestConfig.custom()
                          .setConnectionRequestTimeout(Integer.MAX_VALUE, TimeUnit.MILLISECONDS)
                          .setConnectTimeout(0, TimeUnit.MILLISECONDS)
                          .setResponseTimeout(0, TimeUnit.MILLISECONDS)
                          .build();
              }
              """
          )
        );
    }
}
