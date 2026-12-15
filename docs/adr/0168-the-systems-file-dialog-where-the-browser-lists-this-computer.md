# ADR 0168 — The system's file dialog where the browser lists this computer

- **Status:** Accepted
- **Date:** 2026-12-15
- **Amends:** ADR 0156 §4 (the system's dialog goes) and its alternative "Keep the system's dialog, with ours only for a remote leia"
- **Builds on:** ADR 0157 (remote mode), ADR 0158 (a browser over the GUI's own machine)

## Context

ADR 0156 replaced the system's file dialog with leia's own path browser, which lists the machine leia runs on through `listDirectory`, so that a path field shows the right machine in remote mode. Issue #4 asks for the system's dialog back. Users know it, and it has the desktop's places, network locations and UNC paths, and its own keys. The issue also asks for a setting to choose between the two. Wherever the browser lists the GUI's own machine, the system's dialog shows the same files: with a local leia, for an export to this computer, and for the key file of remote mode.

## Decision

1. **The system's dialog opens where the browser lists this computer.** `PathLook.here` says so: the open window, the jars and the converter while leia is local; an export to this computer, or by a local leia; and the key file of remote mode, always. Every other path field, which means remote mode over the host's paths, opens leia's browser, as ADR 0156 has it.
2. **It is rfd's dialog, parented to leia's window** (`widgets::picker`): the common item dialog on Windows, the xdg desktop portal on Linux, else zenity. It is modal to leia's window and shows its icon (`app_icon`, `with_app_id("leia")`). It runs on a thread of its own, and its answer wakes the window. A folder pick is `pick_folder`, a jar `pick_file` with the jars' filter, a key `pick_file`, and an export `save_file` with the proposed name. The path chosen has `~` for the GUI's home.
3. **A setting chooses it:** Appearance → File dialog, the system's or leia's own, saved as `file-dialog = system|leia` in leia-gui's settings, `system` by default.
4. **Where the desktop has no dialog, leia's opens.** On Linux, a dialog is offered when the portal's D-Bus service or `zenity` is there; otherwise Appearance shows the system's choice disabled, and says what to install. A dialog that answers nothing within 300 ms never showed. leia's browser then opens in its place at once, and keeps doing so for the rest of the run.
5. rfd and raw-window-handle come back; pollster does not, since the blocking dialog runs on its own thread.

## Consequences

- With a local leia, the system's dialog is the default. Its rules are the desktop's: it may make a folder anywhere, which leia's own refuses in an index folder (hard rule 1). The converter and the export still refuse a target in an index folder when they start.
- leia's browser stays for remote mode, for the patterns screen, and for anyone who chooses it.
- A folder of jars is chosen in leia's browser or typed. The system's dialog picks a jar.

## Alternatives considered

- **The system's dialog everywhere.** It shows the wrong machine in remote mode, the reason for ADR 0156.
- **No setting.** The issue asks for one. leia's browser has leia's words and look, and lists hidden entries the same way on every desktop.
