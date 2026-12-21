/*
 * Copyright 2024 the original author or authors.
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
package org.openrewrite.apache.cassandra;

import lombok.EqualsAndHashCode;
import lombok.Value;
import org.openrewrite.ExecutionContext;
import org.openrewrite.Preconditions;
import org.openrewrite.Recipe;
import org.openrewrite.TreeVisitor;
import org.openrewrite.java.JavaIsoVisitor;
import org.openrewrite.java.search.UsesType;
import org.openrewrite.java.tree.J;
import org.openrewrite.java.tree.JavaType;
import org.openrewrite.java.tree.TypeUtils;

import java.util.ArrayList;
import java.util.List;

@EqualsAndHashCode(callSuper = false)
@Value
public class ReorderCodecNotFoundCatch extends Recipe {

    private static final String CODEC_NOT_FOUND = "com.datastax.oss.driver.api.core.type.codec.CodecNotFoundException";
    private static final String DRIVER_EXCEPTION = "com.datastax.oss.driver.api.core.DriverException";

    String displayName = "Catch `CodecNotFoundException` before `DriverException`";

    String description = "Since driver 4.15.0 `CodecNotFoundException` extends `DriverException` instead of `RuntimeException`. " +
            "A `catch (DriverException e)` placed before a `catch (CodecNotFoundException e)` no longer compiles because " +
            "the second clause is unreachable, so the `CodecNotFoundException` clause is moved ahead of the `DriverException` one.";

    @Override
    public TreeVisitor<?, ExecutionContext> getVisitor() {
        return Preconditions.check(new UsesType<>(CODEC_NOT_FOUND, false), new JavaIsoVisitor<ExecutionContext>() {
            @Override
            public J.Try visitTry(J.Try tryable, ExecutionContext ctx) {
                J.Try t = super.visitTry(tryable, ctx);
                List<J.Try.Catch> catches = new ArrayList<>(t.getCatches());
                boolean changed = false;
                for (int i = 0; i < catches.size(); i++) {
                    if (!isCatchOf(catches.get(i), DRIVER_EXCEPTION)) {
                        continue;
                    }
                    for (int j = i + 1; j < catches.size(); j++) {
                        if (isCatchOf(catches.get(j), CODEC_NOT_FOUND)) {
                            J.Try.Catch driver = catches.get(i);
                            J.Try.Catch codec = catches.get(j);
                            catches.remove(j);
                            catches.add(i, codec.withPrefix(driver.getPrefix()));
                            catches.set(i + 1, driver.withPrefix(codec.getPrefix()));
                            changed = true;
                            break;
                        }
                    }
                    if (changed) {
                        break;
                    }
                }
                return changed ? t.withCatches(catches) : t;
            }

            private boolean isCatchOf(J.Try.Catch c, String fqn) {
                JavaType type = c.getParameter().getTree().getType();
                if (type instanceof JavaType.MultiCatch) {
                    for (JavaType alternative : ((JavaType.MultiCatch) type).getThrowableTypes()) {
                        if (TypeUtils.isOfClassType(alternative, fqn)) {
                            return true;
                        }
                    }
                    return false;
                }
                return TypeUtils.isOfClassType(type, fqn);
            }
        });
    }
}
