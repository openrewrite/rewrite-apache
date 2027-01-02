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

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.openrewrite.DocumentExample;
import org.openrewrite.InMemoryExecutionContext;
import org.openrewrite.java.JavaParser;
import org.openrewrite.test.RecipeSpec;
import org.openrewrite.test.RewriteTest;

import static org.openrewrite.java.Assertions.java;
import static org.openrewrite.java.Assertions.javaVersion;

class StripToJdkTest implements RewriteTest {
    @Override
    public void defaults(RecipeSpec spec) {
        spec
          .recipe(new StripToJdk())
          .parser(JavaParser.fromJavaVersion()
            .classpathFromResources(new InMemoryExecutionContext(), "commons-lang3", "maven-shared-utils", "plexus-utils"))
          .allSources(s -> s.markers(javaVersion(11)));
    }

    @DocumentExample
    @Test
    void strip() {
        rewriteRun(
          //language=java
          java(
            """
              import org.apache.commons.lang3.StringUtils;

              class A {
                  String test(String s) {
                      return StringUtils.strip(s);
                  }
              }
              """,
            """
              class A {
                  String test(String s) {
                      return s == null ? null : s.strip();
                  }
              }
              """
          )
        );
    }

    @ParameterizedTest
    @ValueSource(strings = {"org.apache.maven.shared.utils.StringUtils", "org.codehaus.plexus.util.StringUtils"})
    void stripOfMavenAndPlexus(String stringUtils) {
        rewriteRun(
          //language=java
          java(
            """
              import %s;

              class A {
                  int test(String s) {
                      return StringUtils.strip(s).length();
                  }
              }
              """.formatted(stringUtils),
            """
              class A {
                  int test(String s) {
                      return (s == null ? null : s.strip()).length();
                  }
              }
              """
          )
        );
    }

    @Test
    void retainBeforeJava11() {
        rewriteRun(
          //language=java
          java(
            """
              import org.apache.commons.lang3.StringUtils;

              class A {
                  String test(String s) {
                      return StringUtils.strip(s);
                  }
              }
              """,
            spec -> spec.markers(javaVersion(8))
          )
        );
    }

    @Test
    void retainCallsThatRunTwiceAndOtherOverloads() {
        rewriteRun(
          //language=java
          java(
            """
              import org.apache.commons.lang3.StringUtils;

              abstract class A {
                  abstract String next();

                  String test(String s) {
                      return StringUtils.strip(next()) + StringUtils.strip(s, "x");
                  }
              }
              """
          )
        );
    }

    @ParameterizedTest
    @ValueSource(strings = {"strip(s)"})
    void retainCallThatStandsAsAStatement(String call) {
        rewriteRun(
          // language=java
          java(
            """
              import org.apache.commons.lang3.StringUtils;

              class A {
                  void test(String s, int i) {
                      StringUtils.%1$s;
                      Runnable runnable = () -> StringUtils.%1$s;
                      if (i == 0)
                          StringUtils.%1$s;
                      for (int j = 0; j < i; StringUtils.%1$s) {
                          j++;
                      }
                      switch (i) {
                          case 1 -> StringUtils.%1$s;
                          default -> {
                          }
                      }
                  }
              }
              """.formatted(call)
          )
        );
    }
}
