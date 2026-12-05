"""The convert window (XC-4), as its session shows it (ADR 0140, ADR 0147, ADR 0134).

- a copy of the open index, written by a newer runtime into a new, empty folder outside every index folder;
  the index itself is only read (hard rule 1's one exception);
- from the overview's title bar (Write a copy…, Ctrl+W); a dialog over it, which a running copy keeps up:
  closing it stops the copy, and nothing of it is left;
- the target runtime, the segments (kept or merged into one) and the norms (copied or computed anew, where
  the target allows a choice), each a choice of the view's; the folder line, as the view proposes it, with
  Tab completing it on the client's machine (SH-8);
- the plan first: what is written, the schema's changes, what isn't carried over, and the errors that stop it;
- the copy as a job with Stop; done, Open the copy opens it in place of the index.

The texts are the view's, as `leia --rpc` answered them on leia-lucene5's test index (Lucene 5.5) and the demo
index (Lucene 10); the paths shortened to /data/indexes.
"""

import tokens as t
from overview import OPENED, READER, details_body, fields_table, header, split, statistics, FIELDS, LIST_W, \
    DETAILS_W
from overview import actions as overview_actions
from patterns import caption
from shell import COMPACT, H, W, Shell, content, modal, shell
from ui import (alert, button, capped, col, focused, icon, input_field, job_row, kbd, push, row, rule, select, spinner,
                text, wrapped)

DIALOG_W = 720
L5 = "/data/indexes/lucene5"
L5_OPENED = ("lucene5", "Lucene 5.5.5, with a reader")
FOLDER = "/data/indexes/lucene5-lucene10"
TARGETS = ["Lucene 10.6.0 (lucene10)", "Lucene 9.12.3 (lucene9)", "Lucene 7.7.3 (lucene7)", "Lucene 5.5.5 (lucene5)"]
SUMMARY = "6 documents in 2 segments; 1 deleted one dropped"
WARNINGS = ["1 deleted documents are dropped, so the documents after them get new numbers",
            "Norms are computed anew from each field's length, as Lucene 10.6.0 does; index-time boosts in the old "
            "norms are lost",
            "Numeric fields of Lucene before 6 are trie-encoded terms, and stay terms, not points",
            "Per-field formats, such as those of completion fields, become Lucene 10.6.0's defaults"]
# A made-up index whose segments disagree, in FieldUnion's words: the test indexes have none.
CHANGES = ["title: positions dropped in _1 (only freqs in _0)", "body: norms dropped in _0 (omitted in _2)"]
ERRORS = ["price: doc values NUMERIC in _0 but SORTED_NUMERIC in _2"]
REFUSED = "The folder isn't empty: /data/indexes/copies (OUTPUT_NOT_WRITABLE -32016)"
RUNNING = "Copying segment 2 of 2: terms and postings, 1 204 items"
WRITTEN = "Wrote 6 documents in 1 segment with Lucene 10.6.0 to /data/indexes/lucene5-lucene10"
STOPPED = "Stopped: nothing of the copy is left."
FAILED = "Internal error: java.io.IOException: No space left on device"
NO_TARGET = "No runtime that writes is loaded and new enough for this index"
CANDIDATES = [("lucene5/", True), ("lucene5-lucene10/", True), ("lucene5-old/", True)]


# --- The page under the dialog ------------------------------------------------------------------------------
def write_action(hints=False, enabled=True):
    """The overview title bar's Write a copy…, Ctrl+W."""
    node = button("Write a copy…", "outline", True, "copy")
    if not enabled:
        return row("disabled", [node], opacity=0.45)
    return capped(node, "W", 124) if hints else node


def overview_page(name, hints=False, opened=L5_OPENED, size=(W, H)):
    """The overview, as it is under the dialog: the fields, body selected."""
    left = col("fields", [fields_table(FIELDS, "body", LIST_W, 470, False),
                          caption("19 fields")], gap=10, width=LIST_W, sizingH="fixed")
    body = content([header(), statistics(), split(left, details_body(DETAILS_W, 236), 500)], width=967)
    return shell(name, Shell("Overview", opened=opened, enabled=READER, hints=hints), body,
                 actions=overview_actions(hints=hints), size=size)


def over(page, node, top=80, width=DIALOG_W, size=(W, H)):
    page["children"][1:1] = modal(node, size=size, width=width, top=top)
    return page


# --- The dialog ---------------------------------------------------------------------------------------------
def dialog(parts, actions, width=DIALOG_W, index="lucene5"):
    head = row("head", [col("title", [text("Write a copy in a newer Lucene", 16, t.FG, "SemiBold"),
                                      wrapped(f"A copy of {index} into a new, empty folder, written by the runtime "
                                              "chosen. The index itself is only read.", 13)], gap=6,
                            sizingH="fill"), icon("x", 15)], gap=12, sizingH="fill", crossAlign="min")
    return col("dialog", [head] + list(parts) + [row("actions", list(actions), gap=8, sizingH="fill")], gap=20,
               width=width, sizingH="fixed", padding=24, cornerRadius=10, fill=t.CARD, stroke=t.BORDER,
               strokeWeight=1, strokeAlign="inside",
               effects=[{"type": "dropShadow", "color": t.SHADOW, "offset": [0, 16], "radius": 48}])


def form_row(label, control, note=None):
    lead = col("label", [text(label, 13, t.FG, "SemiBold")], width=96, sizingH="fixed", padding=[8, 0, 0, 0])
    right = [control]
    if note:
        right.append(note)
    return row(f"row/{label}", [lead, col("control", right, gap=8, sizingH="fill")], gap=16, sizingH="fill",
               crossAlign="min")


def disabled(node):
    return row("disabled", [node], opacity=0.45)


def options(target=TARGETS[0], segments="One for each, in order", norms="Computed anew", choosable=True,
            enabled=True):
    choices = row("choices", [select(target, 250), select(segments, 200),
                              select(norms, 160) if choosable else disabled(select(norms, 160))], gap=12)
    labels = row("labels", [text("Lucene", 12, t.MUTED_FG, width=250, sizingH="fixed"),
                            text("Segments", 12, t.MUTED_FG, width=200, sizingH="fixed"),
                            text("Norms", 12, t.MUTED_FG)], gap=12)
    node = col("options", [labels, choices], gap=6)
    return node if enabled else disabled(node)


def folder_field(value=FOLDER, focus=True, error=None, candidates=None, hints=False):
    trail = kbd("Tab") if focus else None
    line = input_field(value, lead="folder-open", trail=trail, error=error is not None)
    if focus:
        line = focused(line, t.CARD)
    parts = [text("Into", 12, t.MUTED_FG), line]
    if candidates:
        parts.append(row("candidates", [row(f"candidate/{name}", [icon("folder-open", 13), text(name, 12, t.FG)],
                                            gap=6, padding=[4, 10, 4, 10], cornerRadius=t.RADIUS, stroke=t.INPUT,
                                            strokeWeight=1, strokeAlign="inside") for name, _ in candidates],
                         gap=6))
    if error:
        parts.append(row("error", [icon("alert-circle", 14, t.RED),
                                   text(error, 12, t.RED, sizingH="fill", textAutoResize="height", lineHeight=18)],
                         gap=8, sizingH="fill", crossAlign="min"))
    else:
        parts.append(text("A new or empty folder, outside every index folder; Tab completes it.", 12, t.MUTED_FG))
    return col("folder", parts, gap=6, sizingH="fill")


def line(glyph, s, color, text_color=None):
    return row("line", [icon(glyph, 14, color),
                        text(s, 13, text_color or t.FG, sizingH="fill", textAutoResize="height", lineHeight=19)],
               gap=10, sizingH="fill", crossAlign="min")


def plan(summary=SUMMARY, changes=(), warnings=WARNINGS, errors=(), planning=False):
    """The plan: what is written, the schema's changes, what isn't carried over, the errors that stop it."""
    head = row("head", [text("Plan", 13, t.FG, "SemiBold"), push()], sizingH="fill")
    if planning:
        return col("plan", [head, row("planning", [spinner(14), text("Planning the copy…", 13, t.MUTED_FG)],
                                      gap=8)], gap=10, sizingH="fill")
    items = [line("file-text", summary, t.MUTED_FG)]
    items += [line("alert-triangle", c, t.AMBER) for c in changes]
    items += [line("info", w, t.MUTED_FG, t.MUTED_FG) for w in warnings]
    parts = [head, col("items", items, gap=8, sizingH="fill")]
    if errors:
        parts.append(alert("The copy can't be written", "; ".join(errors)))
    return col("plan", parts, gap=10, sizingH="fill", padding=[14, 16, 14, 16], cornerRadius=8, fill=t.BG,
               stroke=t.BORDER, strokeWeight=1, strokeAlign="inside")


def form_actions(startable=True, hints=False):
    go = button("Write copy", "primary", True)
    if hints and startable:
        go = capped(go, "⏎", 98)
    return [push(), button("Cancel", "ghost", True), go if startable else disabled(go)]


def form(target=TARGETS[0], norms="Computed anew", choosable=True, summary=SUMMARY, changes=(), warnings=WARNINGS,
         errors=(), folder=FOLDER, error=None, candidates=None, planning=False, hints=False, width=DIALOG_W,
         index="lucene5"):
    startable = not errors and not planning and error is None
    return dialog([options(target, norms=norms, choosable=choosable),
                   folder_field(folder, error=error, candidates=candidates, hints=hints),
                   plan(summary, changes, warnings, errors, planning)],
                  form_actions(startable, hints), width, index)


def outcome(glyph, color, s, extra=()):
    return col("outcome", [line(glyph, s, color, t.FG if color != t.RED else t.RED)] + list(extra), gap=10,
               sizingH="fill")


# --- The frames ---------------------------------------------------------------------------------------------
def convert(theme="zinc-dark", name="Convert"):
    """Write a copy… on a Lucene 5.5 index: four runtimes can write it; lucene10 first, norms computed anew."""
    t.use(theme)
    return over(overview_page(name), form())


def convert_loading():
    """Opened: the runtimes that can write a copy are being looked for."""
    t.use("zinc-dark")
    node = dialog([row("loading", [spinner(14), text("Looking for the runtimes that can write a copy…", 13,
                                                     t.MUTED_FG)], gap=8)],
                  [push(), button("Cancel", "ghost", True)])
    return over(overview_page("Convert — loading"), node)


def convert_planning():
    """Another runtime chosen: its plan on its way, Write copy disabled until it is in."""
    t.use("zinc-dark")
    return over(overview_page("Convert — planning"), form(TARGETS[2], "Copied", choosable=False, planning=True))


def convert_changes():
    """Segments that disagree: the schema's changes, and an error that stops the copy."""
    t.use("zinc-dark")
    node = form(changes=CHANGES, errors=ERRORS, summary="1 240 documents in 3 segments", warnings=WARNINGS[2:3])
    return over(overview_page("Convert — changes and errors"), node, top=60)


def convert_refused():
    """A folder that isn't empty: refused below the line, while it is the one sent."""
    t.use("zinc-dark")
    return over(overview_page("Convert — folder refused"), form(folder="/data/indexes/copies", error=REFUSED))


def convert_completion():
    """Tab on the folder's line: the entries to choose from."""
    t.use("zinc-dark")
    return over(overview_page("Convert — completion"), form(folder="/data/indexes/lucene5", candidates=CANDIDATES))


def running_dialog():
    job = job_row("Writing the copy with Lucene 10.6.0", 0.75, RUNNING, width=DIALOG_W - 48, actions=[])
    note = wrapped("Stop or closing this stops the copy, and nothing of it is left.", 12)
    return dialog([form_row_summary(), job, note], [push(), button("Stop", "outline", True)])


def form_row_summary():
    return row("summary", [text("Into", 12, t.MUTED_FG), text(FOLDER, 13, t.FG, sizingH="fill"),
                           text("one segment · norms computed anew", 12, t.MUTED_FG)], gap=10, sizingH="fill")


def convert_running():
    """The copy as a job: segment by segment, phase by phase; Stop (Esc) removes what it wrote."""
    t.use("zinc-dark")
    return over(overview_page("Convert — running"), running_dialog())


def convert_done():
    """Written: where, with what; Open the copy opens it in place of the index."""
    t.use("zinc-dark")
    warnings = [line("info", w, t.MUTED_FG, t.MUTED_FG) for w in WARNINGS]
    node = dialog([outcome("check", t.GREEN, WRITTEN, warnings)],
                  [push(), button("Close", "ghost", True), button("Open the copy", "primary", True, "folder-open")])
    return over(overview_page("Convert — done"), node)


def convert_stopped():
    """Stopped: nothing of the copy is left."""
    t.use("zinc-dark")
    node = dialog([outcome("info", t.MUTED_FG, STOPPED)], [push(), button("Close", "primary", True)])
    return over(overview_page("Convert — stopped"), node)


def convert_failed():
    """Failed: why; Back to the form, or Close."""
    t.use("zinc-dark")
    node = dialog([outcome("circle-x", t.RED, FAILED)],
                  [push(), button("Close", "ghost", True), button("Back", "outline", True)])
    return over(overview_page("Convert — failed"), node)


def convert_no_target():
    """No runtime that writes is loaded and new enough: install them."""
    t.use("zinc-dark")
    node = dialog([alert("No runtime can write a copy", NO_TARGET + ". Install the runtimes you need, then "
                         "open this window again.", [button("Runtimes", "outline", True, "package")])],
                  [push(), button("Close", "primary", True)])
    return over(overview_page("Convert — no runtime"), node)


def convert_demo():
    """The demo index (Lucene 10): one target, norms copied; the vectors' graphs built anew."""
    t.use("zinc-dark")
    warnings = ["13 deleted documents are dropped, so the documents after them get new numbers",
                "Per-field formats, such as those of completion fields, become Lucene 10.6.0's defaults",
                "embedding: the HNSW graph is built anew, with Lucene 10.6.0's default parameters and no "
                "quantization",
                "fingerprint: the HNSW graph is built anew, with Lucene 10.6.0's default parameters and no "
                "quantization"]
    node = form(norms="Copied", summary="487 documents in 3 segments; 13 deleted ones dropped", warnings=warnings,
                folder="/data/indexes/demo-lucene10", index="demo")
    return over(overview_page("Convert — demo", opened=OPENED), node)


def convert_hints():
    """Ctrl held: Write a copy… (W) in the title bar, Write copy (Enter) in the dialog."""
    t.use("zinc-dark")
    return over(overview_page("Convert — hints", hints=True), form(hints=True))


def convert_compact():
    """Below the compact width: the choices stacked, the dialog the window's width less its margins."""
    t.use("zinc-dark")
    w, h = COMPACT + 56 + 40, 1000
    width = w - 32
    s = Shell("Overview", collapsed=True, opened=L5_OPENED, enabled=READER)
    page = shell("Convert — compact", s, content([header()], compact=True), actions=[write_action()], size=(w, h),
                 compact=True)
    stacked = col("options", [col("l", [text("Lucene", 12, t.MUTED_FG), select(TARGETS[0], width - 48)], gap=6),
                              row("r", [col("s", [text("Segments", 12, t.MUTED_FG), select("One for each, in order",
                                                                                           260)], gap=6),
                                        col("n", [text("Norms", 12, t.MUTED_FG), select("Computed anew", 160)],
                                            gap=6)], gap=12)], gap=12)
    node = dialog([stacked, folder_field(), plan()], form_actions(), width)
    return over(page, node, top=60, width=width, size=(w, h))


FRAMES = [
    ("convert", convert),
    ("convert-zinc-light", lambda: convert("zinc-light", "Convert, zinc light")),
    ("convert-nord", lambda: convert("nord", "Convert, Nord")),
    ("convert-loading", convert_loading),
    ("convert-planning", convert_planning),
    ("convert-changes", convert_changes),
    ("convert-refused", convert_refused),
    ("convert-completion", convert_completion),
    ("convert-running", convert_running),
    ("convert-done", convert_done),
    ("convert-stopped", convert_stopped),
    ("convert-failed", convert_failed),
    ("convert-no-target", convert_no_target),
    ("convert-demo", convert_demo),
    ("convert-hints", convert_hints),
    ("convert-compact", convert_compact),
]
