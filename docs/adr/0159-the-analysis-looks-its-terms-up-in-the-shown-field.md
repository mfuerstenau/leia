# ADR 0159 — The analysis looks its terms up in the shown field

- **Status:** Accepted
- **Date:** 2026-12-11
- **Amends:** ADR 0144 (the analysis screen's view)

## Context

A query that finds nothing often comes from analysis. The index was written with one analyzer and the query is analyzed with another: a stemmer that cuts `foxes` to `fox` where the index kept `foxes`, or a field indexed whole that the query tokenizes. The analysis screen (AN-1 to AN-6) shows what an analyzer makes of a text, step by step, but not whether the index holds what it made.

Lucene doesn't record the analyzer an index was written with, so leia can't compare analyzers. It can compare what the analysis makes with what the index holds: the field's term dictionary.

## Decision

1. **A method that looks up terms.** `getTermDocFreqs` (`Methods`) takes a field and up to `GetTermDocFreqsParams.MAX_TERMS` (1000) terms as text. It answers each term's `docFreq` in the order asked, 0 for a term the field doesn't have, deleted documents counted as Lucene counts them. The server seeks each term through the runtime's `Terms.terms(field, term, 1)` and compares the bytes, so no runtime changes. It is bounded like a page of `getTerms`, so it is a plain call, not a job (hard rule 7).
2. **The last step's distinct terms, in the shown field.** After each analysis, and after another index opens or the index is reopened, the analysis screen's session looks up the distinct terms of the last stage. The last stage is what the analyzer makes of the text, so it is what a query would search for. It does this only for a field of the open index and never for the default analyzer. Beyond 1000 distinct terms, only the first are looked up, and the view says the check is partial. A reply to an older lookup is dropped. Each analysis counts as new even if it is alike, so a repeat looks the terms up again. `NOT_SUPPORTED` shows nothing; another failure shows as the check's error, not the analysis's.
3. **The view carries the outcome.**
   - `AnalysisView.inIndex` is an `AnalysisInIndex` with the field, whether the lookup runs, how many terms were looked up, how many are in no document, whether the check is partial, the summary (`client-analysis-in-index`) and the error.
   - `AnalysisTokens.docFreqs` has one count per token of the window, -1 for a term not looked up. It is empty unless the selected step is the last and the lookup answered.
4. **The frontends mark what is missing.** On the last step the tokens get a Docs column with each 0 in the warning's colours, and the summary stands with the tokens. A count of documents is data, so neither frontend formats it by the language.

## Consequences

- A term in no document is a hint, not a verdict. The term may sit only in deleted documents, which count, or in another field.
- The search's query line is not checked; a frontend can analyze the query's text for the field on the analysis screen.
- The golden `docs/rpc/leia.openrpc.json` gains `getTermDocFreqs`, its three records, `AnalysisInIndex` and two components.
- The GUI's tokens table drops Type, then Offsets, when it is too narrow for the term. The token's details show both.
