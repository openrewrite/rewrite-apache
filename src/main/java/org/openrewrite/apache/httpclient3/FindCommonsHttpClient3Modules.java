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
import org.openrewrite.apache.httpclient5.ModuleOverridesHttpClient4Library;
import org.openrewrite.gradle.marker.GradleDependencyConfiguration;
import org.openrewrite.gradle.marker.GradleProject;
import org.openrewrite.java.JavaIsoVisitor;
import org.openrewrite.java.marker.JavaProject;
import org.openrewrite.java.tree.J;
import org.openrewrite.marker.SearchResult;
import org.openrewrite.maven.MavenExecutionContextView;
import org.openrewrite.maven.tree.MavenResolutionResult;
import org.openrewrite.maven.tree.ResolvedDependency;
import org.openrewrite.maven.tree.Scope;
import org.openrewrite.quark.Quark;
import org.openrewrite.remote.Remote;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import static org.openrewrite.apache.httpclient3.CommonsHttpClient3.*;

@EqualsAndHashCode(callSuper = false)
@Value
public class FindCommonsHttpClient3Modules extends ScanningRecipe<FindCommonsHttpClient3Modules.Accumulator> {

    private static final String COMMONS_HTTPCLIENT = "commons-httpclient";
    private static final String HTTPCOMPONENTS = "org.apache.httpcomponents";
    private static final String HTTPCLIENT = "httpclient";

    // A 3.x class named in text, such as `class="org.apache.commons.httpclient.HttpClient"` in an XML configuration
    private static final Pattern CLASS_NAME = Pattern.compile("org\\.apache\\.commons\\.httpclient\\.(?:[a-z_$][\\w$]*\\.)*[A-Z]");
    // What comes right before a logger named for a 3.x class in a logging configuration, which needs nothing of 3.x,
    // such as `log4j.logger.`, `logging.level.`, `logger.http.name = ` or `<logger name="`
    private static final Pattern LOGGER_NAME = Pattern.compile(
            "(?i)(?:\\b(?:logger|category|logging\\.level)\\.(?:[\\w-]+\\.)*|\\blogger\\.[\\w-]+\\.name\\s*=\\s*|" +
            "<(?:logger|category)\\b[^>]*\\bname\\s*=\\s*[\"'])$");

    @Option(displayName = "Dependency change",
            description = "Which modules to mark, by what the migration of their Commons HttpClient 3.x code to 4.5.x " +
                          "does to their dependencies. " +
                          "`commons-httpclient` is replaced or removed only where nothing in the repository may still need it: " +
                          "every Java source file that uses 3.x migrates, no other file names a 3.x class, every module " +
                          "that declares `commons-httpclient` has 3.x code that migrates, none declares it as provided by its " +
                          "runtime, and `UpgradeApacheHttpClient_5` skips none that uses it. " +
                          "`replace` marks the modules where `commons-httpclient` becomes `httpclient`, as they do not declare it; " +
                          "`remove` those where it is removed, as they declare `httpclient` on their compile classpath already; " +
                          "`add` those where a source file migrates and that do not declare `httpclient` on their compile classpath; " +
                          "`migrated` those where a source file migrates.",
            valid = {"replace", "remove", "add", "migrated"},
            example = "replace")
    String change;

    String displayName = "Find modules by what the Commons HttpClient 3.x migration changes in their dependencies";

    String description = "Marks the source files of modules by what migrating their Commons HttpClient 3.x code to " +
                         "HttpClient 4.5.x with `MigrateCommonsHttpClient3Code` changes in their dependencies. " +
                         "This recipe is intended to be used as a precondition for changing dependencies along with that code.";

    static class Module {
        // A Java source file that uses 3.x migrates
        boolean migrated;
        // A source file that uses 3.x stays on it
        boolean left;
        // A string literal or a non-Java file names a 3.x class
        boolean named;
        // Compiles 3.x from its own sources
        boolean declaring;
        boolean declaresCommonsHttpClient;
        // Declares `commons-httpclient` as provided by its runtime, which does not provide `httpclient`
        boolean commonsHttpClientProvided;
        boolean declaresHttpClient;
        boolean httpClientOnCompileClasspath;
        // A Maven module of `pom` packaging, whose dependencies are its children's
        boolean aggregator;
        // Skipped by `UpgradeApacheHttpClient_5`, so its 3.x code stays there
        boolean restAssured;
    }

    public static class Accumulator {
        final Map<JavaProject, Module> modules = new HashMap<>();
        final ModuleOverridesHttpClient4Library.Accumulator overridesHttpClient4Library;

        @Nullable
        Boolean dependencyStays;

        Accumulator(ModuleOverridesHttpClient4Library.Accumulator overridesHttpClient4Library) {
            this.overridesHttpClient4Library = overridesHttpClient4Library;
        }

        Module module(JavaProject project) {
            return modules.computeIfAbsent(project, p -> new Module());
        }

        // Whether anything in the repository may still need `commons-httpclient` once the migrated code is on 4.x
        boolean dependencyStays() {
            if (dependencyStays == null) {
                boolean anyMigrated = false;
                boolean stays = false;
                for (Map.Entry<JavaProject, Module> e : modules.entrySet()) {
                    Module m = e.getValue();
                    anyMigrated |= m.migrated;
                    boolean skippedByHttpClient5 = m.restAssured || overridesHttpClient4Library.tied().contains(e.getKey());
                    stays |= m.left || m.named || m.declaring || m.commonsHttpClientProvided ||
                             // Used at runtime, by a library, a configuration or generated sources
                             m.declaresCommonsHttpClient && !m.migrated && !m.aggregator ||
                             skippedByHttpClient5 && (m.migrated || m.declaresCommonsHttpClient);
                }
                dependencyStays = stays || !anyMigrated;
            }
            return dependencyStays;
        }
    }

    @Override
    public Accumulator getInitialValue(ExecutionContext ctx) {
        return new Accumulator(new ModuleOverridesHttpClient4Library(null).getInitialValue(ctx));
    }

    @Override
    public TreeVisitor<?, ExecutionContext> getScanner(Accumulator acc) {
        TreeVisitor<?, ExecutionContext> overridesHttpClient4Library = new ModuleOverridesHttpClient4Library(null)
                .getScanner(acc.overridesHttpClient4Library);
        return new TreeVisitor<Tree, ExecutionContext>() {
            @Override
            public @Nullable Tree visit(@Nullable Tree tree, ExecutionContext ctx) {
                JavaProject project = tree == null ? null : module(tree);
                if (project == null) {
                    return tree;
                }
                overridesHttpClient4Library.visit(tree, ctx);
                Module module = acc.module(project);
                if (declaresHttpClient3(tree)) {
                    module.declaring = true;
                }
                if (usesHttpClient3(tree)) {
                    // Kotlin and Groovy sources are not migrated
                    if (tree instanceof J.CompilationUnit && problems((J.CompilationUnit) tree).isEmpty()) {
                        module.migrated = true;
                    } else {
                        module.left = true;
                    }
                }
                if (!module.named && tree instanceof SourceFile && namesHttpClient3Class((SourceFile) tree)) {
                    module.named = true;
                }
                tree.getMarkers().findFirst(MavenResolutionResult.class).map(currentMrr -> MavenExecutionContextView.view(ctx).getResolutionResult(currentMrr)).ifPresent(maven -> maven(maven, module));
                tree.getMarkers().findFirst(GradleProject.class).ifPresent(gradle -> gradle(gradle, module));
                return tree;
            }
        };
    }

    private static void maven(MavenResolutionResult maven, Module module) {
        module.aggregator = "pom".equals(maven.getPom().getPackaging());
        // A scope's list holds every dependency on that scope's classpath, so the compile classpath holds those
        // of `provided` scope too, which the runtime classpath does not
        boolean commonsCompile = isDirect(maven.findDependencies(COMMONS_HTTPCLIENT, COMMONS_HTTPCLIENT, Scope.Compile)) ||
                                 isDirect(maven.findDependencies(COMMONS_HTTPCLIENT, COMMONS_HTTPCLIENT, Scope.Provided));
        boolean commonsRuntime = isDirect(maven.findDependencies(COMMONS_HTTPCLIENT, COMMONS_HTTPCLIENT, Scope.Runtime));
        module.declaresCommonsHttpClient = commonsCompile || commonsRuntime ||
                                          isDirect(maven.findDependencies(COMMONS_HTTPCLIENT, COMMONS_HTTPCLIENT, Scope.Test));
        module.commonsHttpClientProvided = commonsCompile && !commonsRuntime;
        module.httpClientOnCompileClasspath = isDirect(maven.findDependencies(HTTPCOMPONENTS, HTTPCLIENT, Scope.Compile)) ||
                                              isDirect(maven.findDependencies(HTTPCOMPONENTS, HTTPCLIENT, Scope.Provided));
        module.declaresHttpClient = module.httpClientOnCompileClasspath ||
                                    isDirect(maven.findDependencies(HTTPCOMPONENTS, HTTPCLIENT, Scope.Runtime)) ||
                                    isDirect(maven.findDependencies(HTTPCOMPONENTS, HTTPCLIENT, Scope.Test));
        // As `UpgradeApacheHttpClient_5`'s precondition finds it
        module.restAssured = !maven.findDependencies("io.rest-assured", "rest-assured", Scope.Compile).isEmpty();
    }

    private static boolean isDirect(List<ResolvedDependency> dependencies) {
        for (ResolvedDependency dependency : dependencies) {
            if (dependency.isDirect()) {
                return true;
            }
        }
        return false;
    }

    private static void gradle(GradleProject gradle, Module module) {
        for (GradleDependencyConfiguration configuration : gradle.getConfigurations()) {
            module.declaresCommonsHttpClient |= configuration.findRequestedDependency(COMMONS_HTTPCLIENT, COMMONS_HTTPCLIENT) != null;
            module.declaresHttpClient |= configuration.findRequestedDependency(HTTPCOMPONENTS, HTTPCLIENT) != null;
            // As `UpgradeApacheHttpClient_5`'s precondition finds it, which does not tell Gradle configurations apart
            module.restAssured |= configuration.findResolvedDependency("io.rest-assured", "rest-assured") != null;
        }
        GradleDependencyConfiguration compile = gradle.getConfiguration("compileClasspath");
        GradleDependencyConfiguration runtime = gradle.getConfiguration("runtimeClasspath");
        module.httpClientOnCompileClasspath = compile != null && isDirect(compile, HTTPCOMPONENTS, HTTPCLIENT);
        // Declared `compileOnly`
        module.commonsHttpClientProvided = compile != null && isDirect(compile, COMMONS_HTTPCLIENT, COMMONS_HTTPCLIENT) &&
                                           (runtime == null || runtime.findResolvedDependency(COMMONS_HTTPCLIENT, COMMONS_HTTPCLIENT) == null);
    }

    private static boolean isDirect(GradleDependencyConfiguration configuration, String groupId, String artifactId) {
        for (ResolvedDependency dependency : configuration.getDirectResolved()) {
            if (groupId.equals(dependency.getGroupId()) && artifactId.equals(dependency.getArtifactId())) {
                return true;
            }
        }
        return false;
    }

    /**
     * Whether a string literal or a non-Java file names a 3.x class that may be loaded at runtime.
     */
    static boolean namesHttpClient3Class(SourceFile sourceFile) {
        if (sourceFile instanceof Quark || sourceFile instanceof Remote || sourceFile instanceof org.openrewrite.binary.Binary) {
            return false;
        }
        if (sourceFile instanceof J.CompilationUnit) {
            return new JavaIsoVisitor<AtomicBoolean>() {
                @Override
                public J.Literal visitLiteral(J.Literal literal, AtomicBoolean found) {
                    Object value = literal.getValue();
                    if (value instanceof String && CLASS_NAME.matcher((String) value).find()) {
                        found.set(true);
                    }
                    return literal;
                }
            }.reduce(sourceFile, new AtomicBoolean()).get();
        }
        String text = sourceFile.printAll();
        if (!text.contains(PACKAGE + ".")) {
            return false;
        }
        Matcher className = CLASS_NAME.matcher(text);
        while (className.find()) {
            int lineStart = text.lastIndexOf('\n', className.start()) + 1;
            if (!LOGGER_NAME.matcher(text.substring(lineStart, className.start())).find()) {
                return true;
            }
        }
        return false;
    }

    @Override
    public TreeVisitor<?, ExecutionContext> getVisitor(Accumulator acc) {
        return new TreeVisitor<Tree, ExecutionContext>() {
            @Override
            public @Nullable Tree visit(@Nullable Tree tree, ExecutionContext ctx) {
                JavaProject project = tree == null ? null : module(tree);
                Module module = project == null ? null : acc.modules.get(project);
                if (module == null) {
                    return tree;
                }
                // A module that compiles 3.x from its own sources keeps all of its code on 3.x
                boolean migrated = module.migrated && !module.declaring;
                boolean dependencyGoes = !acc.dependencyStays() && module.declaresCommonsHttpClient &&
                                         (migrated || module.aggregator);
                boolean matches;
                String description;
                switch (change) {
                    case "replace":
                        matches = dependencyGoes && !module.declaresHttpClient;
                        description = "Migrating this module to HttpClient 4.5 replaces `commons-httpclient` with `httpclient`.";
                        break;
                    case "remove":
                        matches = dependencyGoes && module.httpClientOnCompileClasspath;
                        description = "Migrating this module to HttpClient 4.5 removes `commons-httpclient`. It already declares `httpclient`.";
                        break;
                    case "add":
                        matches = migrated && !module.httpClientOnCompileClasspath;
                        description = "Migrating this module to HttpClient 4.5 adds `httpclient`.";
                        break;
                    default:
                        matches = migrated;
                        description = "This module has Commons HttpClient 3.x code that can move to HttpClient 4.5.";
                }
                return matches ? SearchResult.found(tree, description) : tree;
            }
        };
    }
}
