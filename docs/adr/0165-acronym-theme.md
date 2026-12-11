# ADR 0165 — Acronym, a light theme in both frontends, and a sidebar of its own in the GUI

- **Status:** Accepted
- **Date:** 2026-12-12
- **Amends:** ADR 0095 and ADR 0121 (the bundled themes), ADR 0099 (the bundled icons), ADR 0152 (the GUI's palettes)

## Context

The user asked for a theme in the look of a light console UI: a navy sidebar, pale blue-grey panes on white, blue for the active item and the links, and lime for the main buttons. Two screenshots of such a UI gave its colours, read off quantized histograms of the images:

| what | colour |
|---|---|
| the sidebar | `#00204D` |
| its active place | `#153D7D` |
| the active item, the primary blue | `#0065E2`, hover `#0F56B8` |
| links | `#2D69B9` |
| the lime | `#92BD11` |
| the pale pane, and its selected row | `#E8EDF5`, `#D3DCEB` |
| hairlines | `#D1DCEB` |
| the red | `#D92C33` |
| a light blue | `#6EB0E5` |

The theme is called **Acronym**, after no vendor. The lime has 2.1:1 contrast on white, too little for text.

So far the GUI draws its sidebar in the content's `bg`, `fg` and the rest. The look depends on a navy sidebar beside white content, so the sidebar's colours can't simply be a few more fields: the sidebar also draws the shared widgets (the runtimes' badge, the focus ring, the rule, the key caps), and each of those takes `theme::c()`.

## Decision

1. **The TUI bundles `acronym`,** last in `T`'s cycle, after `solarized-light`. It is truecolor and paints its own background, as Nord and Solarized do. `base` is navy on white. `accent` and `borderFocused` are `#0065E2`. `selection` is white on `#0065E2`, the active item, and `selectionUnfocused` is navy on `#D3DCEB`, the pale pane's selected row. `match` is navy on a light lime, `#C9E265`, bold and underlined: a row's selection is laid over its spans, and its colours replace the match's, but modifiers add up, so in the selected row a match still stands out. `reversed` did that for the other themes. `success` and the JSON strings are the lime darkened to `#5E8A0A` (4.1:1). `muted` is `#5C6B82` (5.4:1) and `border` is `#7D8CA3` (3.4:1), both above the 2.9:1 of ADR 0095.
2. **A selection with colours of its own comes last.** `ThemesTest` keeps `reversed` and `bold` for the other bundled themes. Acronym is exempt there, and its own values are pinned with its palette. The runtimes window laid the cursor under a greyed-out row's `muted` (`highlight.patch(style)`). It now lays it over (`style.patch(highlight)`). That is the same for a `reversed` selection, which sets no colours, but it keeps Acronym's cursor row white on blue instead of grey on blue.
3. **Its logo is `gazelle-acronym`:** the gazelle's five colours, dark to light, become `#00204D`, `#153D7D`, `#0065E2`, `#6EB0E5` and the lime `#92BD11`.
4. **The GUI's `Palette` gets `side: Option<&'static Palette>`,** the sidebar's own colours, where they differ from the content's. `theme::in_side(f)` draws `f` with `c()` answering that palette, and `theme::side()` answers it outside. The sidebar panel is filled with `side().bg`, and `shell::sidebar` is drawn inside `in_side`, so every widget in it takes the sidebar's colours without being told. A tooltip keeps egui's visuals, which are the content's. zinc-dark, zinc-light, Nord and Nord Aurora have no `side`, so their sidebar is drawn as before.
5. **The GUI's `Theme::Acronym`** (`--theme acronym`, `gui-theme-acronym`) has white content with navy text, `#E8EDF5` for the muted surfaces, `#D3DCEB` for the accent, `#0065E2` as the primary with white on it, and the darkened lime as `green`. Its sidebar is a dark palette: white and `#C5D3E1` on navy, `#153D7D` for the active place, and the lime as its primary, so the brand mark is lime with a navy `l`.
6. **The design follows:** `design/src/tokens.py` has the palette with its `SIDE`, and `with side():` around the sidebar does what `in_side` does. `shots.sh` takes `open-`, `overview-` and `search-acronym`.

## Consequences

- With 8 themes in the TUI and 5 in the GUI, the cycles of `T` and Ctrl+T are one longer. Acronym is the only GUI theme with a sidebar of its own.
- The search's highlight in the GUI is still the amber at 35 % of every theme, which in Acronym is a tan. A lime highlight, as in the TUI, would need a `mark` colour in every palette.
- `in_side` sets a process-wide flag while the sidebar draws. That is safe because egui draws on one thread. A test that draws the sidebar in a theme with `side` would see its colours.
