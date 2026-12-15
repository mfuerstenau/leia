# leia-widgets

The widgets of leia's GUI (leia's ADR 0169): its look, its keys and the patterns that every
screen shares, over egui alone. The library knows nothing of leia's methods, places or
languages. The app hands it its words and draws its screens with it.

| Module | |
|---|---|
| `theme` | the palettes (zinc dark, zinc light, Nord, Nord Aurora, Acronym) as egui's visuals, Inter and Lucide (`assets/fonts/`), the compact width, reduced motion, the page's bottom edge (`room_below`), and the small widgets: badges, key caps, icons, checkbox, radio, switch, card, progress |
| `icons` | Lucide's codepoints |
| `keys` | the Ctrl hints and their legend, the focus shown only from the keyboard, the regions of F6, `consume_exact` |
| `input` | the desktop's double click time for egui |
| `words` | `Text`, every text the widgets show, and `Words`, which the app installs to say them in its language; English without it |
| `table` | a table over a `TableSource`, which tells its `TableEvents`, or a `TableResponse`, what was asked once it has drawn (`select`, `activate`, `sort`, `load`, `stop_sorting`). `WholeRows` is a list that came whole and sorts itself, by each column's `SortKey`. `Windowed` is a window of a longer list, which its owner sorts and loads. Every titled column sorts, by a click or by Alt+S and Alt+Shift+S |
| `split` | a list and its details beside each other, or stacked when compact |
| `bands` | a pane that fills a height exactly: a head band, the body and a foot band |
| `bar` | two groups of controls on one row while they fit, wrapped item by item where they don't |
| `button` | the buttons, one height per size, icon buttons, the window's buttons, menu items, the segmented control |
| `field` | a field's outline, the text field and the select |
| `dialog` | a modal question, and a window's own dialog |
| `popover` | a form below its button |
| `alert` | an error with its hints |
| `states` | the empty, loading and disabled states |
| `output` | a long report as a window of lines around an anchor, which follows its end |
| `text_select` | the selection of text over rows, and its copy |
| `recent` | the recent entries as a button with a menu, each one forgotten alone or all at once |

```sh
cargo test -p leia-widgets
```

The app's patterns screen (`leia-gui --screen patterns`) shows them with made-up data.
