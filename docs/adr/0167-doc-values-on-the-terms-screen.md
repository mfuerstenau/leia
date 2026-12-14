# ADR 0167 — Doc values on the terms screen: browsed, counted, and compared with the terms

- **Status:** Accepted
- **Date:** 2026-12-14
- **Amends:** ADR 0007 and ADR 0164 (the terms screen's lists), ADR 0140 and ADR 0141 (the terms screen's session and its windows), ADR 0143 (the search screen's hand-offs)

## Context

leia shows doc values one document at a time (DO-1, decoded by DO-3), and searches them (SE-6). No view shows a field's doc values as a whole. That matters because a field's doc values often differ from its indexed terms of the same name:

- an application keeps a sort key apart from what it indexes: lowercased, a collation key, a padded number;
- Solr's `SortableTextField` indexes analyzed terms and keeps the raw text, cut, as doc values;
- `SORTED_SET` drops a document's duplicates, and a trie field has terms of coarser precisions besides its values;
- doc values may have been written for some documents only.

The terms screen shows one view per field and kind: the terms and postings (TE-1 to TE-5), the BKD tree (TE-6, ADR 0041) and the HNSW graphs (TE-7, ADR 0085).

## Decision

1. **A fourth kind of row, `DOC_VALUES`**, for every field with doc values, after the field's other rows.
2. **TE-8: the values of a `SORTED` or `SORTED_SET` field**, distinct, in byte order across the segments, page by page with seek and the values before a sought one, as `getTerms` lists terms (ADR 0164). Each value says in how many segments it is. A runtime merges its segments' sorted dictionaries forward from `from` (`support.SortedMerge`), reading only what a page needs; it never builds an `OrdinalMap`, whose cost grows with all the values. A value hands its documents to the search screen in doc-values mode (SE-6): the view carries the selected value's search, which a frontend runs with the search screen's `searchDocValues`, so no search method is new.
3. **TE-9: the doc values counted**, a job of one pass over the live documents: the documents with a value, those with several, and the values in all; the most frequent values with their documents; for numbers, also the smallest and largest and the distinct values, counted up to 2^20 and then marked as cut; for `BINARY`, the shortest and longest value. It works for every type. A numeric value stays raw on the wire and is decoded as DO-3 decodes it.
4. **TE-10: the doc values against the terms**, a job in the server that walks the field's terms and its sorted doc values side by side in byte order, both read a page at a time through the runtime: the values in both, those only in the doc values, and those only in the terms, each counted, with the first of each side. It needs no pass over the documents, so it is cheap where the documents are many. It also checks both ways, the commonest cases of a sort key apart: for up to 10,000 of the values only in the doc values, how many are a term once lowercased (the terms normalized, the raw text kept to sort by), and for up to 10,000 of the terms only in the terms, how many are a value once lowercased (the sort key lowercased, the text indexed as written), each lowercased with `Locale.ROOT` from strict UTF-8 and looked up on the other side. The client words it as one summary: the same, no terms, the terms lowercased, the doc values lowercased, some of either (the side with more of them), or different.
5. **The runtime interface gains a group, `DocValuesBrowse`** (`values`, `stats`), and `API_VERSION` goes to 33. Lucene 5, 7, 9 and 10 have it, each through its own Lucene's API (Lucene 10's in its adapter, not in `leia-core`); Lucene 3 has no doc values. The counts per value merge across segments through `support.DocValuesTally`.
6. **The client's operations** are the terms screen session's: `countTermsDocValues`, `compareTermsDocValues`, `cancelTermsDocValues` (the selected field's jobs, by the session rather than by a job's id) and `numberTermsDocValues` (how the numbers read, shared by the doc values rows). One count and one comparison per field run at a time.
7. **Keys:** the TUI's `s` counts (`c` closes the index), `=` compares, `t` cycles the number format, `/` seeks, Enter or `g s` searches a value, and Esc stops what runs. The GUI's Count is Ctrl+A, as the overview's, and Compare Ctrl+K, as the search's check.
8. **Later, not here:** which documents' doc values differ from their terms (one pass over each segment's postings), and numeric doc values against points or trie terms.

## Consequences

- The terms screen's session holds the doc values' window, stats and comparison per field, each job one at a time, dropped on a reopen.
- Every runtime but Lucene 3's changes, and with them the adapters that `leia.jar` embeds.
- Both frontends show the new rows; the TUI's new keys fit 80×24 in every bundled language.
