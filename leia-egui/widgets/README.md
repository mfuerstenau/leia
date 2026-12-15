# leia-widgets

The widgets of leia's GUI (leia's ADR 0169): its look, its keys and the patterns that every
screen shares, over egui alone. The library knows nothing of leia's methods, places or
languages. The app hands it its words and draws its screens with it.

| Module | |
|---|---|
| `theme` | the palettes (zinc dark, zinc light, Nord, Nord Aurora, Acronym) as egui's visuals, Inter and Lucide (`assets/fonts/`), the compact width, reduced motion, the page's bottom edge (`room_below`), the text roles (`Role`: Body, Strong, Label, Small, Secondary, Faint, Error, PaneTitle, through `role`, `role_cut` and `role_wrap`), a value in monospace (`mono`), and the small widgets: badges, key caps, icons, checkbox, radio, switch, card, `tile`, a small card, `inset`, a box on the page's background, progress |
| `layout` | the boxes: `hbox`, `hbox_top` and `vbox` with a gap of the design's scale (`GAP_XS` 4 to `GAP_XL` 24), `row`, a row of a known height for one that holds a control, `at_right`, items at the row's right edge, centred (`at_right_top` at its top), `flow`, items wrapped onto the next line, and `cell`, a fixed width (`cell_right`, its items at its right) |
| `icons` | Lucide's codepoints |
| `keys` | the Ctrl hints and their legend, the focus shown only from the keyboard, the regions of F6, `consume_exact` |
| `input` | the desktop's double click time for egui |
| `words` | `Text`, every text the widgets show, and `Words`, which the app installs to say them in its language; English without it |
| `table` | a table over a `TableSource`, which tells its `TableEvents`, or a `TableResponse`, what was asked once it has drawn (`select`, `activate`, `sort`, `load`, `stop_sorting`). `WholeRows` is a list that came whole and sorts itself, by each column's `SortKey`. `Windowed` is a window of a longer list, which its owner sorts and loads. Every titled column sorts, by a click or by Alt+S and Alt+Shift+S. A fixed column is at least as wide as its title, and a filling one too while the fixed ones have width beyond their titles to give; a title that still doesn't fit ends in "…". Under it, a `caption`, or a `caption_pair` with a text at its right |
| `details` | a details pane's `section` heading, with an action at its right (`section_with`), and `Props`, its properties: a label in a column of its own and the value beside it, whole, cut short (`cut`), wrapped (`wrap`), in monospace (`mono`) or a dialog's larger (`large`) |
| `status` | a line of how something went (`outcome`), what to know (`note`) or a smaller finding (`hint`): an icon in a `Tone`'s colour and its words; what is being done, a spinner and its words (`busy`, `busy_hint`) |
| `split` | a list and its details beside each other, or stacked when compact |
| `bands` | a pane that fills a height exactly: a head band, the body and a foot band; a pane's `head`, its title and the line below it, with an action at its right (`head_with`) |
| `bar` | two groups of controls on one row while they fit, wrapped item by item where they don't |
| `button` | the buttons, one height per size, icon buttons, the window's buttons, menu items, the segmented control |
| `field` | a field's outline, the text field and the select |
| `dialog` | a modal question, and a window's own dialog; a modal's `frame`, its `close_button` and the actions of its `footer` |
| `popover` | a form below its button, a `menu` below its button with its `menu_head`, and a popup's `frame` |
| `alert` | an error with its hints; a `strip`, a framed line of what a page shows by, with its actions, in a `panel`, its frame, which a bar of controls takes too |
| `states` | the empty, loading and disabled states |
| `output` | a long report as a window of lines around an anchor, which follows its end; a short one whole (`lines`) |
| `text_select` | the selection of text over rows, and its copy |
| `recent` | the recent entries as a button with a menu, each one forgotten alone or all at once |

```sh
cargo test -p leia-widgets
```

The app's patterns screen (`leia-gui --screen patterns`) shows them with made-up data.
