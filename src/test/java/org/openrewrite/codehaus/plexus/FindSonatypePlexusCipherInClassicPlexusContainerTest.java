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
package org.openrewrite.codehaus.plexus;

import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.openrewrite.DocumentExample;
import org.openrewrite.test.RecipeSpec;
import org.openrewrite.test.RewriteTest;

import static org.openrewrite.gradle.Assertions.buildGradle;
import static org.openrewrite.gradle.toolingapi.Assertions.withToolingApi;
import static org.openrewrite.java.Assertions.mavenProject;
import static org.openrewrite.maven.Assertions.pomXml;
import static org.openrewrite.test.SourceSpecs.text;

class FindSonatypePlexusCipherInClassicPlexusContainerTest implements RewriteTest {

    @Override
    public void defaults(RecipeSpec spec) {
        spec.recipe(new FindSonatypePlexusCipherInClassicPlexusContainer(null));
    }

    @DocumentExample
    @Test
    void markDependencyOfModuleThatRunsClassicContainer() {
        rewriteRun(
          pomXml(
            """
              <project>
                  <modelVersion>4.0.0</modelVersion>
                  <groupId>com.example</groupId>
                  <artifactId>app</artifactId>
                  <version>1.0</version>
                  <dependencies>
                      <dependency>
                          <groupId>org.codehaus.plexus</groupId>
                          <artifactId>plexus-container-default</artifactId>
                          <version>1.0-alpha-9-stable-1</version>
                      </dependency>
                      <dependency>
                          <groupId>org.sonatype.plexus</groupId>
                          <artifactId>plexus-sec-dispatcher</artifactId>
                          <version>1.4</version>
                      </dependency>
                  </dependencies>
              </project>
              """,
            """
              <project>
                  <modelVersion>4.0.0</modelVersion>
                  <groupId>com.example</groupId>
                  <artifactId>app</artifactId>
                  <version>1.0</version>
                  <dependencies>
                      <dependency>
                          <groupId>org.codehaus.plexus</groupId>
                          <artifactId>plexus-container-default</artifactId>
                          <version>1.0-alpha-9-stable-1</version>
                      </dependency>
                      <!--~~(This was not migrated because `app` runs a classic Plexus container, which can't create the components of version 2.0.)~~>--><dependency>
                          <groupId>org.sonatype.plexus</groupId>
                          <artifactId>plexus-sec-dispatcher</artifactId>
                          <version>1.4</version>
                      </dependency>
                  </dependencies>
              </project>
              """
          )
        );
    }

    @Test
    void markWhatParentManagesForModuleThatRunsClassicContainer() {
        rewriteRun(
          pomXml(
            """
              <project>
                  <modelVersion>4.0.0</modelVersion>
                  <groupId>com.example</groupId>
                  <artifactId>parent</artifactId>
                  <version>1.0</version>
                  <packaging>pom</packaging>
                  <modules>
                      <module>core</module>
                  </modules>
                  <dependencyManagement>
                      <dependencies>
                          <dependency>
                              <groupId>org.sonatype.plexus</groupId>
                              <artifactId>plexus-cipher</artifactId>
                              <version>1.7</version>
                          </dependency>
                      </dependencies>
                  </dependencyManagement>
              </project>
              """,
            """
              <project>
                  <modelVersion>4.0.0</modelVersion>
                  <groupId>com.example</groupId>
                  <artifactId>parent</artifactId>
                  <version>1.0</version>
                  <packaging>pom</packaging>
                  <modules>
                      <module>core</module>
                  </modules>
                  <dependencyManagement>
                      <dependencies>
                          <!--~~(This was not migrated because `core` runs a classic Plexus container, which can't create the components of version 2.0.)~~>--><dependency>
                              <groupId>org.sonatype.plexus</groupId>
                              <artifactId>plexus-cipher</artifactId>
                              <version>1.7</version>
                          </dependency>
                      </dependencies>
                  </dependencyManagement>
              </project>
              """
          ),
          pomXml(
            """
              <project>
                  <modelVersion>4.0.0</modelVersion>
                  <parent>
                      <groupId>com.example</groupId>
                      <artifactId>parent</artifactId>
                      <version>1.0</version>
                  </parent>
                  <artifactId>core</artifactId>
                  <dependencies>
                      <dependency>
                          <groupId>org.codehaus.plexus</groupId>
                          <artifactId>plexus-container-default</artifactId>
                          <version>1.0-alpha-9-stable-1</version>
                      </dependency>
                      <dependency>
                          <groupId>org.sonatype.plexus</groupId>
                          <artifactId>plexus-cipher</artifactId>
                      </dependency>
                  </dependencies>
              </project>
              """,
            """
              <project>
                  <modelVersion>4.0.0</modelVersion>
                  <parent>
                      <groupId>com.example</groupId>
                      <artifactId>parent</artifactId>
                      <version>1.0</version>
                  </parent>
                  <artifactId>core</artifactId>
                  <dependencies>
                      <dependency>
                          <groupId>org.codehaus.plexus</groupId>
                          <artifactId>plexus-container-default</artifactId>
                          <version>1.0-alpha-9-stable-1</version>
                      </dependency>
                      <!--~~(This was not migrated because `core` runs a classic Plexus container, which can't create the components of version 2.0.)~~>--><dependency>
                          <groupId>org.sonatype.plexus</groupId>
                          <artifactId>plexus-cipher</artifactId>
                      </dependency>
                  </dependencies>
              </project>
              """,
            spec -> spec.path("core/pom.xml")
          )
        );
    }

    @Test
    void markGradleBuildThatRunsClassicContainer() {
        rewriteRun(
          spec -> spec.beforeRecipe(withToolingApi()),
          mavenProject("app",
            buildGradle(
              """
                plugins {
                    id 'java-library'
                }
                repositories {
                    mavenCentral()
                }
                dependencies {
                    implementation 'org.codehaus.plexus:plexus-container-default:1.0-alpha-9-stable-1'
                    implementation 'org.sonatype.plexus:plexus-sec-dispatcher:1.4'
                }
                """,
              """
                /*~~(This was not migrated because `app` runs a classic Plexus container, which can't create the components of version 2.0.)~~>*/plugins {
                    id 'java-library'
                }
                repositories {
                    mavenCentral()
                }
                dependencies {
                    implementation 'org.codehaus.plexus:plexus-container-default:1.0-alpha-9-stable-1'
                    implementation 'org.sonatype.plexus:plexus-sec-dispatcher:1.4'
                }
                """
            )
          )
        );
    }

    @Test
    void invertedMarksEveryFileWithoutClassicContainer() {
        rewriteRun(
          spec -> spec.recipe(new FindSonatypePlexusCipherInClassicPlexusContainer(true)),
          pomXml(
            """
              <project>
                  <modelVersion>4.0.0</modelVersion>
                  <groupId>com.example</groupId>
                  <artifactId>app</artifactId>
                  <version>1.0</version>
                  <dependencies>
                      <dependency>
                          <groupId>org.sonatype.plexus</groupId>
                          <artifactId>plexus-sec-dispatcher</artifactId>
                          <version>1.4</version>
                      </dependency>
                  </dependencies>
              </project>
              """,
            """
              <!--~~>--><project>
                  <modelVersion>4.0.0</modelVersion>
                  <groupId>com.example</groupId>
                  <artifactId>app</artifactId>
                  <version>1.0</version>
                  <dependencies>
                      <dependency>
                          <groupId>org.sonatype.plexus</groupId>
                          <artifactId>plexus-sec-dispatcher</artifactId>
                          <version>1.4</version>
                      </dependency>
                  </dependencies>
              </project>
              """
          ),
          text("Encrypts passwords.", "~~>Encrypts passwords.")
        );
    }

    @Nested
    class NoChange {

        @Test
        void sisuRunsInPlaceOfClassicContainer() {
            rewriteRun(
              pomXml(
                """
                  <project>
                      <modelVersion>4.0.0</modelVersion>
                      <groupId>com.example</groupId>
                      <artifactId>app</artifactId>
                      <version>1.0</version>
                      <dependencies>
                          <dependency>
                              <groupId>org.codehaus.plexus</groupId>
                              <artifactId>plexus-container-default</artifactId>
                              <version>1.5.5</version>
                          </dependency>
                          <dependency>
                              <groupId>org.eclipse.sisu</groupId>
                              <artifactId>org.eclipse.sisu.plexus</artifactId>
                              <version>0.3.5</version>
                          </dependency>
                          <dependency>
                              <groupId>org.sonatype.plexus</groupId>
                              <artifactId>plexus-sec-dispatcher</artifactId>
                              <version>1.4</version>
                          </dependency>
                      </dependencies>
                  </project>
                  """
              )
            );
        }

        @Test
        void invertedWithClassicContainer() {
            rewriteRun(
              spec -> spec.recipe(new FindSonatypePlexusCipherInClassicPlexusContainer(true)),
              pomXml(
                """
                  <project>
                      <modelVersion>4.0.0</modelVersion>
                      <groupId>com.example</groupId>
                      <artifactId>app</artifactId>
                      <version>1.0</version>
                      <dependencies>
                          <dependency>
                              <groupId>org.codehaus.plexus</groupId>
                              <artifactId>plexus-container-default</artifactId>
                              <version>1.0-alpha-9-stable-1</version>
                          </dependency>
                          <dependency>
                              <groupId>org.sonatype.plexus</groupId>
                              <artifactId>plexus-sec-dispatcher</artifactId>
                              <version>1.4</version>
                          </dependency>
                      </dependencies>
                  </project>
                  """
              )
            );
        }
    }
}
