# ADR 0145 — The commits screen's session: the first that needs no reader

- **Status:** Accepted
- **Date:** 2026-12-02
- **Amends:** ADR 0140 (§2: a session that needs an index but no reader, and its reopen)
- **Revised 2026-12-11** with the merge hints (CO-4): the view's `mergeHints` say what the selected commit's segments suggest, and `segmentMergeHints` what the selected segment does, each a `Message` (ADR 0155 §6). They are measured against the defaults of Lucene's `TieredMergePolicy`, the merge policy of an `IndexWriterConfig` by default: a deleted share above its `deletesPctAllowed` (20 %), of the commit and of a segment, with the soft-deleted documents counted, and more segments than its tiers keep for their sizes, as its `findMerges` counts them, with the floor and the segments per tier of the commit's Lucene (16 MiB from 10.2 on, else 2 MiB; 8 from 10.3 on, else 10). A commit of one segment gets none. The client derives them from the commit that `getCommit` answers whole (`MergeHints`, beside `CommitsViews`), as a pure function of it, so no method and no runtime change; leia only hints and never merges (hard rule 1). The soft-deleted documents count because `TieredMergePolicy` counts those that a retention policy lets go, which leia can't see, and Elasticsearch deletes softly (point 3)
- **Revised 2026-12-11** with the disk usage (CO-5): the view's `diskUsage` and `segmentDiskUsage` are the selected commit's and segment's bytes grouped by what their files hold, a `DiskUsage` with a `DiskShare` per `DiskGroup` (postings, doc values, stored fields, norms, points, KNN vectors, term vectors, deletions, compound files, other), each with its bytes, files, name and share as `Message`s, and notes for what the groups can't say: the segments in compound files, whose parts can't be told apart without reading them, and the files without a size. `DiskUsages` in `…client.commits` tells a file's group by its extension, as the codecs of Lucene 2.4 to 10.6 name them (Lucene 4.0's `_dv.cfs` and `_nrm.cfs` and Lucene 3's separate norms included); a codec it doesn't know is other. Like the merge hints, it comes from what `getCommit` answers: no method, no runtime change. Bytes per field are not this: Lucene has no API for them.

## Context

The commits screen is the sixth screen to become a screen session (ADR 0140), after the overview, the terms (ADR 0141), the documents (ADR 0142), the search (ADR 0143) and the analysis screens (ADR 0144). Its model, `CommitsModel`, holds:
- the commits of each index directory of the open path, read from the directory (ADR 0009, ADR 0021);
- each commit whole once it is selected, with its segments and files;
- the selected index directory, commit and segment;
- the segment the documents screen asked for (ADR 0052);
- a mark, for Backspace after a jump (ADR 0054).

It differs from the screens before it in two ways:
- **It works without a reader.** An index opened without one shows only its commits and its check (ADR 0021). Every session so far fails with `NO_READER` there.
- **Its fetches are plain calls**, `getCommits` and `getCommit`, not jobs.

## Decision

1. **The session.** `CommitsSession` in `…client.commits` holds a `CommitsModel` and performs its fetches on the server. Its view is `CommitsView` in `…protocol.app.commits`, which `CommitsViews` makes. It has nine methods: `startCommitsScreen`, `getCommitsScreen`, and an operation per thing the screen does. Each operation's params carry absolute rows.
2. **It needs an index, not a reader.**
   - `startCommitsScreen` fails with `NO_INDEX_OPEN` without an index, and starts on one opened without a reader.
   - It ends with the index, as the other sessions do.
   - A reopen of an index without a reader has no statistics to take. `ScreenSession.reopenedWithoutReader` tells such a session instead. Before, `Sessions` read the statistics of every reopen, and a session whose read failed ended.
3. **What the view carries, whole.**
   - The shown directory's commits and the `segments_N` files that could not be read: a directory keeps few commits.
   - The selected commit whole, with its segments and files, as `getCommit` answers it whole.
   - The index directories as shown, below the opened path.
   - Each list's state is an enum, with its error (`CommitsListState`).
4. **The jump to the documents is in the view** (ADR 0141 §5). `documents` says where the selected segment's documents are, or why it leads nowhere:
   - `does` says what the jump does;
   - with no reader open, `note` says so;
   - for a segment the open reader doesn't have, such as one merged away since its commit, `note` says that too. The session reads the reader's segments from the statistics, when it starts and after each reopen.

   The frontend makes the jump with the documents screen's `showDocumentsSegment`, as the TUI did through its own check.
5. **The documents screen's jump to a segment is an operation.** `showCommitsSegment` selects the opened commit of an index directory and the segment once that commit is in. Any other operation forgets the segment asked for, as a key did (`movedOn`). A row or index directory out of range is `INVALID_PARAMS`. A segment that the commit doesn't have selects nothing.
6. **Marks.** `markCommits` and `restoreCommits` keep and restore the selection under the frontend's ids, as the documents screen's do (ADR 0142 §8): the last 64, dropped on a reopen. The focus, the details shown and their scroll stay the frontend's.
7. **Reopen.** The session keeps its selection and reads the shown directory's commits again (`readAgain`), with the reader's segments if there is a reader. The selection stays on its commit, or goes to the opened one. Before, the TUI built a new screen and lost the selection.

## Alternatives considered

- **The commits and segments as windows** (ADR 0141). Rejected: a directory keeps few commits, and `getCommit` answers a commit's segments and files whole anyway.
- **The documents jump checked by the frontend,** against the documents screen's segments, as the TUI did. Rejected: every frontend would need that check, and an index without a reader has no documents screen to ask.
- **Starting the session when the screen is first shown.** Rejected: the documents screen's jump to a segment would have to start it first. The session starts with the others when an index opens, and with or without a reader. Its first fetch is one cheap call.

## Consequences

- A frontend over `--rpc` gets the commits screen without a model of its own, also for an index opened without a reader.
- The golden copy of the schema grows by nine methods and their records.
- The TUI's commits screen draws a `CommitsView`. Its fetches, the requests in `App` and the documents check are gone. Its commits session starts after the search screen's, or alone for an index without a reader.
- The check screen's session (next) needs no reader either, and takes the same reopen.
