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

class MigrateDefaultSecDispatcherConstructorTest implements RewriteTest {

    @Override
    public void defaults(RecipeSpec spec) {
        spec
          .parser(JavaParser.fromJavaVersion().dependsOn(MigrateToCodehausPlexusCipherTest.SONATYPE_1_X))
          .afterParser(JavaParser.fromJavaVersion().dependsOn(PlexusSecurityStubs.CODEHAUS_2_0))
          .recipe(new MigrateDefaultSecDispatcherConstructor());
    }

    @DocumentExample
    @Test
    void passNewCipher() {
        rewriteRun(
          java(
            """
              import org.sonatype.plexus.components.sec.dispatcher.DefaultSecDispatcher;

              class Settings {
                  DefaultSecDispatcher dispatcher(String securitySettings) {
                      DefaultSecDispatcher dispatcher = new DefaultSecDispatcher();
                      dispatcher.setConfigurationFile(securitySettings);
                      return dispatcher;
                  }
              }
              """,
            """
              import org.sonatype.plexus.components.cipher.DefaultPlexusCipher;
              import org.sonatype.plexus.components.sec.dispatcher.DefaultSecDispatcher;

              class Settings {
                  DefaultSecDispatcher dispatcher(String securitySettings) {
                      DefaultSecDispatcher dispatcher = new DefaultSecDispatcher(new DefaultPlexusCipher());
                      dispatcher.setConfigurationFile(securitySettings);
                      return dispatcher;
                  }
              }
              """
          )
        );
    }

    @Test
    void anonymousSubclassPassesCipherItAssigned() {
        rewriteRun(
          java(
            """
              import org.sonatype.plexus.components.cipher.PlexusCipher;
              import org.sonatype.plexus.components.sec.dispatcher.DefaultSecDispatcher;
              import org.sonatype.plexus.components.sec.dispatcher.SecDispatcher;

              class Settings {
                  static PlexusCipher cipher;

                  SecDispatcher dispatcher = new DefaultSecDispatcher() {
                      {
                          _configurationFile = "~/.m2/settings-security.xml";
                          _cipher = cipher;
                      }
                  };
              }
              """,
            """
              import org.sonatype.plexus.components.cipher.PlexusCipher;
              import org.sonatype.plexus.components.sec.dispatcher.DefaultSecDispatcher;
              import org.sonatype.plexus.components.sec.dispatcher.SecDispatcher;

              class Settings {
                  static PlexusCipher cipher;

                  SecDispatcher dispatcher = new DefaultSecDispatcher(cipher) {
                      {
                          _configurationFile = "~/.m2/settings-security.xml";
                      }
                  };
              }
              """
          )
        );
    }

    @Test
    void dropAnonymousSubclassThatOnlyAssignedCipher() {
        rewriteRun(
          java(
            """
              import org.sonatype.plexus.components.cipher.PlexusCipher;
              import org.sonatype.plexus.components.sec.dispatcher.DefaultSecDispatcher;
              import org.sonatype.plexus.components.sec.dispatcher.SecDispatcher;

              class Settings {
                  static PlexusCipher cipher;

                  SecDispatcher dispatcher = new DefaultSecDispatcher() {
                      {
                          _cipher = cipher;
                      }
                  };
              }
              """,
            """
              import org.sonatype.plexus.components.cipher.PlexusCipher;
              import org.sonatype.plexus.components.sec.dispatcher.DefaultSecDispatcher;
              import org.sonatype.plexus.components.sec.dispatcher.SecDispatcher;

              class Settings {
                  static PlexusCipher cipher;

                  SecDispatcher dispatcher = new DefaultSecDispatcher(cipher);
              }
              """
          )
        );
    }

    @Test
    void subclassConstructorPassesParameterItAssignedInTry() {
        rewriteRun(
          java(
            """
              import org.sonatype.plexus.components.cipher.PlexusCipher;
              import org.sonatype.plexus.components.cipher.PlexusCipherException;
              import org.sonatype.plexus.components.sec.dispatcher.DefaultSecDispatcher;

              class FileSecDispatcher extends DefaultSecDispatcher {
                  FileSecDispatcher(PlexusCipher cipher, String encryptedFile, String master) {
                      super();
                      try {
                          _cipher = cipher;
                          _configurationFile = cipher.decrypt(encryptedFile, master);
                      } catch (PlexusCipherException e) {
                          throw new IllegalStateException(e);
                      }
                  }
              }
              """,
            """
              import org.sonatype.plexus.components.cipher.PlexusCipher;
              import org.sonatype.plexus.components.cipher.PlexusCipherException;
              import org.sonatype.plexus.components.sec.dispatcher.DefaultSecDispatcher;

              class FileSecDispatcher extends DefaultSecDispatcher {
                  FileSecDispatcher(PlexusCipher cipher, String encryptedFile, String master) {
                      super(cipher);
                      try {
                          _configurationFile = cipher.decrypt(encryptedFile, master);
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
    void subclassConstructorWithoutCipherPassesNewOne() {
        rewriteRun(
          java(
            """
              import org.sonatype.plexus.components.sec.dispatcher.DefaultSecDispatcher;

              class FileSecDispatcher extends DefaultSecDispatcher {
                  FileSecDispatcher(String file) {
                      _configurationFile = file;
                  }
              }
              """,
            """
              import org.sonatype.plexus.components.cipher.DefaultPlexusCipher;
              import org.sonatype.plexus.components.sec.dispatcher.DefaultSecDispatcher;

              class FileSecDispatcher extends DefaultSecDispatcher {
                  FileSecDispatcher(String file) {
                      super(new DefaultPlexusCipher());
                      _configurationFile = file;
                  }
              }
              """
          )
        );
    }

    @Test
    void subclassConstructorPassesParameterItAssigned() {
        rewriteRun(
          java(
            """
              import org.sonatype.plexus.components.cipher.PlexusCipher;
              import org.sonatype.plexus.components.sec.dispatcher.DefaultSecDispatcher;

              class FileSecDispatcher extends DefaultSecDispatcher {
                  FileSecDispatcher(PlexusCipher cipher, String file) {
                      super();
                      _cipher = cipher;
                      _configurationFile = file;
                  }
              }
              """,
            """
              import org.sonatype.plexus.components.cipher.PlexusCipher;
              import org.sonatype.plexus.components.sec.dispatcher.DefaultSecDispatcher;

              class FileSecDispatcher extends DefaultSecDispatcher {
                  FileSecDispatcher(PlexusCipher cipher, String file) {
                      super(cipher);
                      _configurationFile = file;
                  }
              }
              """
          )
        );
    }

    @Test
    void subclassConstructorPassesCipherAssignedInInitializer() {
        rewriteRun(
          java(
            """
              import org.sonatype.plexus.components.cipher.PlexusCipher;
              import org.sonatype.plexus.components.sec.dispatcher.DefaultSecDispatcher;

              class FileSecDispatcher extends DefaultSecDispatcher {
                  static PlexusCipher cipher;

                  {
                      _cipher = cipher;
                  }

                  FileSecDispatcher(String file) {
                      _configurationFile = file;
                  }
              }
              """,
            """
              import org.sonatype.plexus.components.cipher.PlexusCipher;
              import org.sonatype.plexus.components.sec.dispatcher.DefaultSecDispatcher;

              class FileSecDispatcher extends DefaultSecDispatcher {
                  static PlexusCipher cipher;

                  FileSecDispatcher(String file) {
                      super(cipher);
                      _configurationFile = file;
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
              import org.sonatype.plexus.components.sec.dispatcher.DefaultSecDispatcher;

              public class XmlSecDispatcher extends DefaultSecDispatcher {
                  static final String EXTENSION = ".xml";

                  @Override
                  public void setConfigurationFile(String file) {
                      super.setConfigurationFile(file + EXTENSION);
                  }
              }
              """,
            """
              import org.sonatype.plexus.components.cipher.DefaultPlexusCipher;
              import org.sonatype.plexus.components.sec.dispatcher.DefaultSecDispatcher;

              public class XmlSecDispatcher extends DefaultSecDispatcher {
                  static final String EXTENSION = ".xml";

                  public XmlSecDispatcher() {
                      super(new DefaultPlexusCipher());
                  }

                  @Override
                  public void setConfigurationFile(String file) {
                      super.setConfigurationFile(file + EXTENSION);
                  }
              }
              """
          )
        );
    }

    @Nested
    class NoChange {

        @Test
        void subclassThatAssignsDecryptors() {
            rewriteRun(
              java(
                """
                  import java.util.HashMap;

                  import org.sonatype.plexus.components.cipher.PlexusCipher;
                  import org.sonatype.plexus.components.sec.dispatcher.DefaultSecDispatcher;

                  class CustomSecDispatcher extends DefaultSecDispatcher {
                      CustomSecDispatcher(PlexusCipher cipher) {
                          _cipher = cipher;
                          _decryptors = new HashMap();
                      }
                  }
                  """
              )
            );
        }

        @Test
        void cipherThatNeedsTheInstance() {
            rewriteRun(
              java(
                """
                  import org.sonatype.plexus.components.cipher.PlexusCipher;
                  import org.sonatype.plexus.components.sec.dispatcher.DefaultSecDispatcher;

                  abstract class CustomSecDispatcher extends DefaultSecDispatcher {
                      CustomSecDispatcher() {
                          _cipher = createCipher();
                      }

                      abstract PlexusCipher createCipher();
                  }
                  """
              )
            );
        }

        @Test
        void cipherAlreadyPassed() {
            rewriteRun(
              spec -> spec.parser(JavaParser.fromJavaVersion().dependsOn(PlexusSecurityStubs.CODEHAUS_2_0)),
              java(
                """
                  import org.sonatype.plexus.components.cipher.DefaultPlexusCipher;
                  import org.sonatype.plexus.components.cipher.PlexusCipher;
                  import org.sonatype.plexus.components.sec.dispatcher.DefaultSecDispatcher;

                  class CustomSecDispatcher extends DefaultSecDispatcher {
                      DefaultSecDispatcher fallback = new DefaultSecDispatcher(new DefaultPlexusCipher());

                      CustomSecDispatcher(PlexusCipher cipher) {
                          super(cipher);
                      }
                  }
                  """
              )
            );
        }

        @Test
        void initializerCipherThatNeedsTheInstance() {
            rewriteRun(
              java(
                """
                  import org.sonatype.plexus.components.cipher.PlexusCipher;
                  import org.sonatype.plexus.components.sec.dispatcher.DefaultSecDispatcher;

                  abstract class CustomSecDispatcher extends DefaultSecDispatcher {
                      {
                          _cipher = createCipher();
                      }

                      CustomSecDispatcher(String file) {
                          _configurationFile = file;
                      }

                      abstract PlexusCipher createCipher();
                  }
                  """
              )
            );
        }

        @Test
        void initializerCipherThatConstructorParameterHides() {
            rewriteRun(
              java(
                """
                  import org.sonatype.plexus.components.cipher.PlexusCipher;
                  import org.sonatype.plexus.components.sec.dispatcher.DefaultSecDispatcher;

                  class CustomSecDispatcher extends DefaultSecDispatcher {
                      static PlexusCipher cipher;

                      {
                          _cipher = cipher;
                      }

                      CustomSecDispatcher(String cipher) {
                          _configurationFile = cipher;
                      }
                  }
                  """
              )
            );
        }

        @Test
        void methodAssignsCipher() {
            rewriteRun(
              java(
                """
                  import org.sonatype.plexus.components.cipher.PlexusCipher;
                  import org.sonatype.plexus.components.sec.dispatcher.DefaultSecDispatcher;

                  class CustomSecDispatcher extends DefaultSecDispatcher {
                      void setCipher(PlexusCipher cipher) {
                          _cipher = cipher;
                      }
                  }
                  """
              )
            );
        }
    }
}
