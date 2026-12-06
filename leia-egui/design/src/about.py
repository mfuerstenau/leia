"""About (SH-1): a dialog behind the title bar's ⓘ (F1), over whatever is shown.

- About: leia's name, version and build, the project's link; the Java that runs it; every runtime leia knows, with
  its Lucene and where it was loaded from, or why it isn't (missing, incomplete, refused, a restart needed), and
  the servers of `--server`; the open index, what reads it, and why it opened without a reader if it did;
- Notices: the licence, leia's NOTICE (leia.jar's libraries and the code adapted from Lucene), and the crates and
  fonts leia-gui is built from (THIRD-PARTY.md), both embedded in leia-gui.

The versions are `version`'s and `getRuntimes`' answers, with the paths of a user's machine.
"""

import os

import tokens as t
from export import dialog, over
from overview import overview
from shell import H, W
from ui import (badge, button, col, icon, mono, push, row, rule, segmented, table, table_header, table_row, text,
                wrapped)

DIALOG_W = 640
URL = "https://github.com/mfuerstenau/leia"
LOADED = [("lucene10", "10.6.0", "9.x, 10.x"), ("lucene9", "9.12.3", "8.x"), ("lucene7", "7.7.3", "6.x, 7.x"),
          ("lucene5", "5.5.5", "4.x, 5.x"), ("lucene3", "3.6.2", "2.x, 3.x")]
COLUMNS = [("Runtime", 96, "min"), ("Lucene", 70, "min"), ("Reads", 76, "min"), ("State", 108, "min"),
           ("From, or why not", 242, "min")]
NOTICE = open(os.path.join(os.path.dirname(__file__), "..", "..", "..", "NOTICE"), encoding="utf-8").read().splitlines()
THIRD_PARTY = ["# Third-party licenses of leia-gui", "",
               "leia-gui, leia's GUI, is built from these Rust crates. Each is included under the license named,",
               "whose text follows. leia-gui also embeds the fonts Inter (SIL Open Font License 1.1) and Lucide",
               "(ISC License), named in `NOTICE`."]


def section(title, children):
    return col(f"section/{title}", [text(title, 13, t.FG, "SemiBold")] + list(children), gap=8, sizingH="fill")


def kv(label, value, mono_value=False):
    node = mono(value, 12, t.FG) if mono_value else text(value, 13, t.FG)
    return row(f"kv/{label}", [text(label, 13, t.MUTED_FG, width=96, sizingH="fixed"), node], gap=12,
               sizingH="fill")


def runtime_row(folder, lucene, reads, state=("Loaded", "success"), where=None, problem=None):
    color = {"warning": t.AMBER, "info": t.MUTED_FG}.get(state[1], t.RED)
    detail = (wrapped(problem, 12, color) if problem else
              text(where or f"/opt/leia/runtimes/{folder}", 12, t.MUTED_FG, textAutoResize="truncate", maxLines=1,
                   width=242, sizingH="fixed"))
    return table_row([text(folder, 13, t.FG, "SemiBold"), text(lucene or "—", 12, t.MUTED_FG),
                      text(reads, 12, t.MUTED_FG), badge(*state), detail], COLUMNS, padding=6)


def runtimes(rows, servers=()):
    parts = [table("runtimes", table_header(COLUMNS, 8), rows)]
    for home, lucene, reads in servers:
        parts.append(row("server", [icon("database", 14, t.MUTED_FG),
                                    text(f"Elasticsearch at {home}: Lucene {lucene}, reads {reads} first", 12,
                                         t.FG)], gap=8))
    return section("Runtimes", parts)


def header():
    mark = row("mark", [text("l", 20, t.PRIMARY_FG, "SemiBold")], width=40, height=40, sizingH="fixed",
               sizingV="fixed", mainAlign="center", fill=t.PRIMARY, cornerRadius=8)
    words = col("words", [row("name", [text("leia", 18, t.FG, "SemiBold"), text("1.0.0", 14, t.MUTED_FG)], gap=8),
                          text("A read-only Lucene index inspector · build fa97d049, 5 Dec 2026 18:24", 12,
                               t.MUTED_FG)], gap=2, sizingH="fill")
    link = row("link", [icon("external-link", 13, t.BLUE), text(URL, 12, t.BLUE)], gap=6)
    return col("leia", [row("brand", [mark, words], gap=12, sizingH="fill"),
                        row("links", [link, push(), button("Copy link", "ghost", True, "copy")], sizingH="fill")],
               gap=12, sizingH="fill")


def tabs(active):
    return row("tabs", [segmented(["About", "Notices"], active)], sizingH="fill")


def about_body(rows, index, servers=()):
    java = kv("Java", "25.0.4.1+1-LTS · Eclipse Adoptium · /usr/lib/jvm/temurin-25")
    return [tabs("About"), header(), rule(), java, runtimes(rows, servers), section("Open index", index)]


def frame(name, body, theme="zinc-dark", top=40):
    t.use(theme)
    page = overview(theme, name)
    node = dialog("About leia", "", body, [push(), button("Close", "outline", True)], width=DIALOG_W)
    # The dialog's body is empty: the title alone heads it.
    node["children"][0]["children"][0]["children"] = node["children"][0]["children"][0]["children"][:1]
    return over(page, node, top=top, width=DIALOG_W, size=(W, H))


def loaded_rows():
    return [runtime_row(f, v, r) for f, v, r in LOADED]


def reader_index():
    return [kv("Path", "/data/indexes/demo", True),
            kv("Read by", "Lucene 10.6.0 (lucene10), with a reader: 487 documents in 1 index")]


# --- The frames -------------------------------------------------------------------------------------------
def about(theme="zinc-dark", name="About"):
    """Every runtime loaded, the demo open with a reader."""
    t.use(theme)
    return frame(name, about_body(loaded_rows(), reader_index()), theme)


def about_missing():
    """lucene9 not installed and lucene5 incomplete: an index of Lucene 8.11 opened without a reader, and the
    dialog says why, with what helps."""
    t.use("zinc-dark")
    rows = [runtime_row("lucene10", "10.6.0", "9.x, 10.x"),
            runtime_row("lucene9", None, "8.x", ("Missing", "error"),
                        problem="Not installed: Runtimes downloads it."),
            runtime_row("lucene7", "7.7.3", "6.x, 7.x"),
            runtime_row("lucene5", None, "4.x, 5.x", ("Incomplete", "warning"),
                        problem="lucene-backward-codecs-5.5.5.jar is missing."),
            runtime_row("lucene3", "3.6.2", "2.x, 3.x")]
    index = [kv("Path", "/data/indexes/products-2019", True),
             kv("Read by", "nothing: opened without a reader, so only its commits and the check work"),
             row("why", [icon("lock", 14, t.AMBER),
                         wrapped("It was written by Lucene 8.11, which the runtime lucene9 reads, and lucene9 isn't "
                                 "installed.", 12, t.AMBER)], gap=8, sizingH="fill", crossAlign="min"),
             row("help", [button("Install runtimes", "outline", True)], gap=8)]
    return frame("About — a runtime missing", about_body(rows, index))


def about_restart():
    """Jars added before lucene10 was installed: it loads only after a restart; and a server of --server."""
    t.use("zinc-dark")
    rows = [runtime_row("lucene10", "10.6.0", "9.x, 10.x", ("Restart", "info"),
                        problem="Installed, but jars were loaded first: it loads when leia starts again."),
            runtime_row("lucene9", "9.12.3", "8.x"),
            runtime_row("lucene7", "7.7.3", "6.x, 7.x"),
            runtime_row("lucene5", "5.5.5", "4.x, 5.x", ("Refused", "error"),
                        problem="leia-lucene5.jar is outdated: not the one leia.jar embeds."),
            runtime_row("lucene3", "3.6.2", "2.x, 3.x")]
    index = [text("No index open.", 13, t.MUTED_FG)]
    return frame("About — restart, refused, a server", about_body(
        rows, index, servers=[("/opt/elasticsearch-9.1.0", "10.2.2", "9.x, 10.x")]))


def notices(theme="zinc-dark", name="About — notices"):
    """The licence, leia's NOTICE and the GUI's third-party list, in Hack, scrolling."""
    t.use(theme)
    lines = NOTICE[:22] + [""] + THIRD_PARTY
    pane = col("notices", [mono(line or " ", 12, t.FG) for line in lines], gap=0, sizingH="fill", height=470,
               sizingV="fixed", padding=[10, 12, 10, 12], cornerRadius=8, fill=t.BG, stroke=t.BORDER,
               strokeWeight=1, strokeAlign="inside", clip=True)
    licence = wrapped("leia is licensed under the Apache License, Version 2.0: "
                      "https://www.apache.org/licenses/LICENSE-2.0", 13)
    return frame(name, [tabs("Notices"), licence, pane], theme)


FRAMES = [
    ("about", about),
    ("about-zinc-light", lambda: about("zinc-light", "About, zinc light")),
    ("about-missing", about_missing),
    ("about-restart", about_restart),
    ("about-notices", notices),
]
