# ADR 0150 — The open window's session

- **Status:** Accepted
- **Date:** 2026-12-03
- **Amends:** ADR 0148 (§2: a window's session that needs no index and survives its own open), ADR 0140 (§6: a frontend starts the screens' sessions of what a window opened), ADR 0137 (§5: the TUI no longer calls `History` itself), ADR 0020 (the history and the `Directory` chosen last are the client's), ADR 0021 (the offer to open without a reader is the view's), ADR 0024 (the failed path that the next prompt starts from is the client's)

## Context

The screens are screen sessions (ADR 0140 to ADR 0146). So are the windows of `W` and `D` (ADR 0147, ADR 0148) and the export prompts (ADR 0149). The open prompt of `o` is left. Its model, `OpenModel` (ADR 0136), was in the client. It held the path, the recent paths, the `Directory`, the reader and the error. The rest was the TUI's `App` and `Session`:
- the `openIndex` call;
- the statistics of an index with a reader, read before its overview, with the index closed again if they fail, so that none stays open unseen;
- the recent paths: added to once an index is open, and stepped through with ↑↓;
- the error's hints: the jar and runtime hints of `withJarHint`, and the offer to open without a reader;
- the `Directory` chosen last, which the next prompt starts with (ADR 0020);
- the path that failed to open, which the next prompt starts from (ADR 0024).

A frontend in another language would have to write all of that again.

## Decision

1. **The session.** `OpenSession` in `…client.open` holds an `OpenModel`, and opens its path through the client's own `Backend`. The open, and the close after statistics that fail, thus bring the client's open index and screen sessions up to the server (ADR 0137, ADR 0140) before the session's reply runs. Its view is `OpenView` in `…protocol.app.open`. Its methods:
   - `startOpenWindow`, with an optional path and mode;
   - `getOpenWindow`;
   - `browseOpenHistory(older, typed)`;
   - `clearOpenHistory`, which forgets the recent paths, the view's and the client's `History` kept between starts, in any state (added later, for the GUI's Clear);
   - `forgetOpenPath`, which forgets one of them alike, its `OpenPathParams` naming the path as the view lists it (added later, for the trash can beside each of the GUI's recent paths);
   - `setOpenOptions(directory, mode)`, each absolute, an absent one unchanged;
   - `openIndexPath(path)`.
2. **A session that needs no index and survives its own open** (amends ADR 0148 §2). Like the runtimes window's, its session is never ended by an open, a reopen or a close of the index, its own open included: the frontend closes it. The view's state is `FORM`, `OPENING` or `OPENED`.
   - With a reader, the session reads the statistics. If they fail, it closes the index again and goes back to `FORM` with the error and `indexClosed`: no index is open now.
   - Once open, the path goes into the recent paths, and the view has the `OpenIndexResult` in `opened`.
   - A close while `OPENING` lets the open finish, since the server's open can't be undone. The statistics are still read and the history still added to, but nothing is notified.
3. **The frontend starts the screens** (amends ADR 0140 §6). On `OPENED`, a frontend closes the session and starts the screens' sessions it shows, as the TUI did after `openIndex`. A frontend chooses which screens it has, and with or without a reader, which start.
4. **The line editor is the frontend's,** as in ADR 0147 §3.
   - `openIndexPath` sends the path as typed. A leading `~` is the client's home, and a relative path is the server's to resolve, as before. A blank path is `INVALID_PARAMS`.
   - `browseOpenHistory` sends the line as `typed`. If it isn't the view's path, the history starts anew from it, as an edit did in the model.
   - The completion of Tab stays on the frontend's machine (ADR 0147 §6).
   - `error` is about the view's `path`, so a frontend hides it once its line is another.
5. **The client keeps what the next window starts with** (amends ADR 0020 and ADR 0024).
   - The `Directory` of each open is remembered by `Sessions`, from `--directory` on (`AppBackend.Services`).
   - A window closed while it shows why its path failed leaves that path for the next window without a path to start from. That window starts from the open index's path otherwise.
   - The history is the client's `History`. `getHistory` and `addHistory` stay.
6. **The hints are the frontend's** (amends ADR 0021). The view has the error as `Errors.describe` gives it, its `errorCode`, and `offerNoReader`. `offerNoReader` is set when an open with a reader failed as `CORRUPT_INDEX`, `MISSING_CODEC` or `MISSING_RUNTIME`. From those, the TUI words its keys: the jar and runtime hints of `ErrorHints`, and "^N and Enter open it without a reader.", each now on a line of its own.

## Alternatives considered

- **The session starts the screens itself,** one call for the whole open. It would decide a frontend's screens, and its view would have to carry every screen's first view. Rejected: a frontend starts what it shows with a call each.
- **The TUI keeps the failed path.** It is one string, but every frontend would keep it. Moved to the client, with one change: the session doesn't see the line, so the path is kept even when the line was edited after the error. Before, an edit dropped it.
- **The open as a job,** `startOpen`/`getOpen`. The view is the job's state already, and the notification its poll.

## Consequences

- A frontend over `--rpc` gets the open window without a model, a history or words of its own, but for its keys' hints.
- The golden copy of the schema grows by five methods and their records.
- The TUI's `PathPrompt` draws an `OpenView`, and its keys wait for each operation's answer. `App` loses the history, the failed path and `openFailed`. Its `Directory` is the one the open window opened with. `Action.Open` goes, and `StartOpenWindow`, `FetchOpen`, `OpenOp` and `StartScreens` come. The command line's path and the convert window's copy open through a window whose session opens them once started.
- Statistics that fail when the overview starts, after the open window's check, close the index with a notice on the tab line rather than in a prompt.
- `ScreensOnlyTest` keeps `OpenModel`, `OpenSession` and `History` out of the TUI, but for `Tui.java`, which hands the history to the client.
