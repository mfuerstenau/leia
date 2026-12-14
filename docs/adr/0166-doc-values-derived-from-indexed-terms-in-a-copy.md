# ADR 0166 — Doc values derived from indexed terms in a copy

- **Status:** Accepted
- **Date:** 2026-12-14
- **Amends:** ADR 0134 §6 (what a copy carries over), ADR 0147 (the convert window's session)

## Context

Before doc values, Lucene sorted on an indexed field by un-inverting its terms at search time: `FieldCache` in Lucene 2 to 4, `UninvertingReader` in Lucene 5, which then left Lucene for Solr. From Lucene 7, a `SortField` needs doc values of the matching type. Applications whose index came from Lucene 3 or 4 often sorted on such fields: a `NOT_ANALYZED` string, or a `NumericField`.

The converter (ADR 0134) copies only what the source holds. A copy of such an index in Lucene 7 or later therefore no longer sorts the way the application sorted it, and trie-encoded numbers "stay terms" (§6).

`FieldCache`'s un-inversion is simple, and it can be done once, while writing the copy, instead of at every search. Solr's `UninvertDocValuesMergePolicy` does the same during merges. `FieldCache` itself defines what the old sort saw:

- A string field: each document's term. With several terms, the last in term order wins, because `FieldCache` overwrote the earlier ones.
- A number: the decimal text of the term (`Integer.parseInt` and the like), or a trie term of precision step 0 (`NumericUtils`). With several terms, again the last one wins.

There is one trap. From Lucene 9, a field's schema is fixed for the whole index, and `IndexWriter` refuses a document that has a field without the doc values type the index gave it ("cannot change field … to inconsistent doc values type"). If the copy gives an indexed field doc values under its own name, the application's old writer code can no longer add that field. Doc values under a new name leave the field as it was. Documents added later then have no value in the new field, unless the writer adds one.

## Decision

1. **Opt-in for each field.** `planConvert` and `startConvert` take `docValues`, a list of `ConvertDocValues`: the field, a kind (`SORTED`, `INT`, `LONG`, `FLOAT` or `DOUBLE`), and optionally `into`, a new field name to write them under. Without it, the doc values go under the field's own name. Nothing is derived unless asked for.
2. **Derived as `FieldCache` read them.**
   - `SORTED` takes the term's bytes.
   - The numeric kinds decode each term, either trie or decimal text. A trie term's first byte tells which: `0x60` is an int's precision step 0, `0x20` a long's. Decimal text begins with a digit or a sign, so there is no ambiguity.
   - Only precision step 0 counts. Those terms sort first, so the read stops at the first other prefix.
   - `FLOAT` and `DOUBLE` are written as `Float.floatToRawIntBits` and `Double.doubleToRawLongBits`, as `FloatDocValuesField` and `DoubleDocValuesField` write them in Lucene 5 to 10.
   - In a document with several terms, the last in term order wins. A term that isn't a number of the kind is skipped.
   - The `SORTED` dictionary holds only the terms some document keeps, since `CheckIndex` refuses holes in the ordinals.
3. **In the server, without a runtime change.** A decorator over each source segment (`DerivingSegment` in `…server.convert`) changes the field's spec, or adds the new field's. It also serves the derived values from one pass over the field's terms and postings (`TermValues`), when the writer's bridge asks for them. The writers, `FieldUnion` and the runtime interface stay as they are. The decorator holds one field of one segment at a time: a number or a term ordinal per document, plus the terms. That is the memory `FieldCache` took at every open. The pass reports to the job's progress and stops when it is cancelled.
4. **The plan checks and warns.** `ConvertPlan.derivable` lists the fields that can be derived: indexed, with no doc values in any segment. Each comes with its encoding (`TEXT`, `TRIE_INT` or `TRIE_LONG`, from its first term) and its values per document: `SINGLE` or `SEVERAL` from the segments' term statistics, or `UNKNOWN` for a trie field or a segment before Lucene 4, which keeps none.

   Errors:
   - `DOC_VALUES_NOT_INDEXED`: no segment indexes the field.
   - `DOC_VALUES_PRESENT`: the field already has doc values.
   - `DOC_VALUES_NAME_TAKEN`: `into` is a field of the index.
   - `DOC_VALUES_TWICE`: two requests name one field.
   - `DOC_VALUES_KIND`: the kind doesn't fit the encoding, such as `SORTED` on trie terms or `INT` on a long's.

   Warnings, each about the field:
   - `DOC_VALUES_SEVERAL`: documents with several terms keep the last.
   - `DOC_VALUES_UNCHECKED`: the statistics can't tell; the copy counts it.
   - `DOC_VALUES_FIXED_SCHEMA`: for Lucene 9 or later under the field's own name, the writer has to add these doc values to every document with the field, or Lucene refuses the document.
   - `DOC_VALUES_LATER_DOCS`: otherwise, documents added later have no value unless the writer adds one. Under a new name, sorts must also name it.
5. **The outcome counts.** `ConvertResult.docValues` says, for each field written, how many documents got a value, how many had several terms, and how many terms weren't numbers.
6. **Every frontend.**
   - `--convert` takes `--doc-values <FIELD>:<KIND>[:<NAME>]`, repeatable.
   - The convert window's session takes `setConvertDocValues`, which plans anew.
   - The TUI's window of `W` chooses them in a list on Ctrl+V.
   - The GUI's converter has a table of the derivable fields.
7. **Not now.** Points from trie terms (range queries from Lucene 7 need them) are left for later, as are `SORTED_SET` and `SORTED_NUMERIC` for fields with several values, and a collated sort.

## Consequences

- An index from Lucene 2 to 5 whose application sorted with `FieldCache` can be converted to a Lucene that sorts it again, without re-indexing. The application's writer still has to add the same doc values to new documents. The plan says so.
- `planConvert`, `startConvert`, `ConvertPlan` and `ConvertResult` gain components, `ConvertErrorKind` and `ConvertWarningKind` gain values, and there is one more client method. The golden `docs/rpc/leia.openrpc.json` and the GUI's generated types change.
- The runtime interface doesn't change, so no adapter is rewritten.
- The source is still only read, through `SegmentSource` (hard rule 1).
