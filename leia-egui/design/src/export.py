"""The export (XC-1 to XC-3), as the export window's session shows it (ADR 0140, ADR 0149).

- a field's terms to a file, each with its document frequency (XC-1), from Export… in the head of the terms
  pane (as the terms' frames have it, Ctrl+Shift+E) or a field's details on the overview; the delimiter and the format are the view's choices;
- a document to a file as JSON (XC-2), from the documents' title bar (Export…), optionally with the terms and
  points it was indexed with, rebuilt where the runtime can; or the same JSON to the clipboard (XC-3);
- the file line completes with Tab on the client's machine (SH-8), and starts as the view's file;
- a file that exists asks first: the same file again overwrites it; one in an index's folder is refused;
- the export is a job: the dialog shows it, and Hide leaves it running in the title bar's jobs indicator (SH-6),
  whose popover shows it with Cancel and leads back to the dialog; done, it stays there until seen.

The texts are the view's, as `leia --rpc` answered them on the demo index (the terms of body, document 0).
"""

import tokens as t
from documents import DOC_1_SUB, body_details, fields_pane
from documents import header as documents_header
from documents import split as documents_split
from overview import OPENED, READER
from shell import COMPACT, H, JOBS_POPOVER, W, Shell, content, jobs_at, modal, shell
from terms import FIRST_POSTINGS, THE, fields_list, panes, postings_pane, terms_pane
from terms import header as terms_header
from ui import (alert, button, capped, col, floating, focused, icon, input_field, job_row, kbd, popup, push, row,
                select, switch, text, wrapped)

DIALOG_W = 560
TERMS_FILE = "terms_body_20261205T174546Z.out"
TERMS_RUNNING = "Exporting body: 1 216 terms"
TERMS_DONE = "Exported 2161 terms to exports/body.txt"
DOC_FILE = "doc-0.json"
DOC_RUNNING = "Exporting doc 0: 1 838/3 723 terms and points"
DOC_DONE = "Exported document 0 to exports/doc-0.json"
COPIED = "Copied document 3 as JSON, 36.9 KiB"
EXISTS = "File exists: exports/body.txt"
REFUSED = ("Not writing into the index directory /data/indexes/demo: leia never changes an index "
           "(OUTPUT_NOT_WRITABLE -32016)")
REOPENED = "The index was reopened, which stopped the export."
CANDIDATES = [("exports/", True), ("exports-2025/", True), ("export.sh", False)]


# --- The pages under the dialog -----------------------------------------------------------------------------
def export_action(label, hints=False, enabled=True, width=None):
    """The title bar's Export…, Ctrl+Shift+E."""
    node = button(label, "outline", True, "file-down")
    if not enabled:
        return row("disabled", [node], opacity=0.45)
    return capped(node, "⇧E", width) if hints else node


def terms_page(name, hints=False, jobs=0, pressed=None, overlays=(), size=(W, H), compact=False):
    """The terms of body, its postings focused; Export… is in the head of the terms pane."""
    middle = terms_pane("body", "offsets · 2 161 terms in 499 documents", "the", THE, 0, False,
                        "22 terms from “the” on")
    details = postings_pane("the", "484 documents · 4 697 occurrences", FIRST_POSTINGS, 0, True,
                            "Document 1 · 100 of 484 loaded, more below")
    s = Shell("Terms", opened=OPENED, enabled=READER, back="Overview", hints=hints, jobs=jobs, pressed=pressed)
    body = content([terms_header(), panes(fields_list("body"), middle, details)], width=967)
    return shell(name, s, body, actions=[], overlays=overlays, size=size, compact=compact)


def documents_page(name, hints=False, overlays=()):
    """Document 0, body selected, with Export… in the title bar."""
    s = Shell("Documents", opened=OPENED, enabled=READER, hints=hints)
    body = content([documents_header(0, DOC_1_SUB.replace("segment _0, 1 of", "segment _0, 0 of")),
                    documents_split(fields_pane(focus=False), body_details())], width=967)
    return shell(name, s, body, actions=[export_action("Export…", hints, width=96)], overlays=overlays)


def over(page, node, top=150, width=DIALOG_W, size=(W, H)):
    """The dialog over a page, as egui's Modal draws it."""
    page["children"][1:1] = modal(node, size=size, width=width, top=top)
    return page


# --- The dialog ---------------------------------------------------------------------------------------------
def dialog(title, body, parts, actions, width=DIALOG_W):
    header = row("head", [col("title", [text(title, 16, t.FG, "SemiBold"), wrapped(body, 13)], gap=6,
                              sizingH="fill"), icon("x", 15)], gap=12, sizingH="fill", crossAlign="min")
    return col("dialog", [header] + list(parts) + [row("actions", list(actions), gap=8, sizingH="fill")], gap=20,
               width=width, sizingH="fixed", padding=24, cornerRadius=10, fill=t.CARD, stroke=t.BORDER,
               strokeWeight=1, strokeAlign="inside",
               effects=[{"type": "dropShadow", "color": t.SHADOW, "offset": [0, 16], "radius": 48}])


def file_field(value, focus=False, error=None, hints=False, candidates=None, label="File"):
    """The file's line, Tab completing it; an error about it below, while the line is the one sent."""
    trail = kbd("Tab") if focus else None
    line = input_field(value, lead="file-down", trail=trail, error=error is not None and not error[1])
    if focus:
        line = focused(line, t.CARD)
    parts = [text(label, 13, t.FG, "SemiBold"), line]
    if candidates:
        chips = [row(f"candidate/{name}", [icon("folder-open" if folder else "file-text", 13),
                                           text(name, 12, t.FG)], gap=6, padding=[4, 10, 4, 10],
                     cornerRadius=t.RADIUS, stroke=t.INPUT, strokeWeight=1, strokeAlign="inside")
                 for name, folder in candidates]
        parts.append(row("candidates", chips, gap=6))
    if error:
        message, question = error
        if question:
            parts.append(alert("Overwrite it?", message + ". Overwrite replaces it.", tone="neutral"))
        else:
            parts.append(row("error", [icon("alert-circle", 14, t.RED),
                                       text(message, 12, t.RED, sizingH="fill", textAutoResize="height",
                                            lineHeight=18)], gap=8, sizingH="fill", crossAlign="min"))
    elif not candidates:
        parts.append(text("A path on this machine; Tab completes it. Never in an index's folder.", 12,
                          t.MUTED_FG))
    return col("file", parts, gap=8, sizingH="fill")


def labelled(label, node):
    return row(f"labelled/{label}", [text(label, 13, t.MUTED_FG), node], gap=10)


def terms_options(delimiter="Tab", fmt="Luke", enabled=True):
    options = row("options", [labelled("Delimiter", select(delimiter, 120)), labelled("Format", select(fmt, 120)),
                              push()], gap=24, sizingH="fill")
    note = wrapped("Luke: the term and its document frequency. Full: the total term frequency too, and whether the "
                   "term is text or hex.", 12)
    node = col("options", [options, note], gap=8, sizingH="fill")
    return node if enabled else row("disabled", [node], opacity=0.45, sizingH="fill")


def actions_form(primary="Export", hints=False, copy=False, enabled=True):
    cancel = button("Cancel", "ghost", True)
    go = button(primary, "primary", True)
    if hints:
        go = capped(go, "⏎", 76 if primary == "Export" else 96)
    items = [push(), cancel]
    if copy:
        copy_node = button("Copy JSON", "outline", True, "copy")
        items.append(capped(copy_node, "⇧C", 108) if hints else copy_node)
    items.append(go if enabled else row("disabled", [go], opacity=0.45))
    return items


def terms_form(file=TERMS_FILE, error=None, focus=True, hints=False, candidates=None, delimiter="Tab", fmt="Luke"):
    primary = "Overwrite" if error and error[1] else "Export"
    return dialog("Export the terms of body", "Each term of the field on a line of its own, from the first on.",
                  [file_field(file, focus, error, hints, candidates), terms_options(delimiter, fmt)],
                  actions_form(primary, hints, enabled=bool(file)))


def document_form(rebuilds=True, on=True, hints=False, file=DOC_FILE):
    reason = ("Rebuilt from the postings and the points, which takes longer on a large index."
              if rebuilds else "The runtime of this index can't rebuild them.")
    toggle = row("toggle", [switch(on and rebuilds), col("text", [text("Indexed terms and points", 13, t.FG),
                                                                    wrapped(reason, 12)], gap=2, sizingH="fill")],
                 gap=12, sizingH="fill", crossAlign="min")
    if not rebuilds:
        toggle = row("disabled", [toggle], opacity=0.45, sizingH="fill")
    return dialog("Export document 0 as JSON",
                  "Every stored value whole and its term vectors, with the field's structure.",
                  [file_field(file, True, None, hints), toggle], actions_form("Export", hints, copy=True))


def running(label, detail, fraction, hide=True):
    actions = [push(), button("Hide", "ghost", True), button("Cancel", "outline", True)] if hide else \
        [push(), button("Cancel", "outline", True)]
    return [job_row(label, fraction, detail, width=DIALOG_W - 48, actions=[])], actions


def finished(title, body, line, tone="success"):
    color, glyph = (t.GREEN, "check") if tone == "success" else (t.RED, "circle-x")
    outcome = row("outcome", [icon(glyph, 16, color), text(line, 13, t.FG if tone == "success" else t.RED,
                                                         "SemiBold", sizingH="fill", textAutoResize="height",
                                                         lineHeight=18)], gap=10, sizingH="fill", crossAlign="min")
    return dialog(title, body, [outcome], [push(), button("Close", "primary", True)])


# --- The frames ---------------------------------------------------------------------------------------------
def export_terms(theme="zinc-dark", name="Export — terms"):
    """Export… on the terms of body: the file the view proposes, the delimiter and the format."""
    t.use(theme)
    return over(terms_page(name), terms_form())


def export_terms_completion():
    """Tab on a line that names a folder's start: its entries to choose from, a click taking one."""
    t.use("zinc-dark")
    return over(terms_page("Export — completion"), terms_form("expo", candidates=CANDIDATES))


def export_terms_overwrite():
    """The file exists: the question, and Overwrite sends the same file again."""
    t.use("zinc-dark")
    return over(terms_page("Export — overwrite"), terms_form("exports/body.txt", (EXISTS, True)))


def export_terms_refused():
    """A file in the index's folder: refused, below the line, while it is the one sent."""
    t.use("zinc-dark")
    return over(terms_page("Export — refused"), terms_form("/data/indexes/demo/body.txt", (REFUSED, False)))


def export_terms_running():
    """The export as a job: its progress; Hide leaves it running, Cancel stops it."""
    t.use("zinc-dark")
    parts, actions = running("Exporting the terms of body", TERMS_RUNNING, None)
    node = dialog("Export the terms of body", "To exports/body.txt, with tabs, as Luke writes them.", parts,
                  actions)
    return over(terms_page("Export — running"), node)


def export_hidden():
    """Hidden: the title bar's jobs indicator, its popover open, with the export, its Cancel, and Show."""
    t.use("zinc-dark")
    x, y = jobs_at(W)
    pop = jobs_popover([("Exporting the terms of body", None, "1 216 terms")])
    return terms_page("Export — hidden, in the jobs", jobs=1, pressed="Jobs", overlays=[floating(pop, x, y)])


def jobs_popover(jobs, done=False):
    """The indicator's popover, as jobs.rs draws it: a job leads to its dialog."""
    from shell import icon_button
    from ui import heading, progress, spacer
    items = []
    for label, fraction, detail in jobs:
        labels = row("labels", [text(label, 13, t.FG, "SemiBold", sizingH="fill"),
                                text(detail, 12, t.GREEN if done else t.MUTED_FG)], gap=12, sizingH="fill")
        where = row("where", [text("Show the export", 12, t.MUTED_FG), icon("chevron-right", 12, t.FAINT_FG)],
                    gap=2)
        bar = progress(JOBS_POPOVER - 24 - 28 - 12 - 12, 1.0 if done else fraction, t.GREEN if done else None)
        items.append(row("job", [col("text", [labels, bar, where], gap=6, sizingH="fill"), icon_button("x")],
                         gap=12, sizingH="fill", crossAlign="min", padding=[8, 6, 8, 6], cornerRadius=t.RADIUS))
    head = row("heading", [heading("Ended" if done else "Running"), spacer(),
                           text("1 job", 12, t.FAINT_FG)], sizingH="fill", padding=[0, 6, 4, 6])
    return popup("jobs", [head] + items, width=JOBS_POPOVER)


def export_hidden_done():
    """Done while hidden: it stays in the indicator, with what it wrote, until seen."""
    t.use("zinc-dark")
    x, y = jobs_at(W)
    pop = jobs_popover([("Exported the terms of body", 1.0, "2161 terms")], done=True)
    return terms_page("Export — done while hidden", jobs=1, pressed="Jobs", overlays=[floating(pop, x, y)])


def export_terms_done():
    """Done: what was written, and where."""
    t.use("zinc-dark")
    node = finished("Export the terms of body", "To exports/body.txt, with tabs, as Luke writes them.",
                    TERMS_DONE)
    return over(terms_page("Export — done"), node)


def export_failed():
    """Failed after it began: a reopen stopped it."""
    t.use("zinc-dark")
    node = finished("Export the terms of body", "To exports/body.txt, with tabs, as Luke writes them.", REOPENED,
                    "error")
    return over(terms_page("Export — failed"), node)


def export_document(theme="zinc-dark", name="Export — document"):
    """Export… on document 0: the file, the indexed terms and points, Copy JSON or Export."""
    t.use(theme)
    return over(documents_page(name), document_form())


def export_document_no_rebuild():
    """A runtime that can't rebuild the indexed terms: the switch off and disabled, with why."""
    t.use("zinc-dark")
    return over(documents_page("Export — document, no rebuild"), document_form(rebuilds=False))


def export_document_running():
    """The document's export: its terms and points rebuilt, then written."""
    t.use("zinc-dark")
    parts, actions = running("Exporting document 0", DOC_RUNNING, 1838 / 3723)
    node = dialog("Export document 0 as JSON", "To exports/doc-0.json, with its indexed terms and points.", parts,
                  actions)
    return over(documents_page("Export — document, running"), node)


def export_document_copied():
    """Copy JSON: on the clipboard, and how much."""
    t.use("zinc-dark")
    node = finished("Export document 3 as JSON", "To the clipboard, with its indexed terms and points.", COPIED)
    return over(documents_page("Export — document, copied"), node)


def export_hints():
    """Ctrl held: Export (Enter) and Copy JSON (Ctrl+Shift+C) in the dialog; the title bar's Export…."""
    t.use("zinc-dark")
    return over(documents_page("Export — hints", hints=True), document_form(hints=True))


def export_compact():
    """Below the compact width: the dialog fills the window's width, less its margins."""
    t.use("zinc-dark")
    w, h = COMPACT + 56 + 40, 800
    width = w - 32
    s = Shell("Terms", collapsed=True, opened=OPENED, enabled=READER, back="Overview")
    page = shell("Export — compact", s, content([terms_header()], compact=True), actions=[], size=(w, h),
                 compact=True)
    node = dialog("Export the terms of body", "Each term of the field on a line of its own, from the first on.",
                  [file_field(TERMS_FILE, True), terms_options()], actions_form(), width=width)
    return over(page, node, top=110, width=width, size=(w, h))


FRAMES = [
    ("export-terms", export_terms),
    ("export-terms-zinc-light", lambda: export_terms("zinc-light", "Export — terms, zinc light")),
    ("export-terms-nord", lambda: export_terms("nord", "Export — terms, Nord")),
    ("export-terms-completion", export_terms_completion),
    ("export-terms-overwrite", export_terms_overwrite),
    ("export-terms-refused", export_terms_refused),
    ("export-terms-running", export_terms_running),
    ("export-hidden", export_hidden),
    ("export-hidden-done", export_hidden_done),
    ("export-terms-done", export_terms_done),
    ("export-failed", export_failed),
    ("export-document", export_document),
    ("export-document-no-rebuild", export_document_no_rebuild),
    ("export-document-running", export_document_running),
    ("export-document-copied", export_document_copied),
    ("export-hints", export_hints),
    ("export-compact", export_compact),
]
