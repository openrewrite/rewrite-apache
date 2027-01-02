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

import org.junit.jupiter.api.Test;
import org.openrewrite.DocumentExample;
import org.openrewrite.InMemoryExecutionContext;
import org.openrewrite.java.JavaParser;
import org.openrewrite.test.RecipeSpec;
import org.openrewrite.test.RewriteTest;

import static org.openrewrite.java.Assertions.java;

class PlexusStringUtilsNullSafeMethodsTest implements RewriteTest {
    @Override
    public void defaults(RecipeSpec spec) {
        spec.parser(JavaParser.fromJavaVersion().classpathFromResources(new InMemoryExecutionContext(), "plexus-utils"));
    }

    @DocumentExample
    @Test
    void trim() {
        rewriteRun(
          spec -> spec.recipe(new PlexusStringUtilsRecipes.TrimRecipe()),
          //language=java
          java(
            """
              import org.codehaus.plexus.util.StringUtils;

              class A {
                  String test(String s) {
                      return StringUtils.trim(s);
                  }
              }
              """,
            """
              class A {
                  String test(String s) {
                      return s == null ? null : s.trim();
                  }
              }
              """
          )
        );
    }

    @Test
    void lowerCase() {
        rewriteRun(
          spec -> spec.recipe(new PlexusStringUtilsRecipes.LowercaseRecipe()),
          //language=java
          java(
            """
              import org.codehaus.plexus.util.StringUtils;

              class A {
                  String test(String s) {
                      return StringUtils.lowerCase(s);
                  }
              }
              """,
            """
              class A {
                  String test(String s) {
                      return s == null ? null : s.toLowerCase();
                  }
              }
              """
          )
        );
    }

    @Test
    void upperCase() {
        rewriteRun(
          spec -> spec.recipe(new PlexusStringUtilsRecipes.UppercaseRecipe()),
          //language=java
          java(
            """
              import org.codehaus.plexus.util.StringUtils;

              class A {
                  String test(String s) {
                      return StringUtils.upperCase(s);
                  }
              }
              """,
            """
              class A {
                  String test(String s) {
                      return s == null ? null : s.toUpperCase();
                  }
              }
              """
          )
        );
    }

    @Test
    void defaultStringFallback() {
        rewriteRun(
          spec -> spec.recipe(new PlexusStringUtilsRecipes.DefaultStringFallbackRecipe()),
          //language=java
          java(
            """
              import org.codehaus.plexus.util.StringUtils;

              class A {
                  String test(String s, String nullDefault) {
                      return StringUtils.defaultString(s, nullDefault);
                  }
              }
              """,
            """
              import java.util.Objects;

              class A {
                  String test(String s, String nullDefault) {
                      return Objects.toString(s, nullDefault);
                  }
              }
              """
          )
        );
    }

    @Test
    void equals() {
        rewriteRun(
          spec -> spec.recipe(new PlexusStringUtilsRecipes.EqualsRecipe()),
          //language=java
          java(
            """
              import org.codehaus.plexus.util.StringUtils;

              class A {
                  boolean test(String s, String other) {
                      return StringUtils.equals(s, other);
                  }
              }
              """,
            """
              import java.util.Objects;

              class A {
                  boolean test(String s, String other) {
                      return Objects.equals(s, other);
                  }
              }
              """
          )
        );
    }

    @Test
    void equalsIgnoreCase() {
        rewriteRun(
          spec -> spec.recipe(new PlexusStringUtilsRecipes.EqualsIgnoreCaseRecipe()),
          //language=java
          java(
            """
              import org.codehaus.plexus.util.StringUtils;

              class A {
                  boolean test(String s, String other) {
                      return StringUtils.equalsIgnoreCase(s, other);
                  }
              }
              """,
            """
              class A {
                  boolean test(String s, String other) {
                      return s == null ? other == null : s.equalsIgnoreCase(other);
                  }
              }
              """
          )
        );
    }

    @Test
    void defaultString() {
        rewriteRun(
          spec -> spec.recipe(new PlexusStringUtilsRecipes.DefaultStringRecipe()),
          //language=java
          java(
            """
              import org.codehaus.plexus.util.StringUtils;

              class Test {
                  String text(String s) {
                      return StringUtils.defaultString(s);
                  }
              }
              """,
            """
              import java.util.Objects;

              class Test {
                  String text(String s) {
                      return Objects.toString(s, "");
                  }
              }
              """
          )
        );
    }

    @Test
    void reverse() {
        rewriteRun(
          spec -> spec.recipe(new PlexusStringUtilsRecipes.ReverseRecipe()),
          //language=java
          java(
            """
              import org.codehaus.plexus.util.StringUtils;

              class Test {
                  String text(String s) {
                      return StringUtils.reverse(s);
                  }
              }
              """,
            """
              class Test {
                  String text(String s) {
                      return s == null ? null : new StringBuilder(s).reverse().toString();
                  }
              }
              """
          )
        );
    }
}
