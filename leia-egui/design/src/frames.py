"""Builds design/leia-egui.figcraft and its PNGs through FigCraft's MCP server.

    python3 design/src/frames.py [slug ...]

With slugs, only those frames are exported (the .figcraft is then not written).

The frames:
- the shell: its title bar and the Appearance popup, the rail with the keyboard hints and the focus;
- the open window (as a form in each palette, and failed) and the runtimes window (choosing, and
  installing with a failed download);
- the shared patterns of the index screens (patterns.py);
- the overview (overview.py) and the terms with the index structures (terms.py), and so on, a module per screen;
- the rest of the shell: the log (log.py), About (about.py), the jars (jars.py) and the open index's menu
  (index_menu.py).

The tokens are those of src/theme.rs (tokens.py); change both together. The icons are Lucide's, from
widgets/assets/fonts/lucide.ttf, which the session loads as egui does.
"""

import glob
import os
import re
import shutil
import sys

import about
import analysis
import check
import commits
import convert
import documents
import export
import index_menu
import jars
import log
import overview
import patterns
import search
import terms
import tokens as t
from fc import REPO, Client
from shell import W, Shell, appearance_at, appearance_popup, content, modal, shell
from ui import (badge, button, capped, card, checkbox, col, dialog, field, floating, focused, input_field, progress,
                radio, row, rule, section_title, select, segmented, spacer, switch, table, table_header, table_row,
                text, wrapped)
from ui import alert as alert_box


# --- Open ---------------------------------------------------------------------------------------
RECENT = ["~/indexes/wikipedia-en", "~/indexes/products-2019", "/srv/solr/catalog/data/index",
          "/srv/elasticsearch/data/nodes/0/indices/k2X9a/0/index"]


def open_form(path=None, error=None, compact=False, hints=False, focus=None):
    recent = [row(f"recent/{i}", [text(p, 13, t.MUTED_FG, sizingH="fill")], sizingH="fill", padding=[6, 10, 6, 10],
                  cornerRadius=t.RADIUS) for i, p in enumerate(RECENT)]
    line = input_field(path or "~/indexes/…", placeholder=path is None)
    if focus == "path":
        line = focused(line)
    path_field = [text("Path", 13, t.FG, "SemiBold"), line]
    if error:
        path_field.append(alert_box(*error))
    path_field.append(col("recent", [text("Recent", 12, t.FAINT_FG, "SemiBold")] + recent, gap=2, sizingH="fill"))
    reader_switch = capped(switch(True), "N", 32) if hints else switch(True)
    options = [
        field("Directory", segmented(["FS", "MMAP", "NIO"], "FS"), "How Lucene reads the files."),
        col("reader", [text("Read documents", 13, t.FG, "SemiBold"),
                       row("switch-row", [reader_switch, text("Open a reader", 13, t.MUTED_FG)], gap=10),
                       wrapped("Without one, only the commits and the check work.", 12)], gap=8, sizingH="fill"),
    ]
    options = (col if compact else row)("options", options, gap=24 if not compact else 16, sizingH="fill",
                                        crossAlign="min")
    open_button = button("Open index")
    footer = row("footer", [text("A folder with an index, or with indexes below it.", 12, t.FAINT_FG, sizingH="fill"),
                            capped(open_button, "↵", 104) if hints else open_button], sizingH="fill", gap=16)
    return card("open", [col("path", path_field, gap=8, sizingH="fill"), rule(), options, rule(), footer],
                padding=20 if compact else 24)


def open_body(path=None, error=None, compact=False, hints=False, focus=None):
    return content([col("page", [text("Open an index", 20, t.FG, "SemiBold", letterSpacing=-0.2),
                                 wrapped("Read-only: leia never writes to an index.", 13)], gap=6, sizingH="fill"),
                    open_form(path, error, compact, hints, focus)], compact=compact)


def open_frame(name, error=None, theme="zinc-dark"):
    t.use(theme)
    runtimes = ("4 of 5 runtimes loaded", "warning") if error else ("5 runtimes loaded", "success")
    path = "~/indexes/products-2019" if error else None
    return shell(name, Shell("Open", runtimes=runtimes), open_body(path, error))


def open_failed():
    t.use("zinc-dark")
    return open_frame("Open — failed", (
        "No runtime reads this index",
        "It was written by Lucene 8.11, which the runtime lucene9 reads, and lucene9 isn't installed.",
        [button("Open without a reader", "outline", True), button("Install runtimes", "ghost", True)]))


# --- The shell ----------------------------------------------------------------------------------
def shell_appearance():
    t.use("zinc-dark")
    x, y = appearance_at(W)
    return shell("Shell — appearance", Shell("Open", focus="Appearance"), open_body(),
                 overlays=[floating(appearance_popup(), x, y)])


def shell_rail_hints():
    """Compact: below 900 px the sidebar is a rail, below 640 px of content the columns stack."""
    t.use("zinc-dark")
    size = (640, 760)
    s = Shell("Open", collapsed=True, hints=True, focus="Runtimes")
    return shell("Shell — rail, hints, focus", s, open_body(compact=True, hints=True, focus="path"), size=size,
                 compact=True)


# --- Runtimes -------------------------------------------------------------------------------------
RUNTIMES = [
    ("lucene10", "Lucene 10", "9.x, 10.x", ("Loaded", "success"), "—", False),
    ("lucene9", "Lucene 9", "8.x", ("Missing", "error"), "14.1 MB", True),
    ("lucene7", "Lucene 7", "6.x, 7.x", ("Loaded", "success"), "—", False),
    ("lucene5", "Lucene 5", "4.x, 5.x", ("Incomplete", "warning"), "7.2 MB", True),
    ("lucene3", "Lucene 3", "2.x, 3.x", ("Loaded", "success"), "—", False),
]
COLUMNS = [("", 28, "min"), ("Runtime", 243, "min"), ("Reads indexes of", 173, "min"), ("State", 140, "min"),
           ("Download", 92, "max")]
RUNTIMES_INTRO = "leia reads each Lucene version with a runtime of its own, downloaded into " \
                 "~/.local/share/leia/runtimes."


def runtimes_table():
    rows = []
    for i, (folder, name, reads, (state, tone), size, checked) in enumerate(RUNTIMES):
        rows.append(table_row([checkbox(checked),
                               col("name", [text(name, 13, t.FG, "SemiBold"), text(folder, 12, t.FAINT_FG)], gap=2),
                               text(reads, 13, t.MUTED_FG), badge(state, tone),
                               text(size, 13, t.FG if checked else t.FAINT_FG)], COLUMNS,
                              "unfocused" if i == 1 else "normal"))
    return table("table", table_header(COLUMNS), rows)


def unused_files():
    item = row("unused", [checkbox(True),
                          col("text", [text("lucene9/lucene-core-9.11.0.jar", 13, t.FG, "SemiBold"),
                                       text("Listed by no runtime: left by an older leia.", 12, t.MUTED_FG)], gap=2,
                              sizingH="fill"),
                          text("3.9 MB", 13, t.MUTED_FG)], gap=12, sizingH="fill", padding=[10, 12, 10, 12],
               cornerRadius=8, stroke=t.BORDER, strokeWeight=1, strokeAlign="inside")
    return col("unused-files", [section_title("Unused files", "Removed with the install, unless unchecked."), item],
               gap=12, sizingH="fill")


def runtimes_choose():
    t.use("zinc-dark")
    mirror = row("mirror", [col("label", [text("Download from", 13, t.FG, "SemiBold"),
                                          text("Tried first; the others follow if it fails.", 12, t.MUTED_FG)],
                                gap=2, sizingH="fill"),
                            select("Maven Central · repo1.maven.org", 284)], sizingH="fill", gap=24)
    footer = row("footer", [text("2 runtimes · 7 jars · 21.3 MB to download · 1 file to remove", 13, t.MUTED_FG,
                                 sizingH="fill"), button("Install 2 runtimes")], sizingH="fill", gap=8)
    body = content([col("page", [text("Runtimes", 20, t.FG, "SemiBold"), wrapped(RUNTIMES_INTRO, 13)], gap=6,
                        sizingH="fill"), runtimes_table(), unused_files(), rule(), mirror, footer], width=720)
    return shell("Runtimes — choose", Shell("Runtimes", runtimes=("3 of 5 runtimes loaded", "warning")), body,
                 actions=[button("Read again", "outline", True)])


JARS = [("lucene9", [("lucene-core-9.12.3.jar", 1.0, "4.1 MB"), ("lucene-backward-codecs-9.12.3.jar", 0.38, "failed"),
                     ("lucene-queryparser-9.12.3.jar", 0.0, "waiting")]),
        ("lucene5", [("lucene-analyzers-common-5.5.5.jar", 1.0, "1.6 MB")])]


def runtimes_installing(question=None):
    groups = []
    for folder, jars in JARS:
        lines = []
        for name, fraction, note in jars:
            color = t.RED if note == "failed" else (t.GREEN if fraction == 1.0 else t.PRIMARY)
            lines.append(row("jar", [text(name, 13, t.FG, sizingH="fill"), progress(160, fraction, color),
                                     row("note", [text(note, 12, t.RED if note == "failed" else t.MUTED_FG)],
                                         width=64, sizingH="fixed", mainAlign="max")], gap=16, sizingH="fill"))
        groups.append(col(folder, [text(folder, 12, t.MUTED_FG, "SemiBold")] + lines, gap=10, sizingH="fill"))
    overall = col("overall", [row("labels", [text("Installing 2 runtimes", 14, t.FG, "SemiBold", sizingH="fill"),
                                             text("9.4 of 21.3 MB", 12, t.MUTED_FG)], sizingH="fill"),
                              progress(670, 0.44)], gap=10, sizingH="fill")
    install = card("install", [overall, rule()] + groups, gap=20)
    body = content([col("page", [text("Runtimes", 20, t.FG, "SemiBold"), wrapped(RUNTIMES_INTRO, 13)], gap=6,
                        sizingH="fill"), install], width=720)
    overlays = modal(question) if question else []
    return shell("Runtimes — retry", Shell("Runtimes", runtimes=("3 of 5 runtimes loaded", "warning")), body,
                 actions=[button("Cancel install", "outline", True)], overlays=overlays)


def retry_dialog():
    mirrors = [("Maven Central", "repo1.maven.org", "HTTP 503 Service Unavailable", False),
               ("Google", "maven-central.storage-download.googleapis.com", None, True),
               ("Aliyun", "maven.aliyun.com", None, False)]
    options = []
    for name, host, failure, on in mirrors:
        options.append(row("mirror", [radio(on),
                                      col("text", [text(name, 13, t.FG, "SemiBold"),
                                                   text(failure or host, 12, t.RED if failure else t.MUTED_FG)], gap=2,
                                          sizingH="fill")],
                           gap=12, sizingH="fill", padding=[10, 12, 10, 12], cornerRadius=t.RADIUS,
                           stroke=t.MUTED_FG if on else t.BORDER, strokeWeight=1, strokeAlign="inside"))
    return dialog("Download failed",
                  "lucene-backward-codecs-9.12.3.jar could not be downloaded from Maven Central. "
                  "Retry from another mirror, or stop.",
                  [col("mirrors", options, gap=8, sizingH="fill")],
                  [button("Stop install", "destructive"), spacer(), button("Retry from Google")])


def runtimes_retry():
    t.use("zinc-dark")
    return runtimes_installing(retry_dialog())


# --- Build ------------------------------------------------------------------------------------
FRAMES = [
    ("open-form", lambda: open_frame("Open — form")),
    ("open-form-zinc-light", lambda: open_frame("Open — form, zinc light", theme="zinc-light")),
    ("open-form-nord", lambda: open_frame("Open — form, Nord", theme="nord")),
    ("open-failed", open_failed),
    ("shell-appearance", shell_appearance),
    ("shell-rail-hints", shell_rail_hints),
    ("runtimes-choose", runtimes_choose),
    ("runtimes-retry", runtimes_retry),
] + patterns.FRAMES + overview.FRAMES + terms.FRAMES + documents.FRAMES + search.FRAMES + analysis.FRAMES + commits.FRAMES + check.FRAMES + export.FRAMES + convert.FRAMES \
    + log.FRAMES + about.FRAMES + jars.FRAMES + index_menu.FRAMES


def mono_font():
    """egui's monospace font, Hack, from the epaint_default_fonts that Cargo.lock names, in cargo's registry."""
    lock = open(os.path.join(REPO, "Cargo.lock"), encoding="utf-8").read()
    version = re.search(r'name = "epaint_default_fonts"\nversion = "([^"]+)"', lock).group(1)
    home = os.environ.get("CARGO_HOME", os.path.expanduser("~/.cargo"))
    found = glob.glob(os.path.join(home, "registry", "src", "*", f"epaint_default_fonts-{version}", "fonts",
                                   "Hack-Regular.ttf"))
    if not found:
        sys.exit(f"Hack-Regular.ttf of epaint_default_fonts {version} isn't in {home}: run cargo fetch first")
    # FigCraft reads only below the crate: a copy in cargo's target, which git ignores.
    copy = os.path.join(REPO, "target", "design", "Hack-Regular.ttf")
    os.makedirs(os.path.dirname(copy), exist_ok=True)
    shutil.copyfile(found[0], copy)
    return copy


def main(only):
    design = os.path.join(REPO, "design")
    client = Client()
    try:
        client.tool("run_command", command="text.loadFont",
                    params={"path": os.path.join(REPO, "widgets", "assets", "fonts", "lucide.ttf")})
        client.tool("run_command", command="text.loadFont", params={"path": mono_font()})
        x = 0
        for slug, build in FRAMES:
            if only and slug not in only:
                continue
            node = build()
            node.update(x=x, y=0)
            x += node["props"].get("width", W) + 160
            created = client.tool("create_node", outline=True, **node)
            client.tool("export", ids=[created["id"]], path=os.path.join(design, f"{slug}.png"), scale=1)
            print("frame", slug, created["id"])
        if not only:
            client.tool("save_file", path=os.path.join(design, "leia-egui.figcraft"))
    finally:
        client.close()
    t.use("zinc-dark")


if __name__ == "__main__":
    main(set(sys.argv[1:]))
