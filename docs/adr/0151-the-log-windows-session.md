# ADR 0151 — The log window's session: new records found on the client's timer

- **Status:** Accepted
- **Date:** 2026-12-03
- **Amends:** ADR 0087 (§1: the log reaches a frontend through protocol methods after all; §4: the level chosen last is the client's; §5: the window draws a view, which the session refreshes, not the app's tick), ADR 0140 (§2: a window's session that needs no index and outlives each, on a timer of its own)

## Context

The screens are screen sessions (ADR 0140 to ADR 0146). So are the windows of `W` and `D` (ADR 0147, ADR 0148), the export prompts (ADR 0149) and the open prompt (ADR 0150). The log window of `L` (ADR 0087) is the last. Its model, `LogModel` (ADR 0136), was in the client, over the `LogBuffer` that `LeiaLog` puts on the root logger. The rest was the TUI's:
- the `LogBuffer` itself, which `Tui.run` handed to the app;
- the level shown, which the app kept for the next window;
- the refresh: on each tick of the UI's clock, the window compared the buffer's serial with the one it drew last, and drew again if records came.

ADR 0087 §1 rejected a protocol method, since the TUI and the backend share a JVM and a root logger. A frontend over `--rpc` runs in another process, though, and has no other way to read the log of the leia it talks to. With `-Dleia.log.level=FINE`, the log is where every call and its result shows.

Records come from any thread, at any rate: a search at FINE logs a few per call, a failing runtime a burst of SEVERE with traces. A notification per record could flood a frontend.

## Decision

1. **The session.** `LogSession` in `…client.log` holds a `LogModel` over the client's `LogBuffer`, which `AppBackend.Services` carries (`withLog`): `Tui.run` and `--rpc` hand it the buffer of `LeiaLog.toFile`, and a client without one gets a detached buffer that nothing logs to. Its view is `LogView` in `…protocol.app.log`, which `LogViews` makes. It has five methods: `startLogWindow`, `getLogWindow`, `setLogLevel`, `scrollLog` and `copyLog`.
2. **It needs no index and outlives each,** as the runtimes window's does (ADR 0148 §2). An open, a reopen or a close changes nothing in it; it ends only with `closeSession` or the client's close.
3. **New records are found on the client's timer, never on each record.** Every `REFRESH`, 100 ms, the session compares the buffer's serial and the level logged at with those its view was made with. Only if either changed does it make the view again, and a view that changed raises the version and notifies `sessionChanged`, coalesced as ever (ADR 0140 §5): a burst of records is one notification, and a frontend that hasn't fetched gets no more. A record below the level shown changes no view. The buffer stays as it was: it takes records from any thread, and the session reads it on the client's thread alone.
4. **What the view carries.**
   - `level`, the level shown, and `logged`, the level logged at now, each as a `LogLevel` (`SEVERE` … `FINEST`); a level between two steps shows as the more verbose one;
   - `dropped`, how many of the oldest records the buffer let go of;
   - the lines as a window around an anchor, as the check's output (ADR 0146 §6): `lineCount`, `widest`, `follow`, `anchor`, `offset` and the lines from `max(0, anchor − window)` to `min(lineCount, anchor + window + 1)`, each with its text as the TUI showed it and the level of its record. `window` comes with the start, from 1 to 1000, by default 100. `scrollLog(top, follow)` moves it.
5. **The level is absolute and the client's.** `setLogLevel` sets the level shown, which also sets the level logged at, as ADR 0087 §4 says. `Sessions` keeps the level chosen last for the next window, as it keeps the `Directory` (ADR 0150); the first window starts from the level logged at. A frontend steps through the levels itself and sends the one chosen.
6. **The copy is a one-shot value in the view** (ADR 0149 §4): `copyLog` answers the view with `copy`, the records shown as `leia.log` has them and their count, and no view after has it. With no record shown, the copy is empty with a count of 0.
7. **The log window's calls aren't logged.** `AppBackend` logs each client method with its result at FINE, and `RpcServer` each request and each line it writes. A view of the log, logged, is a record in the log, which the next view holds, and whose log holds it again: at FINE, each fetch doubled the text, and a few dozen fetches filled the heap. `AppMethods.UNLOGGED` lists the five methods, and neither logs their calls or answers. A `sessionChanged` of the log window is still logged by `RpcServer`, before it is written, so the fetch it prompts finds the record already there, and the view changes no more.

## Alternatives considered

- **A notification per record, or the records themselves in a notification.** Rejected: a burst at FINE would flood the frontend, and `sessionChanged` carries no content by design (ADR 0140 §5).
- **A listener on the buffer that schedules a look when a record comes.** It would look less often when idle, but the buffer would call into the client's thread from any thread that logs, the backend's among them. A look every 100 ms costs two reads of a counter. Rejected.
- **Every line in each view.** Rejected for the reason of ADR 0146: 10,000 records with traces, sent again with each fetch while records arrive.
- **Keeping the log window in the TUI,** since it shares a JVM with the client. Rejected: a frontend over `--rpc` would have no log, and the TUI would keep a model of its own.

## Consequences

- A frontend over `--rpc` can show the log of the leia it talks to, and set the level logged at, with no model of its own.
- With `-Dleia.log.level=FINE`, the log shows every call and its result but those of the log window. A frontend that needs to see them can't, which costs nothing: they only read the log.
- The golden copy of the schema grows by five methods and their records.
- The TUI's `LogWindow` draws a `LogView`, keeping the scroll, the column and the message of the copy; its keys become the session's operations, held while one waits, as the other windows' are. `App` loses the `LogBuffer` and the level, and the tick no longer looks at the log; `withLog` becomes `withLogFile`, for the about screen. `ScreensOnlyTest` refuses `LogModel`, `LogBuffer` and `LogSession` in `leia-tui`.
- `LogModel.step` goes, since the frontend steps the level; `setFilter` sets it.
- Every screen and window of the TUI is a session now. The task list's Stage 3.5 is done.
