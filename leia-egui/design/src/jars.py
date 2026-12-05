"""The jars (EX-1, EX-2): a place of the sidebar's tools, Ctrl+Shift+X (the TUI's X).

- Add jars: a jar, or a folder of jars, typed with Tab completing it on the client's machine (SH-8), loaded as
  `--jar` loads them at startup (addJars); the outcome says how many were loaded, which were loaded before, and
  what they added, by kind: analyzers, char filters, tokenizers, token filters, codecs and formats;
- the loaded jars, in the order leia loaded them (getJars): those added, and before them the jars of Lucene 10's
  runtime, which lead the chain;
- jars loaded stop Lucene 10's runtime from loading in place (RT-5): where it isn't installed yet, the place says so.

The answers are `addJars`' and `getJars`' on two of Lucene's analysis modules, stempel and phonetic.
"""

import tokens as t
from export import file_field
from overview import OPENED, READER
from shell import COMPACT, Shell, content, shell
from ui import (alert, button, capped, col, empty_state, icon, push, row, table, table_header, table_row, text,
                wrapped)

WIDTH = 967
INTRO = ("Jars with analysis components, codecs or formats of their own, loaded as --jar loads them at startup. "
         "They stay loaded until leia ends.")
RUNTIME = "/opt/leia/runtimes/lucene10"
RUNTIME_JARS = ["leia-lucene10.jar", "leia-core-1.0.0.jar", "lucene-queryparser-10.6.0.jar",
                "lucene-highlighter-10.6.0.jar", "lucene-sandbox-10.6.0.jar", "lucene-queries-10.6.0.jar",
                "lucene-suggest-10.6.0.jar", "lucene-analysis-common-10.6.0.jar", "lucene-backward-codecs-10.6.0.jar",
                "lucene-codecs-10.6.0.jar", "lucene-memory-10.6.0.jar", "lucene-facet-10.6.0.jar",
                "lucene-core-10.6.0.jar"]
ADDED = [("lucene-analysis-stempel-10.6.0.jar", "~/leia-jars/stempel"),
         ("commons-codec-1.17.2.jar", "~/leia-jars/phonetic"),
         ("lucene-analysis-phonetic-10.6.0.jar", "~/leia-jars/phonetic")]
COLUMNS = [("#", 44, "min"), ("Jar", 360, "min"), ("Folder", WIDTH - 44 - 360, "min")]


def frame(name, children, hints=False, theme="zinc-dark"):
    t.use(theme)
    s = Shell("Jars", opened=OPENED, enabled=READER, hints=hints)
    return shell(name, s, content(children, width=WIDTH))


def header():
    return col("page", [text("Jars", 20, t.FG, "SemiBold", letterSpacing=-0.2), wrapped(INTRO, 13)], gap=6,
               sizingH="fill")


def add_form(value="", focus=False, candidates=None, error=None, hints=False, busy=False):
    """The path's line with Add beside it; Tab completes the line, Enter adds."""
    line = file_field(value or "~/leia-jars/…", focus, (error, False) if error else None, False, candidates,
                      label="Add jars")
    if not error and not candidates:
        line["children"][-1] = text("A jar, or a folder of jars; Tab completes it.", 12, t.MUTED_FG)
    add = button("Adding…" if busy else "Add", "primary", True, None if busy else "plus")
    if hints:
        add = capped(add, "⏎", 70)
    go = col("go", [text(" ", 13), add if not busy else row("disabled", [add], opacity=0.45)], gap=8)
    return row("add", [line, go], gap=12, sizingH="fill", crossAlign="min")


def outcome(title, lines):
    """What the last add did: the jars loaded, those loaded before, and what they added by kind."""
    body = [text(title, 13, t.FG, "SemiBold")]
    for kind, names in lines:
        body.append(row(f"kind/{kind}", [text(kind, 12, t.MUTED_FG, width=110, sizingH="fixed"),
                                         wrapped(names, 12, t.FG)], gap=8, sizingH="fill", crossAlign="min"))
    return row("outcome", [icon("check", 16, t.GREEN), col("text", body, gap=6, sizingH="fill")], gap=12,
               sizingH="fill", crossAlign="min", padding=[12, 14, 12, 14], cornerRadius=8, fill=t.CARD,
               stroke=t.BORDER, strokeWeight=1, strokeAlign="inside")


def added_outcome():
    return outcome("Loaded 3 jars", [
        ("Analyzers", "org.apache.lucene.analysis.pl.PolishAnalyzer"),
        ("Token filters", "beiderMorse, daitchMokotoffSoundex, doubleMetaphone, phonetic, stempelPolishStem")])


def jar_rows(jars, first=1, cursor=None):
    rows = []
    for i, (name, folder) in enumerate(jars):
        state = "selected" if i == cursor else "normal"
        rows.append(table_row([text(str(first + i), 12, t.FAINT_FG), text(name, 13, t.FG),
                               text(folder, 12, t.MUTED_FG)], COLUMNS, state, padding=8))
    return rows


def added(jars, cursor=None):
    head = row("head", [text("Added", 14, t.FG, "SemiBold"), text(f"{len(jars)} jars, in the order loaded", 12,
                                                                    t.MUTED_FG)], gap=10)
    if not jars:
        return col("added", [head, col("empty", [empty_state(
            "puzzle", "No jars added", "Jars added here, with --jar or from the jars folder of leia's config show "
            "here, after those of Lucene 10's runtime.")], sizingH="fill", padding=[24, 0, 24, 0],
            crossAlign="center")], gap=12, sizingH="fill")
    return col("added", [head, table("jars", table_header(COLUMNS, 8), jar_rows(jars, len(RUNTIME_JARS) + 1,
                                                                                    cursor), width=WIDTH)],
               gap=12, sizingH="fill")


def runtime_jars(expanded=False):
    """Lucene 10's runtime's jars, first in the chain, folded by default."""
    head = row("head", [icon("chevron-down" if expanded else "chevron-right", 14, t.MUTED_FG),
                        text("Lucene 10's runtime", 14, t.FG, "SemiBold"),
                        text(f"{len(RUNTIME_JARS)} jars from {RUNTIME}, first in the chain", 12, t.MUTED_FG)], gap=8)
    parts = [head]
    if expanded:
        parts.append(table("runtime", table_header(COLUMNS, 8),
                           jar_rows([(j, RUNTIME) for j in RUNTIME_JARS])[:6], width=WIDTH, height=41 + 6 * 33,
                           scroll=(0.0, 0.46)))
    return col("runtime", parts, gap=12, sizingH="fill")


# --- The frames -------------------------------------------------------------------------------------------
def jars(theme="zinc-dark", name="Jars"):
    """None added yet: the line to add some, and Lucene 10's runtime's jars folded."""
    return frame(name, [header(), add_form(), added([]), runtime_jars()], theme=theme)


def jars_completing():
    """The line focused, Tab showing what it completes to: folders and jars."""
    candidates = [("stempel/", True), ("phonetic/", True), ("lucene-analysis-icu-10.6.0.jar", False)]
    return frame("Jars — completing", [header(), add_form("~/leia-jars/", True, candidates), added([]),
                                       runtime_jars()])


def jars_added():
    """Two folders added: three jars loaded, and what they brought by kind."""
    return frame("Jars — added", [header(), add_form("~/leia-jars/phonetic"), added_outcome(), added(ADDED, 0),
                                  runtime_jars()])


def jars_again():
    """A jar loaded before: nothing new, and the outcome says so."""
    node = row("outcome", [icon("info", 16, t.MUTED_FG),
                           col("text", [text("Nothing was loaded", 13, t.FG, "SemiBold"),
                                        wrapped("lucene-analysis-stempel-10.6.0.jar is loaded already.", 12)],
                               gap=6, sizingH="fill")], gap=12, sizingH="fill", crossAlign="min",
               padding=[12, 14, 12, 14], cornerRadius=8, fill=t.CARD, stroke=t.BORDER, strokeWeight=1,
               strokeAlign="inside")
    return frame("Jars — loaded before", [header(), add_form("~/leia-jars/stempel/lucene-analysis-stempel-10.6.0.jar"),
                                          node, added(ADDED), runtime_jars()])


def jars_error():
    """A path that isn't there: leia's reason under the line, which keeps the focus."""
    return frame("Jars — no such jar", [header(), add_form(
        "~/leia-jars/nori", True, error="Cannot add the jars: no such jar or directory: /home/ana/leia-jars/nori "
                                        "(INVALID_JAR -32017)"), added(ADDED), runtime_jars()])


def jars_runtime():
    """Lucene 10's runtime unfolded: its jars lead the chain; and a note while it isn't installed."""
    note = alert("Install lucene10 first", "Once jars are loaded, a runtime of Lucene 10 installed after them loads "
                 "only when leia starts again.", [button("Runtimes", "outline", True)], tone="neutral")
    return frame("Jars — the runtime's", [header(), note, add_form(), added(ADDED), runtime_jars(True)])


def jars_hints():
    """Ctrl held: Enter adds; the place is Ctrl+Shift+X from anywhere."""
    return frame("Jars — hints", [header(), add_form("~/leia-jars/phonetic", hints=True), added(ADDED),
                                  runtime_jars()], hints=True)


def jars_compact():
    t.use("zinc-dark")
    width = 600
    cols = [("Jar", 330, "min"), ("Folder", width - 330, "min")]
    rows = [table_row([text(n, 13, t.FG), text(f, 12, t.MUTED_FG)], cols, padding=8) for n, f in ADDED]
    head = col("page", [text("Jars", 20, t.FG, "SemiBold", letterSpacing=-0.2), wrapped(INTRO, 13)], gap=6,
               sizingH="fill")
    body = content([head, add_form("~/leia-jars/phonetic"), added_outcome(),
                    col("added", [text("Added", 14, t.FG, "SemiBold"),
                                  table("jars", table_header(cols, 8), rows, width=width)], gap=12, sizingH="fill"),
                    runtime_jars()], compact=True)
    s = Shell("Jars", collapsed=True, opened=OPENED, enabled=READER)
    return shell("Jars — compact", s, body, size=(COMPACT + 56 + 40, 900), compact=True)


FRAMES = [
    ("jars", jars),
    ("jars-zinc-light", lambda: jars("zinc-light", "Jars, zinc light")),
    ("jars-hints", jars_hints),
    ("jars-completing", jars_completing),
    ("jars-added", jars_added),
    ("jars-again", jars_again),
    ("jars-error", jars_error),
    ("jars-runtime", jars_runtime),
    ("jars-compact", jars_compact),
]
