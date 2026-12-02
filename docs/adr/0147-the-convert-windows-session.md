# ADR 0147 — The convert window's session, and a path completed on the client's machine

- **Status:** Accepted
- **Date:** 2026-12-02
- **Amended by:** ADR 0148 (§2: the runtimes window's session needs no index, and outlives each), ADR 0149 (§2: the export window's session outlives its prompt while the export runs)
- **Amends:** ADR 0140 (§2: a window's session, started when the window opens and closed when it closes; §4: the text of a line editor goes with the operations that need it)

## Context

The screens are screen sessions (ADR 0140 to ADR 0146). The windows are left: convert, the runtimes, the export and open prompts, and the log. The convert window, `W` on the overview, is the first of them. Its model, `ConvertModel` (ADR 0134, ADR 0136), holds:
- the runtimes that can write a copy of the open index (`planConvert`);
- the plan of the one chosen, the folder, how the segments and the norms become the copy's;
- the copy, as a job (`startConvert`, `getConvert`), and what it wrote.

Until now the TUI's `ConvertWindow` held the model, and the TUI's `App` and `Session` performed its requests and polled the job. A frontend in another language would have to write that again.

The folder is typed into a line editor with a shell's keys and Tab's completion. Completion lists the folder on disk. Under `--rpc` that disk belongs to leia's process, which runs on the frontend's machine.

## Decision

1. **The session.** `ConvertSession` in `…client.convert` holds a `ConvertModel`. It asks the server for the targets and the plan of the one chosen, starts the copy, and polls the copy at `PollCadence`'s pace. Its view is `ConvertView` in `…protocol.app.convert`, which `ConvertViews` makes. It has seven methods:
   - `startConvertWindow` and `getConvertWindow`;
   - an operation per thing the window does: `chooseConvertTarget`, `setConvertOptions`, `writeConvertCopy`, `stopConvertCopy` and `backConvertWindow`.

   None clashes with the server's `planConvert`, `startConvert` and `getConvert`, which stay for frontends that want them, as `--convert` does.
2. **A window's session** (amends ADR 0140 §2). It needs an index with a reader (`NO_INDEX_OPEN`, `NO_READER`), since the plan reads the index. It starts when the window opens. The frontend closes it with `closeSession` when the window closes, which stops a running copy. A start that answers after the close is cancelled then. It ends with the index, as a screen's does.
   - On a reopen, the server has already stopped the copy, and its job removed what it wrote. The session says so (`STOPPED`, "The index was reopened…").
   - In the form, it asks for the plan again, since the documents and segments may have changed.
   - A stop can come after the copy is written. `cancelJob` then stopped nothing (`cancelled: false`). If the folder holds a commit, the view says where the copy is, instead of "nothing of the copy is left". The folder is on the client's machine, which is the server's, so the session looks there. The old window had the same race, but said nothing.
3. **The line editor is the frontend's** (amends ADR 0140 §4). Typing costs no call. The folder as typed goes with the operations that need it, as the query line goes with `submitSearch`:
   - `writeConvertCopy(folder)` starts the copy into it. `~` stands for the client's home, and a relative path is resolved against the client's working directory.
   - `chooseConvertTarget(runtime, folder)`: if `folder` is the default of the runtime chosen before, the new runtime's default follows; a typed one stays.
   - The view's `folder` is the default, or the folder the frontend sent last. A frontend sets its line from it when it changes, and otherwise keeps what is typed.
   - A start that fails, such as a folder that isn't empty, is the view's `startError`. It is about `folder`, so a frontend hides it once its line is another. Before, each edit cleared the error.
4. **What the view carries.**
   - The window's state as an enum (`LOADING`, `FORM`, `STARTING`, `RUNNING`, `STOPPED`, `DONE`, `FAILED`).
   - The records of `planConvert` and `getConvert` as they are, with their words beside them, as `--convert` words them (`ConvertText`): the plan's summary and changes, the norms, the progress, what was written, why it stopped.
   - `normsChoosable`, `busy` and `startable`.
   - The options are absolute: `setConvertOptions(segments, norms)` with the norms absent for the plan's default, taken only once the plan is in.
5. **Out of range and out of state.**
   - A runtime that isn't a target is `INVALID_PARAMS`.
   - An operation in a state that doesn't take it changes nothing, as the TUI's keys did: choose or options outside the form, write without a startable plan or with a blank folder, stop outside a running copy, back outside a failed one.
6. **`completePath`, a stateless method of the client.** It completes a typed path on the client's machine, as the TUI completes it with `PathCompletion`. It answers the path completed as far as the matches agree, its directory part, and the matches if more than one, by name, each with its name, whether it is a directory, and the text a list inserts.
   - `files: JAR` offers jars besides directories, for the jars prompt.
   - It needs no index, and its records are in `…protocol.app.paths`.
   - The open, convert and jars prompts of a frontend in another process complete through it. The TUI keeps completing in its own process, synchronously, with the same code, since Tab's list narrows on each key.
7. **The client's home and working directory** come with `AppBackend.Services`. By default they are the process's `user.home` and working directory. Under `--rpc` that is leia's process, which the frontend started.

## Alternatives considered

- **An operation per edit,** `setConvertFolder(text)`, as the model took the folder before. Rejected: a call per key, with the keys held until each answer, for a line whose text matters only on Enter and Ctrl+T.
- **The TUI completing through `completePath`.** One path for every frontend, but Tab becomes asynchronous in three prompts, and the list's narrowing needs a call per key or a cache of its own. Rejected for now: the code is shared already.
- **A session that outlives the index,** as the analysis screen's does. Rejected: a copy is of one index, and the window has nothing to show without one.

## Consequences

- A frontend over `--rpc` gets the convert window without a model of its own, and completes paths without reading the disk itself.
- The golden copy of the schema grows by eight methods and their records.
- The TUI's window of `W` draws a `ConvertView`. Its plan, start, cancel and polls in `App` and `Session` are gone (`Action.PlanConvert`, `StartConvert`, `CancelConvert`, `Poll.Convert`). Its keys wait for each operation's answer, Esc included. `Action.CloseSession` closes its session.
- `ConsoleConvert`, the CLI's `--convert`, keeps calling the server's methods: it has no frontend.
