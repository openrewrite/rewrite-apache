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

class MigrateSecDispatcherExceptionConstructorTest implements RewriteTest {

    @Override
    public void defaults(RecipeSpec spec) {
        spec
          .parser(JavaParser.fromJavaVersion().dependsOn(MigrateToCodehausPlexusCipherTest.SONATYPE_1_X))
          .afterParser(JavaParser.fromJavaVersion().dependsOn(PlexusSecurityStubs.CODEHAUS_2_0))
          .recipe(new MigrateSecDispatcherExceptionConstructor());
    }

    @DocumentExample
    @Test
    void passNullMessage() {
        rewriteRun(
          java(
            """
              import org.sonatype.plexus.components.sec.dispatcher.SecDispatcher;
              import org.sonatype.plexus.components.sec.dispatcher.SecDispatcherException;

              class FailingDispatcher implements SecDispatcher {
                  public String decrypt(String str) throws SecDispatcherException {
                      throw new SecDispatcherException();
                  }
              }
              """,
            """
              import org.sonatype.plexus.components.sec.dispatcher.SecDispatcher;
              import org.sonatype.plexus.components.sec.dispatcher.SecDispatcherException;

              class FailingDispatcher implements SecDispatcher {
                  public String decrypt(String str) throws SecDispatcherException {
                      throw new SecDispatcherException((String) null);
                  }
              }
              """
          )
        );
    }

    @Test
    void anonymousSubclass() {
        rewriteRun(
          java(
            """
              import org.sonatype.plexus.components.sec.dispatcher.SecDispatcherException;

              class Failures {
                  SecDispatcherException locked = new SecDispatcherException() {
                      @Override
                      public String getMessage() {
                          return "Locked";
                      }
                  };
              }
              """,
            """
              import org.sonatype.plexus.components.sec.dispatcher.SecDispatcherException;

              class Failures {
                  SecDispatcherException locked = new SecDispatcherException((String) null) {
                      @Override
                      public String getMessage() {
                          return "Locked";
                      }
                  };
              }
              """
          )
        );
    }

    @Test
    void subclassConstructors() {
        rewriteRun(
          java(
            """
              import org.sonatype.plexus.components.sec.dispatcher.SecDispatcherException;

              class LockedException extends SecDispatcherException {
                  String user;

                  LockedException() {
                      // no user known
                      super();
                  }

                  LockedException(String user) {
                      this.user = user;
                  }
              }
              """,
            """
              import org.sonatype.plexus.components.sec.dispatcher.SecDispatcherException;

              class LockedException extends SecDispatcherException {
                  String user;

                  LockedException() {
                      // no user known
                      super((String) null);
                  }

                  LockedException(String user) {
                      super((String) null);
                      this.user = user;
                  }
              }
              """
          )
        );
    }

    @Test
    void subclassWithoutConstructorGetsOne() {
        rewriteRun(
          java(
            """
              import org.sonatype.plexus.components.sec.dispatcher.SecDispatcherException;

              class LockedException extends SecDispatcherException {}
              """,
            """
              import org.sonatype.plexus.components.sec.dispatcher.SecDispatcherException;

              class LockedException extends SecDispatcherException {
                  LockedException() {
                      super((String) null);
                  }
              }
              """
          )
        );
    }

    @Nested
    class NoChange {

        @Test
        void messageOrCauseAlreadyPassed() {
            rewriteRun(
              java(
                """
                  import org.sonatype.plexus.components.sec.dispatcher.SecDispatcherException;

                  class Failures {
                      SecDispatcherException message = new SecDispatcherException("No master password");
                      SecDispatcherException cause = new SecDispatcherException(new IllegalStateException());
                  }
                  """
              )
            );
        }

        @Test
        void subclassPassesMessage() {
            rewriteRun(
              java(
                """
                  import org.sonatype.plexus.components.sec.dispatcher.SecDispatcherException;

                  class LockedException extends SecDispatcherException {
                      LockedException() {
                          this("Locked");
                      }

                      LockedException(String message) {
                          super(message);
                      }
                  }
                  """
              )
            );
        }
    }
}
