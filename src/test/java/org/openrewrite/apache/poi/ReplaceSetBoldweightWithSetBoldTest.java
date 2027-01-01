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
package org.openrewrite.apache.poi;

import org.junit.jupiter.api.Test;
import org.openrewrite.DocumentExample;
import org.openrewrite.InMemoryExecutionContext;
import org.openrewrite.java.JavaParser;
import org.openrewrite.test.RecipeSpec;
import org.openrewrite.test.RewriteTest;

import static org.openrewrite.java.Assertions.java;

class ReplaceSetBoldweightWithSetBoldTest implements RewriteTest {
    @Override
    public void defaults(RecipeSpec spec) {
        spec
          .recipe(new ReplaceSetBoldweightWithSetBold())
          .parser(JavaParser.fromJavaVersion().classpathFromResources(new InMemoryExecutionContext(), "poi"));
    }

    @DocumentExample
    @Test
    void replaceSetBoldweightWithSetBoldShort() {
        //language=java
        rewriteRun(
          java(
            """
              import org.apache.poi.ss.usermodel.Font;

              class Test {
                  void method(Font font) {
                      font.setBoldweight((short) 700);
                      font.setBoldweight(font.BOLDWEIGHT_BOLD);
                      font.setBoldweight(Font.BOLDWEIGHT_BOLD);

                      font.setBoldweight((short) 400);
                      font.setBoldweight(font.BOLDWEIGHT_NORMAL);
                      font.setBoldweight(Font.BOLDWEIGHT_NORMAL);
                  }
              }
              """,
            """
              import org.apache.poi.ss.usermodel.Font;

              class Test {
                  void method(Font font) {
                      font.setBold(true);
                      font.setBold(true);
                      font.setBold(true);

                      font.setBold(false);
                      font.setBold(false);
                      font.setBold(false);
                  }
              }
              """
          )
        );
    }

    @Test
    void replaceConditionalWeight() {
        //language=java
        rewriteRun(
          java(
            """
              import org.apache.poi.ss.usermodel.Font;

              class Test {
                  void method(Font font, boolean bold, int level) {
                      font.setBoldweight(bold ? Font.BOLDWEIGHT_BOLD : Font.BOLDWEIGHT_NORMAL);
                      font.setBoldweight(level > 1 ? Font.BOLDWEIGHT_NORMAL : Font.BOLDWEIGHT_BOLD);
                      font.setBoldweight((short) (bold ? 700 : 400));
                  }
              }
              """,
            """
              import org.apache.poi.ss.usermodel.Font;

              class Test {
                  void method(Font font, boolean bold, int level) {
                      font.setBold(bold);
                      font.setBold(!(level > 1));
                      font.setBold(bold);
                  }
              }
              """
          )
        );
    }
}
