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
package org.openrewrite.codehaus.plexus;

import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.openrewrite.DocumentExample;
import org.openrewrite.java.JavaParser;
import org.openrewrite.kotlin.KotlinParser;
import org.openrewrite.test.RecipeSpec;
import org.openrewrite.test.RewriteTest;

import static org.openrewrite.java.Assertions.java;
import static org.openrewrite.kotlin.Assertions.kotlin;

class RemovePlexusCipherExceptionCatchTest implements RewriteTest {

    @Override
    public void defaults(RecipeSpec spec) {
        spec
          .parser(JavaParser.fromJavaVersion().dependsOn(MigrateToCodehausPlexusCipherTest.SONATYPE_1_X))
          .recipe(new RemovePlexusCipherExceptionCatch());
    }

    @DocumentExample
    @Test
    void unwrapTry() {
        rewriteRun(
          java(
            """
              import org.sonatype.plexus.components.cipher.DefaultPlexusCipher;
              import org.sonatype.plexus.components.cipher.PlexusCipher;
              import org.sonatype.plexus.components.cipher.PlexusCipherException;

              class Encryptor {
                  private final PlexusCipher cipher;

                  Encryptor() throws Exception {
                      try {
                          // the cipher Maven uses
                          cipher = new DefaultPlexusCipher();
                      } catch (PlexusCipherException e) {
                          throw new IllegalStateException(e);
                      }
                  }
              }
              """,
            """
              import org.sonatype.plexus.components.cipher.DefaultPlexusCipher;
              import org.sonatype.plexus.components.cipher.PlexusCipher;

              class Encryptor {
                  private final PlexusCipher cipher;

                  Encryptor() throws Exception {
                      // the cipher Maven uses
                      cipher = new DefaultPlexusCipher();
                  }
              }
              """
          )
        );
    }

    @Test
    void removeAlternativeOfMultiCatch() {
        rewriteRun(
          java(
            """
              import java.io.IOException;
              import java.nio.file.Files;
              import java.nio.file.Path;

              import org.sonatype.plexus.components.cipher.DefaultPlexusCipher;
              import org.sonatype.plexus.components.cipher.PlexusCipherException;

              class Settings {
                  boolean encrypted(Path file) throws Exception {
                      try {
                          return new DefaultPlexusCipher().isEncryptedString(Files.readString(file));
                      } catch (PlexusCipherException | IOException e) {
                          return false;
                      }
                  }
              }
              """,
            """
              import java.io.IOException;
              import java.nio.file.Files;
              import java.nio.file.Path;

              import org.sonatype.plexus.components.cipher.DefaultPlexusCipher;

              class Settings {
                  boolean encrypted(Path file) throws Exception {
                      try {
                          return new DefaultPlexusCipher().isEncryptedString(Files.readString(file));
                      } catch (IOException e) {
                          return false;
                      }
                  }
              }
              """
          )
        );
    }

    @Test
    void keepTryWithFinally() {
        rewriteRun(
          java(
            """
              import org.sonatype.plexus.components.cipher.DefaultPlexusCipher;
              import org.sonatype.plexus.components.cipher.PlexusCipher;
              import org.sonatype.plexus.components.cipher.PlexusCipherException;

              class Holder {
                  PlexusCipher cipher;

                  void init() throws Exception {
                      try {
                          cipher = new DefaultPlexusCipher();
                      } catch (PlexusCipherException e) {
                          throw new RuntimeException(e);
                      } finally {
                          System.out.println("initialized");
                      }
                  }
              }
              """,
            """
              import org.sonatype.plexus.components.cipher.DefaultPlexusCipher;
              import org.sonatype.plexus.components.cipher.PlexusCipher;

              class Holder {
                  PlexusCipher cipher;

                  void init() throws Exception {
                      try {
                          cipher = new DefaultPlexusCipher();
                      } finally {
                          System.out.println("initialized");
                      }
                  }
              }
              """
          )
        );
    }

    @Test
    void keepVariablesInBlockWhenNameIsDeclaredAgainLater() {
        rewriteRun(
          java(
            """
              import org.sonatype.plexus.components.cipher.DefaultPlexusCipher;
              import org.sonatype.plexus.components.cipher.PBECipher;
              import org.sonatype.plexus.components.cipher.PlexusCipherException;

              class Ciphers {
                  void create() throws Exception {
                      try {
                          Object cipher = new DefaultPlexusCipher();
                          System.out.println(cipher);
                      } catch (PlexusCipherException e) {
                          throw new IllegalStateException(e);
                      }
                      try {
                          Object cipher = new PBECipher();
                          System.out.println(cipher);
                      } catch (PlexusCipherException e) {
                          throw new IllegalStateException(e);
                      }
                  }
              }
              """,
            """
              import org.sonatype.plexus.components.cipher.DefaultPlexusCipher;
              import org.sonatype.plexus.components.cipher.PBECipher;

              class Ciphers {
                  void create() throws Exception {
                      {
                          Object cipher = new DefaultPlexusCipher();
                          System.out.println(cipher);
                      }
                      Object cipher = new PBECipher();
                      System.out.println(cipher);
                  }
              }
              """
          )
        );
    }

    @Test
    void keepTryWithResourceThatThrowsAnotherException() {
        rewriteRun(
          java(
            """
              import java.io.BufferedReader;

              import org.sonatype.plexus.components.cipher.DefaultPlexusCipher;
              import org.sonatype.plexus.components.cipher.PlexusCipherException;

              class Settings {
                  boolean encrypted(BufferedReader reader) throws Exception {
                      try (reader) {
                          return new DefaultPlexusCipher().isEncryptedString(reader.readLine());
                      } catch (PlexusCipherException e) {
                          throw new IllegalStateException(e);
                      }
                  }
              }
              """,
            """
              import java.io.BufferedReader;

              import org.sonatype.plexus.components.cipher.DefaultPlexusCipher;

              class Settings {
                  boolean encrypted(BufferedReader reader) throws Exception {
                      try (reader) {
                          return new DefaultPlexusCipher().isEncryptedString(reader.readLine());
                      }
                  }
              }
              """
          )
        );
    }

    @Nested
    class NoChange {

        @Test
        void methodInTryStillThrows() {
            rewriteRun(
              java(
                """
                  import org.sonatype.plexus.components.cipher.DefaultPlexusCipher;
                  import org.sonatype.plexus.components.cipher.PlexusCipherException;

                  class Decryptor {
                      String decrypt(String value, String master) {
                          try {
                              return new DefaultPlexusCipher().decryptDecorated(value, master);
                          } catch (PlexusCipherException e) {
                              throw new IllegalStateException(e);
                          }
                      }
                  }
                  """
              )
            );
        }

        @Test
        void closingResourceMayThrow() {
            rewriteRun(
              java(
                """
                  import org.sonatype.plexus.components.cipher.DefaultPlexusCipher;
                  import org.sonatype.plexus.components.cipher.PlexusCipherException;

                  class Holder {
                      void init(AutoCloseable resource) throws Exception {
                          try (resource) {
                              new DefaultPlexusCipher();
                          } catch (PlexusCipherException e) {
                              throw new IllegalStateException(e);
                          }
                      }
                  }
                  """
              )
            );
        }

        @Test
        void kotlinHasNoCheckedExceptions() {
            rewriteRun(
              spec -> spec.parser(KotlinParser.builder().dependsOn(
                """
                  package org.sonatype.plexus.components.cipher
                  class PlexusCipherException : Exception()
                  """,
                """
                  package org.sonatype.plexus.components.cipher
                  class DefaultPlexusCipher @Throws(PlexusCipherException::class) constructor()
                  """
              )),
              //language=kotlin
              kotlin(
                """
                  import org.sonatype.plexus.components.cipher.DefaultPlexusCipher
                  import org.sonatype.plexus.components.cipher.PlexusCipherException

                  fun cipher(): DefaultPlexusCipher {
                      try {
                          return DefaultPlexusCipher()
                      } catch (e: PlexusCipherException) {
                          throw IllegalStateException(e)
                      }
                  }
                  """
              )
            );
        }

        @Test
        void closingNestedResourceMayThrow() {
            rewriteRun(
              java(
                """
                  import org.sonatype.plexus.components.cipher.DefaultPlexusCipher;
                  import org.sonatype.plexus.components.cipher.PlexusCipherException;

                  class Holder {
                      void init(AutoCloseable resource) throws Exception {
                          try {
                              try (resource) {
                                  new DefaultPlexusCipher();
                              }
                          } catch (PlexusCipherException e) {
                              throw new IllegalStateException(e);
                          }
                      }
                  }
                  """
              )
            );
        }
    }
}
