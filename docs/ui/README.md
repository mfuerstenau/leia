# UI design

This folder is the base for designing leia's user interfaces: the TUI, and any later frontend such as `leia-egui` over `leia --rpc` (ADR 0138). It describes what leia can do and what each part needs, independent of how the TUI arranges it in screens, tabs, windows and keys.

| File | What it holds |
|---|---|
| [`features.md`](features.md) | The feature inventory: every capability of the interactive UI, and its preconditions. |

## How to read the inventory

- **The state ladder** (`features.md` §1) names the global states a feature can need: S0 (leia runs), S1 (a runtime loaded), SX (extension jars loaded), S2 (an index open without a reader) and S3 (an index open with a reader). They are not one line. An index opens without a reader without any runtime, but with a reader only through the runtime of its version.
- **Each entry** has an ID such as `TE-3`, made of its group and a number. Its *Requires* line lists the preconditions by kind: a *state*, the runtime's *flags* (`Feature`, as `openIndex` reports them), the *data* the index must hold, and the *input* another feature must supply, such as a field, a term or a document.
- **Methods** are those of `Methods` (the server's) and `AppMethods` (the client's and the sessions'), as `docs/rpc/leia.openrpc.json` describes them. A frontend over `--rpc` uses the session operations. The server methods underneath are listed so that a feature can be traced to the backend.

## What the inventory leaves out

- **How one screen hands over to another**, such as a search hit opening its document: the *input* preconditions name the dependency, and ADR 0052 and ADR 0140 to ADR 0151 describe the jumps.
- **Lifetimes**: what outlives an index or a window. They are in ADR 0140 to ADR 0151, and the inventory names them only in a note where they shape the design.
- **Which runtime has which flag**: see `docs/runtimes.md`, and §5 of `features.md` for which entries each flag enables.
- **The CLI-only modes** (`--convert`, `--download-runtimes`, `--mcp`, `--rpc`): they are mentioned only where they share a feature with the UI.
