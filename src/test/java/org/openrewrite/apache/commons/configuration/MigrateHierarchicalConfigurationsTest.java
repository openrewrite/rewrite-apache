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

class MigrateHierarchicalConfigurationsTest implements RewriteTest {

    @Override
    public void defaults(RecipeSpec spec) {
        spec
          .parser(JavaParser.fromJavaVersion()
            .classpathFromResources(new InMemoryExecutionContext(), "commons-configuration2"))
          .recipe(new MigrateHierarchicalConfigurations());
    }

    @DocumentExample
    @Test
    void cast() {
        rewriteRun(
          //language=java
          java(
            """
              import org.apache.commons.configuration2.Configuration;
              import org.apache.commons.configuration2.HierarchicalConfiguration;

              class Channels {
                  int count(Configuration config) {
                      return ((HierarchicalConfiguration) config).getMaxIndex("channel") + 1;
                  }
              }
              """,
            """
              import org.apache.commons.configuration2.Configuration;
              import org.apache.commons.configuration2.HierarchicalConfiguration;
              import org.apache.commons.configuration2.tree.ImmutableNode;

              class Channels {
                  int count(Configuration config) {
                      return ((HierarchicalConfiguration<ImmutableNode>) config).getMaxIndex("channel") + 1;
                  }
              }
              """
          )
        );
    }

    @Nested
    class NoChange {

        @Test
        void typeArgumentGiven() {
            rewriteRun(
              //language=java
              java(
                """
                  import org.apache.commons.configuration2.HierarchicalConfiguration;
                  import org.apache.commons.configuration2.tree.ImmutableNode;

                  import java.util.List;

                  class Channels {
                      List<HierarchicalConfiguration<ImmutableNode>> channels(HierarchicalConfiguration<ImmutableNode> config) {
                          return config.configurationsAt("channel");
                      }
                  }
                  """
              )
            );
        }
    }
}
