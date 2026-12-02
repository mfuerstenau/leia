# ADR 0034 — The TUI in Java on TamboUI

- **Status:** Accepted on 2026-10-09, after the spike ("Spike results"); decision 1 changed by it: Panama, with JLine as the fallback
- **Date:** 2026-10-09
- **Supersedes:** ADR 0001, ADR 0003
- **Amends:** ADR 0004 (the folders and the launch), ADR 0005 decision 2 (the transport)
- **Amended by:** ADR 0082 (§9: one `dist/leia-<version>.zip` instead of a folder per OS), ADR 0087 (§7: the log window, `L`, which also sets the level), ADR 0122 (§7: the log goes to the first writable state folder)

## Context

leia is two processes in two languages: the Rust/ratatui TUI spawns `leia-server.jar` and talks JSON-RPC to it over a pipe (ADR 0001). That has a price:

- **Every DTO is written twice**, as a Java record and a serde struct, and golden fixtures with round-trip tests on both sides keep the two in step (ADR 0003). A new method touches six places (`AGENTS.md`, hard rule 4).
- **Two toolchains.** The Windows build needs `cargo-zigbuild` and zig. The tests against the real server run as `cargo test -- --ignored`, with indexes, jars and a Java 25 runtime that Gradle has to build first.
- **Two languages for one UI's logic.** Anything the UI parses or formats (doc values lines, Lucene ranges, byte strings) exists in Rust next to the Java that understands it.

TamboUI (https://tamboui.dev) is a terminal UI library for Java modelled on ratatui and Textual: immediate-mode widgets and layouts like ratatui's, a toolkit DSL, TCSS styling, and Pilot for driving an app in tests. Its backends are JLine 3, Panama (Java 22+) and Aesh. What is known so far:

- The latest release is `dev.tamboui:tamboui-toolkit:0.5.0` (2026-09-14). The docs are at 0.6.0-SNAPSHOT and call the library experimental, with APIs that may change.
- JLine 3 is documented as the reliable default on all platforms. Windows support per backend isn't stated.

The server already has the seam an in-process UI needs: each method is a `MethodHandler<P, R>` keyed by its `RpcMethod<P, R>`, bound into a set in `HandlerModule`. `Dispatcher` only adds the JSON around it.

What has to carry over:

- read-only (hard rule 1; the converter of ADR 0134 writes only a copy), and Lucene 9 and 10 indexes (rule 5);
- long work as jobs, cancelled cooperatively and never by `Thread.interrupt`, which breaks `NIOFSDirectory` (rule 7, ADR 0005);
- `CurrentIndex` touched by one thread only, the request loop (ADR 0005, Consequences);
- the extension jars and the context class loader (ADR 0016, ADR 0018, ADR 0024);
- the CLI contract in `AGENTS.md`.

## Decision

1. **The TUI moves to Java, on TamboUI 0.5.0 with the JLine 3 backend.** The version is pinned, and an upgrade is a change of its own. *Amended: the pin is 0.7.0, on the legacy keyboard protocol (ADR 0131).* Panama stays a later option, if the spike gives a reason, such as startup time. *Changed by the spike: the Panama backend, with JLine 3 as the fallback. Both are in the jar, and `tamboui.backend` defaults to `panama,jline3`, which TamboUI tries in order. An explicit `-Dtamboui.backend` or `TAMBOUI_BACKEND` still wins. Panama is about 70 ms faster to the first frame on Windows and passed every check on both platforms.*
2. **One JVM, no transport.** The UI calls the handlers in-process, through `call(RpcMethod<P, R>, P)` over the Dagger-built `Set<MethodHandler<?, ?>>`. The `leia-protocol` records are its model. There is no JSON, no envelope, no request ids and no fixtures.
   - An expected failure is still an `RpcException` with its `ErrorCode`, and the UI shows it as the Rust TUI shows an error response now.
   - Any other `RuntimeException` becomes an `INTERNAL_ERROR` and is logged, as `Dispatcher.invoke` does.
3. **One backend thread.** Every call runs in order on a single executor thread, which takes the place of the request loop:
   - `CurrentIndex` keeps its one thread.
   - The UI thread never waits for Lucene: `call` returns a future, and the UI draws the result when it completes.
   - That thread's context class loader is set as `LeiaServer.main` sets it now, and `addJars` sets it again there.
4. **Jobs stay as in ADR 0005.** `start<Op>`, `get<Op>` and `cancelJob` are unchanged. The UI polls `get<Op>` on a timer, as the Rust TUI polls every 100 ms. Cancellation stays cooperative, through `ScanProgress` and `QueryTimeout`. This replaces ADR 0005's decision 2 (the stdin loop and the synchronous client), not its job model.
5. **Modules:**
   - **`leia-tui`, new**, an application: the UI, the CLI and the main class. It depends on `leia-server` and `leia-protocol`, and builds the fat jar `leia.jar`.
   - **`leia-server` becomes a library**, with `api` on `leia-protocol` and `implementation` on `leia-core`, and a public class for `call`. So the UI can't compile against core or Lucene, and the build enforces hard rule 6.
   - **Nothing is renamed.** `leia-server`, `RpcMethod`, `RpcException` and `Methods` keep their names, although they are now an in-process API.

   *Amended: `RpcException` is in `leia-protocol`, beside the interface `Backend` that `LeiaBackend` implements; the frontends depend on `leia-client` alone, and only `leia-app` on `leia-server` (ADR 0136).*
6. **The protocol records are the API between the UI and the backend.** A field is optional exactly when it is `Optional*`, as before. The wire conventions of ADR 0003 have nothing left to serve once the Rust crate is gone, so these go with the old path:
   - `protocol/fixtures/` and the tests that replay them;
   - `Request`, `Response`, `JsonRpcVersion`, `ProtocolJson`, `ProtocolAnnotationIntrospector` and the Jackson annotations in `leia-protocol`;
   - `protocol/error-codes.json`, and Jackson itself if nothing else needs it. *Amended with the documents screen: the value viewer checks JSON with Jackson, and the document export writes JSON with it (ADR 0030), so Jackson stays, as a dependency of `leia-tui`.*

   One rule replaces hard rules 2–4: **the UI reaches an index only through `call` and the protocol records.**
7. **Logs go to a file**, since the terminal belongs to the UI:
   - `$XDG_STATE_HOME/leia/leia.log`, or `~/.local/state/leia/leia.log` without `XDG_STATE_HOME`, on Linux; `%LOCALAPPDATA%\leia\leia.log` on Windows. That is the folder of ADR 0020's history.
   - The file is overwritten on each start. The level comes from `-Dleia.log.level`, as now (`ServerLogging`). If the file can't be written, the logs are dropped.
   - Until the UI takes the terminal, messages go to stderr: a bad argument, jars that fail to load, `--version`. An error exits with a non-zero code.
   - While the UI runs, `System.out` and `System.err` go into the log, so a stray print can't break the screen. The terminal takes its streams before that.
   - *Amended by ADR 0087: `L` shows the last records in a window, whose level filter also sets the level logged at.*
8. **The launch.**
   - Two scripts, `leia` (sh) and `leia.cmd`, find the JVM as `tui/src/java.rs` does now: `-j/--java` (a `java` executable, or a JDK/JRE directory), then `$JAVA_HOME/bin/java`, then `java` on `PATH`. They run `leia.jar` from the script's own folder, symlinks resolved, and pass the other arguments on. *Settled with the scripts:*
     - *The environment variable `LEIA_OPTS` holds options for the JVM, such as `-Dleia.log.level=FINE`. It is split at spaces, without globbing, and goes before `-jar`.*
     - *The values of `--jar` and `--directory`, and everything after `--`, are passed on even if they look like `-j`.*
     - *A wrong command line exits with 2, as in `leia.jar`. A JVM or `leia.jar` the script can't find exits with 1. Otherwise the script passes on Java's exit status.*
     - *`leia.cmd` doesn't resolve symlinks. It runs the `leia.jar` in its own folder (`%~dp0`). On Windows, people put the folder on `PATH`.*
     - *The scripts are in `leia-tui/src/scripts/`, and `./gradlew :leia-tui:leiaFolder` puts them next to `leia.jar` in `leia-tui/build/leia/`.*
   - The Java side parses the rest of the CLI contract, unchanged: `--jar`, `--no-default-jars`, `--directory`, `--no-reader`, `INDEX_PATH` and `--version`.
   - **The Java version is checked by an entry class compiled for an old `--release`.** It compares `Runtime.version()` with 25 and says what is needed, instead of an `UnsupportedClassVersionError`, before it loads the rest. The spike checks that this works.
9. **Distribution, amending ADR 0004.** Still Linux and Windows on x86_64, unpacked folders and no bundled Java. Each folder holds `leia.jar`, `leia` and `leia.cmd`, and the jar is the same in both. `build-dist.sh` needs no cargo, cargo-zigbuild or zig. macOS would work through the sh script, but stays untested and unsupported.
10. **The way there.**
    - The Rust TUI and the JSON-RPC path keep working, under their rules, until the port reaches parity: `docs/demo-index.md` and what the real-server tests check now. Then they are removed in one step.
    - No new features until then (the freeze in `docs/tasklist.md`).
    - A spike decides go or no-go, and so this ADR's status. It checks:
      - the keys leia binds (Ctrl+D/N, AltGr characters, F-keys);
      - wide characters, resizing, and a table of 10,000 rows;
      - the OSC 52 clipboard;
      - startup time;
      - Windows Terminal;
      - the version-check entry class.
    - *Settled with the app shell:*
      - *`App` (`leia-tui`, package `…tui.app`) keeps the shape of `app.rs`: a key returns an `Action`, and the outcome comes back through `App`'s methods. `Session` makes the calls on `LeiaBackend` and dispatches each outcome to the UI thread as a `Reply` event, so `App` is only touched there.*
      - *The Rust TUI blocked on its calls, so no key came in between. While an open, reopen or close runs, `App` is busy and takes no key but Ctrl+C.*
      - *A screen that isn't ported yet shows a placeholder under its tab. The overview's lists the basics of the open index.*
      - *The Rust tests are ported as unit tests that render through `Frame.forTesting`. Pilot tests run whole flows against a real `LeiaBackend`. `Pilot.press` only dispatches the key and sleeps 50 ms, so they wait on a barrier event instead.*
      - *The about screen shows leia's own lines and Java's. The backend's line is gone, since they are one build.*
    - *Settled with the overview:*
      - *Each screen is a package of its own (`…tui.overview`, …). What several screens share is in `…tui.widgets` (`Logo`, `Panels`) and `…tui.text` (`TextFormat`, from `text.rs`).*
      - *`Session` polls `app.polls()` on each `TickEvent` (100 ms), with at most one call per job in flight. The Rust TUI's first polls at 10 ms come back with the search screen.*
      - *A reply can come after the user moved on, which the blocking Rust loop never saw. So each term scan has an id, and a reply for another scan is ignored. Esc forgets the scans at once, and a job whose scan was cancelled before its id came back is cancelled when it comes.*
      - *TamboUI 0.5.0's `Table` ignores the alignment of a cell's text, so right-aligned cells are padded to their column's width.*
    - *Settled with the commits screen:*
      - *A screen that fetches without a job remembers the fetches under way and doesn't ask for one again until it is answered, so moving back and forth sends each fetch once. Its replies need no id: `LeiaBackend` answers one call after the other, so they come in order, and a screen is only made anew by an open, reopen or close, which come after every earlier call.*
      - *TamboUI's `Paragraph` scrolls no further than to show the last line at the bottom; ratatui scrolled on until it was at the top. A scrolled panel stops where TamboUI does, so the next key after End moves at once.*
    - *Settled with the terms screen:*
      - *A screen whose fetches follow a selection or a typed text also drops a reply that no longer fits what it shows: a first page that isn't the last one asked for (seek, browse), postings of a term that isn't selected any more, and a next page of a list that was replaced. The fetch for what the screen shows now has always been asked for, and the replies come in order, so its reply comes last.*
      - *A ported screen keeps the requests that lead to a screen not yet ported, such as Enter on a posting (documents) and `e` (export), with their tests. `App` drops them, and the footer leaves out their keys, until that screen is ported.*
    - *Settled with the documents screen:*
      - *A document can come after another one was asked for, and would use up the field to select and the value to view that belong to the later one. So the screen remembers the document it asked for last, and drops a reply for any other. Term vectors, positions and whole stored values are checked against the shown document, hit or viewed value.*
      - *Copying (OSC 52) writes through the terminal backend's `writeRaw` on the UI thread, between two frames.*
      - *Java prints a float in its shortest form but with at least two digits in exponent form; the number formats print as Rust's `{:?}` does, with one digit where it reads back the same.*
      - *The rebuild of a field (ADR 0029) belongs to its document and field, and asking for another document stops it at once. A job that starts for a rebuild no longer wanted is cancelled, and progress of any job but the running one is dropped. Each filter (ADR 0031) has a serial, new for one built again after a reopen, that its start, polls and steps carry: a reply for a filter that was replaced or cleared is dropped, and its job is cancelled. Locating a loaded document in the filter comes back in one reply with the document.*
      - *`App.startFilter` is the entry point that the search screen will call; until then, the filter is reached only by the tests. After a reopen, `Session` starts the filter's rebuild after `App.reopened`, as `main.rs` did.*
      - *A handler can end one call and start the next (a filter step that shows a document), so the Pilot tests' barrier notes whether a call runs on the UI thread, not on the test thread.*
      - *Each document export (ADR 0030) has an id, which its fetch, its rebuild job, its polls and its write carry. A reply for an export that Esc, a close, an open or a reopen forgot is dropped, and a job that starts for one is cancelled. The fetch is a chain of calls (`getDocument`, then each cut stored value and each term vector) that ends in one reply. The UI writes the file on the UI thread, as the Rust TUI did in its loop. The JSON is written by a mapper of the export's own, not `ProtocolJson`, and the golden file moved to `leia-tui/src/test/resources/document-export.json`.*
    - *Settled with the analysis screen:*
      - *Its calls, `getAnalysisComponents` and `analyze`, are not jobs. The backend answers them in order, so the reply to the last analysis asked for comes last, and the screen needs no ids. An analyzer that the builder applied becomes the current one only once its analysis comes back, as in the Rust TUI.*
      - *The screen lives on `App` for the whole session, as in the Rust TUI, so its analyzer and text are kept when an index is opened or closed. Fetching the components again after `X` adds jars came back with the jars popup.*
      - *The popups of the analysis and search screens share `…tui.widgets.Form`, the port of `form.rs`.*
    - *Settled with the search screen:*
      - *Each search (each page of hits), explanation and regex scan has an id, which its start, its polls and its replies carry. A reply for one that was replaced or stopped is dropped, and a job that starts for one is cancelled.*
      - *Esc stops at once: the screen marks its search, explanation and scan as stopped, and cancels the jobs that have started. A job that starts later is cancelled when it starts. So Esc doesn't quit while a search runs whose job hasn't started yet. The Rust TUI reported a cancel back with `search_cancelled`; nothing reports back here.*
      - *The first polls at 10 ms: when the jobs that `App.polls()` lists change, `Session` sends up to 10 first-poll events 10 ms apart from a daemon timer thread. A regex scan's next page of hits doesn't count as a change. The 100 ms tick goes on, and at most one call per job is in flight, as before.*
      - *The settings popups (parser options, More-Like-This, similarity and sort, hit fields) each edit a copy of their settings, and the screen takes it only when it changed, which searches again.*
    - *Settled with the tools screen (check and terms export):*
      - *Each check has an id, as each search does. Esc stops it at once, with no `check_cancelled` reply, and a job that starts for a stopped check is cancelled. A reopen stops it, and an open or close makes the screen anew.*
      - *The terms export is one more kind of the running export, with its own id. Its prompt stays busy until the job has started, so Esc there waits for the start, as in the Rust TUI.*
      - *A check's next output lines don't count as a change of the polled jobs, as a regex scan's next hits don't.*
      - *TamboUI's `Paragraph` doesn't scroll sideways, so the check screen cuts the output lines at the column itself.*
    - *Settled with the jars popup (`X`, ADR 0024):*
      - *Its calls, `getJars` and `addJars`, are not jobs, and need no ids: the backend answers in order, and a reply for a closed popup is dropped. While jars are being added the popup takes no key, as the export prompt does while its job starts; the Rust TUI blocked then. So a list that lands on a popup opened again after Esc is the same list, since nothing could be added in between.*
      - *Jars that were loaded fetch the analysis components again if the analysis screen has fetched them, counted as one more analysis call.*
      - *Loading a jar changes Lucene's global lists, so the Pilot test that adds one is tagged `jars` and runs in leia-tui's own `jarsTest`, as leia-core's do. It gets leia-core's test codec jar and `custom-codec` index through two consumable configurations.*
      - *The missing-codec hint says "add a jar that has it with X, or start leia with --jar" again.*
    - *Settled with the hand checks (each screen driven side by side with the Rust TUI in tmux):*
      - *TamboUI's word wrap breaks a column early, before a word that ends in the last column, and after a `-` or `/` inside a long word, so the counts that the scrolled panels took from `TextFormat.wrap` were short and their last lines out of reach. Every wrapped paragraph now gets its lines wrapped by `Panels.wrap` (`TextFormat.wrapRanges`, ratatui's breaks, span styles kept) and is drawn without TamboUI's wrap; a panel scrolls by the length of that list.*
      - *TamboUI's `Paragraph` ignores a `Line`'s alignment, so the notice on the tab line is right-aligned by the paragraph.*
      - *The open, export and jars popups are placed as ratatui's `Rect::centered` placed them, with an odd row or column to spare before them (`Panels.centered`). The other popups took the floor in the Rust TUI too.*
      - *←/→ pressed while a document is fetched go on from the document asked for last; through a filter, they wait until the step under way has shown its document, then step on from it. The blocking Rust loop never had a key in between.*
      - *The document export writes `\u001e` with lowercase hex, as serde did, so its files are byte for byte the Rust TUI's.*
      - *A number is never cut. When the segments table on the commits screen is too wide for its panel, it leaves out whole columns from the right, as the overview's field table does (`Panels.shownColumns`). At 100 columns the Rust TUI cut `508.2 KiB` to `8.2 KiB`, and TamboUI cut it to `508.2`. CFS, codec and Lucene version go first, and the details still show them. The Size column is as wide as its widest value. The Gen column of the commits table is as wide as its widest generation; both UIs capped it at 3.*
    - *Settled with the parity check (`docs/demo-index.md` and the real-server tests of `tui/tests/`):*
      - *Of the 35 real-server tests, 21 were covered by Java tests already. Two are only about the transport (the handshake and a call after shutdown), and `version_without_a_server_still_prints_leia` has no server jar left to miss; `LaunchScriptTest` checks a missing `leia.jar`. They go with the old path.*
      - *What the others checked that no Java test did now runs through `LeiaBackend`, as the UI calls it, on the indexes and jars that leia-core's build writes, which leia-server gets through consumable configurations as leia-tui does. `Lucene9BackendTest` reads the Lucene 9 index at that boundary (hard rule 5), and `JarsBackendTest` (tag `jars`, in leia-server's `jarsTest`) loads the codec jar for `custom-codec` and `custom-formats`, and checks a jar without its dependencies and a loaded jar that is gone. That last one is one flow, since a jar that is gone stops every later load in the JVM.*
      - *`DemoIndexTest` checks the numbers that `docs/demo-index.md` quotes, so the document stays true. What only the screens show was walked in TamboUI in tmux; it differed from the Rust TUI nowhere. Two sentences of the document were wrong in both UIs and are fixed: the regex filter's reopen ends on `1 of 486`, and its 499 matches are those of the copy without `segments_4`.*
    - *Settled with the removal of the old path (2026-10-11):*
      - *`tui/`, `protocol/`, the transport, the envelope and `leia-server.jar` went in one step. leia-server is a library only; `BuildInfo` and its generated properties stay, for `version`.*
      - *The one rule of decision 6 is hard rule 2 of `AGENTS.md`. Rules 3 (explicit records per method) and 4 (the terminal belongs to the UI) carry on what is left of the old rules 3 and 2, so rules 5–7, which code and ADRs cite by number, keep their numbers.*
      - *`ErrorCode` keeps its numbers, which the UI shows after the name, but loses `PARSE_ERROR`, `INVALID_REQUEST` and `METHOD_NOT_FOUND`, which only the transport sent. The handler tests that read an error fixture's code name the `ErrorCode` instead.*
      - *The comments in leia-tui that compare with the Rust TUI stay: they say why the UI behaves as it does.*

## Alternatives considered

- **Keep Rust and ratatui.** It works. But the DTOs stay written twice, with the fixture machinery, two toolchains and the Windows cross-build. Rejected.
- **TamboUI over the JSON-RPC child process.** Nothing in the backend changes, but it keeps two JVMs and all the serialization when both sides are Java. Rejected.
- **Another Java library: Lanterna, or JLine alone.** Lanterna's widget model is far from ratatui's, so the port would be a rewrite. JLine alone means writing the widgets. TamboUI's model maps onto the current screens one by one. Rejected.
- **The Panama backend.** No extra dependency, but less proven, and its Windows support isn't documented. Deferred until the spike has numbers. *Chosen after the spike, with JLine as the fallback (decision 1).*
- **The UI and `leia-server` in one module.** One module less, but nothing would stop the UI from importing core or Lucene. Rejected.
- **A jlink-bundled runtime, now that everything is Java.** ADR 0004's reasons still hold. Rejected.
- **The scripts check the version from `java -version`.** Its output differs between vendors, and the check would be written twice, in sh and in cmd. Rejected for the entry class.

## Consequences

- **One language and one build.** Gradle only. The tests against the real server become ordinary JUnit and Pilot tests. A new method is a record pair, a handler and its UI, with no mirror and no fixture.
- **The backend thread could later run calls side by side**, for example two screens loading at once. Not used for now.
- **Risks:**
  - TamboUI is experimental and young, so an upgrade may break the UI; the pin contains this.
  - How it behaves in Windows terminals was unknown until the spike. It passed in Windows Terminal, with PowerShell and cmd. Older consoles (conhost) were not tried.
- **On acceptance:**
  - ADR 0001 and ADR 0003 get "Superseded by ADR 0034".
  - ADR 0004 gets "Amended by ADR 0034" for the folders and the launch.
  - ADR 0005 gets a note on its decision 2.
  - `AGENTS.md` changes with the removal of the old path: the architecture, hard rules 2–4, the tech stack, the commands and the CLI contract.
- **Lost:** talking to the server by piping a fixture into it. A JUnit test, or the log at `FINE`, takes its place.

## Spike results

The spike is the `leia-tui` module: the build, the fat jar `leia.jar`, the version-check entry class, and a four-tab app in the package `…tui.spike` that the port of the app shell deletes. The Windows half is `docs/spike-tamboui-windows.md`.

### Linux (2026-10-09, WSL2, tmux and `script`, Temurin 25.0.4)

Both backends pass every check:

- **Keys:** the keys leia binds arrive once each, with the right modifiers:
  - Ctrl+D/N/U/K/W/A/E/Y and Alt+B;
  - Esc, Tab, Shift+Tab (a `TAB` with shift, since TamboUI has no `BACK_TAB`), Enter, Backspace and Delete;
  - the arrows, PgUp/PgDn and Home/End;
  - F1/F5/F12, and `ü @ \ { € 漢 字 🔍` as typed characters.

  Both backends read the same VT byte stream through TamboUI's `EventParser`, so there are no press/release pairs as with crossterm on Windows.
  - Esc waits 50 ms for a following byte. Esc and a control key within those 50 ms become one `UNKNOWN` event; a printable key becomes Alt+key. This is the usual VT ambiguity and is not blocking.
  - Ctrl+H and Backspace are the same byte, as are Ctrl+I and Tab, and Ctrl+M and Enter. leia binds none of them.
- **Wide characters:** CJK, Hangul, simple emoji and combining accents keep the columns aligned, in a paragraph and in table cells. ZWJ emoji and flags count as one cluster of width 2. That is right for Windows Terminal, but tmux draws them as separate glyphs. ratatui's `unicode-width` counts them the same way, so nothing changes.
- **Resize:** follows, and redraws.
- **10,000-row table:** 0.5–2.5 ms per frame at any position, End included. `Table` walks the rows before the offset on every frame, as ratatui does, and that is cheap at this size.
- **OSC 52:** `Backend.writeRaw` gets `grüße 漢字 🔍` into tmux's clipboard (with `set-clipboard on`), on both backends.
- **Threads (§3, §4):**
  - A call on a single backend thread comes back through `TuiRunner.dispatch` with an event of its own, and the UI redraws for it. `runLater` alone doesn't redraw.
  - A 100 ms `tickRate` gives the job poll.
- **Logs (§7):** with `System.out`/`System.err` redirected once the terminal is up, stray prints land in the log and never on the screen. Both backends keep their own streams.
- **Version check (§8):**
  - The entry class compiles with `--release 8` on JDK 25. It needs `-Xlint:-options` against the "obsolete" warning.
  - It reads `java.specification.version`, because `Runtime.version()` is Java 9+.
  - Java 21 gets "leia needs Java 25 or newer; this is Java 21.0.12.1 (…)" and exit code 1.
- **Startup**, as the median of 10 runs at 120×40, until the first frame is drawn and flushed:

  | | from the launcher | process, end to end |
  |---|---|---|
  | JLine 3 | 208 ms (terminal ready at 110 ms) | 250 ms |
  | Panama | 216 ms (terminal ready at 125 ms) | 285 ms |
  | today: `leia-server.jar` up to its `version` response | – | 285 ms |

  The in-process backend will add the server's Dagger graph and its classes to this. Those load at startup today too, in the child process.
- **Pilot:** `TuiTestRunner`/`TuiPilot` from the `tamboui-tui` test fixtures (plus `TestBackend` from the `tamboui-core` ones) drive the app under JUnit 6. They press keys, including Ctrl+Alt, wait, and read `TestBackend.rawOutput()` for the OSC 52 bytes.
- **Packaging:** Shadow needs `DuplicatesStrategy.INCLUDE` to merge the two backends' `BackendProvider` services, as `leia-server` needs it for the codecs. Without it, only the first backend is found.
- **Pitfall in measuring:** `ProcessHandle.info().startInstant()` is off by hundreds of milliseconds on WSL, so the spike times from the launcher. Under `script`, the pty must have a size (`stty cols … rows …`), or Panama fails with "Failed to get terminal size". JLine then saw one Ctrl+Space (NUL) at startup, under `script` only.

### Windows (2026-10-09, Windows 11, Windows Terminal, Temurin 25.0.3)

The checklist `docs/spike-tamboui-windows.md` was run four times: PowerShell and cmd, each with both backends. JLine picked its native console terminal (`windows-vtp`, `NativeWinSysTerminal`), not a dumb one. Every run passed:

- **Keys:** each key of the list arrives once, with the right modifiers; there are no press/release pairs. F1/F5/F12 arrive too (not pressed in the PowerShell/JLine run).
  - AltGr on a German layout gives plain characters with no modifiers: `@ \ { [ ] } ~ | €`. So do `äöüß`, and pasted CJK, Hangul and emoji.
  - An emoji with a skin tone comes as two characters (`🙏`, `🏻`).
- **Wide text, resize and maximise, OSC 52 into Notepad, `p` with nothing on the screen, a clean terminal after Ctrl+C:** all right, checked by eye.
- **10,000-row table:** 2.4–10 ms per frame after scrolling to the end, as measured at the end of each run. The max, 159–175 ms, is the first visit, which builds the rows.
- **Startup,** from the launcher, 5 runs each in PowerShell:

  | | terminal ready | first frame |
  |---|---|---|
  | JLine 3 | 116–135 ms | 218–242 ms |
  | Panama | 73–78 ms | 159–165 ms |

### Outcome

**Go.** Nothing blocks on either platform, so the status is Accepted. The backend is Panama, with JLine as the fallback (decision 1): Panama is faster on Windows, needs no extra library, and was as correct as JLine everywhere.

The fallback covers only a backend that fails to create its terminal. A terminal that reports no size (a pty with 0×0, as under `script` without `stty`) makes Panama fail later, on the first size query, with "Failed to get terminal size". That doesn't happen in real terminals and is left as it is.
