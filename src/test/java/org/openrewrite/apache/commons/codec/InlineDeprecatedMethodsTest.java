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
package org.openrewrite.apache.commons.codec;

import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.openrewrite.DocumentExample;
import org.openrewrite.java.JavaParser;
import org.openrewrite.test.RecipeSpec;
import org.openrewrite.test.RewriteTest;
import org.openrewrite.test.SourceSpecs;

import static org.openrewrite.java.Assertions.*;
import static org.openrewrite.maven.Assertions.pomXml;

class InlineDeprecatedMethodsTest implements RewriteTest {

    @Override
    public void defaults(RecipeSpec spec) {
        spec
          .parser(JavaParser.fromJavaVersion().classpath("commons-codec"))
          .recipeFromResources("org.openrewrite.apache.commons.codec.InlineDeprecatedMethods");
    }

    private static SourceSpecs commonsCodec(String version, SourceSpecs... sources) {
        SourceSpecs[] all = new SourceSpecs[sources.length + 1];
        all[0] = pomXml(
          """
            <project>
                <groupId>com.example</groupId>
                <artifactId>app</artifactId>
                <version>1</version>
                <dependencies>
                    <dependency>
                        <groupId>commons-codec</groupId>
                        <artifactId>commons-codec</artifactId>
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
    void digestUtilsAndBase64() {
        rewriteRun(
          commonsCodec("1.15",
            java(
              """
                import org.apache.commons.codec.binary.Base64;
                import org.apache.commons.codec.digest.DigestUtils;

                import java.io.IOException;
                import java.io.InputStream;
                import java.security.MessageDigest;

                class Test {
                    MessageDigest digest = DigestUtils.getShaDigest();

                    void test(String s, byte[] bytes, InputStream in) throws IOException {
                        byte[] a = DigestUtils.sha(s);
                        byte[] b = DigestUtils.sha(bytes);
                        byte[] c = DigestUtils.sha(in);
                        String d = DigestUtils.shaHex(s);
                        String e = DigestUtils.shaHex(bytes);
                        String f = DigestUtils.shaHex(in);
                        boolean g = Base64.isArrayByteBase64(bytes);
                    }
                }
                """,
              """
                import org.apache.commons.codec.binary.Base64;
                import org.apache.commons.codec.digest.DigestUtils;

                import java.io.IOException;
                import java.io.InputStream;
                import java.security.MessageDigest;

                class Test {
                    MessageDigest digest = DigestUtils.getSha1Digest();

                    void test(String s, byte[] bytes, InputStream in) throws IOException {
                        byte[] a = DigestUtils.sha1(s);
                        byte[] b = DigestUtils.sha1(bytes);
                        byte[] c = DigestUtils.sha1(in);
                        String d = DigestUtils.sha1Hex(s);
                        String e = DigestUtils.sha1Hex(bytes);
                        String f = DigestUtils.sha1Hex(in);
                        boolean g = Base64.isBase64(bytes);
                    }
                }
                """
            )
          )
        );
    }

    @Test
    void hmacUtils() {
        rewriteRun(
          commonsCodec("1.11",
            java(
              """
                import org.apache.commons.codec.digest.HmacUtils;

                import java.io.IOException;
                import java.io.InputStream;

                class Test {
                    void test(byte[] key, String text, InputStream in) throws IOException {
                        HmacUtils.getHmacMd5(key);
                        HmacUtils.hmacMd5(key, key);
                        HmacUtils.hmacMd5Hex(key, key);
                        HmacUtils.hmacMd5(key, in);
                        HmacUtils.hmacMd5Hex(key, in);
                        HmacUtils.hmacMd5("key", text);
                        HmacUtils.hmacMd5Hex("key", text);
                        HmacUtils.getHmacSha1(key);
                        HmacUtils.hmacSha1(key, key);
                        HmacUtils.hmacSha1Hex(key, key);
                        HmacUtils.hmacSha1(key, in);
                        HmacUtils.hmacSha1Hex(key, in);
                        HmacUtils.hmacSha1("key", text);
                        HmacUtils.hmacSha1Hex("key", text);
                        HmacUtils.getHmacSha256(key);
                        HmacUtils.hmacSha256(key, key);
                        HmacUtils.hmacSha256Hex(key, key);
                        HmacUtils.hmacSha256(key, in);
                        HmacUtils.hmacSha256Hex(key, in);
                        HmacUtils.hmacSha256("key", text);
                        HmacUtils.hmacSha256Hex("key", text);
                        HmacUtils.getHmacSha384(key);
                        HmacUtils.hmacSha384(key, key);
                        HmacUtils.hmacSha384Hex(key, key);
                        HmacUtils.hmacSha384(key, in);
                        HmacUtils.hmacSha384Hex(key, in);
                        HmacUtils.hmacSha384("key", text);
                        HmacUtils.hmacSha384Hex("key", text);
                        HmacUtils.getHmacSha512(key);
                        HmacUtils.hmacSha512(key, key);
                        HmacUtils.hmacSha512Hex(key, key);
                        HmacUtils.hmacSha512(key, in);
                        HmacUtils.hmacSha512Hex(key, in);
                        HmacUtils.hmacSha512("key", text);
                        HmacUtils.hmacSha512Hex("key", text);
                    }
                }
                """,
              """
                import org.apache.commons.codec.digest.HmacAlgorithms;
                import org.apache.commons.codec.digest.HmacUtils;

                import java.io.IOException;
                import java.io.InputStream;

                class Test {
                    void test(byte[] key, String text, InputStream in) throws IOException {
                        HmacUtils.getInitializedMac(HmacAlgorithms.HMAC_MD5, key);
                        new HmacUtils(HmacAlgorithms.HMAC_MD5, key).hmac(key);
                        new HmacUtils(HmacAlgorithms.HMAC_MD5, key).hmacHex(key);
                        new HmacUtils(HmacAlgorithms.HMAC_MD5, key).hmac(in);
                        new HmacUtils(HmacAlgorithms.HMAC_MD5, key).hmacHex(in);
                        new HmacUtils(HmacAlgorithms.HMAC_MD5, "key").hmac(text);
                        new HmacUtils(HmacAlgorithms.HMAC_MD5, "key").hmacHex(text);
                        HmacUtils.getInitializedMac(HmacAlgorithms.HMAC_SHA_1, key);
                        new HmacUtils(HmacAlgorithms.HMAC_SHA_1, key).hmac(key);
                        new HmacUtils(HmacAlgorithms.HMAC_SHA_1, key).hmacHex(key);
                        new HmacUtils(HmacAlgorithms.HMAC_SHA_1, key).hmac(in);
                        new HmacUtils(HmacAlgorithms.HMAC_SHA_1, key).hmacHex(in);
                        new HmacUtils(HmacAlgorithms.HMAC_SHA_1, "key").hmac(text);
                        new HmacUtils(HmacAlgorithms.HMAC_SHA_1, "key").hmacHex(text);
                        HmacUtils.getInitializedMac(HmacAlgorithms.HMAC_SHA_256, key);
                        new HmacUtils(HmacAlgorithms.HMAC_SHA_256, key).hmac(key);
                        new HmacUtils(HmacAlgorithms.HMAC_SHA_256, key).hmacHex(key);
                        new HmacUtils(HmacAlgorithms.HMAC_SHA_256, key).hmac(in);
                        new HmacUtils(HmacAlgorithms.HMAC_SHA_256, key).hmacHex(in);
                        new HmacUtils(HmacAlgorithms.HMAC_SHA_256, "key").hmac(text);
                        new HmacUtils(HmacAlgorithms.HMAC_SHA_256, "key").hmacHex(text);
                        HmacUtils.getInitializedMac(HmacAlgorithms.HMAC_SHA_384, key);
                        new HmacUtils(HmacAlgorithms.HMAC_SHA_384, key).hmac(key);
                        new HmacUtils(HmacAlgorithms.HMAC_SHA_384, key).hmacHex(key);
                        new HmacUtils(HmacAlgorithms.HMAC_SHA_384, key).hmac(in);
                        new HmacUtils(HmacAlgorithms.HMAC_SHA_384, key).hmacHex(in);
                        new HmacUtils(HmacAlgorithms.HMAC_SHA_384, "key").hmac(text);
                        new HmacUtils(HmacAlgorithms.HMAC_SHA_384, "key").hmacHex(text);
                        HmacUtils.getInitializedMac(HmacAlgorithms.HMAC_SHA_512, key);
                        new HmacUtils(HmacAlgorithms.HMAC_SHA_512, key).hmac(key);
                        new HmacUtils(HmacAlgorithms.HMAC_SHA_512, key).hmacHex(key);
                        new HmacUtils(HmacAlgorithms.HMAC_SHA_512, key).hmac(in);
                        new HmacUtils(HmacAlgorithms.HMAC_SHA_512, key).hmacHex(in);
                        new HmacUtils(HmacAlgorithms.HMAC_SHA_512, "key").hmac(text);
                        new HmacUtils(HmacAlgorithms.HMAC_SHA_512, "key").hmacHex(text);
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
        void before17() {
            rewriteRun(
              commonsCodec("1.6",
                java(
                  """
                    import org.apache.commons.codec.digest.DigestUtils;

                    class Test {
                        String hash(String s) {
                            return DigestUtils.shaHex(s);
                        }
                    }
                    """
                )
              )
            );
        }

        @Test
        void hmacUtilsBefore111() {
            rewriteRun(
              commonsCodec("1.10",
                java(
                  """
                    import org.apache.commons.codec.digest.HmacUtils;

                    class Test {
                        String sign(String key, String text) {
                            return HmacUtils.hmacSha256Hex(key, text);
                        }
                    }
                    """
                )
              )
            );
        }
    }
}
