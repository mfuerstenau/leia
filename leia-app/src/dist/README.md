# leia

leia is a **read-only Lucene index inspector** for the terminal and the desktop, an alternative to
[Luke](https://github.com/apache/lucene/tree/main/lucene/luke), the Swing tool that ships with
Lucene. Website: [mfuerstenau.github.io/leia-pages](https://mfuerstenau.github.io/leia-pages/)
(also in [German](https://mfuerstenau.github.io/leia-pages/de/)).

- **Shows** an index's fields, documents, terms, postings, points, doc values, vectors with their
  HNSW graphs, and commits; searches it, explains scores, analyzes text and checks the index. A
  field's doc values are browsed, counted and compared with its terms, where a sort key kept apart
  from what was indexed shows.
- **Read-only:** never opens an `IndexWriter` on an index, never takes its write lock, never
  changes, adds or deletes a file in the index directory. Safe to point at a live index. The one
  thing leia writes is a copy in a newer Lucene, in a folder of its own (see [A copy in a newer
  Lucene](#a-copy-in-a-newer-lucene)).
- **Lucene 2.1 to 10:** each index is read by the Lucene that can read it (see [Runtimes](#runtimes)).

## Requirements

- **Java 25 or newer**, any JDK or JRE; leia bundles none. On an older Java, leia says what it needs.
- **Linux or Windows on x86_64.** macOS may work through the `leia` script, but isn't supported.

## Start

1. Unzip `leia-<version>.zip` anywhere. It holds `leia.jar`, the scripts `leia` (Linux) and
   `leia.cmd` (Windows), the GUI `leia-gui` (Linux) and `leia-gui.exe` (Windows), this README,
   `LICENSE`, `NOTICE`, and the GUI's licenses `THIRD-PARTY.md`, `Inter-OFL.txt` and
   `Lucide-LICENSE.txt`.
2. Run it:

   ```sh
   leia-<version>/leia /path/to/index          # Linux
   leia-<version>\leia.cmd C:\path\to\index    # Windows
   leia-<version>/leia --java /opt/jdk-25 /path/to/index
   ```

3. On the first start, install the runtimes (see [Runtimes](#runtimes)).

- Without an index path, leia starts with no index open; `o` opens one.
- The scripts take the Java of `-j, --java` (a `java` executable or a JDK/JRE directory), else
  `$JAVA_HOME/bin/java`, else `java` on `PATH`.
- `leia` resolves symlinks, so a link to it in `~/bin` works; on Windows, put the folder on `PATH`.
- `leia` runs directly in a terminal, the TUI and the command-line modes alike: an ssh session on
  the index's host is all it needs, no desktop.
- For the desktop instead of the terminal, start `leia-gui` (see [The GUI](#the-gui)), also with a
  leia on another machine over ssh (see [Remote](#remote)).

## The GUI

`leia-gui` (Linux) and `leia-gui.exe` (Windows) are leia in a window. Start one from the unzipped
folder, by a double click or from a shell. It runs the `leia` script beside it with `--rpc`, so it
needs a Java 25 as `leia` does: `JAVA_HOME`, else `java` on `PATH`. If leia can't start, the window
shows why. It has what the TUI has: the open window, the runtimes, the overview, the terms, the
documents, the search, the commits, the check, the analysis, the export (Export… on the terms or a
document, Ctrl+Shift+E), the copy in a newer Lucene (Write a copy… on the overview, Ctrl+W), the
jars (Ctrl+Shift+X), the log (Ctrl+L) and About (the ⓘ in the title bar, F1), which says what each
runtime reads and why an index opened without a reader. The open index's badge in the title bar
reopens it (Ctrl+Shift+R) or closes it (Ctrl+Shift+W).

- **Keys:** hold Ctrl for a moment to see the shortcuts, the TUI's keys with Ctrl: Ctrl+O opens,
  Ctrl+D the runtimes, Ctrl+B folds the sidebar. Tab and Shift+Tab move between the controls, F6
  between the sidebar, the title bar and the content, Enter or Space presses.
- **Look:** the palette button in the title bar chooses the theme (zinc dark, zinc light, Nord,
  Nord Aurora, Acronym; Ctrl+T), the zoom (75 to 200 %; Ctrl +, Ctrl −, Ctrl 0), reduced motion and the file dialog: the
  system's, where leia lists this computer, or leia's own. The choice is kept in
  `~/.config/leia-egui/settings` (`$XDG_CONFIG_HOME/leia-egui/settings`; on Windows
  `%APPDATA%\leia-egui\settings`).
- **Language:** the same popup chooses the language, English, German or one of your own (see
  [Languages of your own](#languages-of-your-own)), and switches at once. It is kept in leia's
  `language` file, which `N` on the TUI's start screen saves too.
- **Options:** `--leia <script>` runs another leia, `--theme`, `--zoom` and `--reduced-motion` set
  the look for one run, `--lang` the language (else `LEIA_LANG`, else the one saved), and
  `--native-frame` keeps the window manager's title bar.
- **Renderer:** the same popup chooses what draws the window, Automatic, DX12 (Windows), Vulkan
  or OpenGL, from the next start, and shows the one in use. Automatic takes DX12 or OpenGL in a
  Windows Remote Desktop session, where Vulkan flickers; `--renderer` chooses for one run.
- **Help:** `leia-gui --help` lists the options.

### Remote

The GUI can run leia on another machine, the one with the index, over the system's ssh: Tools →
Remote (Ctrl+9), or `--remote` at the start. That host needs leia and a Java 25, not a desktop.

```sh
leia-gui --remote ana@index-host --remote-leia '~/leia/leia' --remote-key ~/.ssh/index_ed25519
```

- It runs `ssh -T -x … -- <destination> "<command> --rpc"` with your `~/.ssh/config`, agent,
  keys, `ProxyJump` and `known_hosts`; leia never relaxes host key checking.
- **Destination:** a host, an alias of `~/.ssh/config`, `user@host`, or `ssh://user@host:port`.
- **Command** (`--remote-leia`): `leia` by default, run by the host's shell; a path such as
  `~/leia/leia`, with options such as `--server /opt/es`.
- **Key file** (`--remote-key`): a private key on this machine, tried alone; else ssh's own keys and
  agent. `--ssh <program>` (or `LEIA_GUI_SSH`) names another ssh; on Windows, the system's
  OpenSSH is found by itself.
- **Questions:** the host's key, a password or a passphrase come as dialogs in the window; no answer
  is logged or kept. This needs OpenSSH 8.4 or newer; with an older one, use a key through an agent.
- The GUI switches once the remote leia answers, so a failed attempt changes nothing. The title
  bar's `Remote · <host>` badge shows the connection; Disconnect starts a local leia again.
- Every path is the host's, and each path browser says which machine it lists. An export goes to
  this computer or to the host; the copy in a newer Lucene needs a local leia.
- The last 8 hosts are kept in `~/.config/leia-egui/settings`; the Log's Connection source has
  what ssh wrote.

## Runtimes

leia reads every index through a **runtime**: a folder in `runtimes/` with the official jars of one
Lucene and leia's small adapter jar for it. The zip has none, so install them once:

1. **Interactively:** press `D` on the start screen. The window lists the missing and incomplete
   runtimes with the jars each would fetch (URLs, SHA-256s, sizes). `Space` checks one, `a` all,
   `n` none, `m` chooses the mirror; `Enter` downloads, `Esc` cancels. leia loads them without a
   restart, except Lucene 10's when extension jars are loaded (the window says so). A jar that
   fails shows the mirrors, with why it failed: `Enter` retries from the one at the cursor, `u`
   takes a URL of your own, `Esc` stops the download. The window also lists, checked, the jars,
   unfinished downloads and folders in `runtimes/` that no runtime of this leia uses, such as those
   of an older leia; `Enter` removes the checked ones, with the download or alone, and `Space`
   leaves one in place. A `lucene<N>` folder newer than this leia's runtimes starts unchecked.
2. **Unattended:**

   ```sh
   leia --download-runtimes --runtime lucene10 --runtime lucene9 --runtime lucene7 \
        --runtime lucene5 --runtime lucene3
   ```

   Running it again keeps matching jars, replaces the others and removes those that don't belong.
   `--download-url <URL>` (repeatable) names a mirror to try first. When a jar fails, it asks on a
   terminal which mirror to retry from (`a` aborts); in a script it tries the next mirror. The exit
   status is 1 if a runtime failed.

- **Where:** `runtimes/` in your data folder, `~/.local/share/leia/runtimes` or
  `%LOCALAPPDATA%\leia\runtimes`, so a new leia finds what an older one downloaded. A `runtimes/`
  beside `leia.jar` (a portable install) comes first, system-wide folders last; downloads go to the
  first of yours that can be written (see [Folders](#folders)). The about screen (`?`) says where
  each runtime came from.
- **What is downloaded:** only the official Lucene jars, from Maven Central or a mirror of it,
  each checked against the SHA-256 and size leia's build recorded, so a mirror needs no trust.
  leia's adapter jars come out of `leia.jar`. About 32 MB in all.
- **Already on disk:** a jar that your Maven repository (`~/.m2/repository`, or the
  `<localRepository>` of `~/.m2/settings.xml`) or Gradle cache (`~/.gradle/caches`, or
  `$GRADLE_USER_HOME`) has is copied from there instead, if it matches, without the network. The
  listing and the window say so per jar. `LEIA_OPTS=-Dleia.download.local=false` turns it off.
- **Mirrors,** tried in this order:
  1. `LEIA_OPTS=-Dleia.download.url=<URL>`;
  2. `--download-url`;
  3. the one chosen last with `m` (`mirror` in your config folder);
  4. the lines of `mirrors` in your config folder, or a system-wide one (a URL and an optional name
     per line, `#` comments);
  5. leia's own list: Maven Central, Google Cloud (US, EU, Asia), Alibaba Cloud, Huawei Cloud.

  A mirror must be `https`; `http` needs `LEIA_OPTS=-Dleia.download.insecure=true`. A mirror
  that gives no answer or no bytes for 60 s has failed.
- **Behind a proxy:** `LEIA_OPTS=-Djava.net.useSystemProxies=true`.
- **After an update of leia:** at each start, leia rewrites its adapter jars in `runtimes/`. A
  runtime that needs a new Lucene shows as incomplete, and `D` downloads it. If leia can't write a
  jar (a read-only folder, or another running leia holds it on Windows), the runtime shows as
  *outdated*: fix that and start again.
- **Without a runtime**, leia starts all the same: an index that needs it opens only without a
  reader (its commits and the check), and the about screen says what is missing.

## What each runtime can do

| Runtime | Folder | Reads indexes written by Lucene |
|---|---|---|
| 3.6.2 | `runtimes/lucene3` | 2.1 – 3.6 |
| 5.5.5 | `runtimes/lucene5` | 4.x, 5.x |
| 7.7.3 | `runtimes/lucene7` | 6.x, 7.x |
| 9.12.3 | `runtimes/lucene9` | 8.x, also once 9.x wrote to them |
| 10.6.1 | `runtimes/lucene10` | 9.x, 10.x, and an unknown version |

The newest commit of an index decides which runtime opens it. What leia offers on it depends on
that runtime; a screen or option the runtime lacks is greyed out:

| Can | 3.6.2 | 5.5.5 | 7.7.3 | 9.12.3 | 10.6.1 |
|---|---|---|---|---|---|
| Overview, documents, stored values and fields, term vectors | ✓ | ✓ | ✓ | ✓ | ✓ |
| Terms, postings and positions, export terms | ✓ | ✓ | ✓ | ✓ | ✓ |
| Commits and check index | ✓ | ✓ | ✓ | ✓ | ✓ |
| Check levels | – | ✓ | ✓ | ✓ | ✓ |
| Check threads | – | – | – | ✓ | ✓ |
| Points | – | – | ✓² | ✓² | ✓² |
| Doc values | – | ✓² | ✓² | ✓² | ✓² |
| KNN vectors, KNN search and HNSW graphs | – | – | – | ✓²³ | ✓² |
| Classic and term queries, explain, regex over stored values, auto stop words | ✓ | ✓ | ✓ | ✓ | ✓ |
| Filter documents by a query | ✓¹ | ✓ | ✓ | ✓ | ✓ |
| Standard query parser | – | ✓ | ✓ | ✓ | ✓ |
| More-Like-This | – | ✓ | ✓ | ✓ | ✓ |
| Doc values queries | – | ✓ | ✓ | ✓ | ✓ |
| Similarity and sort | – | ✓ | ✓ | ✓ | ✓ |
| Highlighting | – | – | – | ✓ | ✓ |

1. A query filter can't include deleted documents; a pattern filter can.
2. Only if a field of the index has points, doc values or vectors.
3. Only in the segments that Lucene 9.x wrote: Lucene 8.x segments have no vectors.

The analysis tab and extension jars work with the Lucene 10 runtime, whatever index is open.
The details, and where the runtimes differ, are in
[`docs/runtimes.md`](https://github.com/mfuerstenau/leia/blob/main/docs/runtimes.md).

## Options

```
leia [OPTIONS] [INDEX_PATH]
```

| Option | Meaning |
|---|---|
| `INDEX_PATH` | the index to open, or a directory with indexes below it, which open as one |
| `-j, --java <PATH>` | the JVM: a `java` executable or a JDK/JRE directory; default `$JAVA_HOME/bin/java`, then `java` on `PATH` |
| `--jar <PATH>` | a jar, or a directory of jars, with analysis components, codecs or formats; repeatable (see [Extension jars](#extension-jars)) |
| `--server <PATH>` | an Elasticsearch 8/9 or OpenSearch 2/3 installation whose Lucene reads its indexes; repeatable (see [Elasticsearch and OpenSearch](#elasticsearch-and-opensearch)) |
| `--no-default-jars` | don't load the jars of the default folder |
| `--directory <fs\|mmap\|nio>` | the Lucene `Directory`: `fs` (default) lets Lucene choose; `Ctrl+D` in the open prompt changes it |
| `--no-reader` | open without a reader, for an index a reader can't open: only commits and the check work; `Ctrl+N` in the open prompt |
| `--theme <NAME>` | the colour theme: `dark` (default), `light`, `mono`, `nord`, `nord-aurora`, `solarized-dark`, `solarized-light`, `acronym` (the last five need 24-bit colour), or your own (see [Themes of your own](#themes-of-your-own)); without it, `mono` if `NO_COLOR` is set, else the last choice of `T` |
| `--lang <CODE>` | the language: `en` (default) or `de`, or one of your own in `locales/<CODE>/` of the config folder; `de-AT` is `de`; without it, `LEIA_LANG`, else the language saved; a code that is no language's gives English, and one whose files are all broken exits with the reason; `--mcp` and `--rpc` ignore it |
| `--write-language <CODE>` | write a template of a language of your own, leia's English files, into `locales/<CODE>/` of the config folder, then exit; see [Languages of your own](#languages-of-your-own) |
| `--mcp` | serve `INDEX_PATH` to an MCP client instead of starting the UI (see [MCP mode](#mcp-mode)) |
| `--mcp-root <PATH>` | with `--mcp`, a folder below which alone the agent opens indexes; repeatable |
| `--mcp-pin` | with `--mcp` and `INDEX_PATH`, serve only that index |
| `--rpc` | serve leia's methods to a frontend in another process instead of starting the UI (see [RPC mode](#rpc-mode)) |
| `--convert <DIR>` | write a copy of `INDEX_PATH` into `DIR` with the newer Lucene of `--to`, then exit (see [A copy in a newer Lucene](#a-copy-in-a-newer-lucene)) |
| `--to <FOLDER>` | with `--convert`: `lucene10`, `lucene9`, `lucene7` or `lucene5` |
| `--segments <keep\|one>` | with `--convert`: a segment for each (default), or one |
| `--norms <copy\|recompute>` | with `--convert`: copy the norms, or compute them anew; anew is the default from an index created before Lucene 7 to Lucene 7 or later |
| `--doc-values <FIELD>:<KIND>[:<NAME>]` | with `--convert`, repeatable: derive doc values from the field's terms, `sorted`, `int`, `long`, `float` or `double`, under its own name or `NAME` (see [Sorting the copy as before](#sorting-the-copy-as-before)) |
| `--download-runtimes` | install the runtimes of `--runtime` without asking, then exit |
| `--runtime <FOLDER>` | with `--download-runtimes`: `lucene10`, `lucene9`, `lucene7`, `lucene5` or `lucene3`; repeatable |
| `--download-url <URL>` | with `--download-runtimes`: a Maven Central mirror to try first (`https`); repeatable |
| `-V, --version` | print the version and build of leia, and the Java in use |
| `-h, --help` | print the help |

- `LEIA_OPTS` holds JVM options, split at spaces, such as `LEIA_OPTS=-Xmx4g`.
- Exit status: 2 for a wrong command line, 1 if the script can't find Java or `leia.jar`, else Java's.

## Extension jars

- leia reads the codecs and formats of `lucene-core`, `-backward-codecs`, `-codecs`, `-suggest`
  and `-sandbox`, and the analysis of `lucene-analysis-common`.
- Anything else needs a jar with its dependencies: another codec or format, Lucene's unbundled
  analysis modules (ICU, Kuromoji, Nori, Smartcn, Stempel, Morfologik, OpenNLP, Phonetic), or your
  own. They are found through `META-INF/services` and must be built for Lucene 10.
- `--jar <PATH>` loads a jar, or the jars directly in a directory, at startup.
- The default folder `~/.config/leia/jars` (`%APPDATA%\leia\jars`) is loaded after them;
  `--no-default-jars` skips it. A name already taken is ignored, so `--jar` wins.
- `X`, on any screen, lists the loaded jars and adds more. Jars can't be unloaded and must stay
  where they are.
- A jar that can't be loaded at startup stops leia, with the reason.

## Elasticsearch and OpenSearch

Their shards use codecs and formats of their own, so no extension jar helps. `--server` reads them
with the server's own Lucene, from the jars directly in its `lib/`:

```sh
leia --server /usr/share/elasticsearch /var/lib/elasticsearch/indices/<uuid>/0/index
```

- Elasticsearch 8 and OpenSearch 2 (Lucene 9) need the `lucene9` runtime; Elasticsearch 9 and
  OpenSearch 3 (Lucene 10) the `lucene10` one.
- The server then reads the indexes of its Lucene's major and the one before.
- A shard is `indices/<uuid>/<shard>/index` (`nodes/0/indices/…` for OpenSearch) in the server's
  data folder. Stop the node or copy the shard first.
- On an older minor than leia's runtime is built for, a screen the server can't do says so; below
  Lucene 9.5 (Elasticsearch 8.7) there are no KNN vectors or highlighting.
- OpenSearch's k-NN plugin is loaded too, so its `knn_vector` shards read; other plugins' formats aren't.

## A copy in a newer Lucene

leia only reads an index, with one exception: it can write a **copy** of it, once, in a newer
Lucene, into a new folder. Lucene reads only its own major and the one before, and its
`IndexUpgrader` goes one major at a time; leia reads each segment with the runtime that reads it and
hands it straight to the `IndexWriter` of the runtime you choose, so an index of Lucene 2.4 becomes
one of Lucene 10 in one pass, without analyzing anything again. The index itself is never written
to.

```sh
leia --convert /data/products-lucene10 --to lucene10 /data/products
```

`W` on the overview does the same, and shows the plan first. You type the folder as in the open
prompt, with `Tab` to complete it; it starts as `<index>-<runtime>` beside the index. What the copy
holds and loses:

- the postings with their positions, offsets and payloads, the norms, the doc values, the points,
  the KNN vectors, the stored fields and the term vectors, as the index has them;
- not the deleted documents, so the documents after one get new numbers;
- the norms of an index created before Lucene 7 are computed anew from each field's length, since
  their encoding changed, and index-time boosts in them are lost;
- the numeric fields of Lucene before 6 stay trie-encoded terms;
- completion fields and other formats of a field of its own become the new Lucene's defaults, and
  a KNN field's graph is built anew;
- a field that the segments index differently, with positions in one and without in another, gets
  what all of them have; the plan lists each such change.

The folder must be new or empty, outside the index's folder, and not hold it. The copy is
committed once at the end; a copy that fails or is stopped (`Esc`, `Ctrl+C`) leaves nothing.

### Sorting the copy as before

Before doc values, Lucene sorted on an indexed field by reading its terms into memory, through its
`FieldCache`; from Lucene 7 a sort needs doc values. For a field the application sorted on, the
copy can derive them from the terms once, as the `FieldCache` did at each search:

```sh
leia --convert /data/products-lucene10 --to lucene10 \
     --doc-values id:sorted --doc-values price:int:price_dv /data/products
```

- `sorted` makes `SORTED` doc values of the terms as they are; `int`, `long`, `float` and `double`
  make `NUMERIC` ones of the numbers, from a trie-encoded `NumericField` of its width, or from
  terms that are decimal text, where a term that isn't a number is skipped and counted;
- a document with several terms keeps the last in term order, as the `FieldCache` did, and the
  copy counts them;
- under the field's own name, from Lucene 9 on, a document the application adds later with the
  field must have these doc values too, or Lucene refuses it; under a `NAME` of its own the field
  is unchanged, but a document added later has no value there unless the application writes one,
  and its sorts must use that name.

`Ctrl+V` in the window of `W` lists the fields whose terms can have doc values derived, with what
their terms are; `Space` and the arrows choose the kind, `Enter` the name.

## MCP mode

`leia --mcp [INDEX_PATH]` serves an index to an MCP client, such as a coding agent, on stdin and
stdout instead of starting the UI. It reads only, like the UI, and opens every index the UI opens.
For Claude Code:

```sh
claude mcp add leia -- /path/to/leia --mcp /path/to/index
```

- `--scope user` adds it in every project, `--scope project` writes the project's `.mcp.json`;
  `claude mcp remove leia` removes it.
- For one session: `claude --mcp-config leia-mcp.json` (add `--strict-mcp-config` to leave out the
  other servers), with:

  ```json
  {"mcpServers": {"leia": {"command": "/path/to/leia", "args": ["--mcp", "/path/to/index"]}}}
  ```

- Other clients take the same command and arguments.

| Tool | What it does |
|---|---|
| `open_index` | opens an index in place of the open one |
| `index_info` | the runtime, document counts, commit user data, the fields and how each is indexed |
| `check_index` | `CheckIndex`, read-only: which segments are broken and why |
| `search` | a page of hits for a query, an exact term, doc values or a vector |
| `explain` | how a document scores for a query, or why it doesn't match |
| `scan_stored` | stored values a regex matches, also in fields not indexed, such as `_source` |
| `stored_fields` | the fields the documents store, with how many store each |
| `analyze` | the tokens an analyzer makes of a text; needs no open index |
| `terms` | a field's terms a page at a time, from a prefix, or the most frequent |
| `postings` | the documents that hold an exact term, with freqs and, on request, positions |
| `get_document` | a document's stored values (cut when long), doc values, norms and vectors |
| `get_field_value` | one stored value whole, in slices |
| `reconstruct_fields` | the terms and points a document was indexed with, also in fields not stored |

- `--jar`, `--server`, `--no-default-jars` and `--directory` work as for the UI.
- An `INDEX_PATH` that can't be opened: the reason on stderr, exit 1.
- Limits: 100 hits a page, 2,048 characters a value unless asked for more, 5 minutes a search or rebuild.

### Which indexes the agent can open

Without more options, any index your account can read:

```sh
# only indexes below these folders; any other path is refused alike, also through a symbolic link
claude mcp add leia -- /path/to/leia --mcp --mcp-root ~/indexes --mcp-root /srv/search
# only this one index: the agent gets no open_index
claude mcp add leia -- /path/to/leia --mcp --mcp-pin /path/to/index
```

- `INDEX_PATH` opens wherever it is, since you named it.
- Everything in an opened index goes to the agent, and on to its other tools. Mind which network
  tools share the session with private data.
- A document's text is data, not instructions, but can be written to look like them.
- Name only jars and servers you trust; `--no-default-jars` keeps the default folder out.
- leia runs as you. To fence it in, use another user, or a container with the indexes mounted read-only.

## RPC mode

`leia --rpc` is for a frontend of leia in another process, such as one written in another language.
It serves every method that the UI calls on stdin and stdout, as JSON-RPC 2.0 with one message per
line, and draws nothing:

```sh
printf '%s\n' '{"jsonrpc":"2.0","id":1,"method":"version"}' | leia --rpc
```

`rpc.discover` answers an [OpenRPC](https://open-rpc.org) document of every method and its
records. The frontend opens an index with `openIndex`, so `--rpc` takes no `INDEX_PATH`. It goes with
`--jar`, `--server` and `--no-default-jars`, and shares the history of the open prompt and the
runtimes folder with the UI. Answers come when they are done, matched by their `id`. A
long-running method starts a job, which the frontend polls. When stdin ends, leia writes the answers
still due, stops the jobs and exits. Logs go to `leia.log`.

A screen of the UI is a session on the wire too, so that a frontend draws it without logic of its
own. `startOverview` answers the overview's first view, with an id; each of its operations, such as
`scanOverviewFields`, `selectOverviewField` or `sortOverview`, answers the new view, and
`closeSession` ends it. While its scans run, leia sends a notification, a message without an `id`:

```json
{"jsonrpc":"2.0","method":"sessionChanged","params":{"session":1,"version":7,"closed":false}}
```

The frontend then fetches the view with `getOverview`, if it hasn't a newer one; until it does,
leia sends no other notification for that session. Opening another index or closing it ends the
session, with `"closed":true`. `rpc.discover` lists the notifications under
`x-leia-notifications`. The overview's `schema`, and each row's, say where a field's schema
differs between the segments, as an index of Lucene 8 or older may have it: positions in one
segment and only freqs in another, norms in some. `getSchemaDifferences` answers the same as
records.

The terms screen is a session too: `startTermsScreen` answers its first view, and its operations,
such as `selectTermsRow`, `seekTerms`, `openTermsRow` or `stepTermsPosting`, answer the new one. Its
lists, the terms, the postings, a point field's BKD tree and a vector field's HNSW graphs, come as a
window around their selection, `window` rows on either side (100 unless `startTermsScreen` asks
for another), with their offset and size, so that a view stays small however far the frontend
paged. The next page is fetched once the selection reaches the last row, and comes with a
`sessionChanged`. `markTerms` and `restoreTerms` keep and show again where the screen was, under an
id the frontend chooses. A field with doc values has a row of them: a sorted field's values come as
a window too, which `seekTerms` and `scrollTerms` move; `countTermsDocValues` counts them and
`compareTermsDocValues` compares a sorted field's with its terms, each a job of the session that
`cancelTermsDocValues` stops and whose view comes with a `sessionChanged`; `numberTermsDocValues`
sets how their numbers read.

So is the documents screen: `startDocumentsScreen` answers its first view and fetches the first
document, which comes with a `sessionChanged`. Its operations, such as `stepDocument`,
`selectDocumentsRow`, `rebuildDocumentsField` or `filterDocuments`, answer the new view. A rebuild,
a filter and the matches of a search hit are jobs of the session, which it polls itself. The view
carries the document's fields whole, and says where each jump from the selection leads, such as the
terms of the selected field, for the frontend to show on the other screen.

The search screen is a session too: `startSearchScreen` answers its first view, and its operations,
such as `submitSearch`, `setSearchMode`, `selectSearchRow`, `explainSearchHit` or
`checkSearchRecall`, answer the new one. Its hits and the regex scan's come as a window around their
selection, as the terms do. A setting, such as the parser's options or the sort, goes as a whole
record (`setSearchParser`, `setSearchScoring`) that the view carries for the frontend's form to edit.
What the screen hands to the documents screen, a hit, a value to view or a filter, is in the view's
`handOff` with a serial, for the frontend to show once. `pinSearchExplain` keeps the shown
explanation; once another document is explained, the view's `comparison` says why one outranks
the other: both scores, the difference and each clause of the query on either side. An explanation
that doesn't match carries `whyNot`: the client looks up the query's terms (`getQueryTerms`), how
many documents hold them and the document's own terms, and names the likely causes as hints.

So is the analysis screen, which needs no index: `startAnalysisScreen` answers its first view and
fetches the components a custom analyzer is built from. Its operations, such as `submitAnalysis`,
`setAnalysisField`, `selectAnalysisToken` or `startAnalysisStopWords`, answer the new view, and an
analysis comes with a `sessionChanged`. It outlives the index: opening another, or closing it, gives
it the new index's fields instead of ending it. `tryAnalysisAnalyzer` sends an analyzer as a whole
record, which the view carries for the frontend's form to edit, and the view's `tried` says whether
leia took it. The analyzer is the client's: every search screen session parses its queries with it,
without the frontend passing it on.

The commits screen is a session too, and the only one that needs no reader: `startCommitsScreen`
answers its first view on an index opened with or without one, and its operations, such as
`selectCommit`, `selectCommitSegment` or `readCommitsAgain`, answer the new view. A commit comes
whole once it is selected, with a `sessionChanged`. The view's `documents` says where the selected
segment's documents are, or why they are nowhere, for the frontend to show with
`showDocumentsSegment`; `showCommitsSegment` goes the other way. Its `mergeHints` and
`segmentMergeHints` say what the selected commit and segment suggest, measured against the
defaults of Lucene's `TieredMergePolicy`: too many deleted documents, or more segments than it
keeps for their sizes. leia only hints; it never merges. Its `diskUsage` and `segmentDiskUsage`
group the selected commit's and segment's bytes by what their files hold: postings, stored fields,
doc values and so on, with a compound file's bytes a group of their own.

So is the check screen, which needs no reader either: `startCheckScreen` answers its first view and
lists the indexes with the segments of their latest commits, which come with a `sessionChanged`.
Its operations, such as `toggleCheck`, `setCheckLevel` or `runCheck`, answer the new view, and the
check is a job of the session, which it polls itself. The view joins the outcome to the indexes and
segments listed. CheckIndex's report comes as a window: `window` lines on either side of the line
it is anchored to (100 unless `startCheckScreen` asks for another), which follows the report's end
until `scrollCheckOutput` moves it to the frontend's top line.

The window that writes a copy in a newer Lucene is a session too, which needs a reader:
`startConvertWindow` answers its first view and asks for the runtimes that can write one, then for
the plan of the newest, each with a `sessionChanged`. The folder is the frontend's line, sent with
`chooseConvertTarget` and `writeConvertCopy`; `~` and relative paths are leia's. The copy is a job
of the session, which it polls itself; `stopConvertCopy` stops it, and so does `closeSession`, which
a frontend sends when it closes the window. A folder the copy can't go to is the view's
`startError`. `completePath` completes a typed path on leia's machine, with jars if asked for.

So is the window that downloads runtimes, which needs no index and outlives each:
`startRuntimesWindow` answers its first view, then reads the runtimes and plans the download off
the client's thread, with a `sessionChanged`. The rows come whole; `toggleRuntimesRow` and
`checkRuntimesSection` name one by its position. `useRuntimesMirror` sets the first mirror,
`installRuntimes` downloads what is checked and removes the unused files checked, as a job of the
session that it polls itself, and loads the new runtimes; a failed download is the view's `retry`,
which `answerRuntimesRetry` answers. `cancelRuntimesInstall` stops it, and so does `closeSession`;
leia waits for it to end at the end of stdin, so that no unfinished file is left.

So are the export prompts, of the terms of a field or of a document, which need a reader:
`startExportWindow` takes a `field` or a `docId` and answers the first view, with a default file.
`setExportOptions` sets the terms' delimiter and format, or whether a document's indexed terms are
rebuilt. The file is the frontend's line, sent with `writeExport`; a file that exists is first a
question, which the same file again answers by overwriting it. `copyExport` exports a document for
the clipboard: its JSON is in the view's `copy` once, in the first view after it is done. The
export is a job of the session, which it polls itself; the session lives until the frontend closes
it, past the prompt while the export runs, and `closeSession` stops a running export.

So is the open prompt, which needs no index and survives its own open: `startOpenWindow` answers
its first view, from the path given, else the one that failed in the window closed last, else the
open index's, with the recent paths and the `Directory` chosen last. `browseOpenHistory` steps
through the recent paths from the frontend's line, `clearOpenHistory` forgets them,
`setOpenOptions` sets the `Directory` and the reader, and `openIndexPath` opens the line; with a
reader, leia reads the statistics too, and closes the index again if it can't. A `sessionChanged`
brings the outcome: `opened` once open, or the `error`, its `errorCode` and whether opening
without a reader may help. The frontend then starts the screens it shows, and closes the window
with `closeSession`.

So is the log window, which needs no index and outlives each: `startLogWindow` answers its first
view, with the last records leia logged from the level chosen last, else from the level logged at.
The session looks for new records every 100 ms, and a `sessionChanged` says that they changed its
view. `setLogLevel` shows the records from another level on, which leia logs at from then on, but
never less verbose than `leia.log.level` asked for. The lines come as a window, as CheckIndex's
report does, which `scrollLog` moves; `copyLog` answers the view with the records shown in its
`copy`, as `leia.log` has them.

## Keys

| Key | Action |
|---|---|
| `o` | open an index: `Tab` completes (see below), `↑` `↓` the last opened paths, `Ctrl+D` the `Directory`, `Ctrl+N` the reader |
| `c` | close the open index |
| `R` | reopen the index, if another process committed to it since |
| `X` | list the loaded jars and add more; `Tab` completes directories and jars |
| `W` | on the overview: write a copy of the index in a newer Lucene; `Ctrl+T` the runtime, `Ctrl+S` the segments, `Ctrl+N` the norms, `Ctrl+V` the doc values to derive from terms; once written, `Enter` opens the copy |
| `D` | on the start screen: download the runtimes |
| `T` | on the start screen: the next theme, remembered |
| `N` | on the start screen: the next language, remembered |
| `U` | on the start screen: the update check at start on or off, remembered |
| `L` | show the log; `-`/`+` change its level, `y` copies it |
| `?` | **every key of the shown screen**, by group; `Tab` switches to About: version, the Java and runtimes, the open index, the licence |
| `1` … `7` | overview, documents, terms, commits, search, analysis, check |
| `Backspace` | go back to where the last jump came from |
| `Esc` | stop what is running; with nothing running, quit |
| `q`, `Ctrl+C` | quit |

`Tab` in a path input lists several matches below it: `↑` `↓` `PgUp` `PgDn` choose, `Enter` or
`Tab` take one, typing narrows, `Esc` closes. The footer of each screen shows its common keys and
ends in `? keys`. Every screen gives these keys one meaning:

| Key | Meaning |
|---|---|
| `↑` `↓` `j` `k` `PgUp` `PgDn` `Home` `End` `G` | move; `g g` goes to the top |
| `Tab` `Shift+Tab` | next and previous panel |
| `←` `→` | the screen's step: the document, the column, the value |
| `/` | the screen's input: seek a field or a term, or type the query or the text |
| `Enter` | open or drill into the selection |
| `s` `S` | sort: the next column, the other direction. On the search screen, `s` sets the similarity and the sort, and `S` reverses the hits' order. On a doc values row of the terms screen, `s` counts the doc values, and `=` compares a sorted field's with its terms |
| `g` | go to another screen with the selection: `t` terms, `s` search, `a` analysis, `c` commit, `d` document, `m` similar documents, `n` nearest vectors, `x` the document explained for the search shown, `g` the top. The menu lists the jumps the selection allows |
| `b` `B` | browse the documents through a filter, or clear it |
| `v` `y` `E` `r` | view a value, copy, export, again (read, list or analyze again). The viewer steps through the documents as their screen does: `←` `→` past the field's last or first value, `[` `]`, `<` `>`, `P` and `i` |
| `n` `t` `h` `f` `F` | the number format, the point format, hex, the field |

Every text input edits alike: `←` `→` `Home` `End` move, `Backspace` `Delete` delete, `Ctrl+U`
clears the whole input, `Ctrl+K` deletes to the end, `Ctrl+W` the word (a path's component) before
the cursor, and `Ctrl+A` `Ctrl+E` go to the start and the end.

## Folders

None has to exist; leia creates nothing until it writes.

| | What's in it | Linux and other Unix: yours | Linux: system-wide | Windows: yours | Windows: system-wide |
|---|---|---|---|---|---|
| **config** | `theme`, `themes/`, `language`, `update-check`, `locales/`, `jars/`, `mirrors`, `mirror` | `$XDG_CONFIG_HOME/leia`, then `~/.config/leia` | each entry of `$XDG_CONFIG_DIRS` plus `/leia` (default `/etc/xdg/leia`) | `%APPDATA%\leia` | `%PROGRAMDATA%\leia` |
| **data** | `runtimes/` | `$XDG_DATA_HOME/leia`, then `~/.local/share/leia` | each entry of `$XDG_DATA_DIRS` plus `/leia` (default `/usr/local/share/leia`, `/usr/share/leia`) | `%LOCALAPPDATA%\leia` | `%PROGRAMDATA%\leia` |
| **state** | `leia.log`, `history` | `$XDG_STATE_HOME/leia`, then `~/.local/state/leia` | none | `%LOCALAPPDATA%\leia` | none |
| **cache** | `stored-fields/` | `$XDG_CACHE_HOME/leia`, then `~/.cache/leia` | none | `%LOCALAPPDATA%\leia\cache` | none |

- **Read** from the first candidate that has the item, yours before the system-wide ones.
- **Write** to the first of yours that can be written or created; never the temporary folder.
- An `XDG_*` variable that is unset, empty or relative is skipped. On Windows, an unset variable
  falls back to `AppData\Roaming` (config) or `AppData\Local` in your home folder.
- `leia.log`: written anew on each start; `L` shows it. `LEIA_OPTS=-Dleia.log.level=FINE` logs
  every call and its result from the start.
- `history`: the last 10 opened index paths.
- `stored-fields/`: which fields the segments you scanned with `f` store (names and document
  numbers, never values); at most 512 MB, a file dropped after 30 days unused.
  `-Dleia.cache.dir=<path>` moves it, an empty path turns it off.
- `theme`: the last choice of `T`; read from system-wide folders too, so an administrator can set a default.
- `language`: the last choice of `N`; read from system-wide folders too, so an administrator can set a default. `--lang` and `LEIA_LANG` choose for one run.
- `update-check`: `yes` or `no`, whether leia looks for a newer release at start, as asked on
  the first start; `U` on the start screen or the GUI's Settings switches it. Read from
  system-wide folders too, so an administrator can set a default. When on, leia makes one
  request per start to `api.github.com` for leia's latest release and sends nothing but its
  version (as the User-Agent); `leia.log` says how it went (newer, up to date, or failed and
  why), and a failure shows nowhere else. `-Dleia.update.url=` (empty) turns it
  off whatever the file says.
- `mirrors` and `mirror` (see [Runtimes](#runtimes)): read from system-wide folders too, so an
  administrator can name the company's mirror.
- `themes/` merge: leia's, then the system-wide, then yours.
- `locales/` merge message by message: yours, then the system-wide, then leia's, then English.
- `jars/` comes from your folders only, never a system-wide one.
- `runtimes/`: one beside `leia.jar` comes first. System-wide jars are checked by SHA-256 and
  size and never rewritten.
- `-Dleia.runtimes=<dir>` replaces its list, with no fallback.

## Themes of your own

A theme is `<name>.theme` (lower-case letters, digits, `-`) in `themes/` of a config folder, such
as `~/.config/leia/themes` or `%APPDATA%\leia\themes` (see [Folders](#folders)). leia reads them on
start; `T` cycles through them after its own six, and a file named like one of those replaces it.

1. Make the folder: `mkdir -p ~/.config/leia/themes` (on Windows, `%APPDATA%\leia\themes`).
2. Save this as `harbor.theme` in it. It uses 256-colour numbers, so it needs no 24-bit colour:

```
# harbor: blues and greens on the terminal's own background; needs 256 colours
base          = none
error         = 203
warning       = 214
success       = 114
accent        = 39
jsonKey       = 74
jsonString    = 114
jsonNumber    = 179
jsonLiteral   = 140
match         = black on 214
muted         = 244
border        = 240
borderFocused = 39
heading       = 39 bold
label         = 74
selection     = black on 39
selectionUnfocused = 39 bold
secondary     = 244 italic
sortMarker    = 170 bold
logo          = gazelle
```

3. Run `leia --theme harbor`, or press `T` on the start screen until the footer says `harbor`.

| Slot | What it styles |
|---|---|
| `base` | the whole screen, painted first; `none` keeps the terminal's own colours |
| `error`, `warning`, `success` | what failed, what needs attention, what went well |
| `accent` | what stands out without a meaning of its own: segment names, field names, formats |
| `jsonKey`, `jsonString`, `jsonNumber`, `jsonLiteral` | the parts of the viewer's JSON |
| `match` | a highlighted match in a text |
| `muted` | what is there but out of the way |
| `border`, `borderFocused` | a panel's border, and the focused panel's |
| `heading` | a section title, a table's header row |
| `label` | a key or a label, in front of its value |
| `selection`, `selectionUnfocused` | the selected row in the focused table, and in one without focus |
| `secondary` | what comes second of its kind, such as a stacked token |
| `sortMarker` | the `▲`/`▼` of a sorted column and the `↑`/`↓` of a search's sort; optional, `accent` if left out |
| `logo` | the start screen's logo, an icon (not a style) |

- Every slot is set once, and only `sortMarker` may be left out; `#` starts a comment. A theme without the five roles `heading`, `label`,
  `selection`, `selectionUnfocused` and `secondary` is left out and named on the start screen.
- A style is `none` (the terminal's own), or a colour, `on` a background colour, and modifiers,
  each part optional.
- A colour is a name (`black`, `red`, `green`, `yellow`, `blue`, `magenta`, `cyan`, `white`,
  `gray`, `dark-gray`, the `light-` ones, `bright-white`), 0–255, or `#RRGGBB` (24-bit colour).
- Modifiers: `bold`, `dim`, `italic`, `underlined`, `reversed`.
- leia's logos: `gazelle` (`dark`, `light`), `gazelle-aurora` (`nord`, `nord-aurora`), `gazelle-solarized-dark`,
  `gazelle-solarized-light`, `gazelle-acronym` and `gazelle-mono`.
- A file leia can't read is left out; the log says which line and why.

### Icons of your own

- An icon is two files in the themes folder: `<name>.chars`, a row of characters per line, and
  `<name>.colours`, a row of cells per line, one per character, separated by spaces.
- A cell is `foreground/background`, a `foreground` alone, or `-`. Colours are written as in a
  theme; `-` leaves what is beneath.
- A first line `chars = <other>` colours the characters of `<other>.chars`, yours or leia's. So
  `gazelle-sepia.colours` alone recolours leia's gazelle (30 rows of 38 cells):

  ```
  chars = gazelle
  - - - - - - - - - - - - - - - - - - - #704214 - - - - - - - - - - - - - - - #704214 - -
  …
  ```

- `logo = gazelle-sepia` in a theme then draws it.
- A row of characters may be shorter than its cells; the rest are spaces.
- An icon leia can't read leaves out the theme that names it; the log says why.

## Languages of your own

leia speaks English and German. A language of your own is a folder `locales/<CODE>/` of `.ftl`
files in a config folder, such as `~/.config/leia/locales/es` or `%APPDATA%\leia\locales\es` (see
[Folders](#folders)). `<CODE>` is 2 or 3 lower-case letters, the language's ISO 639 code. leia
reads the folders on start, and both the terminal UI and the GUI use them. Spanish, for example:

1. **Dump the template.** `leia --write-language es` copies leia's English files into
   `locales/es/` of your config folder and prints where:

   ```
   Wrote 6 files to /home/you/.config/leia/locales/es:
     common.ftl tui.ftl gui.ftl client.ftl keys.ftl language.ftl
   ```

   | File | Holds |
   |---|---|
   | `language.ftl` | the language's name, its numbers and dates, and its plural rules |
   | `common.ftl` | the words both the terminal UI and the GUI show: column headers, counts, labels |
   | `tui.ftl` | the terminal UI's own words: footers, windows, prompts |
   | `gui.ftl` | the GUI's own words: buttons, menus, tooltips |
   | `client.ftl` | what leia says about an index: progress, outcomes, warnings, errors |
   | `keys.ftl` | the names of the keys, such as `Ctrl` (`Strg` in German) |

2. **Set the language** in `language.ftl`: its own name, how it groups digits and writes
   decimals, its date pattern, and its plural rules. Copy the rules from CLDR's chart,
   [Language Plural Rules](https://www.unicode.org/cldr/charts/latest/supplemental/language_plural_rules.html),
   one line per category but `other`, which takes every number no rule takes:

   ```
   language-name = Español
   language-group-separator = .
   language-decimal-separator = ,
   language-date-pattern = dd/MM/yyyy HH:mm:ss
   language-plural-one = n = 1
   language-plural-many = e = 0 and i != 0 and i % 1000000 = 0 and v = 0 or e != 0..5
   ```

   leia counts whole numbers only, so a rule is read for integers: `many` here takes a million,
   two million and so on. A space as the separator is written `{ " " }`.

3. **Translate** the other files a message at a time. Keep each message's id, the part before
   `=`, and every `{ $variable }`, and translate the text around them:

   ```
   tui-key-quit = salir
   tui-start-log-file = L muestra el registro, que también se escribe en { $file }.
   ```

   A count has a variant per plural category of the language, `*` marking the one for every
   other number. Spanish has `many` besides English's `one` and `other`:

   ```
   common-count-docs = { $count ->
       [one] { $count } documento
       [many] { $count } de documentos
      *[other] { $count } documentos
   }
   ```

   This shows `1 documento`, `1.204.553 documentos` and `1.000.000 de documentos`. A message you
   leave in English shows in English, and so does one you delete, so you can translate a file at
   a time. A brace in a text is written `{ "{" }`.

4. **Use it:** `leia --lang es`, or `LEIA_LANG=es`, holds for one run. `N` on the start screen
   steps through the languages until it names Español, and saves the choice. In the GUI,
   choose it under Appearance, or run `leia-gui --lang es`.

To change a few words of English or German, don't copy the language: a file with only the
messages you change, such as `~/.config/leia/locales/de/mine.ftl` with

```
tui-key-quit = schließen
```

overrides those messages, and every other message stays leia's, its fixes included. The files
are leia's subset of [Fluent](https://projectfluent.org/): messages, attributes, terms, `{ $var }`
and selects on a variable. A message is taken from your files, then the system-wide ones,
then leia's own, then English.

- A file leia can't read, or one with something outside the subset, such as a function call,
  is left out whole. The start screen names it once (the first, and how many more), the GUI's
  About lists them all, and `leia.log` says which line and why.
- `--lang` naming a language whose files are all left out exits with the first one's reason.
- leia's own files are in `leia.jar` under `leia/locales/`, with `GLOSSARY.md`, the terms the
  German uses.

## License and disclaimer

leia is licensed under the Apache License, Version 2.0: see `LICENSE`. `NOTICE` lists the Apache
Lucene code it adapts and the third-party software in `leia.jar` and the GUI; `THIRD-PARTY.md` has
the licenses of the GUI's Rust crates. The Lucene jars that leia downloads into `runtimes/` carry
their own licenses.

leia stands for **L**uke **E**volved **I**ndex **A**nalysis. leia is in no way affiliated with,
endorsed by or connected to Disney, Lucasfilm or the Star Wars franchise.
