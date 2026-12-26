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
package org.openrewrite.apache.httpclient3;

import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.openrewrite.DocumentExample;
import org.openrewrite.InMemoryExecutionContext;
import org.openrewrite.java.JavaParser;
import org.openrewrite.test.RecipeSpec;
import org.openrewrite.test.RewriteTest;

import static org.assertj.core.api.Assertions.assertThat;
import static org.openrewrite.gradle.Assertions.buildGradle;
import static org.openrewrite.gradle.toolingapi.Assertions.withToolingApi;
import static org.openrewrite.java.Assertions.*;
import static org.openrewrite.maven.Assertions.pomXml;
import static org.openrewrite.test.SourceSpecs.text;
import static org.openrewrite.xml.Assertions.xml;

class MigrateCommonsHttpClient3To4Test implements RewriteTest {

    //language=xml
    private static final String POM = """
            <project>
                <modelVersion>4.0.0</modelVersion>
                <groupId>org.example</groupId>
                <artifactId>example</artifactId>
                <version>1.0.0</version>
                <dependencies>
                    <dependency>
                        <groupId>commons-httpclient</groupId>
                        <artifactId>commons-httpclient</artifactId>
                        <version>3.1</version>
                    </dependency>
                </dependencies>
            </project>
            """;

    //language=java
    private static final String MIGRATABLE = """
            import org.apache.commons.httpclient.HttpClient;
            import org.apache.commons.httpclient.methods.GetMethod;

            class A {
                private final HttpClient client = new HttpClient();

                int get(String url) throws Exception {
                    GetMethod get = new GetMethod(url);
                    try {
                        return client.executeMethod(get);
                    } finally {
                        get.releaseConnection();
                    }
                }
            }
            """;

    //language=xml
    private static final String CHILD_POM = """
            <project>
                <modelVersion>4.0.0</modelVersion>
                <parent>
                    <groupId>org.example</groupId>
                    <artifactId>parent</artifactId>
                    <version>1.0.0</version>
                </parent>
                <artifactId>CHILD</artifactId>
                <dependencies>
                    <dependency>
                        <groupId>commons-httpclient</groupId>
                        <artifactId>commons-httpclient</artifactId>
                    </dependency>
                </dependencies>
            </project>
            """;

    //language=java
    private static final String UNMIGRATABLE = """
            import org.apache.commons.httpclient.methods.GetMethod;

            class B {
                void query(GetMethod get) {
                    get.setQueryString("a=1");
                }
            }
            """;

    //language=java
    private static final String MIGRATED = """
            import org.apache.http.HttpResponse;
            import org.apache.http.client.HttpClient;
            import org.apache.http.client.methods.HttpGet;
            import org.apache.http.impl.client.HttpClients;

            class A {
                private final HttpClient client = HttpClients.custom().disableContentCompression().build();

                int get(String url) throws Exception {
                    HttpGet get = new HttpGet(url);
                    try {
                        HttpResponse response = client.execute(get);
                        return response.getStatusLine().getStatusCode();
                    } finally {
                        get.releaseConnection();
                    }
                }
            }
            """;

    @Override
    public void defaults(RecipeSpec spec) {
        spec
                .parser(JavaParser.fromJavaVersion().classpathFromResources(new InMemoryExecutionContext(), "commons-httpclient-3"))
                .afterParser(JavaParser.fromJavaVersion().classpathFromResources(new InMemoryExecutionContext(),
                        "commons-httpclient-3",
                        "httpclient-4",
                        "httpcore-4"))
                .recipeFromResources("org.openrewrite.apache.httpclient3.MigrateCommonsHttpClient3To4");
    }

    @DocumentExample
    @Test
    void replacesDependencyWhereAllCodeMigrates() {
        rewriteRun(
                mavenProject("proj",
                        srcMainJava(java(MIGRATABLE, MIGRATED)),
                        pomXml(POM, spec -> spec.after(pom -> assertThat(pom)
                                .contains("<groupId>org.apache.httpcomponents</groupId>")
                                .containsPattern("<version>4\\.5\\.\\d+</version>")
                                .doesNotContain("<artifactId>commons-httpclient</artifactId>")
                                .actual()))
                )
        );
    }

    @Test
    void migratesThroughUpgradeApacheHttpClient_4_5() {
        rewriteRun(
                spec -> spec.recipeFromResources("org.openrewrite.apache.httpclient4.UpgradeApacheHttpClient_4_5"),
                mavenProject("proj",
                        srcMainJava(java(MIGRATABLE, MIGRATED)),
                        pomXml(POM, spec -> spec.after(pom -> assertThat(pom)
                                .contains("<artifactId>httpclient</artifactId>")
                                .containsPattern("<version>4\\.5\\.\\d+</version>")
                                .doesNotContain("<artifactId>commons-httpclient</artifactId>")
                                .actual()))
                )
        );
    }

    @Test
    void replacesGradleDependencyWhereAllCodeMigrates() {
        rewriteRun(
                spec -> spec.beforeRecipe(withToolingApi()),
                mavenProject("proj",
                        srcMainJava(java(MIGRATABLE, MIGRATED)),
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
                                            implementation 'commons-httpclient:commons-httpclient:3.1'
                                        }
                                        """,
                                spec -> spec.after(gradle -> assertThat(gradle)
                                        .containsPattern("implementation 'org\\.apache\\.httpcomponents:httpclient:4\\.5\\.\\d+'")
                                        .doesNotContain("commons-httpclient")
                                        .actual())
                        )
                )
        );
    }

    @Test
    void addsHttpClient4BesideCommonsHttpClientWhereSomeCodeMigrates() {
        rewriteRun(
                mavenProject("proj",
                        srcMainJava(
                                java(MIGRATABLE, MIGRATED),
                                java(UNMIGRATABLE)
                        ),
                        pomXml(POM, spec -> spec.after(pom -> assertThat(pom)
                                .contains("<artifactId>commons-httpclient</artifactId>")
                                .contains("<artifactId>httpclient</artifactId>")
                                .actual()))
                )
        );
    }

    @Test
    void removesCommonsHttpClientWhereHttpClientIsDeclaredAlready() {
        rewriteRun(
                mavenProject("proj",
                        srcMainJava(
                                java(MIGRATABLE, MIGRATED)
                        ),
                        //language=xml
                        pomXml(
                                """
                                        <project>
                                            <modelVersion>4.0.0</modelVersion>
                                            <groupId>org.example</groupId>
                                            <artifactId>example</artifactId>
                                            <version>1.0.0</version>
                                            <properties>
                                                <httpcomponents.version>4.5.13</httpcomponents.version>
                                            </properties>
                                            <dependencies>
                                                <dependency>
                                                    <groupId>commons-httpclient</groupId>
                                                    <artifactId>commons-httpclient</artifactId>
                                                    <version>3.1</version>
                                                </dependency>
                                                <dependency>
                                                    <groupId>org.apache.httpcomponents</groupId>
                                                    <artifactId>httpclient</artifactId>
                                                    <version>${httpcomponents.version}</version>
                                                </dependency>
                                            </dependencies>
                                        </project>
                                        """,
                                """
                                        <project>
                                            <modelVersion>4.0.0</modelVersion>
                                            <groupId>org.example</groupId>
                                            <artifactId>example</artifactId>
                                            <version>1.0.0</version>
                                            <properties>
                                                <httpcomponents.version>4.5.13</httpcomponents.version>
                                            </properties>
                                            <dependencies>
                                                <dependency>
                                                    <groupId>org.apache.httpcomponents</groupId>
                                                    <artifactId>httpclient</artifactId>
                                                    <version>${httpcomponents.version}</version>
                                                </dependency>
                                            </dependencies>
                                        </project>
                                        """
                        )
                )
        );
    }

    @Test
    void addsHttpClient4WhereCommonsHttpClientIsTransitive() {
        rewriteRun(
                mavenProject("proj",
                        srcMainJava(
                                java(MIGRATABLE, MIGRATED)
                        ),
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
                                                    <groupId>org.apache.solr</groupId>
                                                    <artifactId>solr-solrj</artifactId>
                                                    <version>1.4.1</version>
                                                </dependency>
                                            </dependencies>
                                        </project>
                                        """,
                                spec -> spec.after(pom -> assertThat(pom)
                                        .contains("<artifactId>solr-solrj</artifactId>")
                                        .contains("<artifactId>httpclient</artifactId>")
                                        .doesNotContain("<artifactId>commons-httpclient</artifactId>")
                                        .actual())
                        )
                )
        );
    }

    @Test
    void keepsCommonsHttpClientWhereAnotherModuleKeeps3x() {
        rewriteRun(
                mavenProject("parent",
                        //language=xml
                        pomXml(
                                """
                                        <project>
                                            <modelVersion>4.0.0</modelVersion>
                                            <groupId>org.example</groupId>
                                            <artifactId>parent</artifactId>
                                            <version>1.0.0</version>
                                            <packaging>pom</packaging>
                                            <modules>
                                                <module>core</module>
                                                <module>app</module>
                                            </modules>
                                            <dependencyManagement>
                                                <dependencies>
                                                    <dependency>
                                                        <groupId>commons-httpclient</groupId>
                                                        <artifactId>commons-httpclient</artifactId>
                                                        <version>3.1</version>
                                                    </dependency>
                                                </dependencies>
                                            </dependencyManagement>
                                        </project>
                                        """
                        ),
                        mavenProject("core",
                                srcMainJava(
                                        java(UNMIGRATABLE)
                                ),
                                //language=xml
                                pomXml(CHILD_POM.replace("CHILD", "core"))
                        ),
                        mavenProject("app",
                                srcMainJava(
                                        java(MIGRATABLE, MIGRATED)
                                ),
                                //language=xml
                                // The managed version, and `commons-httpclient` here, also serve `core`, which keeps 3.x
                                pomXml(CHILD_POM.replace("CHILD", "app"), spec -> spec.after(pom -> assertThat(pom)
                                        .contains("<artifactId>httpclient</artifactId>")
                                        .contains("<artifactId>commons-httpclient</artifactId>")
                                        .actual()))
                        )
                )
        );
    }

    @Test
    void keepsCommonsHttpClientWhereAFileImportsAnUnsupportedType() {
        rewriteRun(
                mavenProject("proj",
                        srcMainJava(
                                java(MIGRATABLE, MIGRATED),
                                //language=java
                                java(
                                        """
                                                import org.apache.commons.httpclient.Cookie;

                                                class B {
                                                }
                                                """
                                )
                        ),
                        pomXml(POM, spec -> spec.after(pom -> assertThat(pom)
                                .contains("<artifactId>commons-httpclient</artifactId>")
                                .contains("<artifactId>httpclient</artifactId>")
                                .actual()))
                )
        );
    }

    @Test
    void replacesTestDependencyWhereTestCodeMigrates() {
        rewriteRun(
                mavenProject("proj",
                        srcTestJava(
                                //language=java
                                java(
                                        """
                                                import static org.apache.commons.httpclient.HttpStatus.SC_OK;

                                                class ATest {
                                                    int ok = SC_OK;
                                                }
                                                """,
                                        """
                                                import static org.apache.http.HttpStatus.SC_OK;

                                                class ATest {
                                                    int ok = SC_OK;
                                                }
                                                """
                                )
                        ),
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
                                                    <groupId>commons-httpclient</groupId>
                                                    <artifactId>commons-httpclient</artifactId>
                                                    <version>3.1</version>
                                                    <scope>test</scope>
                                                </dependency>
                                            </dependencies>
                                        </project>
                                        """,
                                spec -> spec.after(pom -> assertThat(pom)
                                        .containsOnlyOnce("<artifactId>httpclient</artifactId>")
                                        .contains("<scope>test</scope>")
                                        .doesNotContain("commons-httpclient")
                                        .actual())
                        )
                )
        );
    }

    @Test
    void keepsCommonsHttpClientNamedInConfiguration() {
        rewriteRun(
                mavenProject("proj",
                        srcMainJava(java(MIGRATABLE, MIGRATED)),
                        srcMainResources(
                                //language=xml
                                xml(
                                        """
                                                <beans>
                                                    <bean id="httpClient" class="org.apache.commons.httpclient.HttpClient"/>
                                                </beans>
                                                """,
                                        spec -> spec.path("applicationContext.xml")
                                )
                        ),
                        pomXml(POM, spec -> spec.after(pom -> assertThat(pom)
                                .contains("<artifactId>commons-httpclient</artifactId>")
                                .contains("<artifactId>httpclient</artifactId>")
                                .actual()))
                )
        );
    }

    @Test
    void keepsCommonsHttpClientNamedInConfigurationBesideWordLogger() {
        rewriteRun(
                mavenProject("proj",
                        srcMainJava(java(MIGRATABLE, MIGRATED)),
                        srcMainResources(
                                //language=xml
                                xml(
                                        """
                                                <beans>
                                                    <bean id="auditLoggerClient" class="org.apache.commons.httpclient.HttpClient"/>
                                                </beans>
                                                """,
                                        spec -> spec.path("applicationContext.xml")
                                )
                        ),
                        pomXml(POM, spec -> spec.after(pom -> assertThat(pom)
                                .contains("<artifactId>commons-httpclient</artifactId>")
                                .contains("<artifactId>httpclient</artifactId>")
                                .actual()))
                )
        );
    }

    @Test
    void replacesDependencyBesideLogbackLoggerNamedForHttpClient3Class() {
        rewriteRun(
                mavenProject("proj",
                        srcMainJava(java(MIGRATABLE, MIGRATED)),
                        srcMainResources(
                                //language=xml
                                xml(
                                        """
                                                <configuration>
                                                    <logger name="org.apache.commons.httpclient.HttpMethodBase" level="ERROR"/>
                                                </configuration>
                                                """,
                                        spec -> spec.path("logback.xml")
                                )
                        ),
                        pomXml(POM, spec -> spec.after(pom -> assertThat(pom)
                                .contains("<artifactId>httpclient</artifactId>")
                                .doesNotContain("<artifactId>commons-httpclient</artifactId>")
                                .actual()))
                )
        );
    }

    @Test
    void keepsCommonsHttpClientThatAnotherModuleGetsThroughThisOne() {
        rewriteRun(
                mavenProject("parent",
                        //language=xml
                        pomXml(
                                """
                                        <project>
                                            <modelVersion>4.0.0</modelVersion>
                                            <groupId>org.example</groupId>
                                            <artifactId>parent</artifactId>
                                            <version>1.0.0</version>
                                            <packaging>pom</packaging>
                                            <modules>
                                                <module>core</module>
                                                <module>app</module>
                                            </modules>
                                        </project>
                                        """
                        ),
                        mavenProject("core",
                                srcMainJava(
                                        java(MIGRATABLE, MIGRATED)
                                ),
                                //language=xml
                                pomXml(
                                        """
                                                <project>
                                                    <modelVersion>4.0.0</modelVersion>
                                                    <parent>
                                                        <groupId>org.example</groupId>
                                                        <artifactId>parent</artifactId>
                                                        <version>1.0.0</version>
                                                    </parent>
                                                    <artifactId>core</artifactId>
                                                    <dependencies>
                                                        <dependency>
                                                            <groupId>commons-httpclient</groupId>
                                                            <artifactId>commons-httpclient</artifactId>
                                                            <version>3.1</version>
                                                        </dependency>
                                                    </dependencies>
                                                </project>
                                                """,
                                        spec -> spec.after(pom -> assertThat(pom)
                                                .contains("<artifactId>commons-httpclient</artifactId>")
                                                .contains("<artifactId>httpclient</artifactId>")
                                                .actual())
                                )
                        ),
                        mavenProject("app",
                                srcMainJava(
                                        java(UNMIGRATABLE)
                                ),
                                //language=xml
                                pomXml(
                                        """
                                                <project>
                                                    <modelVersion>4.0.0</modelVersion>
                                                    <parent>
                                                        <groupId>org.example</groupId>
                                                        <artifactId>parent</artifactId>
                                                        <version>1.0.0</version>
                                                    </parent>
                                                    <artifactId>app</artifactId>
                                                    <dependencies>
                                                        <dependency>
                                                            <groupId>org.example</groupId>
                                                            <artifactId>core</artifactId>
                                                            <version>1.0.0</version>
                                                        </dependency>
                                                    </dependencies>
                                                </project>
                                                """
                                )
                        )
                )
        );
    }

    @Test
    void keepsCommonsHttpClientWhereHttpClientIsOnlyATestDependency() {
        rewriteRun(
                mavenProject("proj",
                        srcMainJava(
                                java(MIGRATABLE, MIGRATED)
                        ),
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
                                                    <groupId>commons-httpclient</groupId>
                                                    <artifactId>commons-httpclient</artifactId>
                                                    <version>3.1</version>
                                                </dependency>
                                                <dependency>
                                                    <groupId>org.apache.httpcomponents</groupId>
                                                    <artifactId>httpclient</artifactId>
                                                    <version>4.5.13</version>
                                                    <scope>test</scope>
                                                </dependency>
                                            </dependencies>
                                        </project>
                                        """,
                                spec -> spec.after(pom -> assertThat(pom)
                                        .contains("<artifactId>commons-httpclient</artifactId>")
                                        .contains("<artifactId>httpclient</artifactId>")
                                        .doesNotContain("<scope>test</scope>")
                                        .actual())
                        )
                )
        );
    }

    @Test
    void keepsCommonsHttpClientProvidedByTheRuntime() {
        rewriteRun(
                mavenProject("proj",
                        srcMainJava(java(MIGRATABLE, MIGRATED)),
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
                                                    <groupId>commons-httpclient</groupId>
                                                    <artifactId>commons-httpclient</artifactId>
                                                    <version>3.1</version>
                                                    <scope>provided</scope>
                                                </dependency>
                                            </dependencies>
                                        </project>
                                        """,
                                spec -> spec.after(pom -> assertThat(pom)
                                        .contains("<artifactId>commons-httpclient</artifactId>")
                                        .containsPattern("<artifactId>httpclient</artifactId>\\s*<version>4\\.5\\.\\d+</version>\\s*</dependency>")
                                        .actual())
                        )
                )
        );
    }

    @Test
    void keepsDependencyForClassLoadedByNameInJava() {
        rewriteRun(
                mavenProject("proj",
                        srcMainJava(
                                java(MIGRATABLE, MIGRATED),
                                java(
                                        """
                                                class Plugin {
                                                    Class<?> load() throws ClassNotFoundException {
                                                        return Class.forName("org.apache.commons.httpclient.HttpClient");
                                                    }
                                                }
                                                """
                                )
                        ),
                        pomXml(POM, spec -> spec.after(pom -> assertThat(pom)
                                .contains("<artifactId>httpclient</artifactId>")
                                .contains("<artifactId>commons-httpclient</artifactId>")
                                .actual()))
                )
        );
    }

    @Test
    void replacesDependencyBesideLoggerNamedForHttpClient3Class() {
        rewriteRun(
                mavenProject("proj",
                        srcMainJava(java(MIGRATABLE, MIGRATED)),
                        srcMainResources(
                                text(
                                        """
                                                log4j.logger.org.apache.commons.httpclient.HttpMethodBase=ERROR
                                                """,
                                        spec -> spec.path("log4j.properties")
                                )
                        ),
                        pomXml(POM, spec -> spec.after(pom -> assertThat(pom)
                                .contains("<artifactId>httpclient</artifactId>")
                                .doesNotContain("<artifactId>commons-httpclient</artifactId>")
                                .actual()))
                )
        );
    }

    // Gradle's AddDependency adds to `implementation` beside `testImplementation` since openrewrite/rewrite#10303
    @Test
    void addsGradleHttpClientBesideTestDependency() {
        rewriteRun(
                spec -> spec.beforeRecipe(withToolingApi()),
                mavenProject("proj",
                        srcMainJava(java(MIGRATABLE, MIGRATED)),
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
                                            implementation 'commons-httpclient:commons-httpclient:3.1'
                                            testImplementation 'org.apache.httpcomponents:httpclient:4.5.13'
                                        }
                                        """,
                                spec -> spec.after(gradle -> assertThat(gradle)
                                        .contains("implementation 'commons-httpclient:commons-httpclient:3.1'")
                                        .containsPattern("\\n\\s+implementation [\"']org\\.apache\\.httpcomponents:httpclient:4\\.5\\.\\d+[\"']")
                                        .actual())
                        )
                )
        );
    }

    @Nested
    class NoChange {

        @Test
        void leavesDependencyWhereNoCodeMigrates() {
            rewriteRun(
                    mavenProject("proj",
                            srcMainJava(
                                    java(UNMIGRATABLE)
                            ),
                            pomXml(POM)
                    )
            );
        }

        @Test
        void leavesModuleThatCompilesHttpClient3FromSource() {
            rewriteRun(
                    mavenProject("proj",
                            srcMainJava(
                                    java(MIGRATABLE),
                                    //language=java
                                    java(
                                            """
                                                    package org.apache.commons.httpclient.util;

                                                    public class DateUtil {
                                                    }
                                                    """
                                    )
                            ),
                            pomXml(POM)
                    )
            );
        }

        @Test
        void leavesDependencyOfModuleWithoutHttpClient3Code() {
            rewriteRun(
                    mavenProject("proj",
                            srcMainJava(
                                    //language=java
                                    java(
                                            """
                                                    class A {
                                                    }
                                                    """
                                    )
                            ),
                            pomXml(POM)
                    )
            );
        }
    }
}
