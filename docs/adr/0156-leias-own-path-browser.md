# ADR 0156 — leia's own path browser, listing the machine leia runs on

- **Status:** Accepted
- **Date:** 2026-12-09
- **Extends:** ADR 0147 (`completePath`, a typed path completed on the client's machine)
- **Amended by:** ADR 0158 (in remote mode, the export's browser may list the GUI's own machine, and each browser says which machine it lists); the fixes of issue #4 below; ADR 0168 (the system's dialog again, where the browser lists this computer, by a setting)

## Context

Every path the GUI (ADR 0152) asks for is used by leia, on the machine leia runs on: the index to open, the file an export writes, the folder a copy goes to, the jars to add. Its path fields completed through leia's `completePath` (ADR 0147, SH-8), so they already completed leia's paths.

The button at a path field's right opened the system's file dialog (rfd: the common item dialog on Windows, the xdg desktop portal or zenity on Linux). That dialog shows the machine the GUI runs on:
- once leia runs elsewhere, such as over SSH, it shows the wrong machine, whose paths leia doesn't have;
- a Linux desktop without the portal or zenity has none, and the button could only say so;
- it can't be given leia's look, its words (ADR 0155) or its rule that no folder is made in an index folder (hard rule 1);
- it took three crates (rfd, pollster, raw-window-handle) and a thread per dialog.

## Decision

1. **Two client methods beside `completePath`,** stateless, needing no index, in `AppMethods` with their records in `…protocol.app.paths`, answered by `PathsHandler` on the client's thread:
   - `listDirectory(path, files?, hidden)`: the folder `path` leads to (the folder it names; else the one it is in, with the rest as `name`, which a file to write is proposed under; else the home; `~` is the home), its `parent`, its entries (the folders first, then the files of `files`, each by name, the hidden ones only with `hidden`, a file with its size, each with when it was modified; at most 5 000, `truncated` beyond), the file system's `roots` and the `home`, or as `error` why it can't be listed. `PathFileKind` gains `ALL`, any file, which `completePath` takes too.
   - `createDirectory(parent, name)`: the folder made, or why not as `refused`: a name that is no folder's (blank, `.`, `..`, a separator), one that is there, a parent that is no folder, a parent in or below an index folder of the open index (real paths compared, as the export compares them: hard rule 1), or the system's refusal. It is the only folder leia makes for a frontend; it never writes in an index folder.
   Refusals and listing errors are `Message`s (ADR 0155 §6), so the frontend words them.
2. **The GUI's browser is its own widget,** `widgets::browser::Browser`, reusable: a modal over whatever asked for it, opened for a `Browse` (`Folder { create }`, `Open { files, folders, filter }`, `Save`) at the path typed. The location line, Up, the breadcrumbs, the places (the home and the roots), the entries as a table that sorts by its headers, Show hidden, and where something is written New folder; the name of a file to write. Enter or a double click opens a folder or chooses a file, Backspace or Alt+↑ goes up, Ctrl+H shows the hidden entries, Ctrl+Shift+N makes a folder, Esc closes it. The path chosen has `~` for leia's home.
3. **Every path field has it:** `PathLook.pick` names the `Browse` and the title, and the field draws the browser it opened, so a screen does nothing more; `PathField::browse` opens it without the button. The open window and the jars choose a folder or a jar (or a folder of jars), the export a file to write, the converter a folder, with New folder.
4. **The system's dialog goes,** and with it rfd, pollster and raw-window-handle.
5. **The GUI's path fields no longer complete with Tab,** the browser's location line neither: the browser finds what Tab found, and Tab moves the focus on, as in every other field. `completePath` stays, for the TUI and any other frontend.

## Consequences

- The GUI shows leia's machine wherever leia runs; nothing of the GUI's machine is listed.
- `createDirectory` is a write of the client's, as the export's file is: outside every index folder, refused inside one.
- The TUI has no browser; its prompts complete with Tab as before. A frontend in another process may build its own on the same two methods.
- A folder of more than 5 000 entries is listed in part, and says so: its others are found by typing their path in the location line.

## Alternatives considered

- **Keep the system's dialog, with ours only for a remote leia.** Two ways to do one thing, and the local one still without leia's rules or words.
- **List on the GUI's side with `std::fs`.** Wrong as soon as leia runs elsewhere, the reason for this decision.
- **A screen session for the browser (ADR 0140).** Its state is a listing, the selection and a few lines, which the widget holds well; stateless methods, as `completePath` is, keep it cheap to open and to drop.

## Amendment: the fixes of issue #4 (2026-12-15)

- A browser that chooses a folder lists its files too (`files: ALL`), faded and never chosen, so that an index's folder no longer says "Nothing to choose"; one that holds a `segments_N` or `segments` says it is an index, which Choose folder opens. An empty folder says Choose folder takes it.
- `listDirectory` answers an `error` for a path that is no path (Java's reason, such as a UNC host without its share) or whose root isn't there (a share that can't be reached, a drive that isn't in), with the path as typed, instead of listing the home without a word. Any other missing path lists the folder above it or the home, as before. Its `roots` add the listed folder's own root when the file system lists it not, as for a UNC share.
- A double click takes the desktop's time between its clicks (Windows' `GetDoubleClickTime`, GNOME's `double-click`, else 0.5 s), not egui's 0.3 s, for the browser and every other table.
