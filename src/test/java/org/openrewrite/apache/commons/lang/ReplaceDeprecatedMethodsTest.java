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
package org.openrewrite.apache.commons.lang;

import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.openrewrite.DocumentExample;
import org.openrewrite.java.JavaParser;
import org.openrewrite.test.RecipeSpec;
import org.openrewrite.test.RewriteTest;
import org.openrewrite.test.SourceSpecs;

import static org.openrewrite.java.Assertions.*;
import static org.openrewrite.maven.Assertions.pomXml;

class ReplaceDeprecatedMethodsTest implements RewriteTest {

    @Override
    public void defaults(RecipeSpec spec) {
        spec
                .parser(JavaParser.fromJavaVersion().classpath("commons-lang3"))
                .recipeFromResources("org.openrewrite.apache.commons.lang3.ReplaceDeprecatedMethods");
    }

    private static SourceSpecs commonsLang(String version, SourceSpecs... sources) {
        SourceSpecs[] all = new SourceSpecs[sources.length + 1];
        all[0] = pomXml(
                """
                        <project>
                            <groupId>com.example</groupId>
                            <artifactId>app</artifactId>
                            <version>1</version>
                            <dependencies>
                                <dependency>
                                    <groupId>org.apache.commons</groupId>
                                    <artifactId>commons-lang3</artifactId>
                                    <version>%s</version>
                                </dependency>
                            </dependencies>
                        </project>
                        """.formatted(version));
        System.arraycopy(sources, 0, all, 1, sources.length);
        return mavenProject("app", all);
    }

    @DocumentExample
    @Test
    void randomStringUtils() {
        rewriteRun(
                commonsLang("3.17.0",
                        java(
                                """
                                        import org.apache.commons.lang3.RandomStringUtils;

                                        class Test {
                                            String password = RandomStringUtils.randomAlphanumeric(20);
                                            String code = RandomStringUtils.randomNumeric(4, 6);
                                        }
                                        """,
                                """
                                        import org.apache.commons.lang3.RandomStringUtils;

                                        class Test {
                                            String password = RandomStringUtils.secure().nextAlphanumeric(20);
                                            String code = RandomStringUtils.secure().nextNumeric(4, 6);
                                        }
                                        """
                        )
                )
        );
    }

    @Test
    void everyRandomStringUtilsOverload() {
        rewriteRun(
                commonsLang("3.16.0",
                        java(
                                """
                                        import org.apache.commons.lang3.RandomStringUtils;

                                        class Test {
                                            void test(char[] chars) {
                                                RandomStringUtils.random(5);
                                                RandomStringUtils.random(5, true, false);
                                                RandomStringUtils.random(5, 'a', 'b');
                                                RandomStringUtils.random(5, chars);
                                                RandomStringUtils.random(5, "abc");
                                                RandomStringUtils.random(5, 32, 127, true, false);
                                                RandomStringUtils.random(5, 0, 3, true, false, chars);
                                                RandomStringUtils.randomAlphabetic(5);
                                                RandomStringUtils.randomAlphabetic(5, 9);
                                                RandomStringUtils.randomAlphanumeric(5);
                                                RandomStringUtils.randomAlphanumeric(5, 9);
                                                RandomStringUtils.randomAscii(5);
                                                RandomStringUtils.randomAscii(5, 9);
                                                RandomStringUtils.randomGraph(5);
                                                RandomStringUtils.randomGraph(5, 9);
                                                RandomStringUtils.randomNumeric(5);
                                                RandomStringUtils.randomNumeric(5, 9);
                                                RandomStringUtils.randomPrint(5);
                                                RandomStringUtils.randomPrint(5, 9);
                                            }
                                        }
                                        """,
                                """
                                        import org.apache.commons.lang3.RandomStringUtils;

                                        class Test {
                                            void test(char[] chars) {
                                                RandomStringUtils.secure().next(5);
                                                RandomStringUtils.secure().next(5, true, false);
                                                RandomStringUtils.secure().next(5, 'a', 'b');
                                                RandomStringUtils.secure().next(5, chars);
                                                RandomStringUtils.secure().next(5, "abc");
                                                RandomStringUtils.secure().next(5, 32, 127, true, false);
                                                RandomStringUtils.secure().next(5, 0, 3, true, false, chars);
                                                RandomStringUtils.secure().nextAlphabetic(5);
                                                RandomStringUtils.secure().nextAlphabetic(5, 9);
                                                RandomStringUtils.secure().nextAlphanumeric(5);
                                                RandomStringUtils.secure().nextAlphanumeric(5, 9);
                                                RandomStringUtils.secure().nextAscii(5);
                                                RandomStringUtils.secure().nextAscii(5, 9);
                                                RandomStringUtils.secure().nextGraph(5);
                                                RandomStringUtils.secure().nextGraph(5, 9);
                                                RandomStringUtils.secure().nextNumeric(5);
                                                RandomStringUtils.secure().nextNumeric(5, 9);
                                                RandomStringUtils.secure().nextPrint(5);
                                                RandomStringUtils.secure().nextPrint(5, 9);
                                            }
                                        }
                                        """
                        )
                )
        );
    }

    @Test
    void everyRandomUtilsOverload() {
        rewriteRun(
                commonsLang("3.16.0",
                        java(
                                """
                                        import org.apache.commons.lang3.RandomUtils;

                                        class Test {
                                            void test() {
                                                RandomUtils.nextBoolean();
                                                RandomUtils.nextBytes(8);
                                                RandomUtils.nextDouble();
                                                RandomUtils.nextDouble(1d, 2d);
                                                RandomUtils.nextFloat();
                                                RandomUtils.nextFloat(1f, 2f);
                                                RandomUtils.nextInt();
                                                RandomUtils.nextInt(1, 2);
                                                RandomUtils.nextLong();
                                                RandomUtils.nextLong(1L, 2L);
                                            }
                                        }
                                        """,
                                """
                                        import org.apache.commons.lang3.RandomUtils;

                                        class Test {
                                            void test() {
                                                RandomUtils.secure().randomBoolean();
                                                RandomUtils.secure().randomBytes(8);
                                                RandomUtils.secure().randomDouble();
                                                RandomUtils.secure().randomDouble(1d, 2d);
                                                RandomUtils.secure().randomFloat();
                                                RandomUtils.secure().randomFloat(1f, 2f);
                                                RandomUtils.secure().randomInt();
                                                RandomUtils.secure().randomInt(1, 2);
                                                RandomUtils.secure().randomLong();
                                                RandomUtils.secure().randomLong(1L, 2L);
                                            }
                                        }
                                        """
                        )
                )
        );
    }

    @Test
    void staticallyImported() {
        rewriteRun(
                commonsLang("3.18.0",
                        java(
                                """
                                        import static org.apache.commons.lang3.ObjectUtils.defaultIfNull;
                                        import static org.apache.commons.lang3.RandomStringUtils.randomAlphabetic;

                                        class Test {
                                            String name(String name) {
                                                return defaultIfNull(name, randomAlphabetic(8));
                                            }
                                        }
                                        """,
                                """
                                        import org.apache.commons.lang3.ObjectUtils;
                                        import org.apache.commons.lang3.RandomStringUtils;

                                        class Test {
                                            String name(String name) {
                                                return ObjectUtils.getIfNull(name, RandomStringUtils.secure().nextAlphabetic(8));
                                            }
                                        }
                                        """
                        )
                )
        );
    }

    @Test
    void defaultIfNull() {
        rewriteRun(
                commonsLang("3.18.0",
                        java(
                                """
                                        import org.apache.commons.lang3.ObjectUtils;

                                        import java.util.List;

                                        class Test {
                                            int size(Integer size) {
                                                return ObjectUtils.defaultIfNull(size, 0);
                                            }

                                            List<String> names(List<String> names) {
                                                return ObjectUtils.defaultIfNull(names, List.of());
                                            }

                                            String orNull(String name) {
                                                return ObjectUtils.defaultIfNull(name, null);
                                            }
                                        }
                                        """,
                                """
                                        import org.apache.commons.lang3.ObjectUtils;

                                        import java.util.List;

                                        class Test {
                                            int size(Integer size) {
                                                return ObjectUtils.getIfNull(size, 0);
                                            }

                                            List<String> names(List<String> names) {
                                                return ObjectUtils.getIfNull(names, List.of());
                                            }

                                            String orNull(String name) {
                                                return ObjectUtils.getIfNull(name, null);
                                            }
                                        }
                                        """
                        )
                )
        );
    }

    @Test
    void regularExpressions() {
        rewriteRun(
                commonsLang("3.8",
                        java(
                                """
                                        import org.apache.commons.lang3.StringUtils;

                                        class Test {
                                            void test(String text) {
                                                StringUtils.removeAll(text, "[0-9]");
                                                StringUtils.removeFirst(text, "[0-9]");
                                                StringUtils.replaceAll(text, "[0-9]", "#");
                                                StringUtils.replaceFirst(text, "[0-9]", "#");
                                            }
                                        }
                                        """,
                                """
                                        import org.apache.commons.lang3.RegExUtils;

                                        class Test {
                                            void test(String text) {
                                                RegExUtils.removeAll(text, "[0-9]");
                                                RegExUtils.removeFirst(text, "[0-9]");
                                                RegExUtils.replaceAll(text, "[0-9]", "#");
                                                RegExUtils.replaceFirst(text, "[0-9]", "#");
                                            }
                                        }
                                        """
                        )
                )
        );
    }

    @Test
    void renamedMethods() {
        rewriteRun(
                commonsLang("3.16.0",
                        java(
                                """
                                        import org.apache.commons.lang3.math.NumberUtils;
                                        import org.apache.commons.lang3.stream.Streams;
                                        import org.apache.commons.lang3.time.DurationUtils;

                                        import java.time.Duration;
                                        import java.util.List;
                                        import java.util.stream.Stream;

                                        class Test {
                                            boolean number(String s) {
                                                return NumberUtils.isNumber(s);
                                            }

                                            int nanos(Duration duration) {
                                                return DurationUtils.getNanosOfMiili(duration);
                                            }

                                            void streams(List<String> list, Stream<String> stream) {
                                                Streams.stream(list).forEach(System.out::println);
                                                Streams.stream(stream).forEach(System.out::println);
                                            }
                                        }
                                        """,
                                """
                                        import org.apache.commons.lang3.math.NumberUtils;
                                        import org.apache.commons.lang3.stream.Streams;
                                        import org.apache.commons.lang3.time.DurationUtils;

                                        import java.time.Duration;
                                        import java.util.List;
                                        import java.util.stream.Stream;

                                        class Test {
                                            boolean number(String s) {
                                                return NumberUtils.isCreatable(s);
                                            }

                                            int nanos(Duration duration) {
                                                return DurationUtils.getNanosOfMilli(duration);
                                            }

                                            void streams(List<String> list, Stream<String> stream) {
                                                Streams.failableStream(list).forEach(System.out::println);
                                                Streams.failableStream(stream).forEach(System.out::println);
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
        void randomBefore316() {
            rewriteRun(
                    commonsLang("3.15.0",
                            java(
                                    """
                                            import org.apache.commons.lang3.RandomStringUtils;

                                            class Test {
                                                String password = RandomStringUtils.randomAlphanumeric(20);
                                            }
                                            """
                            )
                    )
            );
        }

        @Test
        void defaultIfNullBefore318() {
            rewriteRun(
                    commonsLang("3.17.0",
                            java(
                                    """
                                            import org.apache.commons.lang3.ObjectUtils;

                                            class Test {
                                                String name(String name) {
                                                    return ObjectUtils.defaultIfNull(name, "none");
                                                }
                                            }
                                            """
                            )
                    )
            );
        }
    }
}
