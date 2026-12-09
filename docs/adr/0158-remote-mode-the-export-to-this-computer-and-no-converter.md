# ADR 0158 — Remote mode: the export to this computer, and the converter only with a local leia

- **Status:** Accepted
- **Date:** 2026-12-10
- **Amends:** ADR 0157 §6 and §8 (the GUI writes no file of its machine; no change to the protocol), ADR 0156 §3 (every path field browses leia's machine)
- **Builds on:** ADR 0149 (the export window's session), ADR 0134 (the converter)

## Context

In remote mode (ADR 0157), leia-gui talks to a leia on a host over ssh. Every path it asks for has been leia's, the host's, since ADR 0156: the index to open, the jars, the export's file and the converter's folder. The ssh key is the only exception, because it is on this machine.

For each path, which machine it is on depends on what it is for:
- **The index to open and the jars.** leia reads both, so they must be on the host. The browser already lists the host, but it didn't say which machine it was listing.
- **The converter.** It writes a whole copy of the index next to it, on the host. That is a heavy write on what is often a production machine's disk, and it can't be made remotely without a second, local leia.
- **An export.** It is a file for the person at the GUI: a field's terms to open in a spreadsheet, or a document's JSON for a bug report. On the host, it has to be fetched again with `scp`. The clipboard copy (ADR 0149) already reaches this computer, but only for one document's JSON.

## Decision

1. **The converter needs a leia on this computer.** While remote, the Converter place is blocked, as a place without what it needs is (SH-2): dimmed in the sidebar with its reason as the tooltip, and entered, a page that says it writes on the host, with Disconnect. After Disconnect it works as before. The host's reason comes before the index's: opening an index there doesn't help.
2. **An export goes to this computer or to the host, this computer first.** While remote, the export dialog has "Save on: This computer | `<host>`".
   - **The host:** as before, through `writeExport`.
   - **This computer:** the GUI resolves the typed path on its own machine, with `~` and a relative path in its own home. A folder that isn't there, or a path that is a folder, is refused under the line. A file that exists is asked about once, as leia asks.
   - Each target keeps its own line, so that a path of one machine is never browsed on the other.
3. **Two client methods carry the export to a frontend on another machine,** in `AppMethods`, with their records in `…protocol.app.export`:
   - **`streamExport(session)`** is the window's export into a file of the client's own, `exports/export-*.part` in leia's cache folder (never `/tmp`, as the CLI contract has it), instead of a typed file. It works for both kinds, and only from the form, as `writeExport` does. Without a cache folder that can be written, the view's `error` says so (`client-export-stream-no-folder`). Once the export is done, the view's new `streamedSize` says how many bytes there are to read. A streamed export's view has no `writtenPath` and no `doneText`, since the file is leia's own; the frontend words where it wrote the bytes.
   - **`readExport(session, offset, length)`** returns a part of that file, at most 1 MiB, as base64, with the whole `size` and whether it reaches the `end`. It fails with `INVALID_PARAMS` before the export is done and for an offset outside it. leia doesn't log its calls (`AppMethods.UNLOGGED`), because their results are the export's bytes.
   - **The file's lifetime.** The file goes with the session, with the session's next export, and with an export that failed or stopped. A stream also drops the files in `exports/` that are older than a day, which a client that ended without closing its sessions left behind.
4. **The GUI fetches the export after leia has written it.**
   - It reads one part at a time into `<file>.leia-part` beside the file. The part becomes the file only once it is whole.
   - The fetch is part of the export's progress, in its dialog and in the title bar's jobs: "Fetching x of y from `<host>`".
   - Cancel or Close stops the fetch and removes the part. Closing the session removes leia's file.
5. **A browser says which machine it lists, where that isn't plain.** While remote, the open window's and the jars' browsers show "On `<host>`". So does the export's browser on the host. The export's browser on this computer and the ssh key's show "On this computer". For a New folder in the export's browser on this computer, the GUI answers `createDirectory` itself, with leia's refusals: a bad name, a folder that is there, a parent that isn't a folder. No index is on this machine, so no index folder is refused there.

## Consequences

- An export over ssh crosses the wire once more than a local one: leia writes it, then the GUI reads it, which costs a third more than the bytes in base64. A field's terms are megabytes at most, so the cost is small next to ssh's encrypted channel.
- The GUI now writes files of its own machine: the exports the user chooses there, and the folders made for them. ADR 0157 §6 had settings and screenshots only.
- The TUI and MCP mode don't change. A frontend in another process may stream any export the same way.
- With a local leia, nothing changes: there is no choice, and the file goes to leia's machine, which is this one.

## Alternatives considered

- **Exports always to the host.** The person wants the file where they are. Fetching it with `scp` again needs the host's path and the user's shell.
- **Documents to this computer through the clipboard's JSON, the terms only to the host.** This would need no protocol change, but a field's terms, the more common export, would stay on the host.
- **The export's bytes in the view, or streamed as notifications.** A view is fetched whole on each change, and notifications carry no answer to pace them. Parts read on the frontend's demand keep one part in flight and the memory flat.
- **A second, local leia for the converter.** It would need an index the local leia can read, which is on the host. This is ADR 0157's "two leias at once", which was rejected.
