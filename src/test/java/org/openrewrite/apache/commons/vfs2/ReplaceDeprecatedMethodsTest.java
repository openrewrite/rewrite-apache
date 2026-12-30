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

import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.openrewrite.DocumentExample;
import org.openrewrite.java.JavaParser;
import org.openrewrite.test.RecipeSpec;
import org.openrewrite.test.RewriteTest;
import org.openrewrite.test.SourceSpecs;

import static org.openrewrite.java.Assertions.java;
import static org.openrewrite.java.Assertions.mavenProject;
import static org.openrewrite.maven.Assertions.pomXml;

class ReplaceDeprecatedMethodsTest implements RewriteTest {

    @Override
    public void defaults(RecipeSpec spec) {
        spec
          .parser(JavaParser.fromJavaVersion().classpath("commons-vfs2"))
          .recipeFromResources("org.openrewrite.apache.commons.vfs2.ReplaceDeprecatedMethods");
    }

    private static SourceSpecs commonsVfs(String version, SourceSpecs... sources) {
        SourceSpecs[] all = new SourceSpecs[sources.length + 1];
        all[0] = pomXml(
          """
            <project>
                <groupId>com.example</groupId>
                <artifactId>app</artifactId>
                <version>1</version>
                <dependencies>
                    <dependency>
                        <groupId>org.apache.commons</groupId>
                        <artifactId>commons-vfs2</artifactId>
                        <version>%s</version>
                    </dependency>
                </dependencies>
            </project>
            """.formatted(version));
        System.arraycopy(sources, 0, all, 1, sources.length);
        return mavenProject("app", all);
    }

    @DocumentExample
    @Test
    void fileChangeEventAndFileUtil() {
        rewriteRun(
          commonsVfs("2.10.0",
            java(
              """
                import org.apache.commons.vfs2.FileChangeEvent;
                import org.apache.commons.vfs2.FileObject;
                import org.apache.commons.vfs2.FileUtil;

                import java.io.IOException;
                import java.io.OutputStream;

                class Test {
                    void changed(FileChangeEvent event, FileObject target, OutputStream out) throws IOException {
                        FileObject file = event.getFile();
                        byte[] content = FileUtil.getContent(file);
                        FileUtil.copyContent(file, target);
                        FileUtil.writeContent(file, out);
                    }
                }
                """,
              """
                import org.apache.commons.vfs2.FileChangeEvent;
                import org.apache.commons.vfs2.FileObject;
                import org.apache.commons.vfs2.util.FileObjectUtils;

                import java.io.IOException;
                import java.io.OutputStream;

                class Test {
                    void changed(FileChangeEvent event, FileObject target, OutputStream out) throws IOException {
                        FileObject file = event.getFileObject();
                        byte[] content = FileObjectUtils.getContentAsByteArray(file);
                        FileObjectUtils.writeContent(file, target);
                        FileObjectUtils.writeContent(file, out);
                    }
                }
                """
            )
          )
        );
    }

    @Test
    void timeouts() {
        rewriteRun(
          commonsVfs("2.10.0",
            java(
              """
                import org.apache.commons.vfs2.FileSystemOptions;
                import org.apache.commons.vfs2.provider.ftp.FtpFileSystemConfigBuilder;
                import org.apache.commons.vfs2.provider.http5.Http5FileSystemConfigBuilder;
                import org.apache.commons.vfs2.provider.sftp.SftpFileSystemConfigBuilder;

                class Test {
                    void configure(FileSystemOptions options, Integer timeout) {
                        FtpFileSystemConfigBuilder ftp = FtpFileSystemConfigBuilder.getInstance();
                        ftp.setConnectTimeout(options, 5000);
                        ftp.setDataTimeout(options, timeout);
                        ftp.setSoTimeout(options, 1000);

                        SftpFileSystemConfigBuilder sftp = SftpFileSystemConfigBuilder.getInstance();
                        sftp.setConnectTimeoutMillis(options, 5000);
                        sftp.setSessionTimeoutMillis(options, timeout);
                        sftp.setTimeout(options, 10000);

                        Http5FileSystemConfigBuilder http = Http5FileSystemConfigBuilder.getInstance();
                        http.setConnectionTimeout(options, 5000);
                        http.setSoTimeout(options, 1000);
                    }
                }
                """,
              """
                import org.apache.commons.vfs2.FileSystemOptions;
                import org.apache.commons.vfs2.provider.ftp.FtpFileSystemConfigBuilder;
                import org.apache.commons.vfs2.provider.http5.Http5FileSystemConfigBuilder;
                import org.apache.commons.vfs2.provider.sftp.SftpFileSystemConfigBuilder;

                import java.time.Duration;

                class Test {
                    void configure(FileSystemOptions options, Integer timeout) {
                        FtpFileSystemConfigBuilder ftp = FtpFileSystemConfigBuilder.getInstance();
                        ftp.setConnectTimeout(options, Duration.ofMillis(5000));
                        ftp.setDataTimeout(options, Duration.ofMillis(timeout));
                        ftp.setSoTimeout(options, Duration.ofMillis(1000));

                        SftpFileSystemConfigBuilder sftp = SftpFileSystemConfigBuilder.getInstance();
                        sftp.setConnectTimeout(options, Duration.ofMillis(5000));
                        sftp.setSessionTimeout(options, Duration.ofMillis(timeout));
                        sftp.setSessionTimeout(options, Duration.ofMillis(10000));

                        Http5FileSystemConfigBuilder http = Http5FileSystemConfigBuilder.getInstance();
                        http.setConnectionTimeout(options, Duration.ofMillis(5000));
                        http.setSoTimeout(options, Duration.ofMillis(1000));
                    }
                }
                """
            )
          )
        );
    }

    @Test
    void sftpTimeoutGetterFollowsSetter() {
        rewriteRun(
          commonsVfs("2.10.0",
            java(
              """
                import org.apache.commons.vfs2.FileSystemOptions;
                import org.apache.commons.vfs2.provider.sftp.SftpFileSystemConfigBuilder;

                class Test {
                    Integer configure(FileSystemOptions options) {
                        SftpFileSystemConfigBuilder sftp = SftpFileSystemConfigBuilder.getInstance();
                        sftp.setTimeout(options, 10000);
                        return sftp.getTimeout(options);
                    }
                }
                """,
              """
                import org.apache.commons.vfs2.FileSystemOptions;
                import org.apache.commons.vfs2.provider.sftp.SftpFileSystemConfigBuilder;

                import java.time.Duration;

                class Test {
                    Integer configure(FileSystemOptions options) {
                        SftpFileSystemConfigBuilder sftp = SftpFileSystemConfigBuilder.getInstance();
                        sftp.setSessionTimeout(options, Duration.ofMillis(10000));
                        return sftp.getSessionTimeoutMillis(options);
                    }
                }
                """
            )
          )
        );
    }

    @Test
    void sftpTimeoutThatCanBeNull() {
        rewriteRun(
          commonsVfs("2.10.0",
            java(
              """
                import org.apache.commons.vfs2.FileSystemOptions;
                import org.apache.commons.vfs2.provider.sftp.SftpFileSystemConfigBuilder;

                class Test {
                    void configure(FileSystemOptions options, Integer boxed, int primitive) {
                        SftpFileSystemConfigBuilder.getInstance()
                                .setTimeout(options, boxed);
                        SftpFileSystemConfigBuilder.getInstance().setTimeout(options, Integer.getInteger("timeout"));
                        SftpFileSystemConfigBuilder.getInstance().setTimeout(options, null);
                        SftpFileSystemConfigBuilder.getInstance().setTimeout(options, primitive * 1000);
                    }
                }
                """,
              """
                import org.apache.commons.vfs2.FileSystemOptions;
                import org.apache.commons.vfs2.provider.sftp.SftpFileSystemConfigBuilder;

                import java.time.Duration;
                import java.util.Optional;

                class Test {
                    void configure(FileSystemOptions options, Integer boxed, int primitive) {
                        SftpFileSystemConfigBuilder.getInstance()
                                .setSessionTimeout(options, Optional.ofNullable(boxed).map(Duration::ofMillis).orElse(null));
                        SftpFileSystemConfigBuilder.getInstance().setSessionTimeout(options, Optional.ofNullable(Integer.getInteger("timeout")).map(Duration::ofMillis).orElse(null));
                        SftpFileSystemConfigBuilder.getInstance().setSessionTimeout(options, null);
                        SftpFileSystemConfigBuilder.getInstance().setSessionTimeout(options, Duration.ofMillis(primitive * 1000));
                    }
                }
                """
            )
          )
        );
    }

    @Test
    void fileFiltersAndPassphrase() {
        rewriteRun(
          commonsVfs("2.10.0",
            java(
              """
                import org.apache.commons.vfs2.FileFilter;
                import org.apache.commons.vfs2.filter.FalseFileFilter;
                import org.apache.commons.vfs2.filter.TrueFileFilter;
                import org.apache.commons.vfs2.provider.sftp.BytesIdentityInfo;
                import org.apache.commons.vfs2.provider.sftp.IdentityInfo;

                class Test {
                    FileFilter all = TrueFileFilter.TRUE;
                    FileFilter none = FalseFileFilter.FALSE;

                    byte[] passphrase(IdentityInfo identity) {
                        return identity.getPassPhrase();
                    }

                    byte[] passphrase(BytesIdentityInfo identity) {
                        return identity.getPassPhrase();
                    }
                }
                """,
              """
                import org.apache.commons.vfs2.FileFilter;
                import org.apache.commons.vfs2.filter.FalseFileFilter;
                import org.apache.commons.vfs2.filter.TrueFileFilter;
                import org.apache.commons.vfs2.provider.sftp.BytesIdentityInfo;
                import org.apache.commons.vfs2.provider.sftp.IdentityInfo;

                class Test {
                    FileFilter all = TrueFileFilter.INSTANCE;
                    FileFilter none = FalseFileFilter.INSTANCE;

                    byte[] passphrase(IdentityInfo identity) {
                        return identity.getPassphrase();
                    }

                    byte[] passphrase(BytesIdentityInfo identity) {
                        return identity.getPassphrase();
                    }
                }
                """
            )
          )
        );
    }

    @Test
    void methodsInheritedBySubclasses() {
        rewriteRun(
          commonsVfs("2.10.0",
            java(
              """
                import org.apache.commons.vfs2.FileObject;
                import org.apache.commons.vfs2.FileSystemOptions;
                import org.apache.commons.vfs2.events.ChangedEvent;
                import org.apache.commons.vfs2.provider.ftps.FtpsFileSystemConfigBuilder;

                class Test {
                    FileObject changed(ChangedEvent event, FileSystemOptions options) {
                        FtpsFileSystemConfigBuilder.getInstance().setConnectTimeout(options, 5 * 1000);
                        return event.getFile();
                    }
                }
                """,
              """
                import org.apache.commons.vfs2.FileObject;
                import org.apache.commons.vfs2.FileSystemOptions;
                import org.apache.commons.vfs2.events.ChangedEvent;
                import org.apache.commons.vfs2.provider.ftps.FtpsFileSystemConfigBuilder;

                import java.time.Duration;

                class Test {
                    FileObject changed(ChangedEvent event, FileSystemOptions options) {
                        FtpsFileSystemConfigBuilder.getInstance().setConnectTimeout(options, Duration.ofMillis(5 * 1000));
                        return event.getFileObject();
                    }
                }
                """
            )
          )
        );
    }

    @Test
    void staticImports() {
        rewriteRun(
          commonsVfs("2.10.0",
            java(
              """
                import org.apache.commons.vfs2.FileFilter;
                import org.apache.commons.vfs2.FileObject;

                import java.io.IOException;

                import static org.apache.commons.vfs2.FileUtil.getContent;
                import static org.apache.commons.vfs2.filter.TrueFileFilter.TRUE;

                class Test {
                    FileFilter all = TRUE;

                    byte[] read(FileObject file) throws IOException {
                        return getContent(file);
                    }
                }
                """,
              """
                import org.apache.commons.vfs2.FileFilter;
                import org.apache.commons.vfs2.FileObject;
                import org.apache.commons.vfs2.util.FileObjectUtils;

                import java.io.IOException;

                import static org.apache.commons.vfs2.filter.TrueFileFilter.INSTANCE;

                class Test {
                    FileFilter all = INSTANCE;

                    byte[] read(FileObject file) throws IOException {
                        return FileObjectUtils.getContentAsByteArray(file);
                    }
                }
                """
            )
          )
        );
    }

    @Nested
    class NoChange {
        @Test
        void fileChangeEventBefore25() {
            rewriteRun(
              commonsVfs("2.4.1",
                java(
                  """
                    import org.apache.commons.vfs2.FileChangeEvent;
                    import org.apache.commons.vfs2.FileObject;

                    class Test {
                        FileObject changed(FileChangeEvent event) {
                            return event.getFile();
                        }
                    }
                    """
                )
              )
            );
        }

        @Test
        void fileUtilBefore26() {
            rewriteRun(
              commonsVfs("2.5.0",
                java(
                  """
                    import org.apache.commons.vfs2.FileObject;
                    import org.apache.commons.vfs2.FileUtil;

                    import java.io.IOException;

                    class Test {
                        byte[] read(FileObject file) throws IOException {
                            return FileUtil.getContent(file);
                        }
                    }
                    """
                )
              )
            );
        }

        @Test
        void timeoutsBefore28() {
            rewriteRun(
              commonsVfs("2.7.0",
                java(
                  """
                    import org.apache.commons.vfs2.FileSystemOptions;
                    import org.apache.commons.vfs2.provider.ftp.FtpFileSystemConfigBuilder;

                    class Test {
                        void configure(FileSystemOptions options) {
                            FtpFileSystemConfigBuilder.getInstance().setConnectTimeout(options, 5000);
                        }
                    }
                    """
                )
              )
            );
        }

        @Test
        void fileFiltersBefore210() {
            rewriteRun(
              commonsVfs("2.9.0",
                java(
                  """
                    import org.apache.commons.vfs2.FileFilter;
                    import org.apache.commons.vfs2.filter.TrueFileFilter;

                    class Test {
                        FileFilter all = TrueFileFilter.TRUE;
                    }
                    """
                )
              )
            );
        }

        @Test
        void alreadyMigrated() {
            rewriteRun(
              commonsVfs("2.10.0",
                java(
                  """
                    import org.apache.commons.vfs2.FileSystemOptions;
                    import org.apache.commons.vfs2.provider.ftp.FtpFileSystemConfigBuilder;

                    import java.time.Duration;

                    class Test {
                        void configure(FileSystemOptions options) {
                            FtpFileSystemConfigBuilder.getInstance().setConnectTimeout(options, Duration.ofSeconds(5));
                        }
                    }
                    """
                )
              )
            );
        }
    }
}
