# ADR 0133 — Proposed removal of unused runtime files

- **Status:** Accepted
- **Date:** 2026-11-28
- **Amends:** ADR 0073 §7 (the window of `D` no longer removes unlisted jars silently; `--download-runtimes` still does); ADR 0080 and ADR 0081 (a present runtime's folder loses its unlisted files on request, never its listed jars)

## Context

`RuntimeInstall.install` removed the jars and `.part` files that a runtime's list doesn't name, silently, but only in the folders it installed into: those of MISSING and INCOMPLETE runtimes. A loaded, complete or refused runtime's folder was never written (ADR 0081), so what was stale there stayed for good: a jar that a newer list no longer names, a leftover download, and whole folders that an older leia left behind, such as `runtimes/lucene8/`.

## Decision

1. **The window lists what no runtime uses, and the user removes it.** `RuntimeInstall.unused()` reads `runtimes/` (the writable user candidate, `install.runtimesDir()`; shadowed copies in other candidates and system folders are out of scope) and returns `Unused` rows, which `RuntimeService.plan` carries as `Plans.unused`. The window shows them after the runtimes, **checked**, with Space, `a` and `n` (in the section the cursor is in). ⏎ removes the checked ones, with the download or alone; with nothing to download it says "Removing…".
2. **What counts as unused**, in each known runtime's folder, loaded or not: the `.part` files, and the `.jar` files that are none of the adapter, the names in the list of the adapter `leia.jar` embeds, and the names in the list of the adapter that is on disk. The union is safe: a runtime's class loader holds only its adapter and the jars its list names (`RuntimeFolders.inspect`), and an older adapter may still have open those that its own list names. If `leia.jar`'s list can't be read, nothing in that folder is proposed.
3. **Unknown folders** of `runtimes/` are one row each when they are real directories (not links) that hold only regular `.jar` and `.part` files, no subdirectory, and at least one `leia-*.jar`. Anything else is left alone, and logged at FINE.
4. **A folder of a newer leia starts unchecked.** `lucene<N>` with N above `RuntimeFolders.LATEST`'s major is probably a newer leia's runtime in a user folder that two leias share (ADR 0098 §5). It is the one row not pre-checked; the details say why, and Space checks it.
5. **The install leaves stale jars to the removal.** `install(..., removeStale)` has a flag; the old overloads keep `true`, so `--download-runtimes` and `RuntimeDownload` still remove them unattended (ADR 0073 §7), and `InstallJob.of(..., remove)`, which the window uses, passes `false`. After the install the job calls `RuntimeInstall.remove(chosen, listener)` unless it was cancelled, and the snapshot carries `Removed`.
6. **`remove` checks again** what it is given: a file must be a regular file exactly two names below `runtimes/` (a folder, one), a folder must still qualify, as §3 says. A file replaced by a directory, a path elsewhere and a folder that gained a file are failures, named in the window in the error style. An `IOException` (on Windows, a jar held open) is a failure, and the rest goes on. The window says "Removed N files, X from runtimes/…".

## Consequences

- A user can clean a runtimes folder from the window; nothing is removed without a checked row.
- The window's plan reads one more listing of each folder, on the plan thread.
- Listed jars of a loaded runtime are still never written, so ADR 0081's guarantee holds for what its class loader holds.
- A user's own files in a known runtime's folder, such as a `.jar` they added, show as unused (checked). That is the price of cleaning up; a folder with anything but jars is left alone.

## Rejected alternatives

- **Silent removal in present folders too:** a user's own jar in a runtime folder would go without a word.
- **Removing in system folders and shadowed candidates:** leia never writes a system folder (ADR 0122).
