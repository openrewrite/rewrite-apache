plugins {
    id("org.openrewrite.build.recipe-library") version "latest.release"
    id("org.openrewrite.build.moderne-source-available-license") version "latest.release"
}

group = "org.openrewrite.recipe"
description = "Apache Migration"

recipeDependencies {
    parserClasspath("commons-codec:commons-codec:1.+")
    parserClasspath("commons-io:commons-io:2.+")
    parserClasspath("commons-net:commons-net:3.+")
    parserClasspath("org.apache.commons:commons-configuration2:2.+")
    parserClasspath("org.apache.commons:commons-csv:1.14.1")
    parserClasspath("org.apache.commons:commons-collections4:4.4")
    parserClasspath("org.apache.commons:commons-lang3:3.+")
    parserClasspath("org.apache.commons:commons-pool2:2.+")
    parserClasspath("org.apache.commons:commons-text:1.+")
    parserClasspath("org.apache.commons:commons-vfs2:2.+")

    parserClasspath("org.apache.httpcomponents.client5:httpclient5:5.+")
    parserClasspath("org.apache.httpcomponents.core5:httpcore5:5.+")
    parserClasspath("org.apache.httpcomponents:httpclient:4.5.14")
    parserClasspath("org.apache.httpcomponents:httpasyncclient:4.1.5")
    parserClasspath("org.apache.httpcomponents:httpcore-nio:4.4.16")
    parserClasspath("org.apache.httpcomponents:httpcore:4.4.16")
    parserClasspath("org.apache.httpcomponents:httpmime:4.5.14")

    parserClasspath("org.apache.ignite:ignite-api:3.1.0")
    parserClasspath("org.apache.ignite:ignite-client:3.1.0")

    parserClasspath("org.apache.maven.shared:maven-shared-utils:3.+")

    parserClasspath("org.apache.pdfbox:fontbox:3.0.8")
    parserClasspath("org.apache.pdfbox:pdfbox:3.0.8")
    parserClasspath("org.apache.pdfbox:pdfbox-io:3.0.8")
    parserClasspath("org.apache.pdfbox:xmpbox:3.0.8")

    parserClasspath("org.apache.poi:poi:3.16")

    parserClasspath("org.apache.xmlbeans:xmlbeans:5.+")

    parserClasspath("org.codehaus.plexus:plexus-utils:4.+")

    testParserClasspath("org.apache.xmlbeans:xmlbeans:2.+")

    testParserClasspath("commons-codec:commons-codec:1.+")
    testParserClasspath("commons-httpclient:commons-httpclient:3.1")
    testParserClasspath("commons-collections:commons-collections:3.2.2")
    testParserClasspath("commons-dbcp:commons-dbcp:1.4")
    testParserClasspath("commons-pool:commons-pool:1.6")
    testParserClasspath("commons-configuration:commons-configuration:1.10")
    testParserClasspath("org.apache.commons:commons-collections4:4.0")
    testParserClasspath("org.apache.commons:commons-collections4:4.1")
    testParserClasspath("org.apache.commons:commons-dbcp2:2.+")
    testParserClasspath("org.apache.commons:commons-pool2:2.+")
    testParserClasspath("commons-lang:commons-lang:2.6")
    testParserClasspath("org.apache.cassandra:java-driver-core:4.19.4")
    testParserClasspath("org.apache.cassandra:java-driver-query-builder:4.19.4")
    testParserClasspath("javax.cache:cache-api:1.1.1")
    testParserClasspath("org.apache.ignite:ignite-core:2.17.0")
    testParserClasspath("org.apache.commons:commons-csv:1.14.1")
    testParserClasspath("commons-io:commons-io:2.+")
    testParserClasspath("org.apache.commons:commons-math:2.2")
    testParserClasspath("org.apache.commons:commons-math3:3.+")
    testParserClasspath("org.apache.poi:poi:3.15")
    testParserClasspath("org.codehaus.plexus:plexus-container-default:2.+")
    testParserClasspath("org.apache.pdfbox:fontbox:2.0.37")
    testParserClasspath("org.apache.pdfbox:pdfbox:2.0.37")
    testParserClasspath("org.apache.pdfbox:xmpbox:2.0.37")
}

val rewriteVersion = rewriteRecipe.rewriteVersion.get()
dependencies {
    implementation(platform("org.openrewrite:rewrite-bom:$rewriteVersion"))
    implementation("org.openrewrite:rewrite-gradle")
    implementation("org.openrewrite:rewrite-java")
    implementation("org.openrewrite:rewrite-maven")
    implementation("org.openrewrite:rewrite-properties")
    implementation("org.openrewrite.recipe:rewrite-java-dependencies:$rewriteVersion")
    implementation("org.openrewrite.recipe:rewrite-logging-frameworks:$rewriteVersion")
    implementation("org.openrewrite.recipe:rewrite-static-analysis:$rewriteVersion")
    implementation("org.openrewrite:rewrite-templating:$rewriteVersion")

    annotationProcessor("org.openrewrite:rewrite-templating:$rewriteVersion")
    compileOnly("com.google.errorprone:error_prone_core:2.+") {
        exclude("com.google.auto.service", "auto-service-annotations")
        exclude("io.github.eisop","dataflow-errorprone")
    }

    compileOnly("commons-io:commons-io:2.+")
    compileOnly("org.apache.commons:commons-csv:1.14.1")
    compileOnly("org.apache.commons:commons-lang3:3.+")
    compileOnly("org.apache.maven.shared:maven-shared-utils:3.+")
    compileOnly("org.codehaus.plexus:plexus-utils:4.+")

    implementation("org.jspecify:jspecify:1.0.0")

    testImplementation("org.openrewrite:rewrite-java-21")
    testImplementation("org.openrewrite:rewrite-gradle")
    testImplementation("org.openrewrite.gradle.tooling:model:$rewriteVersion")
    testImplementation("org.openrewrite:rewrite-kotlin")
    testRuntimeOnly("org.gradle:gradle-tooling-api:latest.release")
    // Type tables don't have the parameter names that `InlineMethodCalls` refers to
    testRuntimeOnly("commons-codec:commons-codec:1.+")
    testRuntimeOnly("org.apache.commons:commons-compress:1.+")
    testRuntimeOnly("commons-net:commons-net:3.+")
    testRuntimeOnly("org.apache.commons:commons-lang3:3.+")
    testRuntimeOnly("org.apache.commons:commons-pool2:2.+")
    testRuntimeOnly("org.apache.commons:commons-vfs2:2.+")
    testImplementation("org.openrewrite:rewrite-test")
    testImplementation("org.openrewrite:rewrite-maven")
}

tasks.withType<JavaCompile> {
    options.compilerArgs.add("-Arewrite.javaParserClasspathFrom=resources")
}

tasks.withType<Test>().configureEach {
    // Fails a test whose recipe gives the code it writes other types than a parser gives that code
    systemProperty("org.openrewrite.test.parserTypedTrees", true)
    systemProperty("org.openrewrite.test.compilableOutput", true)
}
