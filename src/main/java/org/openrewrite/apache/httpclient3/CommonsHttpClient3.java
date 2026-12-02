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

import org.jspecify.annotations.Nullable;
import org.openrewrite.Cursor;
import org.openrewrite.Tree;
import org.openrewrite.java.JavaIsoVisitor;
import org.openrewrite.java.MethodMatcher;
import org.openrewrite.java.tree.*;

import java.util.*;

/**
 * What the migration from Commons HttpClient 3.x to Apache HttpClient 4.5.x supports, and the analysis that decides
 * whether a source file can be migrated completely. A file is migrated all at once or not at all, so that it never
 * ends up half on 3.x and half on 4.x.
 */
final class CommonsHttpClient3 {

    static final String PACKAGE = "org.apache.commons.httpclient";

    // The 3.x types this migration retypes, with their 4.x counterparts
    static final Map<String, String> TYPES = new LinkedHashMap<>();

    static {
        TYPES.put(PACKAGE + ".methods.GetMethod", "org.apache.http.client.methods.HttpGet");
        TYPES.put(PACKAGE + ".methods.PostMethod", "org.apache.http.client.methods.HttpPost");
        TYPES.put(PACKAGE + ".methods.PutMethod", "org.apache.http.client.methods.HttpPut");
        TYPES.put(PACKAGE + ".methods.DeleteMethod", "org.apache.http.client.methods.HttpDelete");
        TYPES.put(PACKAGE + ".methods.EntityEnclosingMethod", "org.apache.http.client.methods.HttpEntityEnclosingRequestBase");
        TYPES.put(PACKAGE + ".HttpMethodBase", "org.apache.http.client.methods.HttpRequestBase");
        TYPES.put(PACKAGE + ".HttpMethod", "org.apache.http.client.methods.HttpRequestBase");
        TYPES.put(PACKAGE + ".methods.StringRequestEntity", "org.apache.http.entity.StringEntity");
        TYPES.put(PACKAGE + ".methods.RequestEntity", "org.apache.http.HttpEntity");
        TYPES.put(PACKAGE + ".HttpClient", "org.apache.http.client.HttpClient");
        TYPES.put(PACKAGE + ".Header", "org.apache.http.Header");
        TYPES.put(PACKAGE + ".NameValuePair", "org.apache.http.NameValuePair");
        TYPES.put(PACKAGE + ".StatusLine", "org.apache.http.StatusLine");
        TYPES.put(PACKAGE + ".HttpStatus", "org.apache.http.HttpStatus");
        TYPES.put(PACKAGE + ".HttpException", "org.apache.http.client.ClientProtocolException");
    }

    static final MethodMatcher EXECUTE = new MethodMatcher(PACKAGE + ".HttpClient executeMethod(" + PACKAGE + ".HttpMethod)");

    // Reads of the response, which 3.x keeps on the method object and 4.x returns from `execute`
    static final MethodMatcher GET_STATUS_CODE = method("getStatusCode()");
    static final MethodMatcher GET_STATUS_TEXT = method("getStatusText()");
    static final MethodMatcher GET_STATUS_LINE = method("getStatusLine()");
    static final MethodMatcher GET_RESPONSE_BODY_AS_STRING = method("getResponseBodyAsString()");
    static final MethodMatcher GET_RESPONSE_BODY_AS_STREAM = method("getResponseBodyAsStream()");
    static final MethodMatcher GET_RESPONSE_BODY = method("getResponseBody()");
    static final MethodMatcher GET_RESPONSE_HEADER = method("getResponseHeader(String)");
    static final MethodMatcher GET_RESPONSE_HEADERS = method("getResponseHeaders()");
    static final MethodMatcher GET_RESPONSE_HEADERS_NAMED = method("getResponseHeaders(String)");

    static final List<MethodMatcher> RESPONSE_READS = Arrays.asList(GET_STATUS_CODE, GET_STATUS_TEXT, GET_STATUS_LINE,
            GET_RESPONSE_BODY_AS_STRING, GET_RESPONSE_BODY_AS_STREAM, GET_RESPONSE_BODY,
            GET_RESPONSE_HEADER, GET_RESPONSE_HEADERS, GET_RESPONSE_HEADERS_NAMED);

    static final List<MethodMatcher> BODY_READS = Arrays.asList(
            GET_RESPONSE_BODY_AS_STRING, GET_RESPONSE_BODY_AS_STREAM, GET_RESPONSE_BODY);

    static final MethodMatcher RELEASE_CONNECTION = method("releaseConnection()");
    static final MethodMatcher SET_REQUEST_HEADER = method("setRequestHeader(String, String)");
    static final MethodMatcher ADD_REQUEST_HEADER = method("addRequestHeader(String, String)");
    static final MethodMatcher SET_REQUEST_HEADER_OBJECT = method("setRequestHeader(" + PACKAGE + ".Header)");
    static final MethodMatcher ADD_REQUEST_HEADER_OBJECT = method("addRequestHeader(" + PACKAGE + ".Header)");
    static final MethodMatcher SET_REQUEST_ENTITY = new MethodMatcher(
            PACKAGE + ".methods.EntityEnclosingMethod setRequestEntity(" + PACKAGE + ".methods.RequestEntity)", true);

    static final MethodMatcher NEW_HTTP_CLIENT = new MethodMatcher(PACKAGE + ".HttpClient <constructor>()");
    static final Map<String, String> NEW_METHODS = new LinkedHashMap<>();

    static {
        NEW_METHODS.put(PACKAGE + ".methods.GetMethod", "HttpGet");
        NEW_METHODS.put(PACKAGE + ".methods.PostMethod", "HttpPost");
        NEW_METHODS.put(PACKAGE + ".methods.PutMethod", "HttpPut");
        NEW_METHODS.put(PACKAGE + ".methods.DeleteMethod", "HttpDelete");
    }

    static final MethodMatcher NEW_NAME_VALUE_PAIR = new MethodMatcher(PACKAGE + ".NameValuePair <constructor>(String, String)");
    static final MethodMatcher NEW_HEADER = new MethodMatcher(PACKAGE + ".Header <constructor>(String, String)");
    static final MethodMatcher NEW_STRING_REQUEST_ENTITY = new MethodMatcher(
            PACKAGE + ".methods.StringRequestEntity <constructor>(String, String, String)");
    static final MethodMatcher NEW_HTTP_EXCEPTION = new MethodMatcher(PACKAGE + ".HttpException <constructor>(..)");

    // `Header` extends `NameValuePair` in 3.x, so these also match on a `Header`
    static final MethodMatcher NAME_VALUE_PAIR_GET_NAME = new MethodMatcher(PACKAGE + ".NameValuePair getName()", true);
    static final MethodMatcher NAME_VALUE_PAIR_GET_VALUE = new MethodMatcher(PACKAGE + ".NameValuePair getValue()", true);
    static final MethodMatcher STATUS_LINE_GET_STATUS_CODE = new MethodMatcher(PACKAGE + ".StatusLine getStatusCode()");
    static final MethodMatcher STATUS_LINE_GET_REASON_PHRASE = new MethodMatcher(PACKAGE + ".StatusLine getReasonPhrase()");

    // `HttpException` overrides these `Throwable` methods in 3.x, which `ClientProtocolException` inherits unchanged
    static final MethodMatcher HTTP_EXCEPTION_GET_CAUSE = new MethodMatcher(PACKAGE + ".HttpException getCause()");
    static final MethodMatcher HTTP_EXCEPTION_PRINT_STACK_TRACE = new MethodMatcher(PACKAGE + ".HttpException printStackTrace(..)");

    private static final List<MethodMatcher> SUPPORTED = new ArrayList<>();

    static {
        SUPPORTED.add(EXECUTE);
        SUPPORTED.addAll(RESPONSE_READS);
        SUPPORTED.addAll(Arrays.asList(RELEASE_CONNECTION, SET_REQUEST_HEADER, ADD_REQUEST_HEADER,
                SET_REQUEST_HEADER_OBJECT, ADD_REQUEST_HEADER_OBJECT, SET_REQUEST_ENTITY, NEW_HTTP_CLIENT,
                NEW_NAME_VALUE_PAIR, NEW_HEADER, NEW_STRING_REQUEST_ENTITY, NEW_HTTP_EXCEPTION,
                NAME_VALUE_PAIR_GET_NAME, NAME_VALUE_PAIR_GET_VALUE, STATUS_LINE_GET_STATUS_CODE,
                STATUS_LINE_GET_REASON_PHRASE, HTTP_EXCEPTION_GET_CAUSE, HTTP_EXCEPTION_PRINT_STACK_TRACE));
        for (String type : NEW_METHODS.keySet()) {
            SUPPORTED.add(new MethodMatcher(type + " <constructor>(String)"));
        }
    }

    private CommonsHttpClient3() {
    }

    private static MethodMatcher method(String signature) {
        return new MethodMatcher(PACKAGE + ".HttpMethod " + signature, true);
    }

    static boolean isHttpClient3(@Nullable JavaType type) {
        if (type instanceof JavaType.Array) {
            return isHttpClient3(((JavaType.Array) type).getElemType());
        }
        if (type instanceof JavaType.Parameterized) {
            for (JavaType parameter : ((JavaType.Parameterized) type).getTypeParameters()) {
                if (isHttpClient3(parameter)) {
                    return true;
                }
            }
        }
        JavaType.FullyQualified fq = TypeUtils.asFullyQualified(type);
        return fq != null && (fq.getFullyQualifiedName().equals(PACKAGE) || fq.getFullyQualifiedName().startsWith(PACKAGE + "."));
    }

    static boolean isResponseRead(J.MethodInvocation m) {
        for (MethodMatcher matcher : RESPONSE_READS) {
            if (matcher.matches(m)) {
                return true;
            }
        }
        return false;
    }

    /**
     * A local variable or parameter, whose every use is in the method that declares it.
     */
    static JavaType.@Nullable Variable localVariable(@Nullable Expression e) {
        if (e instanceof J.Identifier) {
            JavaType.Variable variable = ((J.Identifier) e).getFieldType();
            if (variable != null && variable.getOwner() instanceof JavaType.Method) {
                return variable;
            }
        }
        return null;
    }

    /**
     * The statement that holds a call of {@code executeMethod}, directly in a block, when hoisting the call into a
     * declaration in front of it runs the same code in the same order. That is so when the call is the statement,
     * initializes a variable, is assigned, returned, or decides an {@code if} or {@code switch}, possibly compared with
     * a value that has no side effects.
     */
    static @Nullable Statement hoistableStatement(Cursor execute) {
        J child = execute.getValue();
        for (Cursor c = execute.getParentTreeCursor(); ; c = c.getParentTreeCursor()) {
            Object parent = c.getValue();
            if (parent instanceof J.Block) {
                return child instanceof Statement ? (Statement) child : null;
            }
            if (parent instanceof J.Parentheses || parent instanceof J.ControlParentheses ||
                parent instanceof J.VariableDeclarations || parent instanceof J.Return) {
                // passes through
            } else if (parent instanceof J.VariableDeclarations.NamedVariable) {
                if (((J.VariableDeclarations.NamedVariable) parent).getInitializer() != child) {
                    return null;
                }
            } else if (parent instanceof J.Assignment) {
                if (((J.Assignment) parent).getAssignment() != child) {
                    return null;
                }
            } else if (parent instanceof J.Binary) {
                J.Binary binary = (J.Binary) parent;
                if (binary.getOperator() == J.Binary.Type.And || binary.getOperator() == J.Binary.Type.Or ||
                    binary.getRight() == child && !hasNoSideEffects(binary.getLeft())) {
                    return null;
                }
            } else if (parent instanceof J.If) {
                if (((J.If) parent).getIfCondition() != child) {
                    return null;
                }
            } else if (parent instanceof J.Switch) {
                if (((J.Switch) parent).getSelector() != child) {
                    return null;
                }
            } else {
                return null;
            }
            child = (J) parent;
        }
    }

    private static boolean hasNoSideEffects(Expression e) {
        return e instanceof J.Literal || e instanceof J.Identifier ||
               e instanceof J.FieldAccess && hasNoSideEffects(((J.FieldAccess) e).getTarget());
    }

    /**
     * Why the given compilation unit cannot be migrated, or nothing when it can.
     */
    static List<String> problems(J.CompilationUnit cu) {
        Analysis analysis = new Analysis();
        analysis.visit(cu, analysis.problems, new Cursor(null, Cursor.ROOT_VALUE));
        analysis.checkResponseReads();
        for (JavaType type : cu.getTypesInUse().getTypesInUse()) {
            JavaType.FullyQualified fq = TypeUtils.asFullyQualified(type);
            if (fq != null && isHttpClient3(fq) && !TYPES.containsKey(fq.getFullyQualifiedName())) {
                analysis.problems.add("Uses `" + fq.getFullyQualifiedName() + "`");
            }
        }
        return new ArrayList<>(analysis.problems);
    }

    private static class Execution {
        final J.Block block;
        final Statement statement;

        Execution(J.Block block, Statement statement) {
            this.block = block;
            this.statement = statement;
        }
    }

    private static class Analysis extends JavaIsoVisitor<Set<String>> {
        final Set<String> problems = new LinkedHashSet<>();
        final Map<JavaType.Variable, List<Execution>> executions = new HashMap<>();
        final Map<JavaType.Variable, List<Cursor>> reads = new HashMap<>();
        final Set<JavaType.Variable> reassigned = new HashSet<>();

        @Override
        public J.ClassDeclaration visitClassDeclaration(J.ClassDeclaration classDecl, Set<String> problems) {
            if (classDecl.getExtends() != null && isHttpClient3(classDecl.getExtends().getType())) {
                problems.add("Extends `" + typeName(classDecl.getExtends().getType()) + "`");
            }
            if (classDecl.getImplements() != null) {
                for (TypeTree anInterface : classDecl.getImplements()) {
                    if (isHttpClient3(anInterface.getType())) {
                        problems.add("Implements `" + typeName(anInterface.getType()) + "`");
                    }
                }
            }
            return super.visitClassDeclaration(classDecl, problems);
        }

        @Override
        public J.MethodDeclaration visitMethodDeclaration(J.MethodDeclaration method, Set<String> problems) {
            JavaType.Method type = method.getMethodType();
            if (type != null && !type.hasFlags(Flag.Private)) {
                boolean exposes = isHttpClient3(type.getReturnType());
                for (JavaType parameterType : type.getParameterTypes()) {
                    exposes |= isHttpClient3(parameterType);
                }
                if (exposes) {
                    problems.add("Method `" + method.getSimpleName() + "` is not private and takes or returns an HttpClient 3 type");
                }
            }
            return super.visitMethodDeclaration(method, problems);
        }

        @Override
        public J.VariableDeclarations visitVariableDeclarations(J.VariableDeclarations multiVariable, Set<String> problems) {
            Cursor parent = getCursor().getParentTreeCursor();
            if (parent.getValue() instanceof J.Block && parent.getParentTreeCursor().getValue() instanceof J.ClassDeclaration &&
                !multiVariable.hasModifier(J.Modifier.Type.Private) && isHttpClient3(multiVariable.getType())) {
                problems.add("Field `" + multiVariable.getVariables().get(0).getSimpleName() + "` is not private and has an HttpClient 3 type");
            }
            return super.visitVariableDeclarations(multiVariable, problems);
        }

        @Override
        public J.Assignment visitAssignment(J.Assignment assignment, Set<String> problems) {
            JavaType.Variable variable = localVariable(assignment.getVariable());
            if (variable != null && isHttpClient3(variable.getType())) {
                reassigned.add(variable);
            }
            return super.visitAssignment(assignment, problems);
        }

        @Override
        public J.MethodInvocation visitMethodInvocation(J.MethodInvocation method, Set<String> problems) {
            checkCall(method.getMethodType(), method.getSimpleName(), problems);
            if (EXECUTE.matches(method)) {
                execution(method, problems);
            } else if (isResponseRead(method)) {
                JavaType.Variable variable = localVariable(method.getSelect());
                if (variable == null) {
                    problems.add("Reads the response of a method object that is not a local variable");
                } else {
                    reads.computeIfAbsent(variable, v -> new ArrayList<>()).add(getCursor());
                }
            }
            return super.visitMethodInvocation(method, problems);
        }

        @Override
        public J.NewClass visitNewClass(J.NewClass newClass, Set<String> problems) {
            if (newClass.getBody() != null && isHttpClient3(newClass.getType())) {
                problems.add("Declares an anonymous subclass of `" + typeName(newClass.getType()) + "`");
            }
            JavaType.Method ctor = newClass.getConstructorType();
            checkCall(ctor, "new " + typeName(newClass.getType()), problems);
            if (NEW_STRING_REQUEST_ENTITY.matches(newClass)) {
                Expression contentType = newClass.getArguments().get(1);
                if (!(contentType instanceof J.Literal) || !(((J.Literal) contentType).getValue() instanceof String) ||
                    ((String) ((J.Literal) contentType).getValue()).contains(";")) {
                    problems.add("Creates a `StringRequestEntity` whose content type is not a literal MIME type without parameters");
                }
            }
            return super.visitNewClass(newClass, problems);
        }

        @Override
        public J.MemberReference visitMemberReference(J.MemberReference memberRef, Set<String> problems) {
            if (memberRef.getMethodType() != null && isHttpClient3(memberRef.getMethodType().getDeclaringType())) {
                problems.add("Refers to `" + typeName(memberRef.getMethodType().getDeclaringType()) + "::" +
                             memberRef.getReference().getSimpleName() + "`");
            }
            return super.visitMemberReference(memberRef, problems);
        }

        private void checkCall(JavaType.@Nullable Method type, String name, Set<String> problems) {
            if (type == null) {
                return;
            }
            if (isHttpClient3(type.getDeclaringType())) {
                for (MethodMatcher matcher : SUPPORTED) {
                    if (matcher.matches(type)) {
                        return;
                    }
                }
                problems.add("Calls `" + typeName(type.getDeclaringType()) + "." +
                             (type.isConstructor() ? "<init>" : type.getName()) + "`");
                return;
            }
            if (type.hasFlags(Flag.Private)) {
                // Declared in this file, which is migrated along with it
                return;
            }
            boolean passes = isHttpClient3(type.getReturnType());
            for (JavaType parameterType : type.getParameterTypes()) {
                passes |= isHttpClient3(parameterType);
            }
            if (passes) {
                problems.add("Calls `" + typeName(type.getDeclaringType()) + "." + name +
                             "`, which takes or returns an HttpClient 3 type");
            }
        }

        private void execution(J.MethodInvocation method, Set<String> problems) {
            JavaType.Variable variable = localVariable(method.getArguments().get(0));
            if (variable == null) {
                problems.add("Executes a method object that is not a local variable");
                return;
            }
            Statement statement = hoistableStatement(getCursor());
            if (statement == null) {
                problems.add("Executes a method in an expression that cannot be split into statements");
                return;
            }
            J.Block block = getCursor().firstEnclosing(J.Block.class);
            if (block == null) {
                problems.add("Executes a method outside of a block");
                return;
            }
            executions.computeIfAbsent(variable, v -> new ArrayList<>()).add(new Execution(block, statement));
        }

        void checkResponseReads() {
            for (Map.Entry<JavaType.Variable, List<Execution>> e : executions.entrySet()) {
                if (e.getValue().size() > 1) {
                    problems.add("Executes `" + e.getKey().getName() + "` more than once");
                }
                if (reassigned.contains(e.getKey())) {
                    problems.add("Assigns another method object to `" + e.getKey().getName() + "`");
                }
            }
            for (Map.Entry<JavaType.Variable, List<Cursor>> e : reads.entrySet()) {
                String name = e.getKey().getName();
                List<Execution> execution = executions.get(e.getKey());
                if (execution == null || execution.size() != 1) {
                    problems.add("Reads the response of `" + name + "` where it is not executed");
                    continue;
                }
                int bodyReads = 0;
                for (Cursor read : e.getValue()) {
                    for (MethodMatcher bodyRead : BODY_READS) {
                        if (bodyRead.matches((J.MethodInvocation) read.getValue())) {
                            bodyReads++;
                        }
                    }
                    if (!readsAfter(read, execution.get(0))) {
                        problems.add("Reads the response of `" + name + "` outside of the statements that follow its execution");
                    }
                }
                if (bodyReads > 1) {
                    problems.add("Reads the response body of `" + name + "` more than once");
                }
            }
        }

        // Whether the read is in a statement after the execution, in the same block, or in the body of the `if` or
        // `switch` whose condition executes it
        private boolean readsAfter(Cursor read, Execution execution) {
            List<Statement> statements = execution.block.getStatements();
            int executed = statements.indexOf(execution.statement);
            J child = read.getValue();
            for (Iterator<Object> path = read.getPath(); path.hasNext(); ) {
                Object value = path.next();
                if (value == child || !(value instanceof J)) {
                    continue;
                }
                if (value == execution.block) {
                    int index = statements.indexOf(child);
                    return index > executed;
                }
                if (value == execution.statement) {
                    if (value instanceof J.If) {
                        return ((J.If) value).getIfCondition() != child;
                    }
                    if (value instanceof J.Switch) {
                        return ((J.Switch) value).getSelector() != child;
                    }
                    return false;
                }
                child = (J) value;
            }
            return false;
        }

        private static String typeName(@Nullable JavaType type) {
            JavaType.FullyQualified fq = TypeUtils.asFullyQualified(type);
            return fq == null ? String.valueOf(type) : fq.getClassName();
        }
    }

    static boolean usesHttpClient3(@Nullable Tree tree) {
        if (tree instanceof J.CompilationUnit) {
            for (JavaType type : ((J.CompilationUnit) tree).getTypesInUse().getTypesInUse()) {
                if (isHttpClient3(type)) {
                    return true;
                }
            }
        }
        return false;
    }
}
