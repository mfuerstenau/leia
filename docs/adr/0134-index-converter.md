# ADR 0134 — The index converter: a copy in a newer Lucene, written once

- **Status:** Accepted
- **Date:** 2026-11-29
- **Amends:** hard rule 1 in `AGENTS.md` (read-only), ADR 0034 (the read-only TUI), ADR 0071 (the server reads every index through a runtime)

## Context

Lucene reads the indexes of its own major and the one before. To bring an index of Lucene 2.x to Lucene 10, `IndexUpgrader` has to run once per major (3, 4, 5, …, 10), each with that Lucene's jars, and every run rewrites the whole index. leia already holds a reader for every generation (the runtimes lucene3, lucene5, lucene7, lucene9 and lucene10, ADR 0044, and the servers of `--server`, ADR 0090), each in a class loader of its own (ADR 0073).

`IndexWriter.addIndexes(CodecReader...)` takes any `CodecReader`, whatever wrote the data: the merger reads the fields, postings, norms, doc values, points, vectors, stored fields and term vectors through the reader's producers and writes them in the writer's codec. A `CodecReader` of the target Lucene, built on what the source runtime reads, therefore converts a segment from any generation into the target's in one step, without analysis.

Writing breaks hard rule 1, which forbids an `IndexWriter` anywhere in leia.

## Decision

1. **Hard rule 1 gets one exception, the converter.** It opens an `IndexWriter` only in the target runtime's class loader and only on a new folder, or an empty one, that lies outside every open index folder and contains none. The source is read through `RuntimeIndex` as before; no lock and no file is written in it. Everything else in leia stays read-only, and Luke's `[write]` features stay out of scope.
2. **The runtime interface carries the data between the loaders (interface 29).** The loaders share only `…runtime` and the JDK (ADR 0073). On the reader side, `RuntimeIndex.copy()` gives a `SegmentSource` per segment: the field specs, the terms with cursors over their postings (freqs, positions, offsets, payloads), norms, doc values, points, vectors, stored fields, term vectors, live docs, the index sort as a structure, and the soft-deletes and parent fields. All of these are JDK types, read forward. On the writer side, `LuceneRuntime.writer()` gives a `Writer` that plans and writes. Every runtime is a source; lucene5, lucene7, lucene9 and lucene10 are targets. A server of `--server` is a source through the adapter it wraps.
3. **A bridge per target.** Each target runtime has a `CodecReader` over a `SegmentSource`, written against its own Lucene's codec API (5.5, 7.7, 9.12, 10). The writer opens the folder with `OpenMode.CREATE` and the target's default codec. By default it calls `addIndexes` once per source segment, in order, with `NoMergePolicy`, so segments and document order stay; optionally it merges everything into one segment. It ends with one `commit` carrying the source's commit user data. The reader reports the target's major as the created version: every byte is written anew by the target's codec.
4. **The schema is unified before writing.** Lucene 9 and later refuse a field whose schema differs between segments. The plan takes the common minimum of the index options and drops norms if one segment omits them. A conflict of doc values type or point and vector dimensions is an error. Every change is reported before the start.
5. **Norms are recomputed across the change of encoding.** From a source before Lucene 7 to a target from 7 on, norms change from `byte315(1/√length)` to `intToByte4(length)`. The length per document is the sum of the freqs of the field's terms in it, from one pass over the field's postings. Overlapping tokens, such as synonyms, count, where Lucene's default `discountOverlaps` leaves them out: telling them apart needs every position of the field in memory. Otherwise norms are copied. Index-time boosts folded into old norms are lost; the plan says so.
6. **What isn't carried is reported, not hidden.** The plan warns that:
   - deleted documents are dropped, so document numbers change;
   - trie-encoded numeric terms of Lucene 2 to 5 stay terms;
   - completion fields and other per-field formats become the target's default postings;
   - a vector field's HNSW graph is built anew with the target's default parameters and no quantization.
7. **A job, like every long operation (ADR 0005).** The methods are `planConvert`, `startConvert`, `getConvert` and `cancelJob`. A failed or cancelled conversion removes what it wrote; without a commit there is never a half index. An open path with several indexes below it (ADR 0021) is `NOT_SUPPORTED` for now.
8. **Two ways to start one.** `W` on the TUI's overview opens a window: the folder (typed as in the open prompt, with Tab's list of the names that match; by default `<index>-<runtime>` beside the index), the target runtime (`Ctrl+T`), the segments (`Ctrl+S`), the norms (`Ctrl+N`), the plan's changes and warnings, then the job; once the copy is written, Enter opens it in place of the index, as `o` would. `leia --convert <DIR> --to <FOLDER> INDEX_PATH` converts unattended and prints its progress. MCP mode has no tool for it.
9. **Each target is a port of the bridge to its Lucene's codec API.** Lucene 10 and 9.12 differ in their vectors and the skip index; 7.7 has no impacts, no vectors and intersects points; 5.5 reads doc values and norms by document, so its bridge reads a field into memory, one at a time. Lucene 9.12's and 5.5's `CheckIndex` want a norm for every document with postings, which every source gives.

## Consequences

- An index of any Lucene that leia reads becomes, in one pass, an index created by Lucene 5.5, 7.7, 9.12 or 10, which that Lucene and the next major read.
- The interface grows by a reader and a writer group; every runtime implements the reader, four the writer. A runtime built for interface 28 is refused and rewritten (ADR 0044, ADR 0098).
- The original index is never written to. A test compares the SHA-256 and the time of every source file before and after a conversion.
- Tests convert every test index to every target it may go to, open the result through leia's own runtime, compare it with the source and check it.
