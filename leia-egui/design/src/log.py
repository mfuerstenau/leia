"""The log (SH-5), as the log window's session shows it (ADR 0140, ADR 0151).

- leia's log records from the level shown on, each line as `leia.log` has it, toned by its record's level: SEVERE
  red, WARNING amber; a record's trace or answer goes on in lines of its own;
- the level shown is a choice of seven, SEVERE to FINEST; choosing one sets the level leia logs at too, and the
  next window starts with it;
- new records come by themselves, at most every 100 ms, and the pane follows its end until the user scrolls up;
- the records are a window of lines around an anchor (ADR 0146 §6), as the check's output;
- Copy all puts the records shown on the clipboard, as `leia.log` has them;
- it needs no index, and outlives each.

The records are those `leia --rpc` logged as the GUI started it, opened and closed the demo index and added two
analysis modules' jars, with the paths of a user's machine (`/opt/leia`, `/data/indexes`).
"""

import tokens as t
from check import LINE_H, OUTPUT_PAD, output
from overview import OPENED, READER
from shell import COMPACT, Shell, content, shell
from ui import button, capped, col, floating, focused, icon, push, row, select, shadow, text, wrapped

WIDTH = 967
INTRO = ("leia's log records, from the level shown on, as they come. Choosing a level also sets the one leia logs "
         "at; the next start logs at INFO again.")
LEVELS = ["SEVERE", "WARNING", "INFO", "CONFIG", "FINE", "FINER", "FINEST"]

# (level, line) as the view's LogLines carry them.
STARTED = [
    ("INFO", "19:30:56.014 INFO    [Main] leia started with [--rpc]"),
    ("WARNING", "19:30:56.236 WARNING [VectorizationProvider] Java vector incubator module is not readable. For "
                "optimal vector performance, pass '--add-modules jdk.incubator.vector' to enable Vector API."),
    ("INFO", "19:30:56.337 INFO    [RuntimeFolders] Loaded the runtime /opt/leia/runtimes/lucene10"),
    ("INFO", "19:30:56.348 INFO    [RuntimeFolders] Loaded the runtime /opt/leia/runtimes/lucene9"),
    ("INFO", "19:30:56.357 INFO    [RuntimeFolders] Loaded the runtime /opt/leia/runtimes/lucene7"),
    ("INFO", "19:30:56.413 INFO    [RuntimeFolders] Loaded the runtime /opt/leia/runtimes/lucene5"),
    ("INFO", "19:30:56.417 INFO    [RuntimeFolders] Loaded the runtime /opt/leia/runtimes/lucene3"),
    ("INFO", "19:30:56.427 INFO    [LeiaBackend] leia backend 1.0.0 (fa97d049) ready on Java 25.0.4.1+1-LTS"),
    ("INFO", "19:30:56.460 INFO    [Main] Lucene jars are copied from Maven's local repository, ~/.m2/repository, "
             "where they match"),
    ("INFO", "19:30:56.461 INFO    [Main] Lucene jars are copied from Gradle's cache, "
             "~/.gradle/caches/modules-2/files-2.1, where they match"),
    ("INFO", "19:30:56.502 INFO    [Main] RPC mode: serving on stdin and stdout"),
    ("INFO", "19:30:56.695 INFO    [AddJarsHandler] Added the jars [/home/ana/leia-jars/stempel/lucene-analysis-"
             "stempel-10.6.0.jar, /home/ana/leia-jars/phonetic/commons-codec-1.17.2.jar, /home/ana/leia-jars/"
             "phonetic/lucene-analysis-phonetic-10.6.0.jar]"),
    ("INFO", "19:30:56.849 INFO    [OpenIndexHandler] Opened /data/indexes/demo (segments_4, 500 docs, segments by "
             "Lucene 10.6.0, 10.6.0, 10.6.0, read with Lucene 10.6.0, FS)"),
]
FINE = [
    ("INFO", "19:30:56.873 INFO    [LogBuffer] Logging at FINE"),
    ("FINE", "19:30:56.876 FINE    [RpcServer] closeIndex 14 {}"),
    ("INFO", "19:30:56.882 INFO    [CurrentIndex] Closed /data/indexes/demo"),
    ("FINE", "19:30:56.883 FINE    [LeiaBackend] closeIndex CloseIndexParams[]"),
    ("FINE", "    -> CloseIndexResult[path=Optional[/data/indexes/demo]]"),
    ("FINE", '19:30:56.884 FINE    [RpcServer] -> {"jsonrpc":"2.0","id":14,"result":{"path":"/data/indexes/demo"}}'),
    ("FINE", "19:30:56.886 FINE    [RpcServer] reopenIndex 16 {}"),
    ("FINE", "19:30:56.887 FINE    [LeiaBackend] reopenIndex ReopenIndexParams[]"),
    ("FINE", "    -> NO_INDEX_OPEN: No index is open"),
    ("FINE", "19:30:56.887 FINE    [RpcServer] reopenIndex 16 failed: NO_INDEX_OPEN No index is open"),
    ("FINE", '19:30:56.887 FINE    [RpcServer] -> {"jsonrpc":"2.0","id":16,"error":{"code":-32004,"message":"No '
             'index is open","data":{"error":"NO_INDEX_OPEN"}}}'),
    ("FINE", '19:30:56.966 FINE    [RpcServer] -> {"jsonrpc":"2.0","method":"sessionChanged","params":{"session":1,'
             '"version":5,"closed":false}}'),
    ("FINE", "19:31:02.118 FINE    [RpcServer] openIndex 17 {\"path\":\"/data/indexes/demo\",\"mode\":\"READER\"}"),
    ("INFO", "19:31:02.231 INFO    [OpenIndexHandler] Opened /data/indexes/demo (segments_4, 500 docs, segments by "
             "Lucene 10.6.0, 10.6.0, 10.6.0, read with Lucene 10.6.0, FS)"),
    ("FINE", "19:31:02.233 FINE    [LeiaBackend] openIndex OpenIndexParams[path=/data/indexes/demo, mode=READER, "
             "directory=Optional.empty]"),
    ("FINE", "    -> OpenIndexResult[path=/data/indexes/demo, mode=READER, numDocs=487, maxDoc=500, …]"),
]
TONE = {"SEVERE": "ERROR", "WARNING": "WARNING"}


def lines(records, level="INFO"):
    """The records at `level` or above, as the output pane's (tone, line)."""
    shown = LEVELS[:LEVELS.index(level) + 1]
    return [(TONE.get(lv, "PLAIN"), line) for lv, line in records if lv in shown]


def frame(name, children, hints=False, theme="zinc-dark", opened=OPENED, overlays=()):
    t.use(theme)
    s = Shell("Log", opened=opened, enabled=READER, hints=hints)
    return shell(name, s, content(children, width=WIDTH), overlays=overlays)


def header():
    return col("page", [text("Log", 20, t.FG, "SemiBold", letterSpacing=-0.2), wrapped(INTRO, 13)], gap=6,
               sizingH="fill")


def toolbar(level="INFO", records=13, dropped=0, copied=None, hints=False, focus=None):
    """The level shown, the oldest records dropped if any, and Copy all (Ctrl+Shift+C); the pane's header
    counts the lines."""
    choose = select(level, 130)
    if focus == "level":
        choose = focused(choose)
    copy = button("Copy all", "outline", True, "copy")
    if hints:
        copy = capped(copy, "⇧C", 98)
    parts = [row("level", [text("Level", 12, t.MUTED_FG), choose], gap=8)]
    if dropped:
        parts.append(text(f"the oldest {dropped:,} records dropped".replace(",", " "), 12, t.MUTED_FG))
    if copied:
        parts.append(row("copied", [icon("check", 14, t.GREEN), text(copied, 12, t.GREEN, "SemiBold")], gap=6))
    parts += [push(), copy if records else row("disabled", [copy], opacity=0.45)]
    return row("toolbar", parts, gap=16, sizingH="fill")


def records(shown, top, height, follow=True, widest=203, column=0, width=WIDTH):
    """The records' pane, the check's output pane titled Records."""
    rows = (height - 2 * OUTPUT_PAD) // LINE_H
    if follow:
        top = max(0, len(shown) - rows)
    return output(shown, top, len(shown), height, follow=follow, widest=widest, column=column, width=width,
                  title="Records", empty=("No record at this level",
                                          "Records show here as leia writes them. A more verbose level shows more."))


# --- The frames -------------------------------------------------------------------------------------------
def log(theme="zinc-dark", name="Log"):
    """At INFO, as the GUI started leia: the runtimes loaded, the jars added, the demo opened; following."""
    shown = lines(STARTED)
    return frame(name, [header(), toolbar(records=len(shown)), records(shown, 0, 500)], theme=theme)


def log_fine():
    """At FINE: each call and its answer, a record's result on a line of its own; following its end."""
    shown = lines(STARTED + FINE, "FINE")
    return frame("Log — FINE", [header(), toolbar("FINE", len(shown)), records(shown, 0, 500, widest=124)])


def log_scrolled():
    """Scrolled up and sideways: no longer following, so new records don't move the lines shown."""
    shown = lines(STARTED + FINE, "FINE")
    return frame("Log — scrolled", [header(), toolbar("FINE", len(shown)),
                                    records(shown, 6, 500, follow=False, widest=203, column=40)])


def log_copied():
    """Copy all: the records shown are on the clipboard, as leia.log has them, their class names whole."""
    shown = lines(STARTED + FINE, "FINE")
    return frame("Log — copied", [header(), toolbar("FINE", len(shown), copied="Copied 29 records, 4.1 KiB"),
                                  records(shown, 0, 500, widest=124)])


def log_level():
    """The level's choices open, SEVERE to FINEST, the one shown checked."""
    shown = lines(STARTED)
    menu = col("menu", [row(f"level/{lv}", [icon("check", 14, t.FG) if lv == "INFO" else
                                             row("pad", [], width=14, height=14, sizingH="fixed", sizingV="fixed"),
                                             text(lv, 13, t.FG, "SemiBold" if lv == "INFO" else "Regular")], gap=8,
                            sizingH="fill", padding=[5, 8, 5, 8], cornerRadius=t.RADIUS,
                            **({"fill": t.MUTED} if lv == "FINE" else {})) for lv in LEVELS],
               gap=2, width=130, sizingH="fixed", padding=6, cornerRadius=8, fill=t.CARD, stroke=t.BORDER,
               strokeWeight=1, strokeAlign="inside")
    menu["props"]["effects"] = [shadow(24, 8)]
    # Below the level's choice: the sidebar, the content's margin and the label before it.
    return frame("Log — level", [header(), toolbar(records=len(shown), focus="level"), records(shown, 0, 500)],
                 overlays=[floating(menu, 233 + 40 + 38, 190)])


def log_empty():
    """At SEVERE, nothing yet: the pane says what shows there."""
    return frame("Log — empty", [header(), toolbar("SEVERE", 0), records([], 0, 300, widest=0)], opened=None)


def log_dropped():
    """A long session at FINEST: the buffer let go of its oldest records, and says how many."""
    cycle = lines(FINE, "FINE")
    count = 10412
    top = count - (500 - 2 * OUTPUT_PAD) // LINE_H
    window = [cycle[i % len(cycle)] for i in range(top, count)]
    return frame("Log — dropped", [header(), toolbar("FINEST", 10000, dropped=2318),
                                   output(window, top, count, 500, widest=124, title="Records", placeholders=True)])


def log_hints():
    """Ctrl held: Copy all (⇧C); the level is reached with Tab."""
    shown = lines(STARTED)
    return frame("Log — hints", [header(), toolbar(records=len(shown), hints=True), records(shown, 0, 500)],
                 hints=True)


def log_compact():
    """Below the compact width: the pane narrower, its lines scrolled sideways."""
    t.use("zinc-dark")
    width = 600
    shown = lines(STARTED)
    head = col("page", [text("Log", 20, t.FG, "SemiBold", letterSpacing=-0.2), wrapped(INTRO, 13)], gap=6,
               sizingH="fill")
    bar = row("toolbar", [row("level", [text("Level", 12, t.MUTED_FG), select("INFO", 130)], gap=8), push(),
                          button("Copy all", "outline", True, "copy")], gap=16, sizingH="fill")
    body = content([head, bar, records(shown, 0, 420, width=width)], compact=True)
    s = Shell("Log", collapsed=True, opened=OPENED, enabled=READER)
    return shell("Log — compact", s, body, size=(COMPACT + 56 + 40, 760), compact=True)


FRAMES = [
    ("log", log),
    ("log-zinc-light", lambda: log("zinc-light", "Log, zinc light")),
    ("log-nord", lambda: log("nord", "Log, Nord")),
    ("log-hints", log_hints),
    ("log-fine", log_fine),
    ("log-scrolled", log_scrolled),
    ("log-copied", log_copied),
    ("log-level", log_level),
    ("log-dropped", log_dropped),
    ("log-empty", log_empty),
    ("log-compact", log_compact),
]
