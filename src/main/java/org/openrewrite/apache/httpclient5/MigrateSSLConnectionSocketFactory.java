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

import lombok.EqualsAndHashCode;
import lombok.RequiredArgsConstructor;
import lombok.Value;
import org.jspecify.annotations.Nullable;
import org.openrewrite.*;
import org.openrewrite.java.JavaIsoVisitor;
import org.openrewrite.java.JavaParser;
import org.openrewrite.java.JavaTemplate;
import org.openrewrite.java.MethodMatcher;
import org.openrewrite.java.search.UsesType;
import org.openrewrite.java.tree.*;

import java.util.HashSet;
import java.util.List;
import java.util.Set;

import static java.util.Objects.requireNonNull;

@EqualsAndHashCode(callSuper = false)
@Value
public class MigrateSSLConnectionSocketFactory extends Recipe {
    private static final String HTTPCLIENT_4_SSL_CONNECTION_SOCKET_FACTORY = "org.apache.http.conn.ssl.SSLConnectionSocketFactory";
    private static final String HTTPCLIENT_5_SSL_CONNECTION_SOCKET_FACTORY = "org.apache.hc.client5.http.ssl.SSLConnectionSocketFactory";
    private static final String DEFAULT_TLS_SOCKET_STRATEGY = "org.apache.hc.client5.http.ssl.DefaultClientTlsStrategy";
    private static final String TLS_SOCKET_STRATEGY = "org.apache.hc.client5.http.ssl.TlsSocketStrategy";
    private static final MethodMatcher SET_SSL_SOCKET_FACTORY = new MethodMatcher(
            "org.apache..*..HttpClientBuilder setSSLSocketFactory(..)");

    private static final String HTTP_CLIENT_BUILDER = "org.apache.hc.client5.http.impl.classic.HttpClientBuilder";
    private static final String HTTP_CLIENT_CONNECTION_MANAGER = "org.apache.hc.client5.http.io.HttpClientConnectionManager";
    private static final String POOLING_HTTP_CLIENT_CONNECTION_MANAGER_BUILDER = "org.apache.hc.client5.http.impl.io.PoolingHttpClientConnectionManagerBuilder";
    private static final String NEW_CONNECTION_MANAGER = "PoolingHttpClientConnectionManagerBuilder.create()" +
            ".setTlsSocketStrategy(#{any(" + TLS_SOCKET_STRATEGY + ")}).build()";
    private static final String CONNECTION_MANAGER_NAME = "cm";
    private static final String STRATEGY_NAME = "tlsSocketStrategy";

    String displayName = "Migrate deprecated `SSLConnectionSocketFactory` to `DefaultClientTlsStrategy`";

    String description = "Migrates usage of the deprecated `org.apache.http.conn.ssl.SSLConnectionSocketFactory` " +
            "to `org.apache.hc.client5.http.ssl.DefaultClientTlsStrategy` with proper connection manager setup.";

    @Override
    public TreeVisitor<?, ExecutionContext> getVisitor() {
        return Preconditions.check(
                Preconditions.or(
                        new UsesType<>(HTTPCLIENT_4_SSL_CONNECTION_SOCKET_FACTORY, false),
                        new UsesType<>(HTTPCLIENT_5_SSL_CONNECTION_SOCKET_FACTORY, false)
                ),
                new JavaIsoVisitor<ExecutionContext>() {
                    @Override
                    public J.Block visitBlock(J.Block block, ExecutionContext ctx) {
                        J.Block b = super.visitBlock(block, ctx);
                        Object parent = getCursor().getParentTreeCursor().getValue();
                        if (parent instanceof J.ClassDeclaration || parent instanceof J.NewClass) {
                            return b;
                        }
                        for (Statement statement : b.getStatements()) {
                            if (isMigratableFactory(statement)) {
                                b = migrateFactory(b, (J.VariableDeclarations) statement, ctx);
                            }
                        }
                        return b;
                    }

                    private J.Block migrateFactory(J.Block block, J.VariableDeclarations factory, ExecutionContext ctx) {
                        String factoryName = factory.getVariables().get(0).getSimpleName();
                        FactoryUses uses = new FactoryUses(factoryName);
                        uses.visit(block, 0);
                        if (uses.unsupported) {
                            return block;
                        }

                        maybeRemoveImport(HTTPCLIENT_4_SSL_CONNECTION_SOCKET_FACTORY);
                        maybeRemoveImport(HTTPCLIENT_5_SSL_CONNECTION_SOCKET_FACTORY);
                        maybeAddImport(TLS_SOCKET_STRATEGY);
                        maybeAddImport(DEFAULT_TLS_SOCKET_STRATEGY);

                        Set<String> taken = namesInScope(block);
                        String strategyName = STRATEGY_NAME;
                        for (int i = 1; taken.contains(strategyName); i++) {
                            strategyName = STRATEGY_NAME + i;
                        }
                        List<Expression> arguments = requireNonNull((J.NewClass) factory.getVariables().get(0).getInitializer()).getArguments();
                        int index = block.getStatements().indexOf(factory);
                        J.Block b = JavaTemplate.builder("TlsSocketStrategy " + strategyName + " = new DefaultClientTlsStrategy(#{any(javax.net.ssl.SSLContext)}" +
                                        (arguments.size() == 2 ? ", #{any(javax.net.ssl.HostnameVerifier)}" : "") + ")")
                                .imports(TLS_SOCKET_STRATEGY, DEFAULT_TLS_SOCKET_STRATEGY)
                                .javaParser(parser(ctx))
                                .build()
                                .apply(updateCursor(block), factory.getCoordinates().replace(), arguments.toArray());
                        if (uses.count == 0) {
                            return b;
                        }
                        maybeAddImport(POOLING_HTTP_CLIENT_CONNECTION_MANAGER_BUILDER);
                        J.VariableDeclarations strategy = (J.VariableDeclarations) b.getStatements().get(index);

                        // A client closes its connection manager, so clients can't share one
                        J.Identifier connectionManager = null;
                        if (uses.count == 1 && !uses.repeated && !taken.contains(CONNECTION_MANAGER_NAME)) {
                            maybeAddImport(HTTP_CLIENT_CONNECTION_MANAGER);
                            b = JavaTemplate.builder("HttpClientConnectionManager " + CONNECTION_MANAGER_NAME + " = " + NEW_CONNECTION_MANAGER + ";")
                                    .imports(HTTP_CLIENT_CONNECTION_MANAGER, POOLING_HTTP_CLIENT_CONNECTION_MANAGER_BUILDER)
                                    .javaParser(parser(ctx))
                                    .build()
                                    .apply(updateCursor(b), strategy.getCoordinates().after(), strategy.getVariables().get(0).getName());
                            connectionManager = ((J.VariableDeclarations) b.getStatements().get(index + 1)).getVariables().get(0).getName();
                        }
                        return (J.Block) new SetConnectionManager(factoryName, strategy.getVariables().get(0).getName(), connectionManager)
                                .visitNonNull(b, ctx, getCursor().getParentOrThrow());
                    }

                    // Names that a variable declared in the block could clash with, or hide from the code of the block
                    private Set<String> namesInScope(J.Block block) {
                        Set<String> names = new JavaIsoVisitor<Set<String>>() {
                            @Override
                            public J.Identifier visitIdentifier(J.Identifier identifier, Set<String> n) {
                                n.add(identifier.getSimpleName());
                                return identifier;
                            }
                        }.reduce(block, new HashSet<>());
                        JavaIsoVisitor<Set<String>> declarations = new JavaIsoVisitor<Set<String>>() {
                            @Override
                            public J.VariableDeclarations.NamedVariable visitVariable(J.VariableDeclarations.NamedVariable variable, Set<String> n) {
                                n.add(variable.getSimpleName());
                                return super.visitVariable(variable, n);
                            }
                        };
                        Object child = getCursor().getValue();
                        for (Cursor c = getCursor().getParentTreeCursor(); !c.isRoot(); c = c.getParentTreeCursor()) {
                            J value = c.getValue();
                            if (value instanceof J.ClassDeclaration) {
                                break;
                            }
                            if (value instanceof J.MethodDeclaration) {
                                declarations.visit(((J.MethodDeclaration) value).getParameters(), names);
                                break;
                            }
                            if (value instanceof J.Block) {
                                for (Statement statement : ((J.Block) value).getStatements()) {
                                    if (statement == child) {
                                        break;
                                    }
                                    if (statement instanceof J.VariableDeclarations) {
                                        declarations.visit(statement, names);
                                    }
                                }
                            } else {
                                // Such as the parameters of a lambda or the resources of a try
                                declarations.visit(value, names);
                            }
                            child = value;
                        }
                        return names;
                    }
                }
        );
    }

    private static JavaParser.Builder<?, ?> parser(ExecutionContext ctx) {
        return JavaParser.fromJavaVersion().classpathFromResources(ctx, "httpclient5", "httpcore5");
    }

    // The SSLConnectionSocketFactory in HttpClient 5 has been deprecated and replaced with TlsSocketStrategy
    private static boolean isMigratableFactory(Statement statement) {
        if (!(statement instanceof J.VariableDeclarations)) {
            return false;
        }
        J.VariableDeclarations vd = (J.VariableDeclarations) statement;
        if (!isFactory(vd.getType()) || vd.getVariables().size() != 1 ||
            !(vd.getVariables().get(0).getInitializer() instanceof J.NewClass)) {
            return false;
        }
        List<Expression> arguments = ((J.NewClass) vd.getVariables().get(0).getInitializer()).getArguments();
        return (arguments.size() == 1 ||
                arguments.size() == 2 && TypeUtils.isAssignableTo("javax.net.ssl.HostnameVerifier", arguments.get(1).getType())) &&
               TypeUtils.isAssignableTo("javax.net.ssl.SSLContext", arguments.get(0).getType());
    }

    private static boolean isFactory(@Nullable JavaType type) {
        return TypeUtils.isOfClassType(type, HTTPCLIENT_4_SSL_CONNECTION_SOCKET_FACTORY) ||
               TypeUtils.isOfClassType(type, HTTPCLIENT_5_SSL_CONNECTION_SOCKET_FACTORY);
    }

    private static boolean isSetFactory(J.MethodInvocation method, String factoryName) {
        return SET_SSL_SOCKET_FACTORY.matches(method) && method.getSelect() != null && method.getArguments().size() == 1 &&
               method.getArguments().get(0) instanceof J.Identifier &&
               factoryName.equals(((J.Identifier) method.getArguments().get(0)).getSimpleName());
    }

    @RequiredArgsConstructor
    private static class FactoryUses extends JavaIsoVisitor<Integer> {
        private final String factoryName;
        private int count;
        private boolean repeated;
        // The strategy has another name and type, so any other use of the variable would no longer compile
        private boolean unsupported;

        @Override
        public J.Identifier visitIdentifier(J.Identifier identifier, Integer p) {
            Object parent = getCursor().getParentTreeCursor().getValue();
            if (!identifier.getSimpleName().equals(factoryName) || identifier.getFieldType() == null ||
                parent instanceof J.VariableDeclarations.NamedVariable &&
                ((J.VariableDeclarations.NamedVariable) parent).getName() == identifier) {
                return identifier;
            }
            if (!(parent instanceof J.MethodInvocation) || !isSetFactory((J.MethodInvocation) parent, factoryName) ||
                getCursor().firstEnclosing(J.MethodDeclaration.class) != null) {
                unsupported = true;
            }
            count++;
            repeated |= getCursor().getPathAsStream().anyMatch(t -> t instanceof J.Lambda || t instanceof Loop);
            return identifier;
        }
    }

    @RequiredArgsConstructor
    private static class SetConnectionManager extends JavaIsoVisitor<ExecutionContext> {
        private final String factoryName;
        private final J.Identifier strategy;
        private final J.@Nullable Identifier connectionManager;

        @Override
        public J.MethodInvocation visitMethodInvocation(J.MethodInvocation method, ExecutionContext ctx) {
            J.MethodInvocation mi = super.visitMethodInvocation(method, ctx);
            if (!isSetFactory(mi, factoryName)) {
                return mi;
            }
            // Written as a whole call, which gives it the parameter type that the builder declares
            J.MethodInvocation templated = JavaTemplate.builder("#{any(" + HTTP_CLIENT_BUILDER + ")}.setConnectionManager(" +
                            (connectionManager == null ? NEW_CONNECTION_MANAGER : "#{any(" + HTTP_CLIENT_CONNECTION_MANAGER + ")}") + ")")
                    .imports(POOLING_HTTP_CLIENT_CONNECTION_MANAGER_BUILDER)
                    .javaParser(parser(ctx))
                    .build()
                    .apply(updateCursor(mi), mi.getCoordinates().replace(), mi.getSelect(),
                            connectionManager == null ? strategy : connectionManager);
            return mi
                    .withName(templated.getName().withPrefix(mi.getName().getPrefix()))
                    .withArguments(templated.getArguments())
                    .withMethodType(templated.getMethodType());
        }
    }
}
