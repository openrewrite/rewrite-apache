/*
 * Copyright 2025 the original author or authors.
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
package org.openrewrite.apache.httpclient5;

import org.junit.jupiter.api.Test;
import org.openrewrite.DocumentExample;
import org.openrewrite.InMemoryExecutionContext;
import org.openrewrite.java.JavaParser;
import org.openrewrite.test.RecipeQualityValidation;
import org.openrewrite.test.RecipeSpec;
import org.openrewrite.test.RewriteTest;

import static org.openrewrite.java.Assertions.java;

class MigrateSSLConnectionSocketFactoryTest implements RewriteTest {
    @Override
    public void defaults(RecipeSpec spec) {
        spec.parser(JavaParser.fromJavaVersion()
            .classpathFromResources(new InMemoryExecutionContext(),
              "httpclient-4",
              "httpcore-4",
              "httpclient5",
              "httpcore5"))
          .recipeFromResources("org.openrewrite.apache.httpclient5.UpgradeApacheHttpClient_5");
    }

    @DocumentExample
    @Test
    void migratesToDefaultClientTlsStrategy() {
        rewriteRun(
          //language=java
          java(
            """
              import javax.net.ssl.SSLContext;

              import org.apache.http.conn.ssl.SSLConnectionSocketFactory;
              import org.apache.http.impl.client.HttpClients;
              import org.apache.http.ssl.SSLContexts;

              class HttpClientManager {
                  void create() {
                      SSLContext sslContext = SSLContexts.createDefault();
                      SSLConnectionSocketFactory sslConnectionSocketFactory = new SSLConnectionSocketFactory(sslContext);
                      HttpClients.custom().setSSLSocketFactory(sslConnectionSocketFactory).build();
                  }
              }
              """,
            """
              import javax.net.ssl.SSLContext;

              import org.apache.hc.client5.http.impl.classic.HttpClients;
              import org.apache.hc.client5.http.impl.io.PoolingHttpClientConnectionManagerBuilder;
              import org.apache.hc.client5.http.io.HttpClientConnectionManager;
              import org.apache.hc.client5.http.ssl.DefaultClientTlsStrategy;
              import org.apache.hc.client5.http.ssl.TlsSocketStrategy;
              import org.apache.hc.core5.ssl.SSLContexts;

              class HttpClientManager {
                  void create() {
                      SSLContext sslContext = SSLContexts.createDefault();
                      TlsSocketStrategy tlsSocketStrategy = new DefaultClientTlsStrategy(sslContext);
                      HttpClientConnectionManager cm = PoolingHttpClientConnectionManagerBuilder.create().setTlsSocketStrategy(tlsSocketStrategy).build();
                      HttpClients.custom().setConnectionManager(cm).build();
                  }
              }
              """
          )
        );
    }

    @Test
    void replacesHttpClient4SSLConnectionSocketFactory() {
        rewriteRun(
          //language=java
          java(
            """
              import org.apache.http.conn.ssl.SSLConnectionSocketFactory;

              import javax.net.ssl.SSLContext;

              class HttpClientManager {
                  void create(SSLContext sslContext) {
                      SSLConnectionSocketFactory sslConnectionSocketFactory = new SSLConnectionSocketFactory(sslContext);
                  }
              }
              """,
            """
              import org.apache.hc.client5.http.ssl.DefaultClientTlsStrategy;
              import org.apache.hc.client5.http.ssl.TlsSocketStrategy;

              import javax.net.ssl.SSLContext;

              class HttpClientManager {
                  void create(SSLContext sslContext) {
                      TlsSocketStrategy tlsSocketStrategy = new DefaultClientTlsStrategy(sslContext);
                  }
              }
              """
          )
        );
    }

    @Test
    void replacesHttpClient5DeprecatedSSLConnectionSocketFactory() {
        rewriteRun(
          //language=java
          java(
            """
              import org.apache.hc.client5.http.ssl.SSLConnectionSocketFactory;

              import javax.net.ssl.SSLContext;

              class HttpClientManager {
                  void create(SSLContext sslContext) {
                      SSLConnectionSocketFactory sslConnectionSocketFactory = new SSLConnectionSocketFactory(sslContext);
                  }
              }
              """,
            """
              import org.apache.hc.client5.http.ssl.DefaultClientTlsStrategy;
              import org.apache.hc.client5.http.ssl.TlsSocketStrategy;

              import javax.net.ssl.SSLContext;

              class HttpClientManager {
                  void create(SSLContext sslContext) {
                      TlsSocketStrategy tlsSocketStrategy = new DefaultClientTlsStrategy(sslContext);
                  }
              }
              """
          )
        );
    }

    @Test
    void alreadyUsesTlsSocketStrategy() {
        rewriteRun(
          //language=java
          java(
            """
              import javax.net.ssl.SSLContext;

              import org.apache.hc.client5.http.impl.classic.HttpClients;
              import org.apache.hc.client5.http.impl.io.PoolingHttpClientConnectionManagerBuilder;
              import org.apache.hc.client5.http.io.HttpClientConnectionManager;
              import org.apache.hc.client5.http.ssl.DefaultClientTlsStrategy;
              import org.apache.hc.client5.http.ssl.TlsSocketStrategy;
              import org.apache.hc.core5.ssl.SSLContexts;

              class HttpClientManager {
                  void create() {
                      SSLContext sslContext = SSLContexts.createDefault();
                      TlsSocketStrategy tlsSocketStrategy = new DefaultClientTlsStrategy(sslContext);
                      HttpClientConnectionManager cm = PoolingHttpClientConnectionManagerBuilder.create().setTlsSocketStrategy(tlsSocketStrategy).build();
                      HttpClients.custom().setConnectionManager(cm).build();
                  }
              }
              """
          )
        );
    }

    @Test
    void multipleConstructorArgsWithSetSSLSocketFactory() {
        // This test verifies that when SSLConnectionSocketFactory is created with SSLContext and HostnameVerifier,
        // the recipe fully migrates to DefaultClientTlsStrategy with connection manager setup.
        rewriteRun(
          //language=java
          java(
            """
              import javax.net.ssl.HostnameVerifier;
              import javax.net.ssl.SSLContext;

              import org.apache.http.conn.ssl.SSLConnectionSocketFactory;
              import org.apache.http.impl.client.HttpClients;
              import org.apache.http.ssl.SSLContexts;

              class HttpClientManager {
                  void create() {
                      SSLContext sslContext = SSLContexts.createDefault();
                      HostnameVerifier customHostnameVerifier = (hostname, session) -> true;
                      SSLConnectionSocketFactory sslConnectionSocketFactory = new SSLConnectionSocketFactory(sslContext, customHostnameVerifier);
                      HttpClients.custom().setSSLSocketFactory(sslConnectionSocketFactory).build();
                  }
              }
              """,
            """
              import javax.net.ssl.HostnameVerifier;
              import javax.net.ssl.SSLContext;

              import org.apache.hc.client5.http.impl.classic.HttpClients;
              import org.apache.hc.client5.http.impl.io.PoolingHttpClientConnectionManagerBuilder;
              import org.apache.hc.client5.http.io.HttpClientConnectionManager;
              import org.apache.hc.client5.http.ssl.DefaultClientTlsStrategy;
              import org.apache.hc.client5.http.ssl.TlsSocketStrategy;
              import org.apache.hc.core5.ssl.SSLContexts;

              class HttpClientManager {
                  void create() {
                      SSLContext sslContext = SSLContexts.createDefault();
                      HostnameVerifier customHostnameVerifier = (hostname, session) -> true;
                      TlsSocketStrategy tlsSocketStrategy = new DefaultClientTlsStrategy(sslContext, customHostnameVerifier);
                      HttpClientConnectionManager cm = PoolingHttpClientConnectionManagerBuilder.create().setTlsSocketStrategy(tlsSocketStrategy).build();
                      HttpClients.custom().setConnectionManager(cm).build();
                  }
              }
              """
          )
        );
    }

    @Test
    void migratesInsideTryBlock() {
        rewriteRun(
          //language=java
          java(
            """
              import javax.net.ssl.SSLContext;

              import org.apache.http.conn.ssl.SSLConnectionSocketFactory;
              import org.apache.http.impl.client.HttpClients;
              import org.apache.http.ssl.SSLContexts;

              class HttpClientManager {
                  void create() {
                      try {
                          SSLContext sslContext = SSLContexts.createDefault();
                          SSLConnectionSocketFactory sslConnectionSocketFactory = new SSLConnectionSocketFactory(sslContext);
                          HttpClients.custom().setSSLSocketFactory(sslConnectionSocketFactory).build();
                      } catch (Exception e) {
                      }
                  }
              }
              """,
            """
              import javax.net.ssl.SSLContext;

              import org.apache.hc.client5.http.impl.classic.HttpClients;
              import org.apache.hc.client5.http.impl.io.PoolingHttpClientConnectionManagerBuilder;
              import org.apache.hc.client5.http.io.HttpClientConnectionManager;
              import org.apache.hc.client5.http.ssl.DefaultClientTlsStrategy;
              import org.apache.hc.client5.http.ssl.TlsSocketStrategy;
              import org.apache.hc.core5.ssl.SSLContexts;

              class HttpClientManager {
                  void create() {
                      try {
                          SSLContext sslContext = SSLContexts.createDefault();
                          TlsSocketStrategy tlsSocketStrategy = new DefaultClientTlsStrategy(sslContext);
                          HttpClientConnectionManager cm = PoolingHttpClientConnectionManagerBuilder.create().setTlsSocketStrategy(tlsSocketStrategy).build();
                          HttpClients.custom().setConnectionManager(cm).build();
                      } catch (Exception e) {
                      }
                  }
              }
              """
          )
        );
    }

    @Test
    void migratesInsideIfBlock() {
        rewriteRun(
          //language=java
          java(
            """
              import javax.net.ssl.SSLContext;

              import org.apache.http.conn.ssl.SSLConnectionSocketFactory;
              import org.apache.http.impl.client.HttpClients;
              import org.apache.http.ssl.SSLContexts;

              class HttpClientManager {
                  void create(boolean secure) {
                      if (secure) {
                          SSLContext sslContext = SSLContexts.createDefault();
                          SSLConnectionSocketFactory sslConnectionSocketFactory = new SSLConnectionSocketFactory(sslContext);
                          HttpClients.custom().setSSLSocketFactory(sslConnectionSocketFactory).build();
                      }
                  }
              }
              """,
            """
              import javax.net.ssl.SSLContext;

              import org.apache.hc.client5.http.impl.classic.HttpClients;
              import org.apache.hc.client5.http.impl.io.PoolingHttpClientConnectionManagerBuilder;
              import org.apache.hc.client5.http.io.HttpClientConnectionManager;
              import org.apache.hc.client5.http.ssl.DefaultClientTlsStrategy;
              import org.apache.hc.client5.http.ssl.TlsSocketStrategy;
              import org.apache.hc.core5.ssl.SSLContexts;

              class HttpClientManager {
                  void create(boolean secure) {
                      if (secure) {
                          SSLContext sslContext = SSLContexts.createDefault();
                          TlsSocketStrategy tlsSocketStrategy = new DefaultClientTlsStrategy(sslContext);
                          HttpClientConnectionManager cm = PoolingHttpClientConnectionManagerBuilder.create().setTlsSocketStrategy(tlsSocketStrategy).build();
                          HttpClients.custom().setConnectionManager(cm).build();
                      }
                  }
              }
              """
          )
        );
    }

    @Test
    void doesNotAddConnectionManagerWhenStrategyIsInLambdaAndBuilderOutside() {
        rewriteRun(
          // Keeps setSSLSocketFactory, which HttpClient 5 removed
          spec -> spec.recipeQualityValidation(RecipeQualityValidation.builder().compilableOutput(false).build()),
          //language=java
          java(
            """
              import javax.net.ssl.SSLContext;

              import org.apache.http.conn.ssl.SSLConnectionSocketFactory;
              import org.apache.http.impl.client.HttpClients;

              class HttpClientManager {
                  void create(SSLContext sslContext, SSLConnectionSocketFactory existing) {
                      Runnable r = () -> {
                          SSLConnectionSocketFactory sslConnectionSocketFactory = new SSLConnectionSocketFactory(sslContext);
                      };
                      HttpClients.custom().setSSLSocketFactory(existing).build();
                  }
              }
              """,
            """
              import javax.net.ssl.SSLContext;

              import org.apache.hc.client5.http.impl.classic.HttpClients;
              import org.apache.hc.client5.http.ssl.DefaultClientTlsStrategy;
              import org.apache.hc.client5.http.ssl.SSLConnectionSocketFactory;
              import org.apache.hc.client5.http.ssl.TlsSocketStrategy;

              class HttpClientManager {
                  void create(SSLContext sslContext, SSLConnectionSocketFactory existing) {
                      Runnable r = () -> {
                          TlsSocketStrategy tlsSocketStrategy = new DefaultClientTlsStrategy(sslContext);
                      };
                      HttpClients.custom().setSSLSocketFactory(existing).build();
                  }
              }
              """
          )
        );
    }

    @Test
    void migratesBuilderInsideLambda() {
        rewriteRun(
          //language=java
          java(
            """
              import java.util.function.Supplier;
              import javax.net.ssl.SSLContext;

              import org.apache.http.conn.ssl.SSLConnectionSocketFactory;
              import org.apache.http.impl.client.CloseableHttpClient;
              import org.apache.http.impl.client.HttpClients;

              class HttpClientManager {
                  Supplier<CloseableHttpClient> create(SSLContext sslContext) {
                      SSLConnectionSocketFactory sslConnectionSocketFactory = new SSLConnectionSocketFactory(sslContext);
                      return () -> HttpClients.custom().setSSLSocketFactory(sslConnectionSocketFactory).build();
                  }
              }
              """,
            """
              import java.util.function.Supplier;
              import javax.net.ssl.SSLContext;

              import org.apache.hc.client5.http.impl.classic.CloseableHttpClient;
              import org.apache.hc.client5.http.impl.classic.HttpClients;
              import org.apache.hc.client5.http.impl.io.PoolingHttpClientConnectionManagerBuilder;
              import org.apache.hc.client5.http.ssl.DefaultClientTlsStrategy;
              import org.apache.hc.client5.http.ssl.TlsSocketStrategy;

              class HttpClientManager {
                  Supplier<CloseableHttpClient> create(SSLContext sslContext) {
                      TlsSocketStrategy tlsSocketStrategy = new DefaultClientTlsStrategy(sslContext);
                      return () -> HttpClients.custom().setConnectionManager(PoolingHttpClientConnectionManagerBuilder.create().setTlsSocketStrategy(tlsSocketStrategy).build()).build();
                  }
              }
              """
          )
        );
    }

    @Test
    void keepsTheFactoryOfEachClient() {
        rewriteRun(
          //language=java
          java(
            """
              import javax.net.ssl.SSLContext;

              import org.apache.http.conn.ssl.SSLConnectionSocketFactory;
              import org.apache.http.impl.client.CloseableHttpClient;
              import org.apache.http.impl.client.HttpClients;

              class HttpClientManager {
                  CloseableHttpClient[] create(SSLContext first, SSLContext second) {
                      SSLConnectionSocketFactory firstFactory = new SSLConnectionSocketFactory(first);
                      SSLConnectionSocketFactory secondFactory = new SSLConnectionSocketFactory(second);
                      CloseableHttpClient a = HttpClients.custom().setSSLSocketFactory(firstFactory).build();
                      CloseableHttpClient b = HttpClients.custom().setSSLSocketFactory(secondFactory).build();
                      return new CloseableHttpClient[]{a, b};
                  }
              }
              """,
            """
              import javax.net.ssl.SSLContext;

              import org.apache.hc.client5.http.impl.classic.CloseableHttpClient;
              import org.apache.hc.client5.http.impl.classic.HttpClients;
              import org.apache.hc.client5.http.impl.io.PoolingHttpClientConnectionManagerBuilder;
              import org.apache.hc.client5.http.io.HttpClientConnectionManager;
              import org.apache.hc.client5.http.ssl.DefaultClientTlsStrategy;
              import org.apache.hc.client5.http.ssl.TlsSocketStrategy;

              class HttpClientManager {
                  CloseableHttpClient[] create(SSLContext first, SSLContext second) {
                      TlsSocketStrategy tlsSocketStrategy = new DefaultClientTlsStrategy(first);
                      HttpClientConnectionManager cm = PoolingHttpClientConnectionManagerBuilder.create().setTlsSocketStrategy(tlsSocketStrategy).build();
                      TlsSocketStrategy tlsSocketStrategy1 = new DefaultClientTlsStrategy(second);
                      CloseableHttpClient a = HttpClients.custom().setConnectionManager(cm).build();
                      CloseableHttpClient b = HttpClients.custom().setConnectionManager(PoolingHttpClientConnectionManagerBuilder.create().setTlsSocketStrategy(tlsSocketStrategy1).build()).build();
                      return new CloseableHttpClient[]{a, b};
                  }
              }
              """
          )
        );
    }

    @Test
    void doesNotShareAConnectionManagerBetweenClients() {
        rewriteRun(
          //language=java
          java(
            """
              import javax.net.ssl.SSLContext;

              import org.apache.http.conn.ssl.SSLConnectionSocketFactory;
              import org.apache.http.impl.client.CloseableHttpClient;
              import org.apache.http.impl.client.HttpClients;

              class HttpClientManager {
                  CloseableHttpClient[] create(SSLContext sslContext) {
                      SSLConnectionSocketFactory factory = new SSLConnectionSocketFactory(sslContext);
                      CloseableHttpClient a = HttpClients.custom().setSSLSocketFactory(factory).build();
                      CloseableHttpClient b = HttpClients.custom().setSSLSocketFactory(factory).build();
                      return new CloseableHttpClient[]{a, b};
                  }
              }
              """,
            """
              import javax.net.ssl.SSLContext;

              import org.apache.hc.client5.http.impl.classic.CloseableHttpClient;
              import org.apache.hc.client5.http.impl.classic.HttpClients;
              import org.apache.hc.client5.http.impl.io.PoolingHttpClientConnectionManagerBuilder;
              import org.apache.hc.client5.http.ssl.DefaultClientTlsStrategy;
              import org.apache.hc.client5.http.ssl.TlsSocketStrategy;

              class HttpClientManager {
                  CloseableHttpClient[] create(SSLContext sslContext) {
                      TlsSocketStrategy tlsSocketStrategy = new DefaultClientTlsStrategy(sslContext);
                      CloseableHttpClient a = HttpClients.custom().setConnectionManager(PoolingHttpClientConnectionManagerBuilder.create().setTlsSocketStrategy(tlsSocketStrategy).build()).build();
                      CloseableHttpClient b = HttpClients.custom().setConnectionManager(PoolingHttpClientConnectionManagerBuilder.create().setTlsSocketStrategy(tlsSocketStrategy).build()).build();
                      return new CloseableHttpClient[]{a, b};
                  }
              }
              """
          )
        );
    }

    @Test
    void doesNotUseTheConnectionManagerOfAnotherClient() {
        rewriteRun(
          //language=java
          java(
            """
              import javax.net.ssl.SSLContext;

              import org.apache.http.conn.HttpClientConnectionManager;
              import org.apache.http.conn.ssl.SSLConnectionSocketFactory;
              import org.apache.http.impl.client.CloseableHttpClient;
              import org.apache.http.impl.client.HttpClients;

              class HttpClientManager {
                  CloseableHttpClient[] create(SSLContext sslContext, HttpClientConnectionManager pool) {
                      HttpClientConnectionManager cm = pool;
                      CloseableHttpClient a = HttpClients.custom().setConnectionManager(cm).build();
                      SSLConnectionSocketFactory factory = new SSLConnectionSocketFactory(sslContext);
                      CloseableHttpClient b = HttpClients.custom().setSSLSocketFactory(factory).build();
                      return new CloseableHttpClient[]{a, b};
                  }
              }
              """,
            """
              import javax.net.ssl.SSLContext;
              import org.apache.hc.client5.http.impl.io.PoolingHttpClientConnectionManagerBuilder;
              import org.apache.hc.client5.http.io.HttpClientConnectionManager;
              import org.apache.hc.client5.http.ssl.DefaultClientTlsStrategy;
              import org.apache.hc.client5.http.ssl.TlsSocketStrategy;
              import org.apache.hc.client5.http.impl.classic.CloseableHttpClient;
              import org.apache.hc.client5.http.impl.classic.HttpClients;

              class HttpClientManager {
                  CloseableHttpClient[] create(SSLContext sslContext, HttpClientConnectionManager pool) {
                      HttpClientConnectionManager cm = pool;
                      CloseableHttpClient a = HttpClients.custom().setConnectionManager(cm).build();
                      TlsSocketStrategy tlsSocketStrategy = new DefaultClientTlsStrategy(sslContext);
                      CloseableHttpClient b = HttpClients.custom().setConnectionManager(PoolingHttpClientConnectionManagerBuilder.create().setTlsSocketStrategy(tlsSocketStrategy).build()).build();
                      return new CloseableHttpClient[]{a, b};
                  }
              }
              """
          )
        );
    }

    @Test
    void keepsAFactoryItDoesNotMigrate() {
        rewriteRun(
          // Keeps setSSLSocketFactory, which HttpClient 5 removed
          spec -> spec.recipeQualityValidation(RecipeQualityValidation.builder().compilableOutput(false).build()),
          //language=java
          java(
            """
              import javax.net.ssl.SSLContext;

              import org.apache.http.conn.ssl.SSLConnectionSocketFactory;
              import org.apache.http.impl.client.CloseableHttpClient;
              import org.apache.http.impl.client.HttpClients;

              class HttpClientManager {
                  CloseableHttpClient[] create(SSLContext sslContext, SSLConnectionSocketFactory given) {
                      SSLConnectionSocketFactory factory = new SSLConnectionSocketFactory(sslContext);
                      CloseableHttpClient a = HttpClients.custom().setSSLSocketFactory(factory).build();
                      CloseableHttpClient b = HttpClients.custom().setSSLSocketFactory(given).build();
                      return new CloseableHttpClient[]{a, b};
                  }
              }
              """,
            """
              import javax.net.ssl.SSLContext;

              import org.apache.hc.client5.http.impl.classic.CloseableHttpClient;
              import org.apache.hc.client5.http.impl.classic.HttpClients;
              import org.apache.hc.client5.http.impl.io.PoolingHttpClientConnectionManagerBuilder;
              import org.apache.hc.client5.http.io.HttpClientConnectionManager;
              import org.apache.hc.client5.http.ssl.DefaultClientTlsStrategy;
              import org.apache.hc.client5.http.ssl.SSLConnectionSocketFactory;
              import org.apache.hc.client5.http.ssl.TlsSocketStrategy;

              class HttpClientManager {
                  CloseableHttpClient[] create(SSLContext sslContext, SSLConnectionSocketFactory given) {
                      TlsSocketStrategy tlsSocketStrategy = new DefaultClientTlsStrategy(sslContext);
                      HttpClientConnectionManager cm = PoolingHttpClientConnectionManagerBuilder.create().setTlsSocketStrategy(tlsSocketStrategy).build();
                      CloseableHttpClient a = HttpClients.custom().setConnectionManager(cm).build();
                      CloseableHttpClient b = HttpClients.custom().setSSLSocketFactory(given).build();
                      return new CloseableHttpClient[]{a, b};
                  }
              }
              """
          )
        );
    }

    @Test
    void addsConnectionManagerWhenExistingOneHasDifferentName() {
        rewriteRun(
          //language=java
          java(
            """
              import javax.net.ssl.SSLContext;

              import org.apache.hc.client5.http.io.HttpClientConnectionManager;
              import org.apache.http.conn.ssl.SSLConnectionSocketFactory;
              import org.apache.http.impl.client.HttpClients;

              class HttpClientManager {
                  void create(SSLContext sslContext, HttpClientConnectionManager pool, boolean secure) {
                      HttpClientConnectionManager connectionManager = pool;
                      if (secure) {
                          SSLConnectionSocketFactory sslConnectionSocketFactory = new SSLConnectionSocketFactory(sslContext);
                          HttpClients.custom().setSSLSocketFactory(sslConnectionSocketFactory).build();
                      }
                  }
              }
              """,
            """
              import javax.net.ssl.SSLContext;
              import org.apache.hc.client5.http.impl.io.PoolingHttpClientConnectionManagerBuilder;
              import org.apache.hc.client5.http.io.HttpClientConnectionManager;
              import org.apache.hc.client5.http.ssl.DefaultClientTlsStrategy;
              import org.apache.hc.client5.http.ssl.TlsSocketStrategy;
              import org.apache.hc.client5.http.impl.classic.HttpClients;

              class HttpClientManager {
                  void create(SSLContext sslContext, HttpClientConnectionManager pool, boolean secure) {
                      HttpClientConnectionManager connectionManager = pool;
                      if (secure) {
                          TlsSocketStrategy tlsSocketStrategy = new DefaultClientTlsStrategy(sslContext);
                          HttpClientConnectionManager cm = PoolingHttpClientConnectionManagerBuilder.create().setTlsSocketStrategy(tlsSocketStrategy).build();
                          HttpClients.custom().setConnectionManager(cm).build();
                      }
                  }
              }
              """
          )
        );
    }

    @Test
    void ignoresConnectionManagerDeclaredAfterNestedBlock() {
        rewriteRun(
          //language=java
          java(
            """
              import javax.net.ssl.SSLContext;

              import org.apache.hc.client5.http.io.HttpClientConnectionManager;
              import org.apache.http.conn.ssl.SSLConnectionSocketFactory;
              import org.apache.http.impl.client.HttpClients;

              class HttpClientManager {
                  void create(SSLContext sslContext, HttpClientConnectionManager pool, boolean secure) {
                      if (secure) {
                          SSLConnectionSocketFactory sslConnectionSocketFactory = new SSLConnectionSocketFactory(sslContext);
                          HttpClients.custom().setSSLSocketFactory(sslConnectionSocketFactory).build();
                      }
                      HttpClientConnectionManager cm = pool;
                  }
              }
              """,
            """
              import javax.net.ssl.SSLContext;
              import org.apache.hc.client5.http.impl.io.PoolingHttpClientConnectionManagerBuilder;
              import org.apache.hc.client5.http.io.HttpClientConnectionManager;
              import org.apache.hc.client5.http.ssl.DefaultClientTlsStrategy;
              import org.apache.hc.client5.http.ssl.TlsSocketStrategy;
              import org.apache.hc.client5.http.impl.classic.HttpClients;

              class HttpClientManager {
                  void create(SSLContext sslContext, HttpClientConnectionManager pool, boolean secure) {
                      if (secure) {
                          TlsSocketStrategy tlsSocketStrategy = new DefaultClientTlsStrategy(sslContext);
                          HttpClientConnectionManager cm = PoolingHttpClientConnectionManagerBuilder.create().setTlsSocketStrategy(tlsSocketStrategy).build();
                          HttpClients.custom().setConnectionManager(cm).build();
                      }
                      HttpClientConnectionManager cm = pool;
                  }
              }
              """
          )
        );
    }

    @Test
    void replaceAllowAllHostnameVerifier() {
        rewriteRun(
          // ChangePackage and ChangeType keep HttpClient 4's members on the types they rename
          spec -> spec.recipeQualityValidation(RecipeQualityValidation.builder().parserTypedTrees(false).build()),
          //language=java
          java(
            """
              import javax.net.ssl.SSLContext;

              import org.apache.http.conn.ssl.SSLConnectionSocketFactory;

              class A {
                  SSLConnectionSocketFactory socketFactory(SSLContext sslContext) {
                      return new SSLConnectionSocketFactory(sslContext, SSLConnectionSocketFactory.ALLOW_ALL_HOSTNAME_VERIFIER);
                  }
              }
              """,
            """
              import javax.net.ssl.SSLContext;

              import org.apache.hc.client5.http.ssl.NoopHostnameVerifier;
              import org.apache.hc.client5.http.ssl.SSLConnectionSocketFactory;

              class A {
                  SSLConnectionSocketFactory socketFactory(SSLContext sslContext) {
                      return new SSLConnectionSocketFactory(sslContext, NoopHostnameVerifier.INSTANCE);
                  }
              }
              """
          )
        );
    }

    @Test
    void keepsTheDeclarationOfAVariableUsedElsewhere() {
        rewriteRun(
          //language=java
          java(
            """
              import org.apache.http.config.Registry;
              import org.apache.http.config.RegistryBuilder;
              import org.apache.http.conn.socket.ConnectionSocketFactory;
              import org.apache.http.conn.ssl.SSLConnectionSocketFactory;

              import javax.net.ssl.SSLContext;

              class HttpClientManager {
                  Registry<ConnectionSocketFactory> create(SSLContext sslContext) {
                      SSLConnectionSocketFactory sslConnectionSocketFactory = new SSLConnectionSocketFactory(sslContext);
                      return RegistryBuilder.<ConnectionSocketFactory>create().register("https", sslConnectionSocketFactory).build();
                  }
              }
              """,
            """
              import org.apache.hc.client5.http.ssl.SSLConnectionSocketFactory;
              import org.apache.hc.core5.http.config.Registry;
              import org.apache.hc.core5.http.config.RegistryBuilder;
              import org.apache.hc.client5.http.socket.ConnectionSocketFactory;

              import javax.net.ssl.SSLContext;

              class HttpClientManager {
                  Registry<ConnectionSocketFactory> create(SSLContext sslContext) {
                      SSLConnectionSocketFactory sslConnectionSocketFactory = new SSLConnectionSocketFactory(sslContext);
                      return RegistryBuilder.<ConnectionSocketFactory>create().register("https", sslConnectionSocketFactory).build();
                  }
              }
              """
          )
        );
    }

    @Test
    void keepsTheDeclarationOfAField() {
        rewriteRun(
          //language=java
          java(
            """
              import org.apache.http.conn.ssl.SSLConnectionSocketFactory;
              import org.apache.http.ssl.SSLContexts;

              class HttpClientManager {
                  private final SSLConnectionSocketFactory socketFactory = new SSLConnectionSocketFactory(SSLContexts.createDefault());

                  SSLConnectionSocketFactory get() {
                      return socketFactory;
                  }
              }
              """,
            """
              import org.apache.hc.client5.http.ssl.SSLConnectionSocketFactory;
              import org.apache.hc.core5.ssl.SSLContexts;

              class HttpClientManager {
                  private final SSLConnectionSocketFactory socketFactory = new SSLConnectionSocketFactory(SSLContexts.createDefault());

                  SSLConnectionSocketFactory get() {
                      return socketFactory;
                  }
              }
              """
          )
        );
    }
}
