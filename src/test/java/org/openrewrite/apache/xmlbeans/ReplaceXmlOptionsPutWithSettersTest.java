/*
 * Copyright 2025 the original author or authors.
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
import org.openrewrite.test.RecipeQualityValidation;
import org.openrewrite.test.RecipeQualityValidation.ParserTypes;
import org.openrewrite.test.RecipeSpec;
import org.openrewrite.test.RewriteTest;

import static org.openrewrite.java.Assertions.java;

class ReplaceXmlOptionsPutWithSettersTest implements RewriteTest {

    @Override
    public void defaults(RecipeSpec spec) {
        spec.recipe(new ReplaceXmlOptionsPutWithSetters())
                .parser(JavaParser.fromJavaVersion().classpathFromResources(new InMemoryExecutionContext(), "xmlbeans-2"));
    }

    @DocumentExample
    @Test
    void flagsAndValues() {
        rewriteRun(
                //language=java
                java(
                        """
                                import org.apache.xmlbeans.XmlOptions;

                                class Export {
                                    XmlOptions options() {
                                        XmlOptions options = new XmlOptions();
                                        options.put(XmlOptions.SAVE_PRETTY_PRINT);
                                        options.put(XmlOptions.SAVE_PRETTY_PRINT_INDENT, 3);
                                        options.put(XmlOptions.SAVE_AGGRESSIVE_NAMESPACES);
                                        return options;
                                    }
                                }
                                """,
                        """
                                import org.apache.xmlbeans.XmlOptions;

                                class Export {
                                    XmlOptions options() {
                                        XmlOptions options = new XmlOptions();
                                        options.setSavePrettyPrint();
                                        options.setSavePrettyPrintIndent(3);
                                        options.setSaveAggressiveNamespaces();
                                        return options;
                                    }
                                }
                                """
                )
        );
    }

    @Test
    void objectValues() {
        rewriteRun(
                // The setters come from XMLBeans 5, which declares `Map<String, String>` where 2.x has a raw `Map`
                spec -> spec.recipeQualityValidation(RecipeQualityValidation.builder().parserTypedTrees(ParserTypes.Erasure).build()),
                //language=java
                java(
                        """
                                import java.util.Map;
                                import javax.xml.namespace.QName;
                                import org.apache.xmlbeans.XmlOptions;

                                class Load {
                                    void configure(XmlOptions options, Map<String, String> namespaces, Integer limit) {
                                        options.put(XmlOptions.CHARACTER_ENCODING, "UTF-8");
                                        options.put(XmlOptions.LOAD_SUBSTITUTE_NAMESPACES, namespaces);
                                        options.put(XmlOptions.LOAD_REPLACE_DOCUMENT_ELEMENT, new QName("urn:x", "root"));
                                        options.put(XmlOptions.LOAD_ENTITY_BYTES_LIMIT, limit);
                                        options.put(XmlOptions.COPY_USE_NEW_SYNC_DOMAIN, Boolean.TRUE);
                                    }
                                }
                                """,
                        """
                                import java.util.Map;
                                import javax.xml.namespace.QName;
                                import org.apache.xmlbeans.XmlOptions;

                                class Load {
                                    void configure(XmlOptions options, Map<String, String> namespaces, Integer limit) {
                                        options.setCharacterEncoding("UTF-8");
                                        options.setLoadSubstituteNamespaces(namespaces);
                                        options.setLoadReplaceDocumentElement(new QName("urn:x", "root"));
                                        options.setLoadEntityBytesLimit(limit);
                                        options.setCopyUseNewSynchronizationDomain(Boolean.TRUE);
                                    }
                                }
                                """
                )
        );
    }

    @Test
    void staticImportedKeysStillInUse() {
        rewriteRun(
                //language=java
                java(
                        """
                                import org.apache.xmlbeans.XmlOptions;

                                import static org.apache.xmlbeans.XmlOptions.SAVE_OPTIMIZE_FOR_SPEED;
                                import static org.apache.xmlbeans.XmlOptions.SAVE_PRETTY_PRINT;
                                import static org.apache.xmlbeans.XmlOptions.SAVE_PRETTY_PRINT_INDENT;

                                class Export {
                                    void configure(XmlOptions options) {
                                        options.put(SAVE_PRETTY_PRINT);
                                        options.put(SAVE_PRETTY_PRINT_INDENT, 3);
                                        options.put(SAVE_OPTIMIZE_FOR_SPEED);
                                    }
                                }
                                """,
                        """
                                import org.apache.xmlbeans.XmlOptions;

                                import static org.apache.xmlbeans.XmlOptions.SAVE_OPTIMIZE_FOR_SPEED;

                                class Export {
                                    void configure(XmlOptions options) {
                                        options.setSavePrettyPrint();
                                        options.setSavePrettyPrintIndent(3);
                                        options.put(SAVE_OPTIMIZE_FOR_SPEED);
                                    }
                                }
                                """
                )
        );
    }

    @Test
    void wildcardStaticImport() {
        rewriteRun(
                //language=java
                java(
                        """
                                import org.apache.xmlbeans.XmlOptions;

                                import static org.apache.xmlbeans.XmlOptions.*;

                                class Export {
                                    void configure(XmlOptions options) {
                                        options.put(SAVE_PRETTY_PRINT);
                                        options.put(SAVE_PRETTY_PRINT_INDENT, 3);
                                    }
                                }
                                """,
                        """
                                import org.apache.xmlbeans.XmlOptions;

                                class Export {
                                    void configure(XmlOptions options) {
                                        options.setSavePrettyPrint();
                                        options.setSavePrettyPrintIndent(3);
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

                                class Export {
                                    void configure(Export export) {
                                        export.options()
                                                .put(XmlOptions.SAVE_PRETTY_PRINT_INDENT, 3);
                                    }

                                    XmlOptions options() {
                                        return new XmlOptions();
                                    }
                                }
                                """,
                        """
                                import org.apache.xmlbeans.XmlOptions;

                                class Export {
                                    void configure(Export export) {
                                        export.options()
                                                .setSavePrettyPrintIndent(3);
                                    }

                                    XmlOptions options() {
                                        return new XmlOptions();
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

                                    class Export {
                                        void configure(XmlOptions options) {
                                            options.setSavePrettyPrint().setSavePrettyPrintIndent(3);
                                        }
                                    }
                                    """
                    )
            );
        }

        @Test
        void keysWithoutSetterOrUnknownKeys() {
            rewriteRun(
                    //language=java
                    java(
                            """
                                    import org.apache.xmlbeans.XmlOptions;

                                    class Export {
                                        void configure(XmlOptions options, Object key, Object value) {
                                            options.put(key);
                                            options.put(key, value);
                                            options.put("SAVE_PRETTY_PRINT");
                                            options.put(XmlOptions.SAVE_OPTIMIZE_FOR_SPEED);
                                        }
                                    }
                                    """
                    )
            );
        }

        @Test
        void valueTheSetterDoesNotTake() {
            rewriteRun(
                    //language=java
                    java(
                            """
                                    import org.apache.xmlbeans.XmlOptions;

                                    class Export {
                                        void configure(XmlOptions options, Object indent) {
                                            options.put(XmlOptions.SAVE_PRETTY_PRINT_INDENT, indent);
                                            options.put(XmlOptions.SAVE_PRETTY_PRINT, Boolean.TRUE);
                                        }
                                    }
                                    """
                    )
            );
        }
    }
}
