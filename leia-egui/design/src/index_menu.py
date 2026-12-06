"""The open index's menu (OP-4, OP-5): the title bar's badge, on every place while an index is open.

- its path and how it is read;
- Reopen (Ctrl+Shift+R): the latest commit, if it changed; the screens follow it and the marks for Back are dropped;
  "Unchanged" otherwise. It needs a reader: without one, it is disabled and says so (SH-2);
- Close (Ctrl+Shift+W): closes the index and stops its jobs; the Open place shows its form again, with the path;
- the menu says how the last reopen went; a shortcut opens it to show that.

The Opened card of the Open place has Reopen and Close too.
"""

import tokens as t
from commits import commits_no_reader
from overview import OPENED, READER, overview
from shell import W, Shell, content, floating, index_menu, index_menu_at, shell
from ui import badge, button, capped, card, col, row, rule, text, wrapped

PATH = "/data/indexes/demo"
READ = "Lucene 10.6.0 (lucene10), with a reader"
NO_READER = {"Open", "Commits", "Check", "Analysis", "Runtimes", "Jars", "Log"}
FEATURES = ["Commits", "Documents", "Doc values", "Explain", "Highlight", "KNN graph", "KNN vectors", "Points",
            "Positions", "Postings", "Reconstruct", "Reopen", "Search", "Stored values", "Term vectors", "Terms"]


def with_menu(name, menu, theme="zinc-dark"):
    t.use(theme)
    x, y = index_menu_at(W, Shell("Overview"))
    return overview(theme, name, pressed="Index", overlays=[floating(menu, x, y)])


# --- The frames -------------------------------------------------------------------------------------------
def index_open(theme="zinc-dark", name="Index menu"):
    """The badge's menu open, Reopen under the pointer."""
    return with_menu(name, index_menu(PATH, READ, hovered="Reopen"), theme)


def index_unchanged():
    """Reopen found no newer commit: nothing changed, and the menu says so."""
    return with_menu("Index menu — unchanged", index_menu(
        PATH, READ, outcome=("check", "Unchanged: segments_4 is still the latest commit.", "plain")))


def index_reopened():
    """Reopen found a newer commit: the screens follow it, and the marks for Back went."""
    return with_menu("Index menu — reopened", index_menu(
        PATH, READ, outcome=("rotate-cw", "Reopened: segments_5, 512 documents in 1 index.", "ok")))


def index_failed():
    return with_menu("Index menu — failed", index_menu(
        PATH, READ, outcome=("circle-x", "Reopen failed: no segments* file found in /data/indexes/demo "
                                         "(INDEX_NOT_FOUND -32002)", "error")))


def index_no_reader():
    """Opened without a reader: Reopen is disabled and says why; Close works."""
    t.use("zinc-dark")
    menu = index_menu(PATH, "Lucene 10.6.0, without a reader: its commits and the check", reopen=False,
                      why="Reopen needs a reader: open the index with one to follow its new commits.",
                      hovered="Close")
    x, y = index_menu_at(W, Shell("Commits"))
    return commits_no_reader("Index menu — without a reader", pressed="Index", overlays=[floating(menu, x, y)])


def opened_card(hints=False):
    """The Open place once the index opened: what reads it, what works on it, Reopen, Close and Open another."""
    chips = row("features", [badge(f) for f in FEATURES[:8]], gap=6)
    chips2 = row("features-2", [badge(f) for f in FEATURES[8:]], gap=6)
    reopen = button("Reopen", "outline", True, "rotate-cw")
    close = button("Close", "outline", True, "folder-x")
    if hints:
        reopen, close = capped(reopen, "⇧R", 92), capped(close, "⇧W", 84)
    footer = row("footer", [reopen, close, row("spacer", [], sizingH="fill"),
                            button("Open another index", "outline", True)], gap=8, sizingH="fill")
    return card("opened", [
        row("title", [badge("Opened", "success"), text("~/indexes/demo", 13, t.FG, "SemiBold")], gap=10),
        wrapped("Read by Lucene 10.6.0, with a reader. 1 index · 487 documents.", 13),
        col("works", [text("What works on it", 12, t.FAINT_FG, "SemiBold"), chips, chips2], gap=8),
        rule(), footer], gap=16)


def open_opened(hints=False):
    t.use("zinc-dark")
    body = content([col("page", [text("Open an index", 20, t.FG, "SemiBold", letterSpacing=-0.2),
                                 wrapped("Read-only: leia never writes to an index.", 13)], gap=6, sizingH="fill"),
                    opened_card(hints)])
    s = Shell("Open", opened=OPENED, enabled=READER, hints=hints)
    return shell("Open — opened" + (", hints" if hints else ""), s, body)


def open_closed():
    """After Close: no index, the form again with the closed index's path, ready to open it again."""
    t.use("zinc-dark")
    from frames import open_form  # noqa: PLC0415 — frames.py holds the open form
    note = row("closed", [badge("Closed", "neutral"), text("/data/indexes/demo: its screens and jobs ended.", 13,
                                                           t.MUTED_FG)], gap=10)
    body = content([col("page", [text("Open an index", 20, t.FG, "SemiBold", letterSpacing=-0.2),
                                 wrapped("Read-only: leia never writes to an index.", 13)], gap=6, sizingH="fill"),
                    note, open_form("/data/indexes/demo")])
    return shell("Open — closed", Shell("Open"), body)


FRAMES = [
    ("index-menu", index_open),
    ("index-menu-nord", lambda: index_open("nord", "Index menu, Nord")),
    ("index-menu-unchanged", index_unchanged),
    ("index-menu-reopened", index_reopened),
    ("index-menu-failed", index_failed),
    ("index-menu-no-reader", index_no_reader),
    ("open-opened", open_opened),
    ("open-opened-hints", lambda: open_opened(True)),
    ("open-closed", open_closed),
]
