"""The check (CH-1 to CH-3), as the check screen's session shows it (ADR 0140, ADR 0146).

- the indexes of the open path, each with the segments of its latest commit, marked to be checked or not;
  an index's mark says whether all, some or none of it is marked (CH-1); nothing marked checks everything;
- the level of the check and the threads it runs on, each a choice of the view's, disabled where the
  runtime's CheckIndex has none (CH-2, SH-2);
- the check as a job: its status, Cancel, its output as it comes, following its end until the user scrolls
  up; its outcome joined to the targets, ✓ or ✗ per index and segment, with the problems worded (CH-3);
- it needs no reader: an index opened without one is checked too.

The output is a window of lines around an anchor (ADR 0146 §6): the view carries the count, the widest
line and the lines near the top shown, and the screen asks for others as it scrolls.

The numbers are the demo index's and leia-core's test indexes', as `leia --rpc` answers them.
"""

import check_output
import tokens as t
from overview import OPENED, READER
from shell import COMPACT, Shell, content, shell
from ui import (alert, box, button, capped, col, floating, focused, icon, job_row, mono, push, row, scrollbar, select,
                skeleton, spinner, switch, table, table_header, table_row, text, tooltip, wrapped)

WIDTH = 967
NO_READER = {"Open", "Commits", "Check", "Analysis", "Runtimes", "Jars", "Log"}
NO_READER_OPENED = ("demo", "Lucene 10.6.0, without a reader")
TESTS_OPENED = ("test-indexes", "5 indexes, without a reader")
IDLE = ("Lucene's CheckIndex reports what is broken; it writes nothing, and works without a reader. "
        "Levels: 1 checksums, 2 integrity, 3 slow.")
IDLE_NO_LEVELS = ("Lucene's CheckIndex reports what is broken; it writes nothing, and works without a reader. "
                  "This Lucene has no levels.")
LINE_H = 18          # a line of the output: Hack at 12 px
CHAR_W = 7.23        # a character of Hack at 12 px
OUTPUT_PAD = 10

# An index: (name, segments file or error, segments as (name, docs, size)).
DEMO = ("demo", "segments_4", [("_0", 200, "526.1 KiB"), ("_1", 200, "328.3 KiB"), ("_2", 100, "175.1 KiB")])
LUCENE3 = ("lucene3", "segments_2", [("_0", 4, "1.1 KiB"), ("_1", 3, "1011 B")])
SPI = ("An SPI class of type org.apache.lucene.codecs.PostingsFormat with name 'LeiaTestPostings' does not exist.")
TESTS = [("custom-codec", None, [],
          "segments_1 can't be read: Missing codec: the index needs the codec 'LeiaTest', which isn't loaded"),
         ("custom-formats", "segments_1", [("_0", 3, "4.1 KiB")], None),
         ("demo", "segments_4", DEMO[2], None),
         ("lucene8", "segments_2", [("_0", 7, "6.0 KiB")], None),
         ("lucene9", "segments_3", [("_0", 5, "5.2 KiB"), ("_1", 2, "3.4 KiB")], None)]


# --- The parts --------------------------------------------------------------------------------------------
def frame(name, children, hints=False, opened=OPENED, enabled=READER, overlays=()):
    s = Shell("Check", opened=opened, enabled=enabled, hints=hints)
    return shell(name, s, content(children, width=WIDTH), actions=actions(hints), overlays=overlays)


def actions(hints=False, enabled=True):
    """The title bar's: list the indexes and their segments again (Ctrl+R)."""
    again = button("List again", "outline", True, "refresh-cw")
    if not enabled:
        return [row("disabled", [again], opacity=0.45)]
    return [capped(again, "R", 106) if hints else again]


def header(sub):
    return col("page", [text("Check", 20, t.FG, "SemiBold", letterSpacing=-0.2), wrapped(sub, 13)], gap=6,
               sizingH="fill")


def mixed():
    """An index's box while some of its segments are marked: a bar in the filled box."""
    bar = {"type": "rectangle", "name": "bar", "width": 8, "height": 2, "props": {"fill": t.PRIMARY_FG,
                                                                                  "cornerRadius": 1}}
    return row("checkbox/mixed", [bar], width=16, height=16, sizingH="fixed", sizingV="fixed", mainAlign="center",
               fill=t.PRIMARY, cornerRadius=4)


def mark_box(mark, enabled=True):
    """The box of a row: `all`, `some` or `none`; disabled while a check runs."""
    if mark == "some":
        node = mixed()
    elif mark == "all":
        check = {"type": "vector", "name": "check", "path": "M0 4 L3 7 L9 0", "width": 9, "height": 7,
                 "props": {"stroke": t.PRIMARY_FG, "strokeWeight": 1.75, "fills": []}}
        node = row("checkbox/on", [check], width=16, height=16, sizingH="fixed", sizingV="fixed", mainAlign="center",
                   fill=t.PRIMARY, cornerRadius=4)
    else:
        node = box("checkbox/off", width=16, height=16, cornerRadius=4, stroke=t.INPUT, strokeWeight=1,
                   strokeAlign="inside")
    return node if enabled else row("disabled", [node], opacity=0.45)


def outcome(ok):
    """✓ or ✗ once checked; nothing before."""
    if ok is None:
        return text("", 12)
    return icon("check", 14, t.GREEN) if ok else icon("x", 14, t.RED)


def labelled(label, node):
    return row(f"labelled/{label}", [text(label, 12, t.MUTED_FG), node], gap=8)


def toolbar(level="2 · integrity", threads="20", marked=False, running=False, levels=True, hints=False):
    """The level and the threads of the next check, Mark all, and the check of the marked or of all."""
    level_node = labelled("Level", select(level if levels else "–", 150))
    threads_node = labelled("Threads", select(threads if levels else "–", 80))
    mark_all = button("Mark all", "ghost", True)
    if hints and not running:
        mark_all = capped(mark_all, "A", 84)
    go = button("Check marked" if marked else "Check all", "primary", True, "shield-check")
    if hints and not running:
        go = capped(go, "⏎", 128 if marked else 104)
    parts = []
    for node, off in ((level_node, running or not levels), (threads_node, running or not levels),
                      (mark_all, running)):
        parts.append(row("disabled", [node], opacity=0.45) if off else node)
    parts += [push(), row("disabled", [go], opacity=0.45) if running else go]
    return row("toolbar", parts, gap=16, sizingH="fill")


def status(line, tone):
    """The outcome as the view words it: OK in green, BAD and a failed check in red."""
    glyph, color = {"ok": ("shield-check", t.GREEN), "bad": ("circle-x", t.RED), "plain": ("info", t.MUTED_FG)}[tone]
    return row("status", [icon(glyph, 15, color), text(line, 13, color if tone != "plain" else t.FG, "SemiBold")],
               gap=8)


COLUMNS = [("", 28, "min"), ("", 22, "min"), ("Index or segment", 220, "min"), ("Docs", 72, "max"),
           ("Size", 92, "max"), ("", 24, "min"), ("", WIDTH - 24 - 28 - 22 - 220 - 72 - 92 - 24, "min")]


def index_row(name, file, segments, mark, ok=None, error=None, state="normal", running=False):
    docs = sum(s[1] for s in segments)
    detail = (text(error, 12, t.RED, textAutoResize="truncate", maxLines=1) if error else
              text(f"{file} · {len(segments)} segment{'s' if len(segments) != 1 else ''}", 12, t.MUTED_FG))
    return table_row([mark_box(mark, not running), outcome(ok), text(name, 12, t.FG, "SemiBold"),
                      text(str(docs) if segments else "", 12, t.FG), text("", 12), text("", 12), detail],
                     COLUMNS, state, padding=7)


def segment_row(name, docs, size, marked, ok=None, error=None, state="normal", running=False):
    lead = row("indent", [text("", 12, width=18, sizingH="fixed"), text(name, 12, t.FG)], gap=0)
    detail = text(error or "", 12, t.RED, textAutoResize="truncate", maxLines=1)
    return table_row([mark_box("all" if marked else "none", not running), outcome(ok), lead, text(str(docs), 12, t.FG), text(size, 12, t.MUTED_FG), text("", 12), detail],
                     COLUMNS, state, padding=7)


def targets(rows, height=None, focus=True, width=WIDTH, scroll=None):
    node = table("targets", table_header(COLUMNS, 8), rows, width=width, height=height, scroll=scroll)
    return focused(node) if focus else node


def demo_rows(marks=("none", False, False, False), oks=None, cursor=None, focus=True, running=False):
    """The demo's index and its segments: `marks` the index's mark and each segment's; `oks` the outcomes."""
    oks = oks or (None, None, None, None)
    st = lambda i: ("selected" if focus else "unfocused") if i == cursor else "normal"  # noqa: E731
    rows = [index_row("demo", DEMO[1], DEMO[2], marks[0], oks[0], state=st(0), running=running)]
    for i, (name, docs, size) in enumerate(DEMO[2]):
        rows.append(segment_row(name, docs, size, marks[i + 1], oks[i + 1], state=st(i + 1), running=running))
    return rows


EMPTY = ("No check yet", "Its report shows here as it comes, and follows its end until you scroll up.")


def output(lines, top, count, height, follow=True, widest=218, column=0, placeholders=False, width=WIDTH,
           title="Output", empty=EMPTY):
    """The output pane: its header with the lines shown and Follow, and the lines from `top` in Hack."""
    shown = (height - 2 * OUTPUT_PAD) // LINE_H
    last = min(top + shown, count)
    where = f"lines {top + 1}–{last} of {count}" if count else "nothing yet"
    head = row("head", [text(title, 13, t.FG, "SemiBold"), text(where, 12, t.MUTED_FG), push(),
                        text("Follow", 12, t.MUTED_FG), switch(follow)], gap=8, sizingH="fill")
    body = []
    for i in range(top, last):
        if placeholders and not (0 <= i - top < len(lines)):
            body.append(row("line", [skeleton(120 + (i * 37) % 260)], height=LINE_H, sizingV="fixed"))
            continue
        tone, line = lines[i - top] if placeholders else lines[i]
        color = {"ERROR": t.RED, "WARNING": t.AMBER, "PLAIN": t.FG}[tone]
        # egui clips a line at the pane's edge; FigCraft would wrap it, so it is cut here.
        fits = int((width - 2 * 12 - 12) / CHAR_W)
        body.append(row("line", [mono(line[column:column + fits] or " ", 12, color)], height=LINE_H,
                        sizingV="fixed"))
    if not count:
        body = [col("empty", [text(empty[0], 13, t.FG, "SemiBold"),
                              wrapped(empty[1], 12, textAlign="center")], gap=4, width=360, sizingH="fixed",
                    crossAlign="center")]
    pane = col("lines", body, gap=0, width=width, sizingH="fixed", height=height, sizingV="fixed",
               padding=[OUTPUT_PAD, 12, OUTPUT_PAD, 12], cornerRadius=8, fill=t.CARD, stroke=t.BORDER, strokeWeight=1,
               strokeAlign="inside", clip=True, **({} if count else {"mainAlign": "center", "crossAlign": "center"}))
    if count > shown:
        bar_h = height - 8
        thumb = (top / max(count - shown, 1), shown / count)
        pane["children"].append(floating(scrollbar(bar_h, *thumb), width - 10, 4))
    if widest * CHAR_W > width - 36:
        hbar = {"type": "rectangle", "name": "hthumb", "width": round((width - 24) * (width - 36) / (widest * CHAR_W)),
                "height": 6, "props": {"fill": t.INPUT, "cornerRadius": 3}}
        pane["children"].append(floating(hbar, 12 + round(column * CHAR_W * (width - 36) / (widest * CHAR_W)), height - 10))
    return col("output", [head, pane], gap=8, sizingH="fill")


def problems(title, items):
    """A BAD check's status as the title, and what it found, beside the targets' ✗: each index's problems and its
    segments' errors."""
    lines = []
    for name, why in items:
        lines.append(row(f"problem/{name}", [text(name, 13, t.RED_SOFT, "SemiBold", width=120, sizingH="fixed"),
                                             wrapped(why, 13, t.RED_SOFT)], gap=8, sizingH="fill", crossAlign="min"))
    return row("alert", [icon("alert-circle", 16, t.RED),
                         col("text", [text(title, 13, t.RED, "SemiBold")] + lines, gap=6,
                             sizingH="fill")],
               gap=12, sizingH="fill", crossAlign="min", padding=[12, 14, 12, 14], cornerRadius=8, fill=t.RED_BG,
               stroke=t.RED_BORDER, strokeWeight=1, strokeAlign="inside")



# --- The frames -------------------------------------------------------------------------------------------
def check(theme="zinc-dark", name="Check"):
    """The demo before a check: its index and segments, nothing marked, so the check is of all."""
    t.use(theme)
    return frame(name, [header(IDLE), toolbar(), targets(demo_rows(cursor=0)),
                        output([], 0, 0, 260, widest=0)])


def check_marked():
    """Segment _1 marked: the index's box says some, and the check is of the marked."""
    t.use("zinc-dark")
    rows = demo_rows(("some", False, True, False), cursor=2)
    return frame("Check — marked", [header(IDLE), toolbar(marked=True), targets(rows),
                                    output([], 0, 0, 260, widest=0)])


def check_running():
    """A check of everything at level 3 while it runs: the marks and the settings wait, the output follows."""
    t.use("zinc-dark")
    count = 47
    job = job_row("Checking… 47 lines so far. Esc cancels.", None, "level 3 · 20 threads", width=WIDTH)
    rows = demo_rows(cursor=0, focus=False, running=True)
    shown = (230 - 2 * OUTPUT_PAD) // LINE_H
    return frame("Check — running", [header(IDLE), toolbar("3 · slow", running=True), job,
                                     targets(rows, focus=False),
                                     output(check_output.DEMO, count - shown, count, 230)])


def check_done():
    """The check done, all clean: ✓ per index and segment; the output scrolled up, no longer following."""
    t.use("zinc-dark")
    rows = demo_rows(oks=(True, True, True, True), cursor=0, focus=False)
    return frame("Check — done", [header(IDLE), toolbar("3 · slow"), status(
        "OK: no problems found in 1 index (took 0.3 s)", "ok"), targets(rows, focus=False),
                                  output(check_output.DEMO, 4, 73, 300, follow=False)])


def tests_rows(cursor=None, focus=True, oks=True, running=False):
    rows = []
    results = {"custom-codec": (False, {}), "custom-formats": (False, {"_0": SPI}),
               "demo": (True, {}), "lucene8": (True, {}), "lucene9": (True, {})}
    i = 0
    for name, file, segments, error in TESTS:
        ok, seg_errors = results[name] if oks else (None, {})
        st = ("selected" if focus else "unfocused") if i == cursor else "normal"
        rows.append(index_row(name, file, segments, "none", ok, error, st, running))
        i += 1
        for seg, docs, size in segments:
            st = ("selected" if focus else "unfocused") if i == cursor else "normal"
            rows.append(segment_row(seg, docs, size, False, None if ok is None else seg not in seg_errors,
                                    seg_errors.get(seg), st, running))
            i += 1
    return rows


def check_bad():
    """leia-core's test indexes, without a reader: one commit can't be read, one segment has a postings format
    no runtime knows. The check says BAD, the targets ✗ where it found something, the problems below."""
    t.use("zinc-dark")
    rows = tests_rows(cursor=2, focus=False)
    found = problems("BAD: problems in 2 of 5 indexes (took 0.1 s)", [("custom-codec", "A commit can't be read: see the output for why."),
                      ("custom-formats", "_0 (3 docs, 4.1 KiB): " + SPI)])
    return frame("Check — problems", [
        header("Lucene's CheckIndex reports what is broken; it writes nothing, and works without a reader."),
        toolbar("1 · checksums"), found, targets(rows[:6], 41 + 5 * 31 + 2, focus=False, scroll=(0.15, 0.4)),
        output(check_output.TESTS, 25, 146, 168, follow=False)], opened=TESTS_OPENED, enabled=NO_READER)


def check_no_reader():
    """The demo opened without a reader: only the commits and the check work, and the check is the same."""
    t.use("zinc-dark")
    return frame("Check — without a reader", [header(IDLE), toolbar("1 · checksums"),
                                              targets(demo_rows(cursor=0)),
                                              output([], 0, 0, 260, widest=0)],
                 opened=NO_READER_OPENED, enabled=NO_READER)


def check_old_lucene():
    """A Lucene 3 index: its CheckIndex has no levels and no threads, so both choices are disabled, and say
    why under the pointer (SH-2)."""
    t.use("zinc-dark")
    rows = [index_row("lucene3", LUCENE3[1], LUCENE3[2], "none", state="selected")]
    rows += [segment_row(name, docs, size, False) for name, docs, size in LUCENE3[2]]
    tip = row("tip", [box("pad", width=40, height=1, sizingH="fixed"),
                      tooltip("This Lucene's CheckIndex has no levels", None)], gap=0)
    return frame("Check — no levels", [header(IDLE_NO_LEVELS),
                                       col("bar", [toolbar(levels=False), tip], gap=4, sizingH="fill"),
                                       targets(rows), output([], 0, 0, 240, widest=0)],
                 opened=("lucene3", "Lucene 3.6.2, with a reader"))


def state_box(title, node, width, height):
    body = col("body", [node], sizingH="fill", height=height, sizingV="fixed", mainAlign="center")
    return col(f"state/{title}", [text(title, 12, t.MUTED_FG, "SemiBold"), body], gap=12, width=width,
               sizingH="fixed", padding=18, cornerRadius=8, fill=t.CARD, stroke=t.BORDER, strokeWeight=1,
               strokeAlign="inside")


def check_states():
    """The indexes on their way, a list that failed, a check that failed and one cancelled."""
    t.use("zinc-dark")
    w = (WIDTH - 24) / 2
    listing = row("listing", [spinner(14), text("Listing the segments…", 13, t.MUTED_FG)], gap=8)
    failed_list = alert("The segments can't be listed", "Cannot list the segments: no index is open "
                        "(INDEX_NOT_OPEN -32003)", [button("List again", "outline", True, "refresh-cw")])
    failed = status("The check failed: read past EOF: NIOFSIndexInput(path=\"_1.si\")", "bad")
    stopped = col("stopped", [status("Cancelled.", "plain"),
                              wrapped("What the check found until then stays in the output.", 12)], gap=6,
                  sizingH="fill")
    reopened = status("Stopped: the index was reopened.", "plain")
    grid = col("grid", [
        row("a", [state_box("On their way", listing, w, 130), state_box("The list failed", failed_list, w, 130)],
            gap=24, crossAlign="min"),
        row("b", [state_box("The check failed", failed, w, 70), state_box("Cancelled (Esc)", stopped, w, 70)],
            gap=24, crossAlign="min"),
        row("c", [state_box("Stopped by a reopen", reopened, w, 60)], gap=24, crossAlign="min")], gap=24)
    head = col("page", [text("Check", 20, t.FG, "SemiBold", letterSpacing=-0.2),
                        text("The indexes on their way, a list or a check failed, a check stopped", 13,
                             t.MUTED_FG)], gap=6, sizingH="fill")
    return frame("Check — states", [head, grid])


def check_hints():
    """Ctrl held: List again (R) and Mark all (A); Enter checks, Space marks, Esc cancels."""
    t.use("zinc-dark")
    rows = demo_rows(("some", False, True, False), cursor=2)
    return frame("Check — hints", [header(IDLE), toolbar(marked=True, hints=True), targets(rows),
                                   output([], 0, 0, 260, widest=0)], hints=True)


def check_compact():
    """Below the compact width: the detail column gone, the output narrower and scrolled sideways."""
    t.use("zinc-dark")
    width = 600
    cols = [("", 28, "min"), ("", 22, "min"), ("Index or segment", 160, "min"), ("Docs", 64, "max"),
            ("Size", width - 24 - 28 - 22 - 160 - 64, "max")]
    rows = [table_row([mark_box("some"), icon("check", 14, t.GREEN), text("demo", 12, t.FG, "SemiBold"),
                       text("500", 12, t.FG), text("", 12)], cols, "unfocused", padding=7)]
    for name, docs, size in DEMO[2]:
        rows.append(table_row([mark_box("all" if name == "_1" else "none"),
                               icon("check", 14, t.GREEN) if name == "_1" else text("", 12),
                               row("indent", [text("", 12, width=18, sizingH="fixed"), text(name, 12, t.FG)], gap=0),
                               text(str(docs), 12, t.FG), text(size, 12, t.MUTED_FG)], cols, padding=7))
    head = col("page", [text("Check", 20, t.FG, "SemiBold", letterSpacing=-0.2),
                        wrapped("Lucene's CheckIndex reports what is broken; it writes nothing, and works without a "
                                "reader.", 13)], gap=6, sizingH="fill")
    bar = col("bar", [row("settings", [labelled("Level", select("2 · integrity", 150)),
                                       labelled("Threads", select("20", 80))], gap=16),
                      row("go", [button("Mark all", "ghost", True), push(),
                                 button("Check marked", "primary", True, "shield-check")], sizingH="fill")], gap=12,
              sizingH="fill")
    body = content([head, bar, status("OK: no problems found in 1 index (took 0.2 s)", "ok"),
                    table("targets", table_header(cols, 8), rows, width=width),
                    output(check_output.DEMO[:30], 0, 30, 300, follow=False, column=0, width=width)],
                   compact=True)
    s = Shell("Check", collapsed=True, opened=OPENED, enabled=READER)
    return shell("Check — compact", s, body, actions=actions(), size=(COMPACT + 56 + 40, 1000), compact=True)


FRAMES = [
    ("check", check),
    ("check-zinc-light", lambda: check("zinc-light", "Check, zinc light")),
    ("check-nord", lambda: check("nord", "Check, Nord")),
    ("check-hints", check_hints),
    ("check-marked", check_marked),
    ("check-running", check_running),
    ("check-done", check_done),
    ("check-bad", check_bad),
    ("check-no-reader", check_no_reader),
    ("check-old-lucene", check_old_lucene),
    ("check-states", check_states),
    ("check-compact", check_compact),
]
