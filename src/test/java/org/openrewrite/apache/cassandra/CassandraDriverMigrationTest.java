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
package org.openrewrite.apache.cassandra;

import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.openrewrite.DocumentExample;
import org.openrewrite.InMemoryExecutionContext;
import org.openrewrite.java.JavaParser;
import org.openrewrite.test.RecipeSpec;
import org.openrewrite.test.RewriteTest;

import static org.assertj.core.api.Assertions.assertThat;
import static org.openrewrite.gradle.Assertions.buildGradle;
import static org.openrewrite.gradle.Assertions.buildGradleKts;
import static org.openrewrite.gradle.toolingapi.Assertions.withToolingApi;
import static org.openrewrite.java.Assertions.java;
import static org.openrewrite.java.Assertions.mavenProject;
import static org.openrewrite.java.Assertions.srcMainJava;
import static org.openrewrite.maven.Assertions.pomXml;

class CassandraDriverMigrationTest implements RewriteTest {
    @Override
    public void defaults(RecipeSpec spec) {
        spec
          .parser(JavaParser.fromJavaVersion().classpathFromResources(new InMemoryExecutionContext(), "java-driver-core-4", "java-driver-query-builder-4"))
          .recipeFromResources("org.openrewrite.apache.cassandra.CassandraDriverMigration");
    }

    // The Apache driver keeps the com.datastax.oss.driver packages, so code that uses the driver is left as it is.
    //language=java
    private static final String DRIVER_CODE = """
      import com.datastax.oss.driver.api.core.CqlSession;
      import com.datastax.oss.driver.api.core.cql.ResultSet;
      import com.datastax.oss.driver.api.core.cql.Row;
      import com.datastax.oss.driver.api.querybuilder.QueryBuilder;

      class Users {
          String nameOf(CqlSession session, int id) {
              ResultSet rs = session.execute(
                QueryBuilder.selectFrom("users").column("name").whereColumn("id").isEqualTo(QueryBuilder.literal(id)).build());
              Row row = rs.one();
              return row == null ? null : row.getString("name");
          }
      }
      """;

    @DocumentExample
    @Test
    void moveDriverToApacheCassandraGroup() {
        rewriteRun(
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
                          <groupId>com.datastax.oss</groupId>
                          <artifactId>java-driver-core</artifactId>
                          <version>4.17.0</version>
                      </dependency>
                      <dependency>
                          <groupId>com.datastax.oss</groupId>
                          <artifactId>java-driver-query-builder</artifactId>
                          <version>4.17.0</version>
                      </dependency>
                  </dependencies>
              </project>
              """,
            spec -> spec.after(pom -> assertThat(pom)
              .doesNotContain("com.datastax.oss")
              .doesNotContain("4.17.0")
              .contains("<groupId>org.apache.cassandra</groupId>")
              .contains("<artifactId>java-driver-core</artifactId>")
              .contains("<artifactId>java-driver-query-builder</artifactId>")
              .containsPattern("<version>4\\.19\\.\\d+</version>")
              .actual())
          )
        );
    }

    @Test
    void renameShadedGuava() {
        rewriteRun(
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
                          <groupId>com.datastax.oss</groupId>
                          <artifactId>java-driver-shaded-guava</artifactId>
                          <version>25.1-jre-graal-sub-1</version>
                      </dependency>
                      <dependency>
                          <groupId>com.datastax.oss</groupId>
                          <artifactId>java-driver-mapper-runtime</artifactId>
                          <version>4.17.0</version>
                      </dependency>
                  </dependencies>
              </project>
              """,
            spec -> spec.after(pom -> assertThat(pom)
              .doesNotContain("com.datastax.oss")
              .contains("<artifactId>java-driver-guava-shaded</artifactId>")
              .contains("<artifactId>java-driver-mapper-runtime</artifactId>")
              .containsPattern("<version>4\\.19\\.\\d+</version>")
              .actual())
          )
        );
    }

    @Test
    void mapperProcessorInAnnotationProcessorPaths() {
        rewriteRun(
          //language=xml
          pomXml(
            """
              <project>
                  <modelVersion>4.0.0</modelVersion>
                  <groupId>org.example</groupId>
                  <artifactId>example</artifactId>
                  <version>1.0.0</version>
                  <build>
                      <plugins>
                          <plugin>
                              <groupId>org.apache.maven.plugins</groupId>
                              <artifactId>maven-compiler-plugin</artifactId>
                              <version>3.13.0</version>
                              <configuration>
                                  <annotationProcessorPaths>
                                      <path>
                                          <groupId>com.datastax.oss</groupId>
                                          <artifactId>java-driver-mapper-processor</artifactId>
                                          <version>4.17.0</version>
                                      </path>
                                  </annotationProcessorPaths>
                              </configuration>
                          </plugin>
                      </plugins>
                  </build>
              </project>
              """,
            spec -> spec.after(pom -> assertThat(pom)
              .doesNotContain("com.datastax.oss")
              .doesNotContain("4.17.0")
              .contains("<artifactId>java-driver-mapper-processor</artifactId>")
              .containsPattern("<version>4\\.19\\.\\d+</version>")
              .actual())
          )
        );
    }

    @Test
    void gradleGroovyDsl() {
        rewriteRun(
          spec -> spec.beforeRecipe(withToolingApi()),
          buildGradle(
            //language=groovy
            """
              plugins {
                  id 'java-library'
              }

              repositories {
                  mavenCentral()
              }

              dependencies {
                  implementation 'com.datastax.oss:java-driver-core:4.17.0'
                  implementation 'com.datastax.oss:java-driver-query-builder:4.17.0'
              }
              """,
            spec -> spec.after(gradle -> assertThat(gradle)
              .doesNotContain("com.datastax.oss")
              .containsPattern("implementation 'org\\.apache\\.cassandra:java-driver-core:4\\.19\\.\\d+'")
              .containsPattern("implementation 'org\\.apache\\.cassandra:java-driver-query-builder:4\\.19\\.\\d+'")
              .actual())
          )
        );
    }

    @Test
    void gradleKotlinDsl() {
        rewriteRun(
          spec -> spec.beforeRecipe(withToolingApi()),
          buildGradleKts(
            //language=kotlin
            """
              plugins {
                  `java-library`
              }

              repositories {
                  mavenCentral()
              }

              dependencies {
                  implementation("com.datastax.oss:java-driver-core:4.17.0")
                  implementation("com.datastax.oss:java-driver-query-builder:4.17.0")
              }
              """,
            spec -> spec.after(gradle -> assertThat(gradle)
              .doesNotContain("com.datastax.oss")
              .containsPattern("implementation\\(\"org\\.apache\\.cassandra:java-driver-core:4\\.19\\.\\d+\"\\)")
              .containsPattern("implementation\\(\"org\\.apache\\.cassandra:java-driver-query-builder:4\\.19\\.\\d+\"\\)")
              .actual())
          )
        );
    }

    @Test
    void mavenBomImport() {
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
                    <dependencyManagement>
                        <dependencies>
                            <dependency>
                                <groupId>com.datastax.oss</groupId>
                                <artifactId>java-driver-bom</artifactId>
                                <version>4.17.0</version>
                                <type>pom</type>
                                <scope>import</scope>
                            </dependency>
                        </dependencies>
                    </dependencyManagement>
                    <dependencies>
                        <dependency>
                            <groupId>com.datastax.oss</groupId>
                            <artifactId>java-driver-core</artifactId>
                        </dependency>
                        <dependency>
                            <groupId>com.datastax.oss</groupId>
                            <artifactId>java-driver-query-builder</artifactId>
                        </dependency>
                    </dependencies>
                </project>
                """,
              spec -> spec.after(pom -> assertThat(pom)
                .doesNotContain("com.datastax.oss")
                .doesNotContain("4.17.0")
                .contains("<artifactId>java-driver-bom</artifactId>")
                .contains("<scope>import</scope>")
                .containsPattern("<version>4\\.19\\.\\d+</version>")
                .actual())
            ),
            srcMainJava(java(DRIVER_CODE))
          )
        );
    }

    @Test
    void mavenBomImportWithVersionProperty() {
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
                    <properties>
                        <driver.version>4.17.0</driver.version>
                    </properties>
                    <dependencyManagement>
                        <dependencies>
                            <dependency>
                                <groupId>com.datastax.oss</groupId>
                                <artifactId>java-driver-bom</artifactId>
                                <version>${driver.version}</version>
                                <type>pom</type>
                                <scope>import</scope>
                            </dependency>
                        </dependencies>
                    </dependencyManagement>
                    <dependencies>
                        <dependency>
                            <groupId>com.datastax.oss</groupId>
                            <artifactId>java-driver-core</artifactId>
                        </dependency>
                    </dependencies>
                </project>
                """,
              spec -> spec.after(pom -> assertThat(pom)
                .doesNotContain("com.datastax.oss")
                .doesNotContain("4.17.0")
                .contains("<artifactId>java-driver-bom</artifactId>")
                .contains("<version>${driver.version}</version>")
                .containsPattern("<driver\\.version>4\\.19\\.\\d+</driver\\.version>")
                .actual())
            ),
            srcMainJava(java(DRIVER_CODE))
          )
        );
    }

    @Test
    void gradleGroovyBomPlatform() {
        rewriteRun(
          spec -> spec.beforeRecipe(withToolingApi()),
          mavenProject("example",
            buildGradle(
              //language=groovy
              """
                plugins {
                    id 'java-library'
                }

                repositories {
                    mavenCentral()
                }

                dependencies {
                    implementation platform('com.datastax.oss:java-driver-bom:4.17.0')
                    implementation 'com.datastax.oss:java-driver-core'
                    implementation 'com.datastax.oss:java-driver-query-builder'
                }
                """,
              spec -> spec.after(gradle -> assertThat(gradle)
                .doesNotContain("com.datastax.oss")
                .containsPattern("platform\\('org\\.apache\\.cassandra:java-driver-bom:4\\.19\\.\\d+'\\)")
                .contains("'org.apache.cassandra:java-driver-core'")
                .contains("'org.apache.cassandra:java-driver-query-builder'")
                .actual())
            ),
            srcMainJava(java(DRIVER_CODE))
          )
        );
    }

    @Test
    void gradleKotlinBomPlatform() {
        rewriteRun(
          spec -> spec.beforeRecipe(withToolingApi()),
          mavenProject("example",
            buildGradleKts(
              //language=kotlin
              """
                plugins {
                    `java-library`
                }

                repositories {
                    mavenCentral()
                }

                dependencies {
                    implementation(platform("com.datastax.oss:java-driver-bom:4.17.0"))
                    implementation("com.datastax.oss:java-driver-core")
                    implementation("com.datastax.oss:java-driver-query-builder")
                }
                """,
              spec -> spec.after(gradle -> assertThat(gradle)
                .doesNotContain("com.datastax.oss")
                .containsPattern("platform\\(\"org\\.apache\\.cassandra:java-driver-bom:4\\.19\\.\\d+\"\\)")
                .contains("\"org.apache.cassandra:java-driver-core\"")
                .contains("\"org.apache.cassandra:java-driver-query-builder\"")
                .actual())
            ),
            srcMainJava(java(DRIVER_CODE))
          )
        );
    }

    @Test
    void leaveUnrelatedDataStaxDependenciesAlone() {
        rewriteRun(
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
                          <groupId>com.datastax.cassandra</groupId>
                          <artifactId>cassandra-driver-core</artifactId>
                          <version>3.11.5</version>
                      </dependency>
                  </dependencies>
              </project>
              """
          )
        );
    }

    @Test
    void leaveDataStaxArtifactsWithoutApacheCounterpartAlone() {
        rewriteRun(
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
                          <groupId>com.datastax.oss</groupId>
                          <artifactId>java-driver-policies</artifactId>
                          <version>1.1</version>
                      </dependency>
                  </dependencies>
              </project>
              """
          )
        );
    }

    @Test
    void addEsriDependencyWhenDseGeometryIsUsed() {
        rewriteRun(
          spec -> spec.recipeFromResources("org.openrewrite.apache.cassandra.AddEsriGeometryDependency"),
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
                            <groupId>org.apache.cassandra</groupId>
                            <artifactId>java-driver-core</artifactId>
                            <version>4.19.0</version>
                        </dependency>
                    </dependencies>
                </project>
                """,
              spec -> spec.after(pom -> assertThat(pom)
                .contains("<artifactId>esri-geometry-api</artifactId>")
                .actual())
            ),
            srcMainJava(
              //language=java
              java(
                """
                  import com.datastax.dse.driver.api.core.data.geometry.Point;

                  class Shapes {
                      Point origin() {
                          return Point.fromCoordinates(0, 0);
                      }
                  }
                  """
              )
            )
          )
        );
    }

    @Nested
    class DseDriver {

        @Test
        void moveDseDriverToApacheCassandraGroup() {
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
                                <groupId>com.datastax.dse</groupId>
                                <artifactId>dse-java-driver-core</artifactId>
                                <version>2.3.0</version>
                            </dependency>
                            <dependency>
                                <groupId>com.datastax.dse</groupId>
                                <artifactId>dse-java-driver-query-builder</artifactId>
                                <version>2.3.0</version>
                            </dependency>
                            <dependency>
                                <groupId>com.datastax.dse</groupId>
                                <artifactId>dse-java-driver-mapper-runtime</artifactId>
                                <version>2.3.0</version>
                            </dependency>
                        </dependencies>
                    </project>
                    """,
                  spec -> spec.after(pom -> assertThat(pom)
                    .doesNotContain("com.datastax.dse")
                    .doesNotContain("2.3.0")
                    .contains("<artifactId>java-driver-core</artifactId>")
                    .contains("<artifactId>java-driver-query-builder</artifactId>")
                    .contains("<artifactId>java-driver-mapper-runtime</artifactId>")
                    .containsPattern("<groupId>org.apache.cassandra</groupId>\\s*<artifactId>java-driver-core</artifactId>\\s*<version>4\\.19\\.\\d+</version>")
                    .actual())
                )
              )
            );
        }

        @Test
        void mapperProcessorInAnnotationProcessorPaths() {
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
                                <groupId>com.datastax.dse</groupId>
                                <artifactId>dse-java-driver-mapper-runtime</artifactId>
                                <version>2.3.0</version>
                            </dependency>
                        </dependencies>
                        <build>
                            <plugins>
                                <plugin>
                                    <groupId>org.apache.maven.plugins</groupId>
                                    <artifactId>maven-compiler-plugin</artifactId>
                                    <version>3.13.0</version>
                                    <configuration>
                                        <annotationProcessorPaths>
                                            <path>
                                                <groupId>com.datastax.dse</groupId>
                                                <artifactId>dse-java-driver-mapper-processor</artifactId>
                                                <version>2.3.0</version>
                                            </path>
                                        </annotationProcessorPaths>
                                    </configuration>
                                </plugin>
                            </plugins>
                        </build>
                    </project>
                    """,
                  spec -> spec.after(pom -> assertThat(pom)
                    .doesNotContain("com.datastax.dse")
                    .doesNotContain("2.3.0")
                    .contains("<artifactId>java-driver-mapper-runtime</artifactId>")
                    .contains("<artifactId>java-driver-mapper-processor</artifactId>")
                    .actual())
                )
              )
            );
        }

        @Test
        void gradleGroovyDsl() {
            rewriteRun(
              spec -> spec.beforeRecipe(withToolingApi()),
              mavenProject("example",
                buildGradle(
                  //language=groovy
                  """
                    plugins {
                        id 'java-library'
                    }

                    repositories {
                        mavenCentral()
                    }

                    dependencies {
                        implementation 'com.datastax.dse:dse-java-driver-core:2.3.0'
                        implementation 'com.datastax.dse:dse-java-driver-query-builder:2.3.0'
                    }
                    """,
                  spec -> spec.after(gradle -> assertThat(gradle)
                    .doesNotContain("com.datastax.dse")
                    .containsPattern("implementation 'org\\.apache\\.cassandra:java-driver-core:4\\.19\\.\\d+'")
                    .containsPattern("implementation 'org\\.apache\\.cassandra:java-driver-query-builder:4\\.19\\.\\d+'")
                    .actual())
                )
              )
            );
        }

        @Test
        void relocatedQueryBuilderWithoutCore() {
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
                                <groupId>com.datastax.dse</groupId>
                                <artifactId>dse-java-driver-query-builder</artifactId>
                                <version>2.4.0</version>
                            </dependency>
                        </dependencies>
                    </project>
                    """,
                  spec -> spec.after(pom -> assertThat(pom)
                    .doesNotContain("com.datastax.dse")
                    .containsPattern("<groupId>org.apache.cassandra</groupId>\\s*<artifactId>java-driver-query-builder</artifactId>\\s*<version>4\\.19\\.\\d+</version>")
                    .actual())
                )
              )
            );
        }

        @Test
        void exclusionOfUnshadedCore() {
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
                                <groupId>com.datastax.dse</groupId>
                                <artifactId>dse-java-driver-core-shaded</artifactId>
                                <version>2.3.0</version>
                            </dependency>
                            <dependency>
                                <groupId>com.datastax.dse</groupId>
                                <artifactId>dse-java-driver-query-builder</artifactId>
                                <version>2.3.0</version>
                                <exclusions>
                                    <exclusion>
                                        <groupId>com.datastax.dse</groupId>
                                        <artifactId>dse-java-driver-core</artifactId>
                                    </exclusion>
                                </exclusions>
                            </dependency>
                        </dependencies>
                    </project>
                    """,
                  spec -> spec.after(pom -> assertThat(pom)
                    .doesNotContain("com.datastax.dse")
                    .containsPattern("<exclusion>\\s*<groupId>org.apache.cassandra</groupId>\\s*<artifactId>java-driver-core</artifactId>")
                    .actual())
                )
              )
            );
        }

        @Test
        void leaveDseDriverOneAlone() {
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
                                <groupId>com.datastax.dse</groupId>
                                <artifactId>dse-java-driver-core</artifactId>
                                <version>1.9.0</version>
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
