# ADR 0135 — One editor for every text input

- **Status:** Accepted
- **Date:** 2026-11-29
- **Amends:** ADR 0034 (the TUI's text fields)

## Context

`LineInput` edited the open prompt, the search query and the popups, with Ctrl+U as in a shell: delete from the cursor back to the start. Four fields kept their own `StringBuilder` instead: the terms seek, the documents' field seek, the go-to-document number and the viewer's delimiter form. They had no cursor and no Ctrl keys, and the terms seek typed a Ctrl+letter as the plain letter.

## Decision

1. **Every text input is a `LineInput`.** The four fields above moved onto it, so ←→, Home/End, Backspace/Delete and Ctrl+A/E/K/W work in all of them. A field drawn in a title or line places its `▏` at the cursor with `before()` and `after()`.
2. **Ctrl+U clears the whole field,** wherever the cursor is. That is a deliberate difference from readline's kill-to-start: the aim is one key that empties any field. Ctrl+K and Ctrl+W stay.
3. **Number rows typed digit by digit are not text inputs** (`ScoringForm`, `AutoStopWordsForm`, `OptionsForm`'s numbers, which have `d` to clear). The go-to number is a `LineInput` that drops what isn't a digit.

4. **Every input's legend names the key, if there is room.** `Ctrl+U clear` is the last entry of the footer legend or popup hint of a text input (`KeyLegend.CLEAR`). `KeyLegend.lines` drops it when it would need one more line than the legend does without it (`fitted`), and a popup's one-line hint takes it only if it still fits (`withClear`).

## Consequences

- One place to change how a field edits; the hints end in `Ctrl+U clear`, and the README's Keys section lists the keys.
- A user who expects Ctrl+U to keep the text after the cursor loses it.
