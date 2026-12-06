# ADR 0154 — The documents view carries the norm's length and the rebuild's tokens

- **Status:** Accepted
- **Date:** 2026-12-05
- **Amends:** ADR 0142 (§2: what a row and the rebuild carry)

## Context

The GUI (ADR 0152) draws the documents screen from its session's `DocumentsView` (ADR 0142), and should need no logic of its own beyond drawing and input (ADR 0140). Two texts on the TUI's documents screen did not come from the view:
- **A norm's field length.** `Documents.normLength` in `leia-tui` decoded it: Lucene's `SmallFloat.byte4ToInt` from Lucene 7 on, and before 7 the lengths whose `floatToByte315(1 / √length)` is the norm.
- **The rebuild's token line.** `Reconstruction.tokenLine` in `leia-client` put the tokens back in position order (`PositionedTokens`), and `Reconstruction.hasFreqs` said whether the terms have frequencies.

A frontend in another language would have had to write both again.

## Decision

1. **A row carries its norm's length.** `DocumentsRow.normLength` is a `DocumentsNormLength`, with `low`, `high` and `atBoost`. It is empty without a norm, and for a norm that Lucene's similarities didn't write. `atBoost` says that the lengths are those at boost 1, in an index created before Lucene 7. `NormLengths` in `…client.documents` decodes it, from the major Lucene version that created the document's index.
2. **The rebuild carries its tokens.** `DocumentsRebuild.tokens` is the field's tokens in position order, once the rebuild is done and if its terms have positions. `DocumentsRebuild.freqs` says whether the rebuilt terms have frequencies.
3. **The rest stays with the frontend.** These are pure wording of what the view already holds:
   - the flags in words;
   - a vector's length;
   - a position's text;
   - numbers and points, which `formatValues` decodes (ADR 0137).

## Consequences

- The TUI's `Documents` reads the norm's length and the token line from the view. `normLength` and its `SmallFloat` code are gone from `leia-tui`.
- The golden `docs/rpc/leia.openrpc.json` gains `DocumentsNormLength` and three components.
- The documents screen needs no scroll operation: its lists are whole (ADR 0142 §2, ADR 0153 §4).
