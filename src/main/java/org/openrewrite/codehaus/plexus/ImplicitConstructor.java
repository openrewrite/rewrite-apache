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

import org.openrewrite.java.tree.J;
import org.openrewrite.java.tree.JavaCoordinates;
import org.openrewrite.java.tree.Space;
import org.openrewrite.java.tree.Statement;

/**
 * Writes out the constructor that the compiler gives a class without one, for when its {@code super()} no longer exists.
 */
final class ImplicitConstructor {

    private ImplicitConstructor() {
    }

    static boolean isPresent(J.ClassDeclaration classDecl) {
        for (Statement statement : classDecl.getBody().getStatements()) {
            if (statement instanceof J.MethodDeclaration && ((J.MethodDeclaration) statement).isConstructor()) {
                return false;
            }
        }
        return true;
    }

    /**
     * Puts the closing brace of an empty {@code {}} on a line of its own, as the template leaves it where it is.
     */
    static J.ClassDeclaration makeRoom(J.ClassDeclaration classDecl) {
        J.Block body = classDecl.getBody();
        if (!body.getStatements().isEmpty() || !body.getEnd().isEmpty()) {
            return classDecl;
        }
        return classDecl.withBody(body.withEnd(Space.format("\n" + classDecl.getPrefix().getIndent())));
    }

    static String withBody(J.ClassDeclaration classDecl, String body) {
        return accessModifier(classDecl) + classDecl.getSimpleName() + "() {" + body + "}";
    }

    private static String accessModifier(J.ClassDeclaration classDecl) {
        if (classDecl.hasModifier(J.Modifier.Type.Public)) {
            return "public ";
        }
        if (classDecl.hasModifier(J.Modifier.Type.Protected)) {
            return "protected ";
        }
        return classDecl.hasModifier(J.Modifier.Type.Private) ? "private " : "";
    }

    static JavaCoordinates coordinates(J.ClassDeclaration classDecl) {
        for (Statement statement : classDecl.getBody().getStatements()) {
            if (statement instanceof J.MethodDeclaration) {
                return statement.getCoordinates().before();
            }
        }
        return classDecl.getBody().getCoordinates().lastStatement();
    }
}
