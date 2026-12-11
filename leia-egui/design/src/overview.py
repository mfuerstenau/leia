"""The overview (OV-1 to OV-4), as the overview's screen session shows it (ADR 0140).

- the index's statistics (OV-1): documents, segments, the Lucene that wrote and reads it, the terms;
- its fields with their flags and counts, sorted by a header (OV-2);
- the selected field in full, with its top terms once counted (OV-3), a job per field, the others
  queued;
- the stored fields scan (OV-4), a job, which fills the Stored column in;
- the hand-offs: a field to the terms, the analysis and the documents that store it, a top term to the
  search;
- where a field's schema differs across the segments (OV-5, ADR 0160): the count under Segments, a mark
  beside each field that differs, its findings in its details, and the index's own findings below the
  statistics.

The numbers are the demo index's (docs/demo-index.md), as leia counts them.
"""

import tokens as t
from patterns import caption, divider, num, page
from shell import COMPACT, Shell, content, shell
from ui import (alert, button, capped, card, col, empty_state, icon, job_row, push, row, rule, spinner, table,
                table_header, table_row, text, wrapped)

OPENED = ("demo", "Lucene 10.6.0, with a reader")
READER = {"Open", "Overview", "Terms", "Documents", "Search", "Commits", "Check", "Analysis", "Runtimes", "Jars", "Log"}
TOTAL_TERMS = 5502
MAX_DOC = 500

# number, name, postings, doc values, points or vector, unique terms (None: no postings), stored docs
FIELDS = [
    (0, "id", "docs", "—", "—", 500, 487),
    (1, "title", "positions", "—", "—", 100, 486),
    (2, "title_key", "docs", "—", "—", 491, None),
    (3, "body", "offsets", "—", "—", 2161, 486),
    (4, "keywords", "docs", "—", "—", 100, None),
    (5, "labels", "freqs", "—", "—", 100, None),
    (6, "tagged", "positions", "—", "—", 588, 486),
    (7, "category", "docs", "sorted", "—", 6, None),
    (8, "tags", "docs", "sorted set", "—", 7, 385),
    (9, "binary_key", "docs", "—", "—", 499, 486),
    (10, "price", "—", "numeric", "1d × 8 B", None, 486),
    (11, "quantity", "—", "numeric", "1d × 4 B", None, 486),
    (12, "rating", "—", "numeric", "1d × 4 B", None, 486),
    (13, "timestamp", "—", "sorted num.", "1d × 8 B", None, 486),
    (14, "published", "docs", "—", "—", 242, 486),
    (15, "updated", "docs", "—", "—", 488, 486),
    (20, "embedding", "—", "—", "8d f32 cos", None, None),
    (21, "fingerprint", "—", "—", "16d byte euc", None, None),
    (22, "_source", "—", "—", "—", None, 486),
]
BY_NAME = {f[1]: f for f in FIELDS}

# The top terms of body: (term, documents, occurrences).
BODY_TOP = [("the", 484, 4697), ("a", 416, 1411), ("and", 368, 1078), ("of", 361, 882), ("with", 349, 783),
            ("in", 309, 628), ("for", 297, 637), ("on", 284, 513), ("to", 271, 498), ("is", 262, 471),
            ("lamp", 118, 141), ("steel", 104, 122)]

W4 = (967 - 3 * 12) / 4   # a statistic of four in a row
LIST_W, DETAILS_W = 568, 350   # the split: 568 + 24 + 1 + 24 + 350 = 967, the content's width


# --- The statistics (OV-1) --------------------------------------------------------------------------
def stat(label, value, sub, width, sub_color=None):
    return col(f"stat/{label}", [text(label, 12, t.MUTED_FG, "SemiBold"), text(value, 20, t.FG, "SemiBold"),
                                 text(sub, 12, sub_color or t.MUTED_FG)], gap=4, width=width, sizingH="fixed",
               padding=[12, 14, 12, 14], cornerRadius=8, fill=t.CARD, stroke=t.BORDER, strokeWeight=1,
               strokeAlign="inside")


def statistics(terms=True, width=967, columns=4):
    w = (width - 12 * (columns - 1)) / columns
    cards = [stat("Documents", "487", "13 deleted · 500 in all", w),
             stat("Segments", "3", "segments_4 · generation 4", w),
             stat("Lucene", "10.6.0", "created by 10 · oldest segment 10.6.0", w),
             stat("Terms", num(TOTAL_TERMS) if terms else "?",
                  "in 15 fields with postings" if terms else "Count all to know", w)]
    rows = [row(f"stats/{i}", cards[i:i + columns], gap=12) for i in range(0, len(cards), columns)]
    return col("stats", rows, gap=12)


def header(compact=False):
    where = "demo" if compact else "~/Work/leia/leia-core/build/test-indexes/demo"
    sub = f"{where} · MMapDirectory · read by lucene10"
    return col("page", [row("title", [text("Overview", 20, t.FG, "SemiBold", letterSpacing=-0.2), push(),
                                      text("writer leia DemoIndexWriter · docs 500 · source demo product catalogue",
                                           12, t.FAINT_FG) if not compact else push()], sizingH="fill"),
                        text(sub, 13, t.MUTED_FG)], gap=6, sizingH="fill")


# --- The fields (OV-2) ------------------------------------------------------------------------------
def field_columns(width, compact=False):
    """# · Name · Postings · Doc values · Points, vector · Terms · % · Stored, `width` wide with the padding."""
    if compact:
        return [("#", 36, "min"), ("Name", width - 24 - 36 - 72 - 60 - 64, "min"), ("Postings", 72, "min"),
                ("Terms", 60, "max"), ("Stored", 64, "max")]
    return [("#", 36, "min"), ("Name", width - 24 - 36 - 72 - 88 - 92 - 58 - 50 - 54, "min"), ("Postings", 72, "min"),
            ("Doc values", 88, "min"), ("Points, vector", 92, "min"), ("Terms", 58, "max"), ("%", 50, "max"),
            ("Stored", 54, "max")]


SORTABLE = {"#", "Name", "Terms", "Stored"}


def sorted_header(columns, sort, descending):
    """The header: a sortable column's title takes the sort's arrow (ADR 0130), its title in the fore."""
    cells = []
    for title, w, a in columns:
        on = title == sort
        label = [text(title, 12, t.FG if on else t.MUTED_FG, "SemiBold")]
        if on:
            label.append(icon("arrow-down" if descending else "arrow-up", 12, t.FG))
        cells.append(row("cell", [row("title", label, gap=4)], width=w, sizingH="fixed", mainAlign=a))
    return row("head", cells, sizingH="fill", padding=[10, 12, 10, 12], gap=0)


def terms_cell(state, terms, scanned=None):
    if terms is None:
        return text("—", 13, t.FAINT_FG)
    if state == "done":
        return text(num(terms), 13, t.FG)
    if state == "running":
        return row("scan", [text(num(scanned), 12, t.MUTED_FG), spinner(12)], gap=6)
    if state == "queued":
        return text("queued", 12, t.MUTED_FG)
    return text("?", 13, t.FAINT_FG)


def stored_cell(stored, scan):
    if scan == "none":
        return text("?", 13, t.FAINT_FG)
    if scan == "running":
        return text("…", 13, t.FAINT_FG)
    return text(num(stored), 13, t.MUTED_FG) if stored is not None else text("—", 13, t.FAINT_FG)


def name_cell(name, differs=False):
    """A field's name, with the warning's mark if its schema differs across segments (OV-5)."""
    if not differs:
        return text(name, 13, t.FG)
    return row("name", [text(name, 13, t.FG), icon("alert-triangle", 12, t.AMBER)], gap=6)


def field_cells(f, compact, state, stored_scan, scanned=None, totals=True, differs=False):
    number, name, postings, dv, pv, terms, stored = f
    small = lambda s: text(s, 12, t.FAINT_FG if s == "—" else t.MUTED_FG)
    if terms is None:
        share = text("—", 13, t.FAINT_FG)
    elif totals and state == "done":
        share = text(f"{terms / TOTAL_TERMS * 100:.2f}", 12, t.MUTED_FG)
    else:
        share = text("?", 13, t.FAINT_FG)
    cells = [text(str(number), 12, t.FAINT_FG), name_cell(name, differs), small(postings)]
    if compact:
        return cells + [terms_cell(state, terms, scanned), stored_cell(stored, stored_scan)]
    return cells + [small(dv), small(pv), terms_cell(state, terms, scanned), share, stored_cell(stored, stored_scan)]


def fields_table(fields, selected, width, height, focus, sort="#", descending=False, states=None, stored_scan="done",
                 compact=False, totals=True, scanned=None, differ=()):
    columns = field_columns(width, compact)
    rows = []
    for f in fields:
        state = (states or {}).get(f[1], "done")
        on = f[1] == selected
        rows.append(table_row(field_cells(f, compact, state, stored_scan, (scanned or {}).get(f[1]), totals,
                                          f[1] in differ), columns,
                              ("selected" if focus else "unfocused") if on else "normal", padding=7))
    return table("fields", sorted_header(columns, sort, descending), rows, width=width, height=height,
                 scroll=(0.0, 0.5), focus=focus)


# --- The selected field (OV-3) ----------------------------------------------------------------------
def prop(label, value):
    return row(f"prop/{label}", [text(label, 12, t.MUTED_FG, width=92, sizingH="fixed"), text(value, 12, t.FG)],
               gap=8)


def field_head(name, kinds, props, hand_offs=True):
    lines = [row("name", [text(name, 16, t.FG, "SemiBold"), push()] + ([
        button("Terms", "outline", True, "list"), button("Analyze", "ghost", True, "flask"),
        button("Export…", "ghost", True, "file-down")] if hand_offs else []),
                 sizingH="fill", gap=6),
             text(kinds, 12, t.MUTED_FG)]
    grid = col("props", [prop(label, value) for label, value in props], gap=4)
    return col("head", lines + [grid], gap=10, sizingH="fill")


BODY_PROPS = [("Documents", "499 · 99.8 %"), ("Σ doc freq", "17 648"), ("Σ term freq", "31 872"),
              ("Stored in", "486 documents")]


def top_terms_table(width, height, selected=0, focus=True, rows_shown=None):
    columns = [("#", 32, "min"), ("Term", width - 24 - 32 - 64 - 64, "min"), ("Docs", 64, "max"),
               ("Freq", 64, "max")]
    rows = []
    for k, (term, docs, freq) in enumerate(BODY_TOP[:rows_shown]):
        state = ("selected" if focus else "unfocused") if k == selected else "normal"
        rows.append(table_row([text(str(k + 1), 12, t.FAINT_FG), text(term, 13, t.FG), text(num(docs), 13, t.MUTED_FG),
                               text(num(freq), 13, t.MUTED_FG)], columns, state, padding=6))
    return table("top-terms", table_header(columns, 9), rows, width=width, height=height, scroll=(0.0, 0.24),
                 focus=focus)


def top_terms(width, height, focus=True):
    term = BODY_TOP[0][0]
    head = row("top", [text("Top 50 of 2 161 terms", 13, t.FG, "SemiBold"), push(),
                       button(f"Search “{term}”", "outline", True, "search")], sizingH="fill")
    return col("top-terms", [head, top_terms_table(width, height, focus=focus)], gap=10, sizingH="fill")


def details_body(width, height, focus=True):
    return col("details", [field_head("body", "offsets · norms · term vectors with positions and offsets",
                                      BODY_PROPS),
                           rule(),
                           top_terms(width, height, focus),
                           row("stored", [button("Documents storing body", "ghost", True, "file-text")])],
               gap=14, width=width, sizingH="fixed")


def details_state(width, name, kinds, props, state):
    """The selected field before its top terms: not counted, counting, queued, failed or without postings."""
    head = field_head(name, kinds, props)
    if state == "count":
        place = empty_state("list", "Not counted yet",
                            f"Counting the terms of {name} reads its postings and keeps the 50 most frequent.",
                            [button("Count terms")], width=280)
    elif state == "running":
        place = empty_state("loader", "Counting", "1 204 terms so far. The fields queued behind it are counted "
                            "one at a time.", width=280)
    elif state == "queued":
        place = empty_state("list", "Queued", f"{name} is counted after title and body.", width=280)
    elif state == "failed":
        place = alert("Counting failed", "read past EOF in _2.tim", [button("Count again", "outline", True)])
    else:
        place = empty_state("ban", "No terms", f"{name} has no postings: it holds doc values and points only.",
                            width=280)
    body = col("place", [place], sizingH="fill", sizingV="fill", crossAlign="center", mainAlign="center",
               padding=[24, 0, 24, 0])
    return col("details", [head, rule(), body], gap=14, width=width, sizingH="fixed", sizingV="fill")


# --- The title bar's actions ------------------------------------------------------------------------
def top_n(n=50):
    return row("top-n", [text("Top", 12, t.MUTED_FG),
                         button("−", "outline", True), text(str(n), 13, t.FG, "SemiBold"), button("+", "outline", True)],
               gap=6)


def actions(busy=False, hints=False):
    count = button("Count all", "outline", True, "list")
    stored = button("Stored fields", "outline", True, "database")
    write = button("Write a copy…", "outline", True, "copy")
    if hints:
        count, stored, write = capped(count, "A", 104), capped(stored, "F", 124), capped(write, "W", 124)
    items = [count, stored, top_n(), write]
    if busy:
        items.append(button("Cancel", "ghost", True, "x"))
    return [row("actions", items, gap=8)]


# --- The frames ---------------------------------------------------------------------------------------
def split(left, right, height):
    return row("split", [left, divider(), right], gap=24, sizingH="fill", height=height, sizingV="fixed",
               crossAlign="min")


def overview(theme="zinc-dark", name="Overview", pressed=None, overlays=(), opened=OPENED, enabled=READER):
    """Every field counted and the stored fields scanned; sorted by terms, body selected, its top terms
    focused."""
    t.use(theme)
    fields = sorted(FIELDS, key=lambda f: -(f[5] or -1))
    left = col("fields", [fields_table(fields, "body", LIST_W, 470, False, "Terms", True),
                          caption("19 fields · 5 502 terms · 487 documents scanned for stored fields")],
               gap=10, width=LIST_W, sizingH="fixed")
    body = content([header(), statistics(), split(left, details_body(DETAILS_W, 236), 500)], width=967)
    return shell(name, Shell("Overview", opened=opened, enabled=enabled, pressed=pressed), body, actions=actions(),
                 overlays=overlays)


def overview_scanning():
    """Count all, then Stored fields: one field counted at a time, the others queued; both jobs run."""
    t.use("zinc-dark")
    states = {f[1]: "queued" for f in FIELDS}
    states.update({"id": "done", "title": "done", "title_key": "running"})
    running = card("running", [job_row("Counting the terms of title_key", None, "1 204 terms · 13 fields queued", 919),
                               rule(),
                               job_row("Scanning the stored fields", 0.4, "200 of 500 documents", 919)],
                   gap=14, padding=[14, 24, 14, 24])
    left = col("fields", [fields_table(FIELDS, "title_key", LIST_W, 360, True, states=states, stored_scan="running",
                                       totals=False, scanned={"title_key": 1204})],
               gap=10, width=LIST_W, sizingH="fixed")
    right = details_state(DETAILS_W, "title_key", "docs · norms",
                          [("Documents", "499 · 99.8 %"), ("Σ doc freq", "499"), ("Σ term freq", "499")], "running")
    body = content([header(), statistics(terms=False), running, split(left, right, 380)], width=967)
    s = Shell("Overview", opened=OPENED, enabled=READER, jobs=2)
    return shell("Overview — scanning", s, body, actions=actions(busy=True))


def indexes_strip():
    """Several index directories opened as one: each with its documents and its Lucene, the skipped
    one with why."""
    lines = []
    for path, docs, segs, lucene in (("shard-0/index", "243 120", 12, "10.6.0"),
                                     ("shard-1/index", "241 877", 11, "10.6.0")):
        lines.append(row("index", [icon("database", 13), text(path, 13, t.FG, width=220, sizingH="fixed"),
                                   text(f"{docs} documents", 12, t.MUTED_FG, width=140, sizingH="fixed"),
                                   text(f"{segs} segments", 12, t.MUTED_FG, width=100, sizingH="fixed"),
                                   text(f"Lucene {lucene}", 12, t.MUTED_FG)], gap=10))
    skipped = alert("shard-2/index was skipped",
                    "It was written by Lucene 8.11, which the other indexes' runtime doesn't read. Open it alone "
                    "to read it with lucene9.", tone="neutral")
    return col("indexes", [card("list", lines, gap=10, padding=[12, 16, 12, 16]), skipped], gap=12, sizingH="fill")


def overview_states():
    """Two index directories and one skipped; a field not counted yet is selected."""
    t.use("zinc-dark")
    stats = row("stats", [stat("Documents", "484 997", "1 203 deleted · 2 indexes", W4),
                          stat("Segments", "23", "in 2 commits", W4),
                          stat("Lucene", "10.6.0", "created by 10", W4),
                          stat("Terms", "?", "Count all to know", W4)], gap=12)
    head = col("page", [text("Overview", 20, t.FG, "SemiBold", letterSpacing=-0.2),
                        text("~/indexes/catalog · 2 of 3 indexes · MMapDirectory · read by lucene10", 13,
                             t.MUTED_FG)], gap=6, sizingH="fill")
    states = {f[1]: "none" for f in FIELDS}
    left = col("fields", [fields_table(FIELDS, "title", LIST_W, 300, True, states=states, stored_scan="none",
                                       totals=False)], gap=10, width=LIST_W, sizingH="fixed")
    right = details_state(DETAILS_W, "title", "positions · norms",
                          [("Documents", "484 990 · 99.9 %"), ("Σ doc freq", "1 830 211"),
                           ("Σ term freq", "1 948 402")], "count")
    body = content([head, stats, indexes_strip(), split(left, right, 320)], width=967)
    return shell("Overview — states", Shell("Overview", opened=("catalog", "Lucene 10.6.0, with a reader"),
                                            enabled=READER), body, actions=actions())


def overview_compact():
    """Below the compact width: the statistics two by two, fewer columns, the field below its list."""
    t.use("zinc-dark")
    width = 600
    fields = sorted(FIELDS, key=lambda f: -(f[5] or -1))
    table_node = fields_table(fields[:7], "body", width, 260, False, "Terms", True, compact=True)
    details = col("details", [field_head("body", "offsets · norms · term vectors", BODY_PROPS[:2]),
                              top_terms_table(width, 150, focus=True, rows_shown=3)], gap=12, sizingH="fill")
    body = content([header(compact=True), statistics(width=width, columns=2), table_node, divider(vertical=False),
                    details], compact=True)
    s = Shell("Overview", collapsed=True, opened=OPENED, enabled=READER)
    return shell("Overview — compact", s, body, actions=[row("actions", [button("Count all", "outline", True),
                                                                          button("Stored", "outline", True)], gap=6)],
                 size=(COMPACT + 56 + 40, 1000), compact=True)


# --- The schema across segments (OV-5) ---------------------------------------------------------------
# lucene6schema (leia-lucene7's test index): three segments of Lucene 6.6.6 that index body and title
# differently, as Lucene 9 and later refuse.
SCHEMA_OPENED = ("lucene6schema", "Lucene 7.7.3, with a reader")
SCHEMA_FIELDS = [
    (0, "id", "docs", "—", "—", 6, 6),
    (1, "title", "positions", "—", "—", 9, 6),
    (2, "body", "offsets", "—", "—", 15, None),
]
SCHEMA_TOP = [("the", 6, 12), ("brown", 6, 6), ("dog", 6, 6), ("fox", 6, 6), ("jumps", 6, 6), ("lazy", 6, 6)]
BODY_SCHEMA = ["freqs, positions and offsets in _0, only docs in _2", "freqs in _1, only docs in _2"]


def findings(lines, name="findings"):
    """The findings of the schema across segments: each with the warning's icon, its text wrapped beside it."""
    return col(name, [row(f"finding/{i}", [icon("alert-triangle", 13, t.AMBER), wrapped(line, 12, t.FG)], gap=8,
                          sizingH="fill", crossAlign="min") for i, line in enumerate(lines)], gap=6, sizingH="fill")


def schema_block(lines):
    """The selected field's findings, a block of its own in its details, before its top terms."""
    return col("schema", [row("title", [text("Schema across segments", 13, t.FG, "SemiBold")]), findings(lines)],
               gap=8, sizingH="fill")


def schema_callout(lines, title="The index's segments differ"):
    """The index's own findings below the statistics: what isn't one field's."""
    return col("schema-index", [text(title, 13, t.FG, "SemiBold"), findings(lines)], gap=8, sizingH="fill",
               padding=[12, 14, 12, 14], cornerRadius=8, fill=t.CARD, stroke=t.AMBER, strokeWeight=1,
               strokeAlign="inside")


def schema_statistics(documents, deleted, segments, segments_sub, lucene, lucene_sub, terms, terms_sub):
    return row("stats", [stat("Documents", documents, deleted, W4),
                         stat("Segments", segments, segments_sub, W4, t.AMBER),
                         stat("Lucene", lucene, lucene_sub, W4),
                         stat("Terms", terms, terms_sub, W4)], gap=12)


def schema_top_terms(width, height):
    columns = [("#", 32, "min"), ("Term", width - 24 - 32 - 64 - 64, "min"), ("Docs", 64, "max"),
               ("Freq", 64, "max")]
    rows = [table_row([text(str(k + 1), 12, t.FAINT_FG), text(term, 13, t.FG), text(num(docs), 13, t.MUTED_FG),
                       text(num(freq), 13, t.MUTED_FG)], columns, "selected" if k == 0 else "normal", padding=6)
            for k, (term, docs, freq) in enumerate(SCHEMA_TOP)]
    head = row("top", [text("Top 6 of 15 terms", 13, t.FG, "SemiBold"), push(),
                       button("Search “the”", "outline", True, "search")], sizingH="fill")
    return col("top-terms", [head, table("top-terms", table_header(columns, 9), rows, width=width, height=height)],
               gap=10, sizingH="fill")


def overview_schema():
    """lucene6schema: two of its three fields differ across the segments. The count under Segments, a mark
    beside body and title, and body's findings in its details before its top terms."""
    t.use("zinc-dark")
    head = col("page", [text("Overview", 20, t.FG, "SemiBold", letterSpacing=-0.2),
                        text("~/indexes/lucene6schema · MMapDirectory · read by lucene7", 13, t.MUTED_FG)],
               gap=6, sizingH="fill")
    stats = schema_statistics("6", "0 deleted · 6 in all", "3", "2 fields differ across segments", "6.6.6",
                              "created by 6 · oldest segment 6.6.6", "30", "in 3 fields with postings")
    left = col("fields", [fields_table(SCHEMA_FIELDS, "body", LIST_W, 160, False, differ={"title", "body"}),
                          caption("3 fields · 30 terms · 6 documents scanned for stored fields")],
               gap=10, width=LIST_W, sizingH="fixed")
    details = col("details", [field_head("body", "offsets · norms",
                                         [("Documents", "6 · 100.0 %"), ("Σ doc freq", "48"),
                                          ("Σ term freq", "—")]),
                              rule(),
                              schema_block(BODY_SCHEMA),
                              rule(),
                              schema_top_terms(DETAILS_W, 236)],
                  gap=14, width=DETAILS_W, sizingH="fixed")
    body = content([head, stats, split(left, details, 560)], width=967)
    return shell("Overview — schema across segments",
                 Shell("Overview", opened=SCHEMA_OPENED, enabled=READER), body, actions=actions())


def overview_schema_index():
    """Two index directories as one: the findings of the index's own, each segment named with its folder,
    in a callout below the statistics; title differs in a, and is selected."""
    t.use("zinc-dark")
    head = col("page", [text("Overview", 20, t.FG, "SemiBold", letterSpacing=-0.2),
                        text("~/indexes/shards · 2 indexes · MMapDirectory · read by lucene7", 13, t.MUTED_FG)],
               gap=6, sizingH="fill")
    stats = schema_statistics("13", "0 deleted · 2 indexes", "5", "1 field differs across segments", "6.6.6",
                              "created by 6", "?", "Count all to know")
    callout = schema_callout(["not sorted by the index sort: b/_1, b/_2",
                              "two parent fields in b: _parent, parent_id"])
    states = {f[1]: "none" for f in SCHEMA_FIELDS}
    left = col("fields", [fields_table(SCHEMA_FIELDS, "title", LIST_W, 160, True, states=states, stored_scan="none",
                                       totals=False, differ={"title"})], gap=10, width=LIST_W, sizingH="fixed")
    right = details_state(DETAILS_W, "title", "positions · norms",
                          [("Documents", "13 · 100.0 %"), ("Σ doc freq", "13"), ("Σ term freq", "52")], "count")
    right["children"].insert(2, schema_block(["norms in a/_0, a/_2, omitted in a/_1"]))
    right["children"].insert(3, rule())
    body = content([head, stats, callout, split(left, right, 360)], width=967)
    return shell("Overview — schema of several indexes",
                 Shell("Overview", opened=("shards", "Lucene 7.7.3, with a reader"), enabled=READER), body,
                 actions=actions())


FRAMES = [
    ("overview", overview),
    ("overview-zinc-light", lambda: overview("zinc-light", "Overview, zinc light")),
    ("overview-nord", lambda: overview("nord", "Overview, Nord")),
    ("overview-scanning", overview_scanning),
    ("overview-states", overview_states),
    ("overview-compact", overview_compact),
    ("overview-schema", overview_schema),
    ("overview-schema-index", overview_schema_index),
]
