# ADR 0141 — A view's long lists come as windows, and a session keeps marks by the frontend's ids

- **Status:** Accepted
- **Date:** 2026-11-30
- **Amended by:** ADR 0142 (§3: a document's rows and its selected row's details are whole), ADR 0143 (§3: the recall check's rows are whole), ADR 0146 (§1: the check's output, a list without a selection, scrolls by an operation), ADR 0153 (§1: a list with a selection scrolls by an operation too, apart from its selection), ADR 0170 (§1: a window is around its selection's place in the order shown, where a list is sorted)
- **Amends:** ADR 0140 §3 (what a view carries of a long list), ADR 0053 (the terms screen's marks live in its session)

## Context

The terms screen is the second screen to become a screen session (ADR 0140). Its lists grow without bound. Terms and postings are fetched 100 at a time while the selection walks down, a BKD tree's cells a level at a time, and an HNSW level's nodes a page at a time. ADR 0140 §3 says a view is self-contained and every operation answers it. A view with every term fetched so far would send, over `--rpc`, thousands of terms with each arrow key.

The terms screen is also entered from other screens: a term from the overview or the documents screen, a graph node from the documents screen. The documents screen's `]` and `[` step through a term's postings. Backspace returns to the place a jump left (ADR 0053). There, `App` kept a `TermsModel.Mark` of the model's own objects. A frontend in another process can't hold those objects.

## Decision

1. **Windows.** A session's start takes `window`, the number of rows a frontend shows of a list. The default is 100, the range 1 to 1000. A view carries each long list as a slice around its selection:
   - the slice runs from `max(0, selected − window)` to `min(size, selected + window + 1)`;
   - with it come its `offset`, its `size` (the rows loaded or visible, which `End` and the scroll bar need), the absolute `selected`, and a `list` id.

   A frontend whose scroll keeps the selection in view, as the TUI's tables do, always has every row it draws. Selections and operations stay absolute.
2. **List ids.** `list` changes when a list is replaced by another, such as the terms of another field, a seek or another term's postings. It stays when a page is appended. A frontend keys its scroll on it. A list that a mark brings back has its old id, so its scroll is where it was.
3. **Short lists are whole.** A view carries a list whole when its length is bounded by the index's structure, not by how far the user paged: a node's neighbours (at most M per level), and the segments of a tree or graph.
4. **Marks by the frontend's id.** `mark<Screen>(session, mark)` keeps the session's place under an id that the frontend chooses. The frontend therefore needs no answer before it jumps. `restore<Screen>(session, mark)` shows that place again, and fetches what is still missing. An unknown mark changes nothing. A session keeps its last 64 marks, and a reopen of the index drops them, as the back stack's marks were dropped before.
5. **Where a selection leads, the view says.** A jump to another screen stays the frontend's, since the other screen is. The view says where the selection leads, so that the frontend needs no rule of its own:
   - the document it points at;
   - the term a search would look for;
   - the field an export would write;
   - what Enter does on the focused column.

## Alternatives considered

- **Every row loaded, in each view.** Rejected: the view grows with the user's paging, and so does every answer.
- **A window the frontend scrolls with operations of its own,** such as `scrollTerms(offset)`. Rejected: the scroll is the frontend's, and a window around the selection covers it without an operation.
- **Marks with ids the session hands out.** Rejected: the TUI marks the place as it jumps, and would have to hold the jump until the answer came.
- **Marks as records on the wire,** the whole place written out. Rejected: it carries every list loaded, which windows avoid.

## Consequences

- The terms session's view stays about `2 × window` rows per list, whatever was paged.
- The TUI's terms screen keys its scroll states on the slices' list ids, and turns the absolute scroll into the slice's offset when it draws.
- The documents and search screens, with their hits and rows, follow the same rules when they move.
