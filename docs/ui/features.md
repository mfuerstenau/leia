# Feature inventory

Every capability of leia's interactive UI, grouped by what it needs rather than by the screen the TUI shows it on. It is the base for designing a UI: a feature can only be offered once its preconditions hold, and a feature whose *input* is another feature's selection must be reachable from it. How to read it: [`README.md`](README.md).

Sources: `Methods` and `AppMethods` in `leia-protocol` (the methods), `Feature` (the flags), `ErrorCode` (what fails without a precondition), ADR 0140 to ADR 0151 (the sessions), `docs/runtimes.md` (the flags per runtime).

## 1. The state ladder

| State | Holds when | Fails without it |
|---|---|---|
| **S0** App running | Always: the backend has started. No runtime, no index. | — |
| **S1** Runtime loaded | At least one runtime folder of `runtimes/` is loaded (`getRuntimes`). Which one matters: an index needs the runtime of its version, analysis needs any runtime with analysis, a converted copy needs the target's. | `MISSING_RUNTIME`, `NOT_SUPPORTED` |
| **SX** Extensions loaded | Jars of `--jar`, `addJars` or the default `jars` folder, or a server of `--server`. Optional: they add analysis components, codecs and formats. An index written with a codec of its own opens and reads only with them. | `MISSING_CODEC`, `INVALID_ANALYZER` |
| **S2** Index open, without a reader | An index is open through `openIndex` with `noReader`, or its runtime isn't loaded. Its flags are `COMMITS` and `CHECK_INDEX`, and `CHECK_LEVELS` and `CHECK_THREADS` if its runtime has them. | `NO_INDEX_OPEN` |
| **S3** Index open, with a reader | An index is open through the runtime of its version (S1, perhaps SX). It has the flags that runtime reports, some of them only if a field holds the data (§2). Everything of S2 works too. | `NO_READER`, `NOT_SUPPORTED` |

```mermaid
graph LR
    S0[S0 App running] --> S1[S1 Runtime loaded]
    S0 --> SX[SX Extensions loaded]
    S0 -->|open without a reader,<br/>no runtime needed| S2[S2 Index open, no reader]
    S1 -->|open with the runtime<br/>of the index's version| S3[S3 Index open, with a reader]
    SX -.->|codecs of its own| S3
    S3 -->|includes| S2
```

Some things the client keeps across indexes, so that they belong to S0 rather than to an index: the recent paths, the `Directory` chosen last, the analysis and its analyzer (AN), the log level, the mirror chosen last, and the theme.

## 2. Kinds of precondition

- **state**: one of S0, S1, SX, S2, S3.
- **flag**: a `Feature` that `openIndex` reports for the open index. The flags of a runtime are listed in `docs/runtimes.md`.
- **data**: what the index must hold, beyond the flag: a field with points, with KNN vectors, with doc values, with term vectors, with positions. A runtime reports `POINTS`, `DOC_VALUES` and `KNN_VECTORS` only if some field has them, but a feature still needs *the chosen* field to have them.
- **input**: a selection that another feature supplies: a field, a term, a posting, a document, a search hit, a segment, a query. The ID names the feature that supplies it. An input with "or" can come from any of them, or be typed.

## 3. The entries

Format of an entry:

> **ID Name**: what it does.
> - Requires: state · flag · data · input
> - Methods: server methods; session operations
> - Notes: a job, a lifetime, anything that shapes the design

### 3.1 The shell (SH), S0

The frame around every feature: what has to be there before any index is open.

**SH-1 About**: leia's name, version and build, the Java in use, the runtimes' states and the notices.
- Requires: S0
- Methods: `version`, `getRuntimes`
- Notes: the place that says why an index opens only without a reader (a runtime missing, incomplete or refused).

**SH-2 Navigation**: a menu of the features, each enabled only once its state and flags hold.
- Requires: S0. Each target's own preconditions decide whether it is enabled.
- Methods: none. The open index's `features` (from `openIndex`, or the open window's view) decide.
- Notes: the TUI has the `g` menu and a key per screen. A design has to show what is missing for a disabled feature: an index, a reader, a runtime, a flag or data.

**SH-3 Keys and help**: the keys or actions of what is shown.
- Requires: S0
- Methods: none (frontend only).
- Notes: the key names follow the language (SH-9), such as Strg for Ctrl under `de`.

**SH-4 Theme**: the colours, chosen and kept for the next start.
- Requires: S0
- Methods: none (frontend only, the `theme` file of the config folder).
- Notes: the GUI's Appearance popup also chooses the renderer, the wgpu backend to prefer from the next start, and shows the one in use; in a Windows Remote Desktop session, Automatic takes DX12 or OpenGL, since Vulkan flickers there.

**SH-5 Log**: leia's log records, from a level on, followed as they come, and copied whole.
- Requires: S0
- Methods: `startLogWindow`, `getLogWindow`, `setLogLevel`, `scrollLog`, `copyLog`
- Notes: needs no index and outlives each. The level chosen is kept for the next window (ADR 0151). The GUI also has a Connection source, its own log of the leia it talks to: the command line, the connections made and ended, what ssh asked, and the script's or ssh's stderr (SH-11, ADR 0157).

**SH-6 Background jobs**: the progress of long work, its cancel, and the notifications that a view changed.
- Requires: S0
- Methods: `cancelJob`, `closeSession`; the notification `sessionChanged`
- Notes: every scan, search, check, export, install and copy is a job (hard rule 7). The sessions poll their own jobs, and the frontend only refetches the view after `sessionChanged`. A design needs a place for running work, such as a status line or a jobs list, since several can run at once: a term scan, an export and an install.

**SH-7 Errors and hints**: an expected failure shown with its reason and what to do about it.
- Requires: S0
- Methods: every method's `ErrorCode` (with the name in `data.error` over `--rpc`)
- Notes: the TUI words the hints with its own keys (`ErrorHints`), for example "open without a reader" after `MISSING_RUNTIME`. The headline is the frontend's, in its language and keyed by the `ErrorCode`, and the server's English text is the detail below it (ADR 0155 §7). In a view, a failure is the message `client-failure`, whose arguments give the headline's key, the detail, the code and its number, so a frontend can show the headline as a title and the detail alone below it.

**SH-8 Path completion**: a typed path completed on the client's machine.
- Requires: S0
- Methods: `completePath`
- Notes: used by the TUI's OP-3, EX-1, XC-1, XC-2 and XC-4. The GUI has the browser instead (SH-10).

**SH-9 Language**: the language of the texts, chosen and kept for the next start (ADR 0155).
- Requires: S0
- Methods: `getLanguages`, `setLanguage`
- Notes:
  - The TUI cycles the languages with `N` on the start screen, as `T` cycles the themes, and fits 80×24 in every bundled language. The GUI has a Language section in its Appearance popup, which switches at once.
  - The choice is kept in the `language` file of the config folder, which both frontends share. `--lang` and `LEIA_LANG` choose for one run.
  - A switch renders the views again from their messages, without fetching them. A text already shown, such as a toast, keeps its language.
  - The languages are `en`, `de` and the user's own from `locales/` in the config folders, which `leia --write-language <code>` starts from English's files. A broken file is named, as a broken theme is: once on the TUI's start screen, and in the GUI's About, which lists every file left out.

**SH-12 Update check**: a newer release of leia, looked for at start if the user chose so, and shown quietly (ADR 0171).
- Requires: S0
- Methods: `getUpdateCheck`, `setUpdateCheck`; the notification `updateFound`
- Notes:
  - Asked once, on the first start of the TUI or the GUI, while `update-check` in the config folder holds no choice; either answer is saved, Esc saves nothing. The TUI switches it with `U` on the start screen, the GUI in its Settings popup.
  - One GET of GitHub's latest release per run, with leia's version as the User-Agent and nothing else; no retry, and no failure shows; `leia.log` has the outcome at INFO either way (newer, up to date, or failed and why).
  - A newer release shows as `↑ leia <version>` at the right of the TUI's tab line and on its start screen, and as a badge in the GUI's title bar that opens the release page; both Abouts name it. In remote mode the host's leia checks.

**SH-10 Browse paths**: the folders of the client's machine listed, to choose a folder, a file to read or a file to write, and a folder made where something is written (ADR 0156).
- Requires: S0
- Methods: `listDirectory`, `createDirectory`
- Notes: used by the GUI's OP-3, EX-1, XC-1, XC-2 and XC-4, where the TUI completes (SH-8). No folder is made in an index folder of the open index. The GUI's browser lists leia's machine, wherever leia runs; the TUI has none. Choosing a folder, it shows the folder's files too, faded and never chosen, and says when the folder is an index's. A path that is no path, or whose root isn't there, such as a UNC share that can't be reached, says why instead of listing the home; a UNC share listed is a root of its own. A double click takes the desktop's time between its clicks. Where it lists this computer, the GUI opens the system's file dialog instead, unless Appearance chooses leia's own or the desktop has none (ADR 0168). In remote mode (SH-11) it says which machine it lists, and an export to this computer, or the ssh key, browses the GUI's own machine, where the GUI answers `listDirectory` and `createDirectory` itself (ADR 0158).

**SH-11 Remote mode**: leia on another machine, over the system's ssh, as if it were local: the GUI connects, answers ssh's questions, switches, and goes back to a local leia (ADR 0157).
- Requires: S0, and ssh with a leia on the host
- Methods: `version` (the probe, through ssh), `listDirectory` (leia's home, for `~`); then every method, on the remote leia
- Notes:
  - GUI only: `leia-gui` runs `ssh … <destination> "<command> --rpc"`, and is ssh's askpass, so the host's key, a password or a passphrase are asked in dialogs. No answer is logged or kept. A key file of the GUI's machine may be named, or chosen in the path browser (SH-10) over that machine, which ssh gets as `-i` and tries alone.
  - One leia at a time. The GUI connects beside the local leia and switches once the remote one answers. A failed or cancelled attempt changes nothing. Disconnect starts a local leia again.
  - Everything is the host's: its indexes, paths (SH-10), runtimes, jars, history and language (SH-9). The title bar says `Remote · <host>`, and About says where leia runs.
  - But for two things (ADR 0158): an export (XC-1, XC-2) goes to this computer or to the host, this computer first; and the converter (XC-4) is blocked, with Disconnect, as it would write a copy of the index on the host.
  - The Log (SH-5) has a Connection source: the GUI's own record of the connection and ssh's lines.
  - leia doesn't change: `--rpc` over ssh's stdio, ended by the end of stdin.

**SH-12 Every list sorts**: any table sorts by any of its titled columns, ascending, then descending, the selection kept on its row (ADR 0169, ADR 0170).
- Requires: the table's own entry
- Methods: a list that comes whole sorts in the frontend; the overview's and the documents' fields through `sortOverview` and `arrangeDocuments`; a windowed list through `orderTerms` (the terms, postings, doc values, a BKD tree's cells and a leaf's points, the HNSW graphs), `orderSearch` (the hits, the regex scan) and `orderAnalysis` (the tokens)
- Notes:
  - GUI only for now: a header's click, or Alt+S for the next titled column and Alt+Shift+S around, while the table has the focus. The TUI keeps each list in its own order, but for its fields' `s`.
  - A windowed list is loaded whole in the client first, page by page, with the rows loaded on its last row and Stop, which returns it to its own order. Past 1,000,000 rows it is refused, and says so. The hits go as far as a search goes, 10,000.
  - A new list is in its own order: another field, term, search or step, or a seek. The analysis's steps share their sort. Sorted, the hits' `#` is each hit's rank in the search.
  - Apart from the search's own sort (SE-3), which is Lucene's and a new search.

### 3.2 Runtimes (RT), S0

leia ships no Lucene. Without runtimes, indexes open only without a reader (S2), so this group is what gets a new install to S1.

**RT-1 Runtime states**: every runtime leia knows, with its Lucene, where it was loaded from, or why it isn't: missing, incomplete, refused as outdated, or needing a restart.
- Requires: S0
- Methods: `getRuntimes`; `startRuntimesWindow`, `getRuntimesWindow`
- Notes: the runtimes window needs no index and outlives each (ADR 0148).

**RT-2 Install plan**: for each runtime, the jars to download and those already there, the unused files of `runtimes/`, and the mirrors in order.
- Requires: S0, leia run from `leia.jar` with a writable `runtimes/` (else `CANNOT_INSTALL`)
- Methods: `planRuntimes` (the window plans by itself)
- Notes: the plan hashes the jars that are there, so it takes a moment.

**RT-3 Install runtimes**: download the checked runtimes from a local cache or a mirror, check each jar, and load them.
- Requires: S0 · input: RT-2 (the rows checked)
- Methods: `startInstall`, `getInstall`; `toggleRuntimesRow`, `checkRuntimesSection`, `installRuntimes`, `cancelRuntimesInstall`
- Notes: a client job, one at a time across windows. Leaving leia waits for it, so that no unfinished file is left. The view's hint says what to do next without a frontend's keys, which the frontend adds, and each frontend words the outcome from `outcome.runtimes` (ADR 0155 §6).

**RT-4 Mirrors**: choose the mirror downloads begin with, and after a failed download retry from another, skip the runtime, or stop.
- Requires: S0 · input: RT-2 (the mirrors); for a retry, a failed download of RT-3
- Methods: `useMirror`, `answerInstall`; `useRuntimesMirror`, `answerRuntimesRetry`
- Notes: the mirror chosen is kept for the next start.

**RT-5 Load runtimes in place**: load the runtime folders that are now complete, without a restart.
- Requires: S0
- Methods: `loadRuntimes` (the install does it by itself)
- Notes: Lucene 10's runtime loads only while no jars are loaded (SX); otherwise its state is `RESTART`. An open index keeps the runtime it was opened with, so it must be opened again to gain a reader; the view says so with `reopen`.

**RT-6 Remove unused files**: the jars, unfinished downloads and folders of `runtimes/` that no runtime lists, removed with an install or alone.
- Requires: S0 · input: RT-2 (the unused files)
- Methods: `toggleRuntimesRow`, `checkRuntimesSection`, `installRuntimes`
- Notes: a newer leia's runtime folder is offered unchecked (ADR 0133).

### 3.3 Extensions (EX), S0

**EX-1 Add jars**: load jars with analysis components, codecs or formats, as `--jar` does at startup.
- Requires: S0
- Methods: `addJars`
- Notes: they make SX. Loading them stops Lucene 10's runtime from loading in place afterwards (RT-5). The analysis components are fetched again (AN-1).

**EX-2 Loaded jars**: the jars loaded, in order, and what each added.
- Requires: S0
- Methods: `getJars`

### 3.4 Opening an index (OP)

**OP-1 Recent paths**: the paths opened before, newest first, kept between starts, and forgotten one at a time or all at once.
- Requires: S0
- Methods: `getHistory`, `addHistory`; `browseOpenHistory`, `clearOpenHistory`, `forgetOpenPath`

**OP-2 Open options**: the `Directory` to open through (`fs`, `mmap`, `nio`) and whether to open a reader.
- Requires: S0
- Methods: `setOpenOptions`
- Notes: the `Directory` chosen last is kept for the next window.

**OP-3 Open an index**: open a path, which is one index or a folder with indexes below it, and make it the open index.
- Requires: S0. With a reader: S1, the runtime of the index's version, and SX for a codec of its own. Without one: nothing more · input: a path typed (SH-8) or OP-1, options OP-2
- Methods: `openIndex`, `getIndexStats`; `startOpenWindow`, `getOpenWindow`, `openIndexPath`
- Notes: this is the step from S0 to S2 or S3. A failure says whether opening without a reader may help. Opening replaces the open index, and every session tied to an index ends. The open window survives its own open (ADR 0150). The GUI then shows the index's overview, or its commits without a reader (issue #3); its Open place keeps the Opened card with Reopen, Close and Open another index.

**OP-4 Reopen**: open the latest commit of the open index again, if it changed.
- Requires: S3 · flag `REOPEN`
- Methods: `reopenIndex`
- Notes: the sessions follow the new commit, and the marks (MK-1) are dropped.

**OP-5 Close**: close the open index and stop its jobs.
- Requires: S2
- Methods: `closeIndex`

### 3.5 Analysis (AN)

Analysis works without an index. An index only adds its fields and their auto stop words. The analysis and its analyzer are the client's: they outlive the index, and search analyzes its queries with them (ADR 0144).

**AN-1 Analysis components**: the char filters, tokenizers and token filters an analyzer can be built from.
- Requires: S1 (the first loaded runtime with analysis); SX adds components
- Methods: `getAnalysisComponents`; `startAnalysisScreen`, `getAnalysisScreen`
- Notes: fetched again after EX-1 or RT-5.

**AN-2 Analyze a text**: what an analyzer makes of a text, step by step: the text after each char filter, and the tokens with their attributes after the tokenizer and each token filter.
- Requires: S1 · input: a text, an analyzer (the default, AN-3 or AN-4)
- Methods: `analyze`; `submitAnalysis`, `repeatAnalysis`, `selectAnalysisStep`, `selectAnalysisToken`, `scrollAnalysis`
- Notes: the tokens come as a window around the selected token, or the one scrolled to (ADR 0153).

**AN-3 Custom analyzer**: build an analyzer from components with their parameters, try it, and keep it as the field's, and so the search's.
- Requires: S1 · input: AN-1
- Methods: `tryAnalysisAnalyzer`, `dropAnalysisFieldAnalyzer`
- Notes: an analyzer the server refuses stays unkept, and the view says why (`tried`).

**AN-4 Analyze for a field**: analyze with the analyzer of an indexed field of the open index, or the one AN-3 gave it.
- Requires: S3 · input: a field of OV-2
- Methods: `setAnalysisField`

**AN-5 Auto stop words**: find the terms that occur in more documents than a threshold, as Lucene's `QueryAutoStopWordAnalyzer` does, and analyze with them as stop words.
- Requires: S3 · flag `AUTO_STOP_WORDS` · input: fields of OV-2, a threshold
- Methods: `startAutoStopWords`, `getAutoStopWords`; `startAnalysisStopWords`, `stopAnalysisStopWords`, `clearAnalysisStopWords`
- Notes: a job.

**AN-6 Analyze a document's value**: analyze a stored value of a document for its field, if the index indexes it, else for the shown field.
- Requires: S3 · input: a value of DO-2
- Methods: `analyzeAnalysisValue`
- Notes: a value longer than the server takes is cut, and the view says so.

**AN-7 Terms in the field**: whether the terms the analysis made are in the shown field: how many documents hold each term of the last step, and how many terms none holds, a hint that the index was analyzed otherwise (ADR 0159).
- Requires: S3 · flag `TERMS` · input: AN-4, AN-2
- Methods: `getTermDocFreqs`; none of its own on the screen: the session looks the terms up after each analysis and index change (`inIndex`, the tokens' `docFreqs`)
- Notes: the last step's distinct terms, at most 1000. Deleted documents count. Never for the default analyzer.

### 3.6 Commits (CO), S2

**CO-1 Commits**: the commits of each index directory of the open path, newest first, read anew on request.
- Requires: S2 · flag `COMMITS`
- Methods: `getCommits`; `startCommitsScreen`, `getCommitsScreen`, `selectCommitsIndex`, `selectCommit`, `readCommitsAgain`
- Notes: the first session that needs no reader (ADR 0145). An index whose runtime isn't loaded says here which runtime is missing.

**CO-2 Commit details**: one commit whole: its segments with their codec, formats, diagnostics and attributes, and its files.
- Notes: above the segments' table, a bar of the segments by size, in the table's order, each one's deleted share (`delCount` of `maxDoc`) shaded at its end and the selected one marked; a segment without a size the narrowest, and no bar without sizes. In the TUI a line of blocks that follows the cursor; in the GUI a bar that a click selects from, its size and deletions under the pointer.
- Requires: S2 · flag `COMMITS` · SX for a codec of its own (`MISSING_CODEC`) · input: a commit of CO-1
- Methods: `getCommit`; `selectCommitSegment`

**CO-3 A segment of the documents' commit**: select the segment a document lies in.
- Requires: S3 · input: a document of DO-1
- Methods: `showCommitsSegment`

**CO-4 Merge hints**: what the selected commit's segments suggest, measured against the defaults of Lucene's `TieredMergePolicy`: a deleted share above the 20 % it allows, of the commit and of each segment, soft deletes counted, and more segments than its tiers keep for their sizes. Only hints: leia never merges.
- Requires: S2 · flag `COMMITS` · input: a commit of CO-1
- Methods: none; the view's `mergeHints` and `segmentMergeHints`, which the client derives from `getCommit`
- Notes: a commit of one segment gets none. The commit's in its details, a segment's under its deletions. The GUI also shows their count under the segments' bar, which a click turns to the commit's details.

**CO-5 Disk usage by structure**: the selected commit's bytes and the selected segment's, grouped by what their files hold (postings, doc values, stored fields, norms, points, KNN vectors, term vectors, deletions, compound files, other), each group's size and share.
- Requires: S2 · flag `COMMITS` · input: a commit of CO-1
- Methods: none; the view's `diskUsage` and `segmentDiskUsage`, which the client derives from `getCommit`'s files
- Notes: a compound file's parts can't be told apart, so its bytes are a group of their own, and a note says how many segments are in one. A file without a size is left out and noted. Not bytes per field, which Lucene has no API for.

### 3.7 Check (CH), S2

**CH-1 Check targets**: the indexes of the open path with the segments of their latest commits, each marked to be checked or not.
- Requires: S2 · flag `CHECK_INDEX`
- Methods: `getCheckTargets`; `startCheckScreen`, `getCheckScreen`, `toggleCheck`, `toggleCheckAll`, `listCheckTargetsAgain`

**CH-2 Check settings**: the level of the check and the threads it runs on.
- Requires: S2 · flag `CHECK_LEVELS` for the level, `CHECK_THREADS` for the threads
- Methods: `setCheckLevel`, `setCheckThreads`

**CH-3 Run a check**: check the marked targets, or everything, with Lucene's `CheckIndex`, and show its output as it comes and its outcome per target.
- Requires: S2 · flag `CHECK_INDEX` · input: CH-1, CH-2
- Methods: `startCheckIndex`, `getCheckIndex`; `runCheck`, `cancelCheck`, `scrollCheckOutput`
- Notes: a job. Nothing is written.

### 3.8 Overview (OV), S3

**OV-1 Index statistics**: the open commit and the index's size: documents, deletions, segments, the runtime that reads it, and its version.
- Requires: S3 · flag `INDEX_STATS`
- Methods: `getIndexStats`; `startOverview`, `getOverview`

**OV-2 Fields**: every field with its flags (indexed, stored, doc values, points, vectors, term vectors, norms) and counts, sortable by each column (SH-12).
- Requires: S3 · flag `INDEX_STATS`
- Methods: `getIndexStats`; `selectOverviewField`, `sortOverview`
- Notes: the source of the *field* input of most features below.

**OV-3 Term counts and top terms**: count a field's terms and find the N with the highest document frequency. Several fields are scanned one at a time, the others queued.
- Requires: S3 · flag `TOP_TERMS` · data: a field with postings · input: fields of OV-2, N
- Methods: `startFieldTermScan`, `getFieldTermScan`; `scanOverviewFields`, `selectOverviewTerm`, `setOverviewTopN`, `cancelOverview`
- Notes: a job per field. A selected top term is input for SE-5 and TE-1.

**OV-4 Stored fields**: which fields the documents store values in, and how many documents do, from the stored fields of every segment.
- Requires: S3 · flag `STORED_FIELDS`
- Methods: `startStoredFieldsScan`, `getStoredFieldsScan`; `scanOverviewStoredFields`, `cancelOverview`
- Notes: a job, cached by segment id across starts (ADR 0113). Its outcome is input for SE-4 and DO-7.

**OV-5 Schema across segments**: where a field's schema differs between the segments of each index directory, as an index of Lucene 8 or older may have it and Lucene 9 refuses it: postings parts and norms that some segments lack, doc values, points or vectors of two shapes, and the index's own differences, such as two index sorts or unsorted segments (ADR 0160).
- Requires: S3 · flag `SCHEMA_DIFFERENCES`
- Methods: `getSchemaDifferences`; none of its own on the screen: the overview's session checks on start and after each reopen (the view's `schema`, each row's `schema`)
- Notes: the converter's unification (XC-4) without a target, worded with its codes. A plain call: it reads only the segments' field infos. With several indexes, each segment is named with its folder.

### 3.9 Terms and the index structures (TE), S3

**TE-1 Terms of a field**: the terms of a field in term order, page by page.
- Requires: S3 · flag `TERMS` · data: a field with postings · input: a field of OV-2, or a term of OV-3
- Methods: `getTerms`; `startTermsScreen`, `getTermsScreen`, `selectTermsRow`, `focusTerms`, `showTermsField`

**TE-2 Seek a term**: show a field's terms from a typed term on, the 10 terms before it above (ADR 0164).
- Requires: S3 · flag `TERMS` · input: TE-1, a text
- Methods: `getTerms` with `before`; `seekTerms`
- Notes: the selection on the first term from the typed one on. Another screen's term (`showTermsField`) lists the same way; if no document has it, the focus stays on the terms around it and a note says so.

**TE-3 Postings**: the documents that contain a term, deleted ones included, page by page, stepping from one to the next.
- Requires: S3 · flag `POSTINGS` · input: a term of TE-1
- Methods: `getPostings`; `selectTermsRow`, `stepTermsPosting`
- Notes: a posting is input for DO-8 and TE-5.

**TE-4 Postings through a filter**: mark the postings that a document filter matches, or show only those.
- Requires: S3 · flag `FILTER` · input: TE-3, a filter of DO-7
- Methods: `getPostings`; `filterTerms`

**TE-5 Positions**: where a term occurs in a document, with offsets and payloads where they were indexed.
- Requires: S3 · flag `POSITIONS` · data: positions in the field · input: a posting of TE-3
- Methods: `getPositions`; `showDocumentsHit`

**TE-6 Point tree**: the BKD tree of a point field: its range, each segment's root cell, the cells below, and a leaf's points.
- Requires: S3 · flag `POINTS` · data: a point field · input: a field of OV-2
- Methods: `getPointTree`, `getPointCell`; `openTermsRow`
- Notes: a point is input for DO-8.

**TE-7 HNSW graphs**: the graph of a vector field per segment and level, a node's neighbours with their scores, and a walk from node to node.
- Requires: S3 · flags `KNN_VECTORS`, `KNN_GRAPH` · data: a vector field whose format has a graph · input: a field of OV-2, or a document of DO-1
- Methods: `getKnnGraph`, `getKnnGraphNodes`, `getKnnGraphNode`; `openTermsRow`, `walkBackTerms`, `showTermsNode`
- Notes: a node is input for DO-8.

**TE-8 Doc values of a field**: the distinct values of a `SORTED` or `SORTED_SET` field in byte order across its segments, page by page with seek, each with the segments it is in (ADR 0167).
- Requires: S3 · flag `DOC_VALUES` · data: a field with sorted doc values · input: a field of OV-2
- Methods: `getDocValues`; `showTermsField` with `DOC_VALUES`, `seekTerms`, `scrollTerms`
- Notes: a value is input for SE-6. A runtime without the doc values as a whole (Lucene 3) answers `NOT_SUPPORTED`.

**TE-9 Doc values counted**: one pass over a field's doc values of any type: the documents with a value, those with several, the values, the distinct ones and the most frequent; for numbers the smallest and largest, in the number format of DO-3; for binary values their lengths.
- Requires: S3 · flag `DOC_VALUES` · data: a field with doc values · input: the row of TE-8, or a numeric or binary field's
- Methods: `startDocValuesStats`, `getDocValuesStats`; `countTermsDocValues`, `numberTermsDocValues`, `cancelTermsDocValues`
- Notes: a job. The distinct numbers are counted up to 2^20, then marked as cut.

**TE-10 Doc values against terms**: a sorted field's doc values and its terms walked side by side: how many values are in both, only in the doc values and only in the terms, the first of each side, and whether what is in one side only is in the other once lowercased, either way round.
- Requires: S3 · flags `DOC_VALUES`, `TERMS` · data: a field with sorted doc values · input: the row of TE-8
- Methods: `startDocValuesComparison`, `getDocValuesComparison`; `compareTermsDocValues`, `cancelTermsDocValues`
- Notes: a job, without a pass over the documents. Why it matters: a sort key kept apart (lowercased, a collation key) or a field whose doc values were written for some documents only.

### 3.10 Documents (DO), S3

**DO-1 A document**: what a document holds in every field: its norm, stored values (cut when long), doc values, and whether it has a term vector; deleted documents too.
- Requires: S3 · flag `DOCUMENTS` · input: a document id typed, or DO-6, DO-8, SE-1
- Methods: `getDocument`; `startDocumentsScreen`, `getDocumentsScreen`, `showDocument`, `selectDocumentsRow`, `seekDocumentsField`, `arrangeDocuments`

**DO-2 A stored value whole**: one stored value, however long, to view or copy.
- Requires: S3 · flag `STORED_VALUES` · input: a value of DO-1
- Methods: `getStoredValue`
- Notes: the viewer walks the documents as DO-6 does, on its field: past the field's last or first value to the next or previous document, which may have nothing in the field. In the GUI, a double click on a field opens it, and its text, in every mode, is selected by the pointer or Ctrl+A and copied by Ctrl+C.

**DO-3 Value decoding**: the raw numbers of doc values and the bytes of points decoded as numbers, dates and the like, with the encoding the stored values confirm.
- Requires: S0 (the decoding is the client's) · data: doc values or points in the field · input: DO-1
- Methods: `formatValues`; `arrangeDocuments`

**DO-4 Term vector**: a document's term vector for a field, with positions, offsets and payloads as far as they were stored.
- Requires: S3 · flag `TERM_VECTORS` · data: a term vector in the field · input: a field of DO-1
- Methods: `getTermVector`; `openDocumentsRow`

**DO-5 Rebuild a field**: the terms and points a document was indexed with, from its term vector or the postings of its segment.
- Requires: S3 · flag `RECONSTRUCT` · data: postings or points in the field · input: a field of DO-1
- Methods: `startReconstruct`, `getReconstruct`; `rebuildDocumentsField`, `cancelDocuments`
- Notes: a job.

**DO-6 Walk the documents**: step to the previous or next document, within a pinned segment, or through a filter's matches; step from segment to segment.
- Requires: S3 · flag `DOCUMENTS` · input: DO-1; a filter of DO-7; a segment of OV-1 or CO-2
- Methods: `stepFilter`; `stepDocument`, `stepDocumentsSegment`, `pinDocumentsSegment`, `showDocumentsSegment`
- Notes: the walk can also follow the postings of TE-3 or the hits of SE-1 (DO-8). Every step also works from the value viewer of DO-2.

**DO-7 Document filter**: the documents that match a query, to walk and to mark postings by.
- Requires: S3 · flag `FILTER` · input: a query (typed, in SE-1's syntax), or SE-13, or the documents that store a field (OV-4)
- Methods: `startFilter`, `getFilter`, `stepFilter`, `releaseFilter`; `filterDocuments`, `clearDocumentsFilter`, `cancelDocuments`
- Notes: a job. One filter at a time; it ends with its index or a reopen.

**DO-8 A document from elsewhere**: a document shown with what led to it: a posting's term and its positions, a point's or vector's field, or a search hit's matches marked.
- Requires: S3 · flag `DOCUMENTS`; `HIGHLIGHT` for a hit's matches · input: a posting of TE-3, a point of TE-6, a node of TE-7, or a hit of SE-1
- Methods: `showDocumentsHit`, `showDocumentsPoint`, `showDocumentsSearchHit`, `viewDocumentsMatches`

### 3.11 Search (SE), S3

The search has a mode per kind of query, each enabled by its flags. A query is analyzed with the client's analysis (AN-3).

**SE-1 Search**: run a query and page through its hits with their stored fields, the total (exact or a lower bound), and the query as Lucene rewrote it.
- Requires: S3 · flag per mode: `CLASSIC_SEARCH` (classic), `STANDARD_SEARCH` (standard), `TERM_SEARCH` (term), `MORE_LIKE_THIS` (like, like text), `DOC_VALUES_SEARCH` with data doc values (doc values), `KNN_VECTORS` with data vectors (KNN), `STORED_SCAN` (regex, SE-12) · input: a query line, a field for the term, doc values and KNN modes (OV-2), the analyzer (AN-3)
- Methods: `startSearch`, `getSearch`; `startSearchScreen`, `getSearchScreen`, `submitSearch`, `setSearchMode`, `setSearchField`, `setSearchOptions`, `selectSearchRow`, `openSearchRow`, `stepSearchHit`, `cancelSearch`
- Notes: a job. A hit is input for DO-1, DO-8, SE-10 and SE-11.

**SE-2 Parser options**: the options of the classic and standard parsers, such as the default operator, wildcards, fuzzy settings, dates and the point fields.
- Requires: S3 · flag `CLASSIC_SEARCH` or `STANDARD_SEARCH`
- Methods: `setSearchParser`

**SE-3 Scoring and sort**: the similarity (BM25 with its parameters, classic) and a sort of up to two levels.
- Requires: S3 · flag `SCORING` · data: doc values of the sort's type for a sort field
- Methods: `setSearchScoring`, `reverseSearchSort`

**SE-4 Hit fields**: which stored fields each hit shows, optionally only those that documents store.
- Requires: S3 · input: OV-2; OV-4 for only the stored ones
- Methods: `setSearchHitFields`, `setSearchStoredFields`

**SE-5 Search a term**: exactly one term of a field.
- Requires: S3 · flag `TERM_SEARCH` · input: a top term of OV-3, or typed
- Methods: `searchTerm`

**SE-6 Search doc values**: one value, several, or a range of a field's doc values.
- Requires: S3 · flags `DOC_VALUES`, `DOC_VALUES_SEARCH` · data: doc values in the field · input: a value of DO-1 or TE-8, or typed
- Methods: `searchDocValues`

**SE-7 More like this**: documents like a document or a text, with its settings (fields, frequencies, lengths).
- Requires: S3 · flag `MORE_LIKE_THIS` · input: a document of DO-1, or a text
- Methods: `searchLike`, `setSearchLike`

**SE-8 Nearest vectors**: the documents whose vectors are nearest to a document's or a typed vector, approximate or exact, with k and a filter.
- Requires: S3 · flag `KNN_VECTORS` · data: a vector field · input: a document of DO-1 with a vector, or a typed vector
- Methods: `searchNearest`

**SE-9 Recall check**: approximate KNN search against exact, for the line's target or a sample of documents, with the documents it missed.
- Requires: S3 · flag `KNN_VECTORS` · input: SE-8's settings
- Methods: `startKnnRecall`, `getKnnRecall`; `checkSearchRecall`
- Notes: a job.

**SE-10 Explain**: how a document scores for the query, or why it doesn't match.
- Requires: S3 · flag `EXPLAIN` · input: a hit of SE-1, or any document by its id against the search shown (SE-1), typed or the one DO-1 shows (its jump `EXPLAIN`, while the search shows a search)
- Methods: `startExplain`, `getExplain`; `explainSearchHit`, `explainSearchDocument`
- Notes: a job. A document asked for by its id says whether it is a hit, with its rank, doesn't match, or matches beyond the hits fetched; it shows until the selection moves or another search is shown. The GUI folds the explanation's tree: the parts that match open, those that don't folded with how many parts they hide, Expand all and Collapse all.

**SE-14 Explanations compared**: why one document outranks another: an explanation pinned and compared with the one shown, each score, the difference, and a row per top-level clause of the query (ADR 0161).
- Requires: S3 · flag `EXPLAIN` · input: two explanations of SE-10 for the search shown, of different documents
- Methods: `pinSearchExplain`, `unpinSearchExplain`; the view's `pinned` and `comparison`
- Notes: the client's: no job of its own. The clauses are matched by their queries; one that matches on one side only is marked. The pin goes with another search, a mode change and the index. The TUI's `P`, the trees side by side from 83 columns; the GUI's pin in the explanation's head (Ctrl+Shift+P), the trees side by side on a wide details pane.

**SE-15 Why not**: why an explained document doesn't match: the likely causes, from the query's terms, the index's fields, the documents of each term and the document's own terms (ADR 0162, ADR 0163, ADR 0164).
- Requires: S3 · flag `EXPLAIN` · input: an explanation of SE-10 that doesn't match, in the classic, standard or term mode; the shown one, not the pinned one
- Methods: `getQueryTerms`, `getTermDocFreqs`, `startReconstruct`, `getReconstruct`; the view's `explain.whyNot`
- Notes: the client's, after the explanation: the query's leaves (at most 32), their terms looked up, then one rebuild of the document's terms in their fields, cancelled past 1,000,000 terms. A hint names a missing or unindexed field, a phrase without positions, a term in no document (and beside it, the one the document holds but for case or accents, or as a word of a longer term), a term the document lacks with those like it (case or accents, a word of a longer term, a shared start) or without, a phrase whose terms are there apart, a field the document has no terms in, or what wasn't checked. A term's hint leads to it on the terms (TE-1), the others to the document's field (DO-1). The TUI's `g t` and `g d`, with `[`/`]` marking the hint they follow where several lead somewhere (ADR 0164); the GUI's Terms and Document links. Esc or Cancel stops it.

**SE-11 Highlight**: the passages of the hits, and every match of the query in a stored value.
- Requires: S3 · flag `HIGHLIGHT` · input: SE-1
- Methods: `startHighlight`, `getHighlight`; `setSearchOptions`, `viewSearchHit`
- Notes: a job. Its matches are shown in DO-8.

**SE-12 Regex scan**: a regular expression over the stored values of every document, its hits coming in as it runs.
- Requires: S3 · flag `STORED_SCAN` · input: a pattern, optionally a field
- Methods: `startStoredScan`, `getStoredScan`; `submitSearch` (the regex mode)
- Notes: a job. The documents that store none of its fields are skipped through OV-4's cache.

**SE-13 Results as a filter**: hand the matching documents, or those the regex is found in, to the documents as a filter.
- Requires: S3 · flag `FILTER` · input: SE-1 or SE-12
- Methods: `filterSearchDocuments`
- Notes: becomes DO-7.

### 3.12 Export and convert (XC), S3

**XC-1 Export terms**: write a field's terms with their document frequency to a file.
- Requires: S3 · flag `EXPORT_TERMS` · input: a field of OV-2 or TE-1, a file (SH-8)
- Methods: `startExportTerms`, `getExportTerms`; `startExportWindow`, `getExportWindow`, `setExportOptions`, `writeExport`; `streamExport`, `readExport` (to a frontend on another machine)
- Notes: a job. The file can't lie in an index folder, and an existing one asks first. The window lives until the export ends (ADR 0149). In remote mode (SH-11), the GUI writes it to this computer by default: leia streams it into a file of its own, which the GUI fetches a part at a time (ADR 0158).

**XC-2 Export a document**: write a document as JSON: every stored value whole, its term vectors, and optionally the terms and points it was indexed with.
- Requires: S3 · flag `DOCUMENTS`; `RECONSTRUCT` for the indexed terms · input: a document of DO-1, a file (SH-8)
- Methods: `startDocumentExport`, `getDocumentExport`; `startExportWindow`, `setExportOptions`, `writeExport`; `streamExport`, `readExport` (to a frontend on another machine)
- Notes: a client job. In remote mode, to this computer as XC-1 is.

**XC-3 Copy a document**: the same JSON, to the clipboard.
- Requires: as XC-2, without the file
- Methods: `copyExport`

**XC-4 Convert a copy**: write a copy of the open index with a newer runtime into a new, empty folder, with its plan first: the schema's changes, what isn't carried over, and the errors that stop it. Doc values can be derived from the terms of fields that have none, for the sorts that old Lucene ran on terms, each `SORTED` or `NUMERIC` under its own name or another, with the documents that had several terms counted (ADR 0166).
- Requires: S3 · S1 for the target runtime, no older than the index's newest segment · an open path with one index · input: a target runtime, the options (segments, norms), the doc values to derive, a folder outside every index folder (SH-8)
- Methods: `planConvert`, `startConvert`, `getConvert`; `startConvertWindow`, `getConvertWindow`, `chooseConvertTarget`, `setConvertOptions`, `setConvertDocValues`, `writeConvertCopy`, `stopConvertCopy`, `backConvertWindow`
- Notes: a job. The only place leia writes an index (hard rule 1). A failure or cancel removes what it wrote. Also `--convert` on the command line. The GUI's needs a leia on this computer: in remote mode (SH-11) the place is blocked, with Disconnect (ADR 0158).

### 3.13 Marks (MK)

**MK-1 Marks**: keep where a view is, such as its selection and position, under an id, and come back to it later.
- Requires: S2 for the commits, S3 for the terms, documents and search · input: the view marked
- Methods: `markTerms`, `restoreTerms`, `markDocuments`, `restoreDocuments`, `markSearch`, `restoreSearch`, `markCommits`, `restoreCommits`
- Notes: the last 64 per view, dropped on a reopen (ADR 0053, ADR 0054). The TUI uses them for going back after a jump.

## 4. Dependency overview

The groups and their states, with the *input* dependencies between them. An arrow means "supplies input to". The states of §1 gate each group.

```mermaid
graph TD
    subgraph S0[S0 App running]
        SH[SH Shell]
        RT[RT Runtimes]
        EX[EX Extensions]
        OP[OP Open]
    end
    subgraph S1[S1 Runtime loaded]
        AN[AN Analysis]
    end
    subgraph S2[S2 Index open, no reader]
        CO[CO Commits]
        CH[CH Check]
    end
    subgraph S3[S3 Index open, with a reader]
        OV[OV Overview]
        TE[TE Terms]
        DO[DO Documents]
        SE[SE Search]
        XC[XC Export, convert]
    end
    RT -->|runtimes| AN
    RT -->|runtimes| OP
    EX -->|components, codecs| AN
    EX -->|codecs| OP
    OP --> CO
    OP --> CH
    OP --> OV
    OV -->|field, top term| TE
    OV -->|field| AN
    OV -->|top term, stored fields| SE
    OV -->|stored fields| DO
    TE -->|posting, point, node| DO
    DO -->|filter| TE
    SE -->|hit, filter| DO
    DO -->|document, value| SE
    DO -->|value| AN
    AN -->|analyzer| SE
    DO -->|segment| CO
    CO -->|segment| DO
    OV -->|field| XC
    DO -->|document| XC
    RT -->|target runtime| XC
```

The chains within S3 that a design has to keep short, each step the next one's input:

```mermaid
graph LR
    F[OV-2 field] --> TT[OV-3 top terms]
    F --> T[TE-1 terms]
    TT --> T
    T --> P[TE-3 postings]
    P --> POS[TE-5 positions]
    P --> D[DO-1 document]
    F --> PT[TE-6 point tree] --> D
    F --> G[TE-7 HNSW graph] --> D
    F --> DVL[TE-8 doc values] --> DVS
    DVL --> DVC[TE-9 counted]
    DVL --> DVT[TE-10 against terms]
    TT --> ST[SE-5 term search]
    Q[SE-1 search] --> H[hit]
    ST --> H
    H --> EXP[SE-10 explain]
    H --> HL[SE-11 highlight]
    H --> D
    D --> V[DO-2 value] --> A[AN-6 analyze it]
    D --> MLT[SE-7 like this] --> H
    D --> NN[SE-8 nearest] --> H
    D --> DVS[SE-6 doc values] --> H
    D --> EXP
    Q --> FI[DO-7 filter] --> P
    D --> XD[XC-2 export]
```

## 5. Flags and the entries they enable

| Flag | Entries |
|---|---|
| `INDEX_STATS` | OV-1, OV-2 |
| `TOP_TERMS` | OV-3 |
| `DOCUMENTS` | DO-1, DO-6, DO-8, XC-2, XC-3 |
| `STORED_VALUES` | DO-2 |
| `TERM_VECTORS` | DO-4 |
| `POSITIONS` | TE-5 |
| `RECONSTRUCT` | DO-5, XC-2 (indexed terms) |
| `FILTER` | DO-7, TE-4, SE-13 |
| `TERMS` | TE-1, TE-2, TE-10, AN-7 |
| `POSTINGS` | TE-3 |
| `POINTS` | TE-6 |
| `DOC_VALUES` | TE-8, TE-9, TE-10, SE-6 (with `DOC_VALUES_SEARCH`) |
| `KNN_VECTORS` | SE-1 (KNN mode), SE-8, SE-9, TE-7 |
| `KNN_GRAPH` | TE-7 |
| `COMMITS` | CO-1, CO-2, CO-4, CO-5 |
| `CLASSIC_SEARCH` | SE-1 (classic mode), SE-2 |
| `TERM_SEARCH` | SE-1 (term mode), SE-5 |
| `SCORING` | SE-3 |
| `DOC_VALUES_SEARCH` | SE-1 (doc values mode), SE-6 |
| `STANDARD_SEARCH` | SE-1 (standard mode), SE-2 |
| `MORE_LIKE_THIS` | SE-1 (like modes), SE-7 |
| `EXPLAIN` | SE-10, SE-14, SE-15 |
| `HIGHLIGHT` | SE-11, DO-8 (a hit's matches) |
| `STORED_SCAN` | SE-1 (regex mode), SE-12 |
| `STORED_FIELDS` | OV-4 |
| `CHECK_INDEX` | CH-1, CH-3 |
| `CHECK_LEVELS` | CH-2 (level) |
| `CHECK_THREADS` | CH-2 (threads) |
| `EXPORT_TERMS` | XC-1 |
| `REOPEN` | OP-4 |
| `AUTO_STOP_WORDS` | AN-5 |
| `SCHEMA_DIFFERENCES` | OV-5 |

Without a reader, an index has `COMMITS`, `CHECK_INDEX` and, depending on its runtime, `CHECK_LEVELS` and `CHECK_THREADS`: the CO and CH groups and nothing of S3.
