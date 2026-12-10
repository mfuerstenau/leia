# ADR 0143 — The search screen's session: its settings as records, its hand-offs in the view

- **Status:** Accepted
- **Date:** 2026-12-02
- **Amended by:** ADR 0144 (§4: the analyzer is the client's shared analysis; `setSearchAnalyzer` is gone), ADR 0153 (§2: `scrollSearch` moves the hits' and the scan's windows apart from the selection)
- **Amends:** ADR 0140 (§1, §3 for the search screen), ADR 0141 (§3: the recall check's rows are whole), ADR 0142 (§4: the walk through a search's hits steps the search session)
- **Revised 2026-12-10** with a twenty-eighth method, `explainSearchDocument` (SE-10): it explains any document for the search shown, whether it is a hit or not, against the shown query and similarity. The view's `explain` says whether the document was `asked` for by its id, and its `rank` among the hits fetched, if it is among them. An asked explanation shows while the search stands and the selection stays where it was when asked. Moving the selection to another hit, another search, or explaining the selected hit gives way to the hit's. A document out of range is `INVALID_PARAMS`, as `searchLike`'s is (point 9)
- **Revised 2026-12-11** with a jump of the documents' view, `EXPLAIN`, which a frontend hands to the search as `explainSearchDocument`. The documents' session can't know whether the search screen shows a search, as the two know nothing of each other (point 6). So the frontend refuses the jump, saying to search first, while its search view has no submitted search or is in the regex mode

## Context

The search screen is the fourth screen to become a screen session (ADR 0140), after the overview, the terms screen (ADR 0141) and the documents screen (ADR 0142). Its model, `SearchModel`, is the largest of them. It has eight modes. It runs five kinds of job: a search, whose hits it fetches a page at a time; an explanation; the highlight that `v` views; the regex scan (ADR 0027); and the KNN recall check (ADR 0086). It has four settings popups: the parser's options, More-Like-This, the similarity and sort, and the stored fields per hit.

It is wired to the other screens:
- the overview's top terms and the documents screen's `g s`, `g m` and `g n` search from them;
- the analysis screen hands it the analyzer;
- the overview's stored fields scan narrows the fields per hit;
- Enter, `v` and `b` hand a hit, a value or a filter to the documents screen;
- the documents screen's `[` and `]` step through its hits.

ADR 0010 rejected a search session on the *server* that keeps the hits. This session is the client's (ADR 0136), and the server stays stateless between pages.

## Decision

1. **The session.** `SearchSession` in `…client.search` holds a `SearchModel`. It performs the model's searches, explanations, highlights, scans and recall checks on the server, and polls them, as the documents session does. Its view is `SearchView` in `…protocol.app.search`, which `SearchViews` makes. It has twenty-seven methods: `startSearchScreen`, `getSearchScreen`, and an operation per thing the screen does. It starts with the other sessions when an index with a reader opens.
2. **Windows.** `startSearchScreen` takes `window` as `startTermsScreen` does. The hits and the regex scan's hits grow with paging and polls, so each comes as a window around its selection, with its offset, size and list id (ADR 0141 §1, §2). A new search or scan is a new list; a page appended is not. The recall check's rows are whole: at most ten targets or k misses (ADR 0141 §3). The next page of hits is fetched once the selection reaches the last row, and comes with a `sessionChanged`.
3. **The settings as records.** The view carries each setting as a record that holds what its popup edits: `SearchParser`, `SearchScoring`, `SearchLike` and the fields per hit. It also carries the choices the popups offer (the date and point fields, the sortable fields with their selectors, the fields More-Like-This can take terms from) and the settings' summaries as the details panel shows them. A popup stays the frontend's: it edits a copy and sends it whole with `setSearchParser`, `setSearchScoring`, `setSearchLike` or `setSearchHitFields`, which search again if it changed. The client's drafts read and write the records, so that the TUI's popups keep editing drafts. The toggles are one operation, `setSearchOptions`, with absolute values, as `arrangeDocuments` is. `S` is `reverseSearchSort`, so that a frontend needs no rule for a sort without levels.
4. **The analyzer and the stored fields come from the frontend.** The analysis screen is no session yet, so `setSearchAnalyzer` takes its `Analyzer` record and its description. `setSearchStoredFields` takes the stored fields that the overview's scan found.
5. **Hand-offs in the view, one serial.** Enter, `v`, `b` and a step hand something to the documents screen, which is the frontend's to show (ADR 0142 §3, §4). The view's `handOff` carries the latest one with a serial, new for each:
   - `DOCUMENT`, a document with the matches query;
   - `VIEW`, a value with its matches;
   - `FILTER`, a filter's params, label and start document.

   A frontend acts on a serial newer than the one it acted on last, as on the documents view's `valueToOpen`. This also covers a step past the last hit, whose document comes with the next page. `g d` needs no operation: the view's `document` and `matches` say what it shows.
6. **The walk.** The documents screen's `[` and `]` through a search's hits become `stepSearchHit`, whose `DOCUMENT` hand-off the frontend gives to `showDocumentsSearchHit`. The two sessions still know nothing of each other.
7. **Focus and the details' scroll are the frontend's.** They are drawing (ADR 0141 §1). The model no longer keeps them, nor do its marks.
8. **Marks.** `markSearch` and `restoreSearch` work as the terms and documents screens' do (ADR 0141 §4). A restore that shows another search stops the jobs of the one shown.
9. **Errors.** A mode or a key the index lacks the feature for is `NOT_SUPPORTED`. An unknown field is `FIELD_NOT_FOUND`. A window out of range is `INVALID_PARAMS`. A row is clamped to its list, and a k to the range a KNN query takes.

## Alternatives considered

- **The popups in the session,** an operation per edit of a draft. Rejected: a round trip per key in a popup, for what is input.
- **The settings as the search's own records,** `ParserOptions`, `Similarity` and `SortKey`. Rejected: they lose what a popup edits, such as a sort level's type for the score, and a frontend would have to rebuild the popup's state from them.
- **Two slices,** the regex scan and the recall check later. Rejected by the user: the TUI would run half on the session and half on the model meanwhile.
- **A hand-off per kind,** each with a serial of its own. Rejected: one serial orders them, and a frontend keeps one number.

## Consequences

- A frontend over `--rpc` gets the search screen without a model of its own. It still draws the popups, routes the hand-offs and the walk, and passes the analyzer and the stored fields along.
- The golden copy of the schema grows by twenty-seven methods and their records.
- The TUI's `Search` draws a `SearchView` and turns its keys into `Input`s, which `App` turns into the session's operations, holding the keys while one waits. The TUI's own search jobs, polls and actions are gone.
- `SearchModel` keeps its logic. The tests of the TUI's screen run over it through a harness, as the documents screen's do.
