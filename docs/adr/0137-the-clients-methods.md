# ADR 0137 — The client's methods, behind one Backend

- **Status:** Accepted
- **Date:** 2026-11-30
- **Amended by:** ADR 0149 (§5: the TUI's export prompts go through the export window's session, not `DocumentExporter`), ADR 0150 (§5: the TUI no longer calls `History`; the open window's session adds to it)
- **Amends:** AGENTS.md hard rule 3 (a method's handler may be in `leia-client`); ADR 0136 §8 (what a frontend gets of the client becomes methods too); ADR 0005 (a job may run in the client)

## Context

ADR 0136 closed the frontends onto `leia-client`, and Stage 2 moved what isn't drawing or keys into it. A frontend in Java gets the client's services as objects: the history of the open prompt (`History`), the document export (`DocumentExporter`, `ExportJob`), the runtimes' install (`RuntimeService`, `InstallJob`), and the decoding of values (`DocValuesNumbers`, `PointFormat`). A frontend in another language, such as a Rust TUI or egui behind `leia --rpc`, gets only what goes over the wire, which today is `Methods`, the server's methods. Without the client's services it would have to write its own history file, export, install with its mirrors and hashes, and decoding, all of which leia already has in Java.

## Decision

1. **The client's methods have a registry of their own.** `…protocol.app.AppMethods` lists them, with its own `ALL`, and their records are in `…protocol.app.<area>`, under the rules of every record (hard rule 3: `Optional*` is optional, nothing untyped). `Methods` stays the server's: `leia-server`'s `Handlers` still fails without a handler for each of them, and knows no name it doesn't serve. A wire, a schema and contract tests take both lists.
2. **`AppBackend` in `…client.app` implements `Backend`.** It wraps the server's `Backend` and has a handler for every method of `AppMethods`, which it checks when it is built, as `Handlers` does. A method of `AppMethods` runs on the client's thread `leia-client`, in the order of the calls, never on the backend thread (ADR 0080 §4). Every other method goes on to the server's `Backend`. A handler fails with an `RpcException` for an expected failure, and any other `RuntimeException` becomes `INTERNAL_ERROR`, as on the server.
3. **The client's jobs share the server's job calls.** A long-running client method is a job (ADR 0005): `start<Op>` answers `JobStarted` at once, the work runs on threads of its own, and `get<Op>` is a method of `AppMethods`. The client's job ids are negative, from `-1` down, so they never meet the server's, which count up from `1`. `cancelJob` goes to the client for a negative id and to the server otherwise, so a frontend cancels every job one way. As on the server, an outcome is handed out once; afterwards the job is gone (`JOB_NOT_FOUND`).
4. **What becomes methods:**
   - the history: `getHistory`, `addHistory`;
   - the values: `formatValues`, a batch that decodes doc-values numbers and points as the TUI shows them, so that another frontend shows the same text without porting `DocValuesNumbers` and `PointFormat`;
   - the document export (ADR 0030): `startDocumentExport` and `getDocumentExport`. The handler takes what the TUI's `App.exportRequest` puts together (the schema, the document's index directory, the folders it must not write into) from the server itself;
   - the runtimes' install (ADR 0080, ADR 0124, ADR 0133): `planRuntimes`, `startInstall`, `getInstall` with the question of a failed download, `answerInstall` with its answer, and `useMirror`.
5. **The Java TUI keeps the objects for now.** It goes on calling `History`, `DocumentExporter` and `RuntimeService` in its own process, and the handlers are thin adapters over the same classes, so both paths share the code that matters. `leia-app` builds an `AppBackend` where a frontend needs the wire, starting with `leia --rpc` (Stage 3.2). Moving the TUI onto the methods is a later step. *Amended by ADR 0140: the TUI's overview runs on the overview's screen session, through an `AppBackend` that `Tui.run` builds; the other objects stay until their screens move.*
6. **The screen models go on the wire in a stage of their own,** before `leia-egui` (Stage 4). Today `TermsModel`, `DocumentsModel`, `SearchModel` and the rest are objects in the frontend's process, so a frontend in another language would have to write their logic again: paging, seek, the filter's steps, which request comes next. The stage will put them behind methods too, so that a frontend in Rust stays as thin as the Java TUI. Its design, such as a session per screen with events pushed out, gets an ADR of its own. *Amended by ADR 0140: a screen session per screen in `leia-client`, its view with a version, an operation per method that answers the view, and the notification `sessionChanged`.*

## Alternatives considered

- **One registry, `Methods`, with the client's methods marked.** Rejected: the server's completeness check would have to skip names, and the server would list methods it never serves.
- **Cancel methods per client job, such as `cancelInstall`.** Rejected: a frontend would need to know which side runs a job, and the job poller of `…client.jobs` would need two ways to cancel.
- **The client's ids from the same counter as the server's.** Rejected: the server counts its own ids, and sharing a counter would need a call to the server for every client job.
- **Value formats left to each frontend.** Rejected: the TUI's texts, such as a double's bits shown as a date, would differ between frontends, and the decoding would be written twice.

## Consequences

- Hard rule 3 reads: a method is a params and a result record in `leia-protocol`, an entry in `Methods` with a handler in `leia-server` bound in `HandlerModule`, or an entry in `AppMethods` with a handler in `leia-client`'s `AppBackend`.
- A job id says by its sign where its job runs.
- `ErrorCode` has `CANNOT_INSTALL` (`-32021`): leia doesn't run from `leia.jar`, no runtimes folder can be written, or the plan can't read it.
- Until the Java TUI moves onto the methods, a change to a service shows in both paths, and `AppBackend`'s tests cover the methods' path.
