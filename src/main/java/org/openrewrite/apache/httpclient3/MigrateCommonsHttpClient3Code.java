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
package org.openrewrite.apache.httpclient3;

import lombok.EqualsAndHashCode;
import lombok.Value;
import org.jspecify.annotations.Nullable;
import org.openrewrite.*;
import org.openrewrite.apache.httpclient3.table.CommonsHttpClient3Unmigrated;
import org.openrewrite.java.*;
import org.openrewrite.java.tree.*;

import java.nio.file.Path;
import java.util.*;

import static java.util.Collections.emptyList;
import static java.util.Collections.singletonList;
import static org.openrewrite.apache.httpclient3.CommonsHttpClient3.*;

@EqualsAndHashCode(callSuper = false)
@Value
public class MigrateCommonsHttpClient3Code extends ScanningRecipe<Set<Path>> {

    private static final String HTTP_RESPONSE = "org.apache.http.HttpResponse";

    transient CommonsHttpClient3Unmigrated unmigrated = new CommonsHttpClient3Unmigrated(this);

    String displayName = "Migrate Commons HttpClient 3.x code to Apache HttpClient 4.5.x";

    String description = "Migrates source files that use Commons HttpClient 3.x to Apache HttpClient 4.5.x. " +
            "3.x keeps the response on the method object that was executed, so `client.executeMethod(method)` becomes " +
            "`HttpResponse response = client.execute(method)`, and the reads of the method's status, headers and body " +
            "that follow become reads of that response. The method classes, `NameValuePair`, `Header`, " +
            "`StringRequestEntity`, `HttpStatus` and `HttpException` move to their 4.x counterparts. " +
            "A file is migrated only when everything it does with 3.x is covered, so that it never ends up half migrated; " +
            "the data table lists the files left on 3.x and why. " +
            "Unlike 3.x, 4.x has no response body where a response has none, such as one to a `HEAD` request, so reading " +
            "such a body fails in 4.x where 3.x returned `null`; " +
            "and `getResponseHeader` returns the first header of a name, where 3.x joined the values of all of them.";

    @Override
    public Set<Path> getInitialValue(ExecutionContext ctx) {
        return new HashSet<>();
    }

    @Override
    public TreeVisitor<?, ExecutionContext> getScanner(Set<Path> reported) {
        return new TreeVisitor<Tree, ExecutionContext>() {
            @Override
            public @Nullable Tree visit(@Nullable Tree tree, ExecutionContext ctx) {
                if (usesHttpClient3(tree)) {
                    JavaSourceFile source = (JavaSourceFile) tree;
                    if (reported.add(source.getSourcePath())) {
                        List<String> problems = source instanceof J.CompilationUnit ? problems((J.CompilationUnit) source) :
                                singletonList("Is not a Java source file");
                        for (String problem : problems) {
                            unmigrated.insertRow(ctx, new CommonsHttpClient3Unmigrated.Row(source.getSourcePath().toString(), problem));
                        }
                    }
                }
                return tree;
            }
        };
    }

    @Override
    public TreeVisitor<?, ExecutionContext> getVisitor(Set<Path> reported) {
        return new JavaIsoVisitor<ExecutionContext>() {
            @Override
            public @Nullable J visit(@Nullable Tree tree, ExecutionContext ctx) {
                if (!(tree instanceof J.CompilationUnit) || !usesHttpClient3(tree) || !problems((J.CompilationUnit) tree).isEmpty()) {
                    return (J) tree;
                }
                return super.visit(tree, ctx);
            }

            @Override
            public J.CompilationUnit visitCompilationUnit(J.CompilationUnit cu, ExecutionContext ctx) {
                Cursor root = getCursor().getParentOrThrow();
                J.CompilationUnit c = (J.CompilationUnit) new Executions().visitNonNull(cu, ctx, root);
                c = (J.CompilationUnit) new Calls().visitNonNull(c, ctx, root);
                for (Map.Entry<String, String> type : TYPES.entrySet()) {
                    c = (J.CompilationUnit) new ChangeType(type.getKey(), type.getValue(), true).getVisitor().visitNonNull(c, ctx, root);
                }
                for (String added : Arrays.asList(HTTP_RESPONSE, "org.apache.http.util.EntityUtils",
                        "org.apache.http.impl.client.HttpClients", "org.apache.http.message.BasicNameValuePair",
                        "org.apache.http.message.BasicHeader", "org.apache.http.entity.ContentType")) {
                    maybeAddImport(added);
                }
                return c;
            }
        };
    }

    // Arguments as template parameters, without the `J.Empty` of an empty argument list
    private static List<Object> arguments(List<Expression> arguments) {
        List<Object> parameters = new ArrayList<>();
        for (Expression argument : arguments) {
            if (!(argument instanceof J.Empty)) {
                parameters.add(argument);
            }
        }
        return parameters;
    }

    private static JavaTemplate template(String code, ExecutionContext ctx, String... imports) {
        return JavaTemplate.builder(code)
                .javaParser(JavaParser.fromJavaVersion().classpathFromResources(ctx, "httpclient-4", "httpcore-4"))
                .imports(imports)
                .build();
    }

    /**
     * Turns {@code client.executeMethod(method)} into a declaration of the response that {@code client.execute(method)}
     * returns, in front of the statement that executed it, and the reads of the response from {@code method} that
     * follow into reads from that response.
     */
    private static class Executions extends JavaVisitor<ExecutionContext> {

        @Override
        public J visitBlock(J.Block block, ExecutionContext ctx) {
            J.Block b = (J.Block) super.visitBlock(block, ctx);
            Cursor blockCursor = new Cursor(getCursor().getParentOrThrow(), b);
            List<Statement> statements = new ArrayList<>(b.getStatements());
            boolean changed = false;
            for (int i = 0; i < statements.size(); i++) {
                Statement statement = statements.get(i);
                J.MethodInvocation execute = executeIn(statement, blockCursor);
                if (execute == null) {
                    continue;
                }
                JavaType.Variable method = Objects.requireNonNull(localVariable(execute.getArguments().get(0)));
                Cursor statementCursor = new Cursor(blockCursor, statement);
                boolean bare = statement == execute;
                if (bare && !readsResponse(statements.subList(i + 1, statements.size()), method)) {
                    statements.set(i, template("#{any(org.apache.http.client.HttpClient)}.execute(#{any(org.apache.http.client.methods.HttpUriRequest)})", ctx)
                            .apply(statementCursor, statement.getCoordinates().replace(), execute.getSelect(), execute.getArguments().get(0)));
                    changed = true;
                    continue;
                }
                String name = responseName(statementCursor, statements);
                // Inserted in front of the statement, as a template cannot put a declaration where an expression was
                J.Block withDeclaration = template("HttpResponse " + name + " = #{any(org.apache.http.client.HttpClient)}.execute(#{any(org.apache.http.client.methods.HttpUriRequest)});",
                        ctx, HTTP_RESPONSE)
                        .apply(new Cursor(getCursor().getParentOrThrow(), b.withStatements(statements)), statement.getCoordinates().before(),
                                execute.getSelect(), execute.getArguments().get(0));
                J.VariableDeclarations declaration = (J.VariableDeclarations) withDeclaration.getStatements().get(i);
                J.Identifier response = declaration.getVariables().get(0).getName().withPrefix(Space.EMPTY);
                Reads reads = new Reads(method, response);
                if (bare) {
                    statements.set(i, declaration.withPrefix(statement.getPrefix()));
                } else {
                    statements.set(i, (Statement) reads.visitNonNull(statement.withPrefix(Space.build("\n" + statement.getPrefix().getIndent(), emptyList())), ctx, blockCursor));
                    statements.add(i, declaration.withPrefix(statement.getPrefix()));
                    i++;
                }
                for (int j = i + 1; j < statements.size(); j++) {
                    statements.set(j, (Statement) reads.visitNonNull(statements.get(j), ctx, blockCursor));
                }
                changed = true;
            }
            return changed ? b.withStatements(statements) : b;
        }

        /**
         * A name for the response that no variable in scope has, nor one declared anywhere in the block: not one
         * declared after the statement, nor a response this visitor declared in this block or a nested one.
         */
        private String responseName(Cursor statementCursor, List<Statement> statements) {
            Set<String> taken = new HashSet<>(VariableNameUtils.findNamesInScope(statementCursor));
            for (Statement statement : statements) {
                new JavaIsoVisitor<Set<String>>() {
                    @Override
                    public J.VariableDeclarations.NamedVariable visitVariable(J.VariableDeclarations.NamedVariable variable, Set<String> taken) {
                        taken.add(variable.getSimpleName());
                        return super.visitVariable(variable, taken);
                    }
                }.visit(statement, taken);
            }
            String name = "response";
            for (int n = 1; taken.contains(name); n++) {
                name = "response" + n;
            }
            return name;
        }

        private J.@Nullable MethodInvocation executeIn(Statement statement, Cursor blockCursor) {
            List<J.MethodInvocation> found = new JavaIsoVisitor<List<J.MethodInvocation>>() {
                @Override
                public J.Block visitBlock(J.Block block, List<J.MethodInvocation> found) {
                    // Those in nested blocks are hoisted within their own block
                    return block;
                }

                @Override
                public J.Lambda visitLambda(J.Lambda lambda, List<J.MethodInvocation> found) {
                    return lambda;
                }

                @Override
                public J.MethodInvocation visitMethodInvocation(J.MethodInvocation method, List<J.MethodInvocation> found) {
                    if (EXECUTE.matches(method) && hoistableStatement(getCursor()) == statement) {
                        found.add(method);
                    }
                    return super.visitMethodInvocation(method, found);
                }
            }.reduce(statement, new ArrayList<>(), blockCursor);
            return found.isEmpty() ? null : found.get(0);
        }

        private boolean readsResponse(List<Statement> statements, JavaType.Variable method) {
            for (Statement statement : statements) {
                boolean reads = new JavaIsoVisitor<Set<Boolean>>() {
                    @Override
                    public J.MethodInvocation visitMethodInvocation(J.MethodInvocation m, Set<Boolean> found) {
                        if (isResponseRead(m) && method.equals(localVariable(m.getSelect()))) {
                            found.add(true);
                        }
                        return super.visitMethodInvocation(m, found);
                    }
                }.reduce(statement, new HashSet<>()).contains(true);
                if (reads) {
                    return true;
                }
            }
            return false;
        }
    }

    /**
     * Reads of the response of one executed method object, which become reads of the response that executing it returned.
     */
    private static class Reads extends JavaVisitor<ExecutionContext> {
        private final JavaType.Variable method;
        private final J.Identifier response;

        Reads(JavaType.Variable method, J.Identifier response) {
            this.method = method;
            this.response = response;
        }

        @Override
        public J visitMethodInvocation(J.MethodInvocation methodInvocation, ExecutionContext ctx) {
            J.MethodInvocation m = (J.MethodInvocation) super.visitMethodInvocation(methodInvocation, ctx);
            if (EXECUTE.matches(m) && method.equals(localVariable(m.getArguments().get(0)))) {
                return read("#{any(org.apache.http.HttpResponse)}.getStatusLine().getStatusCode()", m, ctx);
            }
            if (!isResponseRead(m) || !method.equals(localVariable(m.getSelect()))) {
                return m;
            }
            if (GET_STATUS_CODE.matches(m)) {
                return read("#{any(org.apache.http.HttpResponse)}.getStatusLine().getStatusCode()", m, ctx);
            }
            if (GET_STATUS_TEXT.matches(m)) {
                return read("#{any(org.apache.http.HttpResponse)}.getStatusLine().getReasonPhrase()", m, ctx);
            }
            if (GET_STATUS_LINE.matches(m)) {
                return read("#{any(org.apache.http.HttpResponse)}.getStatusLine()", m, ctx);
            }
            if (GET_RESPONSE_BODY_AS_STRING.matches(m)) {
                return read("EntityUtils.toString(#{any(org.apache.http.HttpResponse)}.getEntity())", m, ctx,
                        "org.apache.http.util.EntityUtils");
            }
            if (GET_RESPONSE_BODY_AS_STREAM.matches(m)) {
                return read("#{any(org.apache.http.HttpResponse)}.getEntity().getContent()", m, ctx);
            }
            if (GET_RESPONSE_BODY.matches(m)) {
                return read("EntityUtils.toByteArray(#{any(org.apache.http.HttpResponse)}.getEntity())", m, ctx,
                        "org.apache.http.util.EntityUtils");
            }
            if (GET_RESPONSE_HEADER.matches(m)) {
                return read("#{any(org.apache.http.HttpResponse)}.getFirstHeader(#{any(String)})", m, ctx);
            }
            if (GET_RESPONSE_HEADERS.matches(m)) {
                return read("#{any(org.apache.http.HttpResponse)}.getAllHeaders()", m, ctx);
            }
            if (GET_RESPONSE_HEADERS_NAMED.matches(m)) {
                return read("#{any(org.apache.http.HttpResponse)}.getHeaders(#{any(String)})", m, ctx);
            }
            return m;
        }

        private J read(String code, J.MethodInvocation m, ExecutionContext ctx, String... imports) {
            List<Object> parameters = new ArrayList<>();
            parameters.add(response);
            if (!EXECUTE.matches(m)) {
                parameters.addAll(arguments(m.getArguments()));
            }
            return template(code, ctx, imports).apply(getCursor(), m.getCoordinates().replace(), parameters.toArray());
        }
    }

    /**
     * Constructors and methods that 4.x names or declares differently.
     */
    private static class Calls extends JavaVisitor<ExecutionContext> {

        @Override
        public J visitNewClass(J.NewClass newClass, ExecutionContext ctx) {
            J.NewClass n = (J.NewClass) super.visitNewClass(newClass, ctx);
            Object[] args = arguments(n.getArguments()).toArray();
            if (NEW_HTTP_CLIENT.matches(n)) {
                return replace(n, "HttpClients.createDefault()", ctx, args, "org.apache.http.impl.client.HttpClients");
            }
            JavaType.FullyQualified type = TypeUtils.asFullyQualified(n.getType());
            if (type != null && NEW_METHODS.containsKey(type.getFullyQualifiedName()) && args.length == 1) {
                String simpleName = NEW_METHODS.get(type.getFullyQualifiedName());
                return replace(n, "new " + simpleName + "(#{any(String)})", ctx, args, "org.apache.http.client.methods." + simpleName);
            }
            if (NEW_NAME_VALUE_PAIR.matches(n)) {
                return replace(n, "new BasicNameValuePair(#{any(String)}, #{any(String)})", ctx, args, "org.apache.http.message.BasicNameValuePair");
            }
            if (NEW_HEADER.matches(n)) {
                return replace(n, "new BasicHeader(#{any(String)}, #{any(String)})", ctx, args, "org.apache.http.message.BasicHeader");
            }
            if (NEW_STRING_REQUEST_ENTITY.matches(n)) {
                return replace(n, "new StringEntity(#{any(String)}, ContentType.create(#{any(String)}, #{any(String)}))", ctx, args,
                        "org.apache.http.entity.StringEntity", "org.apache.http.entity.ContentType");
            }
            if (NEW_HTTP_EXCEPTION.matches(n)) {
                String parameters = args.length == 0 ? "" : args.length == 1 ? "#{any(String)}" : "#{any(String)}, #{any(java.lang.Throwable)}";
                return replace(n, "new ClientProtocolException(" + parameters + ")", ctx, args, "org.apache.http.client.ClientProtocolException");
            }
            return n;
        }

        @Override
        public J visitMethodInvocation(J.MethodInvocation method, ExecutionContext ctx) {
            J.MethodInvocation m = (J.MethodInvocation) super.visitMethodInvocation(method, ctx);
            if (m.getSelect() == null) {
                return m;
            }
            List<Object> args = new ArrayList<>();
            args.add(m.getSelect());
            args.addAll(arguments(m.getArguments()));
            String request = "#{any(org.apache.http.client.methods.HttpRequestBase)}";
            if (SET_REQUEST_HEADER.matches(m)) {
                return replace(m, request + ".setHeader(#{any(String)}, #{any(String)})", ctx, args.toArray());
            }
            if (ADD_REQUEST_HEADER.matches(m)) {
                return replace(m, request + ".addHeader(#{any(String)}, #{any(String)})", ctx, args.toArray());
            }
            if (SET_REQUEST_HEADER_OBJECT.matches(m)) {
                return replace(m, request + ".setHeader(#{any(org.apache.http.Header)})", ctx, args.toArray());
            }
            if (ADD_REQUEST_HEADER_OBJECT.matches(m)) {
                return replace(m, request + ".addHeader(#{any(org.apache.http.Header)})", ctx, args.toArray());
            }
            if (SET_REQUEST_ENTITY.matches(m)) {
                return replace(m, "#{any(org.apache.http.client.methods.HttpEntityEnclosingRequestBase)}.setEntity(#{any(org.apache.http.HttpEntity)})", ctx, args.toArray());
            }
            if (RELEASE_CONNECTION.matches(m)) {
                return replace(m, request + ".releaseConnection()", ctx, args.toArray());
            }
            if (NAME_VALUE_PAIR_GET_NAME.matches(m) || NAME_VALUE_PAIR_GET_VALUE.matches(m)) {
                // 4.x `Header` is not a `NameValuePair`, so these are declared on `Header` itself
                // The select may already be a 4.x `Header`, such as a read of a response header
                String type = TypeUtils.isOfClassType(m.getSelect().getType(), PACKAGE + ".Header") ||
                              TypeUtils.isOfClassType(m.getSelect().getType(), "org.apache.http.Header") ?
                        "org.apache.http.Header" : "org.apache.http.NameValuePair";
                return replace(m, "#{any(" + type + ")}." + m.getSimpleName() + "()", ctx, args.toArray());
            }
            if (STATUS_LINE_GET_STATUS_CODE.matches(m) || STATUS_LINE_GET_REASON_PHRASE.matches(m)) {
                return replace(m, "#{any(org.apache.http.StatusLine)}." + m.getSimpleName() + "()", ctx, args.toArray());
            }
            String exception = "#{any(org.apache.http.client.ClientProtocolException)}";
            if (HTTP_EXCEPTION_GET_CAUSE.matches(m)) {
                return replace(m, exception + ".getCause()", ctx, args.toArray());
            }
            if (HTTP_EXCEPTION_PRINT_STACK_TRACE.matches(m)) {
                JavaType.Method type = Objects.requireNonNull(m.getMethodType());
                String parameter = type.getParameterTypes().isEmpty() ? "" :
                        "#{any(" + ((JavaType.FullyQualified) type.getParameterTypes().get(0)).getFullyQualifiedName() + ")}";
                return replace(m, exception + ".printStackTrace(" + parameter + ")", ctx, args.toArray());
            }
            return m;
        }

        private J replace(J tree, String code, ExecutionContext ctx, Object[] args, String... imports) {
            JavaCoordinates coordinates = tree instanceof J.NewClass ?
                    ((J.NewClass) tree).getCoordinates().replace() :
                    ((J.MethodInvocation) tree).getCoordinates().replace();
            return template(code, ctx, imports).apply(getCursor(), coordinates, args);
        }
    }
}
