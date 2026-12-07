# Task list

The work queue for leia. Check items off (`[x]`) as they land. Finished items move to `docs/tasklist-done.md`.

## Languages (i18n)

Goal: the TUI and the GUI (`leia-egui`) show their texts in English, the default and source language, or in German, both read from one set of Fluent files (`.ftl`). Users can add their own languages, and override any bundled text, through folders in the usual search paths (ADR 0122). Branch `feature/i8n`.

The mechanism, in short:
- **Resources.** A subset of Fluent (`.ftl`), which leia parses itself, in Java and in Rust, without a Fluent library (ADR 0155 §3). One folder per language and one file per area: `<code>/{common,tui,gui,client,keys,language}.ftl`. Each key starts with its area (`common-`, `tui-`, `gui-`, `client-`, `key-`). An attribute is addressed as `message.attribute`. One copy of the files lives in the repository, and both builds embed it, so `leia.jar` and `leia-gui` need no extra files and can show their texts even when nothing else loads.
- **Lookup.** A key missing in the chosen language falls back to `en`. A key missing in `en` returns the key id and fails a debug assertion (Java: `assert`, on in tests; Rust: `debug_assert!`). leia never writes bidi isolation marks, so no U+2068/U+2069 reach a terminal.
- **The translator.** It holds the loaded bundles and the current language, and it is cheap to copy. `t(key)` and `t(key, args)` return a text. It is passed explicitly and never kept in a global, so parallel tests can run in different languages. A text that the backend or the client puts into a view is a message, not a finished text: its key, its string args and the English fallback. The frontend renders it with `notice(key, args, fallback)`, which falls back to `en` and then to the fallback, and never throws. Each argument has a kind (`TEXT`, `NUMBER`, `SIZE`, `DATE`, `KEY`), which the frontend formats in its language (ADR 0155 §6).
- **Numbers and plurals.** Each language's `language.ftl` sets its separators, its date pattern and its plural rule, in CLDR's syntax restricted to integers (`language-plural-one = i = 1 and v = 0`), so no CLDR data is needed (ADR 0155 §5). A number argument `$count` shows formatted, and a select on it takes its raw value: an integer key first, then the category from the rule, then the default. `en` writes `1,204,553` and `4.2 MiB` in both frontends, replacing the TUI's ungrouped digits and the GUI's spaces. `de` writes `1.204.553` and `4,2 MiB`. A number that is data, such as a document id, stays unformatted.
- **Key names.** Under `de`, the keycaps use German names (Strg, Umschalt, Eingabe, Entf, Pos1, Ende, Bild↑/Bild↓, Leertaste, Rücktaste). `keys("Ctrl+Shift+A")` maps them token by token through `key-*`. Arrows, F-keys and letters stay as they are.
- **Choosing a language.** In order: `--lang <code>`, then env `LEIA_LANG`, then the saved `language` in the config folder (one setting that the TUI and the GUI share, like `theme`), then `en`. The OS locale is never read. A code is matched by its primary subtag (`de-AT` → `de`). An unknown code gives one warning and English; it does not fall through to the next source.
- **Not translated** (stays English and stable): MCP results, the `--rpc` wire (method, record and error-code names), `leia.log`, `--version`, `--help`, CheckIndex's output, and Lucene's and the OS's messages.
- **The server's words.** A fixed sentence the server says to a user gets a code where it is made, and the client words it. The first are the converter's plan warnings. An `RpcException`'s message stays English: a frontend shows a headline keyed by its `ErrorCode` in its language, with the server's text as the detail (ADR 0155 §7).

Where the files go (settled in ADR 0155):
- **Bundled:** a new standalone module `leia-i18n` (the JDK only, layer "standalone" in `Layers.kt`), with the files in `leia-i18n/src/main/resources/leia/locales/<code>/<area>.ftl` and the glossary `GLOSSARY.md` beside them. `leia-egui` embeds the same files at build time (its `build.rs` lists them for `include_str!`, as it already reads `docs/rpc/leia.openrpc.json`), so there is no second copy.
- **User's own:** `locales/<code>/*.ftl` in each config candidate of `Platform`, the user's before the system's, as the themes are (`$XDG_CONFIG_HOME/leia/locales/fr/`, `~/.config/leia/locales/`, `/etc/xdg/leia/locales/`, `%APPDATA%\leia\locales\`, `%PROGRAMDATA%\leia\locales\`).
  - A folder with a new code adds a language.
  - A folder with a bundled code (`en`, `de`) overrides that language message by message: a message in a user file replaces the bundled one with the same id, and every other message stays.
  - The chain for a language is user, then system, then bundled. A message missing in all three falls back to `en`, built the same way.
  - A file that fails to parse, or uses anything outside the subset, is left out whole: it is logged, named once on the start screen or in the GUI's About, and left out, as a broken theme is. `--lang` naming a language that has only broken files exits 2 with the reason.
  - An optional `language.ftl` with `language-name = Français` gives the native name that the pickers show. Without one, the code is shown.

Tasks:
- [x] ADR 0155: Fluent, the mechanism above, where the files go, the user's languages and overrides, what is translated and what is not, and how views carry messages (keys) rather than finished texts. `AGENTS.md` got the architecture table's row, the layers, the tech stack and a code convention, each marked as being built. `docs/ui/features.md` got SH-9 Language. The CLI contracts wait for the CLI task, so that they never describe a flag that doesn't exist yet.
- [x] The format, in place of a spike of `net.xyzsd.fluent:fluent-base`: 2.0 needs ICU4J (15.2 MB, more than `leia.jar`'s 10.1 MB), and 0.72 is a line left behind. leia parses a subset of Fluent itself, in Java and Rust, with the plural rule, separators and date pattern in each language's `language.ftl` (ADR 0155 §3, §5). `fluent-syntax` 0.12 parses every construct of the subset without Junk.
- [x] The shared fixture, the specification of both parsers: `leia-i18n/src/test/resources/i18n/`, with `i18n-cases.json` (75 parse, 79 format, 8 plural and 98 unit cases), the `.ftl` files beside it and its `README.md`. The plural expectations are CLDR 41's from Babel, and the multiline and escape texts are `fluent-bundle` 0.16's. Pinned besides Fluent:
  - a broken file's line is where its entry starts, which is where Fluent's Junk starts too;
  - an id or an attribute twice is `DUPLICATE`, and `\{` and a surrogate escape are `SYNTAX`;
  - a byte order mark is stripped;
  - references nest at most 10 deep;
  - the plural category comes from the language the message came from, and the separators from the chosen language;
  - `size` rounds half up in integer arithmetic, `date` is in UTC (the user's choice), and an integer is `-?[0-9]+`.
- [x] `leia-i18n` (Java, the JDK only, layer standalone): `FtlParser` (ported from `fluent-syntax`'s structure, then the subset's checks), `Subset`, `PluralRules`, `Renderer`, `Format`; `Locales` (`of`, `languages`, `parse`, `nativeName`, `broken`, `userFiles`, `tr`), `Tr`, `LangChoice.resolve`, `LocaleLoader` (`bundled`, `load` over `ConfigFolder`s). The bundled `en` and `de` have `language.ftl`, `keys.ftl` and `common.ftl`; `tui`, `gui` and `client` are headers only, and `GLOSSARY.md` is a stub. 281 tests: `FixtureTest`, `BundledTest`, `TrTest`, `LangChoiceTest`, `LocaleLoaderTest`.
- [x] Rust side in `leia-egui/src/i18n/` (`parse.rs`, `plural.rs`, `render.rs`, `format.rs`, `mod.rs`): the same parser and API (`Locales::bundled`, `with_user_files`, `Tr`, `LangChoice::resolve`), and `build.rs` embeds the bundled files (`locales.rs`). The tests read the same fixture, and `fluent-syntax =0.12.0` (a dev-dependency) checks two things: Junk is found exactly where `fluentJunk` says, on the same line, and the bundled files have none. Until the GUI task the module has `#![allow(dead_code)]`.
- [x] Protocol: `AppMethods` `getLanguages` and `setLanguage`, records in `…protocol.app.i18n`, handled in `leia-client` (`LanguagesHandler` over `…client.i18n.LanguageStore`, which `Main`'s `--rpc` and `Tui.run` pass through `Services.withLanguages`). `getLanguages` answers:
  - the languages with their codes, native names and origins;
  - the user's and the system's files that parsed, for the GUI;
  - the broken files with their problems and lines;
  - `saved` and `canSave`. It names no language in use, which each frontend chooses (ADR 0155 §9).

  `setLanguage` saves `language` by the primary subtag, refuses an unknown code with `INVALID_PARAMS`, and, without a code, clears the user's file. `leia-client` exports `leia-i18n` through its `api` (`SEAM`). Also:
  - `Platform` has `localeFolders`, `languageFiles` and `languageWriteFile`;
  - `Locales.origins`;
  - the OpenRPC document is regenerated;
  - `leia-egui`'s wire test feeds the user files to its parser.
- [x] Messages instead of texts in views (ADR 0155 §6, §7): every view of `…protocol.app` carries leia's words as `Message(key, args, fallback)`, with `MessageArg` and `MessageArgKind`, in twelve stages:
  - convert, its codes, export, runtimes, check, commits, open, documents, search, analysis, terms and overview;
  - the keys are in `en/` and `de/client.ftl`, and `ClientKeysTest` checks that every key the client emits exists in both and that none is dead.
  - `leia-client` builds the words with `Messages` (`of`, `verbatim`, `embedding`, `english`), throws them with `Worded` and `InvalidInput`, and words a failure as `client-failure` (`Failures.of`, `Errors.message`).
  - The converter's warnings and schema changes are codes made on the server (`LuceneRuntime.API_VERSION` 30).
  - The TUI renders through `Words`, and the GUI through `words.rs`, both in the bundled English for now. The GUI's open window shows an expected failure's detail under its title. A fixture test renders every message to its fallback.
  - The client's words carry no frontend's keys: the TUI adds its own, and the runtimes view says `reopen`.
  - English counts are grouped now (`2,048`). The console, MCP and `leia.log` take the English fallback.
  - Left in English, for the frontends' tasks below: the analyzer's line (`AnalysisView.analyzerText`, `SearchSettings.analyzer`, from `AnalyzerSettings.text()`), the plan's errors (`ConvertPlan.errors`), and the mirrors' failures in `client-install-all-mirrors-failed`.
- [x] CLI: `--lang <code>` and `LEIA_LANG` (ADR 0155 §9).
  - `Main` resolves the TUI's language through `LangChoice.resolve` and hands `Tui.Start` a `Tui.Language`, the choice and its `Tr`, which `App.withLanguage` keeps for the TUI's translation.
  - An unknown code shows `Notice.LanguageUnknown` on the start screen once, and About has a Language line.
  - `--lang` naming a language whose files are all broken exits 2 with the reason (`LangChoice.broken`, in Java and Rust).
  - Every mode takes `--lang`; only the TUI uses it. The scripts pass it on unchanged.
  - `leia-gui --lang` holds for one run: `src/language.rs` resolves it over `getLanguages`, and an unknown code goes to stderr and About.
  - Both CLI contracts, the user README and the GUI's README are updated.
- [x] TUI: `Tr` from `Tui.run`, the texts of every screen, window, prompt, footer (`Keys`), the `g` menu, About and the start screen from `tui.ftl`. Key names go through `keys`, and numbers through `count`/`size`, replacing the grouping in `NumberFormat` where it is meant for people. A key on the start screen cycles the languages, like `T` for themes, and saves the choice. A language switch redraws the screen. German footers and popups must fit 80 columns: a Pilot test renders each screen under `de` at 80×24 and checks that nothing is cut off. `ScreensOnlyTest` gains a check that no screen holds a literal user-facing string outside `Tr` (allowlist for symbols). `Words` renders through `Tui.run`'s `Tr`. The TUI's own words move to `tui.ftl`:
  - `CommitText`;
  - the outcome lines of the runtimes window and `Mirrors.origin`;
  - "documents of …" in `Commits`;
  - the hints of `ErrorHints` and `Errors.withHint`;
  - the analyzer's line and its form's texts (`AnalyzerSettings.text()` and its helpers), with the query forms' `getMessage()`.

  The log window's level names become keys.

  Progress, shared-first (the words both frontends show are written once):
  - [x] Stage 1, the mechanics: `Words` per App, the footers, the `g` menu, About and the start screen, `N` cycles and saves the language, `TuiKeysTest`, and `ScreensOnlyTest`'s literal rule with its PENDING list.
  - [x] Stage 2, the shared tiers:
    - `common.ftl` families for the field structures, the places, the commits, the log levels (`LogLevel`), the mirror origin (`common-mirror-origin`, which the console's `Mirrors.origin` renders in English), the doc values' number formats (`DocValuesNumber`) and the points (`PointEncoding`), and the install's results (`InstallResultKind`, `common-install-runtime`, `common-install-removed`).
    - A family that the GUI shows capitalized has a `.title` attribute.
    - The analyzer's line is in the views as messages, and the analyzer form's input errors are `InvalidInput` with `client-analyzer-input-*` keys, which the GUI's own parser shows too.
    - `LogWindow` and `MirrorPicker` are converted whole.
    - The common verbs (Open, Close, Cancel, …) move to the GUI item, since only its buttons use them.
  - [x] Stage 3, the screens:
    - Every screen, window, popup and form takes its words from `tui.ftl` (or `common.ftl`), and `ScreensOnlyTest`'s PENDING list is gone.
    - Counts for people go through `Words.counted` and the `tui-count-*` plurals, sizes through `Words.size`. Table cells and data, such as doc ids, norms and decimals, stay as they are.
    - The forms' editing legend is `Form.textKeys`.
    - Key names in texts are `{ $key }` variables.
    - Lucene's names (stored types, token attributes, query syntax examples) stay English, marked `// not words`.
    - Follow-ups for stage 4: German column headers widen their columns, so check them at 80×24. The recall check's decimals and Jackson's JSON errors stay in `Locale.ROOT` and English.
  - [x] Stage 4, the German fit test at 80×24 and the docs:
    - `Fit` (test-only) finds a word that a border, a column or the screen's edge cut: a token on screen that is no word of the language's own files but the beginning of one (a token ending in `…` is shortened on purpose, a URL or `--option` is no prose). `FitScenes` collects a language's scenes at 80×24, the footer's lines and entries among them.
    - `GermanFitTest` (the start screen and its windows, and every screen of an open index with each key of its legend), and a `*FitTest` in the package of the analysis, check, commits, convert, documents, runtimes, prompt (open and export) and search screens, each over its `Play` with a `Words` of its own, in `en` and `de`.
    - What it found, and the fixes (each also in English where it held): the tab line cut `7 Check` at 80 columns (it drops its padding when it would pass the terminal); the About window cut the repository URL beside the logo; its key list misaligned a group name wider than 7; the open and export prompts' legends ran past the popup (`KeyLegend.wrapped`, which sizes the popup from the lines it needs); the search hint and two lines of the index panel ended in a cut (`Panels.ellipsized`).
    - German texts shortened to fit, for the review below: `tui-search-hint-like`, `-like-text`, `-doc-values` and `-knn` ("Mit { $key } … eingeben"), and `tui-overview-lucene-versions` ("Commit von"). `tui-search-hint-knn` is shorter in English too ("a [vector]").
    - Left as they are: a long help text that a panel's height clips (English too), and the terms screen's narrow term column.
    - A manual `--lang de` run at 80×24 over the demo index (overview, documents, terms, search and its forms, analysis, commits, check, the converter) found one more cut, the index panel's Lucene line, now fixed.
    - Docs: ADR 0155 (§1 `common.ftl` and `.title`, §9 `N`, the fit rule in Consequences), `AGENTS.md`, `docs/ui/features.md` SH-9, and the user README (`N`, `language`).
- [x] GUI: `Tr` held in the app state, all labels, menus, tooltips, dialogs, the jobs indicator, the shortcuts and Ctrl hints (`keys.rs` through `keys`) and `format.rs` numbers. A Language section in the settings switches live through `setLanguage`. Texts already shown, such as a toast, keep their language. `design/shots.sh` takes the screenshots under `de` too, to check for clipped buttons and labels. A test checks that every key literal used in `src/` exists in `en`. `words.rs` renders through the app's `Tr`, and the open window's titles come from `client-error-*`. The common verbs of its buttons (Open, Close, Reopen, Cancel, Export…, Copy, Retry) go in `gui.ftl` as `gui-action-*`, since only the GUI shows them (ADR 0155 §1).

  Progress:
  - [x] Stage 1, the mechanics:
    - The `Tr` of the language chosen sits in each frame's `egui::Context`, which belongs to one window (`words::install`, `words::tr`). A pure function takes `&Tr`. `words::english()` serves the tests and stderr.
    - `Language::early` takes `--lang` or `LEIA_LANG` among the bundled languages before leia answers. `Language::choose` serves the Language section of the Appearance popup, which saves through `setLanguage`, or holds for the run where leia can't save.
    - `format::num`, `size` and `counted` write in the language (`1,204`, `1.204`), with the plurals in `common-count-*`, moved there from `tui-count-*` (docs, segments, threads, jars, files, fields, words, stop words).
    - The Ctrl legend uses the language's key names.
    - `i18n_keys_test.rs`: every key that `src/` names is in `en` and `de`; no `gui-*` key of `en` is dead; the literal rule, with its `PENDING` files and `// not words`.
  - [x] Stage 2, the shell and the shared widgets (`shell.rs`, `window.rs`, `failure.rs`, `widgets/*`, About, the index menu, `screens/mod.rs`):
    - `rpc.rs`'s diagnostics stay English (the literal rule exempts it), as leia's stderr does; the failure window takes `--lang` or `LEIA_LANG` among the bundled languages, since no leia answers there.
    - A fixed table column is at least as wide as its header (`table::fitted`).
    - `common-about-licensed` moved from `tui.ftl`.
  - [x] Stage 3, the screens: every screen, dialog and form; `PENDING` is gone.
    - An open's error title is the client's headline of the error code (`words::headline`, `client-error-*`).
    - The words both frontends show moved to `common.ftl` (about 200 keys: column headers, counts, labels), keeping the TUI's reviewed German, so no TUI text changed.
    - The literal rule had skipped `main.rs`: it read a file only up to its first `#[cfg(test)] mod`, a bare declaration included.
  - [x] Stage 4: `design/shots.sh --lang de [--out <dir>]`, every shot looked at, and the docs.
    - Fixed: "No index open" in the title bar, the index menu's key names (`Strg+Umschalt+R`), the overview's postings and doc values cells running into each other (now cut with "…"), a few datives ("in 5 Feldern") and a caption shortened ("{ $key } klappt auf oder zeigt einen Knoten").
    - Seen in English too, left as it is: below about 700 px the converter's options and the overview's title bar run off the window, and the compact analysis's Term column collapses.
- [x] The server's remaining words as codes (ADR 0155 §7):
  - The converter's plan errors are `Writer.PlanError`s with a `PlanErrorKind` (`LuceneRuntime.API_VERSION` 31), made in `FieldUnion` and the four writers. On the wire they are `ConvertError`s, and `ConvertText.error` words them as the thirteen `client-convert-error-*` keys.
  - The convert window's view carries the words (`ConvertView.errors`), which the TUI, the GUI and `--convert` show.
  - Their values are Lucene's words or notation (`SORTED`, `2×4/1`, `128 FLOAT32 COSINE`, `<long: "id">!`).
  - The mirrors' failures are `client-install-mirror-failed` messages in `InstallRuntimeResult.details`, under the headline `client-install-all-mirrors-failed`, which lost `$failures`. Both frontends show them as indented lines under the failed runtime.
- [x] German texts: `de/*.ftl` and `GLOSSARY.md`, with formal address ("Sie"), buttons and menu items as infinitives, "…" for actions that open a dialog, and Lucene's own terms kept where German users know them (Index, Segment, Commit, Term, Posting, Doc Values, Norms, Stored Fields, Analyzer, Tokenizer, Hit). Every German term is a proposal until the user reviews it.
  - [x] `de/tui.ftl` reviewed (2026-12-07), the five keys shortened for 80×24 included.
  - [x] `de/gui.ftl` and `GLOSSARY.md` reviewed (2026-12-07), drafted with the GUI item and aligned with the reviewed TUI terms.
- [x] User languages, end to end (ADR 0155 §8):
  - `leia --write-language <code>` writes English's files as a template (`LanguageTemplate`);
  - each file left out is logged once (`LanguageStore`), named once on the TUI's start screen (`Notice.LanguagesLeftOut`) and listed in the GUI's About, with why as `common-locale-problem-*`;
  - `MainTest.aUsersLanguageFromItsTemplateToTheTui` goes from the template through `--lang fr`, a German override and a file left out to `getLanguages`, and `AppLanguageTest` shows them on the start screen;
  - the user README has "Languages of your own".
- [ ] Docs: `docs/ui/features.md` (the language switch on both frontends), the README's options, `AGENTS.md`'s commands and contracts, and the session summary.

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
    - [ ] The tag `release/v1.0.0` once merged into `main`.
    - [x] `leia-gui.exe` on Windows, from the dry run's zip with a portable Temurin 25 (through WSL interop): `leia.cmd --version`, `--download-runtimes` of all five, and `leia-gui.exe`'s About, Runtimes and the demo index's overview.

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
