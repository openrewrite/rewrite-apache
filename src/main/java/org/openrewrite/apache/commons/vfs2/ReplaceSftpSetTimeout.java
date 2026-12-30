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
package org.openrewrite.apache.commons.vfs2;

import lombok.EqualsAndHashCode;
import lombok.Value;
import org.openrewrite.ExecutionContext;
import org.openrewrite.Preconditions;
import org.openrewrite.Recipe;
import org.openrewrite.TreeVisitor;
import org.openrewrite.java.JavaIsoVisitor;
import org.openrewrite.java.JavaParser;
import org.openrewrite.java.JavaTemplate;
import org.openrewrite.java.MethodMatcher;
import org.openrewrite.java.search.UsesMethod;
import org.openrewrite.java.tree.Expression;
import org.openrewrite.java.tree.J;
import org.openrewrite.java.tree.JavaType;
import org.openrewrite.staticanalysis.SimplifyDurationCreationUnits;

@EqualsAndHashCode(callSuper = false)
@Value
public class ReplaceSftpSetTimeout extends Recipe {

    private static final MethodMatcher SET_TIMEOUT = new MethodMatcher(
            "org.apache.commons.vfs2.provider.sftp.SftpFileSystemConfigBuilder setTimeout(org.apache.commons.vfs2.FileSystemOptions, java.lang.Integer)");

    String displayName = "Use `SftpFileSystemConfigBuilder.setSessionTimeout` instead of deprecated `setTimeout`";

    String description = "Since Commons VFS 2.8 `SftpFileSystemConfigBuilder.setTimeout(FileSystemOptions, Integer)` is deprecated in favor of " +
            "`setSessionTimeout(FileSystemOptions, Duration)`. A timeout that can be `null` stays `null`, which leaves the session without a timeout.";

    @Override
    public TreeVisitor<?, ExecutionContext> getVisitor() {
        return Preconditions.check(new UsesMethod<>(SET_TIMEOUT), new JavaIsoVisitor<ExecutionContext>() {
            @Override
            public J.MethodInvocation visitMethodInvocation(J.MethodInvocation method, ExecutionContext ctx) {
                J.MethodInvocation m = super.visitMethodInvocation(method, ctx);
                if (!SET_TIMEOUT.matches(m) || m.getSelect() == null) {
                    return m;
                }
                Expression timeout = m.getArguments().get(1);
                maybeAddImport("java.time.Duration");
                maybeAddImport("java.util.Optional");
                doAfterVisit(new SimplifyDurationCreationUnits().getVisitor());
                J.MethodInvocation replaced = JavaTemplate.builder("#{any()}.setSessionTimeout(#{any()}, " + duration(timeout) + ")")
                        .imports("java.time.Duration", "java.util.Optional")
                        .javaParser(JavaParser.fromJavaVersion().classpathFromResources(ctx, "commons-vfs2"))
                        .build()
                        .apply(getCursor(), m.getCoordinates().replace(), m.getSelect(), m.getArguments().get(0), timeout);
                return replaced.getPadding().withSelect(replaced.getPadding().getSelect().withAfter(m.getPadding().getSelect().getAfter()));
            }

            private String duration(Expression timeout) {
                if (J.Literal.isLiteralValue(timeout, null)) {
                    return "#{any()}";
                }
                return timeout.getType() instanceof JavaType.Primitive ?
                        "Duration.ofMillis(#{any()})" :
                        "Optional.ofNullable(#{any()}).map(Duration::ofMillis).orElse(null)";
            }
        });
    }
}
