# The i18n fixture

This is the specification of leia's two parsers of its Fluent subset (ADR 0155 §3):
- `leia-i18n`'s, in Java;
- `leia-egui/src/i18n/`'s, in Rust.

Both test suites read `i18n-cases.json` and the files beside it, and both must pass every case.
A change of behaviour is a change of this fixture first.

## `i18n-cases.json`

- **`parse`**: a file (`file`) or a text (`source`). Each case is one of two kinds:
  - It parses, and `messages` holds every message's value and attribute (`id.attr`), each rendered without arguments in a language of that file alone.
  - It is broken whole, and `broken` holds the line and the reason. The line is 1-based and is where the entry starts in which the problem is: the message, term or comment, or an indented line that Fluent would take as an entry. That is also where Fluent's Junk starts.

  `fluentJunk` says whether Fluent's own parser finds Junk there. `leia-egui`'s tests check it with `fluent-syntax`. A broken case without Junk is valid Fluent that the subset refuses. A case that parses with Junk is a byte order mark, which leia strips.
- **`format`**: a key rendered with arguments. The case gives:
  - `languages`: the files of each language, merged in order, the first definition winning;
  - `lang`: the chosen language.

  A `text` of `null` means the key is missing, so the non-asserting render gives nothing. A missing key is looked up in `en` too.
- **`plural`**: a `language.ftl` of rules and the category of every number from 0 to 200, then of some large and negative ones (`n` is the absolute value).
- **`units`**: `count`, `size`, `date` and `keys` under the bundled `en` and `de`.

## The reasons of a broken file

| Reason | What |
|---|---|
| `SYNTAX` | Anything Fluent reads as Junk and no other reason names. Also, the escapes Fluent takes but the subset doesn't: `\{`, and a `\u` of a surrogate. |
| `FUNCTION` | A call, `{ NUMBER($x) }`, also of a lower-case callee. |
| `TERM_ARGUMENTS` | `{ -term(case: "x") }`. |
| `TERM_ATTRIBUTE` | A term's attribute as a placeable or as a selector. |
| `SELECTOR` | A select on anything but a variable. |
| `NO_DEFAULT` | A select without a default, or with two. |
| `NUMBER_LITERAL` | A number in a placeable, or a decimal variant key. |
| `DUPLICATE` | An id twice in one file: two messages, two terms, or two attributes of one message. |
| `PLURAL_RULE` | A `language-plural-*` that isn't a rule of the grammar below, or whose category CLDR doesn't have. `language-plural-other` is ignored. |

## Behaviour pinned here, besides Fluent's

- **Lookup and references:**
  - a key, and each reference it makes, is looked up in the chosen language, then in `en`;
  - a referenced message gets the caller's arguments, and a term gets none.
- **Nesting:**
  - references nest at most 10 deep;
  - a deeper reference, or one already being rendered (a cycle), shows as `{id}`;
  - Fluent itself would render the 11th.
- **What a missing piece shows:**
  - a missing variable shows as `{$x}`, a message as `{id}`, an attribute as `{id.attr}`, and a term as `{-id}`;
  - a message with attributes only has no value.
- **Arguments:**
  - `NUMBER` shows as `count` and `SIZE` as `size`; `DATE` shows as `date`, in UTC;
  - `KEY` shows as that message, without arguments, or its id if missing;
  - `TEXT` shows verbatim;
  - a `NUMBER`, `SIZE` or `DATE` that isn't an integer shows verbatim and selects as text.
- **Selection:**
  - on `NUMBER` and `SIZE`: the integer key equal to the number first, then the category, then the default;
  - on `TEXT`, `KEY` and `DATE`: the key as written that equals the value, then the default.
- **Which language rules:**
  - the category comes from the plural rule of the language the message came from;
  - the separators and the date pattern come from the chosen language, then `en`, then the built-in `,`, `.` and `yyyy-MM-dd HH:mm:ss`;
  - the plural rules are a language's own and never `en`'s, so a language without rules knows `other` alone.
- **`count`:**
  - groups of 3 in every language;
  - a separator may be empty, or a string literal such as `{ " " }`.
- **`size`:**
  - under 1024, the bytes as a count with ` B`;
  - otherwise KiB, MiB or GiB, the largest that keeps the number at 1 or more;
  - one decimal, rounded half up in integer arithmetic, with the whole part grouped.
- **`date`:**
  - in UTC, with the tokens `yyyy`, `MM`, `dd`, `HH`, `mm` and `ss`;
  - any other character is literal.
- **`keys`:**
  - the combination is split at `+`, `/` and spaces, which stay as written, so that `PgUp/PgDn Home` is three names;
  - a `+` or `/` that starts a name is the name, so `Ctrl++` and `Ctrl+/` end in the names `+` and `/`;
  - each name is looked up as `key-<name in ASCII lower case>`, else it stays as written.
- **The text:**
  - CRLF reads as LF, and a lone CR is text;
  - a leading byte order mark is stripped;
  - a tab is text, never indent.

## The plural rules' grammar

The grammar is CLDR's syntax, restricted to integers:

```
condition     = and_condition ('or' and_condition)*
and_condition = relation ('and' relation)*
relation      = operand ('%' value)? ('=' | '!=') range_list
range_list    = (value | value '..' value) (',' (value | value '..' value))*
operand       = 'n' | 'i' | 'v' | 'w' | 'f' | 't' | 'c' | 'e'
```

- Everything from the first `@` on, CLDR's samples, is ignored.
- For an integer, `n` and `i` are its absolute value, and every other operand is 0.
- The categories are tried in the order `zero`, `one`, `two`, `few`, `many`, and the first that holds wins; else the number is `other`.

## Where the expectations came from

They were made once, on 2026-12-07, in a scratch folder, and aren't kept:
- **The plural rules** in `plural/` are CLDR 41's, as Python's Babel 2.10.3 carries them, rewritten in the syntax of CLDR's chart: `in` became `=`, `not in` `!=`, and `mod` `%`. The categories of `plural` are Babel's own, `Locale.parse(code).plural_form(n)`.
- **The texts of `parse`** are those of `fluent-bundle` 0.16 with isolation off, but for `d1` of `ftl/select.ftl`, which leia's depth limit stops.
- **`count`, `size` and `date`** of `units` are Python's: `format(n, ",")`, `Decimal` rounding half up, and `datetime`.
- **The rest** was written by hand from the rules above.
