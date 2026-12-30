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

import static org.openrewrite.gradle.Assertions.buildGradle;
import static org.openrewrite.gradle.toolingapi.Assertions.withToolingApi;
import static org.openrewrite.java.Assertions.*;
import static org.openrewrite.maven.Assertions.pomXml;
import static org.openrewrite.test.SourceSpecs.text;
import static org.openrewrite.xml.Assertions.xml;

class FindCommonsHttpClient3ModulesTest implements RewriteTest {

    private static final String REPLACES = "~~(Migrating this module to HttpClient 4.5 replaces `commons-httpclient` with `httpclient`.)~~>";
    private static final String REMOVES = "~~(Migrating this module to HttpClient 4.5 removes `commons-httpclient`. It already declares `httpclient`.)~~>";
    private static final String ADDS = "~~(Migrating this module to HttpClient 4.5 adds `httpclient`.)~~>";
    private static final String MIGRATED = "~~(This module has Commons HttpClient 3.x code that can move to HttpClient 4.5.)~~>";

    //language=java
    private static final String MIGRATABLE = """
      import org.apache.commons.httpclient.HttpStatus;

      class A {
          int ok = HttpStatus.SC_OK;
      }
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

    //language=xml
    private static final String POM_WITH_HTTPCLIENT_4 = """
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
                  <version>4.5.14</version>
              </dependency>
          </dependencies>
      </project>
      """;

    @Override
    public void defaults(RecipeSpec spec) {
        spec
          .parser(JavaParser.fromJavaVersion().classpathFromResources(new InMemoryExecutionContext(), "commons-httpclient-3"))
          .recipe(new FindCommonsHttpClient3Modules("replace"));
    }

    @DocumentExample
    @Test
    void replaceMarksModuleThatOnlyDeclaresCommonsHttpClient() {
        rewriteRun(
          mavenProject("proj",
            srcMainJava(java(MIGRATABLE, "/*" + REPLACES + "*/" + MIGRATABLE)),
            pomXml(POM, "<!--" + REPLACES + "-->" + POM)
          )
        );
    }

    @Test
    void replaceMarksGradleModule() {
        //language=groovy
        String gradle = """
          plugins {
              id 'java'
          }
          repositories {
              mavenCentral()
          }
          dependencies {
              implementation 'commons-httpclient:commons-httpclient:3.1'
          }
          """;
        rewriteRun(
          spec -> spec.beforeRecipe(withToolingApi()),
          mavenProject("proj",
            srcMainJava(java(MIGRATABLE, "/*" + REPLACES + "*/" + MIGRATABLE)),
            buildGradle(gradle, "/*" + REPLACES + "*/" + gradle)
          )
        );
    }

    @Test
    void removeMarksModuleThatDeclaresHttpClientToo() {
        rewriteRun(
          spec -> spec.recipe(new FindCommonsHttpClient3Modules("remove")),
          mavenProject("proj",
            srcMainJava(java(MIGRATABLE, "/*" + REMOVES + "*/" + MIGRATABLE)),
            pomXml(POM_WITH_HTTPCLIENT_4, "<!--" + REMOVES + "-->" + POM_WITH_HTTPCLIENT_4)
          )
        );
    }

    @Test
    void addMarksModuleThatMigratesInPart() {
        rewriteRun(
          spec -> spec.recipe(new FindCommonsHttpClient3Modules("add")),
          mavenProject("proj",
            srcMainJava(
              java(MIGRATABLE, "/*" + ADDS + "*/" + MIGRATABLE),
              java(UNMIGRATABLE, "/*" + ADDS + "*/" + UNMIGRATABLE)
            ),
            pomXml(POM, "<!--" + ADDS + "-->" + POM)
          )
        );
    }

    @Test
    void migratedMarksOnlyModuleWithCodeThatMigrates() {
        rewriteRun(
          spec -> spec.recipe(new FindCommonsHttpClient3Modules("migrated")),
          mavenProject("migrating",
            srcMainJava(java(MIGRATABLE, "/*" + MIGRATED + "*/" + MIGRATABLE))
          ),
          mavenProject("staying",
            srcMainJava(java(UNMIGRATABLE))
          )
        );
    }

    @Test
    void replaceMarksModuleWithLogbackLoggerNamedForCommonsHttpClientClass() {
        //language=xml
        String logback = """
          <configuration>
              <logger name="org.apache.commons.httpclient.HttpMethodBase" level="ERROR"/>
          </configuration>
          """;
        rewriteRun(
          mavenProject("proj",
            srcMainJava(java(MIGRATABLE, "/*" + REPLACES + "*/" + MIGRATABLE)),
            srcMainResources(
              xml(logback, "<!--" + REPLACES + "-->" + logback, spec -> spec.path("logback.xml"))
            ),
            pomXml(POM, "<!--" + REPLACES + "-->" + POM)
          )
        );
    }

    @Test
    void replaceMarksModuleWithLog4jLoggerNamedForCommonsHttpClientClass() {
        String log4j = "log4j.logger.org.apache.commons.httpclient.HttpMethodBase=ERROR";
        rewriteRun(
          mavenProject("proj",
            srcMainJava(java(MIGRATABLE, "/*" + REPLACES + "*/" + MIGRATABLE)),
            srcMainResources(
              text(log4j, REPLACES + log4j, spec -> spec.path("log4j.properties"))
            ),
            pomXml(POM, "<!--" + REPLACES + "-->" + POM)
          )
        );
    }

    @Nested
    class NoChange {

        @Test
        void replaceWhereSomeCodeStaysOnCommonsHttpClient() {
            rewriteRun(
              mavenProject("proj",
                srcMainJava(java(MIGRATABLE), java(UNMIGRATABLE)),
                pomXml(POM)
              )
            );
        }

        @Test
        void replaceWhereConfigurationNamesCommonsHttpClientClass() {
            rewriteRun(
              mavenProject("proj",
                srcMainJava(java(MIGRATABLE)),
                srcMainResources(
                  xml(
                    //language=xml
                    """
                      <beans>
                          <bean id="client" class="org.apache.commons.httpclient.HttpClient"/>
                      </beans>
                      """,
                    spec -> spec.path("applicationContext.xml")
                  )
                ),
                pomXml(POM)
              )
            );
        }

        @Test
        void addWhereHttpClientIsDeclared() {
            rewriteRun(
              spec -> spec.recipe(new FindCommonsHttpClient3Modules("add")),
              mavenProject("proj",
                srcMainJava(java(MIGRATABLE)),
                pomXml(POM_WITH_HTTPCLIENT_4)
              )
            );
        }

        @Test
        void replaceWhereConfigurationNamesCommonsHttpClientClassBesideWordLogger() {
            rewriteRun(
              mavenProject("proj",
                srcMainJava(java(MIGRATABLE)),
                srcMainResources(
                  xml(
                    //language=xml
                    """
                      <beans>
                          <bean id="auditLoggerClient" class="org.apache.commons.httpclient.HttpClient"/>
                      </beans>
                      """,
                    spec -> spec.path("applicationContext.xml")
                  )
                ),
                pomXml(POM)
              )
            );
        }

        @Test
        void replaceWhereJavaLoadsCommonsHttpClientClassByName() {
            rewriteRun(
              mavenProject("proj",
                srcMainJava(
                  java(MIGRATABLE),
                  //language=java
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
                pomXml(POM)
              )
            );
        }

        @Test
        void replaceWhereRuntimeProvidesCommonsHttpClient() {
            rewriteRun(
              mavenProject("proj",
                srcMainJava(java(MIGRATABLE)),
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
                    """
                )
              )
            );
        }
    }
}
