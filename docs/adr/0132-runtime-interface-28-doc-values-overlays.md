# ADR 0132 — Runtime interface 28: the doc values overlays of a segment

- **Status:** Accepted
- **Date:** 2026-11-28
- **Amends:** ADR 0069 (the runtime interface; `Commits.Segment` and the protocol's `Segment` gain two components)

## Context

Lucene 10.6 writes `segments_N` format 11 (leia reads it since `0bc13be2`). Its new part is a per-segment, per-field list of doc values overlays: a numeric or binary doc values update can go into a small overlay file instead of rewriting the field's whole doc values file. `SegmentCommitInfo.getDocValuesOverlays()` maps a field number to the generations of its files, the base file first as `-1` (checked with a probe on 10.6.0: `{1: [-1, 4, 2, 1], 2: [-1, 3]}` after three updates of one field and one of another). A writer writes none unless `IndexWriterConfig.setMaxDocValuesOverlays` is above 0, which is not the default, so most indexes will show none.

The commits screen showed a segment's `docValuesGen` and nothing of the overlays, so an index with them looked like one without.

## Decision

1. **A summary of two numbers per segment**: `overlayFields`, the fields that have overlays, and `overlayLayers`, the overlays of those fields together, not counting each field's base file. Both are plain `int`s, 0 without (like `softDelCount`), in `leia-core`'s `CommitDetails.Segment`, the runtime interface's `Commits.Segment` and the protocol's `Segment` (required, hard rule 3).
2. **Runtime interface 28** (`LuceneRuntime.API_VERSION`): `Commits.Segment` has the two components at its end. The existing constructors stay, with 0 and 0, so the runtimes for Lucene 3 to 9 compile as they were; only `Lucene10Commits` passes real values. A runtime built for interface 27 is refused (ADR 0044) and `leia.jar` rewrites its own adapters (ADR 0098).
3. **The commits screen** adds ` · overlays 2 fields, 4 layers` to a segment's generations line when the segment's Lucene is 10.6 or later: `overlays –` if it has none, so that a reader sees the feature exists, and nothing for an older segment, which can't have any.
4. **A Lucene before 10.6 answers 0 and 0.** With `--server`, leia-core runs on the server's own Lucene (ADR 0090), which can be 10.2; there `SegmentCommitInfo.getDocValuesOverlays()` doesn't exist, and `CommitReader` catches the `NoSuchMethodError` the way `PresetAnalyzers` guards newer analysis APIs. `Server10BackendTest` (fake server on 10.2.2) reads a commit to keep it so.
5. **No per-field list.** Which field has which layers needs the field number mapped to a name through the segment's field infos, a record of its own through every layer, and a place on the screen. The summary answers the question that comes first, whether a segment has overlays at all; per field can follow if someone needs it.

## Consequences

- An index that Lucene 10.6 wrote with overlays shows them on the commits screen; the numbers come from `SegmentCommitInfo`, so a server on Lucene 10.6 or later shows them too.
- `docs/runtimes.md` has a row for it: recorded from 10.6, nothing before.
- Tests: `CommitsTest` (leia-core, a writer with `setMaxDocValuesOverlays(4)`), `CommitHandlersTest` (through the handler), and the TUI's `CommitsTest`.
