package io.github.mfuerstenau.leia.buildlogic

import org.gradle.api.DefaultTask
import org.gradle.api.GradleException
import org.gradle.api.artifacts.component.ProjectComponentIdentifier
import org.gradle.api.artifacts.result.ResolvedComponentResult
import org.gradle.api.artifacts.result.ResolvedDependencyResult
import org.gradle.api.file.RegularFileProperty
import org.gradle.api.provider.ListProperty
import org.gradle.api.provider.Property
import org.gradle.api.provider.SetProperty
import org.gradle.api.tasks.CacheableTask
import org.gradle.api.tasks.Input
import org.gradle.api.tasks.OutputFile
import org.gradle.api.tasks.TaskAction

/**
 * Checks a module's main dependencies against the layers of [LAYERS] (ADR 0136), with the rules of
 * [layerViolations]. `leia.java-conventions` registers it in every module, and `check` runs it.
 */
@CacheableTask
abstract class LayerCheck : DefaultTask() {

    /** The module's path, such as `:leia-tui`. */
    @get:Input
    abstract val module: Property<String>

    /** The dependencies the module declares in [MAIN_BUCKETS], each [Declared.encode]d. */
    @get:Input
    abstract val declared: ListProperty<String>

    /** The projects on the module's main class paths, also transitively. */
    @get:Input
    abstract val reached: SetProperty<String>

    /** Written when the check passes, so that the task can be up to date. */
    @get:OutputFile
    abstract val report: RegularFileProperty

    @TaskAction
    fun check() {
        val dependencies = declared.get().map(Declared::decode)
        val violations = layerViolations(module.get(), dependencies, reached.get())
        if (violations.isNotEmpty()) {
            throw GradleException(
                "The layers of ADR 0136 are broken:\n" + violations.joinToString("\n") { "  - $it" })
        }
        report.get().asFile.writeText(
            "${module.get()} is in the ${LAYERS.getValue(module.get()).description} layer, and keeps to it\n")
    }

    companion object {
        /** The projects that [root] reaches, itself left out. */
        fun projects(root: ResolvedComponentResult): Set<String> {
            val seen = mutableSetOf<Any>()
            val found = sortedSetOf<String>()
            fun walk(component: ResolvedComponentResult) {
                if (!seen.add(component.id)) return
                val id = component.id
                if (id is ProjectComponentIdentifier && component != root) {
                    found += id.projectPath
                }
                component.dependencies
                    .filterIsInstance<ResolvedDependencyResult>()
                    .forEach { walk(it.selected) }
            }
            walk(root)
            return found
        }
    }
}
