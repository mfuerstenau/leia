# ADR 0155 — Languages through Fluent

- **Status:** Accepted
- **Date:** 2026-12-07
- **Amends:** ADR 0122 (a config item `language` and a merged folder `locales/`), ADR 0136 (a standalone module `leia-i18n`, which joins `SEAM`), ADR 0134 (the converter's plan warnings and schema changes become codes, §7), ADR 0140 §3 (a view carries leia's words as messages, not finished English), ADR 0152 (the GUI embeds `leia-i18n`'s files)

## Context

leia speaks English only, and its words are written in three places:
- **The client** builds about 300 texts in 59 files of `leia-client`. Examples are `ConvertText`, `CheckModel`, `CommitText`, `ExportViews`, `RuntimesModel`, `DocFilter`, `DocumentsViews`, `Reconstruction`, `Units`, `IndexFormat` and `Mirrors`. About 40 `String` components of the `…protocol.app.*` views carry these texts to the frontends finished, such as `ConvertView.progressText`, `ExportView.doneText`, `RuntimesView.hint`, `CheckView.status`, `DocumentsJump.text` and `SearchSettings.sortText`.
- **The server** has about 160 `RpcException` messages, and the converter's plan warnings (`Conversion`).
- **The frontends** write the rest themselves. The TUI does so in its screens, its footers (`Keys`) and its menus. The GUI has about 600 literals of its own, and shows the views' texts verbatim, some of them a second time in its own words.

Numbers are formatted in each place. `Units.count` writes `1204553`, while the GUI's `format::num` writes `1 204 553`. `LogModel` names the levels with `getLocalizedName()`, so the JVM's locale already shows in the log window, and nowhere else.

The lane "Languages (i18n)" of the task list asks for English, the default and source language, and German, in the TUI and the GUI alike. Users can add their own languages and change any bundled text. The mechanism follows another project of the user's, which shares one set of Fluent files between its frontends.

## Decision

1. **Fluent, one set of files,** in the subset of §3.
   - Each language is a folder with one file per area: `<code>/{common,tui,gui,client,keys,language}.ftl`, in `leia-i18n/src/main/resources/leia/locales/`. Beside them is `GLOSSARY.md`, the terms each language uses.
   - Each key starts with its area: `common-`, `tui-`, `gui-`, `client-`, `key-`, `language-`. An attribute is addressed as `message.attribute`.
   - A word that both frontends show is written once, in `common.ftl`: the verbs, the places, the field structures, the log levels, the install's results. A family that the GUI shows capitalized, such as a place's name in the sidebar, has a `.title` attribute beside its value, which the TUI's lower-case text doesn't use. A text only one frontend shows stays in its own file, which is why a column header that the GUI shows too moves to `common.ftl` when the GUI is converted.
   - `leia.jar` holds the files as resources. `leia-egui` embeds the same files at build time: its `build.rs` lists them for `include_str!`, as it already reads `docs/rpc/leia.openrpc.json` in place. There is no second copy, and both frontends show their texts even when nothing else loads.
2. **The module `leia-i18n`.** It is standalone, with the JDK alone, and it holds:
   - `Lang`, the languages: the bundled codes and those of the user's folders, `parse` and `nativeName`;
   - `Tr`, the translator (§4);
   - the parser of §3 and the plural rules of §5;
   - the loader, which reads the bundled files and the user's folders (§8).

   `leia-client` exports it through its `api`. `SEAM` in `Layers.kt` grows by `:leia-i18n`, so that the TUI can render. MCP renders nothing and takes the English fallback (§6).
3. **The format: a subset of Fluent, which leia parses itself.** No Fluent library is used, in Java or in Rust, so that neither side needs CLDR or ICU, and both read the files alike.
   - **Supported:**
     - messages, with a value or attributes or both, and attributes addressed as `message.attribute`;
     - terms (`-brand`), which may carry attributes as notes for the translators, such as `.gender`, but nothing can reference them;
     - references to messages, a message's attributes and terms: `{ other }`, `{ other.title }`, `{ -brand }`;
     - variables, `{ $x }`, whose names may hold `-`;
     - string literals with Fluent's escapes `\"`, `\\`, `\uXXXX` and `\UXXXXXX`, for the characters a text can't hold, such as `{ "{" }`, or that can't start a line, such as `{ "[" }`;
     - comments, `#`, `##` and `###`;
     - multiline values, by Fluent's rule: the lines are joined with line breaks, blank lines at the start and the end are dropped and inner ones kept, the common indent is stripped, and the spaces at the end of the value are dropped (those ending an inner line are kept); a placeable's indent is no text and doesn't count for the common one;
     - select expressions on a variable, with `[key]` variants and exactly one `*[default]`, nested if need be; a key is a name or an integer.
   - **Not supported:** functions (`NUMBER()`, `DATETIME()`, any call), a select on anything but a variable (a term's attribute among them), a term with arguments (`-term(case: "x")`), and number literals in placeables.
   - **A broken file is broken whole.** A file with anything outside the subset, or anything that Fluent would read as Junk, is left out whole, with the line and the reason (§8). leia doesn't recover entry by entry, as Fluent does.
     - The line is where the entry starts in which the problem is, which is where Fluent's Junk starts too.
     - The reasons: `SYNTAX` (Junk, and the escapes Fluent takes but the subset doesn't, `\{` and a surrogate), `FUNCTION`, `TERM_ARGUMENTS`, `TERM_ATTRIBUTE`, `SELECTOR`, `NO_DEFAULT`, `NUMBER_LITERAL`, `DUPLICATE` (an id twice in one file, or an attribute twice in one message, which Fluent allows) and `PLURAL_RULE`. A user's file can also be `UNREADABLE` (not UTF-8), and a folder `BAD_CODE`.
     - CRLF reads as LF, and a leading byte order mark is stripped, where Fluent reads it as Junk.
   - **No bidi isolation.** leia never writes U+2068 or U+2069, so none reaches a terminal or a label.
   - **Two parsers, one behaviour.**
     - `leia-i18n` parses the subset in Java, and `leia-egui/src/i18n.rs` in Rust.
     - A fixture that both test suites read pins what they render: `i18n-cases.json` with its `.ftl` files, in `leia-i18n`'s test resources.
     - In `leia-egui`'s tests, `fluent-syntax`, a dev-dependency pinned with `=`, parses every bundled file and finds no Junk. So the files stay valid Fluent, and translators' Fluent tools, such as Weblate, Pontoon and editors, keep working on them.
   - **Checked against Fluent's parser** (`fluent-syntax` 0.12, 2026-12-07): every construct above parses without Junk, the rules of §5 included as text values. `{ -brand.gender }` as a placeable is Junk in Fluent too (`TermAttributeAsPlaceable`), and a select without a default is Junk (`MissingDefaultVariant`).
4. **Lookup and the translator.**
   - A key is looked up in the chosen language, then in `en`, and so is each message or term it references. A key missing in `en` too returns the key id, and fails an assertion: Java's `assert`, which the tests turn on, and Rust's `debug_assert!`.
   - A referenced message gets the caller's arguments, and a term none. References nest at most 10 deep: a deeper one, or a cycle, shows as `{id}`, as a missing one does (`{$x}` for a missing variable).
   - `Tr` holds the loaded bundles and the language. It is immutable and cheap to copy.
   - It is passed explicitly and never kept in a global, so that parallel tests can run in different languages.
   - Its methods:
     - `t(key)` and `t(key, args)`;
     - `has`;
     - `notice` (§6);
     - `count`, `size` and `date` (§5);
     - `keys` (§5);
     - `withLang`.
   - The Rust side has the same API.
5. **Plurals, numbers, sizes, dates and key names belong to the language,** and each language's `language.ftl` brings them, so that no CLDR data is needed.
   - `language.ftl` holds:
     - `language-name`, the native name the pickers show;
     - `language-group-separator`;
     - `language-decimal-separator`;
     - `language-date-pattern`, in a subset both sides implement alike (`yyyy`, `MM`, `dd`, `HH`, `mm`, `ss`, and literal characters), always in UTC, which the user chose on 2026-12-07: a text that must say so says it itself;
     - `language-plural-zero`, `-one`, `-two`, `-few` and `-many`, each optional: the plural rule (below).
   - The two languages' values:

     | | Groups | Decimal | Date | Plural |
     |---|---|---|---|---|
     | `en` | `,` | `.` | `yyyy-MM-dd HH:mm:ss` | `one = i = 1 and v = 0` |
     | `de` | `.` | `,` | `dd.MM.yyyy HH:mm:ss` | `one = i = 1 and v = 0` |

     So `en` writes `1,204,553` and `4.2 MiB`, and `de` writes `1.204.553` and `4,2 MiB`, in both frontends. This replaces `Units`' ungrouped digits and `format::num`'s spaces.
   - A size under 1024 is its bytes, `1,023 B`; a larger one is in KiB, MiB or GiB, the largest that keeps it at 1 or more, with one decimal rounded half up in integer arithmetic (Java's `%.1f` and Rust's `{:.1}` round ties apart), so `1280` is `1.3 KiB`.
   - The separators and the date pattern come from the chosen language, then `en`, then the built-in `,`, `.` and `yyyy-MM-dd HH:mm:ss`. The plural rule is the language's own, never `en`'s.
   - An argument's integer is `-?[0-9]+` in 64 bits, with no plus sign and ASCII digits alone. A `NUMBER`, `SIZE` or `DATE` that isn't one shows verbatim and selects as text.
   - A number that is data stays unformatted: a document id, a doc value, a point, an ordinal, a byte offset.
   - **The plural rule** is in CLDR's syntax, restricted to integers, so that a rule copied from CLDR's chart works:
     ```
     language-plural-one = i = 1 and v = 0
     language-plural-few = n % 10 = 2..4 and n % 100 != 12..14
     ```
     - The categories are tried in the order `zero`, `one`, `two`, `few`, `many`, and the first whose condition holds is the number's; else it is `other`.
     - The grammar: the operands `n`, `i`, `v`, `w`, `f`, `t`, `c` and `e`, of which an integer has `n` and `i` as itself and the others 0; `%`; `=` and `!=`; a value, a range `a..b` or a list of both, `2,22,32..39`; `and`, which binds tighter than `or`. Everything from `@` on, CLDR's samples, is ignored.
     - A rule that doesn't parse breaks its file.
     - A language without rules knows `other` alone. Its integer keys, such as `[0]` and `[1]`, still match.
   - **Selection.**
     - On a `NUMBER` or `SIZE` argument, as in Fluent: the integer key equal to the number first, then the number's category by the rule of the language the message came from (`en`'s for a message that fell back to `en`), then the default.
     - On a `TEXT`, `KEY` or `DATE` argument: the key as written equal to its value, then the default.
   - **A number argument is one variable.** `$count` shows the number formatted, and a select on `$count` takes its raw value. So a message reads `{ $count -> [one] one document *[other] { $count } documents }`, which is plain Fluent.
   - Month and weekday names aren't needed by any text yet. If they are, they become `language-month-1` and so on in the same file.
   - `keys("Ctrl+Shift+A")` maps a key's names token by token through `key-*`. Under `de` they are Strg, Umschalt, Eingabe, Entf, Pos1, Ende, Bild↑, Bild↓, Leertaste and Rücktaste. Arrows, F-keys and letters stay as they are.
6. **Views carry messages, not texts** (amends ADR 0140 §3).
   - `…protocol.app.i18n` has three new records:
     - `Message(key, args, fallback)`;
     - `MessageArg(name, kind, value)`, with `value` as a string;
     - `MessageArgKind`, one of:
       - `TEXT`, shown verbatim: a name, a path, Lucene's or the OS's words;
       - `NUMBER`, an integer;
       - `SIZE`, in bytes;
       - `DATE`, in epoch milliseconds;
       - `KEY`, another message without arguments, such as a phase's or a level's name.

     The arguments are a list, never a map (hard rule 3).
   - `fallback` is the text in `en`, which the client renders with `leia-i18n`. It renders through a bundled English `Tr` held as a constant in `leia-client`'s `Messages`. That `Tr` makes fallbacks only, never a frontend's language, so §4's "never a global" still holds for what a frontend shows.
   - A view's component that carries leia's own words becomes a `Message`, or `Optional<Message>`, and its `String` is removed rather than kept beside it.
   - A text that is data stays a string:
     - `CheckOutputLine.text`, which is Lucene's CheckIndex output;
     - `LogLine` and `LogCopy`, the log;
     - `PathCandidate.text`;
     - `FormattedPoint.text`;
     - the text analyzed and the text after a char filter, a document's JSON, a query and its rewrite, a step's and a component's name, and the tokens of a rebuild.
   - **Rendering.** A frontend renders a message with `Tr.notice(key, args, fallback)`. It looks up the chosen language, then `en`, then takes the fallback, and it never throws. The frontend formats `NUMBER`, `SIZE` and `DATE` in its language, and renders `KEY` through its own lookup.
   - **Switching.** A language switch renders the views again from their messages, without fetching them anew. A text already shown, such as a toast or a footer notice, keeps its language.
   - **Wording.** The rules are written at the head of `en/client.ftl`:
     - A key is `client-<area>-<what>`.
     - A part with arguments of its own is a message of its own, referenced from the caller's pattern, such as `{ client-failure }`. It shares the caller's arguments (§4). `Messages.embedding` spreads an inner message's arguments into the outer one, so argument names are unique within a family.
     - Data numbers go in as `TEXT`: a document id, an HTTP status, the bytes of a mismatch. Counts go in as `NUMBER`, so English groups them too (`2,048`).
     - A decimal comes from integers, such as `{ $seconds }.{ $tenths }`, and each language writes its own separator.
     - A summary that the frontend joins with ` · ` is a `List<Message>`, one message per part.
     - Text that isn't leia's but sits where a message goes is `client-verbatim = { $text }`.
   - **No frontend's keys in the client's words.** The frontend adds its own keys from facts in the view:
     - The TUI adds ", Esc stops" to a running rebuild and " Esc cancels." to a running check.
     - The TUI chooses the runtimes window's hint suffix by the hint's key.
     - The runtimes view says `reopen` instead of carrying a line with `(o)`.
     - Each frontend words the outcome of an install from the view's `outcome.runtimes`, instead of reading a `summary`.
   - **Thrown words.** An exception whose message a view shows implements `Worded`, with its `Message`. `InvalidInput`, an `IllegalArgumentException`, is what the query lines' syntaxes throw, and `getMessage()` stays English for MCP and the `INVALID_PARAMS` paths. `Messages.of(Throwable)` takes a `Worded` exception's words, else its message verbatim.
   - **What stayed English at first** is now worded too: the analyzer's line (`AnalysisView.analyzerText`, `SearchSettings.analyzer`) with the TUI's forms; the plan's errors as codes (§7); and each mirror's failure, which is a message of its own, `client-install-mirror-failed`, in an `InstallRuntimeResult`'s `details` under the headline `client-install-all-mirrors-failed`, since a message can't hold a list of messages.
   - The log window takes a level's `getName()`, so `getLocalizedName()` and the JVM's locale are gone from it. The names of the levels in its picker come with the frontends' translations.
   - The client's keys are in `client.ftl`. A test checks that every key the client emits exists in `en` and `de`.
7. **The server's words.**
   - A fixed sentence that the server says to a user gets a code where it is made, and the client words it. The first are the converter's (amends ADR 0134):
     - the runtime's `Writer.Change` and `Writer.Warning` carry a kind (`LuceneRuntime.API_VERSION` 30), and so does `Writer.PlanError`, why a copy can't be written (`API_VERSION` 31);
     - the protocol's `ConvertChange`, `ConvertWarning` and `ConvertError` carry a kind and its arguments, which are names, numbers and Lucene's notation, never a sentence: a doc values type, the points' `2×4/1` (dimensions × bytes, `/` the indexed ones), the vectors' `128 FLOAT32 COSINE`, the index sort's `<long: "id">!`;
     - `ConvertText` words them, the view carries the errors' words beside the plan (`ConvertView.errors`), and the console's `--convert` prints their English;
     - `startConvert` refuses a plan with errors with an English `INVALID_PARAMS` that names the kinds, since a frontend never starts one.
   - An `RpcException`'s message stays English, as the server writes it. A frontend shows a headline in its language, keyed by the `ErrorCode` (`client-error-<code>`), with the server's text below it as a detail. The hints (SH-7) are messages of the frontend's.
   - A failure in a view is `client-failure`:
     - An expected one has `failure=expected`, `headline` (a `KEY`), `detail` (the server's text), and `code` and `number`. In English it reads as before, `detail (CODE -n)`, so MCP's results and the tests are unchanged.
     - An unexpected one is `internal` with its `cause`, or `unknown`.
     - A frontend that shows the headline as a title takes the `detail` as the body, as the GUI's open window does.
   - Lucene's and the OS's texts are never translated: exception messages, CheckIndex output, file system errors.
8. **The user's languages and overrides** (amends ADR 0122).
   - A user's files go in `locales/<code>/*.ftl` of each config candidate:
     - `$XDG_CONFIG_HOME/leia/locales/`, then `~/.config/leia/locales/`, then `/etc/xdg/leia/locales/`;
     - on Windows `%APPDATA%\leia\locales\`, then `%PROGRAMDATA%\leia\locales\`.
   - A folder with a new code adds a language.
   - A folder with a bundled code overrides that language message by message: a message of a user file replaces the bundled one of the same id, and every other message stays.
   - The chain of a language is the user's files, then the system's, then the bundled ones. A message missing in all three falls back to `en`, built the same way.
   - A file without `language-name` shows the language by its code.
   - **A broken file** is left out, as a broken theme is (ADR 0096):
     - it is logged as a WARNING, once per file, though `LanguageStore` reads the folders anew on each call;
     - it is named once on the TUI's start screen (`Notice.LanguagesLeftOut`: the first file as `<code>/<file>:<line>`, why, and how many more), after a code that is no language's, and before a theme left out;
     - the GUI's About lists every file left out, whatever language is chosen;
     - why is a word of `common-locale-problem-*`, one per reason of the subset, which both frontends show;
     - `--lang` naming a language that has only broken files exits 2 with the reason.
   - **The template.** `leia --write-language <code>` writes the bundled `en/*.ftl` into `locales/<code>/` of the first user config folder that can be written, with `language-name` set to the code, then exits. A translator starts from it. It refuses, with exit 2:
     - a code that isn't 2 or 3 lower-case letters;
     - a bundled code, since an override holds only the messages it changes, so that leia's later fixes to the others still show;
     - a folder that already holds `.ftl` files.

     No config folder to write into, or a failed write, exits 1, and what was written is removed.
   - **In the GUI.** The GUI doesn't read the folders. It takes the user's files from leia through `getLanguages`, so the search paths of ADR 0122 are written once. A file that leia accepts but the GUI's parser refuses, which the fixture of §3 should rule out, is logged on its stderr and left out. The GUI's failure window, which shows when leia can't start, has the bundled texts.
9. **Choosing a language.**
   - In order:
     - `--lang <code>`;
     - the environment variable `LEIA_LANG`;
     - the saved `language`;
     - `en`.
   - The saved `language` is a file with a single value in the config folder, as `theme` is. It is read from the first config candidate that has it, the system's included, so that an administrator can set a default. It is written to the user's.
   - A code is matched by its primary subtag, so `de-AT` gives `de`. An unknown code warns once and gives `en`, rather than falling through to the next source.
   - The OS locale is never read.
   - Each frontend resolves its own language, since it renders:
     - **The TUI:** `Main` resolves it and hands a `Tr` to `Tui.run`. `N` on the start screen cycles the languages, as `T` cycles the themes, saves the one chosen through `setLanguage`'s file, and names it in a notice; the next frame draws every text anew, and a text already shown, such as a notice, keeps its language.
     - **The GUI:** it resolves its own `--lang`, `LEIA_LANG` and the saved value that `getLanguages` reports.
     - **`--rpc` and `--mcp`** accept `--lang` and ignore it.
   - `setLanguage` writes `language`, or clears it. The TUI and the GUI share it. `leia-gui --lang` holds for one run and isn't saved.
     - It takes a code as `--lang` does, by its primary subtag, and refuses with `INVALID_PARAMS` a code that is no language's.
     - Clearing deletes the user's file alone, so that a system folder's default holds again.
     - A failed write is no error, as for the theme.
   - `getLanguages` (and `setLanguage`'s answer) reports, besides the languages, the user's files and the broken ones:
     - `saved`, the saved language as read;
     - `canSave`, whether a user config folder can hold it.
     - It names no language in use, since no language is in use under `--rpc`, whose frontend chooses its own. The folders are read anew on each call, so that a translator's edit shows without a restart.
10. **Not translated:** MCP's results (they carry the fallbacks), the names on the `--rpc` wire (methods, records, error codes), `leia.log`, `--version`, `--help`, CheckIndex's output, and Lucene's and the OS's messages.

## Alternatives considered

- **Java's `ResourceBundle` and `.properties`.** Rejected: no plurals, no attributes, and nothing for Rust to read.
- **gettext and `.po` files.** Rejected: its keys are the English text, which changes with any rewording, and Rust's support is weak.
- **The client translates, and views carry finished texts in the chosen language.** Rejected:
  - a switch would need every view fetched again;
  - `--rpc` would need a language per connection;
  - two frontends in different languages, such as a test beside the TUI, couldn't share a client.
- **A copy of the files in `leia-egui`.** Rejected for the reason ADR 0152 rejected a copy of the schema: two copies drift, and the drift shows later.
- **The files in `leia-client`.** It would save a module, but the parser would become the facade's own code, and `leia-egui` would embed files from the client's resources.
- **The OS locale as the default.** Rejected: a German Windows would show a translation the user never chose, and a terminal's locale says little about the reader.
- **A Fluent library on each side**, checked on 2026-12-07:
  - `net.xyzsd.fluent:fluent-base` 2.0 (June 2026), the maintained line, which this ADR first named at 0.70. Rejected: it needs ICU4J at runtime, 15.2 MB, which would more than double `leia.jar` (10.1 MB). Shrinking it with ProGuard would leave ICU's data files, most of its size, to be filtered by hand on each update.
  - `fluent-base` 0.72 (May 2025) with `fluent-functions-cldr`, 175 KB with its plural rules. Rejected: a line that 2.0 left behind, whose plural rules and number formatting are its own and would have to match Rust's.
  - `fluent-bundle` 0.16 in Rust and a parser of leia's own in Java. Rejected: two different parsers would disagree on edge cases, such as multiline values, that only the fixture would catch. With both of leia's own, the fixture is the specification.
- **CLDR's plural rules built in**, through a library on each side. Rejected: Java and Rust would carry different CLDR versions, and a user's language would get the rules its library knows rather than those of its file.
- **Fluent's own number formatting.** Rejected: Java's and Rust's differ, and the shared fixture of the lane would fail on grouping.
- **A raw number beside the formatted one** (`$count` and `$count-n`), as this ADR first had it, because Fluent libraries format a number argument themselves. Rejected with the libraries: leia's own parser formats `$count` and selects on its raw value.
- **No grouping in `en`,** as the TUI has today. Rejected by the user for `1,204,553`, the same in both frontends.

## Consequences

- Every view that carries leia's words changes: about 40 components. The schema `docs/rpc/leia.openrpc.json` is regenerated, and the GUI's build follows it in the same commit (ADR 0152).
- MCP's results and leia's log read as before: the English fallback is the text they used to have.
- The TUI's columns of counts grow by their separators, and German texts are longer. The TUI fits an 80×24 terminal in every bundled language, which `GermanFitTest` and the `*FitTest` of each screen's package hold, in `en` and `de` alike: no word of the language's own files is cut by a border, a column or the screen's edge (`Fit`, which finds a token that is no word but the beginning of one), and the legend of the footer wraps into a third of the screen. The rules that keep it so:
  - A width comes from the texts, never from a constant that one language fits: the About window's group column, the tab line (which drops its padding when it would pass the terminal), a popup's legend (`KeyLegend.wrapped`, which wraps between entries and sizes the popup from the lines it needs).
  - A line that a language may still make wider, such as the search screen's hint or a line of the index panel, ends in `…` (`Panels.ellipsized`) and is never cut in a word.
  - A German text that no layout can give room is shortened, and listed in the session summary for the German review. A text the user's own language makes too wide ends in `…` or wraps, as above.
  - What the test doesn't see is vertical: a long help text that the panel's height clips is clipped in English too.
  The GUI's screenshots are taken under `de` too (`design/shots.sh --lang de`), and looked at, since no test sees a clipped label. Its rules are the TUI's:
  - a fixed table column is at least as wide as its header (`widgets/table.rs`, `fitted`), and buttons size from their labels;
  - a cell that a language may make wider ends in `…`.
- No dependency is added to `leia.jar` and `NOTICE` doesn't change. `leia-egui` gains `fluent-syntax` for its tests only.
- leia maintains two small parsers of the subset, one per language, which the shared fixture keeps in step.
- A translation of a new language must bring its plural rule, from CLDR's chart.
- A user who sees the wrong word can fix it in a file of their own, without building leia.
