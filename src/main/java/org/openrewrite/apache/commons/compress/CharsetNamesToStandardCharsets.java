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
package org.openrewrite.apache.commons.compress;

import lombok.Getter;
import org.jspecify.annotations.Nullable;
import org.openrewrite.Cursor;
import org.openrewrite.ExecutionContext;
import org.openrewrite.Preconditions;
import org.openrewrite.Recipe;
import org.openrewrite.TreeVisitor;
import org.openrewrite.java.JavaTemplate;
import org.openrewrite.java.JavaVisitor;
import org.openrewrite.java.search.UsesType;
import org.openrewrite.java.tree.*;

public class CharsetNamesToStandardCharsets extends Recipe {
    private static final String CHARSET_NAMES = "org.apache.commons.compress.utils.CharsetNames";
    private static final String STANDARD_CHARSETS = "java.nio.charset.StandardCharsets";

    @Getter
    final String displayName = "Replace `CharsetNames` with `StandardCharsets`";

    @Getter
    final String description = "Replace the Apache Commons Compress `CharsetNames` constants with the name of the matching " +
            "`StandardCharsets` constant, such as `StandardCharsets.UTF_8.name()`. Constants in annotations, `case` labels " +
            "and the values of `final` variables are left alone, as those may need a constant expression.";

    @Override
    public TreeVisitor<?, ExecutionContext> getVisitor() {
        return Preconditions.check(new UsesType<>(CHARSET_NAMES, false), new JavaVisitor<ExecutionContext>() {
            @Override
            public J visitImport(J.Import import_, ExecutionContext ctx) {
                return import_;
            }

            @Override
            public J visitFieldAccess(J.FieldAccess fieldAccess, ExecutionContext ctx) {
                return isCharsetName(fieldAccess.getName().getFieldType()) ?
                        replace(fieldAccess, fieldAccess.getSimpleName()) :
                        super.visitFieldAccess(fieldAccess, ctx);
            }

            @Override
            public J visitIdentifier(J.Identifier identifier, ExecutionContext ctx) {
                return isCharsetName(identifier.getFieldType()) ?
                        replace(identifier, identifier.getSimpleName()) :
                        super.visitIdentifier(identifier, ctx);
            }

            private boolean isCharsetName(JavaType.@Nullable Variable fieldType) {
                return fieldType != null && TypeUtils.isOfClassType(fieldType.getOwner(), CHARSET_NAMES);
            }

            private J replace(Expression constant, String name) {
                if (mayNeedConstantExpression()) {
                    return constant;
                }
                maybeRemoveImport(CHARSET_NAMES);
                maybeAddImport(STANDARD_CHARSETS);
                return JavaTemplate.builder("StandardCharsets." + name + ".name()")
                        .imports(STANDARD_CHARSETS)
                        .build()
                        .apply(getCursor(), constant.getCoordinates().replace());
            }

            private boolean mayNeedConstantExpression() {
                if (getCursor().firstEnclosing(J.Annotation.class) != null) {
                    return true;
                }
                Cursor child = getCursor();
                Cursor parent = child.getParentTreeCursor();
                while (parent.getValue() instanceof J.Binary ||
                        parent.getValue() instanceof J.Parentheses ||
                        parent.getValue() instanceof J.Ternary ||
                        parent.getValue() instanceof J.TypeCast) {
                    child = parent;
                    parent = child.getParentTreeCursor();
                }
                if (isAnnotationMemberDefault(parent)) {
                    return true;
                }
                if (parent.getValue() instanceof J.Case) {
                    return ((J.Case) parent.getValue()).getCaseLabels().contains(child.getValue());
                }
                if (parent.getValue() instanceof J.VariableDeclarations.NamedVariable) {
                    JavaType.Variable variableType = ((J.VariableDeclarations.NamedVariable) parent.getValue()).getVariableType();
                    return variableType == null || variableType.hasFlags(Flag.Final);
                }
                return false;
            }

            private boolean isAnnotationMemberDefault(Cursor parent) {
                Cursor declaration = parent.getValue() instanceof J.NewArray ? parent.getParentTreeCursor() : parent;
                return declaration.getValue() instanceof J.MethodDeclaration;
            }
        });
    }
}
