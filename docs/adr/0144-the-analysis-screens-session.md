# ADR 0144 — The analysis screen's session: it outlives the index, and its analysis is the client's

- **Status:** Accepted
- **Date:** 2026-12-02
- **Amends:** ADR 0140 (§1, §2 for the analysis screen: a session that outlives the index), ADR 0143 (§4: the search screen takes the analyzer from the client, not from the frontend)

## Context

The analysis screen is the fifth screen to become a screen session (ADR 0140), after the overview, the terms screen (ADR 0141), the documents screen (ADR 0142) and the search screen (ADR 0143). Its model, `AnalysisModel`, holds:
- the analysis: the default analyzer, the fields' own and the auto stop words (ADR 0014, ADR 0039);
- the text and the field it is analyzed for;
- what the analyzer made of it, step by step, with a selected step and token;
- the components a custom analyzer is built from;
- the search for auto stop words, a job.

It differs from the other screens in two ways:
- **It works without an index.** A text is analyzed with the analyzers of the loaded runtimes, and an index only adds its fields and the auto stop words. Its analyzer is kept when another index is opened.
- **Its analysis is what the search screen parses, likes and highlights with.** ADR 0143 §4 left the search session to take it from the frontend, through `setSearchAnalyzer`, "until the analysis screen is a session".

## Decision

1. **The session.** `AnalysisSession` in `…client.analysis` holds an `AnalysisModel`. It fetches the components, analyzes, and runs the search for auto stop words on the server, which it polls as the other sessions poll their jobs. Its view is `AnalysisView` in `…protocol.app.analysis`, which `AnalysisViews` makes. It has thirteen methods: `startAnalysisScreen`, `getAnalysisScreen`, and an operation per thing the screen does.
2. **It outlives the index.**
   - `startAnalysisScreen` needs no index.
   - `openIndex` and `closeIndex` don't end it. The session takes the new index's indexed fields, none without a reader or without an index. It also takes why the index can't find auto stop words, if it can't.
   - A reopen keeps its auto stop words, marked as found before the reopen. Another index drops them, and the server has stopped their job.
   - Only `closeSession` ends it, and no `closed` notification is ever sent for it.
3. **The analysis is the client's.** One analysis per `AppBackend`, `SharedAnalysis`, which `Sessions` holds:
   - every analysis session edits it, and every search session parses, likes and highlights with it;
   - a search session takes it when it starts, and again whenever it changes, as a new version with a `sessionChanged`;
   - an analysis session analyzes its text again when another one changed it;
   - each analysis session keeps its own text, field, selection and search for auto stop words.

   `setSearchAnalyzer` and its params are removed, the first method the schema loses.
4. **The analyzer form is the frontend's,** as the search screen's popups are (ADR 0143 §3).
   - The view carries the shown field's analyzer as `AnalysisAnalyzer`. It is the form's draft without loss: its kind, its preset with the preset's options, its custom chain and its wrappers, each kept while another kind is chosen.
   - The view also carries the components the form chooses from, whole: names and class names.
   - `tryAnalysisAnalyzer` analyzes the text with a draft, which becomes the field's analyzer once the server took it. The view's `tried` says how it went, with a serial that is new for each try. With no error, the form closes; with one, it shows it and stays open.
5. **The auto stop words popup is the frontend's.** It chooses the fields and the threshold, and draws the search. The session keeps the search whether the popup is open or not, and the view carries it: whether it runs, the terms scanned, the words found and why it stopped. Words found or cleared change the analysis, and the text is analyzed again.
6. **The tokens come as a window** around the selected token (ADR 0141 §1), since a stage holds up to 10,000. A new analysis, or another step, is a new list. The steps come whole, each with its kind, name, token count and whether it was cut. So does the text after the selected char filter.

   *Amended 2026-12-05 (ADR 0153):* `scrollAnalysis` moves the tokens' window to the token a frontend shows, apart from the selection, until the selection moves or the list is another. Its params name the list by its id, so a scroll that crosses a new analysis changes nothing.
7. **Analyses aren't jobs.** An operation that analyzes answers with `running`, and the analysis comes with a `sessionChanged`. The server answers them in order, so the last one asked for is the one shown.
8. **The components are fetched again by themselves.** Jars added by `addJars`, or runtimes loaded by `loadRuntimes`, may bring components, so each analysis session that has fetched them fetches them again.
9. **Errors.**
   - `startAnalysisStopWords` is `NOT_SUPPORTED` without an index or for one that can't find auto stop words. It is `FIELD_NOT_FOUND` for a field that isn't indexed, and `INVALID_PARAMS` unless exactly one threshold is given.
   - An unknown field is `FIELD_NOT_FOUND`.
   - A window out of range is `INVALID_PARAMS`.
   - A step or token row is clamped to its list.
   - A text longer than the server takes shows why in the view's `error`, as the screen did; a value from elsewhere is cut to the part it takes.
10. **A value from elsewhere is analyzed for its field.** *Added 2026-12-05.* `analyzeAnalysisValue` takes the field the value is of, as the documents screen's jump names it. If the open index indexes that field, it becomes the shown one, and the value is analyzed with its analyzer; otherwise, for a field stored only or none given, the shown field stays. It is no error, since a stored value's field needn't be indexed. Both frontends send the field.

## Alternatives considered

- **The frontend passes the analyzer on:** the analysis view carries the whole analysis with a serial, and the frontend hands it to the search session with `setSearchAnalyzer`. It keeps the sessions apart (ADR 0143 §6), but every frontend would keep that routing, and the user chose the client's.
- **The session ends with the index,** as the others do, and the frontend starts a new one. Rejected: the text, the analyzer and the selection would be lost on each open, and the screen works without an index.
- **The components by a method of their own,** fetched when the form opens. Rejected: a few KB per view is cheap, and the view would no longer be self-contained.
- **The popups' open state in the session,** as `AnalysisModel` kept the auto stop words popup's. Rejected: it is drawing, as the focus is (ADR 0143 §7).

## Consequences

- A frontend over `--rpc` gets the analysis screen without a model of its own. Its analyzer is the search screen's without any routing.
- The golden copy of the schema grows by thirteen methods and their records, and loses `setSearchAnalyzer`.
- The TUI starts the analysis screen's session once, at its start, and its `Analysis` draws an `AnalysisView`. Its own analysis calls, its polls of the auto stop words and its forwarding of the analyzer to the search screen are gone.
- A failed try whose form was closed meanwhile shows nowhere. The view's `tried` still says so.
