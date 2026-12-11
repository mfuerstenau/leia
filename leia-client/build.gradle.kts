import io.github.mfuerstenau.leia.buildlogic.registerRuntimeAdapters
import io.github.mfuerstenau.leia.buildlogic.registerTestLucene10Folder
import io.github.mfuerstenau.leia.buildlogic.registerTestRuntimes
import io.github.mfuerstenau.leia.buildlogic.runtimeFolders

// The headless client (ADR 0126), the facade of every frontend (ADR 0136): what any frontend of leia
// needs that isn't drawing or keys — the platform's folders, the log, the history, the runtimes'
// install, the document export and the decoding of values. Neither TamboUI nor Lucene nor leia-server:
// every index is read through leia-protocol's Backend, which leia-app hands in (AGENTS.md, hard rule 2).
plugins {
    id("leia.java-library-conventions")
    // FakeRepository, a Maven repository on loopback, for the install's tests here and in the
    // frontends.
    `java-test-fixtures`
}

dependencies {
    // Backend, the records and Methods: what a frontend calls, through this module's api.
    api(project(":leia-protocol"))
    // The runtimes leia knows and their folders' lists, which the install writes (ADR 0078).
    api(project(":leia-catalog"))
    // The languages, their files and the translator (ADR 0155), which the frontends render with.
    api(project(":leia-i18n"))
    // The document export writes its JSON with it (ADR 0030).
    implementation(platform(libs.jackson.bom))
    implementation(libs.jackson.databind)
    // @Nullable instead of Optional parameters and fields; only at compile time, for leia-client and
    // its frontends, so not in leia.jar.
    compileOnlyApi(libs.jspecify)

    testFixturesImplementation(project(":leia-protocol"))
    testFixturesImplementation(project(":leia-catalog"))
    // A real backend for the tests of the export and the converter, as leia-app starts it.
    testImplementation(project(":leia-server"))
    // Lucene 10 for the demo index, which the export's tests read through the backend.
    testRuntimeOnly(project(":leia-lucene10"))
}

// The demo index that leia-core's build writes (docs/demo-index.md).
val demoIndex = configurations.create("demoIndex") { isCanBeConsumed = false }

// The index with every merge hint of the commits screen (CO-4).
val mergeHintsIndex = configurations.create("mergeHintsIndex") { isCanBeConsumed = false }

dependencies {
    demoIndex(project(path = ":leia-core", configuration = "demoIndexElements"))
    mergeHintsIndex(project(path = ":leia-core", configuration = "mergeHintsIndexElements"))
}

// The test indexes of every runtime, whose files the disk usage groups (CO-5): Lucene 2.4 and 3.x
// from leia-lucene3, 4.x and 5.x from leia-lucene5, 6.x and 7.x from leia-lucene7, 8.x from
// leia-lucene9, each with the completion fields where there are, and Lucene 9 from leia-core.
val diskUsageIndexes = mapOf(
    "lucene24" to "leia-lucene3",
    "lucene3" to "leia-lucene3",
    "lucene4" to "leia-lucene5",
    "lucene5" to "leia-lucene5",
    "lucene6" to "leia-lucene7",
    "lucene6completion" to "leia-lucene7",
    "lucene7" to "leia-lucene7",
    "lucene8" to "leia-lucene9",
    "lucene8completion" to "leia-lucene9",
    "lucene8to9" to "leia-lucene9",
    "lucene9" to "leia-core",
).mapValues { (name, project) ->
    configurations.create("${name}TestIndex") { isCanBeConsumed = false }.also {
        dependencies.add(it.name, dependencies.project(mapOf("path" to ":$project", "configuration" to "${name}TestIndexElements")))
    }
}

// The install's tests serve the runtimes' Lucene jars from FakeRepository and write leia's own jars
// from the class path, as leia.jar embeds them (ADR 0073).
val runtimeFolders = runtimeFolders()
val runtimeAdapters = registerRuntimeAdapters(runtimeFolders)
val testRuntimes = registerTestRuntimes(runtimeFolders)
val testLucene10Folder = registerTestLucene10Folder(runtimeFolders)

sourceSets.test {
    resources.srcDir(runtimeAdapters)
}

tasks.test {
    useJUnitPlatform { excludeTags("runtimes") }
    val index: FileCollection = demoIndex
    inputs.files(index).withPathSensitivity(PathSensitivity.RELATIVE).withPropertyName("demoIndex")
    val hinted: FileCollection = mergeHintsIndex
    inputs.files(hinted).withPathSensitivity(PathSensitivity.RELATIVE).withPropertyName("mergeHintsIndex")
    val runtimes: FileCollection = files(testRuntimes)
    val lucene10: FileCollection = files(testLucene10Folder)
    inputs.files(runtimes).withPathSensitivity(PathSensitivity.RELATIVE).withPropertyName("runtimes")
    inputs.files(lucene10).withPathSensitivity(PathSensitivity.RELATIVE).withPropertyName("lucene10")
    // For IsolationTest: what a frontend gets of leia-client, without the tests' own jars.
    val mainClasspath: FileCollection = sourceSets.main.get().runtimeClasspath
    inputs.files(mainClasspath).withPropertyName("mainClasspath")
    // Relative to the test's working directory (this project), so the build cache stays relocatable.
    val projectPath = projectDir.toPath()
    jvmArgumentProviders.add(CommandLineArgumentProvider {
        listOf(
            "-Dleia.test.index.demo=" + projectPath.relativize(index.singleFile.toPath()),
            "-Dleia.test.index.merge-hints=" + projectPath.relativize(hinted.singleFile.toPath()),
            "-Dleia.test.runtimes=" + projectPath.relativize(runtimes.singleFile.toPath()),
            "-Dleia.test.lucene10=" + projectPath.relativize(lucene10.singleFile.toPath()),
            "-Dleia.test.mainClasspath=" + mainClasspath.files.joinToString(File.pathSeparator) { it.name },
        )
    })
}

// The tests that load the runtimes' folders into the backend, which keeps them for the JVM, so they
// run in a JVM of their own: the disk usage of every runtime's test indexes (CO-5).
val runtimesTest = tasks.register<Test>("runtimesTest") {
    description = "Runs the tests that load the runtimes, in a JVM of their own."
    group = "verification"
    testClassesDirs = sourceSets.test.get().output.classesDirs
    classpath = sourceSets.test.get().runtimeClasspath
    useJUnitPlatform { includeTags("runtimes") }
    // Locals, so that the configuration cache doesn't capture the script.
    val indexes = (diskUsageIndexes + mapOf("demo" to demoIndex, "merge-hints" to mergeHintsIndex))
        .mapValues { (_, files) -> files as FileCollection }
    indexes.forEach { (name, files) ->
        inputs.files(files).withPathSensitivity(PathSensitivity.RELATIVE).withPropertyName("index-$name")
    }
    val runtimes: FileCollection = files(testRuntimes)
    inputs.files(runtimes).withPathSensitivity(PathSensitivity.RELATIVE).withPropertyName("runtimes")
    // Relative to the test's working directory (this project), so the build cache stays relocatable.
    val projectPath = projectDir.toPath()
    jvmArgumentProviders.add(CommandLineArgumentProvider {
        indexes.map { (name, files) -> "-Dleia.test.index.$name=" + projectPath.relativize(files.singleFile.toPath()) } +
            ("-Dleia.test.runtimes=" + projectPath.relativize(runtimes.singleFile.toPath()))
    })
}

tasks.check {
    dependsOn(runtimesTest)
}
