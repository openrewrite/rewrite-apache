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
import org.openrewrite.java.marker.JavaProject;
import org.openrewrite.java.tree.J;
import org.openrewrite.marker.SearchResult;

import java.util.HashMap;
import java.util.Map;

import static org.openrewrite.apache.httpclient3.CommonsHttpClient3.problems;
import static org.openrewrite.apache.httpclient3.CommonsHttpClient3.usesHttpClient3;

@EqualsAndHashCode(callSuper = false)
@Value
public class FindCommonsHttpClient3Modules extends ScanningRecipe<FindCommonsHttpClient3Modules.Accumulator> {

    @Option(displayName = "Migration",
            description = "Which modules to mark, by how much of their Commons HttpClient 3.x code " +
                          "`MigrateCommonsHttpClient3Code` migrates: `complete` where it migrates every source file, " +
                          "including modules whose sources do not use 3.x when no module keeps any; `partial` where it migrates some source files " +
                          "but leaves others on 3.x; `some` where it migrates at least one source file.",
            valid = {"complete", "partial", "some"},
            example = "complete")
    String migration;

    String displayName = "Find modules by how much of their Commons HttpClient 3.x code migrates";

    String description = "Marks the source files of modules by how much of their Commons HttpClient 3.x code " +
                         "`MigrateCommonsHttpClient3Code` migrates to HttpClient 4.5.x. " +
                         "This recipe is intended to be used as a precondition for changing dependencies along with that code.";

    public static class Accumulator {
        final Map<JavaProject, int[]> files = new HashMap<>();
        boolean anyLeft;
    }

    @Override
    public Accumulator getInitialValue(ExecutionContext ctx) {
        return new Accumulator();
    }

    @Override
    public TreeVisitor<?, ExecutionContext> getScanner(Accumulator acc) {
        return new TreeVisitor<Tree, ExecutionContext>() {
            @Override
            public @Nullable Tree visit(@Nullable Tree tree, ExecutionContext ctx) {
                if (usesHttpClient3(tree)) {
                    // Kotlin and Groovy sources are not migrated
                    boolean left = !(tree instanceof J.CompilationUnit) || !problems((J.CompilationUnit) tree).isEmpty();
                    acc.anyLeft |= left;
                    tree.getMarkers().findFirst(JavaProject.class).ifPresent(project ->
                            acc.files.computeIfAbsent(project, p -> new int[2])[left ? 1 : 0]++);
                }
                return tree;
            }
        };
    }

    @Override
    public TreeVisitor<?, ExecutionContext> getVisitor(Accumulator acc) {
        return new TreeVisitor<Tree, ExecutionContext>() {
            @Override
            public @Nullable Tree visit(@Nullable Tree tree, ExecutionContext ctx) {
                if (tree == null) {
                    return null;
                }
                JavaProject project = tree.getMarkers().findFirst(JavaProject.class).orElse(null);
                if (project == null) {
                    return tree;
                }
                int[] counts = acc.files.getOrDefault(project, new int[2]);
                int migrated = counts[0];
                int left = counts[1];
                boolean matches;
                switch (migration) {
                    case "complete":
                        // A module without 3.x sources of its own, such as a parent, may declare the dependency
                        // for others that keep using it
                        matches = left == 0 && (migrated > 0 || !acc.anyLeft);
                        break;
                    case "partial":
                        matches = migrated > 0 && left > 0;
                        break;
                    default:
                        matches = migrated > 0;
                }
                return matches ? SearchResult.found(tree, "Commons HttpClient 3.x migration: " + migration) : tree;
            }
        };
    }
}
