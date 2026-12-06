# ADR 0155 — Languages through Fluent

- **Status:** Accepted; §3, the library, to be confirmed by the spike of the i18n lane
- **Date:** 2026-12-07
- **Amends:** ADR 0122 (a config item `language` and a merged folder `locales/`), ADR 0136 (a standalone module `leia-i18n`, which joins `SEAM`), ADR 0140 §3 (a view carries leia's words as messages, not finished English), ADR 0152 (the GUI embeds `leia-i18n`'s files)

## Context

leia speaks English only, and its words are written in three places:
- **The client** builds about 300 texts in 59 files of `leia-client`. Examples are `ConvertText`, `CheckModel`, `CommitText`, `ExportViews`, `RuntimesModel`, `DocFilter`, `DocumentsViews`, `Reconstruction`, `Units`, `IndexFormat` and `Mirrors`. About 40 `String` components of the `…protocol.app.*` views carry these texts to the frontends finished, such as `ConvertView.progressText`, `ExportView.doneText`, `RuntimesView.hint`, `CheckView.status`, `DocumentsJump.text` and `SearchSettings.sortText`.
- **The server** has about 160 `RpcException` messages, and the converter's plan warnings (`Conversion`).
- **The frontends** write the rest themselves. The TUI does so in its screens, its footers (`Keys`) and its menus. The GUI has about 600 literals of its own, and shows the views' texts verbatim, some of them a second time in its own words.

Numbers are formatted in each place. `Units.count` writes `1204553`, while the GUI's `format::num` writes `1 204 553`. `LogModel` names the levels with `getLocalizedName()`, so the JVM's locale already shows in the log window, and nowhere else.

The lane "Languages (i18n)" of the task list asks for English, the default and source language, and German, in the TUI and the GUI alike. Users can add their own languages and change any bundled text. The mechanism follows another project of the user's, which shares one set of Fluent files between its frontends.

## Decision

1. **Fluent, one set of files.**
   - Each language is a folder with one file per area: `<code>/{common,tui,gui,client,keys,language}.ftl`, in `leia-i18n/src/main/resources/leia/locales/`. Beside them is `GLOSSARY.md`, the terms each language uses.
   - Each key starts with its area: `common-`, `tui-`, `gui-`, `client-`, `key-`, `language-`. An attribute is addressed as `message.attribute`.
   - `leia.jar` holds the files as resources. `leia-egui` embeds the same files at build time: its `build.rs` lists them for `include_str!`, as it already reads `docs/rpc/leia.openrpc.json` in place. There is no second copy, and both frontends show their texts even when nothing else loads.
2. **The module `leia-i18n`.** It is standalone, with the JDK and the Fluent library alone, and it holds:
   - `Lang`, the languages: the bundled codes and those of the user's folders, `parse` and `nativeName`;
   - `Tr`, the translator (§4);
   - the loader, which reads the bundled files and the user's folders (§8).

   `leia-client` exports it through its `api`. `SEAM` in `Layers.kt` grows by `:leia-i18n`, so that the TUI can render. MCP renders nothing and takes the English fallback (§6).
3. **The library.**
   - **Java:** `net.xyzsd.fluent:fluent-base` 0.70, with `fluent-functions-cldr` for the plural rules, which avoids ICU4J.
   - **Rust:** `fluent-bundle` 0.16 and `unic-langid`, pinned with `=` and checked by `cargo deny` and `THIRD-PARTY.md`.
   - In both, bidi isolation is off, so that no U+2068 or U+2069 reaches a terminal or a label.
   - **The fallback.** `fluent-base` is before 1.0. If it falls short, leia parses the subset it uses with a parser of its own: messages, attributes, terms, variables, and selectors on plural categories and literals. It needs no `NUMBER()` and no date functions, since numbers arrive formatted (§5).
   - The spike of the lane checks that the Java library parses the files as Rust does, that isolation can be turned off and a resource can override messages, and its size in `leia.jar`. It records the outcome here, with the dependency's entries in `NOTICE` and `gradle/verification-metadata.xml`.
4. **Lookup and the translator.**
   - A key is looked up in the chosen language, then in `en`. A key missing in `en` too returns the key id, and fails an assertion: Java's `assert`, which the tests turn on, and Rust's `debug_assert!`.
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
5. **Numbers, sizes, dates and key names belong to the language.**
   - `language.ftl` holds:
     - `language-name`, the native name the pickers show;
     - `language-group-separator`;
     - `language-decimal-separator`;
     - `language-date-pattern`, in a subset both sides implement alike (`yyyy`, `MM`, `dd`, `HH`, `mm`, `ss`, and literal characters).
   - The two languages' values:

     | | Groups | Decimal | Date |
     |---|---|---|---|
     | `en` | `,` | `.` | `yyyy-MM-dd HH:mm:ss` |
     | `de` | `.` | `,` | `dd.MM.yyyy HH:mm:ss` |

     So `en` writes `1,204,553` and `4.2 MiB`, and `de` writes `1.204.553` and `4,2 MiB`, in both frontends. This replaces `Units`' ungrouped digits and `format::num`'s spaces.
   - A number that is data stays unformatted: a document id, a doc value, a point, an ordinal, a byte offset.
   - Fluent's own number display isn't used, because Java's and Rust's differ. A text gets a number formatted, as a variable of its own, and the raw number only to select a plural.
     - A number argument `x` reaches Fluent twice: `$x`, formatted for display, and `$x-n`, the raw number, for selectors.
     - So a message reads `{ $count-n -> [one] one document *[other] { $count } documents }`.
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
   - `fallback` is the text in `en`, which the client renders with `leia-i18n`.
   - A view's component that carries leia's own words becomes a `Message`, or `Optional<Message>`, and its `String` is removed rather than kept beside it.
   - A text that is data stays a string:
     - `CheckOutputLine.text`, which is Lucene's CheckIndex output;
     - `LogLine` and `LogCopy`, the log;
     - `PathCandidate.text`;
     - `FormattedPoint.text`.
   - **Rendering.** A frontend renders a message with `Tr.notice(key, args, fallback)`. It looks up the chosen language, then `en`, then takes the fallback, and it never throws. The frontend formats `NUMBER`, `SIZE` and `DATE` in its language, and renders `KEY` through its own lookup.
   - **Switching.** A language switch renders the views again from their messages, without fetching them anew. A text already shown, such as a toast or a footer notice, keeps its language.
   - `LogLevel`'s names become keys, so `getLocalizedName()` and the JVM's locale are gone from the log window.
   - The client's keys are in `client.ftl`. A test checks that every key the client emits exists in `en` and `de`.
7. **The server's words.**
   - A fixed sentence that the server says to a user gets a code where it is made, and the client words it. The first are the converter's plan warnings, which become an enum with arguments.
   - An `RpcException`'s message stays English, as the server writes it. A frontend shows a headline in its language, keyed by the `ErrorCode` (`client-error-<code>`), with the server's text below it as a detail. The hints (SH-7) are messages of the frontend's.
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
     - it is logged as a WARNING;
     - it is named once, on the start screen or in the GUI's About;
     - `--lang` naming a language that has only broken files exits 2 with the reason.
   - **In the GUI.** The GUI doesn't read the folders. It takes the user's files from leia through `getLanguages`, so the search paths of ADR 0122 are written once. A file that leia accepts but Rust's parser refuses is logged on its stderr and left out. The GUI's failure window, which shows when leia can't start, has the bundled texts.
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
     - **The TUI:** `Main` resolves it and hands a `Tr` to `Tui.run`.
     - **The GUI:** it resolves its own `--lang`, `LEIA_LANG` and the saved value that `getLanguages` reports.
     - **`--rpc` and `--mcp`** accept `--lang` and ignore it.
   - `setLanguage` writes `language`, or clears it. The TUI and the GUI share it. `leia-gui --lang` holds for one run and isn't saved.
10. **Not translated:** MCP's results (they carry the fallbacks), the names on the `--rpc` wire (methods, records, error codes), `leia.log`, `--version`, `--help`, CheckIndex's output, and Lucene's and the OS's messages.

## Alternatives considered

- **Java's `ResourceBundle` and `.properties`.** Rejected: no plurals, no attributes, and nothing for Rust to read.
- **gettext and `.po` files.** Rejected: its keys are the English text, which changes with any rewording, and Rust's support is weak.
- **The client translates, and views carry finished texts in the chosen language.** Rejected:
  - a switch would need every view fetched again;
  - `--rpc` would need a language per connection;
  - two frontends in different languages, such as a test beside the TUI, couldn't share a client.
- **A copy of the files in `leia-egui`.** Rejected for the reason ADR 0152 rejected a copy of the schema: two copies drift, and the drift shows later.
- **The files in `leia-client`.** It would save a module, but the Fluent library would become a dependency of the facade's own code, and `leia-egui` would embed files from the client's resources.
- **The OS locale as the default.** Rejected: a German Windows would show a translation the user never chose, and a terminal's locale says little about the reader.
- **Fluent's own number formatting.** Rejected: Java's and Rust's differ, and the shared fixture of the lane would fail on grouping.
- **No grouping in `en`,** as the TUI has today. Rejected by the user for `1,204,553`, the same in both frontends.

## Consequences

- Every view that carries leia's words changes: about 40 components. The schema `docs/rpc/leia.openrpc.json` is regenerated, and the GUI's build follows it in the same commit (ADR 0152).
- MCP's results and leia's log read as before: the English fallback is the text they used to have.
- The TUI's columns of counts grow by their separators, and German texts are longer. A Pilot test renders each screen under `de` at 80×24, and the GUI's screenshots are taken under `de` too.
- `leia.jar` gains the Fluent library and its CLDR plural rules, and `NOTICE` names them.
- A user who sees the wrong word can fix it in a file of their own, without building leia.
