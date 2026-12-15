# ADR 0153 — A list's window moves with the rows shown, apart from its selection

- **Status:** Accepted
- **Date:** 2026-12-05
- **Amends:** ADR 0141 §1 (a window is around the selection, or around the row a frontend scrolled to) and its alternative "a window the frontend scrolls with operations of its own", which this takes up
- **Amended by:** ADR 0170 (a row scrolled to is a place in the order shown)

## Context

ADR 0141 sends a long list as a window around its selection, and fetches its next page once the selection reaches the last row fetched. It rejected a scroll operation: a frontend whose scroll keeps the selection in view always has the rows it draws.

The TUI is such a frontend. The GUI (ADR 0152) is not: a scroll bar and a mouse wheel move the rows in view while the selection stays where it is. Its table made the selection follow the scroll, moving it to the middle row in view whenever the selected row left the view, so that leia would send the rows around it. Trying the terms screen showed two faults:
- the selection changed while the user only scrolled, which a desktop list doesn't do;
- scrolled to the bottom, the selection reached the middle row in view, never the last row fetched, so the next page never came and "Loading more" stayed.

## Decision

1. **A scroll operation per screen with windowed lists:** `scroll<Screen>(session, list, row)`, where `row` is the last row the frontend shows of that list, among all of its rows. The terms come first: `scrollTerms(session, column, row)`, whose column names the list as `selectTermsRow` does.
2. **The window is around the row scrolled to,** while the list's selection stays the one it was when the frontend scrolled. Once the selection moves, or the list is replaced (another `list` id), the window is around the selection again (ADR 0141 §1). The selection never changes by a scroll.
3. **The next page comes once the last row fetched is shown,** as it does once it is selected: the same rule, and the same request, which isn't asked for twice while it is under way.
4. **A list that comes whole needs no scroll:** the fields, a node's neighbours. A scroll of such a list changes nothing.
5. **The TUI keeps paging by its selection.** A frontend that keeps its selection in view needn't call the operation.

The anchor is `ScrollAnchor` of `leia-client`'s `…client.session`: the list's id, the selection when the frontend scrolled, and the row.

## Alternatives considered

- **The largest window (1000 rows a side), and the last row selected once "Loading more" shows.** Rejected: the selection still jumps at the bottom, and past 1000 rows the rows in view stay placeholders until something is selected there.
- **A window the frontend names by its offset,** as `scrollCheckOutput` does for a list without a selection (ADR 0146). Rejected for lists with a selection: the slice stays tied to the selection by default, and the row shown reads the same as a selected row for paging.

## Consequences

- `scrollTerms` with `TermsScrollParams` in `leia-protocol`, `TermsModel.scroll` and `TermsSession.scroll` in `leia-client`, the golden `docs/rpc/leia.openrpc.json`.
- The GUI's table asks for a scroll only when the rows in view reach past the window or the "Loading more" row is in view, at most every 0.1 s; its selection moves by keys and clicks alone.
- The search screen takes the same operation for its hits and the regex scan's hits, `scrollSearch` with `SearchScrollParams` (`SearchModel.scrollHits`, `scrollScan`); a scroll to the last hit fetched fetches the next page, and the recall check's rows, whole, ignore it. The documents screen needs none: its lists are whole (ADR 0142 §2, §4 here).
- The analysis screen takes it for the tokens of the selected step, `scrollAnalysis` with `AnalysisScrollParams` (`AnalysisSession.scroll`): its one windowed list, named by its `list` id, since a new analysis or another step is a new list; a scroll of a list no longer shown changes nothing (ADR 0144 §6).
