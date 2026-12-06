package io.github.mfuerstenau.leia.buildlogic

/**
 * The layers of leia's modules (ADR 0136), lowest first. A module's main dependencies point only to
 * lower layers: none upward, none sideways within its layer, none on a test-only module.
 */
enum class Layer(val description: String) {
    /** Depends on no module of leia: the contracts and the Lucene 10 library. */
    STANDALONE("standalone"),

    /** Reads indexes: the backend and the runtimes it loads. */
    BACKEND("backend"),

    /** What every frontend talks to, and nothing else of leia's. */
    FACADE("facade"),

    /** Draws or serves leia: closed onto the facade. */
    FRONTEND("frontend"),

    /** The composition root, which wires the backend into a frontend and may depend on anything. */
    ROOT("composition root"),

    /** Exists only for tests, so that no main dependency may point to it. */
    TEST_ONLY("test-only"),
}

/**
 * The layer of every module. A new module gets an entry here, or `layerCheck` fails; this is the one
 * place the layers are written down for the build, as ADR 0136 describes them.
 */
val LAYERS: Map<String, Layer> = linkedMapOf(
    ":leia-protocol" to Layer.STANDALONE,
    ":leia-catalog" to Layer.STANDALONE,
    ":leia-i18n" to Layer.STANDALONE,
    ":leia-runtime" to Layer.STANDALONE,
    ":leia-core" to Layer.STANDALONE,
    ":leia-server" to Layer.BACKEND,
    ":leia-lucene3" to Layer.BACKEND,
    ":leia-lucene5" to Layer.BACKEND,
    ":leia-lucene7" to Layer.BACKEND,
    ":leia-lucene9" to Layer.BACKEND,
    ":leia-lucene10" to Layer.BACKEND,
    ":leia-client" to Layer.FACADE,
    ":leia-tui" to Layer.FRONTEND,
    ":leia-mcp" to Layer.FRONTEND,
    ":leia-rpc" to Layer.FRONTEND,
    ":leia-app" to Layer.ROOT,
    ":leia-test-servers" to Layer.TEST_ONLY,
)

/**
 * What of leia the facade's and the frontends' main class paths may hold, also transitively: the
 * facade, and the contracts it exports through its api (ADR 0136). Above all, never leia-server.
 */
val SEAM: Set<String> = setOf(":leia-client", ":leia-protocol", ":leia-catalog", ":leia-i18n")

/** The group of TamboUI, which nothing below the frontends may depend on. */
const val TAMBOUI_GROUP = "dev.tamboui"

/** The main source set's dependency buckets, whose declared dependencies the rules apply to. */
val MAIN_BUCKETS: Set<String> = setOf("api", "implementation", "compileOnly", "compileOnlyApi", "runtimeOnly")

/**
 * A dependency that a module declares in one of [MAIN_BUCKETS].
 *
 * @param bucket the configuration it is declared in, such as `implementation`
 * @param target a project's path, such as `:leia-server`, or an external module's `group:name`
 * @param project whether [target] is a project of this build
 */
data class Declared(val bucket: String, val target: String, val project: Boolean) {

    /** As [LayerCheck] takes it as input: `<bucket> <project|module> <target>`. */
    fun encode(): String = "$bucket ${if (project) "project" else "module"} $target"

    companion object {
        fun decode(line: String): Declared {
            val (bucket, kind, target) = line.split(" ", limit = 3)
            return Declared(bucket, target, kind == "project")
        }
    }
}

/**
 * What [module] breaks of the layer rules (ADR 0136): empty if nothing.
 *
 * @param declared the dependencies it declares in [MAIN_BUCKETS]
 * @param reached the projects on its main class paths, also transitively; checked only for the
 *     facade and the frontends
 */
fun layerViolations(module: String, declared: List<Declared>, reached: Set<String>): List<String> {
    val layer = LAYERS[module] ?: return listOf("$module is in no layer: give it one in LAYERS of build-logic's Layers.kt")
    val violations = mutableListOf<String>()
    for (dependency in declared.filter { it.project }) {
        val target = dependency.target
        val targetLayer = LAYERS[target]
        val edge = "$module ${dependency.bucket} $target"
        when {
            targetLayer == null -> violations += "$edge: $target is in no layer"
            targetLayer == Layer.TEST_ONLY -> violations += "$edge: $target is test-only"
            layer == Layer.ROOT -> {}
            layer == Layer.TEST_ONLY ->
                if (targetLayer != Layer.STANDALONE) {
                    violations += "$edge: a test-only module depends on standalone modules alone"
                }
            targetLayer == layer -> violations += "$edge: sideways, within the ${layer.description} layer"
            targetLayer > layer ->
                violations += "$edge: upward, from the ${layer.description} layer to the ${targetLayer.description} one"
            layer == Layer.FRONTEND && targetLayer != Layer.FACADE ->
                violations += "$edge: a frontend depends on the facade alone, :leia-client"
        }
    }
    if (layer < Layer.FRONTEND || layer == Layer.TEST_ONLY) {
        for (dependency in declared.filter { !it.project && it.target.startsWith("$TAMBOUI_GROUP:") }) {
            violations += "$module ${dependency.bucket} ${dependency.target}: TamboUI only in the frontends"
        }
    }
    if (layer == Layer.FACADE || layer == Layer.FRONTEND) {
        for (project in (reached - SEAM - module).sorted()) {
            violations += "$module reaches $project on its main class path; it may reach only $SEAM"
        }
    }
    return violations
}
