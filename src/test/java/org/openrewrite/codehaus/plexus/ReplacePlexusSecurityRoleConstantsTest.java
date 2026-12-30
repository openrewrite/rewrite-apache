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
import org.openrewrite.test.RecipeSpec;
import org.openrewrite.test.RewriteTest;

import static org.openrewrite.java.Assertions.java;

class ReplacePlexusSecurityRoleConstantsTest implements RewriteTest {

    @Override
    public void defaults(RecipeSpec spec) {
        spec
          .parser(JavaParser.fromJavaVersion().dependsOn(MigrateToCodehausPlexusCipherTest.SONATYPE_1_X))
          .afterParser(JavaParser.fromJavaVersion().dependsOn(PlexusSecurityStubs.CODEHAUS_2_0))
          .recipe(new ReplacePlexusSecurityRoleConstants());
    }

    @DocumentExample
    @Test
    void qualifiedConstants() {
        rewriteRun(
          java(
            """
              import java.util.Map;

              import org.sonatype.plexus.components.cipher.PlexusCipher;
              import org.sonatype.plexus.components.sec.dispatcher.PasswordDecryptor;
              import org.sonatype.plexus.components.sec.dispatcher.SecDispatcher;

              class Lookup {
                  Object cipher(Map<String, Object> container) {
                      return container.get(PlexusCipher.ROLE);
                  }

                  Object decryptor(Map<String, Object> container) {
                      return container.get(PasswordDecryptor.ROLE);
                  }

                  Object dispatcher(Map<String, Object> container) {
                      return container.get(SecDispatcher.ROLE);
                  }
              }
              """,
            """
              import java.util.Map;

              import org.sonatype.plexus.components.cipher.PlexusCipher;
              import org.sonatype.plexus.components.sec.dispatcher.PasswordDecryptor;
              import org.sonatype.plexus.components.sec.dispatcher.SecDispatcher;

              class Lookup {
                  Object cipher(Map<String, Object> container) {
                      return container.get(PlexusCipher.class.getName());
                  }

                  Object decryptor(Map<String, Object> container) {
                      return container.get(PasswordDecryptor.class.getName());
                  }

                  Object dispatcher(Map<String, Object> container) {
                      return container.get(SecDispatcher.class.getName());
                  }
              }
              """
          )
        );
    }

    @Test
    void staticallyImportedConstant() {
        rewriteRun(
          java(
            """
              import java.util.Map;

              import static org.sonatype.plexus.components.cipher.PlexusCipher.ROLE;

              class Lookup {
                  Object cipher(Map<String, Object> container) {
                      return container.get(ROLE);
                  }
              }
              """,
            """
              import org.sonatype.plexus.components.cipher.PlexusCipher;

              import java.util.Map;

              class Lookup {
                  Object cipher(Map<String, Object> container) {
                      return container.get(PlexusCipher.class.getName());
                  }
              }
              """
          )
        );
    }

    @Test
    void constantInheritedByImplementation() {
        rewriteRun(
          java(
            """
              import org.sonatype.plexus.components.sec.dispatcher.SecDispatcher;

              class PlainTextDispatcher implements SecDispatcher {
                  public String decrypt(String str) {
                      return str;
                  }

                  String role() {
                      return ROLE;
                  }
              }
              """,
            """
              import org.sonatype.plexus.components.sec.dispatcher.SecDispatcher;

              class PlainTextDispatcher implements SecDispatcher {
                  public String decrypt(String str) {
                      return str;
                  }

                  String role() {
                      return SecDispatcher.class.getName();
                  }
              }
              """
          )
        );
    }

    @Nested
    class NoChange {

        @Test
        void implementationDeclaresItsOwnRole() {
            rewriteRun(
              java(
                """
                  import org.sonatype.plexus.components.sec.dispatcher.SecDispatcher;

                  class PlainTextDispatcher implements SecDispatcher {
                      static final String ROLE = "plain-text";

                      public String decrypt(String str) {
                          return str;
                      }

                      String role() {
                          return ROLE;
                      }
                  }
                  """
              )
            );
        }
    }
}
