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
package org.openrewrite.apache.xmlbeans;

import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.openrewrite.DocumentExample;
import org.openrewrite.InMemoryExecutionContext;
import org.openrewrite.java.JavaParser;
import org.openrewrite.test.RecipeSpec;
import org.openrewrite.test.RewriteTest;

import static org.openrewrite.java.Assertions.java;

class ReplaceSetLoadLineNumbersWithOptionTest implements RewriteTest {

    @Override
    public void defaults(RecipeSpec spec) {
        spec.recipe(new ReplaceSetLoadLineNumbersWithOption())
                .parser(JavaParser.fromJavaVersion().classpathFromResources(new InMemoryExecutionContext(), "xmlbeans-2"))
                .afterParser(JavaParser.fromJavaVersion().classpathFromResources(new InMemoryExecutionContext(), "xmlbeans-5"));
    }

    @DocumentExample
    @Test
    void endElement() {
        rewriteRun(
                //language=java
                java(
                        """
                                import org.apache.xmlbeans.XmlOptions;

                                class Load {
                                    XmlOptions options() {
                                        return new XmlOptions().setLoadLineNumbers(XmlOptions.LOAD_LINE_NUMBERS_END_ELEMENT).setLoadStripComments();
                                    }
                                }
                                """,
                        """
                                import org.apache.xmlbeans.XmlOptions;

                                class Load {
                                    XmlOptions options() {
                                        return new XmlOptions().setLoadLineNumbersEndElement().setLoadStripComments();
                                    }
                                }
                                """
                )
        );
    }

    @Test
    void lineNumbersKey() {
        rewriteRun(
                //language=java
                java(
                        """
                                import org.apache.xmlbeans.XmlOptions;

                                class Load {
                                    void configure(XmlOptions options) {
                                        options.setLoadLineNumbers(XmlOptions.LOAD_LINE_NUMBERS);
                                    }
                                }
                                """,
                        """
                                import org.apache.xmlbeans.XmlOptions;

                                class Load {
                                    void configure(XmlOptions options) {
                                        options.setLoadLineNumbers();
                                    }
                                }
                                """
                )
        );
    }

    @Test
    void staticImportedKey() {
        rewriteRun(
                //language=java
                java(
                        """
                                import org.apache.xmlbeans.XmlOptions;

                                import static org.apache.xmlbeans.XmlOptions.LOAD_LINE_NUMBERS_END_ELEMENT;

                                class Load {
                                    void configure(XmlOptions options) {
                                        options.setLoadLineNumbers(LOAD_LINE_NUMBERS_END_ELEMENT);
                                    }
                                }
                                """,
                        """
                                import org.apache.xmlbeans.XmlOptions;

                                class Load {
                                    void configure(XmlOptions options) {
                                        options.setLoadLineNumbersEndElement();
                                    }
                                }
                                """
                )
        );
    }

    @Test
    void keepsCallOnItsOwnLine() {
        rewriteRun(
                //language=java
                java(
                        """
                                import org.apache.xmlbeans.XmlOptions;

                                class Load {
                                    XmlOptions options() {
                                        return new XmlOptions().setLoadStripComments()
                                                .setLoadLineNumbers(XmlOptions.LOAD_LINE_NUMBERS_END_ELEMENT);
                                    }
                                }
                                """,
                        """
                                import org.apache.xmlbeans.XmlOptions;

                                class Load {
                                    XmlOptions options() {
                                        return new XmlOptions().setLoadStripComments()
                                                .setLoadLineNumbersEndElement();
                                    }
                                }
                                """
                )
        );
    }

    @Nested
    class NoChange {

        @Test
        void alreadyMigrated() {
            rewriteRun(
                    //language=java
                    java(
                            """
                                    import org.apache.xmlbeans.XmlOptions;

                                    class Load {
                                        void configure(XmlOptions options) {
                                            options.setLoadLineNumbers();
                                        }
                                    }
                                    """
                    )
            );
        }

        @Test
        void otherKey() {
            rewriteRun(
                    //language=java
                    java(
                            """
                                    import org.apache.xmlbeans.XmlOptions;

                                    class Load {
                                        void configure(XmlOptions options) {
                                            options.setLoadLineNumbers(XmlOptions.LOAD_STRIP_COMMENTS);
                                        }
                                    }
                                    """
                    )
            );
        }

        @Test
        void keyThatIsNoConstant() {
            rewriteRun(
                    //language=java
                    java(
                            """
                                    import org.apache.xmlbeans.XmlOptions;

                                    class Load {
                                        void configure(XmlOptions options, String option) {
                                            options.setLoadLineNumbers(option);
                                            options.setLoadLineNumbers("LOAD_LINE_NUMBERS_END_ELEMENT");
                                        }
                                    }
                                    """
                    )
            );
        }
    }
}
