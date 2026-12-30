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
package org.openrewrite.apache.commons.compress;

import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.openrewrite.DocumentExample;
import org.openrewrite.java.JavaParser;
import org.openrewrite.test.RecipeSpec;
import org.openrewrite.test.RewriteTest;

import static org.openrewrite.gradle.Assertions.buildGradle;
import static org.openrewrite.gradle.toolingapi.Assertions.withToolingApi;
import static org.openrewrite.java.Assertions.java;
import static org.openrewrite.java.Assertions.mavenProject;
import static org.openrewrite.java.Assertions.srcMainJava;
import static org.openrewrite.maven.Assertions.pomXml;

class ReplaceDeprecatedMethodsTest implements RewriteTest {

    @Override
    public void defaults(RecipeSpec spec) {
        spec
          .parser(JavaParser.fromJavaVersion().classpath("commons-compress"))
          .recipeFromResources("org.openrewrite.apache.commons.compress.ReplaceDeprecatedMethods");
    }

    @DocumentExample
    @Test
    void fileNameMethods() {
        rewriteRun(
          mavenProject("app",
            pomXml(
              """
                <project>
                    <groupId>com.example</groupId>
                    <artifactId>app</artifactId>
                    <version>1</version>
                    <dependencies>
                        <dependency>
                            <groupId>org.apache.commons</groupId>
                            <artifactId>commons-compress</artifactId>
                            <version>1.28.0</version>
                        </dependency>
                    </dependencies>
                </project>
                """
            ),
            java(
              """
                import org.apache.commons.compress.compressors.bzip2.BZip2Utils;
                import org.apache.commons.compress.compressors.gzip.GzipParameters;
                import org.apache.commons.compress.compressors.gzip.GzipUtils;
                import org.apache.commons.compress.compressors.lzma.LZMAUtils;
                import org.apache.commons.compress.compressors.xz.XZUtils;

                class Test {
                    void test(GzipParameters parameters, String name) {
                        parameters.setFilename(name);
                        String a = parameters.getFilename();
                        String b = GzipUtils.getCompressedFilename(name);
                        String c = BZip2Utils.getUncompressedFilename(name);
                        boolean d = XZUtils.isCompressedFilename(name);
                        boolean e = LZMAUtils.isCompressedFilename(name);
                    }
                }
                """,
              """
                import org.apache.commons.compress.compressors.bzip2.BZip2Utils;
                import org.apache.commons.compress.compressors.gzip.GzipParameters;
                import org.apache.commons.compress.compressors.gzip.GzipUtils;
                import org.apache.commons.compress.compressors.lzma.LZMAUtils;
                import org.apache.commons.compress.compressors.xz.XZUtils;

                class Test {
                    void test(GzipParameters parameters, String name) {
                        parameters.setFileName(name);
                        String a = parameters.getFileName();
                        String b = GzipUtils.getCompressedFileName(name);
                        String c = BZip2Utils.getUncompressedFileName(name);
                        boolean d = XZUtils.isCompressedFileName(name);
                        boolean e = LZMAUtils.isCompressedFileName(name);
                    }
                }
                """
            )
          )
        );
    }

    @Test
    void overriddenFileNameMethod() {
        rewriteRun(
          mavenProject("app",
            pomXml(
              """
                <project>
                    <groupId>com.example</groupId>
                    <artifactId>app</artifactId>
                    <version>1</version>
                    <dependencies>
                        <dependency>
                            <groupId>org.apache.commons</groupId>
                            <artifactId>commons-compress</artifactId>
                            <version>1.25.0</version>
                        </dependency>
                    </dependencies>
                </project>
                """
            ),
            java(
              """
                import org.apache.commons.compress.compressors.gzip.GzipParameters;

                class PrefixedParameters extends GzipParameters {
                    @Override
                    public String getFilename() {
                        return "prefix-" + super.getFilename();
                    }

                    static String nameOf(GzipParameters parameters, PrefixedParameters prefixed) {
                        return parameters.getFilename() + prefixed.getFilename();
                    }
                }
                """,
              """
                import org.apache.commons.compress.compressors.gzip.GzipParameters;

                class PrefixedParameters extends GzipParameters {
                    @Override
                    public String getFileName() {
                        return "prefix-" + super.getFileName();
                    }

                    static String nameOf(GzipParameters parameters, PrefixedParameters prefixed) {
                        return parameters.getFileName() + prefixed.getFileName();
                    }
                }
                """
            )
          )
        );
    }

    @Test
    void charsets() {
        rewriteRun(
          java(
            """
              import org.apache.commons.compress.utils.CharsetNames;
              import org.apache.commons.compress.utils.Charsets;

              import java.nio.charset.Charset;

              class Test {
                  Charset charset = Charsets.UTF_8;
                  String name = CharsetNames.ISO_8859_1;
              }
              """,
            """
              import java.nio.charset.Charset;
              import java.nio.charset.StandardCharsets;

              class Test {
                  Charset charset = StandardCharsets.UTF_8;
                  String name = StandardCharsets.ISO_8859_1.name();
              }
              """
          )
        );
    }

    @Test
    void utilityMethodsToJdk() {
        rewriteRun(
          java(
            """
              import org.apache.commons.compress.archivers.zip.ZipUtil;
              import org.apache.commons.compress.utils.ArchiveUtils;

              class Test {
                  boolean same(byte[] a, byte[] b) {
                      return ArchiveUtils.isEqual(a, b);
                  }

                  int unsigned(byte b) {
                      return ZipUtil.signedByteToUnsignedInt(b);
                  }
              }
              """,
            """
              import java.util.Arrays;

              class Test {
                  boolean same(byte[] a, byte[] b) {
                      return Arrays.equals(a, b);
                  }

                  int unsigned(byte b) {
                      return Byte.toUnsignedInt(b);
                  }
              }
              """
          )
        );
    }

    @Nested
    class NoChange {
        @Test
        void fileNameMethodsBefore125() {
            rewriteRun(
              mavenProject("app",
                pomXml(
                  """
                    <project>
                        <groupId>com.example</groupId>
                        <artifactId>app</artifactId>
                        <version>1</version>
                        <dependencies>
                            <dependency>
                                <groupId>org.apache.commons</groupId>
                                <artifactId>commons-compress</artifactId>
                                <version>1.24.0</version>
                            </dependency>
                        </dependencies>
                    </project>
                    """
                ),
                java(
                  """
                    import org.apache.commons.compress.compressors.gzip.GzipUtils;

                    class Test {
                        String compressed(String name) {
                            return GzipUtils.getCompressedFilename(name);
                        }
                    }
                    """
                )
              )
            );
        }

        @Test
        void fileNameMethodsWhereOnlyTestsUse125() {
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
                        implementation 'org.apache.commons:commons-compress:1.21'
                        testImplementation 'org.apache.commons:commons-compress:1.28.0'
                    }
                    """
                ),
                srcMainJava(
                  java(
                    """
                      import org.apache.commons.compress.compressors.gzip.GzipUtils;

                      class Test {
                          String compressed(String name) {
                              return GzipUtils.getCompressedFilename(name);
                          }
                      }
                      """
                  )
                )
              )
            );
        }

        @Test
        void archiveUtilsIsEqualWithRange() {
            rewriteRun(
              java(
                """
                  import org.apache.commons.compress.utils.ArchiveUtils;

                  class Test {
                      boolean same(byte[] a, byte[] b) {
                          return ArchiveUtils.isEqual(a, 0, a.length, b, 0, b.length);
                      }
                  }
                  """
              )
            );
        }
    }
}
