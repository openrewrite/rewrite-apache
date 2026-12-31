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
package org.openrewrite.apache.commons.net;

import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.openrewrite.DocumentExample;
import org.openrewrite.java.JavaParser;
import org.openrewrite.test.RecipeSpec;
import org.openrewrite.test.RewriteTest;
import org.openrewrite.test.SourceSpecs;

import static org.openrewrite.gradle.Assertions.buildGradle;
import static org.openrewrite.gradle.toolingapi.Assertions.withToolingApi;
import static org.openrewrite.java.Assertions.java;
import static org.openrewrite.java.Assertions.mavenProject;
import static org.openrewrite.maven.Assertions.pomXml;

class ReplaceDeprecatedMethodsTest implements RewriteTest {

    @Override
    public void defaults(RecipeSpec spec) {
        spec
          .parser(JavaParser.fromJavaVersion().classpath("commons-net"))
          .recipeFromResources("org.openrewrite.apache.commons.net.ReplaceDeprecatedMethods");
    }

    private static SourceSpecs pom(String version) {
        return pomXml(
          //language=xml
          """
            <project>
                <groupId>com.example</groupId>
                <artifactId>app</artifactId>
                <version>1</version>
                <dependencies>
                    <dependency>
                        <groupId>commons-net</groupId>
                        <artifactId>commons-net</artifactId>
                        <version>%s</version>
                    </dependency>
                </dependencies>
            </project>
            """.formatted(version)
        );
    }

    @DocumentExample

    @Test
    void ftpClientTimeoutSetters() {
        rewriteRun(
          mavenProject("app",
            pom("3.9.0"),
            java(
              """
                import org.apache.commons.net.ftp.FTPClient;

                class Test {
                    void configure(FTPClient ftp, int dataTimeoutMillis) {
                        ftp.setDataTimeout(dataTimeoutMillis);
                        ftp.setControlKeepAliveTimeout(300);
                        ftp.setControlKeepAliveReplyTimeout(1000);
                    }
                }
                """,
              """
                import org.apache.commons.net.ftp.FTPClient;

                import java.time.Duration;

                class Test {
                    void configure(FTPClient ftp, int dataTimeoutMillis) {
                        ftp.setDataTimeout(Duration.ofMillis(dataTimeoutMillis));
                        ftp.setControlKeepAliveTimeout(Duration.ofSeconds(300));
                        ftp.setControlKeepAliveReplyTimeout(Duration.ofMillis(1000));
                    }
                }
                """
            )
          )
        );
    }

    @Test
    void ftpsClientInheritsSetters() {
        rewriteRun(
          mavenProject("app",
            pom("3.11.1"),
            java(
              """
                import org.apache.commons.net.ftp.FTPSClient;

                class Test {
                    void configure(FTPSClient ftps) {
                        ftps.setDataTimeout(30_000);
                    }
                }
                """,
              """
                import org.apache.commons.net.ftp.FTPSClient;

                import java.time.Duration;

                class Test {
                    void configure(FTPSClient ftps) {
                        ftps.setDataTimeout(Duration.ofMillis(30_000));
                    }
                }
                """
            )
          )
        );
    }

    @Test
    void udpClientTimeoutSetters() {
        rewriteRun(
          mavenProject("app",
            pom("3.11.1"),
            java(
              """
                import org.apache.commons.net.tftp.TFTPClient;

                import java.net.SocketException;

                class Test {
                    void configure(TFTPClient tftp) throws SocketException {
                        tftp.setDefaultTimeout(5000);
                        tftp.open();
                        tftp.setSoTimeout(2000);
                    }
                }
                """,
              """
                import org.apache.commons.net.tftp.TFTPClient;

                import java.net.SocketException;
                import java.time.Duration;

                class Test {
                    void configure(TFTPClient tftp) throws SocketException {
                        tftp.setDefaultTimeout(Duration.ofMillis(5000));
                        tftp.open();
                        tftp.setSoTimeout(Duration.ofMillis(2000));
                    }
                }
                """
            )
          )
        );
    }

    @Test
    void telnetSendAyt() {
        rewriteRun(
          mavenProject("app",
            pom("3.11.1"),
            java(
              """
                import org.apache.commons.net.telnet.TelnetClient;

                class Test {
                    boolean ping(TelnetClient telnet, long timeoutMillis) throws Exception {
                        return telnet.sendAYT(timeoutMillis);
                    }
                }
                """,
              """
                import org.apache.commons.net.telnet.TelnetClient;

                import java.time.Duration;

                class Test {
                    boolean ping(TelnetClient telnet, long timeoutMillis) throws Exception {
                        return telnet.sendAYT(Duration.ofMillis(timeoutMillis));
                    }
                }
                """
            )
          )
        );
    }

    @Test
    void gradleProject() {
        rewriteRun(
          spec -> spec.beforeRecipe(withToolingApi()),
          mavenProject("app",
            buildGradle(
              """
                plugins {
                    id 'java'
                }
                repositories {
                    mavenCentral()
                }
                dependencies {
                    implementation 'commons-net:commons-net:3.11.1'
                }
                """
            ),
            java(
              """
                import org.apache.commons.net.ftp.FTPClient;

                class Test {
                    void configure(FTPClient ftp) {
                        ftp.setDataTimeout(30000);
                    }
                }
                """,
              """
                import org.apache.commons.net.ftp.FTPClient;

                import java.time.Duration;

                class Test {
                    void configure(FTPClient ftp) {
                        ftp.setDataTimeout(Duration.ofMillis(30000));
                    }
                }
                """
            )
          )
        );
    }

    /// Calls to an override keep going through it, so the override still runs.

    /// Its own call to the deprecated parent method is replaced, as that method does the same.

    @Test
    void overriddenSetter() {
        rewriteRun(
          mavenProject("app",
            pom("3.11.1"),
            java(
              """
                import org.apache.commons.net.ftp.FTPClient;

                class LoggingFtpClient extends FTPClient {
                    @Override
                    public void setDataTimeout(int timeoutMillis) {
                        System.out.println("data timeout " + timeoutMillis);
                        super.setDataTimeout(timeoutMillis);
                    }
                }
                """,
              """
                import org.apache.commons.net.ftp.FTPClient;

                import java.time.Duration;

                class LoggingFtpClient extends FTPClient {
                    @Override
                    public void setDataTimeout(int timeoutMillis) {
                        System.out.println("data timeout " + timeoutMillis);
                        super.setDataTimeout(Duration.ofMillis(timeoutMillis));
                    }
                }
                """
            ),
            java(
              """
                class Test {
                    void configure(LoggingFtpClient ftp) {
                        ftp.setDataTimeout(30000);
                    }
                }
                """
            )
          )
        );
    }

    @Nested
    class NoChange {
        @Test
        void ftpClientBefore3_9() {
            rewriteRun(
              mavenProject("app",
                pom("3.8.0"),
                java(
                  """
                    import org.apache.commons.net.ftp.FTPClient;

                    class Test {
                        void configure(FTPClient ftp) {
                            ftp.setDataTimeout(30000);
                            ftp.setControlKeepAliveTimeout(300);
                            ftp.setControlKeepAliveReplyTimeout(1000);
                        }
                    }
                    """
                )
              )
            );
        }

        @Test
        void durationSetters() {
            rewriteRun(
              mavenProject("app",
                pom("3.11.1"),
                java(
                  """
                    import org.apache.commons.net.ftp.FTPClient;

                    import java.time.Duration;

                    class Test {
                        void configure(FTPClient ftp) {
                            ftp.setDataTimeout(Duration.ofSeconds(30));
                            ftp.setControlKeepAliveTimeout(Duration.ofMinutes(5));
                            ftp.setControlKeepAliveReplyTimeout(Duration.ofSeconds(1));
                        }
                    }
                    """
                )
              )
            );
        }

        @Test
        void socketClientTimeoutSetters() {
            rewriteRun(
              mavenProject("app",
                pom("3.11.1"),
                java(
                  """
                    import org.apache.commons.net.ftp.FTPClient;

                    import java.net.SocketException;

                    class Test {
                        void configure(FTPClient ftp) throws SocketException {
                            ftp.setDefaultTimeout(5000);
                            ftp.setSoTimeout(2000);
                        }
                    }
                    """
                )
              )
            );
        }

        @Test
        void udpAndTelnetBefore3_10() {
            rewriteRun(
              mavenProject("app",
                pom("3.9.0"),
                java(
                  """
                    import org.apache.commons.net.telnet.TelnetClient;
                    import org.apache.commons.net.tftp.TFTPClient;

                    class Test {
                        boolean configure(TFTPClient tftp, TelnetClient telnet) throws Exception {
                            tftp.setDefaultTimeout(5000);
                            return telnet.sendAYT(1000);
                        }
                    }
                    """
                )
              )
            );
        }

        @Test
        void methodReferences() {
            rewriteRun(
              mavenProject("app",
                pom("3.11.1"),
                java(
                  """
                    import org.apache.commons.net.ftp.FTPClient;

                    import java.util.function.IntConsumer;

                    class Test {
                        IntConsumer dataTimeout(FTPClient ftp) {
                            return ftp::setDataTimeout;
                        }
                    }
                    """
                )
              )
            );
        }
    }
}
