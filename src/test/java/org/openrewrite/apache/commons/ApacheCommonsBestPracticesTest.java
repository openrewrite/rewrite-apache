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
package org.openrewrite.apache.commons;

import org.junit.jupiter.api.Test;
import org.openrewrite.DocumentExample;
import org.openrewrite.InMemoryExecutionContext;
import org.openrewrite.java.JavaParser;
import org.openrewrite.test.RecipeQualityValidation;
import org.openrewrite.test.RecipeQualityValidation.ParserTypes;
import org.openrewrite.test.RecipeSpec;
import org.openrewrite.test.RewriteTest;

import static org.openrewrite.java.Assertions.java;
import static org.openrewrite.java.Assertions.javaVersion;
import static org.openrewrite.java.Assertions.mavenProject;
import static org.openrewrite.maven.Assertions.pomXml;

class ApacheCommonsBestPracticesTest implements RewriteTest {

    @Override
    public void defaults(RecipeSpec spec) {
        spec
                .parser(JavaParser.fromJavaVersion().classpathFromResources(new InMemoryExecutionContext(), "commons-io", "commons-lang3"))
                .recipeFromResources("org.openrewrite.apache.commons.ApacheCommonsBestPractices");
    }

    @DocumentExample
    @Test
    void useJdkEquivalentsAndExplicitCharset() {
        rewriteRun(
                java(
                        """
                                import org.apache.commons.io.IOUtils;
                                import org.apache.commons.lang3.SystemUtils;

                                import java.io.InputStream;

                                class Test {
                                    String lineSeparator = SystemUtils.LINE_SEPARATOR;

                                    String read(InputStream in) throws Exception {
                                        return IOUtils.toString(in);
                                    }
                                }
                                """,
                        """
                                import org.apache.commons.io.IOUtils;

                                import java.io.InputStream;
                                import java.nio.charset.StandardCharsets;

                                class Test {
                                    String lineSeparator = System.lineSeparator();

                                    String read(InputStream in) throws Exception {
                                        return IOUtils.toString(in, StandardCharsets.UTF_8);
                                    }
                                }
                                """
                )
        );
    }

    @Test
    void migrateApacheCommonsCharsetsToStandardCharsets() {
        rewriteRun(
                java(
                        """
                                import org.apache.commons.io.Charsets;

                                import java.nio.charset.Charset;

                                class Test {
                                    Charset charset = Charsets.UTF_8;
                                }
                                """,
                        """
                                import java.nio.charset.Charset;
                                import java.nio.charset.StandardCharsets;

                                class Test {
                                    Charset charset = StandardCharsets.UTF_8;
                                }
                                """
                )
        );
    }

    @Test
    void relocateApacheCommonsIo() {
        rewriteRun(
                pomXml(
                        """
                                <project>
                                    <modelVersion>4.0.0</modelVersion>
                                    <groupId>com.mycompany.app</groupId>
                                    <artifactId>my-app</artifactId>
                                    <version>1</version>
                                    <dependencies>
                                        <dependency>
                                            <groupId>org.apache.commons</groupId>
                                            <artifactId>commons-io</artifactId>
                                            <version>1.3.2</version>
                                        </dependency>
                                    </dependencies>
                                </project>
                                """,
                        """
                                <project>
                                    <modelVersion>4.0.0</modelVersion>
                                    <groupId>com.mycompany.app</groupId>
                                    <artifactId>my-app</artifactId>
                                    <version>1</version>
                                    <dependencies>
                                        <dependency>
                                            <groupId>commons-io</groupId>
                                            <artifactId>commons-io</artifactId>
                                            <version>1.3.2</version>
                                        </dependency>
                                    </dependencies>
                                </project>
                                """
                )
        );
    }

    @Test
    void upgradeApacheCommonsLang() {
        rewriteRun(
                spec -> spec.parser(JavaParser.fromJavaVersion().classpathFromResources(new InMemoryExecutionContext(), "commons-lang-2", "commons-lang3")),
                //language=java
                java(
                        """
                                import org.apache.commons.lang.RandomStringUtils;
                                import org.apache.commons.lang.exception.ExceptionUtils;

                                class Test {
                                    String stackTrace(Throwable t) {
                                        String random = RandomStringUtils.random(10);
                                        return ExceptionUtils.getFullStackTrace(t);
                                    }
                                }
                                """,
                        """
                                import org.apache.commons.lang3.RandomStringUtils;
                                import org.apache.commons.lang3.exception.ExceptionUtils;

                                class Test {
                                    String stackTrace(Throwable t) {
                                        String random = RandomStringUtils.random(10);
                                        return ExceptionUtils.getStackTrace(t);
                                    }
                                }
                                """
                )
        );
    }

    @Test
    void upgradeApacheCommonsLangAndThenInlineToJdk() {
        rewriteRun(
                spec -> spec
                        .parser(JavaParser.fromJavaVersion().classpathFromResources(new InMemoryExecutionContext(), "commons-lang-2", "commons-lang3"))
                        .allSources(s -> s.markers(javaVersion(21))),
                //language=java
                java(
                        """
                                import org.apache.commons.lang.StringUtils;

                                class Test {
                                    boolean blank(String s) {
                                        return StringUtils.isBlank(s);
                                    }
                                }
                                """,
                        """
                                class Test {
                                    boolean blank(String s) {
                                        return s == null || s.isBlank();
                                    }
                                }
                                """
                )
        );
    }

    @Test
    void upgradeApacheCommonsCollections() {
        rewriteRun(
                spec -> spec.parser(JavaParser.fromJavaVersion().classpathFromResources(new InMemoryExecutionContext(), "commons-collections-3"))
                        .afterParser(JavaParser.fromJavaVersion().classpathFromResources(new InMemoryExecutionContext(), "commons-collections4-4.4")),
                //language=java
                java(
                        """
                                import org.apache.commons.collections.CollectionUtils;

                                class Test {
                                    static void reverse(Object[] input) {
                                        CollectionUtils.reverseArray(input);
                                    }
                                }
                                """,
                        """
                                import org.apache.commons.collections4.CollectionUtils;

                                class Test {
                                    static void reverse(Object[] input) {
                                        CollectionUtils.reverseArray(input);
                                    }
                                }
                                """
                )
        );
    }

    @Test
    void upgradeApacheCommonsMath() {
        rewriteRun(
                // ChangePackage keeps Commons Math 2's StatUtils.max, which throws no MathIllegalArgumentException
                spec -> spec.parser(JavaParser.fromJavaVersion().classpathFromResources(new InMemoryExecutionContext(), "commons-math-2", "commons-math3"))
                        .recipeQualityValidation(RecipeQualityValidation.builder().parserTypedTrees(ParserTypes.Erasure).build()),
                //language=java
                java(
                        """
                                import org.apache.commons.math.stat.StatUtils;

                                class Test {
                                    static double max(double[] data) {
                                        return StatUtils.max(data);
                                    }
                                }
                                """,
                        """
                                import org.apache.commons.math3.stat.StatUtils;

                                class Test {
                                    static double max(double[] data) {
                                        return StatUtils.max(data);
                                    }
                                }
                                """
                )
        );
    }

    @Test
    void replaceDeprecatedMethods() {
        rewriteRun(
                spec -> spec.parser(JavaParser.fromJavaVersion().classpath("commons-codec", "commons-lang3", "commons-pool2")),
                mavenProject("app",
                        pomXml(
                                """
                                        <project>
                                            <groupId>com.example</groupId>
                                            <artifactId>app</artifactId>
                                            <version>1</version>
                                            <dependencies>
                                                <dependency>
                                                    <groupId>commons-codec</groupId>
                                                    <artifactId>commons-codec</artifactId>
                                                    <version>1.17.1</version>
                                                </dependency>
                                                <dependency>
                                                    <groupId>org.apache.commons</groupId>
                                                    <artifactId>commons-lang3</artifactId>
                                                    <version>3.18.0</version>
                                                </dependency>
                                                <dependency>
                                                    <groupId>org.apache.commons</groupId>
                                                    <artifactId>commons-pool2</artifactId>
                                                    <version>2.12.0</version>
                                                </dependency>
                                            </dependencies>
                                        </project>
                                        """
                        ),
                        java(
                                """
                                        import org.apache.commons.codec.digest.DigestUtils;
                                        import org.apache.commons.lang3.RandomStringUtils;
                                        import org.apache.commons.pool2.impl.GenericObjectPoolConfig;

                                        class Test {
                                            String test(GenericObjectPoolConfig<String> config) {
                                                config.setMaxWaitMillis(100);
                                                return DigestUtils.shaHex(RandomStringUtils.randomAlphabetic(10));
                                            }
                                        }
                                        """,
                                """
                                        import org.apache.commons.codec.digest.DigestUtils;
                                        import org.apache.commons.lang3.RandomStringUtils;
                                        import org.apache.commons.pool2.impl.GenericObjectPoolConfig;

                                        import java.time.Duration;

                                        class Test {
                                            String test(GenericObjectPoolConfig<String> config) {
                                                config.setMaxWait(Duration.ofMillis(100));
                                                return DigestUtils.sha1Hex(RandomStringUtils.secure().nextAlphabetic(10));
                                            }
                                        }
                                        """
                        )
                )
        );
    }
}
