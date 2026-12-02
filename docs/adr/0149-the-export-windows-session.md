# ADR 0149 — The export window's session

- **Status:** Accepted
- **Date:** 2026-12-03
- **Amends:** ADR 0147 (§2: a window's session that outlives its prompt while its work runs), ADR 0140 (§4: a one-shot value in the view, the clipboard's text), ADR 0137 (§5: the TUI no longer runs `DocumentExporter` itself), ADR 0022 and ADR 0030 (who runs the export the prompt asks for)

## Context

The screens are screen sessions (ADR 0140 to ADR 0146), and so are the windows of `W` and `D` (ADR 0147, ADR 0148). The export prompts come next:
- `E` on the terms screen exports the terms of a field to a file, written by the server as a job (`startExportTerms`, ADR 0022);
- `E` on the documents screen exports a document as JSON, to a file or the clipboard, with its indexed terms and points rebuilt or not. The client runs this export as an `ExportJob` (ADR 0030, ADR 0126).

Their model, `ExportModel` (ADR 0136), is in the client. It holds what is exported, the options and the file, and the check of the file. Until now the TUI's `App` and `Session` did everything else:
- started the export, and polled the terms job;
- followed the document's `ExportJob`;
- closed the prompt once the export ran;
- showed its progress on the tab line;
- worded the outcome, and put the copy on the clipboard.

A frontend in another language would have to write all of that again. The stateless `startDocumentExport`/`getDocumentExport` (ADR 0137) give it the document's export, but not the prompt, the terms' export, or the words.

## Decision

1. **The session.** `ExportSession` in `…client.export` holds an `ExportModel`.
   - It starts the terms' export as the server's job, and polls it at `PollCadence`'s pace.
   - It starts a document's export as the client's `ExportJob`, and follows it: its snapshot at the same pace, and its end at once.
   - Its view is `ExportView` in `…protocol.app.export`, which `ExportViews` makes.
   - It has five methods:
     - `startExportWindow`, with exactly one of a field and a document;
     - `getExportWindow`;
     - `setExportOptions`;
     - `writeExport(file)`;
     - `copyExport`.

   `startDocumentExport` and `getDocumentExport` stay for frontends that want them. They share `DocumentExports`, the request built from the index's statistics.
2. **A session that outlives its prompt** (amends ADR 0147 §2). It needs an index with a reader, and starts when the prompt opens. Unlike the convert window's, it lives until the export ends, not until the prompt closes:
   - the view's state is `FORM`, `STARTING`, `RUNNING`, `DONE` or `FAILED`;
   - a frontend shows the prompt in `FORM` and `STARTING`. It may close the prompt in `RUNNING`, and show `progressText` elsewhere, as the TUI does on its tab line;
   - `RUNNING` begins when the terms job has started, or when the document's rebuild has begun, as the TUI's prompt closed before;
   - a failure before `RUNNING` goes back to the form, with `error`. A failure after it is `FAILED`;
   - `closeSession` stops a running export: the terms job is cancelled, and so is the document's export, unless it is writing already. A job that starts after the close is cancelled then;
   - a reopen stops the export (`FAILED`, "The index was reopened…"). In the form, the session takes what the index can do now. The session ends with the index.
3. **The line editor is the frontend's,** as in ADR 0147 §3.
   - `writeExport(file)` sends the file as typed. `~` stands for the client's home, and a relative path is resolved against the client's working directory.
   - A file that exists is first a question: `error` with `overwriteQuestion`. The same file again overwrites it.
   - `error` in the form is about the view's `file`, so a frontend hides it once its line is another. The question's words for a key, such as "⏎ again overwrites it", are the frontend's.
4. **The options are absolute.** `setExportOptions` takes the delimiter and the format of the terms, or whether a document's indexed terms are rebuilt; an absent option is unchanged. A frontend's Tab that cycles them computes the next from the view.
   - An option of the other kind is `INVALID_PARAMS`.
   - The indexed terms on, where the index can't rebuild them, is `NOT_SUPPORTED`.
   - Outside the form, an operation changes nothing, and so does `copyExport` for the terms.
5. **The words and the copy.**
   - The view has the words the TUI built before. `progressText` is "Exporting body: 1024 terms", or "Exporting doc 3: 12/40 terms and points". `doneText` is "Exported 1234 terms to out.tsv", or "Copied document 3 as JSON, 1.2 KiB". Paths are relative to the client's working directory where they are below it.
   - `copy`, the document's JSON for the clipboard, is in the first view handed out once the export is done, and in none after (amends ADR 0140 §4). A frontend puts it on its clipboard once, and a large text isn't sent again with each fetch. Dropping it raises the version on the next answer, without a notification.
6. **One export at a time** stays a rule of the TUI, which says so when `E` asks for another. The client doesn't enforce it: a frontend with windows may run several.

## Alternatives considered

- **The session closed with its prompt,** as the convert window's is. The running export would then go back to the frontend, which would poll `getExportTerms` or `getDocumentExport` itself and word the outcome. Rejected: that is the logic this stage moves into the client.
- **A `stopExport` operation.** `closeSession` already stops the export, and the TUI forgets the window when it stops it. Without a frontend that keeps a stopped window, it isn't needed.
- **The copy in every view once done,** with a serial, as the search screen's hand-off has (ADR 0143). The frontend would compare serials, and the JSON, which can be large, would go out with each fetch. Rejected for the one-shot value.
- **Two start methods,** one per kind. They would have one view and the same operations; the start's two optional components, exactly one given, are simpler for a frontend's schema.

## Consequences

- A frontend over `--rpc` gets both export prompts without a model, a poller or words of its own.
- The golden copy of the schema grows by five methods and their records.
- The TUI's `ExportPrompt` draws an `ExportView`. Its keys wait for each operation's answer.
- `App` and `Session` lose the export's ids, the terms job's poll, the `ExportJob` and its tick, and the words. `Action.StartExportTerms`, `StartDocumentExport` and `CancelExport` go, and `StartExportWindow`, `FetchExport`, `ExportOp` and `FinishExport` come. `FinishExport` puts the copy on the clipboard and closes the session.
- The TUI polls no job of its own anymore: `Poll` and its timer are gone, and every job is a session's. `App` no longer needs the working directory, which the client has.
- `ScreensOnlyTest` keeps `ExportModel`, `DocumentExporter` and `ExportJob` out of the TUI.
