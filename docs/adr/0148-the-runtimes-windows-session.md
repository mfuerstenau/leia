# ADR 0148 — The runtimes window's session

- **Status:** Accepted
- **Date:** 2026-12-02
- **Amends:** ADR 0140 (§2: a session that needs no index and outlives each, started when its window opens), ADR 0147 (§2: a window's session; this one needs no index), ADR 0080 (§ the window holds the install: the client's session does, and the client's close waits for it)
- **Amended by:** ADR 0150 (§2: the open window's session needs no index either, and survives its own open)

## Context

The screens are screen sessions (ADR 0140 to ADR 0146), and so is the convert window (ADR 0147). The runtimes window, `D` on the start screen (ADR 0080, ADR 0081, ADR 0124, ADR 0133), is the next. Its model, `RuntimesModel`, holds:
- the plan: the runtimes to offer for download, those present that are only shown, and the unused files of `runtimes/`;
- what is checked;
- the install as an `InstallJob`, which runs on a thread of its own, and the question it asks after a failed download;
- what the load of the new runtimes said.

Until now the TUI's `RuntimeWindow` held the model. The TUI's `Session` planned through `RuntimeService`, started the job and set the mirror. `App` fed the replies back, looked for the retry question on each tick, and on quit `Session.awaitInstall` cancelled the install and waited for it.

Over `--rpc` there were only the stateless `planRuntimes`, `startInstall`, `getInstall`, `answerInstall` and `useMirror` (ADR 0137). `planRuntimes` hashes the jars of `runtimes/` on the client's thread, so every other client method waits behind it.

## Decision

1. **The session.** `RuntimesSession` in `…client.runtimes` holds a `RuntimesModel`.
   - It reads the runtimes' states from the server (`getRuntimes`).
   - It plans them with `RuntimeService.plan`, on that service's thread `leia-runtime-plan`, never on the client's. The plan's completion comes back on the client's thread.
   - It starts the install on the job's own thread, and polls the job's local snapshot at `PollCadence`'s pace. A question in the snapshot is the `RETRY` state.
   - Once a runtime is installed, it has the server load the new runtimes (`loadRuntimes`), also after the window closed. That call doesn't pass through `AppBackend.call`, so the session tells the client itself that the extensions changed, and the analysis screens fetch their components again (ADR 0144 §8).

   Its view is `RuntimesView` in `…protocol.app.runtimes`, which `RuntimesViews` makes. It has eight methods:
   - `startRuntimesWindow` and `getRuntimesWindow`;
   - an operation per thing the window does: `toggleRuntimesRow`, `checkRuntimesSection`, `useRuntimesMirror`, `installRuntimes`, `answerRuntimesRetry` and `cancelRuntimesInstall`.

   None clashes with the stateless methods, which stay as they are, `planRuntimes` on the client's thread included. A frontend that wants the window uses the session.
2. **It needs no index, and outlives each** (amends ADR 0140 §2 and ADR 0147 §2). The session starts when the window opens, and `Sessions` keeps it across an open, a reopen and a close, as it keeps the analysis screen's (ADR 0144). The frontend closes it with `closeSession` when the window closes. That cancels a running install, which removes its unfinished files.
   - Without a runtimes folder, that is, when leia doesn't run from `leia.jar`, `startRuntimesWindow` is `CANNOT_INSTALL`.
   - One install runs at a time, across windows: `installRuntimes` while another session's install runs is `CANNOT_INSTALL`. `RuntimeInstall` itself has no lock.
   - The client's close cancels the install that runs and waits for it to end (amends ADR 0080). The TUI's quit no longer waits itself, and `--rpc` gets the same at the end of stdin: no `.part` file is left behind.
3. **The cursor is the frontend's.** As on the check screen (ADR 0146 §5), the rows go whole, and the operations name a row by its position:
   - `toggleRuntimesRow(row)` checks or unchecks one. On a present runtime it sets the hint "… there is nothing to download for it" instead.
   - `checkRuntimesSection(row, checked)` checks or unchecks every row of the section `row` is in: the runtimes offered, or the unused files.

   A row out of the list is `INVALID_PARAMS`.
4. **The mirror.**
   - `useRuntimesMirror(uri)` makes a mirror the first one, now and next time (ADR 0124). A URL that can't be a mirror is `INVALID_PARAMS`, with what is wrong with it. The TUI checks a typed URL with the same `Mirrors.check` before it sends it, so its line says what is wrong without a call.
   - `answerRuntimesRetry(answer, mirror)` answers the question of a failed download: `RETRY` from `mirror`, which also becomes the first one, as the TUI's window did; `SKIP`; or `ABORT`, which cancels the runtimes not begun yet. A retry without a mirror is `INVALID_PARAMS`.
5. **What the view carries.**
   - The window's state as an enum: `PLANNING`, `PLAN_FAILED`, `CHOOSE`, `INSTALLING`, `RETRY`, `LOADING`, `DONE`.
   - The folder, where the downloads come from, the mirrors in order, and the mirrors left out and why.
   - The rows whole, each a `RuntimesRow` with its kind (`OFFERED`, `PRESENT`, `UNUSED`), whether it is checked, and the details its kind has: the jars to download with their URLs against the first mirror now, the local copies, the kept jars, leia's own jars, a present runtime's state and its listed jars, an unused file or folder.
   - The totals checked and to remove, and a hint.
   - The install's progress, as `InstallRuntimeProgress` of the stateless methods.
   - The question, with each mirror and why it failed for this jar, and `firstUntried`, the row a picker starts on.
   - The outcome as `InstallOutcome`, its summary lines, the load's lines, each with a tone, and the runtimes' states after the load, so that a frontend updates what it shows of them without another call.

   The details are records, not lines with styles: the TUI words them as before, and another frontend may word them otherwise.
6. **Out of state.** An operation in a state that doesn't take it changes nothing (ADR 0147 §5): a toggle, a section, a mirror or an install outside `CHOOSE`, an answer without a question, a cancel outside the install.
7. **What stays the frontend's.** The cursor, the details' scroll, the spinner, the mirror picker with its cursor and the typed URL. The hint goes with the next key that isn't an operation; an operation's answer brings the hint it sets.

## Alternatives considered

- **Each detail as a styled line,** as the TUI drew them. One wording for every frontend, but a wording the schema fixes. Rejected: the records are what a frontend needs to lay them out its own way.
- **`planRuntimes` and `startInstall` off the client's thread too.** It would change methods that frontends use now. Rejected for now: the session is the way for a window, and the stateless methods stay as they were.
- **A session that ends with the index,** as the convert window's does. Rejected: the runtimes don't depend on the index, and an install shouldn't stop because one was opened.

## Consequences

- A frontend over `--rpc` gets the runtimes window without a model of its own, and the client's thread no longer waits for the jars' hashes when the window plans.
- The golden copy of the schema grows by eight methods and their records.
- The TUI's window of `D` draws a `RuntimesView`. Its plan, install, mirror and load in `App` and `Session` are gone (`Action.PlanRuntimes`, `InstallRuntimes`, `UseMirror`, `LoadRuntimes`, `Session.awaitInstall`). Its keys wait for each operation's answer, Esc included. `Action.CloseSession` closes its session.
- `ScreensOnlyTest` keeps `RuntimesModel`, `InstallJob`, `RuntimeInstall` and `RuntimeService` out of the TUI, but for `Tui.run`, which builds the service.
- `RuntimeDownload`, the CLI's `--download-runtimes`, keeps installing without a session: it has no frontend.
