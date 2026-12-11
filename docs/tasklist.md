# Task list

The work queue for leia. Check items off (`[x]`) as they land. Finished items move to `docs/tasklist-done.md`.

## Languages (i18n)

The lane is done (ADR 0155): English and German in the TUI and the GUI from one set of Fluent files, and the user's own languages and overrides from `locales/` in the config folders. Left to do by hand:
- [ ] `leia --lang fr` over a template with a broken file (the start screen's notice), `leia-gui --lang fr`'s About, and the GUI's live switch in Appearance.
- [ ] The user's read of the newest German (`design/shots.sh --lang de`) and the glossary's drift ("Indizes", "Abfrage", "Punkte").

## SonarQube quality gate

Goal: the quality gate passes on new code. The fix of 2026-10-18 (`88ea82a`, `8b696a4`) skipped rules by choice and left false positives open, and nothing is recorded in SonarQube, so each scan in a fresh docker container counts them again.

The lane is done (ADR 0088): on new code the gate passes, the accepted rules are whitelisted in the repository, and every module has no open issues and at least 85% coverage; `leia-test-servers` isn't analysed.

## Optional only as a return type

Goal: every module follows the rule in `AGENTS.md`, "Code conventions". `Optional*` is not used as a method parameter or field type, record components included. Optional inputs are overloads or JSpecify's `@Nullable`, with the exception of `leia-protocol`'s records (hard rule 3). `leia-client`, `leia-app`, `leia-tui`, `leia-mcp`, `leia-runtime`, `leia-server`, `leia-protocol`, `leia-core` and the runtime adapters `leia-lucene3`, `leia-lucene5`, `leia-lucene7`, `leia-lucene9` and `leia-lucene10` are done (ADR 0127). `runtime.support.Optionals` (`orNull`, `optionalInt`, `optionalLong`, `optionalDouble`) converts at the boundaries. `leia-client` set the pattern:
- records keep their components, now `@Nullable`, and their accessors become nullable;
- `OptionalInt` and `OptionalLong` become `Integer` and `Long`;
- `Optional` stays as a return type and for locals;
- JSpecify is a `compileOnlyApi` dependency.

Each module is one task, its callers included. The counts are from a regex scan of 2026-11-09 (parameters, fields and components, main + tests) and are approximate. Watch the AssertJ pitfalls: `isEmpty()` and `contains(x)` still compile on a `String` or `List` but mean something else; use `isNull()` and `isEqualTo(x)`.

The lane is done (ADR 0127).

## Null checking with Error Prone and NullAway

Goal: `@Nullable` (ADR 0127) is checked by the build, not only documentation. NullAway runs in the build (Error Prone, from `leia.java-conventions`) and checks the `@NullMarked` packages of every module, `leia-protocol` and the old runtimes included.

The lane is done (ADR 0127, ADR 0128, ADR 0129).

## Lucene 2 to 10 (ADR 0044)

Goal: every index from Lucene 2.1 to 10 opens in one leia, each read by a relocated Lucene that can read it, with the features of that Lucene and the rest switched off. The spike did Lucene 2.x and 3.x on Lucene 3.6.2 (`leia-lucene3`). Each Lucene major reads its own indexes and those of the major before it, so four runtimes besides Lucene 10 are needed; all four are done.

The lane is done. What each runtime can do, and how they differ: `docs/runtimes.md`.

## Backlog — future capabilities

From the read-only checklist in `docs/luke-features.md` §7. Ordered roughly by value. Each area will need its own records, handlers and probably an ADR for the cross-cutting parts.

None open.

## From `../lucene-explorer-features.md`

Three ideas from that list that leia lacks or half has, in this order. Each one gets a feature branch of its own: commits on the branch are fine, but nothing is merged into `main` until the user approves it. Each one starts with its ADR and with tests as its specification. It then goes through the layers in the usual order: runtime or server, protocol records and the golden `docs/rpc/leia.openrpc.json`, client session, TUI (its `*FitTest` at 80×24 in `en` and `de`), GUI (design frames first, then egui and `design/shots.sh`). It finishes with `docs/ui/features.md`, the `.ftl` files in both languages, and the README where it lists features.

### OV-5 Schema across segments (branch `feature/schema-across-segments`)

Goal: show where a field's schema differs between the segments of the open index, which older Lucenes allowed and Lucene 9 and later refuse. `FieldUnion.plan` (`leia-runtime/…/support/FieldUnion.java`) already finds these differences for the converter's plan (XC-4), so this lane only surfaces them:
- index options that differ;
- norms that only some segments have;
- doc values of two types;
- points or vectors of two shapes;
- two index sorts.
- [ ] ADR: what is shown (the plan's `Change`s and `PlanError`s with no target runtime, the writer's `Warning`s left out), where it is shown, and why a reader is needed (it goes through `RuntimeIndex.Copy`).
- [ ] Server: a method that runs `FieldUnion.planSources` over the open index's `SegmentSource`s (`RuntimeIndex.copy()`), behind a feature flag where `copy()` is empty. Test it against the test indexes of every runtime, including one whose segments differ.
- [ ] Protocol and client: the findings as `Message`s, reusing the converter's change and error codes (`ConvertChange`, `ConvertError`, ADR 0155 §7). Put them in `OverviewView`, per field and as a count over all fields, fetched once per index and reopen.
- [ ] TUI: a field that has findings is marked in the overview's fields table, and its findings show beside its details.
- [ ] GUI: the same in `overview.rs`, with the count in the statistics.
- [ ] Docs: OV-5 in `docs/ui/features.md`, and the feature flag in its table.

### SE-14 Explain two documents side by side (branch `feature/explain-compare`)

Goal: show why document A outranks document B. `startExplain` already explains any document against the search shown (SE-10), so this needs no server or runtime change.
- [ ] ADR: pinning an explanation, what is compared (each score, and the difference by top-level clause, with clauses matched only on one side marked), and when the pin goes (another search, the index closed).
- [ ] Client: `SearchModel`/`SearchSession` keep a pinned `SearchExplain` next to the current one, plus the comparison by clause. New operations: pin and unpin, and compare a hit with the pinned one.
- [ ] Protocol: the pinned explanation and the comparison in `SearchView`.
- [ ] TUI: a key to pin, and the two explanations side by side, or one above the other where 80 columns don't fit both.
- [ ] GUI: Pin and Compare in the explanation's head; two folded trees side by side, the clauses aligned, the difference per clause.
- [ ] Docs: SE-14 in `docs/ui/features.md`.

### SE-15 Why a document doesn't match (branch `feature/explain-why-not`, after SE-14, since both change the search session)

Goal: when an explained document doesn't match (SE-10), say what is probably wrong, not only that it doesn't match. The hints come from methods leia already has:
- `getTermDocFreqs` (AN-7) for the query's terms in their fields;
- the document's own terms in that field, from its term vector (DO-4) or a rebuild (DO-5);
- the field's flags (OV-2).
- [ ] ADR: the query's terms per field (from the rewritten query, or from the analysis of the query line by the client's analyzer), and the kinds of hint:
  - a term in no document of the field;
  - a term the document lacks while it has a term like it (the same stem or prefix: a stemmer or analyzer mismatch);
  - a field that isn't indexed or isn't tokenized;
  - a phrase over a field that has no positions;
  - a field the document has no terms in.
  
  Also settle the limits (how many terms, how long a rebuild may run) and when this runs (only for a miss, as a job).
- [ ] Server or runtime, only if needed: the query's terms per field, if the rewritten query's text isn't enough (`Query.visit` in the runtimes that have it).
- [ ] Client: a job in `SearchSession` after an explanation that doesn't match. It composes the lookups and puts the hints in `SearchExplain` as `Message`s.
- [ ] TUI and GUI: the hints under "doesn't match", with jumps to the term (TE-1) and to the document's field (DO-1).
- [ ] Docs: SE-15 in `docs/ui/features.md`.

## Index converter (ADR 0134)

Goal: a copy of an index of any Lucene that leia reads, written once by a newer runtime (lucene5, lucene7, lucene9, lucene10) through a `CodecReader` bridge and `IndexWriter.addIndexes`, into a new folder. The original stays read-only. Branch `feature/index-converter`.

- [x] ADR 0134, the exception in hard rule 1, this lane
- [x] Runtime interface 29: `Copy`/`SegmentSource` (reader side), `Writer` (writer side), `support.FieldUnion` (the one schema), a JDK-only `FakeSegmentSource` fixture
- [x] lucene10 as a target: the bridge and the writer (`…lucene10.convert`), tested against `FakeSegmentSource` (each kind of data, deletions, index sort, schema unification, norms, cancel)
- [x] `Copy` in lucene10 (`Lucene10Copy`): the demo and Lucene 9 indexes → 10, compared document by document (`Lucene10CopyTest`)
- [x] `Copy` in lucene9 (through `Lucene9Api` from 9.0 on), lucene7, lucene5 and lucene3 (terms reordered from UTF-16 to UTF-8): every test index from 2.4 to 8.x → 10 through the runtimes' class loaders, compared document by document (`ConvertRoundTripTest`)
- [x] Protocol and server: `planConvert`, `startConvert`, `getConvert` as a job, the target folder check, clean-up on failure and cancel (`…server.convert`, `ConvertBackendTest`)
- [x] lucene9, lucene7 and lucene5 as targets, each a bridge of its own Lucene's codec API (5.5 by document, through the field in memory)
- [x] TUI: `W` on the overview, the window of the plan and the job (`ConvertWindow`, `SessionPilotTest`)
- [x] CLI: `--convert <DIR> --to <FOLDER> [--segments keep|one] [--norms copy|recompute]` (`ConsoleConvert` in leia-client)
- [x] Cross-loader test: every test index to every eligible target (31), compared and checked; the source files unchanged (`ConvertRoundTripTest`)
- [x] Docs: `runtimes.md`, the README's section, options and key, the CLI contract and architecture in `AGENTS.md`
- [ ] Later: an open path with several indexes, mirrored below the target folder

## Layers and the UI seam (ADR 0136)

Goal: the modules are layered and checked by the build, and the frontends talk to `leia-client` alone, so that a second GUI (Rust with egui, in a repository of its own, over `leia --rpc`) needs no logic of its own beyond drawing, input and view state. Branch `feature/layered-architecture-update`.

- [x] Stage 1, the module boundaries: `Backend` and `RpcException` in `leia-protocol`, `ValueSlices` there too, the new `leia-catalog` (`RuntimeCatalog`, `RuntimesDir`), `leia-client` without `leia-server`, `leia-tui` and `leia-mcp` on `leia-client` alone, `layerCheck` over the table `LAYERS` of build-logic's `Layers.kt`, ADR 0136
- [x] Stage 2.1: one job poller in `…client.jobs` (the cadence of 10 polls at 10 ms, then 100 ms, and the dedup of slow polls), for the TUI's `Session` and MCP's `Jobs`; the error texts (`describe`, `withJarHint`) in `…client.errors`
- [x] Stage 2.2: the query syntaxes and settings in `…client.query` (`DocValuesSyntax`, `KnnSyntax`, `ParserSettings`, `ScoringSettings`, `LikeSettings`, `AnalyzerSettings`, `AnalysisSettings`), shared with MCP's `Queries`
- [x] Stage 2.3: a model per screen in `…client.<screen>` that holds the state and decides the requests, the TUI screen keeping drawing and keys:
  - [x] terms: `…client.terms.TermsModel`, with `PointTree` and `KnnGraphTree`; the TUI's `Terms` keeps the keys, the held keys' replay, the seek prompt, the legends and the scroll
  - [x] documents: `…client.documents.DocumentsModel`, with `DocFilter`, `Reconstruction` and `NumberFormat`; the TUI's `Documents` keeps the viewer, the prompts, the seek line, the focus, the scroll and the drawing
  - [x] search: `…client.search.SearchModel`, with `StoredScan`, `KnnRecall` and `HitFields` (in `…client.query`); the TUI's `Search` keeps the popups, the line editors (their text is the model's), the keys and the drawing, with `StoredScanPanel` and `KnnRecallPanel`
  - [x] analysis: `…client.analysis.AnalysisModel`, with `AutoStopWordsSearch`; the TUI's `Analysis` keeps the analyzer popup, the auto stop words popup (which draws the search and chooses its settings), the line editor, the focus, the scroll and the drawing
  - [x] the rest: commits (`CommitsModel`, `CommitText`), overview (`OverviewModel`, with the term scans' queue and the stored fields scan that were `App`'s), check (`CheckModel`), the window of `W` (`ConvertModel`, and `ConvertText`, shared with `--convert`, whose phases are now worded as in the window), the window of `D` (`RuntimesModel`, and `MirrorChooser.firstUntried`, the one rule of the picker and the fallback), the log window (`LogModel`), the export and open prompts (`ExportModel`, `OpenModel`); `IndexFormat` and `PathCompletion` moved to the client
- [x] Stage 2.4: `ScreensOnlyTest` refuses `…protocol.*Params` built in `leia-tui` outside the `Session` adapter: the startup calls are `Session.version` and `Session.runtimes`, `Action.AddJars` carries the paths, and the client builds the auto stop words search (`AutoStopWordsSearch.params`) and the filter of the documents storing a field (`OverviewModel.storingFilter`)
- [x] Stage 3.1: the client's services as protocol methods (ADR 0137), with handlers in `leia-client`, and `AppBackend`, which routes the server's methods to `LeiaBackend` and the client's to its own handlers, never on the backend thread:
  - [x] `…protocol.app.AppMethods`, `AppBackend` (the client's thread, negative job ids, `cancelJob` by sign), and the history: `getHistory`, `addHistory`
  - [x] the values: `formatValues`, doc-values numbers and points as the TUI shows them
  - [x] the document export: `startDocumentExport`, `getDocumentExport`, the request taken from the server
  - [x] the runtimes' install: `planRuntimes`, `startInstall`, `getInstall`, `answerInstall`, `useMirror`, and the error code `CANNOT_INSTALL`
  - [x] Docs: hard rule 3, the architecture, `leia-client`'s and `leia-protocol`'s rows in `AGENTS.md`
- [x] Stage 3.2: `leia-rpc`, a frontend (ADR 0138): `leia --rpc` serves `AppBackend` as newline-delimited JSON-RPC 2.0 on stdio, one request per method of `Methods` and `AppMethods`, answered when done and matched by `id`, an `RpcException` as its `ErrorCode` with the name in `data.error`; with `--jar`, `--server` and `--no-default-jars`, not with `INDEX_PATH`, `--directory`, `--mcp`, `--convert`, the download options, `--theme` or `--no-reader`; the history (`History.of`) and the runtimes' install shared with the TUI; `EveryMethodBindsTest` binds each method's smallest params
- [x] Stage 3.3: the schema of every method of `Methods` and `AppMethods` as an OpenRPC document (ADR 0139): `RpcSchema`, the records as JSON Schemas, the error codes once, `rpc.discover`, the golden copy `docs/rpc/leia.openrpc.json`; Stage 3.4: `RecordContractTest`, every method's fullest and smallest params and result written, checked against the schema and read back
- [x] Stage 3.5: the screen models on the wire (ADR 0137 §6, ADR 0140), so that a frontend in another language needs no logic of its own beyond drawing and input: a screen session per screen in `leia-client`, its view with a version, an operation per method that answers the view, and the notification `sessionChanged`, which `--rpc` writes; the TUI's screen moves onto its session with it
  - [x] The design, ADR 0140; the notifications (`AppNotifications`, `NotificationSink`, `x-leia-notifications` in the schema), `SESSION_NOT_FOUND`, `closeSession`
  - [x] The overview: `OverviewSession`, `OverviewView` and its nine methods, the TUI's overview on them (`Tui.run` builds an `AppBackend`)
  - [x] Terms: `TermsSession`, `TermsView` and its thirteen methods, each long list a window around its selection and the marks by the frontend's ids (ADR 0141), the TUI's terms screen on them
  - [x] Documents: `DocumentsSession`, `DocumentsView` and its twenty-one methods, the rows and the selected row's details whole, the jobs (rebuild, filter, matches) polled by the session, the jumps in the view, the TUI's documents screen on them (ADR 0142)
  - [x] Search: `SearchSession`, `SearchView` and its twenty-seven methods, the hits and the regex scan's as windows, the settings as records the popups edit, the jobs (search, explain, highlight, regex scan, recall check) polled by the session, what it hands to the documents screen in the view with a serial, the TUI's search screen on them (ADR 0143)
  - [x] Analysis: `AnalysisSession`, `AnalysisView` and its thirteen methods, outliving the index; the client's analysis, `SharedAnalysis`, which the search screens' sessions analyze with instead of `setSearchAnalyzer`; the analyzer form and the auto stop words popup edit and draw the view's records; the tokens as a window; the TUI's analysis screen on them, its session started with the TUI (ADR 0144)
  - [x] Commits: `CommitsSession`, `CommitsView` and its nine methods, the first session that needs no reader, its reopen without statistics (`ScreenSession.reopenedWithoutReader`), where the selected segment's documents are in the view, the TUI's commits screen on them, its session started with each index (ADR 0145)
  - [x] Check: `CheckSession`, `CheckView` and its ten methods, the first session started when its screen is first shown, the indexes and segments whole with the outcome joined, the cursor the frontend's and the toggles absolute, the check a job polled by the session, its output a window that `scrollCheckOutput` moves, the TUI's check screen on them (ADR 0146)
  - [x] The windows, a session each (ADR 0147 on):
    - [x] Convert: `ConvertSession`, `ConvertView` and its seven methods, started with the window and closed with it, the folder sent with the operations that need it and its `startError`, the copy a job polled by the session, the TUI's window of `W` on them; and `completePath`, a typed path completed on the client's machine (ADR 0147)
    - [x] Runtimes: `RuntimesSession`, `RuntimesView` and its eight methods, outliving the index, its plan off the client's thread, the rows whole with their details as records and the cursor the frontend's, the install a job polled by the session, one at a time, and awaited by the client's close, the load of the new runtimes, the TUI's window of `D` on them (ADR 0148)
    - [x] Export: `ExportSession`, `ExportView` and its five methods, started with the prompt and living until the export ends, the terms' job and the document's `ExportJob` followed by the session, the progress and outcome worded in the view, the clipboard's text in one view, the TUI's prompts of `E` on them; the TUI polls no job of its own anymore (ADR 0149)
    - [x] Open: `OpenSession`, `OpenView` and its five methods, needing no index and surviving its own open, which opens through the client's own `Backend`, reads the statistics and closes the index again if they fail, adds the history, and leaves the screens' sessions to the frontend; the `Directory` chosen last and the failed path kept by the client; the hints worded by the TUI from `errorCode`; the TUI's prompt of `o` on it (ADR 0150)
    - [x] Log: `LogSession`, `LogView` and its five methods, needing no index and outliving each, new records found on the client's timer every 100 ms, never on each record, and notified coalesced; the lines as a window that `scrollLog` moves, the level absolute and kept by the client for the next window, the copy once in a view; the buffer handed in through `AppBackend.Services`; the TUI's window of `L` on it (ADR 0151)
- [ ] Stage 4 (in `leia-egui/` of this repository and in the zip, ADR 0152): `leia-egui`, its serde types generated from the schema, spawning `leia --rpc`; first the overview
  - [x] A look-and-feel prototype, first in `~/Work/leia-egui`, in a flat shadcn/ui style: designs in FigCraft (`design/`), then egui with every record and method generated from the schema by `build.rs` (typify); the shell, the open window and the runtimes window wired to `leia --rpc` through their sessions, and a wire test through a real leia, an install included; then responsive (a compact width, the sidebar a rail of Lucide icons below 900 px or on Ctrl+B), the window's own title bar (drag, maximize, the window buttons, the resize edges; `--native-frame` keeps the window manager's), and keyboard hints that show while Ctrl is held, with the TUI's keys as Ctrl shortcuts; then three themes (zinc dark, zinc light, Nord; Ctrl+T, kept in a settings file), keyboard-only use (Tab in reading order, a focus ring only for keyboard focus, F6 between regions, no Tab trap), zoom (75 to 200 %) and reduced motion
  - [x] Moved into `leia-egui/` and into the release (ADR 0152): `build.rs` reads `docs/rpc/leia.openrpc.json` in place; the executable `leia-gui` runs the `leia` script beside it and shows why leia can't start; `leiaZip -PguiDir` packs `leia-gui`, `leia-gui.exe` and their licenses (`THIRD-PARTY.md` by `cargo about`, `cargo deny`); `build-dist.sh` builds the GUI where cargo is; the release builds it on Ubuntu 22.04 and Windows and runs its wire tests
  - Each part is two steps, in this order:
    - its frames in FigCraft, built by `leia-egui/design/src/frames.py` into `leia-egui/design/leia-egui.figcraft` and PNGs (FigCraft: `leia-egui/tools/figcraft/README.md`);
    - then egui, which draws its session's view and screenshots it beside the frames (`egui-*.png`).
  - The design follows `docs/ui/features.md`: each feature with its preconditions, a disabled feature saying what it lacks (SH-2), the chains of §4 kept short. The IDs are the inventory's.
  - [x] Foundations, before the first index screen
    - [x] Design: bring `frames.py` up to the prototype.
      - the window's own title bar with its buttons and the Appearance popup, and the sidebar's rail;
      - the key caps of the Ctrl hints and the focus ring;
      - the three palettes as tokens, with one screen framed in each.
    - [x] Design: the shared patterns (`patterns.py`, `design/patterns-*.png`).
      - a long list as a window around its selection (ADR 0141): table, selection, paging, seek;
      - a split of list and details;
      - a job's progress and cancel, and a place for running work (SH-6);
      - an error with its hints (SH-7);
      - empty, loading and disabled states;
      - a dialog and a popup form.
    - [x] egui: the same patterns as widgets in `src/widgets/`, with a test screen for screenshots (`--screen patterns`); the runtimes screen draws its table, retry question, progress and alerts with them.
      - a virtual table over a window's rows that asks its session to move the window;
      - the split, the job bar with cancel, the error alert with hints.
    - [x] egui: a generic screen session in Rust, from the open and runtimes screens: start, `sessionChanged`, fetch the view, `closeSession` and the `closed` view.
      - The sidebar's places are enabled by the open index's `features`, with the reason a place is disabled (SH-2).
  - [x] Overview (OV-1 to OV-4: statistics, fields, term counts and top terms, stored fields)
    - [x] Design: the statistics, the fields table and its sort, the top terms of the selected field, the stored fields scan as a job (`overview.py`, `design/overview-*.png`).
      - the hand-offs: a field to the terms and the analysis, a top term to the search.
    - [x] egui: `startOverview` and its operations; the TUI's keys as Ctrl shortcuts (Ctrl+A count all, Ctrl+F stored fields, Ctrl+S the sort, Esc cancel); sortable headers in the table widget; `--press` for screenshots (`design/egui-overview*.png`).
  - [x] Terms and the index structures (TE-1 to TE-7)
    - [x] Design: the fields, the terms with seek, the postings, and the postings through a filter (`terms.py`, `design/terms-*.png`).
      - the BKD tree and the HNSW graphs as trees, a node's neighbours of every level in one list, the walk;
      - the jumps out, in the frames only: a posting, a point or a node to its document, Search, Export.
    - [x] egui: `startTermsScreen` with its windows, the trees, the point values through `formatValues` with the format chosen, Ctrl+F (seek), Ctrl+Shift+F (only the filter's), Backspace (walk back); the session's focus and the keyboard's kept in step (`design/egui-terms*.png`).
      - the overview's hand-offs: its Terms (Point tree, HNSW graph) button on a field, and Enter on a top term (`showTermsField`);
      - Back (`src/history.rs`): each hand-off keeps the place it left, with `markTerms` where it is the terms, and Back or Alt+← restores it (`restoreTerms`).
      - The tables after a first try: a scroll leaves the selection and asks for its rows with `scrollTerms`, the next page at the end (ADR 0153); room for the scroll bar; a click on a cell's text selects its row; a right-click copies a text in full, or a row's cell or the row.
  - [x] Documents (DO-1 to DO-8)
    - [x] Design: a document's rows and their sort, a stored value whole with its decoding (the viewer), the term vector, the rebuild of a field as a job (`documents.py`, `design/documents-*.png`).
      - the walk of `[`/`]`, the filter's steps, the segments and the pin;
      - a document arriving from elsewhere, with what brought it.
    - [x] leia: the view carries what the TUI worded itself, the norm's field lengths per row and the rebuild's tokens (ADR 0154); no `scrollDocuments`, the lists are whole (ADR 0153 amended).
    - [x] egui: `startDocumentsScreen`, the viewer (text, hex, JSON, delimited, the whole value through `getStoredValue`), the terms jump the view lists, the marks (`design/egui-documents*.png`).
      - the overview's hand-off: the documents that store a field (`filterDocuments` with the storing filter, behind `STORED_FIELDS` and `FILTER`, refused once the stored fields scan found none).
      - the terms' hand-offs: a posting, a point or a node to its document, the posting's positions (TE-5, `showDocumentsHit`), marking the terms for Back; the walk, which steps the terms (`stepTermsPosting`) and hands the posting back; the documents' filter into the terms (`filterTerms`).
      - the jumps to the search, the analysis, the commits and the documents like this one come with their screens.
  - [x] Search (SE-1 to SE-13)
    - [x] Design: the query line with its mode, the settings as popups (parser, scoring and sort, hit fields, analyzer).
      - the hits as a window;
      - explain and highlight of a hit;
      - the term, doc values, like-this and nearest searches;
      - the regex scan and the recall check as jobs;
      - the results as a filter for the documents.
    - [x] egui: `startSearchScreen`, the popups, the hand-off to the documents (`SearchHandOff`), the marks.
      - the overview's hand-off: Search on a top term (`searchTerm`), and the stored fields scan's outcome (`setSearchStoredFields`).
      - the terms' hand-off: Search the selected term (the terms view's `search`).
  - [x] Analysis (AN-1 to AN-6)
    - [x] Design: the text and the steps with their tokens, the analyzer form (custom analyzer, for a field), the auto stop words (`analysis.py`, `design/analysis-*.png`).
      - a document's value analyzed;
      - outliving the index.
    - [x] leia: `scrollAnalysis`, the tokens' window apart from the selection (ADR 0153 amended); `analyzeAnalysisValue` takes the value's field, analyzed for when indexed, in the TUI too (ADR 0144 §10).
    - [x] egui: `startAnalysisScreen`, started once and kept across indexes; the analyzer the search uses; the steps as chips, the analyzer's dialog, the auto stop words' (`design/egui-analysis*.png`).
      - the overview's hand-off: Analyze for a field (`setAnalysisField`).
      - the documents' hand-off: Go to › Analyze this value (`analyzeAnalysisValue` with its field).
      - `build.rs` keeps an empty word set apart from none (`KEEP_EMPTY`).
  - [x] Commits (CO-1 to CO-3)
    - [x] Design: the commits of each index directory, a commit's details with its segments, a segment leading to its documents (`commits.py`, `design/commits-*.png`).
      - an older commit, a segment merged away, several index directories with an unreadable commit, the states.
    - [x] egui: `startCommitsScreen`, also without a reader; the details of the commit or the segment, whichever was chosen last; Read again (Ctrl+R) (`design/egui-commits*.png`).
      - the hand-offs: a segment's documents, pinned (`showDocumentsSegment`), and a document's commit from the documents' Go to (`showCommitsSegment`), with the marks for Back.
      - `--no-reader` for `--open`; Alt+← was lost to the title bar's Back button, now both go back.
  - [x] Check (CH-1 to CH-3)
    - [x] Design: the indexes and segments with their marks, the level and threads, the check as a job with its output and outcome joined to the targets (`check.py`, `design/check-*.png`).
      - a check running, done and scrolled up, problems found, without a reader, a Lucene without levels, the states; the output as a pattern (`patterns-output.png`).
    - [x] leia: the view's failed listing no longer ends with the TUI's key; the TUI adds it.
    - [x] egui: `startCheckScreen`, started when the place is first shown; the marks, the level and threads, the check with Cancel (Esc), List again (Ctrl+R), Mark all (Ctrl+A) (`design/egui-check*.png`).
      - `widgets/output.rs`, the output as a window that `scrollCheckOutput` moves, following its end until scrolled up; for the log window too (`--pattern output`).
  - [x] Export and convert (XC-1 to XC-4)
    - [x] Design: the export of the terms and of a document (the file, the overwrite question, progress, outcome), the copy to the clipboard (`export.py`, `design/export-*.png`).
      - the convert window: target, plan and its warnings, folder and options, the copy as a job (`convert.py`, `design/convert-*.png`).
      - a running export hidden in the title bar's jobs, and one that ended there; Export… on the overview's field and Write a copy… in its title bar.
    - [x] leia: the convert view's error without a runtime no longer ends with the TUI's key; the TUI adds it.
    - [x] egui: `startExportWindow` and `startConvertWindow`, each a dialog; the file's and the folder's line with `completePath` (SH-8, `widgets/path.rs`, the open window's too) (`design/egui-export*.png`, `egui-convert*.png`).
      - the convert window from the overview (Write a copy…, Ctrl+W), Open the copy when done.
      - the export of a field's terms from the terms (the terms view's `exportField`, Export… in the terms pane's head) and the overview's field, and of a document from the documents' title bar (Ctrl+Shift+E), Copy JSON (Ctrl+Shift+C).
      - the jobs indicator for real (SH-6, Ctrl+Shift+J): a hidden export, its Cancel, and its link back to the dialog.
  - [x] The rest of the shell
    - [x] Design: the log (SH-5, `log.py`) and About (SH-1, `about.py`) with the notices and why an index opens only without a reader (`design/log-*.png`, `about-*.png`).
      - the loaded jars and adding jars (EX-1, EX-2), a place of the tools (`jars.py`, `jars-*.png`);
      - reopen and close (OP-4, OP-5), the title bar's index badge as a menu, and on the Open place's card (`index_menu.py`, `index-menu-*.png`, `open-opened*.png`, `open-closed.png`).
    - [x] egui: `startLogWindow` (`log.rs`), `version` and the notices embedded (`about.rs`, F1), `getJars` and `addJars` (`jars.rs`, Ctrl+Shift+X), `reopenIndex` and `closeIndex` (`index.rs`, Ctrl+Shift+R, Ctrl+Shift+W) (`design/egui-log*.png`, `egui-about.png`, `egui-jars*.png`, `egui-index-menu-*.png`, `egui-open-*.png`).
      - the places' Ctrl shortcuts take only their own Shift (`keys::consume_exact`): Ctrl+Shift+D on the analysis no longer went to the runtimes.
  - [ ] Release checks
    - [x] The `design/egui-*.png` retaken without local paths: `design/shots.sh`, every shot in a home of its own (`/home/ana`, a user namespace), the overview's path and the runtimes' folder with `~`; `egui-search-go-to.png` by hand (a popup).
    - [x] The release workflow: a dry run by hand (`workflow_dispatch`, ADR 0123 §6) on the branch (run 47654486856, `b9e8cbb`: tests, both GUIs and the zip green, the release skipped).
    - [x] The tag `release/v1.0.0` once merged into `main`.
    - [x] `leia-gui.exe` on Windows, from the dry run's zip with a portable Temurin 25 (through WSL interop): `leia.cmd --version`, `--download-runtimes` of all five, and `leia-gui.exe`'s About, Runtimes and the demo index's overview.

## Remote mode (ADR 0157)

leia-gui over `ssh <host> leia --rpc` landed (SH-11; see `tasklist-done.md`), with the fake-ssh wire tests. Left to check by hand, with a real ssh:
- [ ] `ssh localhost` with key authentication through the agent: connect, open an index, Disconnect.
- [ ] An unknown host (an alias with a fresh `UserKnownHostsFile` in `~/.ssh/config`): the host-key dialog, Trust and connect.
- [ ] Password authentication against a throw-away sshd container: the password dialog, a wrong password's failure.
- [ ] sshd killed mid-session: the failure window with Reconnect and Back to local.
- [ ] A changed host key: the failure with `ssh-keygen -R`.
- [ ] `leia-gui --remote <host>` with no local leia on `PATH`.
- [ ] A key file that is not in the agent (with a passphrase: its dialog), and `ssh://user@host:2222` against the sshd container on another port.
- [ ] Windows' `ssh.exe`: whether it honours `SSH_ASKPASS_REQUIRE=force`; if not, a WARNING in the connection's log that points to key authentication.
- [ ] ADR 0158 over a real ssh: a field's terms of a large index exported to this computer (the fetch's progress, Cancel mid-fetch leaves no `.leia-part`), `~/.cache/leia/exports/` on the host empty after Close, and the Converter blocked until Disconnect.

## MCP mode

Goal: the tools cost an agent few tokens, then they answer why a query matches or not. Measured on the demo index (compact JSON, the text item): a default `search` of 10 hits is 45.6 KB (about 13k tokens), with `fields: [id, title]` 2.5 KB; `get_document` 6.2 KB, `index_info` 5.7 KB, `reconstruct_fields` of every field 7.3 KB; `tools/list` 5 KB of descriptions and input schemas. The first five checks and changes are done (ADR 0103); the output size comes first, in this order; each change updates `tools.json`.

Each tool is over a method the backend has; it checks the runtime's `features` and answers `NOT_SUPPORTED` without them. Short descriptions keep the cost of `tools/list` down. The tools are done, and so are the costs that needed the protocol to change (ADR 0116).

Not planned: highlighting, the point tree and the KNN graph, the term export, filters, `addJars` and the runtimes, resources and prompts.

## Download mirrors for runtime jars

The lane is done (ADR 0124).

## Open prompt

None open.

## Documentation

None open.

## Bugs

None open.

## Open questions

None right now. Settled: release platforms and distribution (ADR 0004).
