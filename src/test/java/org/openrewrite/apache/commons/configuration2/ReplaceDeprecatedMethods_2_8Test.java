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
package org.openrewrite.apache.commons.configuration2;

import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.openrewrite.DocumentExample;
import org.openrewrite.InMemoryExecutionContext;
import org.openrewrite.java.JavaParser;
import org.openrewrite.test.RecipeSpec;
import org.openrewrite.test.RewriteTest;

import static org.openrewrite.java.Assertions.java;
import static org.openrewrite.java.Assertions.mavenProject;
import static org.openrewrite.maven.Assertions.pomXml;

class ReplaceDeprecatedMethods_2_8Test implements RewriteTest {

    @Override
    public void defaults(RecipeSpec spec) {
        spec
          .parser(JavaParser.fromJavaVersion().classpathFromResources(new InMemoryExecutionContext(), "commons-configuration2"))
          .recipeFromResources("org.openrewrite.apache.commons.configuration2.ReplaceDeprecatedMethods_2_8");
    }

    @DocumentExample
    @Test
    void blankLinesBefore() {
        rewriteRun(
          mavenProject("app",
            pomXml(
              """
                <project>
                    <groupId>com.example</groupId>
                    <artifactId>app</artifactId>
                    <version>1</version>
                    <dependencies>
                        <dependency>
                            <groupId>org.apache.commons</groupId>
                            <artifactId>commons-configuration2</artifactId>
                            <version>2.15.1</version>
                        </dependency>
                    </dependencies>
                </project>
                """
            ),
            java(
              """
                import org.apache.commons.configuration2.PropertiesConfigurationLayout;

                class Test {
                    int lines(PropertiesConfigurationLayout layout) {
                        layout.setBlancLinesBefore("key", 2);
                        return layout.getBlancLinesBefore("key");
                    }
                }
                """,
              """
                import org.apache.commons.configuration2.PropertiesConfigurationLayout;

                class Test {
                    int lines(PropertiesConfigurationLayout layout) {
                        layout.setBlankLinesBefore("key", 2);
                        return layout.getBlankLinesBefore("key");
                    }
                }
                """
            )
          )
        );
    }

    @Nested
    class NoChange {
        /// `getBlankLinesBefore` was added in Commons Configuration 2.8.
        @Test
        void before28() {
            rewriteRun(
              mavenProject("app",
                pomXml(
                  """
                    <project>
                        <groupId>com.example</groupId>
                        <artifactId>app</artifactId>
                        <version>1</version>
                        <dependencies>
                            <dependency>
                                <groupId>org.apache.commons</groupId>
                                <artifactId>commons-configuration2</artifactId>
                                <version>2.7</version>
                            </dependency>
                        </dependencies>
                    </project>
                    """
                ),
                java(
                  """
                    import org.apache.commons.configuration2.PropertiesConfigurationLayout;

                    class Test {
                        int lines(PropertiesConfigurationLayout layout) {
                            return layout.getBlancLinesBefore("key");
                        }
                    }
                    """
                )
              )
            );
        }
    }
}
