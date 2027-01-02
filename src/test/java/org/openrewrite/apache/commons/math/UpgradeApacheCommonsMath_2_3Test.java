/*
 * Copyright 2024 the original author or authors.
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
package org.openrewrite.apache.commons.math;

import org.junit.jupiter.api.Test;
import org.openrewrite.DocumentExample;
import org.openrewrite.InMemoryExecutionContext;
import org.openrewrite.java.JavaParser;
import org.openrewrite.test.RecipeQualityValidation;
import org.openrewrite.test.RecipeQualityValidation.ParserTypes;
import org.openrewrite.test.RecipeSpec;
import org.openrewrite.test.RewriteTest;

import static org.openrewrite.java.Assertions.java;

class UpgradeApacheCommonsMath_2_3Test implements RewriteTest {
    @Override
    public void defaults(RecipeSpec spec) {
        spec
          .parser(JavaParser.fromJavaVersion().classpathFromResources(new InMemoryExecutionContext(), "commons-math-2", "commons-math3"))
          .recipeFromResources("org.openrewrite.apache.commons.math.UpgradeApacheCommonsMath_2_3");
    }

    @DocumentExample
    @Test
    void apacheCommonsMath() {
        rewriteRun(
          // ChangePackage keeps Commons Math 2's StatUtils.max, which throws no MathIllegalArgumentException
          spec -> spec.recipeQualityValidation(RecipeQualityValidation.builder()
            .parserTypedTrees(ParserTypes.Erasure).build()),
          //language=java
          java(
            """
              import org.apache.commons.math.Field;
              import org.apache.commons.math.stat.StatUtils;

              class Test {
                  static void helloApacheMath() {
                     Field field = null;
                     double[] data = new double[] { 25.1d, 35.2d };
                     double max = StatUtils.max(data);
                  }
              }
              """,
            """
              import org.apache.commons.math3.Field;
              import org.apache.commons.math3.stat.StatUtils;

              class Test {
                  static void helloApacheMath() {
                     Field field = null;
                     double[] data = new double[] { 25.1d, 35.2d };
                     double max = StatUtils.max(data);
                  }
              }
              """
          )
        );
    }

    @Test
    void distributionImplementation() {
        rewriteRun(
          // ChangeType keeps the flags and exceptions that Commons Math 2 declares
          spec -> spec.recipeQualityValidation(RecipeQualityValidation.builder()
            .parserTypedTrees(ParserTypes.Erasure).build()),
          //language=java
          java(
            """
              import org.apache.commons.math.distribution.NormalDistribution;
              import org.apache.commons.math.distribution.NormalDistributionImpl;

              class Test {
                  double mean() {
                      NormalDistribution distribution = new NormalDistributionImpl(0, 1);
                      return distribution.getMean();
                  }
              }
              """,
            """
              import org.apache.commons.math3.distribution.NormalDistribution;

              class Test {
                  double mean() {
                      NormalDistribution distribution = new NormalDistribution(0, 1);
                      return distribution.getMean();
                  }
              }
              """
          )
        );
    }

    @Test
    void mathExceptionHasNoCounterpart() {
        rewriteRun(
          // Commons Math 3 has no checked parent of its exceptions, so somebody has to decide what to catch instead.
          // cumulativeProbability was declared by an interface that Commons Math 3 doesn't have, and keeps that declaring type
          spec -> spec.recipeQualityValidation(RecipeQualityValidation.builder()
            .parserTypedTrees(false).compilableOutput(false).build()),
          //language=java
          java(
            """
              import org.apache.commons.math.MathException;
              import org.apache.commons.math.distribution.NormalDistribution;
              import org.apache.commons.math.distribution.NormalDistributionImpl;

              class Test {
                  double probability(double x) {
                      NormalDistribution distribution = new NormalDistributionImpl(0, 1);
                      try {
                          return distribution.cumulativeProbability(x);
                      } catch (MathException e) {
                          return Double.NaN;
                      }
                  }
              }
              """,
            """
              import org.apache.commons.math3.MathException;
              import org.apache.commons.math3.distribution.NormalDistribution;

              class Test {
                  double probability(double x) {
                      NormalDistribution distribution = new NormalDistribution(0, 1);
                      try {
                          return distribution.cumulativeProbability(x);
                      } catch (MathException e) {
                          return Double.NaN;
                      }
                  }
              }
              """
          )
        );
    }

    @Test
    void decompositionImplementation() {
        rewriteRun(
          // ChangeType keeps the exceptions that the constructors of Commons Math 2 declare
          spec -> spec.recipeQualityValidation(RecipeQualityValidation.builder()
            .parserTypedTrees(ParserTypes.Erasure).build()),
          //language=java
          java(
            """
              import org.apache.commons.math.linear.LUDecompositionImpl;
              import org.apache.commons.math.linear.RealMatrix;

              class Test {
                  double determinant(RealMatrix matrix) {
                      return new LUDecompositionImpl(matrix).getDeterminant();
                  }
              }
              """,
            """
              import org.apache.commons.math3.linear.LUDecomposition;
              import org.apache.commons.math3.linear.RealMatrix;

              class Test {
                  double determinant(RealMatrix matrix) {
                      return new LUDecomposition(matrix).getDeterminant();
                  }
              }
              """
          )
        );
    }

    @Test
    void geometryPackage() {
        rewriteRun(
          // ChangeType keeps the exceptions that the constructors of Commons Math 2 declare
          spec -> spec.recipeQualityValidation(RecipeQualityValidation.builder()
            .parserTypedTrees(ParserTypes.Erasure).build()),
          //language=java
          java(
            """
              import org.apache.commons.math.geometry.Rotation;
              import org.apache.commons.math.geometry.Vector3D;

              class Test {
                  Vector3D turn(Vector3D v) {
                      return new Rotation(Vector3D.PLUS_K, Math.PI).applyTo(v);
                  }
              }
              """,
            """
              import org.apache.commons.math3.geometry.euclidean.threed.Rotation;
              import org.apache.commons.math3.geometry.euclidean.threed.Vector3D;

              class Test {
                  Vector3D turn(Vector3D v) {
                      return new Rotation(Vector3D.PLUS_K, Math.PI).applyTo(v);
                  }
              }
              """
          )
        );
    }

    @Test
    void realFunctions() {
        rewriteRun(
          //language=java
          java(
            """
              import org.apache.commons.math.analysis.UnivariateRealFunction;

              class Square implements UnivariateRealFunction {
                  @Override
                  public double value(double x) {
                      return x * x;
                  }
              }
              """,
            """
              import org.apache.commons.math3.analysis.UnivariateFunction;

              class Square implements UnivariateFunction {
                  @Override
                  public double value(double x) {
                      return x * x;
                  }
              }
              """
          )
        );
    }
}
