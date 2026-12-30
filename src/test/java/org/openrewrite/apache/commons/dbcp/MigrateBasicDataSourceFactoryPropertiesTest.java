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
package org.openrewrite.apache.commons.dbcp;

import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.openrewrite.DocumentExample;
import org.openrewrite.InMemoryExecutionContext;
import org.openrewrite.java.JavaParser;
import org.openrewrite.test.RecipeSpec;
import org.openrewrite.test.RewriteTest;
import org.openrewrite.test.SourceSpecs;

import static org.openrewrite.java.Assertions.java;
import static org.openrewrite.properties.Assertions.properties;

class MigrateBasicDataSourceFactoryPropertiesTest implements RewriteTest {

    @Override
    public void defaults(RecipeSpec spec) {
        spec
          .parser(JavaParser.fromJavaVersion().classpathFromResources(new InMemoryExecutionContext(), "commons-dbcp-1"))
          .recipe(new MigrateBasicDataSourceFactoryProperties());
    }

    private static SourceSpecs poolReadingWriteDbProperties() {
        //language=java
        return java(
          """
            import org.apache.commons.dbcp.BasicDataSourceFactory;

            import javax.sql.DataSource;
            import java.util.Properties;

            class Pool {
                DataSource dataSource() throws Exception {
                    Properties properties = new Properties();
                    properties.load(Pool.class.getResourceAsStream("/config/write.db.properties"));
                    return BasicDataSourceFactory.createDataSource(properties);
                }
            }
            """
        );
    }

    @DocumentExample
    @Test
    void propertiesFileNamedNextToTheFactory() {
        rewriteRun(
          poolReadingWriteDbProperties(),
          properties(
            """
              driverClassName=com.mysql.jdbc.Driver
              maxActive=500
              maxIdle=20
              maxWait=10000
              removeAbandoned=true
              removeAbandonedTimeout=60
              """,
            """
              driverClassName=com.mysql.jdbc.Driver
              maxTotal=500
              maxIdle=20
              maxWaitMillis=10000
              removeAbandonedOnBorrow=true
              removeAbandonedTimeout=60
              """,
            spec -> spec.path("src/main/resources/config/write.db.properties")
          )
        );
    }

    @Nested
    class NoChange {

        /// Keys in a file of placeholders are the application's own, and `${maxActive}` would no longer resolve.
        @Test
        void propertiesFileTheFactoryClassDoesNotName() {
            rewriteRun(
              poolReadingWriteDbProperties(),
              properties(
                """
                  maxActive=20
                  """,
                spec -> spec.path("src/main/resources/jdbc.properties")
              )
            );
        }

        @Test
        void propertiesFileNamedInClassWithoutTheFactory() {
            rewriteRun(
              //language=java
              java(
                """
                  import java.util.Properties;

                  class Settings {
                      Properties settings() throws Exception {
                          Properties properties = new Properties();
                          properties.load(Settings.class.getResourceAsStream("/jdbc.properties"));
                          return properties;
                      }
                  }
                  """
              ),
              properties(
                """
                  maxActive=20
                  """,
                spec -> spec.path("src/main/resources/jdbc.properties")
              )
            );
        }

        @Test
        void alreadyRenamed() {
            rewriteRun(
              poolReadingWriteDbProperties(),
              properties(
                """
                  maxTotal=500
                  maxWaitMillis=10000
                  removeAbandonedOnBorrow=true
                  """,
                spec -> spec.path("src/main/resources/config/write.db.properties")
              )
            );
        }
    }
}
