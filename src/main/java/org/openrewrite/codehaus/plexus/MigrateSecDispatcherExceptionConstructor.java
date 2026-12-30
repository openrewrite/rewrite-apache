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
package org.openrewrite.codehaus.plexus;

import lombok.Getter;
import org.openrewrite.*;
import org.openrewrite.java.JavaParser;
import org.openrewrite.java.JavaTemplate;
import org.openrewrite.java.JavaVisitor;
import org.openrewrite.java.MethodMatcher;
import org.openrewrite.java.search.UsesType;
import org.openrewrite.java.tree.*;

import java.util.List;

public class MigrateSecDispatcherExceptionConstructor extends Recipe {

    private static final String SEC_DISPATCHER_EXCEPTION = "org.sonatype.plexus.components.sec.dispatcher.SecDispatcherException";
    private static final MethodMatcher NO_ARGUMENT_CONSTRUCTOR = new MethodMatcher(SEC_DISPATCHER_EXCEPTION + " <constructor>()");

    @Getter
    final String displayName = "Pass a message to the constructor of `SecDispatcherException`";

    @Getter
    final String description = "`org.codehaus.plexus:plexus-sec-dispatcher` 2.0 has no constructor of " +
            "`SecDispatcherException` without arguments. This passes the `null` message that constructor left the " +
            "exception with.";

    @Override
    public TreeVisitor<?, ExecutionContext> getVisitor() {
        return Preconditions.check(new UsesType<>(SEC_DISPATCHER_EXCEPTION, false), new JavaVisitor<ExecutionContext>() {

            @Override
            public boolean isAcceptable(SourceFile sourceFile, ExecutionContext ctx) {
                // the template writes Java
                return sourceFile instanceof J.CompilationUnit;
            }

            @Override
            public J visitNewClass(J.NewClass newClass, ExecutionContext ctx) {
                J.NewClass nc = (J.NewClass) super.visitNewClass(newClass, ctx);
                if (nc.getClazz() == null || !TypeUtils.isOfClassType(nc.getClazz().getType(), SEC_DISPATCHER_EXCEPTION) ||
                    !hasNoArguments(nc.getArguments())) {
                    return nc;
                }
                // the cast picks the constructor that takes a message over the one that takes a cause
                J.NewClass replaced = JavaTemplate.builder("new SecDispatcherException((String) null)")
                        .imports(SEC_DISPATCHER_EXCEPTION)
                        .javaParser(JavaParser.fromJavaVersion().dependsOn(PlexusSecurityStubs.CODEHAUS_2_0))
                        .build()
                        .apply(getCursor(), nc.getCoordinates().replace());
                JavaType.Method anonymousType = nc.getMethodType();
                if (nc.getBody() == null || anonymousType == null || replaced.getMethodType() == null) {
                    return replaced.withBody(nc.getBody());
                }
                return nc.withArguments(replaced.getArguments())
                        .withMethodType(anonymousType
                                .withParameterTypes(replaced.getMethodType().getParameterTypes())
                                .withParameterNames(replaced.getMethodType().getParameterNames()));
            }

            @Override
            public J visitMethodInvocation(J.MethodInvocation method, ExecutionContext ctx) {
                J.MethodInvocation mi = (J.MethodInvocation) super.visitMethodInvocation(method, ctx);
                if (!"super".equals(mi.getSimpleName()) || !NO_ARGUMENT_CONSTRUCTOR.matches(mi)) {
                    return mi;
                }
                return superCall("super((String) null);").apply(getCursor(), mi.getCoordinates().replace());
            }

            @Override
            public J visitMethodDeclaration(J.MethodDeclaration method, ExecutionContext ctx) {
                J.MethodDeclaration md = (J.MethodDeclaration) super.visitMethodDeclaration(method, ctx);
                J.ClassDeclaration enclosing = getCursor().firstEnclosing(J.ClassDeclaration.class);
                if (!md.isConstructor() || md.getBody() == null || enclosing == null || !extendsSecDispatcherException(enclosing)) {
                    return md;
                }
                List<Statement> statements = md.getBody().getStatements();
                if (!statements.isEmpty() && statements.get(0) instanceof J.MethodInvocation) {
                    String first = ((J.MethodInvocation) statements.get(0)).getSimpleName();
                    if ("this".equals(first) || "super".equals(first)) {
                        return md;
                    }
                }
                updateCursor(md);
                return superCall("super((String) null);").apply(getCursor(), md.getBody().getCoordinates().firstStatement());
            }

            @Override
            public J visitClassDeclaration(J.ClassDeclaration classDecl, ExecutionContext ctx) {
                J.ClassDeclaration cd = (J.ClassDeclaration) super.visitClassDeclaration(classDecl, ctx);
                if (!extendsSecDispatcherException(cd) || !ImplicitConstructor.isPresent(cd)) {
                    return cd;
                }
                cd = ImplicitConstructor.makeRoom(cd);
                updateCursor(cd);
                return superCall(ImplicitConstructor.withBody(cd, "super((String) null);"))
                        .apply(getCursor(), ImplicitConstructor.coordinates(cd));
            }

            private JavaTemplate superCall(String code) {
                return JavaTemplate.builder(code)
                        .contextSensitive()
                        .javaParser(JavaParser.fromJavaVersion().dependsOn(PlexusSecurityStubs.CODEHAUS_2_0))
                        .build();
            }
        });
    }

    private static boolean extendsSecDispatcherException(J.ClassDeclaration classDecl) {
        return classDecl.getExtends() != null &&
               TypeUtils.isOfClassType(classDecl.getExtends().getType(), SEC_DISPATCHER_EXCEPTION);
    }

    private static boolean hasNoArguments(List<Expression> arguments) {
        return arguments.isEmpty() || arguments.size() == 1 && arguments.get(0) instanceof J.Empty;
    }
}
