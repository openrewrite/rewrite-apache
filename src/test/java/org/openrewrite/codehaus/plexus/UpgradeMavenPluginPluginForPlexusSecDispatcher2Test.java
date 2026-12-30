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

import static org.openrewrite.maven.Assertions.pomXml;

class UpgradeMavenPluginPluginForPlexusSecDispatcher2Test implements RewriteTest {

    @Override
    public void defaults(RecipeSpec spec) {
        spec.recipe(new UpgradeMavenPluginPluginForPlexusSecDispatcher2());
    }

    @DocumentExample
    @Test
    void upgradePluginOfModuleThatDeclaresSecDispatcher() {
        rewriteRun(
          pomXml(
            """
              <project>
                  <modelVersion>4.0.0</modelVersion>
                  <groupId>com.example</groupId>
                  <artifactId>example-maven-plugin</artifactId>
                  <version>1.0</version>
                  <packaging>maven-plugin</packaging>
                  <dependencies>
                      <dependency>
                          <groupId>org.sonatype.plexus</groupId>
                          <artifactId>plexus-sec-dispatcher</artifactId>
                          <version>1.4</version>
                      </dependency>
                  </dependencies>
                  <build>
                      <plugins>
                          <plugin>
                              <groupId>org.apache.maven.plugins</groupId>
                              <artifactId>maven-plugin-plugin</artifactId>
                              <version>3.4</version>
                          </plugin>
                      </plugins>
                  </build>
              </project>
              """,
            """
              <project>
                  <modelVersion>4.0.0</modelVersion>
                  <groupId>com.example</groupId>
                  <artifactId>example-maven-plugin</artifactId>
                  <version>1.0</version>
                  <packaging>maven-plugin</packaging>
                  <dependencies>
                      <dependency>
                          <groupId>org.sonatype.plexus</groupId>
                          <artifactId>plexus-sec-dispatcher</artifactId>
                          <version>1.4</version>
                      </dependency>
                  </dependencies>
                  <build>
                      <plugins>
                          <plugin>
                              <groupId>org.apache.maven.plugins</groupId>
                              <artifactId>maven-plugin-plugin</artifactId>
                              <version>3.5</version>
                          </plugin>
                      </plugins>
                  </build>
              </project>
              """
          )
        );
    }

    @Test
    void upgradePluginThatParentManages() {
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
                      <module>plugin</module>
                  </modules>
                  <build>
                      <pluginManagement>
                          <plugins>
                              <plugin>
                                  <groupId>org.apache.maven.plugins</groupId>
                                  <artifactId>maven-plugin-plugin</artifactId>
                                  <version>3.4</version>
                              </plugin>
                          </plugins>
                      </pluginManagement>
                  </build>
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
                      <module>plugin</module>
                  </modules>
                  <build>
                      <pluginManagement>
                          <plugins>
                              <plugin>
                                  <groupId>org.apache.maven.plugins</groupId>
                                  <artifactId>maven-plugin-plugin</artifactId>
                                  <version>3.5</version>
                              </plugin>
                          </plugins>
                      </pluginManagement>
                  </build>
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
                  <artifactId>example-maven-plugin</artifactId>
                  <packaging>maven-plugin</packaging>
                  <dependencies>
                      <dependency>
                          <groupId>org.sonatype.plexus</groupId>
                          <artifactId>plexus-sec-dispatcher</artifactId>
                          <version>1.4</version>
                      </dependency>
                  </dependencies>
              </project>
              """,
            spec -> spec.path("plugin/pom.xml")
          )
        );
    }

    @Nested
    class NoChange {

        @Test
        void pluginAlreadyReadsPlexusUtils() {
            rewriteRun(
              pomXml(
                """
                  <project>
                      <modelVersion>4.0.0</modelVersion>
                      <groupId>com.example</groupId>
                      <artifactId>example-maven-plugin</artifactId>
                      <version>1.0</version>
                      <packaging>maven-plugin</packaging>
                      <dependencies>
                          <dependency>
                              <groupId>org.sonatype.plexus</groupId>
                              <artifactId>plexus-sec-dispatcher</artifactId>
                              <version>1.4</version>
                          </dependency>
                      </dependencies>
                      <build>
                          <plugins>
                              <plugin>
                                  <groupId>org.apache.maven.plugins</groupId>
                                  <artifactId>maven-plugin-plugin</artifactId>
                                  <version>3.6.0</version>
                              </plugin>
                          </plugins>
                      </build>
                  </project>
                  """
              )
            );
        }

        @Test
        void onlyCipherIsDeclared() {
            rewriteRun(
              pomXml(
                """
                  <project>
                      <modelVersion>4.0.0</modelVersion>
                      <groupId>com.example</groupId>
                      <artifactId>example-maven-plugin</artifactId>
                      <version>1.0</version>
                      <packaging>maven-plugin</packaging>
                      <dependencies>
                          <dependency>
                              <groupId>org.sonatype.plexus</groupId>
                              <artifactId>plexus-cipher</artifactId>
                              <version>1.7</version>
                          </dependency>
                      </dependencies>
                      <build>
                          <plugins>
                              <plugin>
                                  <groupId>org.apache.maven.plugins</groupId>
                                  <artifactId>maven-plugin-plugin</artifactId>
                                  <version>3.4</version>
                              </plugin>
                          </plugins>
                      </build>
                  </project>
                  """
              )
            );
        }
    }
}
