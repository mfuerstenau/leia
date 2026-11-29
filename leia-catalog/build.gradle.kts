import io.github.mfuerstenau.leia.buildlogic.RUNTIME_MODULES
import io.github.mfuerstenau.leia.buildlogic.RuntimeCatalogCheck
import io.github.mfuerstenau.leia.buildlogic.runtimeFolder

// The runtimes leia knows, from the catalog META-INF/leia/runtimes.json (ADR 0078), and the lists of
// their folders' jars (ADR 0073): standalone, with the JDK alone and no module of leia (ADR 0136), so
// that the backend loads the runtimes' folders and the client installs them from one list.
plugins {
    id("leia.java-library-conventions")
}

dependencies {
    // @Nullable and @NullMarked (ADR 0127): annotations only, and compile-only for the modules that
    // build against the catalog.
    compileOnlyApi(libs.jspecify)
}

// The runtime catalog names the folders that the build puts into runtimes/, Lucene 10's first (ADR
// 0078).
val runtimeCatalogCheck = tasks.register<RuntimeCatalogCheck>("runtimeCatalogCheck") {
    description = "Checks that the runtime catalog names the folders of the runtime modules."
    group = "verification"
    catalog = layout.projectDirectory.file("src/main/resources/META-INF/leia/runtimes.json")
    folders = RUNTIME_MODULES.map { runtimeFolder(it) }
    latest = runtimeFolder("leia-lucene10")
    report = layout.buildDirectory.file("reports/runtimeCatalogCheck.txt")
}

tasks.check {
    dependsOn(runtimeCatalogCheck)
}
