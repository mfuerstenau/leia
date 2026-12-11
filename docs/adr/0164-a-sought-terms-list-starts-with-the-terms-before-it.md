# ADR 0164 — A sought term's list starts with the terms before it, and the TUI's hint cursor

- **Status:** Accepted
- **Date:** 2026-12-11
- **Amends:** ADR 0007 (`getTerms`), ADR 0120 §1 and §2 (the search screen's keys and jumps), ADR 0162 (the jumps of the hints)

## Context

Trying SE-15 by hand on the demo index turned up two problems with the hints that say why a document doesn't match.

1. **A missing term's neighbours can't be reached.** `TERM_NOWHERE`'s jump goes to the term on the terms screen with `showTermsField`. That screen lists forward from the term it was given, because a runtime's terms are read forward only (Lucene's `TermsEnum`). So `g t` on `lampshade` lists `large`, `lazy` and so on, and `lamp` just above it can't be reached without a new seek. Every seek works the same way, and so does the overview's top term.
2. **The TUI reaches only the first hint.** With several hints, the `g` menu and the `g t …` and `g d …` lines offer only the first hint's term and the first hint's field. The GUI has a link beside each hint, so it isn't affected.

## Decision

1. **`getTerms` takes `before`**, optional, from 0 to `MAX_BEFORE` (100). With `from`, the result also holds up to that many of the terms just before `from`, ahead of the page, and `GetTermsResult.before` says how many there are. Without `from`, `before` is ignored. `next` and `limit` still refer to the page from `from` on.
2. **The server finds them without a runtime change** (`TermsBefore` in `…server.terms`).
   - It reads forward through the runtime's `terms` from ever shorter starts of `from`, one character at a time. A cut never falls inside a character's UTF-8, because Lucene 3's terms are `String`s.
   - Each read stops where the read before began, so no term is read twice.
   - It stops once it has enough terms, or once a read began at the field's first term.
   - The whole look reads at most 10,000 terms. Past that cap it keeps what the earlier reads found, possibly nothing, which is what the screen showed before. `getTerms` therefore stays a short call on the backend thread.
3. **The terms screen asks for 10 before** (`TermsModel.TERMS_BEFORE`) whenever it lists from a term: a seek and another screen's term alike. A next page asks for none.
   - The selection lands on the first term from `from` on. Past the last term, it lands on the last term before `from`.
   - Another screen's term may be in no document, so that the selected term isn't the one asked for. Then the focus stays on the terms, not on the postings of the neighbouring term, and the note says `{term} is in no document: the terms around it` (`client-terms-in-no-document`).
   - A seek sets no note, because it changes with each key, and it clears the note of an earlier hand-off.
   - The TUI draws the note on the terms panel's bottom border, the GUI above its panes, as its other notes.
   - Such a list starts before its term, so its words say "at" or "around", not "from … on": the TUI's title `title at lampshade` (`tui-terms-from`), the GUI's caption `10 terms around “lampshade”` (`gui-terms-from`).
   - Scrolling above the terms before still goes no further: backward paging is out of scope.
4. **The TUI's search screen has a hint cursor.**
   - `[` and `]` move a mark through the hints that lead somewhere (a term on the terms screen, a field of the document), on either panel. They work only while there are two or more such hints, and the footer then lists `[/] hint`. The marked hint has `›` for its bullet.
   - `g t` and `g d`, and the lines that name them, follow the marked hint when it leads there. Otherwise they go to the first hint that does, so an untouched cursor behaves as before.
   - Another explanation, or another set of hints, starts at the first hint again.

## Consequences

- `getTerms` has one more optional param and one more result component. The golden `docs/rpc/leia.openrpc.json` changes, and so do the GUI's generated types. MCP's `terms` tool doesn't use `before`, so `tools.json` stays as it is.
- Every seek costs a few more reads of the term dictionary: one per character of the sought term at most, within the cap.
- The terms screen's lists from a term no longer start at the selected row. A frontend that drew its window from the first row would hide the selection. Both frontends already keep the window around the selection (ADR 0141, ADR 0153).
- The search screen's row in ADR 0120 §2 gains `[`/`]` for the hint behind `g t` and `g d`.
