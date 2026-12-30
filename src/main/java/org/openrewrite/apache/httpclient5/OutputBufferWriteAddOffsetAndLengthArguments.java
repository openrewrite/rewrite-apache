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
import lombok.Value;
import org.openrewrite.ExecutionContext;
import org.openrewrite.Preconditions;
import org.openrewrite.Recipe;
import org.openrewrite.TreeVisitor;
import org.openrewrite.internal.ListUtils;
import org.openrewrite.java.JavaIsoVisitor;
import org.openrewrite.java.JavaParser;
import org.openrewrite.java.JavaTemplate;
import org.openrewrite.java.MethodMatcher;
import org.openrewrite.java.search.UsesMethod;
import org.openrewrite.java.tree.Expression;
import org.openrewrite.java.tree.J;
import org.openrewrite.java.tree.TextComment;
import org.openrewrite.marker.Markers;

import java.util.List;

@EqualsAndHashCode(callSuper = false)
@Value
public class OutputBufferWriteAddOffsetAndLengthArguments extends Recipe {
    private static final String WRITE_PATTERN = "org.apache.hc.core5.http.nio.support.classic.SharedOutputBuffer write(byte[])";
    private static final MethodMatcher WRITE_MATCHER = new MethodMatcher(WRITE_PATTERN);

    String displayName = "Adds offset and length arguments to the write method of SharedOutputBuffer";

    String description = "In Apache Http Client 5.x migration, the shortened form of the `write(byte[])` has been removed.";

    @Override
    public TreeVisitor<?, ExecutionContext> getVisitor() {
        return Preconditions.check(new UsesMethod<>(WRITE_MATCHER), new JavaIsoVisitor<ExecutionContext>() {
            @Override
            public J.MethodInvocation visitMethodInvocation(J.MethodInvocation method, ExecutionContext ctx) {
                J.MethodInvocation m =  super.visitMethodInvocation(method, ctx);
                if (WRITE_MATCHER.matches(m)) {
                    Expression firstArg = m.getArguments().get(0);
                    JavaTemplate after = JavaTemplate
                            .builder("#{any(byte[])}, 0, #{any(byte[])}.length")
                            .javaParser(JavaParser.fromJavaVersion().classpathFromResources(ctx, "httpcore5"))
                            .build();
                    if (firstArg instanceof J.NewArray && ((J.NewArray) firstArg).getInitializer() != null) {
                        List<Expression> bytes = ((J.NewArray) firstArg).getInitializer();
                        int length = bytes.get(0) instanceof J.Empty ? 0 : bytes.size();
                        return JavaTemplate.builder("#{any(byte[])}, 0, " + length)
                                .build()
                                .apply(updateCursor(m), m.getCoordinates().replaceArguments(), firstArg);
                    }
                    if (new RepeatableByteArrayArgumentMatcher().matches(firstArg)) {
                        return after.apply(updateCursor(m), m.getCoordinates().replaceArguments(), firstArg, firstArg);
                    }
                    if (new NonRepeatableByteArrayArgumentMatcher().matches(firstArg)) {
                        return after.apply(updateCursor(m), m.getCoordinates().replaceArguments(), firstArg, firstArg)
                                .withComments(ListUtils.concat(m.getComments(),
                                        new TextComment(true, " TODO: Please check that repeated obtaining of byte[] is safe here ", m.getPrefix().getWhitespace(), Markers.EMPTY)));
                    }
                }
                return m;
            }
        });
    }
}
