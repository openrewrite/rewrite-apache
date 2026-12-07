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
import org.openrewrite.internal.ListUtils;
import org.openrewrite.java.JavaIsoVisitor;
import org.openrewrite.java.MethodMatcher;
import org.openrewrite.java.marker.JavaProject;
import org.openrewrite.java.tree.*;

import java.util.*;
import java.util.concurrent.atomic.AtomicBoolean;

import static java.util.Collections.*;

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

    // Each read, with what it becomes on the 4.x response: the template's first parameter
    static final Map<MethodMatcher, String> RESPONSE_READS = new LinkedHashMap<>();

    static {
        String response = "#{any(org.apache.http.HttpResponse)}";
        RESPONSE_READS.put(GET_STATUS_CODE, response + ".getStatusLine().getStatusCode()");
        RESPONSE_READS.put(GET_STATUS_TEXT, response + ".getStatusLine().getReasonPhrase()");
        RESPONSE_READS.put(GET_STATUS_LINE, response + ".getStatusLine()");
        String ifEntity = "(#{response:any(org.apache.http.HttpResponse)}.getEntity() == null ? null : ";
        // 3.x decodes a body whose content type names no charset, or one that is not supported, as ISO-8859-1, where
        // 4.x would use the default of the MIME type, such as UTF-8 for `application/json`
        RESPONSE_READS.put(GET_RESPONSE_BODY_AS_STRING, ifEntity + "EntityUtils.toString(#{response}.getEntity(), StandardCharsets.ISO_8859_1))");
        RESPONSE_READS.put(GET_RESPONSE_BODY_AS_STREAM, ifEntity + "#{response}.getEntity().getContent())");
        RESPONSE_READS.put(GET_RESPONSE_BODY, ifEntity + "EntityUtils.toByteArray(#{response}.getEntity()))");
        RESPONSE_READS.put(GET_RESPONSE_HEADER, response + ".getFirstHeader(#{any(String)})");
        RESPONSE_READS.put(GET_RESPONSE_HEADERS, response + ".getAllHeaders()");
        RESPONSE_READS.put(GET_RESPONSE_HEADERS_NAMED, response + ".getHeaders(#{any(String)})");
    }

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
    // The method classes whose `(String)` constructor becomes that of their 4.x counterpart in `TYPES`
    static final List<String> NEW_METHODS = Arrays.asList(PACKAGE + ".methods.GetMethod", PACKAGE + ".methods.PostMethod",
            PACKAGE + ".methods.PutMethod", PACKAGE + ".methods.DeleteMethod");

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
        SUPPORTED.addAll(RESPONSE_READS.keySet());
        SUPPORTED.addAll(Arrays.asList(RELEASE_CONNECTION, SET_REQUEST_HEADER, ADD_REQUEST_HEADER,
                SET_REQUEST_HEADER_OBJECT, ADD_REQUEST_HEADER_OBJECT, SET_REQUEST_ENTITY, NEW_HTTP_CLIENT,
                NEW_NAME_VALUE_PAIR, NEW_HEADER, NEW_STRING_REQUEST_ENTITY, NEW_HTTP_EXCEPTION,
                NAME_VALUE_PAIR_GET_NAME, NAME_VALUE_PAIR_GET_VALUE, STATUS_LINE_GET_STATUS_CODE,
                STATUS_LINE_GET_REASON_PHRASE, HTTP_EXCEPTION_GET_CAUSE, HTTP_EXCEPTION_PRINT_STACK_TRACE));
        for (String type : NEW_METHODS) {
            SUPPORTED.add(new MethodMatcher(type + " <constructor>(String)"));
        }
    }

    private CommonsHttpClient3() {
    }

    private static MethodMatcher method(String signature) {
        return new MethodMatcher(PACKAGE + ".HttpMethod " + signature, true);
    }

    static boolean isHttpClient3(@Nullable JavaType type) {
        return isHttpClient3(type, 0);
    }

    private static boolean isHttpClient3(@Nullable JavaType type, int depth) {
        if (depth > 8) {
            // A bound that refers to itself, such as `T extends Comparable<T>`
            return false;
        }
        if (type instanceof JavaType.Array) {
            return isHttpClient3(((JavaType.Array) type).getElemType(), depth + 1);
        }
        if (type instanceof JavaType.GenericTypeVariable) {
            for (JavaType bound : ((JavaType.GenericTypeVariable) type).getBounds()) {
                if (isHttpClient3(bound, depth + 1)) {
                    return true;
                }
            }
            return false;
        }
        if (type instanceof JavaType.Parameterized) {
            for (JavaType parameter : ((JavaType.Parameterized) type).getTypeParameters()) {
                if (isHttpClient3(parameter, depth + 1)) {
                    return true;
                }
            }
        }
        JavaType.FullyQualified fq = TypeUtils.asFullyQualified(type);
        return fq != null && fq.getFullyQualifiedName().startsWith(PACKAGE + ".");
    }

    // Whether the type is a class of 3.x itself, rather than an array or parameterization that mentions one
    static boolean isHttpClient3Class(@Nullable JavaType type) {
        JavaType.FullyQualified fq = TypeUtils.asFullyQualified(type);
        if (fq instanceof JavaType.Parameterized) {
            fq = ((JavaType.Parameterized) fq).getType();
        }
        return fq != null && fq.getFullyQualifiedName().startsWith(PACKAGE + ".");
    }

    // The 3.x classes the type mentions that this migration does not retype, such as `Cookie` in `List<Cookie>`
    private static void unsupportedHttpClient3Classes(@Nullable JavaType type, Set<String> unsupported, int depth) {
        if (type == null || depth > 8) {
            return;
        }
        if (type instanceof JavaType.Array) {
            unsupportedHttpClient3Classes(((JavaType.Array) type).getElemType(), unsupported, depth + 1);
        } else if (type instanceof JavaType.GenericTypeVariable) {
            for (JavaType bound : ((JavaType.GenericTypeVariable) type).getBounds()) {
                unsupportedHttpClient3Classes(bound, unsupported, depth + 1);
            }
        } else if (type instanceof JavaType.Parameterized) {
            for (JavaType parameter : ((JavaType.Parameterized) type).getTypeParameters()) {
                unsupportedHttpClient3Classes(parameter, unsupported, depth + 1);
            }
        }
        JavaType.FullyQualified fq = TypeUtils.asFullyQualified(type);
        if (fq instanceof JavaType.Parameterized) {
            fq = ((JavaType.Parameterized) fq).getType();
        }
        if (isHttpClient3Class(fq) && !TYPES.containsKey(fq.getFullyQualifiedName())) {
            unsupported.add(fq.getFullyQualifiedName());
        }
    }

    /**
     * Whether the method, as declared rather than as a call instantiates it, takes, returns or throws a 3.x type. A
     * call of {@code List<NameValuePair>.add} takes a 3.x type only because the list holds them, which its type
     * arguments, retyped along with the file, keep saying.
     */
    private static boolean declaredSignatureUsesHttpClient3(JavaType.Method type) {
        if (!signatureUsesHttpClient3(type)) {
            return false;
        }
        JavaType.FullyQualified declaring = type.getDeclaringType();
        if (declaring instanceof JavaType.Parameterized) {
            declaring = ((JavaType.Parameterized) declaring).getType();
        }
        boolean found = false;
        for (JavaType.Method declared : declaring.getMethods()) {
            if (declared.getName().equals(type.getName()) &&
                declared.getParameterTypes().size() == type.getParameterTypes().size()) {
                found = true;
                if (signatureUsesHttpClient3(declared)) {
                    return true;
                }
            }
        }
        return !found;
    }

    private static boolean signatureUsesHttpClient3(JavaType.Method type) {
        if (isHttpClient3(type.getReturnType())) {
            return true;
        }
        for (JavaType parameterType : type.getParameterTypes()) {
            if (isHttpClient3(parameterType)) {
                return true;
            }
        }
        for (JavaType thrown : type.getThrownExceptions()) {
            if (isHttpClient3(thrown)) {
                return true;
            }
        }
        return false;
    }

    // Whether a type that is not itself from 3.x extends or implements one that is, such as a subclass of `PostMethod`
    private static boolean extendsHttpClient3(JavaType.@Nullable FullyQualified type, Set<String> seen) {
        if (type == null || !seen.add(type.getFullyQualifiedName())) {
            return false;
        }
        if (isHttpClient3(type)) {
            return true;
        }
        if (extendsHttpClient3(type.getSupertype(), seen)) {
            return true;
        }
        for (JavaType.FullyQualified anInterface : type.getInterfaces()) {
            if (extendsHttpClient3(anInterface, seen)) {
                return true;
            }
        }
        return false;
    }

    // Whether the type is, or is an array or parameterization of, the named type
    private static boolean mentions(@Nullable JavaType type, String fullyQualifiedName) {
        if (type instanceof JavaType.Array) {
            return mentions(((JavaType.Array) type).getElemType(), fullyQualifiedName);
        }
        if (type instanceof JavaType.Parameterized) {
            for (JavaType parameter : ((JavaType.Parameterized) type).getTypeParameters()) {
                if (mentions(parameter, fullyQualifiedName)) {
                    return true;
                }
            }
        }
        return TypeUtils.isOfClassType(type, fullyQualifiedName);
    }

    static @Nullable String responseRead(J.MethodInvocation m) {
        for (Map.Entry<MethodMatcher, String> read : RESPONSE_READS.entrySet()) {
            if (read.getKey().matches(m)) {
                return read.getValue();
            }
        }
        return null;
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
            if (parent instanceof J.VariableDeclarations) {
                // Hoisting a later declarator would run it before the initializers in front of it, and only one
                // call is hoisted for each statement
                if (((J.VariableDeclarations) parent).getVariables().get(0) != child) {
                    return null;
                }
            } else if (parent instanceof J.VariableDeclarations.NamedVariable) {
                if (((J.VariableDeclarations.NamedVariable) parent).getInitializer() != child) {
                    return null;
                }
            } else if (parent instanceof J.Assignment) {
                J.Assignment assignment = (J.Assignment) parent;
                if (assignment.getAssignment() != child || localVariable(assignment.getVariable()) == null) {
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
            } else if (!(parent instanceof J.Parentheses || parent instanceof J.ControlParentheses || parent instanceof J.Return)) {
                return null;
            }
            child = (J) parent;
        }
    }

    private static boolean inFinally(Cursor cursor) {
        Object child = null;
        for (Iterator<Object> path = cursor.getPath(); path.hasNext(); ) {
            Object value = path.next();
            if (value instanceof J.Try && ((J.Try) value).getFinally() == child) {
                return true;
            }
            if (value instanceof J.MethodDeclaration || value instanceof J.Lambda || value instanceof J.ClassDeclaration) {
                return false;
            }
            if (value instanceof J) {
                child = value;
            }
        }
        return false;
    }

    // A string literal, or a constant, which is not null in practice
    private static boolean isNonNullString(Expression e) {
        if (e instanceof J.Literal) {
            return ((J.Literal) e).getValue() instanceof String;
        }
        JavaType.Variable field = e instanceof J.Identifier ? ((J.Identifier) e).getFieldType() :
                e instanceof J.FieldAccess ? ((J.FieldAccess) e).getName().getFieldType() : null;
        return field != null && field.hasFlags(Flag.Static, Flag.Final) && TypeUtils.isString(field.getType());
    }

    // One that 4.x's `ContentType.create` accepts rather than throwing an `IllegalArgumentException`
    private static boolean isMimeTypeLiteral(Expression e) {
        if (!(e instanceof J.Literal) || !(((J.Literal) e).getValue() instanceof String)) {
            return false;
        }
        String mimeType = (String) ((J.Literal) e).getValue();
        return !mimeType.trim().isEmpty() && mimeType.indexOf(';') < 0 && mimeType.indexOf(',') < 0 &&
               mimeType.indexOf('"') < 0;
    }

    private static boolean hasNoSideEffects(Expression e) {
        return e instanceof J.Literal || localVariable(e) != null && e.getType() instanceof JavaType.Primitive;
    }

    // Lombok annotations that generate no member whose signature has a field's type
    private static final List<String> LOMBOK_WITHOUT_TYPED_MEMBERS = Arrays.asList("lombok.extern.", "lombok.NonNull",
            "lombok.ToString", "lombok.EqualsAndHashCode", "lombok.NoArgsConstructor", "lombok.Generated",
            "lombok.Synchronized", "lombok.SneakyThrows", "lombok.Cleanup", "lombok.CustomLog");
    // Lombok annotations that do generate such members, for when the type of an annotation is not known
    private static final Set<String> LOMBOK_WITH_TYPED_MEMBERS = new HashSet<>(Arrays.asList("Getter", "Setter", "Data",
            "Value", "Builder", "SuperBuilder", "AllArgsConstructor", "RequiredArgsConstructor", "With", "Wither",
            "Delegate", "FieldDefaults", "Accessors"));
    // Annotations that neither generate members nor have a framework set what they annotate
    private static final Set<String> INERT_ANNOTATIONS = new HashSet<>(Arrays.asList("SuppressWarnings", "Deprecated",
            "Nullable", "NonNull", "Nonnull", "NotNull", "CheckForNull", "GuardedBy"));

    // Methods that read, compare or log an object they are handed rather than keep it for others, by their names
    private static final Set<String> READ_ONLY_METHODS = new HashSet<>(Arrays.asList("equals", "contains", "containsKey",
            "containsValue", "remove", "indexOf", "lastIndexOf", "get", "getOrDefault", "requireNonNull", "isNull",
            "nonNull", "hash", "hashCode", "toString", "toArray", "valueOf", "print", "println", "printf", "format", "append",
            "trace", "debug", "info", "warn", "warning", "error", "fatal", "log"));
    // Types whose methods only turn an object they are handed into text, as logging does
    private static final Set<String> TO_STRING_ONLY = new HashSet<>(Arrays.asList("java.lang.String",
            "java.lang.StringBuilder", "java.lang.StringBuffer", "java.io.PrintStream", "java.io.PrintWriter",
            "java.util.Objects", "org.slf4j.Logger", "org.apache.commons.logging.Log", "org.apache.log4j.Category",
            "org.apache.log4j.Logger", "org.apache.logging.log4j.Logger", "java.util.logging.Logger"));

    private static @Nullable String annotationType(J.Annotation annotation) {
        JavaType.FullyQualified type = TypeUtils.asFullyQualified(annotation.getType());
        return type == null || type instanceof JavaType.Unknown ? null : type.getFullyQualifiedName();
    }

    // Whether Lombok generates members from the fields of what the annotation annotates, which take or return their types
    private static boolean generatesTypedMembers(J.Annotation annotation) {
        String type = annotationType(annotation);
        if (type == null) {
            return LOMBOK_WITH_TYPED_MEMBERS.contains(annotation.getSimpleName());
        }
        if (!type.startsWith("lombok.")) {
            return false;
        }
        for (String inert : LOMBOK_WITHOUT_TYPED_MEMBERS) {
            if (type.startsWith(inert)) {
                return false;
            }
        }
        return true;
    }

    // An annotation through which a framework may inject what it annotates, or call it, such as `@Autowired` or `@Bean`
    private static J.@Nullable Annotation frameworkAnnotation(List<J.Annotation> annotations) {
        for (J.Annotation annotation : annotations) {
            String type = annotationType(annotation);
            if (!INERT_ANNOTATIONS.contains(annotation.getSimpleName()) &&
                (type == null ? !LOMBOK_WITH_TYPED_MEMBERS.contains(annotation.getSimpleName()) : !type.startsWith("lombok."))) {
                return annotation;
            }
        }
        return null;
    }

    private static List<JavaType> caughtTypes(J.Try.Catch aCatch) {
        JavaType type = aCatch.getParameter().getType();
        return type instanceof JavaType.MultiCatch ? ((JavaType.MultiCatch) type).getThrowableTypes() :
                type == null ? emptyList() : singletonList(type);
    }

    /**
     * Whether the {@code try} block creates a {@code StringRequestEntity}, which throws {@code UnsupportedEncodingException}
     * where its 4.x counterpart throws no checked exception.
     */
    static boolean createsRequestEntity(J.Try aTry) {
        AtomicBoolean found = new AtomicBoolean();
        new InThisBlock<AtomicBoolean>() {
            @Override
            public J.NewClass visitNewClass(J.NewClass newClass, AtomicBoolean found) {
                if (NEW_STRING_REQUEST_ENTITY.matches(newClass)) {
                    found.set(true);
                }
                return super.visitNewClass(newClass, found);
            }
        }.visit(aTry.getBody(), found);
        return found.get();
    }

    /**
     * The exceptions that a {@code catch} of the {@code try} catches only because a {@code StringRequestEntity} created
     * in the {@code try} block throws {@code UnsupportedEncodingException}, so that the compiler rejects the {@code catch}
     * once that is a {@code StringEntity}: {@code UnsupportedEncodingException} or {@code IOException}, where nothing
     * else in the {@code try} block throws one of their subtypes or supertypes. Nothing when what the {@code try} block
     * throws is not known.
     */
    static @Nullable Set<JavaType> catchesOnlyForRequestEntity(J.Try aTry) {
        Set<JavaType> candidates = new LinkedHashSet<>();
        for (J.Try.Catch aCatch : aTry.getCatches()) {
            for (JavaType caught : caughtTypes(aCatch)) {
                if (TypeUtils.isOfClassType(caught, "java.io.UnsupportedEncodingException") ||
                    TypeUtils.isOfClassType(caught, "java.io.IOException")) {
                    candidates.add(caught);
                }
            }
        }
        if (candidates.isEmpty()) {
            return emptySet();
        }
        Thrown thrown = new Thrown();
        List<JavaType> types = thrown.byTryBlock(aTry);
        if (thrown.unknown) {
            return null;
        }
        candidates.removeIf(caught -> {
            for (JavaType type : types) {
                if (TypeUtils.isAssignableTo(caught, type) || TypeUtils.isAssignableTo(type, caught)) {
                    return true;
                }
            }
            return false;
        });
        return candidates;
    }

    /**
     * Visits what runs as part of a block, but not the bodies of the lambdas and classes declared in it.
     */
    private static class InThisBlock<P> extends JavaIsoVisitor<P> {
        @Override
        public J.Lambda visitLambda(J.Lambda lambda, P p) {
            return lambda;
        }

        @Override
        public J.ClassDeclaration visitClassDeclaration(J.ClassDeclaration classDecl, P p) {
            return classDecl;
        }

        @Override
        public J.NewClass visitNewClass(J.NewClass newClass, P p) {
            // Not the body of an anonymous class
            visit(newClass.getEnclosing(), p);
            for (Expression argument : newClass.getArguments()) {
                visit(argument, p);
            }
            return newClass;
        }
    }

    /**
     * The checked exceptions that code may throw, but for those of {@code StringRequestEntity}'s constructor.
     */
    private static class Thrown extends InThisBlock<List<JavaType>> {
        boolean unknown;

        List<JavaType> byTryBlock(J.Try aTry) {
            List<JavaType> thrown = new ArrayList<>();
            if (aTry.getResources() != null) {
                for (J.Try.Resource resource : aTry.getResources()) {
                    visit(resource, thrown);
                    TypedTree variable = resource.getVariableDeclarations();
                    Optional<JavaType.Method> close = TypeUtils.findDeclaredMethod(
                            TypeUtils.asFullyQualified(variable.getType()), "close", emptyList());
                    if (close.isPresent()) {
                        thrown.addAll(close.get().getThrownExceptions());
                    } else {
                        unknown = true;
                    }
                }
            }
            visit(aTry.getBody(), thrown);
            return thrown;
        }

        @Override
        public J.NewClass visitNewClass(J.NewClass newClass, List<JavaType> thrown) {
            if (!NEW_STRING_REQUEST_ENTITY.matches(newClass)) {
                add(newClass.getConstructorType(), thrown);
            }
            return super.visitNewClass(newClass, thrown);
        }

        @Override
        public J.MethodInvocation visitMethodInvocation(J.MethodInvocation method, List<JavaType> thrown) {
            add(method.getMethodType(), thrown);
            return super.visitMethodInvocation(method, thrown);
        }

        @Override
        public J.Throw visitThrow(J.Throw thrown, List<JavaType> types) {
            JavaType type = thrown.getException().getType();
            if (TypeUtils.isWellFormedType(type)) {
                types.add(type);
            } else {
                unknown = true;
            }
            return super.visitThrow(thrown, types);
        }

        @Override
        public J.Try visitTry(J.Try aTry, List<JavaType> thrown) {
            // What its own `catch` clauses catch does not reach the enclosing `try`
            for (JavaType type : byTryBlock(aTry)) {
                boolean caught = false;
                for (J.Try.Catch aCatch : aTry.getCatches()) {
                    for (JavaType caughtType : caughtTypes(aCatch)) {
                        caught |= TypeUtils.isAssignableTo(caughtType, type);
                    }
                }
                if (!caught) {
                    thrown.add(type);
                }
            }
            for (J.Try.Catch aCatch : aTry.getCatches()) {
                visit(aCatch.getBody(), thrown);
            }
            visit(aTry.getFinally(), thrown);
            return aTry;
        }

        private void add(JavaType.@Nullable Method type, List<JavaType> thrown) {
            if (type == null || !TypeUtils.isWellFormedType(type)) {
                unknown = true;
            } else {
                thrown.addAll(type.getThrownExceptions());
            }
        }
    }

    /**
     * Why the given compilation unit cannot be migrated, or nothing when it can.
     */
    static List<String> problems(J.CompilationUnit cu) {
        Analysis analysis = new Analysis(declaredTypes(cu));
        analysis.visit(cu, analysis.problems, new Cursor(null, Cursor.ROOT_VALUE));
        analysis.checkResponseReads();
        for (JavaType type : cu.getTypesInUse().getTypesInUse()) {
            JavaType.FullyQualified fq = TypeUtils.asFullyQualified(type);
            if (fq == null) {
                continue;
            }
            if (isHttpClient3(fq)) {
                // A type such as `List<NameValuePair>` is retyped along with its type arguments
                Set<String> unsupported = new TreeSet<>();
                unsupportedHttpClient3Classes(fq, unsupported, 0);
                for (String name : unsupported) {
                    analysis.problems.add("Uses `" + name + "`");
                }
            } else if (!analysis.declaredTypes.contains(fq.getFullyQualifiedName()) &&
                       extendsHttpClient3(fq, new HashSet<>())) {
                // Stays on 3.x where it is declared, so it cannot be handed to 4.x
                analysis.problems.add("Uses `" + fq.getFullyQualifiedName() + "`, which extends an HttpClient 3 type");
            }
        }
        for (J.Import anImport : cu.getImports()) {
            boolean onDemand = !anImport.isStatic() && "*".equals(anImport.getQualid().getSimpleName());
            if (importsHttpClient3(anImport) && !onDemand && !TYPES.containsKey(anImport.getTypeName())) {
                analysis.problems.add("Uses `" + anImport.getTypeName() + "`");
            }
        }
        if (analysis.declaresNameValuePair && analysis.usesHeader) {
            analysis.problems.add("Declares a `NameValuePair` beside a `Header`, which 4.x `Header` does not implement");
        }
        return new ArrayList<>(analysis.problems);
    }

    private static Set<String> declaredTypes(J.CompilationUnit cu) {
        Set<String> declared = new HashSet<>();
        new JavaIsoVisitor<Set<String>>() {
            @Override
            public J.ClassDeclaration visitClassDeclaration(J.ClassDeclaration classDecl, Set<String> declared) {
                if (classDecl.getType() != null) {
                    declared.add(classDecl.getType().getFullyQualifiedName());
                }
                return super.visitClassDeclaration(classDecl, declared);
            }
        }.visit(cu, declared);
        return declared;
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
        final Set<JavaType.Variable> releasedInFinally = new HashSet<>();
        final Set<String> declaredTypes;
        boolean declaresNameValuePair;
        boolean usesHeader;

        Analysis(Set<String> declaredTypes) {
            this.declaredTypes = declaredTypes;
        }

        // 3.x `Header` is a `NameValuePair`, which 4.x `Header` is not, so a `Header` handed to a declared
        // `NameValuePair` stops compiling
        private void checkDeclaredType(@Nullable JavaType type) {
            if (mentions(type, PACKAGE + ".NameValuePair")) {
                declaresNameValuePair = true;
            }
            checkHeader(type);
        }

        private void checkHeader(@Nullable JavaType type) {
            if (mentions(type, PACKAGE + ".Header")) {
                usesHeader = true;
            }
        }

        @Override
        public J.ClassDeclaration visitClassDeclaration(J.ClassDeclaration classDecl, Set<String> problems) {
            if (classDecl.getPrimaryConstructor() != null) {
                for (Statement component : classDecl.getPrimaryConstructor()) {
                    if (component instanceof J.VariableDeclarations && isHttpClient3(((J.VariableDeclarations) component).getType())) {
                        // A record has public accessors and a public constructor for its components
                        problems.add("Record `" + classDecl.getSimpleName() + "` has component `" +
                                     ((J.VariableDeclarations) component).getVariables().get(0).getSimpleName() +
                                     "` with an HttpClient 3 type");
                    }
                }
            }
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
            if (type != null) {
                if (!type.hasFlags(Flag.Private) && signatureUsesHttpClient3(type)) {
                    problems.add("Method `" + method.getSimpleName() + "` is not private and takes, returns or throws an HttpClient 3 type");
                } else if (signatureUsesHttpClient3(type)) {
                    J.Annotation annotation = frameworkAnnotation(method.getLeadingAnnotations());
                    if (annotation != null) {
                        problems.add("Method `" + method.getSimpleName() + "` takes, returns or throws an HttpClient 3 type " +
                                     "and is annotated with `@" + annotation.getSimpleName() + "`");
                    }
                }
                checkDeclaredType(type.getReturnType());
            }
            return super.visitMethodDeclaration(method, problems);
        }

        @Override
        public J.VariableDeclarations visitVariableDeclarations(J.VariableDeclarations multiVariable, Set<String> problems) {
            Cursor parent = getCursor().getParentTreeCursor();
            if (parent.getValue() instanceof J.Block && parent.getParentTreeCursor().getValue() instanceof J.ClassDeclaration &&
                isHttpClient3(multiVariable.getType())) {
                String field = multiVariable.getVariables().get(0).getSimpleName();
                J.ClassDeclaration owner = parent.getParentTreeCursor().getValue();
                if (!multiVariable.hasModifier(J.Modifier.Type.Private)) {
                    problems.add("Field `" + field + "` is not private and has an HttpClient 3 type");
                }
                boolean lombok = false;
                for (J.Annotation annotation : ListUtils.concatAll(owner.getLeadingAnnotations(), multiVariable.getLeadingAnnotations())) {
                    lombok |= generatesTypedMembers(annotation);
                }
                if (lombok) {
                    // Such as a constructor or getter that hands the 3.x type to other files
                    problems.add("Has Lombok generate members of `" + owner.getSimpleName() + "` from field `" + field + "`");
                }
                J.Annotation annotation = frameworkAnnotation(multiVariable.getLeadingAnnotations());
                if (annotation != null) {
                    // What a framework injects comes from elsewhere, such as a `@Bean` method that stays on 3.x
                    problems.add("Field `" + field + "` has an HttpClient 3 type and is annotated with `@" + annotation.getSimpleName() + "`");
                }
            }
            checkDeclaredType(multiVariable.getType());
            return super.visitVariableDeclarations(multiVariable, problems);
        }

        @Override
        public J.TypeCast visitTypeCast(J.TypeCast typeCast, Set<String> problems) {
            checkDeclaredType(typeCast.getType());
            return super.visitTypeCast(typeCast, problems);
        }

        @Override
        public J.InstanceOf visitInstanceOf(J.InstanceOf instanceOf, Set<String> problems) {
            if (instanceOf.getClazz() instanceof TypedTree) {
                JavaType type = ((TypedTree) instanceOf.getClazz()).getType();
                checkDeclaredType(type);
                if (TypeUtils.isOfClassType(type, PACKAGE + ".HttpException")) {
                    problems.add("Checks whether an exception is an `HttpException`, which code outside this file may throw");
                }
            }
            return super.visitInstanceOf(instanceOf, problems);
        }

        @Override
        public J.Try visitTry(J.Try aTry, Set<String> problems) {
            for (J.Try.Catch aCatch : aTry.getCatches()) {
                for (JavaType caught : caughtTypes(aCatch)) {
                    if (TypeUtils.isOfClassType(caught, PACKAGE + ".HttpException") && !executes(aTry)) {
                        // Only the 3.x calls that this file migrates throw a 4.x `ClientProtocolException` in its place
                        problems.add("Catches `HttpException` in a `try` block that does not execute a method");
                    }
                }
            }
            if (createsRequestEntity(aTry) && catchesOnlyForRequestEntity(aTry) == null) {
                problems.add("Creates a `StringRequestEntity` in a `try` block whose other exceptions are not known");
            }
            return super.visitTry(aTry, problems);
        }

        private boolean executes(J.Try aTry) {
            AtomicBoolean found = new AtomicBoolean();
            new InThisBlock<AtomicBoolean>() {
                @Override
                public J.MethodInvocation visitMethodInvocation(J.MethodInvocation method, AtomicBoolean found) {
                    if (EXECUTE.matches(method)) {
                        found.set(true);
                    }
                    return super.visitMethodInvocation(method, found);
                }
            }.visit(aTry.getResources() == null ? aTry.getBody() :
                    aTry.withCatches(emptyList()).withFinally(null), found);
            return found.get();
        }

        @Override
        public J.Identifier visitIdentifier(J.Identifier identifier, Set<String> problems) {
            JavaType.Variable field = identifier.getFieldType();
            if (field != null && !(field.getOwner() instanceof JavaType.Method) && isHttpClient3(field.getType())) {
                JavaType.FullyQualified owner = TypeUtils.asFullyQualified(field.getOwner());
                if (owner != null && !isHttpClient3(owner) && !declaredTypes.contains(owner.getFullyQualifiedName())) {
                    // Stays on 3.x where it is declared
                    problems.add("Refers to field `" + field.getName() + "` of `" + owner.getClassName() +
                                 "`, which has an HttpClient 3 type");
                }
            }
            checkHeader(identifier.getType());
            return super.visitIdentifier(identifier, problems);
        }

        @Override
        public J.MethodInvocation visitMethodInvocation(J.MethodInvocation method, Set<String> problems) {
            checkCall(method.getMethodType(), method.getSimpleName(), problems);
            checkArguments(method.getMethodType(), method.getArguments(), problems);
            checkHeader(method.getType());
            if (EXECUTE.matches(method)) {
                execution(method, problems);
            } else if (RELEASE_CONNECTION.matches(method)) {
                JavaType.Variable variable = localVariable(method.getSelect());
                if (variable != null && inFinally(getCursor())) {
                    releasedInFinally.add(variable);
                }
            } else if (responseRead(method) != null) {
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
            checkArguments(ctor, newClass.getArguments(), problems);
            if (NEW_STRING_REQUEST_ENTITY.matches(newClass)) {
                if (!isNonNullString(newClass.getArguments().get(2))) {
                    // A null charset encodes with the platform's default in 3.x, but with ISO-8859-1 in 4.x
                    problems.add("Creates a `StringRequestEntity` whose charset is not a literal or a constant");
                }
                if (!isMimeTypeLiteral(newClass.getArguments().get(1))) {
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
            if (isHttpClient3Class(type.getDeclaringType())) {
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
            if (declaredSignatureUsesHttpClient3(type)) {
                problems.add("Calls `" + typeName(type.getDeclaringType()) + "." + name +
                             "`, which takes, returns or throws an HttpClient 3 type");
            }
        }

        // An HttpClient 3 object handed where the code expects another type, such as `Object`, reaches code that this
        // migration does not see, which may cast it back to its 3.x type
        private void checkEscape(@Nullable Expression value, @Nullable JavaType target, String where, Set<String> problems) {
            if (value == null || target == null || target instanceof JavaType.Unknown ||
                !isHttpClient3(value.getType()) || isHttpClient3(target) ||
                // An exception handed on as a cause, and a class literal, which are retyped along with the file
                TypeUtils.isOfClassType(target, "java.lang.Throwable") || TypeUtils.isOfClassType(target, "java.lang.Exception") ||
                TypeUtils.isOfClassType(target, "java.lang.Class")) {
                return;
            }
            problems.add("Hands an HttpClient 3 object to " + where + " as `" + typeName(target) + "`");
        }

        private void checkArguments(JavaType.@Nullable Method type, List<Expression> arguments, Set<String> problems) {
            if (type == null || isHttpClient3Class(type.getDeclaringType()) || type.hasFlags(Flag.Private) ||
                TO_STRING_ONLY.contains(type.getDeclaringType().getFullyQualifiedName()) ||
                // Stubs a mock, whose type is retyped along with the file
                type.getDeclaringType().getFullyQualifiedName().startsWith("org.mockito.") ||
                READ_ONLY_METHODS.contains(type.getName()) || type.getName().startsWith("assert")) {
                return;
            }
            List<JavaType> parameters = type.getParameterTypes();
            for (int i = 0; i < arguments.size() && !parameters.isEmpty(); i++) {
                JavaType parameter = parameters.get(Math.min(i, parameters.size() - 1));
                if (i >= parameters.size() - 1 && parameter instanceof JavaType.Array && type.hasFlags(Flag.Varargs) &&
                    !(arguments.get(i).getType() instanceof JavaType.Array)) {
                    parameter = ((JavaType.Array) parameter).getElemType();
                }
                checkEscape(arguments.get(i), parameter, "`" + typeName(type.getDeclaringType()) + "." +
                        (type.isConstructor() ? "<init>" : type.getName()) + "`", problems);
            }
        }

        @Override
        public J.Assignment visitAssignment(J.Assignment assignment, Set<String> problems) {
            checkEscape(assignment.getAssignment(), assignment.getVariable().getType(), "a variable", problems);
            JavaType.Variable variable = localVariable(assignment.getVariable());
            if (variable != null && isHttpClient3(variable.getType())) {
                reassigned.add(variable);
            }
            return super.visitAssignment(assignment, problems);
        }

        @Override
        public J.VariableDeclarations.NamedVariable visitVariable(J.VariableDeclarations.NamedVariable variable, Set<String> problems) {
            checkEscape(variable.getInitializer(), variable.getType(), "a variable", problems);
            return super.visitVariable(variable, problems);
        }

        @Override
        public J.Return visitReturn(J.Return aReturn, Set<String> problems) {
            Object enclosing = getCursor().dropParentUntil(t -> t instanceof J.MethodDeclaration || t instanceof J.Lambda ||
                                                                 t == Cursor.ROOT_VALUE).getValue();
            if (enclosing instanceof J.MethodDeclaration && ((J.MethodDeclaration) enclosing).getMethodType() != null) {
                checkEscape(aReturn.getExpression(), ((J.MethodDeclaration) enclosing).getMethodType().getReturnType(),
                        "the caller of `" + ((J.MethodDeclaration) enclosing).getSimpleName() + "`", problems);
            }
            return super.visitReturn(aReturn, problems);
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
            executions.computeIfAbsent(variable, v -> new ArrayList<>())
                    .add(new Execution(getCursor().firstEnclosingOrThrow(J.Block.class), statement));
        }

        void checkResponseReads() {
            for (Map.Entry<JavaType.Variable, List<Execution>> e : executions.entrySet()) {
                if (!releasedInFinally.contains(e.getKey())) {
                    // 3.x's default connection manager takes back a connection that was not released, but 4.x's pool
                    // keeps it, so code that does not release it blocks once the pool runs out
                    problems.add("Does not release the connection of `" + e.getKey().getName() + "` in a `finally` block");
                }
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

    /**
     * Whether the source is part of 3.x itself, as in a module that compiles a copy of 3.x from its own sources. Such
     * a module has no dependency to change, and keeps 3.x along with the code that uses it.
     */
    static boolean declaresHttpClient3(@Nullable Tree tree) {
        if (tree instanceof J.CompilationUnit) {
            J.Package pkg = ((J.CompilationUnit) tree).getPackageDeclaration();
            return pkg != null && (pkg.getPackageName() + ".").startsWith(PACKAGE + ".");
        }
        return false;
    }

    static @Nullable JavaProject module(Tree tree) {
        return tree.getMarkers().findFirst(JavaProject.class).orElse(null);
    }

    static boolean usesHttpClient3(@Nullable Tree tree) {
        if (!(tree instanceof JavaSourceFile)) {
            return false;
        }
        JavaSourceFile source = (JavaSourceFile) tree;
        // The types in use leave out imports, such as a static import of a constant or one that is not used
        for (J.Import anImport : source.getImports()) {
            if (importsHttpClient3(anImport)) {
                return true;
            }
        }
        for (JavaType type : source.getTypesInUse().getTypesInUse()) {
            if (isHttpClient3(type)) {
                return true;
            }
        }
        return false;
    }

    static boolean importsHttpClient3(J.Import anImport) {
        return (anImport.getPackageName() + ".").startsWith(PACKAGE + ".");
    }
}
