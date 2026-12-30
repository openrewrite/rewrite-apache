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
package org.openrewrite.apache.commons.configuration2;

import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.openrewrite.DocumentExample;
import org.openrewrite.InMemoryExecutionContext;
import org.openrewrite.java.JavaParser;
import org.openrewrite.kotlin.KotlinParser;
import org.openrewrite.test.RecipeSpec;
import org.openrewrite.test.RewriteTest;

import static org.openrewrite.java.Assertions.java;
import static org.openrewrite.kotlin.Assertions.kotlin;

class UseDefaultLookupsTest implements RewriteTest {

    @Override
    public void defaults(RecipeSpec spec) {
        spec
          .parser(JavaParser.fromJavaVersion().classpathFromResources(new InMemoryExecutionContext(), "commons-configuration2"))
          .parser(KotlinParser.builder().classpathFromResources(new InMemoryExecutionContext(), "commons-configuration2"))
          .recipe(new UseDefaultLookups());
    }

    @DocumentExample
    @Test
    void defaultLookups() {
        rewriteRun(
          java(
            """
              import org.apache.commons.configuration2.interpol.ConfigurationInterpolator;
              import org.apache.commons.configuration2.interpol.EnvironmentLookup;
              import org.apache.commons.configuration2.interpol.Lookup;
              import org.apache.commons.configuration2.interpol.SystemPropertiesLookup;

              import java.util.Map;

              class Test {
                  void register(ConfigurationInterpolator interpolator, Map<String, Lookup> lookups) {
                      interpolator.registerLookup("env", new EnvironmentLookup());
                      Lookup system = new SystemPropertiesLookup();
                      interpolator.registerLookup("sys", system);
                      lookups.put("env", new EnvironmentLookup());
                  }
              }
              """,
            """
              import org.apache.commons.configuration2.interpol.ConfigurationInterpolator;
              import org.apache.commons.configuration2.interpol.DefaultLookups;
              import org.apache.commons.configuration2.interpol.Lookup;

              import java.util.Map;

              class Test {
                  void register(ConfigurationInterpolator interpolator, Map<String, Lookup> lookups) {
                      interpolator.registerLookup("env", DefaultLookups.ENVIRONMENT.getLookup());
                      Lookup system = DefaultLookups.SYSTEM_PROPERTIES.getLookup();
                      interpolator.registerLookup("sys", system);
                      lookups.put("env", DefaultLookups.ENVIRONMENT.getLookup());
                  }
              }
              """
          )
        );
    }

    @Test
    void kotlinLookups() {
        rewriteRun(
          kotlin(
            """
              import org.apache.commons.configuration2.interpol.ConfigurationInterpolator
              import org.apache.commons.configuration2.interpol.EnvironmentLookup

              class Test {
                  fun register(interpolator: ConfigurationInterpolator) {
                      interpolator.registerLookup("env", EnvironmentLookup())
                  }
              }
              """,
            """
              import org.apache.commons.configuration2.interpol.ConfigurationInterpolator
              import org.apache.commons.configuration2.interpol.DefaultLookups

              class Test {
                  fun register(interpolator: ConfigurationInterpolator) {
                      interpolator.registerLookup("env", DefaultLookups.ENVIRONMENT.getLookup())
                  }
              }
              """
          )
        );
    }

    @Nested
    class NoChange {
        /// `DefaultLookups.ENVIRONMENT.getLookup()` is a `Lookup`, not an `EnvironmentLookup`.
        @Test
        void expectsEnvironmentLookup() {
            rewriteRun(
              java(
                """
                  import org.apache.commons.configuration2.interpol.EnvironmentLookup;

                  import java.util.Map;

                  class Test {
                      EnvironmentLookup lookup = new EnvironmentLookup();

                      void register(Map<String, EnvironmentLookup> lookups) {
                          lookups.put("env", new EnvironmentLookup());
                      }
                  }
                  """
              )
            );
        }

        @Test
        void kotlinExtensionFunctionExpectingEnvironmentLookup() {
            rewriteRun(
              kotlin(
                """
                  import org.apache.commons.configuration2.interpol.EnvironmentLookup
                  import org.apache.commons.configuration2.interpol.Lookup

                  fun Lookup.orElse(fallback: EnvironmentLookup, key: String) = lookup(key) ?: fallback.lookup(key)

                  class Test {
                      fun find(lookup: Lookup) {
                          lookup.orElse(EnvironmentLookup(), "key")
                      }
                  }
                  """
              )
            );
        }

        /// From 2.4 on, `DefaultLookups.ENVIRONMENT.getLookup()` can't be cast to an `EnvironmentLookup`.
        @Test
        void castToEnvironmentLookup() {
            rewriteRun(
              java(
                """
                  import org.apache.commons.configuration2.interpol.EnvironmentLookup;

                  class Test {
                      String home() {
                          Object lookup = new EnvironmentLookup();
                          return ((EnvironmentLookup) lookup).lookup("HOME");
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
                  import org.apache.commons.configuration2.interpol.EnvironmentLookup;
                  import org.apache.commons.configuration2.interpol.Lookup;

                  class Test {
                      Lookup lookup = new EnvironmentLookup() {
                          @Override
                          public String lookup(String key) {
                              return super.lookup(key.toUpperCase());
                          }
                      };
                  }
                  """
              )
            );
        }
    }
}
