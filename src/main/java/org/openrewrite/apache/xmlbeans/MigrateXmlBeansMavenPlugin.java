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
package org.openrewrite.apache.xmlbeans;

import lombok.Getter;
import org.jspecify.annotations.Nullable;
import org.openrewrite.Cursor;
import org.openrewrite.ExecutionContext;
import org.openrewrite.PathUtils;
import org.openrewrite.ScanningRecipe;
import org.openrewrite.SourceFile;
import org.openrewrite.Tree;
import org.openrewrite.TreeVisitor;
import org.openrewrite.internal.StringUtils;
import org.openrewrite.maven.MavenIsoVisitor;
import org.openrewrite.maven.tree.MavenResolutionResult;
import org.openrewrite.maven.tree.Plugin;
import org.openrewrite.maven.tree.Pom;
import org.openrewrite.maven.tree.Profile;
import org.openrewrite.maven.tree.ResolvedPom;
import org.openrewrite.xml.AddToTagVisitor;
import org.openrewrite.xml.tree.Xml;

import javax.lang.model.SourceVersion;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.*;
import java.util.regex.Pattern;

import static java.util.Arrays.asList;
import static java.util.Collections.emptyList;
import static org.openrewrite.xml.FilterTagChildrenVisitor.filterTagChildren;
import static org.openrewrite.xml.MapTagChildrenVisitor.mapTagChildren;

public class MigrateXmlBeansMavenPlugin extends ScanningRecipe<MigrateXmlBeansMavenPlugin.Accumulator> {

    private static final String CODEHAUS_GROUP_ID = "org.codehaus.mojo";
    private static final String CODEHAUS_ARTIFACT_ID = "xmlbeans-maven-plugin";
    private static final String XMLBEANS_GROUP_ID = "org.apache.xmlbeans";
    private static final String BASEDIR = "${project.basedir}/";
    private static final String DEFAULT_CATALOG = "src/main/catalog/resolver-catalog.xml";
    private static final Pattern ABSOLUTE = Pattern.compile("^(/|[A-Za-z]:[\\\\/])");

    /**
     * Parameters of the codehaus plugin, mapped to the parameter of the XMLBeans plugin that takes the same path.
     * The XMLBeans plugin takes these as strings and resolves relative ones against the working directory, so they
     * are made relative to the project directory.
     */
    private static final Map<String, String> PATH_PARAMETERS = new HashMap<>();

    static {
        PATH_PARAMETERS.put("schemaDirectory", "sourceDir");
        PATH_PARAMETERS.put("sourceGenerationDirectory", "javaTargetDir");
        PATH_PARAMETERS.put("classGenerationDirectory", "classTargetDir");
        PATH_PARAMETERS.put("catalogLocation", "catalogLocation");
    }

    /**
     * Parameters of the codehaus plugin that the XMLBeans plugin has no use for.
     */
    private static final Set<String> DROPPED_PARAMETERS = new HashSet<>(asList(
            "javaSource", "noJavac", "jaxb", "staleFile", "defaultXmlConfigDir", "generatedSchemaDirectory"));

    @Getter
    final String displayName = "Migrate `xmlbeans-maven-plugin` to the XMLBeans 5 plugin";

    @Getter
    final String description = "XMLBeans 5 ships its own Maven plugin, `org.apache.xmlbeans:xmlbeans` with the `compile` goal, " +
            "and the `org.codehaus.mojo:xmlbeans-maven-plugin` cannot run with XMLBeans 5. Replaces the codehaus plugin, " +
            "drops the XMLBeans dependency it was given, and maps its configuration to the parameters of the XMLBeans plugin. " +
            "Keeps the codehaus defaults the XMLBeans plugin does not share: `src/main/xsd` as the schema directory, " +
            "the `.xsd` and `.wsdl` files in its subdirectories too, " +
            "`target/generated-sources/xmlbeans` for the generated sources, the " +
            "`.xsdconfig` files in `src/main/xsdconfig`, and `src/main/catalog/resolver-catalog.xml` as the catalog. Where the group id and artifact id do not form a Java package name, " +
            "sets `name` and `repackage`, without which the generated sources do not compile. " +
            "Leaves the codehaus plugin alone where a module runs its `xmlbeans-test` goal or gives it `xsdJars`, which the XMLBeans " +
            "plugin has no equivalent for, or inherits it from a parent POM outside the repository, which cannot be changed here. " +
            "It then stays in every POM of the repository that shares its configuration with that module, so that no module loses " +
            "the configuration it inherits. " +
            "The version of the plugin is left to `UpgradePluginVersion`.";

    public static class Accumulator {
        /**
         * The paths of the `.xsdconfig` files and default catalogs in the repository.
         */
        final Set<String> sourcePaths = new HashSet<>();

        /**
         * The POMs whose codehaus plugin stays: those that use it in a way the XMLBeans plugin cannot, or inherit it
         * from outside the repository, and the POMs in the repository they inherit it from. A POM that inherits
         * from one of these keeps it too, so that no module loses the configuration it inherits.
         */
        final Set<String> keep = new HashSet<>();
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
                if (tree instanceof SourceFile) {
                    String path = PathUtils.toSlashPath(((SourceFile) tree).getSourcePath());
                    if (path.endsWith(".xsdconfig") || path.endsWith(DEFAULT_CATALOG)) {
                        acc.sourcePaths.add(path);
                    }
                    tree.getMarkers().findFirst(MavenResolutionResult.class).ifPresent(pom -> {
                        if (keepsCodehausPlugin(pom)) {
                            acc.keep.add(path);
                            for (MavenResolutionResult parent = pom.getParent(); parent != null; parent = parent.getParent()) {
                                Pom requested = parent.getPom().getRequested();
                                if (declaresCodehausPlugin(requested, false) || declaresCodehausPlugin(requested, true)) {
                                    acc.keep.add(pathOf(parent));
                                }
                            }
                        }
                    });
                }
                return tree;
            }
        };
    }

    @Override
    public TreeVisitor<?, ExecutionContext> getVisitor(Accumulator acc) {
        return new MavenIsoVisitor<ExecutionContext>() {
            @Override
            public Xml.Tag visitTag(Xml.Tag tag, ExecutionContext ctx) {
                Xml.Tag t = super.visitTag(tag, ctx);
                if (!isPluginTag(CODEHAUS_GROUP_ID, CODEHAUS_ARTIFACT_ID) || hasUnsupportedUse(t)) {
                    return t;
                }
                // This POM, or one it inherits from, keeps the codehaus plugin
                for (MavenResolutionResult pom = getResolutionResult(); pom != null; pom = pom.getParent()) {
                    if (acc.keep.contains(pathOf(pom))) {
                        return t;
                    }
                }
                t = mapTagChildren(t.withChildValue("groupId", XMLBEANS_GROUP_ID).withChildValue("artifactId", "xmlbeans"), child -> {
                    switch (child.getName()) {
                        case "executions":
                            Cursor executions = new Cursor(getCursor(), child);
                            return mapTagChildren(child, execution -> mapExecution(execution, executions));
                        case "dependencies":
                            Xml.Tag dependencies = filterTagChildren(child, d ->
                                    !(asList(XMLBEANS_GROUP_ID, "xmlbeans").contains(d.getChildValue("groupId").orElse("")) &&
                                      "xmlbeans".equals(d.getChildValue("artifactId").orElse(""))));
                            return dependencies.getChildren().isEmpty() ? null : dependencies;
                        case "configuration":
                            return mapConfiguration(child, getCursor());
                        default:
                            return child;
                    }
                });
                if (isManagedPluginTag()) {
                    return t;
                }
                List<Xml.Tag> missing = missingParameters(t);
                if (missing.isEmpty()) {
                    return t;
                }
                Cursor parent = getCursor().getParentOrThrow();
                Xml.Tag p = t.getChild("configuration").isPresent() ? t :
                        AddToTagVisitor.addToTag(t, Xml.Tag.build("<configuration/>"), parent);
                Xml.Tag configuration = p.getChild("configuration").orElseThrow(IllegalStateException::new);
                for (Xml.Tag parameter : missing) {
                    p = AddToTagVisitor.addToTag(p, configuration, parameter, parent);
                }
                return p;
            }

            /**
             * Parameters the codehaus plugin defaulted differently, or not at all, that neither the plugin nor the
             * configuration it inherits sets.
             */
            private List<Xml.Tag> missingParameters(Xml.Tag plugin) {
                List<Xml.Tag> missing = new ArrayList<>();
                if (unset(plugin, "schemaDirectory")) {
                    missing.add(parameterTag("sourceDir", BASEDIR + "src/main/xsd"));
                }
                if (unset(plugin, "sourceGenerationDirectory")) {
                    String property = userProperty("sourceGenerationDirectory");
                    missing.add(parameterTag("javaTargetDir", property == null ?
                            "${project.build.directory}/generated-sources/xmlbeans" : inProjectDirectory(property)));
                }
                String classProperty = userProperty("classGenerationDirectory");
                if (unset(plugin, "classGenerationDirectory") && classProperty != null) {
                    missing.add(parameterTag("classTargetDir", inProjectDirectory(classProperty)));
                }
                if (unset(plugin, "sourceSchemas") && !configures(plugin, "recurseSourceSubdirs")) {
                    // The codehaus plugin compiles every **/*.xsd and **/*.wsdl, while the XMLBeans plugin only looks
                    // at the top of the source directory and also takes *.java there
                    missing.add(parameterTag("sourceSchemas", "*.xsd,*.wsdl"));
                    missing.add(parameterTag("recurseSourceSubdirs", "true"));
                }
                String module = module();
                if (unset(plugin, "xmlConfigs")) {
                    String xmlConfigDir = inherited("defaultXmlConfigDir");
                    if (xmlConfigDir == null) {
                        xmlConfigDir = userProperty("defaultXmlConfigDir");
                    }
                    String xmlConfigs = xmlConfigsIn(module, xmlConfigDir == null ? "src/main/xsdconfig" : xmlConfigDir);
                    if (!xmlConfigs.isEmpty()) {
                        missing.add(parameterTag("xmlConfigs", xmlConfigs));
                    }
                }
                if (unset(plugin, "catalogLocation")) {
                    String property = userProperty("catalogLocation");
                    if (property != null) {
                        missing.add(parameterTag("catalogLocation", inProjectDirectory(property)));
                    } else if (acc.sourcePaths.contains(module + DEFAULT_CATALOG)) {
                        missing.add(parameterTag("catalogLocation", BASEDIR + DEFAULT_CATALOG));
                    }
                }
                ResolvedPom pom = getResolutionResult().getPom();
                if (!SourceVersion.isName(pom.getGroupId() + "." + pom.getArtifactId())) {
                    String name = javaIdentifier(pom.getArtifactId());
                    StringJoiner repackage = new StringJoiner(".", "", "." + name + ".metadata");
                    for (String segment : pom.getGroupId().split("\\.")) {
                        repackage.add(javaIdentifier(segment));
                    }
                    missing.add(parameterTag("name", name));
                    missing.add(parameterTag("repackage", repackage.toString()));
                }
                return missing;
            }

            /**
             * Whether neither the plugin, or execution, sets the XMLBeans parameter that replaces a codehaus parameter,
             * nor the configuration it inherits sets the codehaus parameter.
             */
            private boolean unset(Xml.Tag plugin, String codehausParameter) {
                return !configures(plugin, PATH_PARAMETERS.getOrDefault(codehausParameter, codehausParameter)) &&
                       inherited(codehausParameter) == null;
            }

            /**
             * The value of a codehaus parameter in the configuration the plugin has from this POM and the POMs it
             * inherits from.
             */
            private @Nullable String inherited(String codehausParameter) {
                ResolvedPom pom = getResolutionResult().getPom();
                for (Plugin plugin : asList(codehausPlugin(pom.getPlugins()), codehausPlugin(pom.getPluginManagement()))) {
                    if (plugin != null && plugin.getConfiguration() != null && plugin.getConfiguration().has(codehausParameter)) {
                        return plugin.getConfiguration().get(codehausParameter).asText();
                    }
                }
                return null;
            }

            /**
             * A reference to the user property the codehaus plugin reads a parameter from when no configuration sets
             * it, such as {@code ${xmlbeans.sourceGenerationDirectory}}, where the POM defines that property.
             */
            private @Nullable String userProperty(String codehausParameter) {
                String property = "xmlbeans." + codehausParameter;
                return getResolutionResult().getPom().getProperties().containsKey(property) ? "${" + property + "}" : null;
            }

            /**
             * The directory of this POM, relative to the root of the repository, ending in a slash unless it is the root.
             */
            private String module() {
                String pomPath = PathUtils.toSlashPath(getCursor().firstEnclosingOrThrow(Xml.Document.class).getSourcePath());
                return pomPath.substring(0, pomPath.lastIndexOf('/') + 1);
            }

            private Xml.Tag mapExecution(Xml.Tag execution, Cursor executions) {
                return mapTagChildren(execution, child -> {
                    switch (child.getName()) {
                        case "configuration":
                            return mapConfiguration(child, new Cursor(executions, execution));
                        case "goals":
                            return mapTagChildren(child, goal -> "xmlbeans".equals(goal.getValue().orElse(null)) ?
                                    goal.withValue("compile") : goal);
                        default:
                            return child;
                    }
                });
            }

            /**
             * @param parent A cursor on the plugin or execution the configuration belongs to.
             */
            private Xml.Tag mapConfiguration(Xml.Tag configuration, Cursor parent) {
                boolean execution = parent.getValue() instanceof Xml.Tag && "execution".equals(((Xml.Tag) parent.getValue()).getName());
                boolean[] schemasInSubdirectories = {false};
                Xml.Tag mapped = mapTagChildren(configuration, parameter -> {
                    String name = parameter.getName();
                    // The codehaus plugin only falls back to this directory where no configuration, the execution's or
                    // the plugin's, gives xmlConfigs
                    if ("defaultXmlConfigDir".equals(name) && execution && !isManagedPluginTag() &&
                        unset((Xml.Tag) parent.getValue(), "xmlConfigs")) {
                        // The configuration of the plugin, which missingParameters reads, does not hold this one
                        String xmlConfigs = xmlConfigsIn(module(), parameter.getValue().orElse(""));
                        return xmlConfigs.isEmpty() ? null : parameterTag("xmlConfigs", xmlConfigs).withPrefix(parameter.getPrefix());
                    }
                    if (DROPPED_PARAMETERS.contains(name)) {
                        return null;
                    }
                    if (PATH_PARAMETERS.containsKey(name)) {
                        return parameter.withName(PATH_PARAMETERS.get(name))
                                .withValue(inProjectDirectory(parameter.getValue().orElse("")));
                    }
                    if ("sourceSchemas".equals(name) || "xmlConfigs".equals(name)) {
                        StringJoiner joined = new StringJoiner(",");
                        for (String value : listItems(parameter)) {
                            if ("xmlConfigs".equals(name)) {
                                // The codehaus plugin takes every file in a directory it is given
                                String files = xmlConfigsIn(module(), value);
                                joined.add(files.isEmpty() ? inProjectDirectory(value) : files);
                            } else {
                                // The XMLBeans plugin matches the names of the files in the source directory, and in
                                // its subdirectories only where it is asked to
                                String schema = value.replace('\\', '/');
                                if (schema.contains("/") && !schema.contains("${")) {
                                    schemasInSubdirectories[0] = true;
                                    schema = schema.substring(schema.lastIndexOf('/') + 1);
                                }
                                joined.add(schema);
                            }
                        }
                        return joined.length() == 0 ? null : parameterTag(name, joined.toString()).withPrefix(parameter.getPrefix());
                    }
                    return parameter;
                });
                if (!mapped.getChild("recurseSourceSubdirs").isPresent()) {
                    if (schemasInSubdirectories[0]) {
                        mapped = AddToTagVisitor.addToTag(mapped, parameterTag("recurseSourceSubdirs", "true"), parent);
                    } else if (execution && mapped.getChild("sourceSchemas").isPresent()) {
                        // The plugin configuration may recurse for the default schemas, which this execution replaces
                        mapped = AddToTagVisitor.addToTag(mapped, parameterTag("recurseSourceSubdirs", "false"), parent);
                    }
                }
                return mapped;
            }

            /**
             * The items of a list parameter, given either as child elements or as a comma-separated value.
             */
            private List<String> listItems(Xml.Tag parameter) {
                List<String> items = new ArrayList<>();
                if (parameter.getChildren().isEmpty()) {
                    for (String value : parameter.getValue().orElse("").split(",")) {
                        if (!StringUtils.isBlank(value)) {
                            items.add(value.trim());
                        }
                    }
                } else {
                    for (Xml.Tag item : parameter.getChildren()) {
                        String value = item.getValue().orElse("").trim();
                        if (!value.isEmpty()) {
                            items.add(value);
                        }
                    }
                }
                return items;
            }

            /**
             * Makes a relative path relative to the project directory, also where a property gives the path.
             * A path that a property makes absolute, or that names a property the POM does not define, is kept as it is.
             */
            private String inProjectDirectory(String path) {
                String p = path.trim();
                String resolved = resolve(p);
                if (p.isEmpty() || resolved.startsWith("${") || ABSOLUTE.matcher(resolved).find()) {
                    return p;
                }
                return BASEDIR + p.replaceFirst("^\\./", "");
            }

            private String xmlConfigsIn(String module, String xmlConfigDir) {
                String dir = resolve(xmlConfigDir).replaceFirst("^\\$\\{(project\\.)?basedir}/", "").replaceFirst("^\\./", "");
                if (dir.contains("${") || ABSOLUTE.matcher(dir).find()) {
                    return "";
                }
                // The directory may lie outside the module, such as `../common/xsdconfig`
                Path moduleDir = Paths.get(module);
                Path configDir = moduleDir.resolve(dir).normalize();
                if (configDir.startsWith("..")) {
                    return "";
                }
                List<String> files = new ArrayList<>();
                for (String path : acc.sourcePaths) {
                    Path file = Paths.get(path);
                    // Like the codehaus plugin, this also takes the files in the subdirectories
                    if (path.endsWith(".xsdconfig") && file.startsWith(configDir) && !file.equals(configDir)) {
                        files.add(BASEDIR + (module.isEmpty() ? path : PathUtils.toSlashPath(moduleDir.relativize(file))));
                    }
                }
                files.sort(null);
                return String.join(",", files);
            }

            private String resolve(String value) {
                String trimmed = value.trim();
                String resolved = getResolutionResult().getPom().getValue(trimmed);
                return resolved == null ? trimmed : resolved;
            }
        };
    }

    private static @Nullable Plugin codehausPlugin(List<Plugin> plugins) {
        for (Plugin plugin : plugins) {
            if (CODEHAUS_GROUP_ID.equals(plugin.getGroupId()) && CODEHAUS_ARTIFACT_ID.equals(plugin.getArtifactId())) {
                return plugin;
            }
        }
        return null;
    }

    /**
     * Whether the POM has the codehaus plugin in a way the XMLBeans plugin cannot take over, or from a parent outside
     * the repository, which cannot be changed here.
     */
    private static boolean keepsCodehausPlugin(MavenResolutionResult pom) {
        // The effective plugins hold only the active profiles' ones
        Pom requested = pom.getPom().getRequested();
        for (Plugin declared : declaredCodehausPlugins(requested, false)) {
            if (hasUnsupportedUse(declared)) {
                return true;
            }
        }
        for (Plugin declared : declaredCodehausPlugins(requested, true)) {
            if (hasUnsupportedUse(declared)) {
                return true;
            }
        }
        Plugin plugin = codehausPlugin(pom.getPom().getPlugins());
        Plugin managed = codehausPlugin(pom.getPom().getPluginManagement());
        if (plugin == null && managed == null) {
            return false;
        }
        if (plugin != null && hasUnsupportedUse(plugin) || managed != null && hasUnsupportedUse(managed)) {
            return true;
        }
        boolean declared = false;
        boolean managedHere = false;
        for (MavenResolutionResult p = pom; p != null; p = p.getParent()) {
            declared |= declaresCodehausPlugin(p.getPom().getRequested(), false);
            managedHere |= declaresCodehausPlugin(p.getPom().getRequested(), true);
        }
        return plugin != null && !declared || managed != null && !managedHere;
    }

    /**
     * Whether the POM itself declares the codehaus plugin, or manages it, in its build or in one of its profiles.
     */
    private static boolean declaresCodehausPlugin(Pom pom, boolean managed) {
        return !declaredCodehausPlugins(pom, managed).isEmpty();
    }

    /**
     * The codehaus plugins the POM itself declares, or manages, in its build and in its profiles, active or not.
     */
    private static List<Plugin> declaredCodehausPlugins(Pom pom, boolean managed) {
        List<Plugin> plugins = new ArrayList<>();
        Plugin inBuild = codehausPlugin(managed ? pom.getPluginManagement() : pom.getPlugins());
        if (inBuild != null) {
            plugins.add(inBuild);
        }
        for (Profile profile : pom.getProfiles()) {
            Plugin inProfile = codehausPlugin(managed ? profile.getPluginManagement() : profile.getPlugins());
            if (inProfile != null) {
                plugins.add(inProfile);
            }
        }
        return plugins;
    }

    private static String pathOf(MavenResolutionResult pom) {
        Path path = pom.getPom().getRequested().getSourcePath();
        return path == null ? "" : PathUtils.toSlashPath(path);
    }

    private static boolean hasUnsupportedUse(Plugin plugin) {
        if (plugin.getConfiguration() != null && plugin.getConfiguration().has("xsdJars")) {
            return true;
        }
        for (Plugin.Execution execution : plugin.getExecutions()) {
            if (execution.getGoals() != null && execution.getGoals().contains("xmlbeans-test") ||
                execution.getConfiguration() != null && execution.getConfiguration().has("xsdJars")) {
                return true;
            }
        }
        return false;
    }

    private static boolean hasUnsupportedUse(Xml.Tag plugin) {
        for (Xml.Tag execution : plugin.getChild("executions").map(e -> e.getChildren("execution")).orElse(emptyList())) {
            for (Xml.Tag goal : execution.getChild("goals").map(g -> g.getChildren("goal")).orElse(emptyList())) {
                if ("xmlbeans-test".equals(goal.getValue().orElse(null))) {
                    return true;
                }
            }
            if (configures(execution, "xsdJars")) {
                return true;
            }
        }
        return configures(plugin, "xsdJars");
    }

    private static boolean configures(Xml.Tag plugin, String parameter) {
        return plugin.getChild("configuration").flatMap(c -> c.getChild(parameter)).isPresent();
    }

    private static Xml.Tag parameterTag(String name, String value) {
        return Xml.Tag.build("<" + name + ">" + value + "</" + name + ">");
    }

    private static String javaIdentifier(String name) {
        StringBuilder identifier = new StringBuilder();
        for (char c : name.toCharArray()) {
            if (Character.isJavaIdentifierPart(c)) {
                identifier.append(c);
            }
        }
        if (identifier.length() == 0 || !Character.isJavaIdentifierStart(identifier.charAt(0))) {
            identifier.insert(0, '_');
        }
        String s = identifier.toString();
        return SourceVersion.isKeyword(s) ? s + "_" : s;
    }
}
