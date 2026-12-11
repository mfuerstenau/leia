# ADR 0163 — A term in no document, and the one the document holds like it

- **Status:** Accepted
- **Date:** 2026-12-11
- **Amends:** ADR 0162 §4.3 (the fields rebuilt) and §5 (the hints of a term in no document)

## Context

ADR 0162 rebuilds the document's terms only in the fields of the leaves whose terms some document holds, and of the patterns. A term in no document therefore gets `TERM_NOWHERE` alone: "No document has Lamp in title: the index may be analyzed otherwise."

When the query isn't analyzed as the index was, the commonest cause of such a term, the document often holds the term as the index wrote it. Term mode `title:Lamp`, explained on a document whose title is "Lamp sport small", is a miss because the index holds `lamp`. ADR 0162 never looks, so it never says so. Its jump to the terms screen doesn't show it either: the terms list forward from the term sought, and `lamp` sorts before `Lamp`'s place.

## Decision

1. **The rebuild covers the fields of every leaf with terms**, those of the terms in no document included, besides the patterns' fields. One `startReconstruct`, capped at 1,000,000 terms, as before.
2. **A term in no document keeps `TERM_NOWHERE`**, with its jump to the term on the terms screen. Right after it comes a `TERM_LIKE` when the document holds a term like it, with its jump to the field on the documents screen. Both are shown: the first says that no document can match, the second what this document holds instead.
3. **Only two likenesses count for a term in no document:** the same but for case or accents, and the term as a word inside a longer term (a field indexed whole). A shared start, ADR 0162's stem likeness, doesn't count. Too many terms share a start with one that no document holds: `lampshade` and `lampzzz` would both look like `lamp`. A term that other documents hold keeps all three likenesses.
4. **When the document holds no terms in the field**, a term in no document gives `TERM_NOWHERE` and then `FIELD_EMPTY`, not `FIELD_EMPTY` alone.
5. **When the field's rebuild was cut**, a term in no document gives `TERM_NOWHERE` alone, without `NOT_CHECKED`.

## Consequences

- A query whose terms are in no document now rebuilds the document's terms in their fields, where before it needed no rebuild.
- No record, method or message changes: `TERM_LIKE`, its texts and its jump are ADR 0162's. Both frontends show the second hint as they show any other.
