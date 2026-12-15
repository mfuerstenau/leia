# ADR 0169 — The GUI's widgets are a library crate, and every titled column sorts

- **Status:** Accepted
- **Date:** 2026-12-15
- **Amends:** ADR 0152 (`leia-egui` is a Cargo workspace of the app and its widget library)
- **Builds on:** ADR 0141 (a long list as a window), ADR 0153 (a window that moves with the rows shown), ADR 0170 (the windowed lists sorted whole in the client)

## Context

The GUI's shared widgets lived inside the app crate: `theme.rs`, `icons.rs`, `keys.rs`, `input.rs` and `src/widgets/`, some 6,000 lines. They reached into the app through `crate::words` (the translator), and a few of them through `rpc` or `screens`. A screen could not tell a standard component from the app's own code, and no other tool could use them.

The table was the most used of them. Only three of its lists sorted: the overview's fields, a document's fields and the path browser, and those only by some columns. Each screen read the table's `TableResponse` (`scroll`, `select`, `sort`, `activate`) and wired the answers by hand.

## Decision

1. **A workspace of two crates.** `leia-egui/Cargo.toml` is the workspace's root, with the app as `.` and `widgets/` as the package `leia-widgets`. The workspace shares its version, edition, license and egui (`[workspace.dependencies]`). `Cargo.lock`, `target/` and the release's paths stay where they are. The library's only dependency is egui, with `default_fonts`. It has no eframe, no serde and no protocol types, and it is `publish = false`.
2. **What moves:**
   - `theme`, whose fonts move to `widgets/assets/fonts/`;
   - `icons`, `keys` and `input`;
   - `table`, `split`, `bands`, `bar`, `button`, `field`, `dialog`, `popover`, `alert`, `states`, `output`, `text_select` and `recent`.

   The app imports them as `leia_widgets::…`, with no re-exports of its own.

   What stays in the app is what needs leia's methods, places or the system: `browser` (`listDirectory`), `path` (`rpc::Call`), `picker` (rfd) and `jobs` (the shell's places).
3. **Words without Fluent.** The library holds no language and no keys. `leia_widgets::words` has `Text`, one variant per text it shows, such as `Copy`, `SortBy { column }` or `Sorting { loaded, total }`. It also has the trait `Words`, which the app installs in egui's `Context`; without it, the library speaks English, for its own tests. The app maps each `Text` to its `gui-*` key (`src/words.rs`), so `i18n_keys_test` still sees every key in the app.
4. **The table, through a source and events.** A table reads a `TableSource`, the rows in the order shown, and tells a `TableEvents` what was asked once it has drawn:
   - `select` and `activate` a row;
   - `sort(Sort)`;
   - `load(row)`, the last row in view where it reaches past the window, which replaces `scroll`;
   - `stop_sorting`.

   A screen whose answers borrow its view collects them in a `TableResponse` (`Table::collect`, `collect_copyable`) and acts on them after drawing. Two sources come ready-made:
   - **`WholeRows`, for a list that comes whole.** It sorts itself by each column's `SortKey`, keeps its sort in the table's memory, and reports the rows' indexes in the data whatever the order shown. With `tree(depth)`, siblings sort under their parent.
   - **`Windowed`, for a view's window.** Its sort is the one the view says. While the session loads the list whole to sort it, the window's last row says how far it got, with Stop. If the session can't sort the list, that row says why (`Sorting::Refused`).
5. **Every titled column sorts.** A click on the title sorts ascending, and a second click descends. Alt+S, while the table has the focus, sorts by the next titled column, and Alt+Shift+S turns the sort around. The keys use Alt because Ctrl+S and Ctrl+Shift+S are the screens' own: the overview's and the documents' sort, and the search's scoring and order. Ctrl+Shift+D is the analysis's. An untitled column, a gap or an icon, is `Column::spacer` and doesn't sort.
6. **`SortKey`** is `Text`, `Int`, `Float`, `Bytes` or `None`.
   - Text compares case-insensitively and naturally, so `seg_9` comes before `seg_10`.
   - `None` comes last either way.
   - Sizes and dates sort by their numbers, never by their text.
7. **The whole lists sort in the GUI.**
   - the commits and segments, and the check's tree;
   - the runtimes, About's runtimes and the jars;
   - the overview's top terms;
   - the terms screen's fields, a node's neighbours and the doc values' top values;
   - a document's term vector;
   - the recall check, the compared clauses and More-Like-This's terms;
   - the path browser.

   The overview's fields and a document's fields stay sorted by their sessions, because the TUI sorts them too. `OverviewSort` gains `POSTINGS`, `DOC_VALUES` and `POINTS_VECTOR`, and `DocumentsSort` gains `FLAGS`, `NORM` and `VALUE`, so every one of their columns sorts. The windowed lists sort in the client (ADR 0170).

8. **Layout and the parts the screens copied** (a second round). The screens set the same gaps,
   cells and text sizes themselves, and kept their own copies of a few small parts that had
   drifted apart. The library now has:
   - `layout`, the boxes egui has, `hbox`, `hbox_top` and `vbox`, each with its gap set once, on the
     design's scale (`GAP_XS` 4, `GAP_S` 8, `GAP_M` 12, `GAP_L` 16, `GAP_XL` 24), `at_right`, and
     `cell`, a fixed width;
   - text roles, `theme::Role`, each a size, a colour and a weight, through `role` and `role_cut`;
   - `details::section` and `details::Props`, the label–value rows of a details pane, which were six
     helpers, and `theme::mono`;
   - `status::outcome` and `status::note`, an icon in a `Tone` and its words;
   - `bands::head`, `bands::head_with`, `table::caption`, `table::caption_pair` and `alert::strip`.

   A layout or text style that fits none of them stays as egui writes it.

   `hbox` is for text and icons. egui places each item once, so a text before a taller control is
   centred on the height known so far (18) and sits high, as the export's "Delimiter" did. A row
   that holds a control is a `layout::row` at the control's `Size::height()`, which centres every
   item on that height, whatever their order.

9. **What still wrote them out** (a third round). The app outside its screens, a gap held in a
   variable, and shapes repeated since then move onto the library too. The library adds:
   - `layout::at_right`, the items at a row's right edge, centred and with their gap
     (`at_right_top` at its top);
   - `layout::flow`, items wrapped onto the next line, for chips and tags;
   - `details::section_with`, a section heading with an action at its right;
   - `status::hint`, a smaller line to know, such as a finding;
   - `theme::role_wrap` and the role `Label`;
   - `alert::panel`, the strip's frame, which a bar of controls takes too;
   - `output::lines`, a short report whole.

10. **Shapes copied between files** (a fourth round). A text whose size, colour and weight are a
    role's is drawn through the role, `theme::row` gives way to `layout::row`, which says its gap,
    and the shapes that were copied from screen to screen become the library's:
    - `popover::frame`, a popup's frame, and `popover::menu` with `menu_head`, a menu below its
      button with its head, which the index's and Remote's badges and the recent entries share;
    - `dialog::frame`, a modal's frame, `dialog::close_button`, its X, and `dialog::footer`, the
      actions at its foot; the auto stop words dialog becomes a `dialog::window`, and the
      analyzer's head a `bands::head_with` (the value viewer keeps its row, whose controls of
      different heights `head_with` would line up at their tops);
    - `status::busy` and `status::busy_hint`, a spinner and what is being done;
    - `theme::inset`, a bordered box on the page's background for what is read in it, and
      `theme::tile`, a small card, each 14 by 12 inside;
    - `layout::cell_right`, a cell whose items sit at its right, for numbers and sizes.

    In the app, `screens::starting` draws what a screen shows before its session's first view.

## Consequences

- `cargo clippy --workspace` and `cargo test --workspace` check both crates, in AGENTS.md's commands and in the release's workflow. `cargo deny` allows the library's path dependency, a crate that isn't published.
- A titled column without a key sorts by `SortKey::None`, which keeps the list's order. The overview's test holds that every header maps to one of its sorts, in either width.
- The patterns screen shows a whole list that sorts and a windowed one that loads whole to sort, with its sorting row and Stop.
- The screenshots of main and the branch differ only where a sortable title now keeps room for its arrow. The second round changes no pixel but two: a long label of the search's and the documents' properties is cut short in its column rather than running over its value, and the analysis token's attributes line up in the column their helper asked for, where they followed each label ragged. The third round changes, deliberately:
  - the stop words dialog's fields and its found words, the jars' kinds, now in the columns their
    code asked for;
  - the analysis's analyzer bar, in the strip's frame, 4 px lower;
  - the doc values comparison's summary icon, now blue;
  - About's warnings, in the text's colour beside an amber icon;
  - the top terms' buttons, 8 px apart rather than 6;
  - a section's detail, a caption and a note, now cut short where they don't fit.

  The fourth round changes, deliberately:
  - the auto stop words dialog, now a window's dialog: 20 px between its parts rather than 16, and
    a click beside it no longer closes it;
  - the analyzer's head, 4 px shorter, its title and line cut short where they don't fit;
  - the index menu's notes, the runtimes' mirror problems and an opened index's skipped folders,
    each a `status::hint` with its icon, its words in the text's colour;
  - About's notices and the converter's plan, 14 by 12 inside; the overview's directories 14 by
    12, its figures as wide as their share of the row, its fields table 8 px narrower, its running
    scans in a card 24 px inside.

## Alternatives considered

- **A column that must be built with its sort** (`Column::left(title, width, sort)`), so that a titled column without one doesn't compile. Each column would repeat what its source knows. The source decides how a list sorts, and a title is enough to say a column sorts.
- **Ctrl+Shift+S and Ctrl+Shift+D for the table's sort,** as first planned. They collide with the search's Ctrl+Shift+S and the analysis's Ctrl+Shift+D.
- **The library over leia's words, through the Fluent files.** It would tie the widgets to leia's languages and keys. A trait of the texts keeps them egui's alone.
