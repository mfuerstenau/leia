// Shared setup for every leia Java module: Java 25 toolchain, strict compiler, Error Prone with its
// default checks and NullAway, JUnit, Spotless, and the check of the layers (ADR 0136).
import io.github.mfuerstenau.leia.buildlogic.Declared
import io.github.mfuerstenau.leia.buildlogic.LAYERS
import io.github.mfuerstenau.leia.buildlogic.Layer
import io.github.mfuerstenau.leia.buildlogic.LayerCheck
import io.github.mfuerstenau.leia.buildlogic.MAIN_BUCKETS
import net.ltgt.gradle.errorprone.CheckSeverity
import net.ltgt.gradle.errorprone.errorprone

plugins {
    java
    id("com.diffplug.spotless")
    id("net.ltgt.errorprone")
}

val libs = extensions.getByType<VersionCatalogsExtension>().named("libs")

java {
    toolchain {
        languageVersion = JavaLanguageVersion.of(25)
        vendor = JvmVendorSpec.ADOPTIUM
    }
}

tasks.withType<JavaCompile>().configureEach {
    options.encoding = "UTF-8"
    options.compilerArgs.addAll(listOf("-Xlint:all,-processing", "-Werror"))
    options.errorprone {
        // Error Prone's default checks, whose warnings -Werror fails, and NullAway (ADR 0129). A check
        // that fights a pattern of the whole project is disabled here by name; a single exception is a
        // @SuppressWarnings with its reason, where it is.
        // Javadoc of only @param or @return tags, as on records and small members
        disable("MissingSummary")
        // The runtimes' records carry raw bytes and vectors as arrays, JDK types only (ADR 0050), and
        // nothing compares them by equals
        disable("ArrayRecordComponent")
        check("NullAway", CheckSeverity.ERROR)
        // Checks only @NullMarked code, so nothing until packages are marked.
        option("NullAway:OnlyNullMarked", "true")
        option("NullAway:JSpecifyMode", "true")
        disableWarningsInGeneratedCode = true
        // Dagger's generated code
        excludedPaths = ".*/build/generated/.*"
    }
}

// Error Prone checks main and testFixtures (the frontends' tests use the fixtures as an API); the other
// source sets stay unchecked, so a test can pass null on purpose.
sourceSets.configureEach {
    if (name != "main" && name != "testFixtures") {
        tasks.named<JavaCompile>(compileJavaTaskName) {
            options.errorprone.enabled.set(false)
        }
    }
}

dependencies {
    "errorprone"(libs.findLibrary("errorprone-core").get())
    "errorprone"(libs.findLibrary("nullaway").get())
    "testImplementation"(platform(libs.findLibrary("junit-bom").get()))
    "testImplementation"(libs.findLibrary("junit-jupiter").get())
    "testImplementation"(libs.findLibrary("assertj-core").get())
    "testRuntimeOnly"(libs.findLibrary("junit-platform-launcher").get())
}

tasks.withType<Test>().configureEach {
    useJUnitPlatform()
}

spotless {
    java {
        palantirJavaFormat(libs.findVersion("palantirJavaFormat").get().requiredVersion)
        removeUnusedImports()
        trimTrailingWhitespace()
        endWithNewline()
    }
}

// The layers of ADR 0136, from the table in build-logic's Layers.kt: the main dependencies this module
// declares, and for the facade and the frontends the projects their main class paths reach.
val layerCheck = tasks.register<LayerCheck>("layerCheck") {
    description = "Checks that the module's main dependencies keep to the layers of ADR 0136."
    group = "verification"
    module = project.path
    val buckets = configurations.matching { it.name in MAIN_BUCKETS }
    declared = provider {
        buckets.flatMap { bucket ->
            bucket.dependencies.map { dependency ->
                when (dependency) {
                    is ProjectDependency -> Declared(bucket.name, dependency.path, true)
                    else -> Declared(bucket.name, "${dependency.group}:${dependency.name}", false)
                }.encode()
            }
        }
    }
    if (LAYERS[project.path] == Layer.FACADE || LAYERS[project.path] == Layer.FRONTEND) {
        val roots = listOf("compileClasspath", "runtimeClasspath").map { name ->
            configurations.named(name).flatMap { it.incoming.resolutionResult.rootComponent }
        }
        reached = roots[0].zip(roots[1]) { compile, runtime -> LayerCheck.projects(compile) + LayerCheck.projects(runtime) }
    } else {
        reached = emptySet()
    }
    report = layout.buildDirectory.file("reports/layerCheck.txt")
}

tasks.named("check") {
    dependsOn(layerCheck)
}
