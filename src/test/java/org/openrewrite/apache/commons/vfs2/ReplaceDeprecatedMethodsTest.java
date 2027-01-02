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

    @DocumentExample
    @Test
    void replacementsFromEachVersion() {
        rewriteRun(
          mavenProject("app",
            pomXml(
              """
                <project>
                    <groupId>com.example</groupId>
                    <artifactId>app</artifactId>
                    <version>1</version>
                    <dependencies>
                        <dependency>
                            <groupId>org.apache.commons</groupId>
                            <artifactId>commons-vfs2</artifactId>
                            <version>2.10.0</version>
                        </dependency>
                    </dependencies>
                </project>
                """
            ),
            java(
              """
                import org.apache.commons.vfs2.FileChangeEvent;
                import org.apache.commons.vfs2.FileFilter;
                import org.apache.commons.vfs2.FileSystemOptions;
                import org.apache.commons.vfs2.FileUtil;
                import org.apache.commons.vfs2.filter.TrueFileFilter;
                import org.apache.commons.vfs2.provider.ftp.FtpFileSystemConfigBuilder;

                import java.io.IOException;

                class Test {
                    FileFilter all = TrueFileFilter.TRUE;

                    byte[] changed(FileChangeEvent event, FileSystemOptions options) throws IOException {
                        FtpFileSystemConfigBuilder.getInstance().setConnectTimeout(options, 5000);
                        return FileUtil.getContent(event.getFile());
                    }
                }
                """,
              """
                import org.apache.commons.vfs2.FileChangeEvent;
                import org.apache.commons.vfs2.FileFilter;
                import org.apache.commons.vfs2.FileSystemOptions;
                import org.apache.commons.vfs2.filter.TrueFileFilter;
                import org.apache.commons.vfs2.provider.ftp.FtpFileSystemConfigBuilder;
                import org.apache.commons.vfs2.util.FileObjectUtils;

                import java.io.IOException;
                import java.time.Duration;

                class Test {
                    FileFilter all = TrueFileFilter.INSTANCE;

                    byte[] changed(FileChangeEvent event, FileSystemOptions options) throws IOException {
                        FtpFileSystemConfigBuilder.getInstance().setConnectTimeout(options, Duration.ofMillis(5000));
                        return FileObjectUtils.getContentAsByteArray(event.getFileObject());
                    }
                }
                """
            )
          )
        );
    }

    @Nested
    class Version2_5 {
        @Test
        void getFile() {
            rewriteRun(
              mavenProject("app",
                pomXml(
                  """
                    <project>
                        <groupId>com.example</groupId>
                        <artifactId>app</artifactId>
                        <version>1</version>
                        <dependencies>
                            <dependency>
                                <groupId>org.apache.commons</groupId>
                                <artifactId>commons-vfs2</artifactId>
                                <version>2.5.0</version>
                            </dependency>
                        </dependencies>
                    </project>
                    """
                ),
                java(
                  """
                    import org.apache.commons.vfs2.FileChangeEvent;
                    import org.apache.commons.vfs2.FileObject;

                    class Test {
                        FileObject changed(FileChangeEvent event) {
                            return event.getFile();
                        }
                    }
                    """,
                  """
                    import org.apache.commons.vfs2.FileChangeEvent;
                    import org.apache.commons.vfs2.FileObject;

                    class Test {
                        FileObject changed(FileChangeEvent event) {
                            return event.getFileObject();
                        }
                    }
                    """
                )
              )
            );
        }

        @Test
        void getFileInheritedBySubclass() {
            rewriteRun(
              mavenProject("app",
                pomXml(
                  """
                    <project>
                        <groupId>com.example</groupId>
                        <artifactId>app</artifactId>
                        <version>1</version>
                        <dependencies>
                            <dependency>
                                <groupId>org.apache.commons</groupId>
                                <artifactId>commons-vfs2</artifactId>
                                <version>2.5.0</version>
                            </dependency>
                        </dependencies>
                    </project>
                    """
                ),
                java(
                  """
                    import org.apache.commons.vfs2.FileObject;
                    import org.apache.commons.vfs2.events.ChangedEvent;

                    class Test {
                        FileObject changed(ChangedEvent event) {
                            return event.getFile();
                        }
                    }
                    """,
                  """
                    import org.apache.commons.vfs2.FileObject;
                    import org.apache.commons.vfs2.events.ChangedEvent;

                    class Test {
                        FileObject changed(ChangedEvent event) {
                            return event.getFileObject();
                        }
                    }
                    """
                )
              )
            );
        }

        @Test
        void noChangeBefore25() {
            rewriteRun(
              mavenProject("app",
                pomXml(
                  """
                    <project>
                        <groupId>com.example</groupId>
                        <artifactId>app</artifactId>
                        <version>1</version>
                        <dependencies>
                            <dependency>
                                <groupId>org.apache.commons</groupId>
                                <artifactId>commons-vfs2</artifactId>
                                <version>2.4.1</version>
                            </dependency>
                        </dependencies>
                    </project>
                    """
                ),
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
    }

    @Nested
    class Version2_6 {
        @Test
        void fileUtil() {
            rewriteRun(
              mavenProject("app",
                pomXml(
                  """
                    <project>
                        <groupId>com.example</groupId>
                        <artifactId>app</artifactId>
                        <version>1</version>
                        <dependencies>
                            <dependency>
                                <groupId>org.apache.commons</groupId>
                                <artifactId>commons-vfs2</artifactId>
                                <version>2.6.0</version>
                            </dependency>
                        </dependencies>
                    </project>
                    """
                ),
                java(
                  """
                    import org.apache.commons.vfs2.FileObject;
                    import org.apache.commons.vfs2.FileUtil;

                    import java.io.IOException;
                    import java.io.OutputStream;

                    class Test {
                        byte[] copy(FileObject file, FileObject target, OutputStream out) throws IOException {
                            FileUtil.copyContent(file, target);
                            FileUtil.writeContent(file, out);
                            return FileUtil.getContent(file);
                        }
                    }
                    """,
                  """
                    import org.apache.commons.vfs2.FileObject;
                    import org.apache.commons.vfs2.util.FileObjectUtils;

                    import java.io.IOException;
                    import java.io.OutputStream;

                    class Test {
                        byte[] copy(FileObject file, FileObject target, OutputStream out) throws IOException {
                            FileObjectUtils.writeContent(file, target);
                            FileObjectUtils.writeContent(file, out);
                            return FileObjectUtils.getContentAsByteArray(file);
                        }
                    }
                    """
                )
              )
            );
        }

        @Test
        void staticImport() {
            rewriteRun(
              mavenProject("app",
                pomXml(
                  """
                    <project>
                        <groupId>com.example</groupId>
                        <artifactId>app</artifactId>
                        <version>1</version>
                        <dependencies>
                            <dependency>
                                <groupId>org.apache.commons</groupId>
                                <artifactId>commons-vfs2</artifactId>
                                <version>2.6.0</version>
                            </dependency>
                        </dependencies>
                    </project>
                    """
                ),
                java(
                  """
                    import org.apache.commons.vfs2.FileObject;

                    import java.io.IOException;

                    import static org.apache.commons.vfs2.FileUtil.getContent;

                    class Test {
                        byte[] read(FileObject file) throws IOException {
                            return getContent(file);
                        }
                    }
                    """,
                  """
                    import org.apache.commons.vfs2.FileObject;
                    import org.apache.commons.vfs2.util.FileObjectUtils;

                    import java.io.IOException;

                    class Test {
                        byte[] read(FileObject file) throws IOException {
                            return FileObjectUtils.getContentAsByteArray(file);
                        }
                    }
                    """
                )
              )
            );
        }

        @Test
        void noChangeBefore26() {
            rewriteRun(
              mavenProject("app",
                pomXml(
                  """
                    <project>
                        <groupId>com.example</groupId>
                        <artifactId>app</artifactId>
                        <version>1</version>
                        <dependencies>
                            <dependency>
                                <groupId>org.apache.commons</groupId>
                                <artifactId>commons-vfs2</artifactId>
                                <version>2.5.0</version>
                            </dependency>
                        </dependencies>
                    </project>
                    """
                ),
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
    }

    @Nested
    class Version2_8 {
        @Test
        void timeouts() {
            rewriteRun(
              mavenProject("app",
                pomXml(
                  """
                    <project>
                        <groupId>com.example</groupId>
                        <artifactId>app</artifactId>
                        <version>1</version>
                        <dependencies>
                            <dependency>
                                <groupId>org.apache.commons</groupId>
                                <artifactId>commons-vfs2</artifactId>
                                <version>2.8.0</version>
                            </dependency>
                        </dependencies>
                    </project>
                    """
                ),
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
        void oneMethodForEachTimeout() {
            rewriteRun(
              mavenProject("app",
                pomXml(
                  """
                    <project>
                        <groupId>com.example</groupId>
                        <artifactId>app</artifactId>
                        <version>1</version>
                        <dependencies>
                            <dependency>
                                <groupId>org.apache.commons</groupId>
                                <artifactId>commons-vfs2</artifactId>
                                <version>2.8.0</version>
                            </dependency>
                        </dependencies>
                    </project>
                    """
                ),
                java(
                  """
                    import org.apache.commons.vfs2.FileSystemOptions;
                    import org.apache.commons.vfs2.provider.ftp.FtpFileSystemConfigBuilder;
                    import org.apache.commons.vfs2.provider.http5.Http5FileSystemConfigBuilder;
                    import org.apache.commons.vfs2.provider.sftp.SftpFileSystemConfigBuilder;

                    class Test {
                        void ftp(FtpFileSystemConfigBuilder ftp, FileSystemOptions options, Integer timeout) {
                            ftp.setConnectTimeout(options, timeout);
                            ftp.setDataTimeout(options, timeout);
                            ftp.setSoTimeout(options, timeout);
                        }

                        void sftp(SftpFileSystemConfigBuilder sftp, FileSystemOptions options, Integer timeout) {
                            sftp.setConnectTimeoutMillis(options, timeout);
                            sftp.setSessionTimeoutMillis(options, timeout);
                        }

                        void http5(Http5FileSystemConfigBuilder http5, FileSystemOptions options, int timeout) {
                            http5.setConnectionTimeout(options, timeout);
                            http5.setSoTimeout(options, timeout);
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
                        void ftp(FtpFileSystemConfigBuilder ftp, FileSystemOptions options, Integer timeout) {
                            ftp.setConnectTimeout(options, Duration.ofMillis(timeout));
                            ftp.setDataTimeout(options, Duration.ofMillis(timeout));
                            ftp.setSoTimeout(options, Duration.ofMillis(timeout));
                        }

                        void sftp(SftpFileSystemConfigBuilder sftp, FileSystemOptions options, Integer timeout) {
                            sftp.setConnectTimeout(options, Duration.ofMillis(timeout));
                            sftp.setSessionTimeout(options, Duration.ofMillis(timeout));
                        }

                        void http5(Http5FileSystemConfigBuilder http5, FileSystemOptions options, int timeout) {
                            http5.setConnectionTimeout(options, Duration.ofMillis(timeout));
                            http5.setSoTimeout(options, Duration.ofMillis(timeout));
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
              mavenProject("app",
                pomXml(
                  """
                    <project>
                        <groupId>com.example</groupId>
                        <artifactId>app</artifactId>
                        <version>1</version>
                        <dependencies>
                            <dependency>
                                <groupId>org.apache.commons</groupId>
                                <artifactId>commons-vfs2</artifactId>
                                <version>2.8.0</version>
                            </dependency>
                        </dependencies>
                    </project>
                    """
                ),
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
                            sftp.setSessionTimeout(options, Duration.ofSeconds(10));
                            return sftp.getSessionTimeoutMillis(options);
                        }
                    }
                    """
                )
              )
            );
        }

        @Test
        void timeoutInheritedBySubclass() {
            rewriteRun(
              mavenProject("app",
                pomXml(
                  """
                    <project>
                        <groupId>com.example</groupId>
                        <artifactId>app</artifactId>
                        <version>1</version>
                        <dependencies>
                            <dependency>
                                <groupId>org.apache.commons</groupId>
                                <artifactId>commons-vfs2</artifactId>
                                <version>2.8.0</version>
                            </dependency>
                        </dependencies>
                    </project>
                    """
                ),
                java(
                  """
                    import org.apache.commons.vfs2.FileSystemOptions;
                    import org.apache.commons.vfs2.provider.ftps.FtpsFileSystemConfigBuilder;

                    class Test {
                        void configure(FileSystemOptions options) {
                            FtpsFileSystemConfigBuilder.getInstance().setConnectTimeout(options, 5 * 1000);
                        }
                    }
                    """,
                  """
                    import org.apache.commons.vfs2.FileSystemOptions;
                    import org.apache.commons.vfs2.provider.ftps.FtpsFileSystemConfigBuilder;

                    import java.time.Duration;

                    class Test {
                        void configure(FileSystemOptions options) {
                            FtpsFileSystemConfigBuilder.getInstance().setConnectTimeout(options, Duration.ofMillis(5 * 1000));
                        }
                    }
                    """
                )
              )
            );
        }

        @Test
        void noChangeBefore28() {
            rewriteRun(
              mavenProject("app",
                pomXml(
                  """
                    <project>
                        <groupId>com.example</groupId>
                        <artifactId>app</artifactId>
                        <version>1</version>
                        <dependencies>
                            <dependency>
                                <groupId>org.apache.commons</groupId>
                                <artifactId>commons-vfs2</artifactId>
                                <version>2.7.0</version>
                            </dependency>
                        </dependencies>
                    </project>
                    """
                ),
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
        void alreadyMigrated() {
            rewriteRun(
              mavenProject("app",
                pomXml(
                  """
                    <project>
                        <groupId>com.example</groupId>
                        <artifactId>app</artifactId>
                        <version>1</version>
                        <dependencies>
                            <dependency>
                                <groupId>org.apache.commons</groupId>
                                <artifactId>commons-vfs2</artifactId>
                                <version>2.8.0</version>
                            </dependency>
                        </dependencies>
                    </project>
                    """
                ),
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

    @Nested
    class Version2_10 {
        @Test
        void fileFilters() {
            rewriteRun(
              mavenProject("app",
                pomXml(
                  """
                    <project>
                        <groupId>com.example</groupId>
                        <artifactId>app</artifactId>
                        <version>1</version>
                        <dependencies>
                            <dependency>
                                <groupId>org.apache.commons</groupId>
                                <artifactId>commons-vfs2</artifactId>
                                <version>2.10.0</version>
                            </dependency>
                        </dependencies>
                    </project>
                    """
                ),
                java(
                  """
                    import org.apache.commons.vfs2.FileFilter;
                    import org.apache.commons.vfs2.filter.FalseFileFilter;
                    import org.apache.commons.vfs2.filter.TrueFileFilter;

                    class Test {
                        FileFilter all = TrueFileFilter.TRUE;
                        FileFilter none = FalseFileFilter.FALSE;
                    }
                    """,
                  """
                    import org.apache.commons.vfs2.FileFilter;
                    import org.apache.commons.vfs2.filter.FalseFileFilter;
                    import org.apache.commons.vfs2.filter.TrueFileFilter;

                    class Test {
                        FileFilter all = TrueFileFilter.INSTANCE;
                        FileFilter none = FalseFileFilter.INSTANCE;
                    }
                    """
                )
              )
            );
        }

        @Test
        void staticImport() {
            rewriteRun(
              mavenProject("app",
                pomXml(
                  """
                    <project>
                        <groupId>com.example</groupId>
                        <artifactId>app</artifactId>
                        <version>1</version>
                        <dependencies>
                            <dependency>
                                <groupId>org.apache.commons</groupId>
                                <artifactId>commons-vfs2</artifactId>
                                <version>2.10.0</version>
                            </dependency>
                        </dependencies>
                    </project>
                    """
                ),
                java(
                  """
                    import org.apache.commons.vfs2.FileFilter;

                    import static org.apache.commons.vfs2.filter.TrueFileFilter.TRUE;

                    class Test {
                        FileFilter all = TRUE;
                    }
                    """,
                  """
                    import org.apache.commons.vfs2.FileFilter;

                    import static org.apache.commons.vfs2.filter.TrueFileFilter.INSTANCE;

                    class Test {
                        FileFilter all = INSTANCE;
                    }
                    """
                )
              )
            );
        }

        @Test
        void passphrase() {
            rewriteRun(
              mavenProject("app",
                pomXml(
                  """
                    <project>
                        <groupId>com.example</groupId>
                        <artifactId>app</artifactId>
                        <version>1</version>
                        <dependencies>
                            <dependency>
                                <groupId>org.apache.commons</groupId>
                                <artifactId>commons-vfs2</artifactId>
                                <version>2.10.0</version>
                            </dependency>
                        </dependencies>
                    </project>
                    """
                ),
                java(
                  """
                    import org.apache.commons.vfs2.provider.sftp.BytesIdentityInfo;
                    import org.apache.commons.vfs2.provider.sftp.IdentityInfo;

                    class Test {
                        byte[] passphrase(IdentityInfo identity) {
                            return identity.getPassPhrase();
                        }

                        byte[] passphrase(BytesIdentityInfo identity) {
                            return identity.getPassPhrase();
                        }
                    }
                    """,
                  """
                    import org.apache.commons.vfs2.provider.sftp.BytesIdentityInfo;
                    import org.apache.commons.vfs2.provider.sftp.IdentityInfo;

                    class Test {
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
        void noChangeBefore210() {
            rewriteRun(
              mavenProject("app",
                pomXml(
                  """
                    <project>
                        <groupId>com.example</groupId>
                        <artifactId>app</artifactId>
                        <version>1</version>
                        <dependencies>
                            <dependency>
                                <groupId>org.apache.commons</groupId>
                                <artifactId>commons-vfs2</artifactId>
                                <version>2.9.0</version>
                            </dependency>
                        </dependencies>
                    </project>
                    """
                ),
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
    }
}
