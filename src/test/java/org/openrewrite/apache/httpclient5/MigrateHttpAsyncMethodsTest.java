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

import org.junit.jupiter.api.Test;
import org.openrewrite.DocumentExample;
import org.openrewrite.InMemoryExecutionContext;
import org.openrewrite.java.JavaParser;
import org.openrewrite.test.RecipeSpec;
import org.openrewrite.test.RewriteTest;

import static org.openrewrite.java.Assertions.java;

class MigrateHttpAsyncMethodsTest implements RewriteTest {

    @Override
    public void defaults(RecipeSpec spec) {
        spec
          .parser(JavaParser.fromJavaVersion().classpathFromResources(new InMemoryExecutionContext(),
            "httpclient-4", "httpcore-4", "httpasyncclient-4", "httpcore-nio-4", "httpclient5", "httpcore5"))
          .recipe(new MigrateHttpAsyncMethods());
    }

    @DocumentExample
    @Test
    void createGet() {
        rewriteRun(
          //language=java
          java(
            """
              import org.apache.http.nio.client.methods.HttpAsyncMethods;

              class A {
                  void method(String uri) {
                      var producer = HttpAsyncMethods.createGet(uri);
                      System.out.println(producer);
                  }
              }
              """,
            """
              import org.apache.hc.core5.http.nio.support.AsyncRequestBuilder;

              class A {
                  void method(String uri) {
                      var producer = AsyncRequestBuilder.get(uri).build();
                      System.out.println(producer);
                  }
              }
              """
          )
        );
    }

    @Test
    void createConsumer() {
        rewriteRun(
          //language=java
          java(
            """
              import org.apache.http.nio.client.methods.HttpAsyncMethods;

              class A {
                  void method() {
                      var consumer = HttpAsyncMethods.createConsumer();
                      System.out.println(consumer);
                  }
              }
              """,
            """
              import org.apache.hc.client5.http.async.methods.SimpleResponseConsumer;

              class A {
                  void method() {
                      var consumer = SimpleResponseConsumer.create();
                      System.out.println(consumer);
                  }
              }
              """
          )
        );
    }
}
