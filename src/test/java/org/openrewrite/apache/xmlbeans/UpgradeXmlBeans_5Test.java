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
package org.openrewrite.apache.xmlbeans;

import org.junit.jupiter.api.Test;
import org.openrewrite.DocumentExample;
import org.openrewrite.InMemoryExecutionContext;
import org.openrewrite.java.JavaParser;
import org.openrewrite.test.RecipeSpec;
import org.openrewrite.test.RewriteTest;

import static org.openrewrite.java.Assertions.java;

class UpgradeXmlBeans_5Test implements RewriteTest {

    @Override
    public void defaults(RecipeSpec spec) {
        spec.recipeFromResources("org.openrewrite.apache.xmlbeans.UpgradeXmlBeans_5")
          .parser(JavaParser.fromJavaVersion().classpathFromResources(new InMemoryExecutionContext(), "xmlbeans-2"))
          .afterParser(JavaParser.fromJavaVersion().classpathFromResources(new InMemoryExecutionContext(), "xmlbeans-5"));
    }

    @DocumentExample
    @Test
    void xmlOptions() {
        rewriteRun(
          //language=java
          java(
            """
              import org.apache.xmlbeans.XmlOptions;

              class Export {
                  XmlOptions options() {
                      XmlOptions options = new XmlOptions().setSaveAggresiveNamespaces();
                      options.put(XmlOptions.SAVE_PRETTY_PRINT);
                      options.put(XmlOptions.SAVE_PRETTY_PRINT_INDENT, 2);
                      return options;
                  }
              }
              """,
            """
              import org.apache.xmlbeans.XmlOptions;

              class Export {
                  XmlOptions options() {
                      XmlOptions options = new XmlOptions().setSaveAggressiveNamespaces();
                      options.setSavePrettyPrint();
                      options.setSavePrettyPrintIndent(2);
                      return options;
                  }
              }
              """
          )
        );
    }
}
