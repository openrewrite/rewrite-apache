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
package org.openrewrite.apache.commons.configuration;

import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.openrewrite.DocumentExample;
import org.openrewrite.InMemoryExecutionContext;
import org.openrewrite.java.JavaParser;
import org.openrewrite.test.RecipeSpec;
import org.openrewrite.test.RewriteTest;

import static org.openrewrite.java.Assertions.java;

class RemoveUnusedCommonsConfiguration1ImportsTest implements RewriteTest {

    @Override
    public void defaults(RecipeSpec spec) {
        spec
          .parser(JavaParser.fromJavaVersion()
            .classpathFromResources(new InMemoryExecutionContext(), "commons-configuration-1"))
          .recipe(new RemoveUnusedCommonsConfiguration1Imports());
    }

    @DocumentExample
    @Test
    void unusedImport() {
        rewriteRun(
          //language=java
          java(
            """
              import org.apache.commons.configuration.ConfigurationFactory;
              import org.apache.commons.configuration.PropertiesConfiguration;

              class WordCount {
                  PropertiesConfiguration configuration = new PropertiesConfiguration();
              }
              """,
            """
              import org.apache.commons.configuration.PropertiesConfiguration;

              class WordCount {
                  PropertiesConfiguration configuration = new PropertiesConfiguration();
              }
              """
          )
        );
    }

    @Test
    void onlyUnusedImport() {
        rewriteRun(
          //language=java
          java(
            """
              import org.apache.commons.configuration.ConfigurationFactory;

              class WordCount {
              }
              """,
            """
              class WordCount {
              }
              """
          )
        );
    }

    @Test
    void unusedImportOfNestedType() {
        rewriteRun(
          //language=java
          java(
            """
              import org.apache.commons.configuration.ConfigurationFactory.ConfigurationBuilder;
              import org.apache.commons.configuration.PropertiesConfiguration;

              class WordCount {
                  PropertiesConfiguration configuration = new PropertiesConfiguration();
              }
              """,
            """
              import org.apache.commons.configuration.PropertiesConfiguration;

              class WordCount {
                  PropertiesConfiguration configuration = new PropertiesConfiguration();
              }
              """
          )
        );
    }

    @Nested
    class NoChange {

        @Test
        void unusedImportOfOtherPackage() {
            rewriteRun(
              //language=java
              java(
                """
                  import org.apache.commons.configuration.PropertiesConfiguration;

                  import java.util.List;

                  class WordCount {
                      PropertiesConfiguration configuration = new PropertiesConfiguration();
                  }
                  """
              )
            );
        }

        @Test
        void unusedStarImport() {
            rewriteRun(
              //language=java
              java(
                """
                  import org.apache.commons.configuration.PropertiesConfiguration;
                  import org.apache.commons.configuration.tree.*;

                  class WordCount {
                      PropertiesConfiguration configuration = new PropertiesConfiguration();
                  }
                  """
              )
            );
        }
    }
}
