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
package org.openrewrite.apache.pdfbox.search;

import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.openrewrite.DocumentExample;
import org.openrewrite.test.RecipeSpec;
import org.openrewrite.test.RewriteTest;

import static org.openrewrite.gradle.Assertions.buildGradle;
import static org.openrewrite.gradle.toolingapi.Assertions.withToolingApi;
import static org.openrewrite.java.Assertions.java;
import static org.openrewrite.java.Assertions.mavenProject;
import static org.openrewrite.java.Assertions.srcMainJava;
import static org.openrewrite.maven.Assertions.pomXml;

class RepositoryUsesPdfBox2Test implements RewriteTest {

    @Override
    public void defaults(RecipeSpec spec) {
        spec.recipe(new RepositoryUsesPdfBox2());
    }

    @DocumentExample
    @Test
    void mavenDependency() {
        rewriteRun(
          mavenProject("example",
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
                            <groupId>org.apache.pdfbox</groupId>
                            <artifactId>pdfbox</artifactId>
                            <version>2.0.30</version>
                        </dependency>
                    </dependencies>
                </project>
                """,
              """
                <!--~~(This repository uses PDFBox 2.)~~>--><project>
                    <modelVersion>4.0.0</modelVersion>
                    <groupId>org.example</groupId>
                    <artifactId>example</artifactId>
                    <version>1.0.0</version>
                    <dependencies>
                        <dependency>
                            <groupId>org.apache.pdfbox</groupId>
                            <artifactId>pdfbox</artifactId>
                            <version>2.0.30</version>
                        </dependency>
                    </dependencies>
                </project>
                """
            ),
            srcMainJava(
              //language=java
              java(
                """
                  class A {
                  }
                  """,
                """
                  /*~~(This repository uses PDFBox 2.)~~>*/class A {
                  }
                  """
              )
            )
          )
        );
    }

    @Test
    void gradleDependency() {
        rewriteRun(
          spec -> spec.beforeRecipe(withToolingApi()),
          //language=groovy
          buildGradle(
            """
              plugins {
                  id 'java'
              }

              repositories {
                  mavenCentral()
              }

              dependencies {
                  implementation 'org.apache.pdfbox:pdfbox:2.0.30'
              }
              """,
            """
              /*~~(This repository uses PDFBox 2.)~~>*/plugins {
                  id 'java'
              }

              repositories {
                  mavenCentral()
              }

              dependencies {
                  implementation 'org.apache.pdfbox:pdfbox:2.0.30'
              }
              """
          )
        );
    }

    @Test
    void ownModuleNeedingPdfBox2() {
        rewriteRun(
          mavenProject("library",
            //language=xml
            pomXml(
              """
                <project>
                    <modelVersion>4.0.0</modelVersion>
                    <groupId>org.example</groupId>
                    <artifactId>library</artifactId>
                    <version>1.0.0</version>
                    <dependencies>
                        <dependency>
                            <groupId>org.apache.pdfbox</groupId>
                            <artifactId>pdfbox</artifactId>
                            <version>2.0.30</version>
                        </dependency>
                    </dependencies>
                </project>
                """,
              """
                <!--~~(This repository uses PDFBox 2.)~~>--><project>
                    <modelVersion>4.0.0</modelVersion>
                    <groupId>org.example</groupId>
                    <artifactId>library</artifactId>
                    <version>1.0.0</version>
                    <dependencies>
                        <dependency>
                            <groupId>org.apache.pdfbox</groupId>
                            <artifactId>pdfbox</artifactId>
                            <version>2.0.30</version>
                        </dependency>
                    </dependencies>
                </project>
                """
            )
          ),
          mavenProject("application",
            //language=xml
            pomXml(
              """
                <project>
                    <modelVersion>4.0.0</modelVersion>
                    <groupId>org.example</groupId>
                    <artifactId>application</artifactId>
                    <version>1.0.0</version>
                    <dependencies>
                        <dependency>
                            <groupId>org.example</groupId>
                            <artifactId>library</artifactId>
                            <version>1.0.0</version>
                        </dependency>
                    </dependencies>
                </project>
                """,
              """
                <!--~~(This repository uses PDFBox 2.)~~>--><project>
                    <modelVersion>4.0.0</modelVersion>
                    <groupId>org.example</groupId>
                    <artifactId>application</artifactId>
                    <version>1.0.0</version>
                    <dependencies>
                        <dependency>
                            <groupId>org.example</groupId>
                            <artifactId>library</artifactId>
                            <version>1.0.0</version>
                        </dependency>
                    </dependencies>
                </project>
                """
            )
          )
        );
    }

    @Test
    void jempBoxReleasedApartFromPdfBox() {
        rewriteRun(
          mavenProject("example",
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
                            <groupId>org.apache.pdfbox</groupId>
                            <artifactId>pdfbox</artifactId>
                            <version>2.0.30</version>
                        </dependency>
                        <dependency>
                            <groupId>org.apache.pdfbox</groupId>
                            <artifactId>jempbox</artifactId>
                            <version>1.8.17</version>
                        </dependency>
                    </dependencies>
                </project>
                """,
              """
                <!--~~(This repository uses PDFBox 2.)~~>--><project>
                    <modelVersion>4.0.0</modelVersion>
                    <groupId>org.example</groupId>
                    <artifactId>example</artifactId>
                    <version>1.0.0</version>
                    <dependencies>
                        <dependency>
                            <groupId>org.apache.pdfbox</groupId>
                            <artifactId>pdfbox</artifactId>
                            <version>2.0.30</version>
                        </dependency>
                        <dependency>
                            <groupId>org.apache.pdfbox</groupId>
                            <artifactId>jempbox</artifactId>
                            <version>1.8.17</version>
                        </dependency>
                    </dependencies>
                </project>
                """
            )
          )
        );
    }

    @Nested
    class NoChange {

        @Test
        void pdfBox1InAnotherModule() {
            rewriteRun(
              mavenProject("current",
                //language=xml
                pomXml(
                  """
                    <project>
                        <modelVersion>4.0.0</modelVersion>
                        <groupId>org.example</groupId>
                        <artifactId>current</artifactId>
                        <version>1.0.0</version>
                        <dependencies>
                            <dependency>
                                <groupId>org.apache.pdfbox</groupId>
                                <artifactId>pdfbox</artifactId>
                                <version>2.0.30</version>
                            </dependency>
                        </dependencies>
                    </project>
                    """
                )
              ),
              mavenProject("legacy",
                //language=xml
                pomXml(
                  """
                    <project>
                        <modelVersion>4.0.0</modelVersion>
                        <groupId>org.example</groupId>
                        <artifactId>legacy</artifactId>
                        <version>1.0.0</version>
                        <dependencies>
                            <dependency>
                                <groupId>org.apache.pdfbox</groupId>
                                <artifactId>pdfbox</artifactId>
                                <version>1.8.17</version>
                            </dependency>
                        </dependencies>
                    </project>
                    """
                )
              )
            );
        }

        @Test
        void libraryNeedingPdfBox2() {
            rewriteRun(
              mavenProject("example",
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
                                <groupId>org.apache.pdfbox</groupId>
                                <artifactId>pdfbox</artifactId>
                                <version>2.0.30</version>
                            </dependency>
                            <dependency>
                                <groupId>com.openhtmltopdf</groupId>
                                <artifactId>openhtmltopdf-pdfbox</artifactId>
                                <version>1.0.10</version>
                            </dependency>
                        </dependencies>
                    </project>
                    """
                )
              )
            );
        }

        @Test
        void alreadyOnPdfBox3() {
            rewriteRun(
              mavenProject("example",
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
                                <groupId>org.apache.pdfbox</groupId>
                                <artifactId>pdfbox</artifactId>
                                <version>3.0.5</version>
                            </dependency>
                        </dependencies>
                    </project>
                    """
                )
              )
            );
        }

        @Test
        void pdfBox2OnlyThroughLibrary() {
            rewriteRun(
              mavenProject("example",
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
                                <groupId>com.openhtmltopdf</groupId>
                                <artifactId>openhtmltopdf-pdfbox</artifactId>
                                <version>1.0.10</version>
                            </dependency>
                        </dependencies>
                    </project>
                    """
                )
              )
            );
        }
    }
}
