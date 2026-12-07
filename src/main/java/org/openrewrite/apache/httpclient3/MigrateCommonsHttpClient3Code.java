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
import org.openrewrite.internal.ListUtils;
import org.openrewrite.java.*;
import org.openrewrite.java.marker.JavaProject;
import org.openrewrite.java.tree.*;

import java.util.*;
import java.util.concurrent.atomic.AtomicBoolean;

import static java.util.Collections.emptyList;
import static java.util.Collections.singletonList;
import static org.openrewrite.apache.httpclient3.CommonsHttpClient3.*;

@EqualsAndHashCode(callSuper = false)
@Value
public class MigrateCommonsHttpClient3Code extends ScanningRecipe<Set<@Nullable JavaProject>> {

    private static final String HTTP_RESPONSE = "org.apache.http.HttpResponse";

    // Calls that keep their name in 4.x, or take another one, and the 4.x call each becomes: the template's first
    // parameter is the select. Those that keep their name are templated too, as their 4.x method is declared elsewhere.
    private static final Map<MethodMatcher, String> CALLS = new LinkedHashMap<>();

    static {
        String request = "#{any(org.apache.http.client.methods.HttpRequestBase)}";
        CALLS.put(SET_REQUEST_HEADER, request + ".setHeader(#{any(String)}, #{any(String)})");
        CALLS.put(ADD_REQUEST_HEADER, request + ".addHeader(#{any(String)}, #{any(String)})");
        CALLS.put(SET_REQUEST_HEADER_OBJECT, request + ".setHeader(#{any(org.apache.http.Header)})");
        CALLS.put(ADD_REQUEST_HEADER_OBJECT, request + ".addHeader(#{any(org.apache.http.Header)})");
        CALLS.put(SET_REQUEST_ENTITY, "#{any(org.apache.http.client.methods.HttpEntityEnclosingRequestBase)}.setEntity(#{any(org.apache.http.HttpEntity)})");
        CALLS.put(RELEASE_CONNECTION, request + ".releaseConnection()");
        CALLS.put(STATUS_LINE_GET_STATUS_CODE, "#{any(org.apache.http.StatusLine)}.getStatusCode()");
        CALLS.put(STATUS_LINE_GET_REASON_PHRASE, "#{any(org.apache.http.StatusLine)}.getReasonPhrase()");
        CALLS.put(HTTP_EXCEPTION_GET_CAUSE, "#{any(org.apache.http.client.ClientProtocolException)}.getCause()");
    }

    transient CommonsHttpClient3Unmigrated unmigrated = new CommonsHttpClient3Unmigrated(this);

    String displayName = "Migrate Commons HttpClient 3.x code to Apache HttpClient 4.5.x";

    String description = "Migrates source files that use Commons HttpClient 3.x to Apache HttpClient 4.5.x. " +
            "3.x keeps the response on the method object that was executed, so `client.executeMethod(method)` becomes " +
            "`HttpResponse response = client.execute(method)`, and the reads of the method's status, headers and body " +
            "that follow become reads of that response. The method classes, `NameValuePair`, `Header`, " +
            "`StringRequestEntity`, `HttpStatus` and `HttpException` move to their 4.x counterparts. " +
            "A file is migrated only when everything it does with 3.x is covered, so that it never ends up half migrated; " +
            "the data table lists the files left on 3.x and why. " +
            "A new client asks for no compressed responses, as 3.x did not. " +
            "Unlike 3.x, `getResponseHeader` returns the first header of a name, where 3.x joined the values of all of them; " +
            "a `Header` turns into text without the line break that ends it in 3.x; " +
            "and 4.x follows a `303 See Other` redirect of any request with a `GET`, where 3.x followed none for a `POST`, " +
            "`PUT` or `DELETE`.";

    @Override
    public Set<@Nullable JavaProject> getInitialValue(ExecutionContext ctx) {
        return new HashSet<>();
    }

    @Override
    public TreeVisitor<?, ExecutionContext> getScanner(Set<@Nullable JavaProject> declaringModules) {
        return new TreeVisitor<Tree, ExecutionContext>() {
            @Override
            public @Nullable Tree visit(@Nullable Tree tree, ExecutionContext ctx) {
                if (declaresHttpClient3(tree)) {
                    declaringModules.add(module(tree));
                }
                return tree;
            }
        };
    }

    @Override
    public TreeVisitor<?, ExecutionContext> getVisitor(Set<@Nullable JavaProject> declaringModules) {
        return new JavaIsoVisitor<ExecutionContext>() {
            @Override
            public @Nullable J visit(@Nullable Tree tree, ExecutionContext ctx) {
                if (!usesHttpClient3(tree)) {
                    return (J) tree;
                }
                JavaSourceFile source = (JavaSourceFile) tree;
                List<String> problems = declaringModules.contains(module(source)) ?
                        singletonList("Is in a module that compiles Commons HttpClient 3.x from its own sources") :
                        source instanceof J.CompilationUnit ? problems((J.CompilationUnit) source) :
                                singletonList("Is not a Java source file");
                for (String problem : problems) {
                    // Rows are written in the first cycle only
                    unmigrated.insertRow(ctx, new CommonsHttpClient3Unmigrated.Row(source.getSourcePath().toString(), problem));
                }
                return problems.isEmpty() ? super.visit(tree, ctx) : (J) tree;
            }

            @Override
            public J.CompilationUnit visitCompilationUnit(J.CompilationUnit cu, ExecutionContext ctx) {
                for (J.Import anImport : cu.getImports()) {
                    if (importsHttpClient3(anImport)) {
                        // Such as one that is not used, which retyping what the file uses leaves behind
                        maybeRemoveImport(anImport.getTypeName());
                    }
                }
                Cursor root = getCursor().getParentOrThrow();
                // On the 3.x types, which tell what `StringRequestEntity` throws
                J.CompilationUnit c = (J.CompilationUnit) new UnneededCatches().visitNonNull(cu, ctx, root);
                c = (J.CompilationUnit) new Executions().visitNonNull(c, ctx, root);
                c = (J.CompilationUnit) new Calls().visitNonNull(c, ctx, root);
                for (Map.Entry<String, String> type : TYPES.entrySet()) {
                    c = (J.CompilationUnit) new ChangeType(type.getKey(), type.getValue(), true).getVisitor().visitNonNull(c, ctx, root);
                }
                // The 4.x types too, as a constructor call that is templated leaves no 3.x type for `ChangeType` to
                // import its counterpart for where the 3.x type was imported on demand
                Set<String> added = new LinkedHashSet<>(TYPES.values());
                added.addAll(Arrays.asList(HTTP_RESPONSE, "org.apache.http.util.EntityUtils",
                        "org.apache.http.impl.client.HttpClients", "org.apache.http.message.BasicNameValuePair",
                        "org.apache.http.message.BasicHeader", "org.apache.http.entity.ContentType",
                        "java.nio.charset.StandardCharsets"));
                for (String type : added) {
                    maybeAddImport(type);
                }
                return c;
            }
        };
    }

    // Arguments as template parameters, without the `J.Empty` of an empty argument list
    private static List<Expression> arguments(List<Expression> arguments) {
        return ListUtils.filter(arguments, a -> !(a instanceof J.Empty));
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
                    statements.set(i, (Statement) reads.visitNonNull(statement.withPrefix(Space.build(
                            lineBreak(statement.getPrefix()) + statement.getPrefix().getIndent(), emptyList())), ctx, blockCursor));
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

        // The line break of a file whose lines end with `\r\n` too
        private static String lineBreak(Space prefix) {
            return prefix.getWhitespace().contains("\r\n") ? "\r\n" : "\n";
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
            AtomicBoolean found = new AtomicBoolean();
            JavaIsoVisitor<AtomicBoolean> reads = new JavaIsoVisitor<AtomicBoolean>() {
                @Override
                public J.MethodInvocation visitMethodInvocation(J.MethodInvocation m, AtomicBoolean found) {
                    if (responseRead(m) != null && method.equals(localVariable(m.getSelect()))) {
                        found.set(true);
                    }
                    return super.visitMethodInvocation(m, found);
                }
            };
            for (Statement statement : statements) {
                reads.visit(statement, found);
                if (found.get()) {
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
                return template(RESPONSE_READS.get(GET_STATUS_CODE), ctx)
                        .apply(getCursor(), m.getCoordinates().replace(), response);
            }
            String read = responseRead(m);
            if (read == null || !method.equals(localVariable(m.getSelect()))) {
                return m;
            }
            return template(read, ctx, "org.apache.http.util.EntityUtils", "java.nio.charset.StandardCharsets")
                    .apply(getCursor(), m.getCoordinates().replace(), ListUtils.concat(response, arguments(m.getArguments())).toArray());
        }
    }

    /**
     * Removes the {@code catch} clauses, or alternatives of a multi-catch, that catch an exception only
     * {@code StringRequestEntity} threw, as the compiler rejects them once that is a {@code StringEntity}. A {@code try}
     * statement left with neither a {@code catch} nor a {@code finally} gives way to its block.
     */
    private static class UnneededCatches extends JavaVisitor<ExecutionContext> {
        private final Set<UUID> unwrapped = new HashSet<>();

        @Override
        public J visitTry(J.Try tryable, ExecutionContext ctx) {
            J.Try t = (J.Try) super.visitTry(tryable, ctx);
            Set<JavaType> unneeded = createsRequestEntity(tryable) ? catchesOnlyForRequestEntity(tryable) : null;
            if (unneeded == null || unneeded.isEmpty()) {
                return t;
            }
            for (JavaType type : unneeded) {
                maybeRemoveImport(TypeUtils.asFullyQualified(type));
            }
            t = t.withCatches(ListUtils.map(t.getCatches(), aCatch -> {
                TypeTree typeExpression = aCatch.getParameter().getTree().getTypeExpression();
                if (!(typeExpression instanceof J.MultiCatch)) {
                    return unneeded.contains(aCatch.getParameter().getType()) ? null : aCatch;
                }
                J.MultiCatch multiCatch = (J.MultiCatch) typeExpression;
                List<JRightPadded<NameTree>> alternatives = ListUtils.filter(multiCatch.getPadding().getAlternatives(),
                        alternative -> !unneeded.contains(alternative.getElement().getType()));
                if (alternatives.isEmpty()) {
                    return null;
                }
                if (alternatives.size() == 1) {
                    return onlyAlternative(aCatch, alternatives.get(0).getElement().withPrefix(multiCatch.getPrefix()));
                }
                alternatives = ListUtils.mapFirst(alternatives, first -> first.withElement(
                        first.getElement().withPrefix(multiCatch.getAlternatives().get(0).getPrefix())));
                alternatives = ListUtils.mapLast(alternatives, last -> last.withAfter(Space.EMPTY));
                return aCatch.withParameter(aCatch.getParameter().withTree(aCatch.getParameter().getTree()
                        .withTypeExpression(multiCatch.getPadding().withAlternatives(alternatives))));
            }));
            if (!t.getCatches().isEmpty() || t.getFinally() != null || t.getResources() != null) {
                return t;
            }
            J.Block body = t.getBody().withPrefix(t.getPrefix());
            unwrapped.add(body.getId());
            return body;
        }

        // A multi-catch left with one alternative catches that type, as does its variable
        private static J.Try.Catch onlyAlternative(J.Try.Catch aCatch, NameTree alternative) {
            J.VariableDeclarations parameter = aCatch.getParameter().getTree();
            JavaType type = alternative.getType();
            JavaType.Variable before = parameter.getVariables().get(0).getVariableType();
            JavaType.Variable after = before == null ? null : before.withType(type);
            parameter = parameter.withTypeExpression((TypeTree) alternative).withVariables(ListUtils.map(parameter.getVariables(),
                    v -> v.withVariableType(after).withName(v.getName().withType(type).withFieldType(after))));
            J.Block body = (J.Block) new JavaIsoVisitor<Integer>() {
                @Override
                public J.Identifier visitIdentifier(J.Identifier identifier, Integer p) {
                    return before != null && before.equals(identifier.getFieldType()) ?
                            identifier.withType(type).withFieldType(after) : identifier;
                }
            }.visitNonNull(aCatch.getBody(), 0);
            return aCatch.withParameter(aCatch.getParameter().withTree(parameter)).withBody(body);
        }

        @Override
        public J visitBlock(J.Block block, ExecutionContext ctx) {
            J.Block b = (J.Block) super.visitBlock(block, ctx);
            if (unwrapped.isEmpty()) {
                return b;
            }
            List<Statement> statements = b.getStatements();
            return b.withStatements(ListUtils.flatMap(statements, (i, statement) -> {
                if (!(statement instanceof J.Block) || !unwrapped.contains(statement.getId()) ||
                    declaresNameDeclaredIn((J.Block) statement, statements.subList(i + 1, statements.size()))) {
                    return statement;
                }
                List<Statement> inner = ((J.Block) statement).getStatements();
                return ListUtils.mapFirst(inner, first -> first.withPrefix(statement.getPrefix()));
            }));
        }

        // Whether the block declares a variable whose name a later statement declares too, which it then could not
        private static boolean declaresNameDeclaredIn(J.Block block, List<Statement> later) {
            Set<String> names = new HashSet<>();
            for (Statement statement : block.getStatements()) {
                if (statement instanceof J.VariableDeclarations) {
                    for (J.VariableDeclarations.NamedVariable variable : ((J.VariableDeclarations) statement).getVariables()) {
                        names.add(variable.getSimpleName());
                    }
                }
            }
            if (names.isEmpty()) {
                return false;
            }
            AtomicBoolean clash = new AtomicBoolean();
            JavaIsoVisitor<AtomicBoolean> declarations = new JavaIsoVisitor<AtomicBoolean>() {
                @Override
                public J.VariableDeclarations.NamedVariable visitVariable(J.VariableDeclarations.NamedVariable variable, AtomicBoolean clash) {
                    if (names.contains(variable.getSimpleName())) {
                        clash.set(true);
                    }
                    return super.visitVariable(variable, clash);
                }
            };
            for (Statement statement : later) {
                declarations.visit(statement, clash);
            }
            return clash.get();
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
                // 3.x neither asked for compressed responses nor removed the headers of one, as 4.x does by default
                return replace(n, "HttpClients.custom().disableContentCompression().build()", ctx, args, "org.apache.http.impl.client.HttpClients");
            }
            JavaType.FullyQualified type = TypeUtils.asFullyQualified(n.getType());
            if (type != null && NEW_METHODS.contains(type.getFullyQualifiedName())) {
                String counterpart = TYPES.get(type.getFullyQualifiedName());
                return replace(n, "new " + counterpart.substring(counterpart.lastIndexOf('.') + 1) + "(#{any(String)})",
                        ctx, args, counterpart);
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
            Object[] args = ListUtils.concat(m.getSelect(), arguments(m.getArguments())).toArray();
            for (Map.Entry<MethodMatcher, String> call : CALLS.entrySet()) {
                if (call.getKey().matches(m)) {
                    return replace(m, call.getValue(), ctx, args);
                }
            }
            if (NAME_VALUE_PAIR_GET_NAME.matches(m) || NAME_VALUE_PAIR_GET_VALUE.matches(m)) {
                // 4.x `Header` is not a `NameValuePair`, so these are declared on `Header` itself
                // The select may already be a 4.x `Header`, such as a read of a response header
                String type = TypeUtils.isOfClassType(m.getSelect().getType(), PACKAGE + ".Header") ||
                              TypeUtils.isOfClassType(m.getSelect().getType(), "org.apache.http.Header") ?
                        "org.apache.http.Header" : "org.apache.http.NameValuePair";
                return replace(m, "#{any(" + type + ")}." + m.getSimpleName() + "()", ctx, args);
            }
            if (HTTP_EXCEPTION_PRINT_STACK_TRACE.matches(m)) {
                JavaType.Method type = Objects.requireNonNull(m.getMethodType());
                String parameter = type.getParameterTypes().isEmpty() ? "" :
                        "#{any(" + ((JavaType.FullyQualified) type.getParameterTypes().get(0)).getFullyQualifiedName() + ")}";
                return replace(m, "#{any(org.apache.http.client.ClientProtocolException)}.printStackTrace(" + parameter + ")", ctx, args);
            }
            return m;
        }

        private J replace(Statement tree, String code, ExecutionContext ctx, Object[] args, String... imports) {
            return template(code, ctx, imports).apply(getCursor(), tree.getCoordinates().replace(), args);
        }
    }
}
