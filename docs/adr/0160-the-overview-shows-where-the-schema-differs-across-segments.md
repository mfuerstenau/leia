# ADR 0160 — The overview shows where the schema differs across segments

- **Status:** Accepted
- **Date:** 2026-12-11
- **Amends:** ADR 0140 (the overview's session), ADR 0134 (the converter's plan)

## Context

Lucene 9 and later keep one schema per field across an index's segments. Older Lucenes didn't: a field could have positions in one segment and only freqs in the next, norms in some and none in others. The index reads fine with the Lucene that wrote it, but a search behaves differently from one segment to the next. A phrase query matches nothing in a segment without positions. A field without norms in one segment scores its documents as if every value had the same length. The converter (ADR 0134 §4, XC-4) has to unify such a schema and lists every change in its plan, so leia already finds these differences. It only shows them when someone plans a copy.

## Decision

1. **The converter's unification, without a target.** `getSchemaDifferences` (`Methods`) runs `FieldUnion.planSources` over the open index's `SegmentSource`s (`RuntimeIndex.copy()`). It answers the parts of the plan that come from the index alone:
   - its `Change`s, the postings parts and norms that some segments have and others lack;
   - its `PlanError`s, which without a writer can only be the `*_DIFFER(S)` kinds and `TWO_*_FIELDS`;
   - its one warning, `UNSORTED_SEGMENT`.

   A writer's own warnings and its checks against its Lucene (`*_UNSUPPORTED`, `TOO_MANY_*`) are left out. The records are the converter's: `ConvertChange`, `ConvertWarning` and `ConvertError`, so the codes and their words are shared (ADR 0155 §7).
2. **Once per index directory.** A path with several indexes below it (ADR 0021) opens as one reader, whose segments run on across the directories, and segment names repeat between them. The check runs once per directory, over the segments that `stats().indexes()` counts for it, and `IndexSchemaDifferences` names the directory.
3. **A plain call, not a job.** The check reads only each segment's `FieldInfos` and index sort, which the open reader holds in memory: segments × fields, no postings. Like `getTermDocFreqs` (ADR 0159), it is bounded and doesn't block the backend thread for long, so hard rule 7 doesn't call for a job.
4. **The feature `SCHEMA_DIFFERENCES`** comes with `RuntimeIndex.copy()`, which every runtime of leia's own has. A server's Lucene that lacks a class the copy needs (a `LinkageError`) answers `NOT_SUPPORTED`. Without a reader there is no check.
5. **The overview's session asks once per index.** It asks when it starts and after each reopen. A reply to an earlier check is dropped. `NOT_SUPPORTED` shows nothing; another failure shows as the check's error. The client words the findings (`SchemaText`):
   - A field's findings are grouped by what they say, with their segments listed, the first few and then how many more: "freqs, positions, offsets in _0, not in _2".
   - Findings that aren't one field's (two index sorts, unsorted segments, two soft-deletes or parent fields) belong to the index.
   - With several indexes, each finding names its directory, relative to the path opened.
6. **The view carries them.** `OverviewRow.schema` holds the field's findings as `Message`s. `OverviewView.schema` is an `OverviewSchema` with how many fields differ, the index's own findings and the error. It is absent until the check answers, and on a runtime without the feature.
7. **The frontends mark them in the warning's colour.**
   - The overview's statistics say how many fields differ.
   - A field that differs is marked in the fields table.
   - The selected field's findings stand before its top terms.
   - The index's own findings stand with the statistics.

   An index whose segments agree costs no line, which matters at 80×24.

## Consequences

- Every index written by Lucene 9 or later agrees by construction, so the check finds nothing there. It earns its keep on indexes from Lucene 2 to 8.
- A difference is a hint about why searches differ between segments, not an error: the index reads fine.
- The golden `docs/rpc/leia.openrpc.json` gains `getSchemaDifferences`, its three records, `OverviewSchema`, the feature and two components.
- The converter's plan and the overview word a difference alike, from the same records.
