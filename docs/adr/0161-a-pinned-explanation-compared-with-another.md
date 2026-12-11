# ADR 0161 — A pinned explanation, compared with another

- **Status:** Accepted
- **Date:** 2026-12-11
- **Amends:** ADR 0143 (the search screen's session)

## Context

SE-10 explains any document for the search shown, one at a time. Asking why document A outranks document B means reading two explanation trees and comparing them by hand, clause by clause. Each tree is Lucene's `Explanation`: a root whose details are the query's top-level clauses when the query is a boolean one, each clause with its own tree below.

## Decision

1. **The pin is the client's.** The search screen's session keeps one pinned explanation beside the shown one. `pinSearchExplain` pins the shown explanation once it is in, matching or not; on the pinned document again, or with nothing to pin, it unpins. `unpinSearchExplain` unpins. The server is unchanged: `startExplain` already explains any document (SE-10).
2. **When the pin goes.**
   - When another search is submitted, and when the hits are forgotten (a mode change, a cancel of the first page).
   - When the index is reopened or closed, since the session's model is made anew.
   - `markSearch` and `restoreSearch` keep it with the rest of the screen.
3. **What is compared.** Once the pinned and the shown explanation are both in and of different documents, the view has a comparison: each document's score, the difference, and a row per top-level clause.
   - **The clauses** are the root's details when the root combines clauses: `sum of:`, `max of:` and `max plus … of:`, a failed boolean's `Failure to meet condition(s) …`, `Failure to match minimum number …` and `No matching clauses`, and, before Lucene 7, a `product of:` over a `sum of:` and `coord(…)`, whose clauses are the sum's. Otherwise the root is the one clause.
   - **A clause's label:**
     - `weight(Q in N) …` and Lucene 3's `fieldWeight(Q in N) …` give `Q`;
     - `no match on required clause (Q)`, `no match on optional clause (Q)` and `match on prohibited clause (Q)` give `Q`;
     - `match on required clause, product of:` gives the label of its clause, the last detail;
     - anything else gives its description, without ` in N` and a trailing `, result of:` or `, product of:`.
   - **Matching.** Rows are matched by label, in the pinned explanation's order, then the shown one's new labels. A clause that doesn't match on a side has no value there. A row with a value on one side only is one-sided, and a row with none is left out. Clauses with the same label on one side are added up.
4. **Values are data.** The scores and values are Lucene's, as the explanation writes them. The difference is `pinned − shown`, computed in decimal from those texts, with a `+` when positive, and a missing value counts as 0. Neither frontend formats them by the language.
5. **The frontends.**
   - The TUI: `P` pins or unpins. The details panel shows the scores and the difference, the clause table, then both trees, side by side where each gets 40 columns, else one under the other.
   - The GUI: Pin and Unpin in the explanation's head, Ctrl+Shift+P (Ctrl+Shift+X is the Jars place's), and a pin mark on the pinned document's row among the hits. A Compare section holds the scores, the clause table and the two trees, folded to their clauses. The details pane starts at half the page while a comparison shows, until its divider is dragged, and the trees stand side by side where it is 560 px wide, else one above the other.

## Consequences

- The comparison is by top-level clause only. A difference deeper down, such as two documents' field lengths for the same term, shows in the trees, which stand side by side.
- A clause whose label differs between a match and a non-match, such as a boosted term (`title:lamp` against `(title:lamp)^2.0`), matches on one side only; its value still tells.
- The golden `docs/rpc/leia.openrpc.json` gains `pinSearchExplain`, `unpinSearchExplain`, `SearchComparison`, `SearchClauseComparison` and two components of `SearchView`.
