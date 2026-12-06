# FigCraft (downloaded here, not tracked)

The designs in `design/` are made with [FigCraft](https://github.com/storytold/figcraft), an
open-source design tool in Rust (MIT OR Apache-2.0), through its MCP server. This folder holds a
local copy. Git ignores everything in it but this README, so an agent that clones the repository
downloads FigCraft again, as below.

Tested with **FigCraft 0.19.0** on Linux x86_64 (WSL2).

## Download

Run these commands from this folder (`tools/figcraft/`). They use the latest release's tarball and
check it against the release's `SHA256SUMS.txt`:

```sh
version=0.19.0   # or the latest: curl -s https://api.github.com/repos/storytold/figcraft/releases/latest | grep tag_name
base=https://github.com/storytold/figcraft/releases/download/v$version
mkdir -p download dist
curl -sSL -o download/SHA256SUMS.txt "$base/SHA256SUMS.txt"
curl -sSL -o "download/figcraft-$version-linux-x86_64.tar.gz" "$base/figcraft-$version-linux-x86_64.tar.gz"
(cd download && grep " figcraft-$version-linux-x86_64.tar.gz\$" SHA256SUMS.txt | sha256sum -c -)
tar -xzf "download/figcraft-$version-linux-x86_64.tar.gz" -C dist
ln -sfn "dist/figcraft-$version-linux-x86_64/bin/figcraft-cli" figcraft-cli
./figcraft-cli --version
```

The tarball is about 120 MB. It holds `bin/figcraft`, the desktop app, and `bin/figcraft-cli`,
the command line with the MCP server. On another platform, take that platform's asset from the
release, such as `windows-x64-portable.zip` or `macos-universal.dmg`. Otherwise build the CLI from
source:

```sh
git clone https://github.com/storytold/figcraft && cd figcraft
cargo build --release -p figcraft-cli   # then copy target/release/figcraft-cli here
```

## Use as an MCP server

`figcraft-cli mcp` serves MCP on stdio. Headless mode needs no window, but it refuses to start
without its automation roots: a folder it may read, and a folder it may write.

To register it with Claude Code for this repository, run this from the repository's root. The
local scope isn't tracked:

```sh
claude mcp add --scope local figcraft -- "$PWD/tools/figcraft/figcraft-cli" mcp --headless \
  --automation-read-root "$PWD" --automation-write-root "$PWD/design"
```

A session started afterwards has the tools `mcp__figcraft__*`: `create_node`, `set_properties`,
`batch`, `export`, `screenshot`, `save_file` and the others.

The designs can also be rebuilt without Claude Code. `design/src/fc.py` is a minimal stdio MCP
client, and `design/src/frames.py` builds every frame with it:

```sh
python3 design/src/frames.py   # writes design/leia-egui.figcraft and design/*.png
```

## Notes for an agent

- Text is laid out with FigCraft's built-in fonts. Inter has the styles Regular, Italic,
  SemiBold and Bold; a `fontStyle` such as `Medium` falls back to Regular, with a warning.
- `create_node` takes a whole tree in one call (`children`), with auto layout through `props`:
  `layout`, `gap`, `padding`, `sizingH`/`sizingV` (`fixed`, `hug`, `fill`), `mainAlign` and
  `crossAlign`.
- A frame created with `fills: []` and a `fill` together comes out transparent: `fills` wins.
  Give one or the other.
- Each headless session is its own document. Save it with `save_file` before the session ends.
- A font file loads into a session without being installed: `run_command` with `text.loadFont`
  and `{"path": …}`. `frames.py` loads `assets/fonts/lucide.ttf` this way and draws the icons as
  text in the family `lucide`, with the codepoints of `src/icons.rs`.
- A frame clips its children by default. `ui.box` sets `clip: false`, so that focus rings and key
  caps can reach outside.
- `strokeSides` takes four widths, `[top, right, bottom, left]`: `[0, 0, 0, 2]` draws only a left
  edge, as the table's focused selection has. An inside stroke on a side also pushes the content
  in by its width, so take it off the padding.
- A spacer that fills both ways (`ui.spacer`) can stretch a row's height when it is the first
  child. In a row of buttons, `ui.push` fills only the width.
