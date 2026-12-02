// leia --rpc (ADR 0138): every method of Methods and AppMethods as newline-delimited JSON-RPC 2.0 on
// stdin and stdout, for a frontend in another process, such as one in another language (ADR 0137).
// leia-app's Main hands --rpc over to it, with the AppBackend over the backend it started.
plugins {
    id("leia.java-library-conventions")
}

dependencies {
    // The facade (ADR 0136): AppBackend, and through its api leia-protocol's Backend, methods and
    // records. Neither leia-server nor leia-core nor Lucene (AGENTS.md, hard rule 2).
    implementation(project(":leia-client"))
    // The JSON of the messages and of the protocol's records.
    implementation(platform(libs.jackson.bom))
    implementation(libs.jackson.databind)
    // @Nullable and @NullMarked (ADR 0127): annotations only.
    compileOnly(libs.jspecify)
    testCompileOnly(libs.jspecify)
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

tasks.test {
    // The golden copy of the OpenRPC document (ADR 0139), which the egui repository vendors.
    val schema = rootProject.file("docs/rpc/leia.openrpc.json")
    inputs.file(schema).withPathSensitivity(PathSensitivity.RELATIVE).withPropertyName("rpcSchema")
    val projectPath = projectDir.toPath()
    jvmArgumentProviders.add(CommandLineArgumentProvider {
        listOf("-Dleia.test.rpc.schema=" + projectPath.relativize(schema.toPath()))
    })
}
