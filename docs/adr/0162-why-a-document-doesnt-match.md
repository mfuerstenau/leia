# ADR 0162 — Why a document doesn't match

- **Status:** Accepted
- **Date:** 2026-12-11
- **Amends:** ADR 0143 (the search screen's session), ADR 0161 (the explanation in the view)
- **Amended by:** ADR 0163 (a term in no document: its field rebuilt, and the term the document holds like it)

## Context

SE-10 explains any document for the search shown. For a document that doesn't match, Lucene's explanation says that it doesn't, and little more: `no matching term`, `no match on required clause (body:lamp)`. The usual causes are things leia can already see:

- a term in no document of the field, because the index was analyzed otherwise;
- a document that holds `Lamp` or `lamps` where the query asks for `lamp`;
- a field that isn't indexed, or is misspelled;
- a phrase whose terms the document holds apart.

The methods to see them exist:

- `getTermDocFreqs` (ADR 0159) for the query's terms in their fields;
- the document's terms in a field, rebuilt from its term vector or the postings (`startReconstruct`, ADR 0029);
- the fields' flags, which the search screen's model has (OV-2).

What is missing is the query's terms per field. The query's text, as Lucene writes it, isn't enough: `toString` escapes neither terms nor field names, writes synonyms and boosts in forms that vary across Lucene 3 to 10, and a term with a space or a colon reads as two.

## Decision

1. **The query's terms come from the runtime.**
   - `Search.queryTerms(ParsedQuery)` (runtime interface 32) answers the query's leaves:
     - each with its field and kind;
     - its terms;
     - its text as Lucene writes it;
     - whether it is required: every clause above it is MUST or FILTER, or an optional clause of a boolean without required ones that needs each of its optional ones (one alone, or as many as its minimum).
   - The leaves come depth first in the query's order. A boolean is walked through its clauses in every runtime, since Lucene 9 and 10 visit its clauses through sets without order.
   - The kinds:
     - `TERM`: one term; a synonym group gives a leaf per term, each optional.
     - `PHRASE`: the terms of a phrase in order. A multi-phrase gives a `TERM` leaf per term, each optional.
     - `PATTERN`: a wildcard, prefix, fuzzy, regexp or range query, with its text and no terms.
   - Left out: what lies under MUST_NOT, points, doc values, KNN vectors and anything a runtime doesn't know.
   - The parsed query is visited, not the rewritten one, so a pattern isn't expanded and the index isn't read.
   - Each runtime walks the query classes its parsers make. Below a query it doesn't know, Lucene 9 and 10 visit it (`Query.visit`); Lucene 3, 5 and 7, which have no visitor, give no leaves.
   - `getQueryTerms` (`Methods`) answers them for a `SearchQuery`, a term as text. A term that isn't UTF-8 leaves its leaf out. It is a plain call, since nothing is read (hard rule 7).
2. **When it runs.**
   - Only for an explanation that doesn't match.
   - Only for the shown one, not the pinned one (ADR 0161).
   - Only in the classic, standard and term modes: a More-Like-This miss lacks every term it chose, and doc values and KNN have no terms.
   - It runs by itself, once the explanation is in, as the session's work. A new explanation, another search, a mode change, the index's reopen and the session's close drop it, and cancel its rebuild.
3. **Which leaves are looked at.**
   - At most 32, in the leaves' order.
   - The required ones the document lacks are the cause. Only when it lacks none are the optional ones looked at.
   - Beyond 32, a hint says how many were not.
4. **The steps.**
   1. The fields: each leaf's field against the index's fields.
   2. `getTermDocFreqs` per field, for the terms of the leaves.
   3. The document's terms in the indexed fields of the leaves whose terms are in some document, and of the patterns: one `startReconstruct` over those fields. It reads a field's term vector where the document has one, and the postings otherwise. It is cancelled once its `total` exceeds 1,000,000 terms; the fields are then not checked.
   4. The hints, from all the above. The client composes them (`WhyNot`), with no server method of its own.
5. **The hints,** in this order per leaf, each a `Message` with its field, its term and a jump:

   | Kind | When | Jump |
   |---|---|---|
   | `NO_FIELD` | the index has no such field; names a field of the same name but for case, if there is one | none |
   | `NOT_INDEXED` | the field has no postings: only stored values, doc values, points or vectors | none |
   | `NO_POSITIONS` | a phrase over a field indexed without positions | none |
   | `TERM_NOWHERE` | the term is in no document of the field | the term on the terms screen (TE-1), where its neighbours show |
   | `TERM_LIKE` | the document lacks the term but holds one like it (below) | the field on the documents screen (DO-1) |
   | `TERM_LACKING` | the document lacks the term, which other documents hold | the field on the documents screen |
   | `PHRASE_APART` | the document holds every term of the phrase, though not as the phrase | the field on the documents screen |
   | `FIELD_EMPTY` | the document holds no terms in the field | the field on the documents screen |
   | `NOT_CHECKED` | the rebuild was too large, or there were more than 32 leaves | none |

   A term is like the one asked for, in this order, at most 3 per term:
   - **the same but for case or accents**: an analyzer that doesn't lowercase or fold;
   - **the term as a word inside a longer term**: a field indexed whole;
   - **a shared prefix** of at least 3 characters and at least the shorter term's length less 3, compared ignoring case and accents: a stemmer that differs, such as `lamps` and `lamp`.
6. **The view carries them.**
   - `SearchExplain.whyNot` is a `SearchWhyNot`. It has:
     - whether it runs;
     - the rebuild's progress;
     - the hints, as `SearchHint`s: the `Message`, the kind, the field, the term and the jump;
     - the error.
   - A frontend jumps with the methods it has:
     - to a term: `showTermsField` and `seekTerms`;
     - to a field of the document: the documents screen's hand-off (`SearchHandOff`, `DOCUMENT`) and `seekDocumentsField`.
   - A hint's words count documents and terms for people, formatted by the language.

## Consequences

- A hint is a likely cause, not a verdict. A term in no document may be in deleted ones only, which count. A term like another may be a coincidence.
- Nested booleans are read by their top: a leaf is required only when every clause above it is. A minimum-should-match inside a clause isn't weighed.
- A phrase over a field without positions usually fails the search itself, before any explanation. Its hint shows where only the document's segment lacks them.
- A deleted document, a point range, a doc values query and a KNN search get no hints.
- MCP's `explain` tool is unchanged; it may use `getQueryTerms` later.
- The golden `docs/rpc/leia.openrpc.json` gains `getQueryTerms`, its records, `SearchWhyNot`, `SearchHint`, their enums and a component of `SearchExplain`. The runtimes' adapters are rebuilt for interface 32.
