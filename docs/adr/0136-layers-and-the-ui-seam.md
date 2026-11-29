# ADR 0136 — Layers, checked by the build, and the seam of the frontends

- **Status:** Accepted
- **Date:** 2026-11-29
- **Amends:** ADR 0126 §1 (`leia-client` no longer depends on `leia-server`) and its rejected alternative "several small modules" (the runtime catalog becomes a module of its own); ADR 0034 §5 (`RpcException` is in `leia-protocol`, and the frontends depend on neither `leia-server` nor `leia-protocol` directly); AGENTS.md, the architecture box, the module table and the dependency direction

## Context

The frontends reached into `leia-server`, though only `leia-app`'s `Main` starts the backend. They did it to name types:

| From `leia-server` | Used by | What it is |
|---|---|---|
| `LeiaBackend` | `leia-tui` (`Tui`, `Session`), `leia-mcp` (`McpServer`), `leia-client` (`DocumentExporter`, `ConsoleConvert`) | the call API `call(RpcMethod<P, R>, P)`: a contract |
| `RpcException` | `leia-tui`, `leia-mcp`, `leia-client` | an `ErrorCode` and a message: a protocol concept |
| `RuntimeFolders.Known`, `ListedJar`, `KNOWN`, `LATEST`, `LIST`, `EMBEDDED`, `forMajor`, `listedJars`; `RuntimeCatalog`; `RuntimesDir` | `leia-tui` (`RuntimeWindow`, `App`, `Action`), `leia-client` (the install, `Platform`) | the runtime catalog: JDK only, but beside the server's static loader state |
| `document.ValueSlices` | `leia-mcp` (`tools/Slices`) | a pure function (ADR 0117) |

So `leia-client` had `api(leia-server)`, and every frontend had the whole backend on its class path. Nothing but discipline kept a frontend from calling a handler or a runtime directly. Another frontend, such as a GUI in another language behind a wire (`leia --rpc`), needs a facade that is the whole of what a frontend gets, with rules that the build checks.

## Decision

1. **The seam is an interface in `leia-protocol`.** `…protocol.Backend` has one method, `<P, R> CompletableFuture<R> call(RpcMethod<P, R>, P)`. `LeiaBackend` implements it. `Tui.Start`, `Session`, `McpServer`, `DocumentExporter.Calls.of` and `ConsoleConvert` take a `Backend`. Only `leia-app` knows `LeiaBackend`, starts it and closes it (dependency inversion).
2. **`RpcException` moves to `leia-protocol`** (`…protocol.RpcException`), unchanged, and so does `ValueSlices` (`…protocol.document.ValueSlices`).
3. **`leia-catalog`, a new standalone module**, with the JDK and JSpecify alone, holds `RuntimeCatalog` and `RuntimesDir` (`…catalog`). `RuntimeCatalog` takes from `RuntimeFolders` what isn't loading: `Known`, `ListedJar`, `KNOWN`, `LATEST`, `LIST`, `EMBEDDED`, `forMajor`, `listed` and `listedJars`. The catalog `META-INF/leia/runtimes.json` and `runtimeCatalogCheck` move with it. `RuntimeFolders` keeps the loading and its state.
4. **The layers**, lowest first. A module's main dependencies (`api`, `implementation`, `compileOnly`, `compileOnlyApi`, `runtimeOnly`) point only to lower layers: none upward, none sideways within a layer, none on a test-only module.

   | Layer | Modules |
   |---|---|
   | standalone | `leia-protocol`, `leia-catalog`, `leia-runtime`, `leia-core`: no module of leia |
   | backend | `leia-server`, `leia-lucene3`, `5`, `7`, `9`, `10` |
   | facade | `leia-client` |
   | frontend | `leia-tui`, `leia-mcp`, and any later one, such as `leia-rpc` |
   | composition root | `leia-app`, which may depend on anything |
   | test-only | `leia-test-servers`, which no main dependency may name |

   The contracts are standalone, at the bottom, because everything above depends on them. `leia-server` depends on `leia-protocol` to implement `Backend`, and the frontends call through that interface. So the call goes from a frontend to the server, while each dependency points down to the contract.
5. **The frontends are closed onto the facade.** A frontend declares `leia-client` as its one module of leia, and sees `leia-protocol` and `leia-catalog` through its `api`. The main class paths of the facade and the frontends, also transitively, hold no module of leia but `leia-client`, `leia-protocol` and `leia-catalog`: never `leia-server`, `leia-runtime`, `leia-core` or a runtime. Tests may reach lower, to run a real backend (`testImplementation(project(":leia-server"))`).
6. **Absolute boundaries.** Nothing below the frontends depends on TamboUI. Lucene lives only in a runtime's class loader (`noLuceneCheck`, `noLuceneInJarCheck`, `adapterJarCheck`, unchanged). A standalone module depends on no module of leia.
7. **The build checks it.** The layer table is `LAYERS` in build-logic's `Layers.kt`, the one place for it, and a module that isn't in it fails. `leia.java-conventions` registers `layerCheck` in every module, from the dependencies the module declares and, for the facade and the frontends, the projects its resolved `compileClasspath` and `runtimeClasspath` reach. `check`, and with it `./gradlew build`, runs it. The rules inside a module stay tests (`ScreensOnlyTest`, `SlotsOnlyTest`, `IsolationTest`, which now also keeps `leia-server` and `leia-runtime` off `leia-client`'s main class path).
8. **What a frontend gets from `leia-client`** (the UI seam): `Backend.call` with `Methods` and the records; the jobs' `start<Op>`, `get<Op>` and `cancelJob` through it (ADR 0005); the client's services (the platform's folders, the log, the history, the install and its catalog, the export, the converter's console, the values' decoding). The aim is that a frontend which draws nothing and takes no keys, such as `leia --rpc`, can do everything the TUI does.

## Alternatives considered

- **The layers of the plan's picture**, with `leia-protocol` above `leia-server` and `leia-server`'s dependency on it as an allowed exception. Rejected: an exception in the check weakens it, and ordering the layers by the direction of the dependencies needs none.
- **Strict layers**, where a module sees only the layer just below. Rejected: every layer would have to re-export the contracts, and the facade would turn into a sinkhole that only forwards calls.
- **ArchUnit for the module rules.** Rejected for the module graph: Gradle knows it already, and a test runs only after compiling, which a dependency that shouldn't be there has already allowed. ArchUnit may still serve rules inside a module later.
- **`RuntimeCatalog` in `leia-protocol`.** Rejected: the catalog isn't part of the API between a frontend and the backend, and the runtimes' list format isn't a record.

## Consequences

- The module graph's main edges are: `leia-app → leia-tui, leia-mcp, leia-client, leia-server, leia-protocol, leia-catalog`; `leia-tui → leia-client`; `leia-mcp → leia-client`; `leia-client → leia-protocol, leia-catalog` (both `api`); `leia-server → leia-protocol, leia-catalog` (both `api`), `leia-runtime`.
- A new module needs a line in `LAYERS`. A frontend that needs something of the server gets it through `leia-client` or the protocol, or `layerCheck` fails.
- `leia.jar` is unchanged in content: the same classes, in other packages, and `leia-catalog.jar`'s.
- The next steps grow the facade: one job poller for the TUI and MCP, the query syntaxes, the screens' models, then the client's methods as protocol methods and `leia-rpc`, for a frontend in another language.
