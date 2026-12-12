# ADR 0142 — The documents screen's session: its details whole, its jumps in the view, and the frontend between the screens

- **Status:** Accepted
- **Date:** 2026-12-02
- **Amended by:** ADR 0143 (§4: the walk through a search's hits steps the search session), ADR 0154 (§2: a row carries its norm's length, the rebuild its tokens)
- **Revised 2026-12-12** with browsing from the value viewer (DO-2 with DO-6): the viewer may outlive a document (§6). It asks the frontend for the screen's own steps: `stepDocument` past its field's last or first value, the walk, `stepDocumentsSegment`, `pinDocumentsSegment` and `showDocument`. When `shown` changes it shows its field in the new document, from the first value, or from the last after a step back, keeping its mode and delimiters, and says so if the document has nothing in the field. A frontend selects the field again where the new document hid it, unless a term hit selected another; it marks the search hit's matches when they come. No method changed: the session already kept the selected field by its name.
- **Amends:** ADR 0140 (§1, §3 and §5 for the documents screen), ADR 0141 (§3, §5), ADR 0032 (the filter is built again by the session)

## Context

The documents screen is the third screen to become a screen session (ADR 0140), after the overview and the terms screen. It is the screen most wired to the others:
- the terms screen opens a posting in it;
- the search screen opens a hit with its matches, views a value with them (`v`) and filters by its query (`b`);
- its `[` and `]` step through a term's postings on the terms screen, or through the search screen's hits;
- its `g` menu jumps to the terms, search, analysis and commits screens;
- its filter marks the terms screen's postings (ADR 0032);
- Backspace returns to where a jump left it (ADR 0053).

It runs three kinds of job: a field's rebuild (ADR 0029), the filter (ADR 0031) and the matches of a search hit (ADR 0043). Its value viewer shows one stored value whole, in pages, fetched with `getStoredValue`.

Before writing the session, we asked whether a session should be one per GUI, holding every screen and the rules between them, rather than one per screen. One per screen stays: its views are small and fetched only for the screen shown, two windows of one screen are two sessions, and screens move one at a time. The rules between screens stay the frontend's for now. A coordinator in the client that takes them over is left for later.

## Decision

1. **The session.** `DocumentsSession` in `…client.documents` holds a `DocumentsModel`, performs its fetches, and runs and polls its jobs (`JobPoller`, `PollCadence`, as the overview's session does). Its view is `DocumentsView` in `…protocol.app.documents`, which `DocumentsViews` makes. It has twenty-one methods: `startDocumentsScreen`, `getDocumentsScreen`, and an operation per thing the screen does. Each operation's params carry absolute values, such as `arrangeDocuments` with the sort, its direction, whether empty fields are hidden and how doc values' numbers are read. A document out of range is `INVALID_PARAMS`. A segment the open reader doesn't have is `INVALID_PARAMS` too. A feature the index lacks is `NOT_SUPPORTED`: term vectors for `openDocumentsRow`, the rebuild, and the filter. The session starts with the overview's and the terms screen's when an index opens, and fetches its first document at once.
2. **Whole lists.** A document's rows are bounded by the schema, and the selected row's term vector and the term hit's positions by the document, not by how far the user paged. So ADR 0141 §3 applies: the view carries them whole, with no window. It carries the details of the selected row only. Stored values are cut by `getDocument` already (ADR 0117).
3. **The jumps are in the view.** ADR 0141 §5 says the view says where the selection leads. The view's `jumps` has one entry per kind (terms, search, analysis, commit, similar, nearest). An entry with `does` goes to its target, and `does` is the `g` menu's line. An entry with `unsupported` names the feature the index lacks, and one with `note` says why the selection goes nowhere, such as `body has no terms`. A kind that goes nowhere without a word is left out. A jump's target is a union record, an enum and `Optional*` components (ADR 0140 §3). The frontend makes the jump, since the other screen is its own.
4. **The walks are routed by the frontend.** The view's `walk` says what `[` and `]` step through: `TERM_DOCS` or `SEARCH_HITS`. The frontend steps the terms screen's session, or the search screen, and hands the posting or hit it lands on to `showDocumentsHit` or `showDocumentsSearchHit`. The documents session knows no other session.
5. **The value viewer stays the frontend's.** Its scroll, pages, match index and `getStoredValue` fetches are drawing and input. `viewDocumentsMatches` asks for a value to view with its matches marked. The view's `valueToOpen` carries it once its document is shown with its field selected, with a serial, new for each value asked for. A frontend opens its viewer on a serial newer than the one it opened last. This is the one event-like part of the view. A serial makes it idempotent, so a view fetched twice opens nothing twice.
6. **A document shown is counted.** The view's `shown` counts the documents shown so far. When it changes, a frontend drops what it showed of the document before, such as the details' scroll. Its viewer shows the viewer's field in the new document instead (revised 2026-12-12).
7. **The filter is the session's.** `filterDocuments` builds it as a job of the session's, and `clearDocumentsFilter` releases it on the server. The view's `filter` carries its title and the id the server keeps, which the frontend hands to the terms screen's `filterTerms` (ADR 0032). After a reopen that changed the index, the session builds the filter again itself under a new serial, and only locates the shown document in it.
8. **Marks.** `markDocuments` and `restoreDocuments` keep and restore the screen's place under the frontend's ids, as the terms screen's do (ADR 0141 §4). A session keeps its last 64 marks, and a reopen drops them.
9. **Reopen.** `ScreenSession.reopened` takes the features too, since a new commit can add fields with doc values, points or vectors (ADR 0060). The documents session clamps its document to the new `maxDoc`, keeps the pin if the segment is still there, rebuilds the filter, and fetches the document again.

## Alternatives considered

- **One session per GUI.** It would hold every screen and the rules between them in the client. Rejected for now: one view of every screen, or per-screen parts inside one session; two windows of one screen made awkward; and the overview and terms sessions folded together first. A coordinator over the screen sessions can take over the rules between screens later.
- **The documents session steps the terms session itself.** Rejected: it couples the sessions, and the search screen isn't a session yet, so its hits would still be the frontend's to step.
- **The viewer in the session,** with operations to page through a value. Rejected for now: more on the wire, for what is drawing and input. It moves with the windows' task, if a frontend needs it.
- **The details as windows,** as ADR 0141 §1 has for long lists. Rejected: the details have a scroll, not a selection, so a window would need an operation for the scroll, and they are bounded by the document.
- **The `g` menu's lines and the unsupported keys left to the frontend.** Rejected: that is the model's knowledge of fields and features, which a frontend in another language would write again.

## Consequences

- A frontend over `--rpc` gets the documents screen without a model of its own. It still routes the walks and the jumps between screens, and draws the viewer.
- The golden copy of the schema grows by twenty-one methods and thirty records.
- The TUI's `Documents` draws a `DocumentsView` and turns its keys into `Input`s, which `App` turns into the session's operations, holding the keys while one waits, as for the terms screen. The TUI's own polls of the rebuild, the filter and the matches are gone.
- `DocumentsModel` keeps its logic, and the tests of its behaviour through the TUI's screen run over it (`DocumentsPlay`).
