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

import static org.assertj.core.api.Assertions.assertThat;
import static org.openrewrite.java.Assertions.java;
import static org.openrewrite.maven.Assertions.pomXml;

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

    @Test
    void pluginAndDependencyShareVersionProperty() {
        rewriteRun(
                //language=xml
                pomXml(
                        """
                                <project>
                                    <modelVersion>4.0.0</modelVersion>
                                    <groupId>org.example</groupId>
                                    <artifactId>schemas</artifactId>
                                    <version>1.0.0</version>
                                    <properties>
                                        <xmlbeans.version>2.6.0</xmlbeans.version>
                                    </properties>
                                    <dependencies>
                                        <dependency>
                                            <groupId>org.apache.xmlbeans</groupId>
                                            <artifactId>xmlbeans</artifactId>
                                            <version>${xmlbeans.version}</version>
                                        </dependency>
                                    </dependencies>
                                    <build>
                                        <plugins>
                                            <plugin>
                                                <groupId>org.codehaus.mojo</groupId>
                                                <artifactId>xmlbeans-maven-plugin</artifactId>
                                                <version>${xmlbeans.version}</version>
                                                <executions>
                                                    <execution>
                                                        <goals>
                                                            <goal>xmlbeans</goal>
                                                        </goals>
                                                    </execution>
                                                </executions>
                                            </plugin>
                                        </plugins>
                                    </build>
                                </project>
                                """,
                        spec -> spec.after(pom -> assertThat(pom)
                                .containsPattern("<xmlbeans.version>5\\.\\d+\\.\\d+</xmlbeans.version>")
                                .containsPattern("<groupId>org.apache.xmlbeans</groupId>\\s+<artifactId>xmlbeans</artifactId>\\s+<version>\\$\\{xmlbeans.version}</version>\\s+<executions>")
                                .contains("<goal>compile</goal>")
                                .doesNotContain("xmlbeans-maven-plugin")
                                .actual())
                )
        );
    }

    @Test
    void pluginWithLiteralVersion() {
        rewriteRun(
                //language=xml
                pomXml(
                        """
                                <project>
                                    <modelVersion>4.0.0</modelVersion>
                                    <groupId>org.example</groupId>
                                    <artifactId>schemas</artifactId>
                                    <version>1.0.0</version>
                                    <dependencies>
                                        <dependency>
                                            <groupId>org.apache.xmlbeans</groupId>
                                            <artifactId>xmlbeans</artifactId>
                                            <version>2.6.0</version>
                                        </dependency>
                                    </dependencies>
                                    <build>
                                        <plugins>
                                            <plugin>
                                                <groupId>org.codehaus.mojo</groupId>
                                                <artifactId>xmlbeans-maven-plugin</artifactId>
                                                <version>2.3.3</version>
                                                <executions>
                                                    <execution>
                                                        <goals>
                                                            <goal>xmlbeans</goal>
                                                        </goals>
                                                    </execution>
                                                </executions>
                                            </plugin>
                                        </plugins>
                                    </build>
                                </project>
                                """,
                        spec -> spec.after(pom -> assertThat(pom)
                                .doesNotContain("2.6.0")
                                .doesNotContain("2.3.3")
                                .containsPattern("<artifactId>xmlbeans</artifactId>\\s+<version>5\\.\\d+\\.\\d+</version>\\s+<executions>")
                                .containsPattern("<artifactId>xmlbeans</artifactId>\\s+<version>5\\.\\d+\\.\\d+</version>\\s+</dependency>")
                                .actual())
                )
        );
    }
}
