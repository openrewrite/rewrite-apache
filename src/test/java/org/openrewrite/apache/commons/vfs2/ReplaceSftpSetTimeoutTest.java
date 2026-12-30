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
package org.openrewrite.apache.commons.vfs2;

import org.junit.jupiter.api.Test;
import org.openrewrite.DocumentExample;
import org.openrewrite.java.JavaParser;
import org.openrewrite.test.RecipeSpec;
import org.openrewrite.test.RewriteTest;

import static org.openrewrite.java.Assertions.java;

class ReplaceSftpSetTimeoutTest implements RewriteTest {

    @Override
    public void defaults(RecipeSpec spec) {
        spec
          .parser(JavaParser.fromJavaVersion().classpath("commons-vfs2"))
          .recipe(new ReplaceSftpSetTimeout());
    }

    @DocumentExample
    @Test
    void primitiveTimeout() {
        rewriteRun(
          java(
            """
              import org.apache.commons.vfs2.FileSystemOptions;
              import org.apache.commons.vfs2.provider.sftp.SftpFileSystemConfigBuilder;

              class Test {
                  void configure(FileSystemOptions options, int seconds) {
                      SftpFileSystemConfigBuilder sftp = SftpFileSystemConfigBuilder.getInstance();
                      sftp.setTimeout(options, 10000);
                      sftp.setTimeout(options, seconds * 1000);
                  }
              }
              """,
            """
              import org.apache.commons.vfs2.FileSystemOptions;
              import org.apache.commons.vfs2.provider.sftp.SftpFileSystemConfigBuilder;

              import java.time.Duration;

              class Test {
                  void configure(FileSystemOptions options, int seconds) {
                      SftpFileSystemConfigBuilder sftp = SftpFileSystemConfigBuilder.getInstance();
                      sftp.setSessionTimeout(options, Duration.ofMillis(10000));
                      sftp.setSessionTimeout(options, Duration.ofMillis(seconds * 1000));
                  }
              }
              """
          )
        );
    }

    @Test
    void boxedTimeoutThatCanBeNull() {
        rewriteRun(
          java(
            """
              import org.apache.commons.vfs2.FileSystemOptions;
              import org.apache.commons.vfs2.provider.sftp.SftpFileSystemConfigBuilder;

              class Test {
                  void configure(FileSystemOptions options, Integer timeout) {
                      SftpFileSystemConfigBuilder.getInstance()
                              .setTimeout(options, timeout);
                      SftpFileSystemConfigBuilder.getInstance().setTimeout(options, Integer.getInteger("timeout"));
                  }
              }
              """,
            """
              import org.apache.commons.vfs2.FileSystemOptions;
              import org.apache.commons.vfs2.provider.sftp.SftpFileSystemConfigBuilder;

              import java.time.Duration;
              import java.util.Optional;

              class Test {
                  void configure(FileSystemOptions options, Integer timeout) {
                      SftpFileSystemConfigBuilder.getInstance()
                              .setSessionTimeout(options, Optional.ofNullable(timeout).map(Duration::ofMillis).orElse(null));
                      SftpFileSystemConfigBuilder.getInstance().setSessionTimeout(options, Optional.ofNullable(Integer.getInteger("timeout")).map(Duration::ofMillis).orElse(null));
                  }
              }
              """
          )
        );
    }

    @Test
    void nullLiteral() {
        rewriteRun(
          java(
            """
              import org.apache.commons.vfs2.FileSystemOptions;
              import org.apache.commons.vfs2.provider.sftp.SftpFileSystemConfigBuilder;

              class Test {
                  void configure(FileSystemOptions options) {
                      SftpFileSystemConfigBuilder.getInstance().setTimeout(options, null);
                  }
              }
              """,
            """
              import org.apache.commons.vfs2.FileSystemOptions;
              import org.apache.commons.vfs2.provider.sftp.SftpFileSystemConfigBuilder;

              class Test {
                  void configure(FileSystemOptions options) {
                      SftpFileSystemConfigBuilder.getInstance().setSessionTimeout(options, null);
                  }
              }
              """
          )
        );
    }
}
