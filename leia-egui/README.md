# leia-egui

leia's GUI, the executable `leia-gui`: a desktop frontend for leia in Rust with
[egui](https://github.com/emilk/egui), over `leia --rpc` (ADR 0138). It is Stage 4 of
`docs/tasklist.md`. It lives in this repository and ships in leia's zip (ADR 0152), but isn't a
Gradle module: Gradle never runs cargo. The user's side is in `leia-app/src/dist/README.md`, "The
GUI".

It began as a look-and-feel prototype and tries out a flat, minimalist look, the one web developers call "shadcn/ui" or
"Linear-style", on the first screens of leia's state ladder (`docs/ui/features.md` in leia):

- **the shell**: a sidebar whose places are enabled by what the open index can do, which
  collapses to a rail of icons (by itself below 900 px, or with its toggle or Ctrl+B), and the
  window's own title bar in place of the window manager's;
- **keyboard hints**: holding Ctrl alone for a moment shows a key cap on what a key reaches, and
  the shortcuts work (see below);
- **responsive**: the content keeps its width up to the window's and is centred, and below 640 px
  of content it is compact: smaller margins, stacked columns, the runtimes' table folded;
- **themes**: zinc dark, zinc light, Nord, Nord Aurora and Acronym, from the title bar's Appearance button or Ctrl+T,
  kept between runs;
- **keyboard-only use**: Tab and Shift+Tab reach every control in the order it is seen, with a
  focus ring that shows only when the focus came from the keyboard; F6 jumps between the sidebar,
  the title bar and the content; no control holds on to Tab;
- **zoom and motion**: Ctrl +/−/0 and Ctrl with the wheel zoom from 75 to 200 % in steps of 10 %,
  a notch a step, the new zoom shown as a percentage in the window's middle for a moment, and
  the layout adapts as to a narrower
  window; reduced motion stops the animations and the spinner;
- **Open**: the path with leia's browser and the recent paths in a menu beside it, each with a
  trash can that forgets it and Clear all below them (↑/↓ step through them in the path), the
  `Directory` and the reader, the open with its errors, and what was opened;
- **Runtimes**: the runtimes with their states, the unused files, the mirror, the install with
  its progress and its retry question, and the outcome;
- **Overview**: the statistics, the fields sorted by a header, the top terms, the counts and the
  stored fields scan as jobs, and the hand-offs to the terms: a field's Terms (or Point tree, or
  HNSW graph) and Enter on a top term;
- **Terms**: the fields with postings, points, vectors or doc values; a field's terms from a term
  sought on and a term's postings, through the documents' filter where one is set; a point field's
  BKD tree down to a leaf's points, decoded by leia's `formatValues` in the format chosen; a vector
  field's HNSW graphs, a node's neighbours and the walk from node to node; a field's doc values, a
  sorted field's values from one sought on, their count (Ctrl+A) and their comparison with the
  terms (Ctrl+K), each a job; a posting, point or node opens its document, a value its search;
- **Documents**: a document's fields, sorted by a header, the empty ones hidden or not; the
  selected field's flags in words, how it is indexed, its norm and the length it stands for, its
  stored values, doc values in the number format chosen, its vector, its term vector and the
  rebuild of its terms and points as a job; the steps through the documents, the segments with
  the pin and the filter; a posting from the terms with where its term occurs, and the walk through
  the term's documents (Previous and Next, which step the terms); the documents that store a
  field, from the overview; and the viewer of a value whole, in a dialog: text, hex, JSON
  pretty-printed or split at delimiters, a cut value fetched whole;
- **Search**: a query line in each mode the index has, its toggles and its settings as popovers,
  the hits as a window that scrolls apart from the selection, a hit's highlights, explanation (a
  tree whose parts that match are open and the others folded), why a document doesn't match, with
  a link to each hint's term or field, and value with every match, the regex scan and the recall check as jobs, and the hits handed to the
  documents, one at a time or as their filter;
- **Commits**: the commits of each index directory, newest first, the opened one marked and an
  unreadable one with why, read again on request; the picker of the index directories when the
  open path has several; the selected commit whole, its segments as a bar by size, each one's
  deleted share red at its end and a segment chosen on it, and in a table, and the details of
  the commit (counts, merge hints, user data, disk usage, files) or of the segment (documents, its merge
  hint, versions, codec, generations, diagnostics, attributes, codec and field formats, disk usage, files),
  whichever was chosen last, the merge hints' count under the bar; a segment's documents on the documents, pinned, where leia says they are, and a
  document's segment from the documents. It needs no reader: an index opened without one shows
  its commits too;
- **Check**: Lucene's CheckIndex over the indexes of the open path: each index with the segments
  of its latest commit, marked to check them alone (nothing marked checks everything), the level
  and the threads the runtime offers, the check as a job with Cancel, its outcome as ✓ or ✗ per
  index and segment with the problems worded, and its report as it comes, following its end until
  you scroll up, a window of lines that leia moves as you scroll. It needs no reader either;
- **Analysis**: a text and what the analyzer makes of it, step by step: the steps as a chain of
  chips, the text after a char filter, the tokens after the tokenizer and each filter as a window
  that scrolls apart from the selection, and the selected token's attributes; the field it is
  analyzed for; the analyzer in a dialog (standard, a preset with the options it takes, or a
  custom chain of components with their parameters, and the shingles and token limit around it),
  which leia tries and keeps or refuses with why; the auto stop words as a job; a field from the
  overview and a document's value from the documents. Its session needs no index and outlives
  each, and the search analyzes its queries with its analyzer;
- **Back**: a hand-off keeps the place it came from, with where its view was (the terms', the
  documents', the search's and the commits' marks), and Back in the title bar or Alt+← returns
  there.

Every view is leia's: the screens draw the `OpenView` and the `RuntimesView` of leia's screen
sessions (ADR 0140, ADR 0148, ADR 0150), and keep nothing but what is being typed.

A place that can't be used yet stays in the sidebar, faint, and can still be entered, with the
mouse, the keyboard or its Ctrl shortcut. Its tooltip and its page say what it lacks, and the page
offers what helps (SH-2):
- an index: Open an index;
- a reader: Open with a reader, and Install runtimes when the index's runtime is missing;
- a feature of the index's runtime;
- for the analysis, a loaded runtime.

## Run

It needs a built leia (`./gradlew :leia-app:leiaFolder` at the root) and a Java 25 for it. A debug
build runs the `leia` script of `leia-app/build/leia/`; a release build the one beside `leia-gui`,
as the zip has it:

```sh
cd leia-egui
JAVA_HOME=~/.gradle/jdks/eclipse_adoptium-25-amd64-linux.2 cargo run
cargo fmt --all --check && cargo clippy --workspace -- -D warnings && cargo test --workspace
LEIA=../leia-app/build/leia/leia cargo test -- --ignored   # the wire tests, through a real leia
tools/sshd/sshd.sh up                                # a real sshd on 127.0.0.1:2222 for remote mode (tools/sshd/README.md)
```

If leia can't start, or ends, the window shows its last lines on stderr and what helps, and offers
to connect to a remote leia instead.

### A remote leia

Tools → Remote (Ctrl+9) runs leia on another machine over the system's ssh (leia's ADR 0157):
`ssh -T -x … -- <destination> "<command> --rpc"`, with your `~/.ssh/config`, agent, keys,
`ProxyJump` and `known_hosts`. The destination is a host name or an alias of `~/.ssh/config`,
`user@` before it where needed, or `ssh://user@host:port` for another port; the key file, if
given, is a private key on this machine that ssh gets as `-i` and tries alone, which its button
chooses in leia's browser over this machine's folders, from `~/.ssh` while the field is empty; the
command, `leia` by default, is run by the host's shell and may be a
path (`~/leia/leia`) with leia's options (`--server /opt/es`). What ssh asks, the host's key to
trust, a password or a passphrase, comes as a dialog: leia-gui is ssh's `SSH_ASKPASS`, which hands
the question back to the window over a loopback connection with a token; no answer is logged or
kept. The GUI switches once the remote leia answers, so a failed attempt changes nothing, and
Disconnect (the title bar's `Remote · <host>` badge, or the place) starts a local leia again. The
Log's Connection source has the command line, the connections and every line ssh wrote; Verbose ssh
adds its debug lines. Everything is the host's, but an export, which goes to this computer or to
the host, this computer first, and the Converter, which needs a leia on this computer (leia's
ADR 0158); each path browser says which machine it lists. The last 8 hosts are kept in the settings. Askpass needs OpenSSH 8.4 or
newer; without it, use key authentication through an agent.

```sh
cargo run -- --remote ana@index-host --remote-leia '~/leia/leia' --remote-key ~/.ssh/index_ed25519
```

| Option | |
|---|---|
| `--leia <script>` | leia's script (else `$LEIA`, else the one beside `leia-gui`, else, in a debug build, `../leia-app/build/leia/leia`) |
| `--screen <place>\|patterns` | the place to start on, by its title in the sidebar (`open`, `overview`, `terms`, …, `jars`, `log`, `remote`); `patterns`, in no sidebar, shows the shared patterns for screenshots beside their frames |
| `--pattern <name>` | the pattern `--screen patterns` starts on: `table`, `split`, `jobs`, `errors`, `states`, `blocked`, `dialog`, `popover`, `output`, `browser` or `remote` (ssh's questions as dialogs); `jobs`, `dialog`, `popover` and `browser` open their popup at the start, `browser` the path browser over a made-up home |
| `--open <path>` | opens a path at the start, on the remote leia with `--remote`, and shows its overview, or its commits without a reader, unless `--screen` names the place |
| `--remote <destination>` | connects to a leia on a host over ssh at the start, without a local leia (leia's ADR 0157) |
| `--remote-leia <command>` | the command that runs leia on the host, `leia` by default; `--rpc` is appended |
| `--remote-key <file>` | the private key, on this machine, that ssh uses (`-i`, with `IdentitiesOnly=yes`); else ssh's own keys, agent and config |
| `--ssh <program>` | the ssh program (else `$LEIA_GUI_SSH`, else `ssh` on `PATH`, else, on Windows, the OpenSSH Windows ships) |
| `--no-reader` | `--open` opens it without a reader: only its commits and the check |
| `--screenshot <png>` | once nothing has run for a second, saves the window and quits |
| `--size <w>x<h>` | the window's size (1280x800; at least 560x420) |
| `--collapsed` | starts with the sidebar as a rail |
| `--hints` | shows the keyboard hints all the time, for screenshots |
| `--native-frame` | keeps the window manager's title bar and frame instead of the window's own |
| `--renderer auto\|dx12\|vulkan\|gl` | the wgpu backend to prefer, for this run (else `LEIA_GUI_RENDERER`, else the one saved, else `auto`); see below |
| `-h`, `--help` | prints the options and quits; a release on Windows prints to the console it was started from |
| `--theme zinc-dark\|zinc-light\|nord\|nord-aurora\|acronym` | the colour theme, for this run |
| `--lang <code>` | the language, for this run and not saved: `en`, `de` or one of the user's that leia's `getLanguages` reports; without it, `LEIA_LANG`, else the language saved, else `en`; an unknown code gives English, says so on stderr and in About |
| `--zoom <factor>` | the zoom, 0.75 to 2, for this run |
| `--reduced-motion` | no animations, no smooth scrolling, a still spinner |
| `--tab <n>` | presses Tab n times at the start, for screenshots of the focus |
| `--type <text>` | (repeatable) types a text into the focused field, in its order among the `--press`es: `--screen search --open <index> --press ctrl+f --type "title:lamp" --press enter` |
| `--press <key>` | (repeatable) presses a key once nothing runs, after the Tabs, for screenshots of what it leads to: `ctrl+a`, `ctrl+shift+s`, `tab`, `arrowdown`, `enter`; for example the overview counted and sorted, `--screen overview --open <index> --press ctrl+a --press ctrl+f --press ctrl+s --press ctrl+s` |

The theme, the zoom, reduced motion, the file dialog and the renderer chosen in the app, and the
hosts connected to, are kept in `$XDG_CONFIG_HOME/leia-egui/settings` (else `~/.config/leia-egui/settings`, on
Windows `%APPDATA%\leia-egui\settings`), as `key = value` lines. The language chosen there is leia's, saved through `setLanguage` in the `language` file of
leia's config folder, which the TUI's `N` shares. A flag beats the file and isn't saved. Without a choice of its own, reduced motion follows
GNOME's `enable-animations`, where `gsettings` is there.

`design/shots.sh` takes every `design/egui-*.png` with these flags, or only those whose names start
with the words given (`design/shots.sh check terms-points`; `--list` names them). `--lang de`
takes them in a language, to look for clipped texts, into a new temporary folder or the one of
`--out <dir>`, leaving `design/` as it is. Each shot runs in
a home of its own, `/home/ana`, in a user namespace: leia as the zip installs it (`~/leia`), the
indexes it opens (`~/indexes`), a history of recent paths and empty settings, so that no path of
the machine shows. It needs a built `leiaFolder`, the demo and test indexes, Lucene's analysis
modules and `unshare` with unprivileged user namespaces. A key on a table that has just taken the
focus needs a frame of its own, so the recipes put `--press f7`, which nothing takes, between them.
The Go to menu of `egui-search-go-to.png` is a popup that `--press` can't open; it is taken by hand.
The `remote-*` shots connect through `~/bin/ssh`, a fake that asks to trust the host's key through
leia-gui as askpass and then runs `~/leia/leia`, the "remote" leia.

The window draws its own title bar: drag it to move the window, double-click it to maximize, and
resize from the edges. Should a compositor not move or resize a window without decorations,
`--native-frame` gives the window manager's frame back.

The renderer (`src/renderer.rs`): on Windows, wgpu chooses among DX12, Vulkan and OpenGL, the most
powerful adapter first. Over Remote Desktop that may be Vulkan, whose frames flicker there, the more
with a dialog open, and DX12 and OpenGL don't; in a remote session
(`GetSystemMetrics(SM_REMOTESESSION)`), `auto` therefore prefers DX12, then OpenGL. Appearance's
Renderer, or `--renderer`, prefers another, from the next start, since eframe makes its renderer
once; Appearance and About show the backend and adapter in use. A choice is a preference: without
an adapter of it, the most powerful there is draws, so that a saved one can't keep the GUI from
starting. wgpu's own `WGPU_BACKEND` still limits the backends there are.

### Shortcuts

Hold Ctrl to see them. The keys are the TUI's, so that both frontends teach the same ones.

| Keys | |
|---|---|
| Ctrl+O, Ctrl+1 … 8, Ctrl+D, Ctrl+Shift+X, Ctrl+L, Ctrl+9 | Open, the index's places, Analysis, the Converter, Runtimes, Jars, Log, Remote (where they can be entered) |
| Ctrl+Shift+R, Ctrl+Shift+W | reopen the open index if its latest commit changed, close it (the title bar's badge has both, and says how the reopen went) |
| F1 | About: leia's version, the Java, the runtimes and why one isn't loaded, the open index, the notices |
| Ctrl+B | collapse or expand the sidebar |
| Ctrl+Enter | the screen's primary button: Open index, Install, Done |
| Ctrl+N | open with or without a reader (Open) |
| Ctrl+R | read the runtimes again (Runtimes), the commits (Commits), list the check's indexes again (Check) |
| Ctrl+A | mark every index to check, or clear the marks (Check) |
| Ctrl+F | the seek line (Terms), the field seek (Documents) |
| Ctrl+Shift+F | only the postings the documents' filter matches, or all (Terms, with a filter) |
| Ctrl+G | the Go to line (Documents) |
| Ctrl+[, Ctrl+] | the walk through the term's documents, back or on (Documents, from a posting) |
| Ctrl+,, Ctrl+. | the segment before, the next (Documents) |
| Ctrl+P | pin the segment, or unpin it: the steps stay in it (Documents) |
| Ctrl+V | the viewer of the selected field's values (Documents, outside a text) |
| Ctrl+I | rebuild the selected field's terms and points (Documents) |
| Ctrl+Shift+B | clear the documents' filter (Documents) |
| Ctrl+N | the next doc values' number format (Documents) |
| Ctrl+E | hide the empty fields, or show them (Documents) |
| Ctrl+S, Ctrl+Shift+S | sort the fields by number or name, the other way (Documents) |
| Ctrl+F (or /), Enter | the query line, and search (Search) |
| Ctrl+M | the next mode the index has (Search) |
| Ctrl+P, Ctrl+S, Ctrl+H | the parser or More-Like-This, the similarity and sort, the stored fields per hit, as popovers (Search) |
| Ctrl+Shift+S | reverse the first sort level (Search) |
| Ctrl+X, Ctrl+V | explain the selected hit, view its value with every match (Search) |
| Ctrl+Shift+P | pin the explanation, or unpin it; another hit explained is compared with it, clause by clause (Search) |
| Ctrl+K, Ctrl+E | the recall check, exact or approximate (Search, nearest vectors) |
| Ctrl+A, Ctrl+I, Ctrl+N | AND or OR, the regex's case, the doc values' number format or hex (Search) |
| Ctrl+[, Ctrl+] | also the walk through a search's hits (Documents, from a hit) |
| /, Ctrl+Enter | the text, and analyze it (Analysis) |
| ←, → | the step before or after (Analysis, outside the text) |
| Ctrl+E, Ctrl+W | the analyzer's dialog, the auto stop words' (Analysis) |
| Ctrl+R | analyze the text again (Analysis) |
| Ctrl+F, Ctrl+Shift+F | the next or previous field, through Any field (Analysis) |
| Ctrl+Shift+D | drop the field's own analyzer (Analysis) |
| Ctrl+← →, Ctrl+Enter | the analyzer's kind, and try it (Analysis, the analyzer's dialog) |
| Ctrl+Shift+E | Export…: a field's terms (Terms), the document (Documents) |
| Ctrl+Shift+C | the document's JSON to the clipboard (the export's dialog) |
| Ctrl+Shift+J | the title bar's running work, where there is any: an export hidden, the Converter's copy; Esc closes it |
| Ctrl+Enter | add the jars of the line (Jars) |
| Ctrl+Shift+C | the log's records to the clipboard, as `leia.log` has them (Log) |
| Ctrl+T | the next colour theme |
| Ctrl +, Ctrl −, Ctrl 0 | zoom in, out, back to 100 % |
| Ctrl and the wheel, a touchpad's pinch | zoom in or out, a step a notch |

Without Ctrl:

| Keys | |
|---|---|
| Tab, Shift+Tab | the next or the previous control |
| ↑/↓/←/→ | the nearest control that way; in the path, ↑/↓ step through the recent paths |
| Enter, Space | press the focused control |
| F6, Shift+F6 | the next or the previous region: the sidebar, the title bar, the content |
| Esc | in the retry question, stops the install, as in the TUI; in the export's dialog, cancels it, or hides a running export in the title bar's jobs; on the Converter, stops a running copy, or goes back from a failed one |
| Enter, in the export's or the Converter's path | export, or write the copy; after "Overwrite it?", Enter again overwrites |
| ↑/↓, PgUp/PgDn, Home/End, Enter | in a table: move the selection, which the scroll follows, and activate it; the table is one Tab stop. Scrolling with the wheel or the bar leaves the selection where it is; leia sends the rows scrolled to, and the next page at the end (ADR 0153) |
| Alt+S, Alt+Shift+S | in a table: sort by the next titled column, or the other way round; a click on a title does the same. A list leia sends a window of is loaded whole to be sorted, with Stop on its last row meanwhile (leia's ADR 0170) |
| ←/→ | on a split's divider: move it by 24 px |
| Alt+← | back to the place a hand-off came from |
| Enter, on the terms | what the selection leads to: a field's terms, a term's postings, a cell opened, a node's neighbours, the walk on to a neighbour |
| Backspace, on the neighbours | the walk's node before |
| ←/→, on the documents | the document before or the next, through the filter's matches while one is set |
| Enter, on a document's fields | the selected field's term vector |
| Esc, on the documents | cancels the rebuild or the filter's build |
| Enter, on the commits | from a commit, its segments; from a segment, its documents, pinned |
| Space, Enter, on the check's indexes | mark the index or segment, or clear it; check the marked, or everything |
| Esc, on the check | cancels the check |
| ↑/↓, PgUp/PgDn, Home/End, ←/→, in a report | scroll it, sideways too; scrolling up stops it following its end, End or Follow starts it again |
| ←/→, in the viewer | the value before or the next; T, H, J, D the modes; M and Shift+M the matches; Ctrl+C copies the value as shown; Esc closes it |

With the mouse: a click on a row selects it, on its text too, and a double click activates it;
dragging over a text selects it, and Ctrl+C copies the selection. A right-click on a text offers
**Copy**, the text in full, even where it is cut short with "…"; on a table's row, **Copy** (the
cell under the pointer) and **Copy row** (its cells separated by tabs, as a spreadsheet takes them);
in a report, **Copy line** and **Copy the lines loaded**.

`LEIA_EGUI_DEBUG_KEYS=1` prints on stderr the key events and modifiers egui receives.

`LEIA_OPTS` reaches leia's JVM. For example, `LEIA_OPTS=-Dleia.runtimes=<empty folder>` shows
every runtime missing without touching the real ones.

## How it is built

| Path | |
|---|---|
| `build.rs` | reads `../docs/rpc/leia.openrpc.json` where it is, and generates every record as a Rust type (typify) and a type per method, with its params and result records (`x-leia-params`), so that nothing of the protocol is written by hand; for a Windows target, it links `leia-gui.exe`'s resource through `winresource` (`rc.exe`, or MinGW's `windres`): the mark as an `.ico` of PNGs from 16 to 256 px, and the version information (product leia, the crate's version, the copyright of `NOTICE`) |
| `src/rpc.rs` | the client of `leia --rpc`: newline-delimited JSON-RPC 2.0, a reader thread, a `Pending` per call that the UI polls each frame, the `sessionChanged` notifications; started from the command an `Endpoint` builds, its stderr into the connection's log |
| `src/remote/` | remote mode (leia's ADR 0157): `endpoint.rs`, the script or ssh's command line and the ssh program; `askpass.rs`, leia-gui as ssh's askpass helper and the loopback server that hands ssh's questions to the UI, with `classify`; `connector.rs`, an attempt that switches once `version` answers, with why one failed; `log.rs`, the connection's log of the Log's Connection source; `local_files.rs`, this machine's folders as `listDirectory` answers, for the key's browser; `mod.rs`, what outlives each leia (`Remote`) |
| `src/screens/remote.rs` | the Remote place (SH-11): the form, the attempt, the connection with Disconnect and Reconnect, the title bar's `Remote · <host>` badge, and ssh's questions as dialogs; `main.rs`'s `Root` holds the app of the leia it talks to and switches it |
| `src/session.rs` | a screen session's lifecycle (ADR 0140), generic over its view: started with its screen's `start…` (lazily, once shown), the newest view by version, one `get…` at a time when `sessionChanged` names a newer one, the notifications that come before the start's answer kept, `closed` and `SESSION_NOT_FOUND` as its end, `closeSession` |
| `widgets/` | the crate `leia-widgets` (leia's ADR 0169), egui alone: no protocol, no eframe, no Fluent; its texts are `words::Text`s, which `src/words.rs` maps to `gui-*` keys. `src/theme.rs`: the themes' palettes as egui's visuals, Inter and Lucide, the compact width, reduced motion, and the page's bottom edge, from which a pane that fills the page takes its height (`room_below`), the same as the page scrolls, and the widgets, each with its focus ring: buttons (through `widgets::button`), badges, key caps, icons, checkbox, radio, switch, segmented control, card, progress, the content's trailing column |
| `src/appearance.rs` | the Appearance button and its popup: the theme, reduced motion, the zoom |
| `src/settings.rs` | the settings file, the file dialog and the hosts connected to included |
| `src/format.rs` | numbers with their thousands apart, a share in percent, and a field's postings, doc values, points and vectors in the TUI's words |
| `widgets/src/` | the patterns the screens share, as the frames draw them: `table.rs` the table (leia's ADR 0169), which reads a `TableSource` and tells its `TableEvents`, or a `TableResponse`, what was asked once drawn: a row selected or activated, a sort, the rows to load, Stop; over `WholeRows`, a list that came whole and sorts itself by each column's `SortKey` (`table/sort.rs`: text naturally and without case, numbers, bytes, missing last, a tree's siblings under their parent), or `Windowed`, a window of a list (ADR 0141) that its session sorts whole (ADR 0170), its last row saying how far the load got, with Stop, or why it can't sort; its rows outside the window as placeholders, the selection moved by the keys and clicks (on a cell's text too), a scroll past the window or to the loading row asked of its session apart from the selection (ADR 0153), room kept for the scroll bar, the wheel kept while it scrolls, also at its ends, so that the page doesn't move, a right-click's Copy and Copy row (`show_copyable`), every titled column sorting by a click or Alt+S and Alt+Shift+S, the sorted one with its arrow (ADR 0130); `split.rs` the list and its details beside each other, or stacked when compact; `alert.rs` errors and their hints (SH-7); `states.rs` the empty, loading and disabled states (SH-2); `dialog.rs` a modal question; `popover.rs` a form below its button; `button.rs` the buttons, 28, 32 or 36 px high by their size whatever their label, with an icon, a status dot and a chevron that turns as its popup opens (the popover's button, the index badge, the jobs indicator), an icon's square button and the window's own buttons, a menu's item of one height with its icon and shortcut, and the segmented control, as high as a field; `bands.rs` a pane that fills a height exactly, a head band, the body and a foot band, so that panes side by side have their tables at one top and one bottom; `field.rs` a field's outline, every field's, as wide as asked and as high as a regular button, or a small one's, the text field and `Select`, both of a field's height by default and of a small button's in a toolbar of them; `output.rs` a long report as a window of lines around an anchor (ADR 0146 §6), following its end until scrolled up, its lines outside the window as placeholders, a scroll past the window or a change of following asked of its session, sideways by the widest line, its text selected as a text field's (a drag, Shift, a double click for the line, Ctrl+A) and copied with Ctrl+C or the menu, the selection kept by line and column as it scrolls, and Copy line |
| `src/widgets/` | the app's widgets that need leia's methods or the system: `path.rs` a path typed, and a button at its right that opens the system's file dialog where it lists this computer, else leia's own browser; `picker.rs` that system's dialog (rfd, leia's ADR 0168), parented to leia's window, with leia's browser in its place where the desktop has none; `browser.rs` that browser (SH-10, ADR 0156), a modal listing leia's machine through `listDirectory`, wherever leia runs: the location line, Up, the breadcrumbs, the home and the roots, the entries as a table sorted by its headers, the hidden ones on Ctrl+H, a file's name to write, and New folder through `createDirectory` where something is written, which leia refuses in an index folder; `jobs.rs`, running work, inline and in the title bar's popover (SH-6) |
| `src/shell.rs`, `src/screens/` | the sidebar, expanded or as a rail, and the title bar; the open and the runtimes screens; `overview.rs`, the overview (OV-1 to OV-5): the statistics, the fields sorted by a header, where a field's schema differs across segments (the count under Segments, a mark beside the field, its findings in its details, the index's own in a callout), the selected field with its top terms once counted, both down to the page's bottom, the term counts and the stored fields scan as jobs with their Cancel, Ctrl+A, Ctrl+F, Ctrl+S (Shift the other way) and Esc, its session started once the place is shown and again after another open, and stacked below 860 px; `terms.rs`, the terms (TE-1 to TE-7): the fields with a filter of their names, the middle list (terms, cells or graph rows) and the details (postings, a leaf's points or a node's neighbours), each a table over its window that selects and opens through the session, the three in the same bands, their tables at one top and one bottom, the session's focus and the keyboard's kept in step, the hand-offs sent once the session is live, the point values decoded through `formatValues`, the field a select below 860 px, a scroll past a window sent as `scrollTerms`, a posting, point or node handed to the documents, the walk's steps and the documents' filter; `documents.rs`, the documents (DO-1 to DO-8): the header's steps, the strips of a posting's term and of the filter, the fields (a table over the whole rows, sorted by a header, with the field seek, hide empty and the number format) and the selected field's details, its jumps (the terms, and in Go to the search, the analysis and the commit; Ctrl+J), the hand-offs from the terms, the overview, the search and the commits, and `documents/viewer.rs`, the viewer, the TUI's `Viewer` in Rust (leia's ADR 0142 §5): the values of a field, the modes with their formatting, wrap and hex rows, the whole value fetched with `getStoredValue`, the matches and the copy; `commits.rs`, the commits (CO-1 to CO-4): the picker of the index directories, the commits and the segments, each a table over the whole list, the details of whichever was chosen last (the frontend's, kept with each mark), the commit and segment in the TUI's words, their merge hints and the hints' count under the bar, which shows the commit's, their disk usage by structure, each group with a bar of its share (CO-5), Read again (Ctrl+R), the jump to a segment's documents where the view says they are, a document's segment from the documents, its session started once the place is shown, with or without a reader, and stacked below 860 px; `check.rs`, the check (CH-1 to CH-3): the toolbar of the level, the threads, Mark all and the check, the indexes and their segments in a table with their marks (an index's box says all, some or none) and outcomes, the cursor the screen's own, the check as a job with Cancel and Esc, a BAD outcome's problems, and the report in `widgets::output`, a new one for each check, List again (Ctrl+R), its session started once the place is first shown, with or without a reader; `log.rs`, the log (SH-5): the level shown, which leia logs at too, Copy all (Ctrl+Shift+C), the records in `widgets::output`, selected and copied as text, with what a copy took, its session started as the place is shown and closed as another is; `jars.rs`, the jars (EX-1, EX-2): the line of a jar or folder with the browser choosing a jar or a folder of jars, the add's outcome by kind, the jars added and, folded, Lucene 10's runtime's, which lead the chain, and a note while that runtime waits; `about.rs`, About (SH-1), the dialog of the title bar's ⓘ and F1: the version and build, the Java, the runtimes with where they came from or why not, the servers, the open index and why it has no reader, and the notices, leia's `NOTICE` and `THIRD-PARTY.md`, embedded; `index.rs`, the title bar's menu of the open index (OP-4, OP-5): Reopen and Close, Ctrl+Shift+R and Ctrl+Shift+W, with the last reopen's outcome, the Opened card's buttons too; `src/history.rs`, the places Back returns to, with their marks; and `patterns.rs`, the test screen of the widgets (`--screen patterns`), with a list of made-up terms that answers its windows after 250 ms |
| `src/window.rs` | the window's own frame: dragging, maximizing, the window buttons, the resize edges, the outline |
| `widgets/src/keys.rs` | the keyboard hints (when they show, the floating key caps and the legend), whether the focus shows, and the regions of F6 |
| `widgets/src/icons.rs` | the icons as Lucide's codepoints |
| `src/list_sort.rs` | a windowed list's sort as its table shows it, and a header as the column `orderTerms`, `orderSearch` or `orderAnalysis` sorts by (leia's ADR 0170) |
| `src/failure.rs` | the window shown when leia can't start or ends, or the connection to it did, with Connect to a remote leia…, Reconnect and Back to local; and `--remote`'s, before any leia |
| `src/app_icon.rs`, `src/icon_pixels.rs` | leia's window icon, the sidebar's mark (a rounded square with an "l") rasterized at 256 px by `icon_pixels`, which uses the standard library alone, so that `build.rs` draws the exe's icon with it too |
| `src/values.rs` | the texts of points and doc values' numbers from `formatValues`, asked for in batches and kept, which the terms and the documents share |
| `src/wire_test.rs` | the views of both windows decoded through a real leia, a whole install included, the overview's and the commits' sessions ended by another open and started again, without a reader too, the overview's count, sort and stored fields scan, the terms' postings, seek, point tree, graph walk and mark, and the documents' steps, sort, rebuild, a posting with the walk, the storing filter handed to the terms, and a mark, and the commits: the opened commit whole, a segment's documents pinned and the document's commit back, a mark, read again, and without a reader, and the check: a segment marked, at level 1, without a reader, its report followed to its end and scrolled to the top, and a check cancelled (`LEIA=… cargo test -- --ignored`; the Lucene 9 index that `./gradlew build` writes, or `LEIA_INDEX`) |
| `design/` | the FigCraft design (`leia-egui.figcraft`), its frames as PNGs, the egui screenshots beside them (`egui-*.png`, `egui-patterns-*.png` beside `patterns-*.png`), taken by `shots.sh`, and `src/` that builds the frames (`python3 design/src/frames.py [slug …]`): `tokens.py` the palettes, `ui.py` the components, `shell.py` the sidebar, the title bar, the Appearance popup and the hints, `frames.py` the screens, `overview.py` the overview (`overview-*.png`: counted and sorted in each palette, scanning, two indexes with one skipped and a field not counted, compact), `terms.py` the terms (`terms-*.png`: a term's postings from the overview's hand-off in each palette, a seek, the documents' filter, a point tree down to a leaf, an HNSW walk, the states, compact; with the jumps out, which come with their screens), `documents.py` the documents (`documents-*.png`: a document with its body's term vector in each palette, a posting from the terms with the walk, the filter, a rebuild with the segment pinned, the jumps menu, the viewer as text, hex, JSON and delimited, the states, compact; it draws egui's monospace font, Hack, which `frames.py` copies from cargo's registry), `search.py` the search (`search-*.png`), `analysis.py` the analysis (`analysis-*.png`: a custom chain's tokens, fox stacked on foxes, in each palette, a char filter's text, the analyzer's dialog as a custom chain, a preset, refused and with its component picker, the auto stop words found and running, a document's value, no index, the states, compact), `commits.py` the commits (`commits-*.png`: the opened commit in each palette, a segment with its documents a jump away, an older commit, a segment merged away, without a reader, several index directories with an unreadable commit, the states, from the documents, compact), `check.py` the check (`check-*.png`: the demo before a check in each palette, a segment marked, a check running, done and scrolled up, leia-core's test indexes with problems, without a reader, a Lucene 3 index without levels, the states, compact; with `check_output.py`, the reports leia answered), `patterns.py` the patterns the index screens share (`patterns-*.png`: the windowed table in each palette, the split and its compact stacking, running work with the title bar's jobs popover, errors with their hints, the empty, loading and disabled states, a place that needs a reader, a modal question, a popup form, a long report as a window of lines), `log.py` the log (`log-*.png`: following at INFO in each palette, at FINE, scrolled up and sideways, copied, the level's choices, records dropped, empty, compact), `about.py` About (`about-*.png`: every runtime loaded, a runtime missing and one incomplete with an index opened without a reader, a restart, a refusal and a server, the notices), `jars.py` the jars (`jars-*.png`: none added, added with what they brought, loaded before, a path that isn't there, Lucene 10's runtime unfolded with the note while it waits, compact), `index_menu.py` the open index's menu (`index-menu-*.png`: open, unchanged, reopened, failed, without a reader; `open-opened*.png` and `open-closed.png`, the Open place's card and after a close) |
| `tools/figcraft/` | FigCraft, downloaded locally (ignored): see its README |
| `tools/sshd/` | a throw-away sshd in a podman container, with leia, Temurin 25, the test indexes and a big index, for checking remote mode over a real OpenSSH (`sshd.sh up`, `down`; its keys and aliases in `target/sshd/`): see its README |
| `deny.toml` | `cargo deny check`: the licenses allowed, the advisories |
| `about.toml`, `about.hbs`, `THIRD-PARTY.md` | the licenses of the crates in `leia-gui`, for the zip: `cargo about generate --locked --offline --fail about.hbs > THIRD-PARTY.md` after a change of `Cargo.lock`; the release checks it |

## Release

`./build-dist.sh` at the root builds `leia-gui` with cargo, and `leia-gui.exe` where the target
`x86_64-pc-windows-gnu` and `x86_64-w64-mingw32-gcc` are, and packs them through `leiaZip
-PguiDir=…`. The release workflow builds them on Ubuntu 22.04 and Windows instead, runs `cargo
deny` and the wire tests, and packs the zip from both (ADR 0152).

## Design tokens

The tokens are shadcn/ui's, in four palettes: its zinc, dark and light, and Nord and Nord Aurora
after leia's `nord.theme` and `nord-aurora.theme`; Nord Aurora is Nord with Aurora's orange in
Frost's place, its purple as blue, and the primary's hover a quarter towards the text. `widgets/src/theme.rs` holds them, and `design/src/tokens.py` for the frames, so change the two
together.

| Token | Zinc dark | Zinc light | Nord | Nord Aurora | |
|---|---|---|---|---|---|
| bg | `#09090b` | `#ffffff` | `#2e3440` | `#2e3440` | the window, the sidebar |
| card | `#0c0c0e` | `#ffffff` | `#323845` | `#323845` | cards and dialogs |
| muted | `#18181b` | `#f4f4f5` | `#3b4252` | `#3b4252` | the active place, the segmented control |
| border | `#27272a` | `#e4e4e7` | `#434c5e` | `#434c5e` | hairlines, 1 px |
| input | `#3f3f46` | `#d4d4d8` | `#4c566a` | `#4c566a` | the outlines of inputs and checkboxes |
| fg | `#fafafa` | `#09090b` | `#eceff4` | `#eceff4` | text |
| muted fg | `#a1a1aa` | `#71717a` | `#a5afc2` | `#a5afc2` | descriptions |
| faint fg | `#52525b` | `#a1a1aa` | `#7b88a1` | `#7b88a1` | disabled places, hints |
| primary | `#fafafa` | `#18181b` | `#88c0d0` | `#d08770` | the primary button, checked boxes |
| focus | `#d4d4d8` | `#18181b` | `#88c0d0` | `#d08770` | the keyboard focus ring, 2 px |
| red, green, amber, blue | `#f87171` … | `#dc2626` … | `#bf616a` … | `#bf616a` …, `#b48ead` | the badges' dots, errors |

Inter, Regular and SemiBold, is used at 11 to 20 px, 13 for the body. Corners have a 6 px radius
(8 for cards, 10 for dialogs), the spacing is on an 8 px grid, and only the dialog has a shadow.
Inter is under the SIL Open Font License (`widgets/assets/fonts/OFL.txt`).

The icons are [Lucide](https://lucide.dev)'s, shadcn/ui's own, as the icon font
`widgets/assets/fonts/lucide.ttf` of `lucide-static` 1.87.0 from npm, under the ISC License
(`widgets/assets/fonts/Lucide-LICENSE.txt`). Its codepoints change between versions: with another font,
take them again from the package's `font/codepoints.json` into `widgets/src/icons.rs`.
