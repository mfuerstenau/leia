# ADR 0170 — A windowed list sorts whole in the client

- **Status:** Accepted
- **Date:** 2026-12-15
- **Amends:** ADR 0141 §1 (a window is around its selection's place in the order shown), ADR 0153 (a scrolled row is a place in that order)
- **Builds on:** ADR 0140 (screen sessions), ADR 0169 (every titled column sorts)

## Context

ADR 0169 makes every titled column of the GUI's tables sort. A list that comes whole sorts in the table. A list that a session sends as a window around its selection (ADR 0141) cannot, because the frontend holds a hundred rows of it, not the list. Those lists are:
- the terms, the postings and a sorted field's doc values, fetched a page at a time;
- a BKD tree's cells and a leaf's points;
- the HNSW graphs' rows;
- the search's hits, a page at a time, and the regex scan's, which grow while it runs;
- the analysis's tokens.

Lucene keeps terms in term order and postings in document order, so any other order needs the whole list. The search's own sort (SE-3) sorts in Lucene and is a new search; this is not that.

## Decision

1. **The client sorts a list whole.** `…client.session.ListOrder<R>` holds a list's order:
   - a `Comparator` per `ListColumn` that the list shows, with ties broken by the list's own order;
   - `without(column, test)`: rows with no value there, such as a posting without freqs, come last either way;
   - `tree(depth)`: siblings sort under their parent, for the cells and the graphs;
   - `own()`: a column in the list's own order, the hits' rank, which descending turns around.

   It maps a place in the order shown to the row's own index and back (`natural`, `position`).
2. **The model stays in its own order.** Its rows and its selection keep their own indexes, so the paging, the walks and the marks work as before. The session maps what the frontend sends, a row to select or scroll to, from a place in the order shown to the row's own index. The views work in the order shown:
   - the window is the slice around the selection's place, or around the row scrolled to (ADR 0153);
   - the rows are in that order;
   - `selected` is a place in it;
   - `sort` is `ListSort(column, descending, sorting)`.
3. **An incomplete list is loaded whole first.** While it is, the view's `ListSorting` has the rows loaded and the total, where it is known. Before each view (`ViewSession.beforeView`), the session asks the model for the next page through its own paging: `TermsModel.nextPage(column)` or `SearchModel.nextHitsPage()`. It sorts once the list is complete, and sorts again whenever the list's count changes. The hits are complete once the search has no more or reaches its cap (`StartSearchParams.MAX_WINDOW`, 10,000). The regex scan's hits sort as they come, and the tokens are whole already.
4. **A cap.** Past `ListOrder.MAX_ROWS`, 1,000,000 rows, the list is not loaded further. `ListSorting.refused` says why as the message `client-sort-too-many`, and the list keeps its own order.
5. **A new list is in its own order.** Another field, another term, another search or a seek gives a new list id (ADR 0141), and the sort ends with the list. The analysis's steps share one sort: every step's tokens sort alike.
6. **Three methods**, named "order" so that they don't clash with the search's own sort. Each answers its view:
   - `orderTerms(TermsOrderParams(session, TermsColumn column, Optional<ListColumn> by, boolean descending))`, for whichever list `column` shows;
   - `orderSearch(SearchOrderParams(session, SearchList list, by, descending))`;
   - `orderAnalysis(AnalysisOrderParams(session, by, descending))`.

   An empty `by` returns the list to its own order, and that is also how Stop ends a load. A column the list doesn't show is `INVALID_PARAMS`, and so is the recall check, whose rows are whole and sorted by the frontend.
7. **The columns,** one enum for every list, `ListColumn`:

   | List | Columns |
   |---|---|
   | terms | `TERM`, `DOC_FREQ`, `TOTAL_TERM_FREQ` |
   | postings | `DOC`, `FREQ` |
   | a sorted field's doc values | `VALUE`, `SEGMENTS` |
   | a BKD tree's cells | `CELL`, `POINTS` |
   | a leaf's points | `DOC`, `VALUE` |
   | the HNSW graphs | `NODE` |
   | hits | `RANK`, `DOC`, `SCORE`, `SORT_VALUES`, `MATCHES` |
   | the regex scan | `DOC`, `FIELD`, `VALUE` |
   | tokens | `POSITION`, `TERM`, `DOCS`, `OFFSETS`, `TYPE` |

   A sorted hit list carries `ranks`, each hit's rank in the search, which the `#` column shows.
8. **The GUI** maps each table's columns to its list's (`list_sort.rs`). It sends a header's sort and Stop to the `order*` method of the screen, and shows the view's sort as the table's arrow and its `ListSorting` as the sorting row. A refused sort shows no arrow.

## Consequences

- Sorting the terms of a big field loads them all into the client, page by page, up to the cap. That is the price of any order but Lucene's. The load runs on the client's thread between views, never on the backend's, and every page is an ordinary `getTerms`.
- The TUI keeps every list in its own order: the sort is optional in the records. Sorting in the TUI is a task of its own.
- The documents screen's walk (`[`/`]`) steps through the postings in document order, whatever order the terms screen shows them in.
- The overview's and the documents' fields sort in their models (ADR 0169 §7), as before.

## Alternatives considered

- **Each load as a client job, with a negative id and `cancelJob`,** as first planned. The pages are the session's own fetches, which a job would only wrap. An order with no column stops the load and needs no id.
- **Sorting in the server.** It would need an order per list in every runtime. The terms come in term order from each runtime, and the client already pages them.
- **Sorting only the window in the frontend.** It sorts a hundred rows of a list and calls that the list's order.
