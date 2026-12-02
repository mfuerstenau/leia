// MCP mode (ADR 0100): leia's tools for an MCP client over stdio, calling the backend in-process
// through leia-protocol's Backend, as leia-tui does (ADR 0034). leia-app's Main hands --mcp over to it,
// with the backend it started (ADR 0136).
plugins {
    id("leia.java-library-conventions")
}

dependencies {
    // The facade (ADR 0136): what every frontend shares, and through its api leia-protocol's Backend
    // and records. Neither leia-server nor leia-core nor Lucene: every index is read through a runtime
    // (AGENTS.md, hard rule 2).
    implementation(project(":leia-client"))
    // The JSON of the messages and the tools' records.
    implementation(platform(libs.jackson.bom))
    implementation(libs.jackson.databind)
    // JSpecify's @Nullable on the tools' records: Schemas reads it at runtime to tell the required
    // components (ADR 0127), so it is on the runtime classpath, not only compile-only.
    implementation(libs.jspecify)
    // The real backend, which the tests start as leia-app does.
    testImplementation(project(":leia-server"))
    // Lucene 10 for the demo index, as leia-server's tests have it.
    testRuntimeOnly(project(":leia-lucene10"))
}

// The demo index that leia-core's build writes (docs/demo-index.md).
val demoIndex = configurations.create("demoIndex") { isCanBeConsumed = false }

dependencies {
    demoIndex(project(path = ":leia-core", configuration = "demoIndexElements"))
}

tasks.test {
    val index: FileCollection = demoIndex
    inputs.files(index).withPathSensitivity(PathSensitivity.RELATIVE).withPropertyName("demoIndex")
    // Relative to the test's working directory (this project), so the build cache stays relocatable.
    val projectPath = projectDir.toPath()
    jvmArgumentProviders.add(CommandLineArgumentProvider {
        listOf("-Dleia.test.index.demo=" + projectPath.relativize(index.singleFile.toPath()))
    })
}
