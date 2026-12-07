// The texts of the TUI and the GUI (ADR 0155): leia's subset of Fluent, parsed by leia itself, the
// languages' plural rules, separators and date patterns from their own files, and the loader of the
// bundled languages and the user's. Standalone, with the JDK alone; leia-egui embeds the same .ftl files.
plugins {
    id("leia.java-library-conventions")
}

dependencies {
    // @Nullable and @NullMarked (ADR 0127): annotations only.
    compileOnlyApi(libs.jspecify)
    // The shared fixture, i18n-cases.json, which leia-egui's tests read too.
    testImplementation(platform(libs.jackson.bom))
    testImplementation(libs.jackson.databind)
}
