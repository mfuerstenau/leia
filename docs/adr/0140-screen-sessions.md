# ADR 0140 — A session per screen, in the client, that says when its view changed

- **Status:** Accepted
- **Date:** 2026-11-30
- **Amended by:** ADR 0141 (§3, windows of long lists), ADR 0142 (the documents screen: details whole, one-shot values, jumps), ADR 0143 (the search screen: settings as records, hand-offs), ADR 0144 (§2: the analysis screen's session outlives the index)
- **Amends:** ADR 0137 §5 (the TUI's overview goes through `AppBackend`) and §6 (this is the design), ADR 0138 §2 and §6 (leia sends notifications), ADR 0139 §1 (`x-leia-notifications`), AGENTS.md hard rule 3 (a notification is a params record with an entry in `AppNotifications`) and the `--rpc` bullet

## Context

ADR 0137 put the client's services on the wire, and ADR 0138 and 0139 serve them with a schema. The screen models are still objects in the frontend's process: `OverviewModel`, `TermsModel`, `SearchModel` and the rest hold a screen's state and decide its next request, and the TUI's `App` and `Session` perform those requests, poll the jobs and feed the replies back. A frontend in another language, such as `leia-egui` (Stage 4), would have to write all of that again: the overview's queue of term scans, the terms' paging, the stale replies dropped, the polls' cadence. ADR 0137 §6 left the design to an ADR of its own.

## Decision

1. **A screen session per screen, in `leia-client`.** It holds the screen's model, performs the model's requests on the server's `Backend` itself, and polls its jobs (`PollCadence`, `JobPoller`). A frontend draws the session's views and turns its input into the session's operations; it has no logic of its own beyond that. The overview is the first (`OverviewSession`); the other screens follow, one at a time. The word is *screen session*, to tell it from the TUI's `Session`, the adapter that performs its actions.
2. **Ids and lifecycle.**
   - `start<Screen>` answers the first view, which carries the session's id. Ids count up from 1 per `AppBackend` and are never reused. Several sessions of one screen may run at once, for two windows, say.
   - `closeSession` closes a session of any screen and stops its jobs. It answers `closed: false` for an id it doesn't know, as `cancelJob` does.
   - Any other method with an id it doesn't know, or the id of another screen's session, fails with `SESSION_NOT_FOUND`.
   - `start<Screen>` fails with `NO_INDEX_OPEN` without an index, and with `NO_READER` for an index opened without a reader, where the screen needs one.
   - `openIndex` and `closeIndex` end every session. The server has stopped their jobs already (`CurrentIndex`). Each sends a last notification with `closed: true`, and its id is unknown from then on.
   - A `reopenIndex` that changed the index keeps the sessions and their ids. Each takes the new state, such as the overview the new statistics (its sort, selection and top N kept, its scans dropped), as a new version. A reopen that changed nothing, or failed, changes nothing.
3. **Views.** A screen's view is a record, `<Screen>View` in `…protocol.app.<screen>`. It is self-contained: everything the screen draws, nothing the frontend has to remember from an earlier view. It carries only what is shown, such as the selected field's top terms, not those of every field scanned. It has the session's id and a `version`, which goes up exactly when the view's content changes. The schema has no sum types (ADR 0139), so a state with variants is an enum and the variants' data `Optional*` components. *Amended by ADR 0141: a long list comes as a window around its selection, with its offset, size and a list id.*
4. **Operations.** One method per operation the screen offers, such as selecting a row, scanning fields, setting the top N, sorting or cancelling. Its params carry the session and absolute values, and its answer is the new view, so a frontend needs no fetch after its own operation. A session checks the params against its own state, never against the frontend's idea of it: a row is clamped to the table, a field that needs no scan is left out, an unknown field is `FIELD_NOT_FOUND`, a number out of range `INVALID_PARAMS`, and a feature the index lacks `NOT_SUPPORTED`. A frontend sends a screen's next operation once the answer of the one before is in, and holds its input meanwhile, as the TUI's terms screen already holds keys. The TUI holds Esc too while an operation of the overview waits, so that Esc right after `a` stops the scans that the answer starts, rather than quitting.
5. **`sessionChanged`, a notification.** When a view changes through the session's own work (a poll's progress, a scan done, the next one started, a reopen), leia sends a JSON-RPC notification, without an `id`: `sessionChanged` with `SessionChanged{session, version, closed}`. A change that an operation made isn't notified, since the operation's answer carries it. Notifications are coalesced: at most one per session until the frontend takes a view, by `get<Screen>` or an operation's answer, so a scan polled every 100 ms can't flood a frontend that draws less often. The last one, with `closed: true`, is always sent. A frontend fetches when a notification's version is newer than the view it has, and keeps the view of the highest version: answers and notifications may cross, the versions order them.
6. **Threads.** A session's state lives on the client's thread `leia-client` alone. Its operations are client methods and run as every client method does (ADR 0137, ADR 0138), after the server's calls made before them. The session's own calls go to the server's `Backend` directly, not through `AppBackend.call`, so a frontend's methods never wait for a session's scans. Their replies come back to the client's thread. A timer, `leia-client-timer`, hands the polls' ticks to it. A session blocks the thread only to take the statistics of the index when it starts and after a reopen, which is safe for the reason the export's handler is: the server never waits for the client.
7. **Notifications in Java.** `RpcNotification<P>` names a notification and its params record, as `RpcMethod` names a method, and `AppNotifications` lists them. An `AppBackend` sends them to a `NotificationSink`, which a frontend hands it with `listen`. A sink is called on the client's thread and must not block. `RpcServer` is one, and writes each notification as a line on its writing thread, in the order the client's thread made it, with the answers. The TUI's sink posts an event to its runner.
8. **The schema.** The document of ADR 0139 lists the notifications in an extension of its own, `x-leia-notifications`, since OpenRPC has no place for messages from the server: each with its `name`, its params as a `$ref` into `components.schemas`, and `x-leia-side`. `RecordContractTest` writes and reads each notification's params, as it does a method's.
9. **The TUI on the sessions.** The TUI's `Backend` becomes an `AppBackend` over the server's, which `Tui.run` builds with the `History` it gives the app. The TUI's overview draws an `OverviewView`, and its keys become the overview's operations; `OverviewModel` is no longer used in `leia-tui`. For the rest, the TUI keeps the objects as ADR 0137 §5 says, until each screen moves.

## Alternatives considered

- **The whole view in the notification.** Rejected: a view on the wire with each poll, whether the frontend shows the screen or not, and a frontend that can't pace them.
- **Fine-grained events,** such as a scan's progress. Rejected: the frontend would need the model's logic again to apply them.
- **Long-polling,** an `awaitView` that answers once the view has changed. It keeps ADR 0138 §6, but holds a request open per session, and a frontend that closes a screen has to abandon one. Rejected for the notification the user chose, which costs one frame per change.
- **Key events as input.** Rejected: the keys belong to a frontend, and egui has a mouse.
- **Relative operations,** such as "one row down". They would let a frontend send keys without waiting, but not every key: a sort or a scan of the selected field still depends on the view. Holding the input until the answer is simpler and covers all.
- **One session per screen, fixed.** Rejected: two windows of one screen need two, and ids cost nothing.
- **Sessions that survive an `openIndex` with a new model.** Rejected: a new index is a new screen; a frontend starts a session again.

## Consequences

- A frontend over `--rpc` gets the overview without a model of its own, and the TUI's overview runs the same code.
- A new error code, `SESSION_NOT_FOUND`, and the golden copy of the schema grows by the overview's records and the notification.
- Over `--rpc`, a client method that takes long on the client's thread, such as `planRuntimes` hashing jars, delays the sessions' polls. The TUI calls those services in its own process, so it isn't affected.
- Each further screen is its own task: its view, its operations, and its TUI screen moved onto them.
