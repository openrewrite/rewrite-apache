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
package org.openrewrite.apache.xmlbeans;

import lombok.Getter;
import org.openrewrite.ExecutionContext;
import org.openrewrite.Preconditions;
import org.openrewrite.Recipe;
import org.openrewrite.TreeVisitor;
import org.openrewrite.java.JavaIsoVisitor;
import org.openrewrite.java.MethodMatcher;
import org.openrewrite.java.search.UsesMethod;
import org.openrewrite.java.tree.Expression;
import org.openrewrite.java.tree.J;
import org.openrewrite.java.tree.JavaType;
import org.openrewrite.java.tree.Space;
import org.openrewrite.marker.Markers;

import static java.util.Collections.emptyList;
import static java.util.Collections.singletonList;
import static org.openrewrite.Tree.randomId;
import static org.openrewrite.apache.xmlbeans.ReplaceXmlOptionsPutWithSetters.XML_OPTIONS;
import static org.openrewrite.apache.xmlbeans.ReplaceXmlOptionsPutWithSetters.xmlOptionsConstant;

public class ReplaceSetLoadLineNumbersWithOption extends Recipe {

    private static final MethodMatcher SET_LOAD_LINE_NUMBERS = new MethodMatcher(XML_OPTIONS + " setLoadLineNumbers(String)");

    @Getter
    final String displayName = "Replace `XmlOptions.setLoadLineNumbers(String)`";

    @Getter
    final String description = "XMLBeans 5 removed `XmlOptions.setLoadLineNumbers(String)` along with the `String` option keys. " +
            "Replaces `setLoadLineNumbers(XmlOptions.LOAD_LINE_NUMBERS_END_ELEMENT)` with `setLoadLineNumbersEndElement()`, " +
            "which XMLBeans 5 added and which sets the same two options, and `setLoadLineNumbers(XmlOptions.LOAD_LINE_NUMBERS)` " +
            "with `setLoadLineNumbers()`. A call with any other argument is left alone.";

    @Override
    public TreeVisitor<?, ExecutionContext> getVisitor() {
        return Preconditions.check(new UsesMethod<>(SET_LOAD_LINE_NUMBERS), new JavaIsoVisitor<ExecutionContext>() {
            @Override
            public J.MethodInvocation visitMethodInvocation(J.MethodInvocation method, ExecutionContext ctx) {
                J.MethodInvocation m = super.visitMethodInvocation(method, ctx);
                if (!SET_LOAD_LINE_NUMBERS.matches(m) || m.getMethodType() == null) {
                    return m;
                }
                Expression argument = m.getArguments().get(0);
                String key = xmlOptionsConstant(argument);
                if (key == null) {
                    return m;
                }
                String name;
                if ("LOAD_LINE_NUMBERS_END_ELEMENT".equals(key)) {
                    name = "setLoadLineNumbersEndElement";
                } else if ("LOAD_LINE_NUMBERS".equals(key)) {
                    name = "setLoadLineNumbers";
                } else {
                    return m;
                }
                if (argument instanceof J.Identifier) {
                    maybeRemoveImport(XML_OPTIONS + "." + key);
                }
                JavaType.Method type = m.getMethodType()
                        .withName(name)
                        .withParameterNames(emptyList())
                        .withParameterTypes(emptyList());
                return m.withName(m.getName().withSimpleName(name).withType(type))
                        .withMethodType(type)
                        .withArguments(singletonList(new J.Empty(randomId(), Space.EMPTY, Markers.EMPTY)));
            }
        });
    }
}
