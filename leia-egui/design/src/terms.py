"""Terms and the index structures (TE-1 to TE-7), as the terms screen's session shows them (ADR 0140, ADR 0141).

- the fields that have postings, points or a vector graph, a row each, in the session's order;
- a field's terms in term order, from a typed term on (TE-1, TE-2), and the selected term's postings,
  deleted ones included (TE-3), marked or narrowed by the documents screen's filter (TE-4);
- a point field's BKD tree: each segment's root cell, the cells below, a leaf's points (TE-6);
- a vector field's HNSW graphs: each segment's entry and levels, a node's neighbours per level with
  their scores, and the walk from node to node (TE-7);
- the jumps out, drawn here and wired with their screens: a posting, point or node to its document,
  where the documents screen shows a term's positions (TE-5); a term to the search; the export.

The numbers are the demo index's (docs/demo-index.md), as `leia --rpc` answers them.
"""

import tokens as t
from overview import OPENED, READER
from patterns import caption, divider, num
from shell import COMPACT, Shell, content, shell
from ui import (alert, badge, button, col, empty_state, icon, input_field, placeholder_row, push, row, rule, select,
                spinner, switch, table, table_header, table_row, text, wrapped)

# The session's rows: (name, kind, what the field holds), in field-number order.
FIELDS = [
    ("id", "TERMS", "docs"), ("title", "TERMS", "positions"), ("title_key", "TERMS", "docs"),
    ("body", "TERMS", "offsets"), ("keywords", "TERMS", "docs"), ("labels", "TERMS", "freqs"),
    ("tagged", "TERMS", "positions"), ("category", "TERMS", "docs"), ("tags", "TERMS", "docs"),
    ("binary_key", "TERMS", "docs"), ("price", "POINTS", "1d × 8 B"), ("quantity", "POINTS", "1d × 4 B"),
    ("rating", "POINTS", "1d × 4 B"), ("timestamp", "POINTS", "1d × 8 B"), ("published", "TERMS", "docs"),
    ("updated", "TERMS", "docs"), ("location", "POINTS", "2d × 4 B"), ("embedding", "GRAPH", "8d f32"),
    ("fingerprint", "GRAPH", "16d byte"), ("note", "TERMS", "positions"), ("odd_text", "TERMS", "positions"),
    ("deleted_only", "TERMS", "positions"),
]
KIND_ICON = {"TERMS": "list", "POINTS": "list-tree", "GRAPH": "waypoints"}

# body's terms from "the" on: (term, documents, occurrences); the list ends there (22 terms).
THE = [("the", 484, 4697), ("to", 276, 552), ("travel", 103, 138), ("ultra", 105, 137), ("version", 96, 136),
       ("vintage", 143, 190), ("volt", 85, 121), ("wallet", 177, 285), ("waterproof", 146, 218),
       ("watt", 106, 150), ("white", 190, 294), ("winter", 96, 119), ("wireless", 133, 189),
       ("with", 349, 783), ("wood", 98, 131), ("wool", 91, 117), ("year", 88, 104)]
# The postings of "the" around document 37, which is deleted: (document, freq, deleted).
THE_POSTINGS = [(30, 6), (31, 12), (32, 11), (33, 3), (34, 15), (35, 13), (36, 3), (37, 11), (38, 10), (39, 2),
                (40, 15), (41, 7), (42, 800), (43, 15), (44, 13), (45, 4)]
FIRST_POSTINGS = [(1, 15), (2, 6), (3, 1), (4, 10), (5, 7), (6, 17), (7, 13), (8, 12), (9, 4), (10, 9), (11, 3),
                  (12, 14), (13, 8), (14, 5), (15, 11), (16, 2)]
# body's terms from "sku1" on, a term in one document each.
SKU = [("sku10", 23), ("sku1000", 112), ("sku1002", 307), ("sku1005", 61), ("sku1007", 455), ("sku101", 19),
       ("sku1010", 248), ("sku1021", 380), ("sku1027", 96), ("sku1028", 171), ("sku1031", 290), ("sku1036", 8),
       ("sku1039", 444), ("sku104", 133), ("sku1042", 205), ("sku1047", 66)]

# price's BKD tree, segment _0 opened down to its first leaf: (segment, path, min, max, points, state).
PRICE_TREE = [
    ("_0", (), 1.07, 499.23, 199, "open"), (None, (0,), 1.07, 332.15, 128, "open"),
    (None, (0, 0), 1.07, 159.15, 64, "open"), (None, (0, 0, 0), 1.07, 79.29, 32, "open"),
    (None, (0, 0, 0, 0), 1.07, 45.10, 16, "leaf"), (None, (0, 0, 0, 1), 45.10, 79.29, 16, "leaf"),
    (None, (0, 0, 1), 79.29, 159.15, 32, "closed"), (None, (0, 1), 159.15, 332.15, 64, "closed"),
    (None, (1,), 332.15, 499.23, 71, "closed"), ("_1", (), 0.15, 499.13, 200, "closed"),
    ("_2", (), 16.86, 477.21, 100, "closed"),
]
# Its first leaf's points: (document, price); 37 is deleted.
LEAF = [(3, 20.51), (29, 32.78), (36, 5.28), (37, 6.52), (44, 37.54), (45, 28.45), (49, 3.85), (57, 1.07),
        (75, 1.42), (135, 23.25), (154, 3.13), (155, 20.68), (166, 6.15), (178, 31.82), (192, 2.75), (196, 19.21)]

# embedding's graph of segment _0, its level 1 expanded: the 14 nodes as (ordinal, document, top level).
LEVEL_1 = [(4, 5, 1), (54, 55, 1), (59, 60, 1), (63, 64, 1), (80, 81, 1), (95, 96, 1), (105, 106, 1), (123, 124, 1),
           (126, 127, 1), (128, 129, 1), (145, 146, 1), (160, 161, 1), (168, 169, 1), (171, 172, 2)]
# The walk 4 → 6: node 6 (document 7) and its neighbours on level 0, 36 (document 37) deleted.
NODE_6 = [(1, 2, 0, 0.8044), (4, 5, 1, 0.9362), (9, 10, 0, 0.7328), (15, 16, 0, 0.8115), (23, 24, 0, 0.9010),
          (27, 28, 0, 0.8636), (34, 35, 0, 0.9294), (36, 37, 0, 0.9431), (42, 43, 0, 0.9495), (45, 46, 0, 0.8941),
          (46, 47, 0, 0.9595), (113, 114, 0, 0.9455), (192, 193, 0, 0.8930)]

PANES_H = 588
FIELDS_W, MIDDLE_W, DETAILS_W = 188, 344, 366   # 188 + 20 + 344 + 49 + 366 = 967, the content's width


def state(on, focus):
    return ("selected" if focus else "unfocused") if on else "normal"


def deleted_badge():
    return badge("deleted", "warning")


# --- The fields ---------------------------------------------------------------------------------------
def fields_list(selected, focus=False, height=PANES_H, rows=None):
    columns = [("Field", FIELDS_W - 24 - 66, "min"), ("", 66, "max")]
    items = []
    for name, kind, holds in (rows or FIELDS):
        lead = row("name", [icon(KIND_ICON[kind], 13, t.FAINT_FG), text(name, 13, t.FG)], gap=8)
        items.append(table_row([lead, text(holds, 12, t.MUTED_FG)], columns, state(name == selected, focus),
                               padding=6))
    return table("fields", table_header(columns, 9), items, width=FIELDS_W, height=height,
                 scroll=(0.1, 0.8) if len(rows or FIELDS) > 18 else None, focus=focus)


# --- Terms and postings (TE-1 to TE-4) ------------------------------------------------------------------
def pane_head(title, sub, actions=()):
    return row("head", [col("title", [text(title, 16, t.FG, "SemiBold"), text(sub, 12, t.MUTED_FG)], gap=2),
                        push()] + list(actions), sizingH="fill", crossAlign="min")


def term_columns(width):
    return [("Term", width - 24 - 64 - 64, "min"), ("Docs", 64, "max"), ("Freq", 64, "max")]


def terms_pane(field, holds, seek, terms, selected, focus, note, height=PANES_H, width=MIDDLE_W):
    columns = term_columns(width)
    items = [table_row([text(term, 13, t.FG), text(num(docs), 13, t.MUTED_FG), text(num(freq), 13, t.MUTED_FG)],
                       columns, state(k == selected, focus), padding=6) for k, (term, docs, freq) in enumerate(terms)]
    export = button("Export…", "ghost", True, "file-down")
    seek_line = input_field(seek or "Seek a term…", placeholder=not seek, lead="search")
    head_h = 40 + 10 + 36 + 10
    terms_table = table("terms", table_header(columns, 9), items, width=width, height=height - head_h - 28,
                        scroll=(0.0, 0.7), focus=focus)
    return col("terms", [pane_head(field, holds, [export]), seek_line, terms_table, caption(note)], gap=10,
               width=width, sizingH="fixed")


def posting_columns(width, filtered=False):
    extra = [("", 30, "min")] if filtered else []
    return extra + [("Document", width - 24 - 30 * len(extra) - 60 - 84, "min"), ("Freq", 60, "max"),
                    ("", 84, "max")]


def postings_pane(term, sub, postings, selected, focus, note, filtered=None, only=False, deleted=(),
                  height=PANES_H, width=DETAILS_W):
    """`filtered`: the documents the filter matches, marked, or alone with `only`."""
    columns = posting_columns(width, filtered is not None)
    items = []
    for k, (doc, freq) in enumerate(postings):
        dead = doc in deleted
        cells = [text(num(doc), 13, t.FAINT_FG if dead else t.FG), text(num(freq), 13, t.MUTED_FG),
                 deleted_badge() if dead else text("", 13)]
        if filtered is not None:
            mark = icon("check", 13, t.GREEN) if doc in filtered else text("", 13)
            cells = [mark] + cells
        items.append(table_row(cells, columns, state(k == selected, focus), padding=6))
    search = button(f"Search “{term}”", "outline", True, "search")
    parts = [pane_head(term, sub, [search])]
    used = 40 + 10
    if filtered is not None:
        chip = row("filter", [icon("list-filter", 13, t.FG), text("The documents' filter", 12, t.FG, "SemiBold"),
                              text("· title:lamp", 12, t.MUTED_FG)], gap=6, padding=[4, 10, 4, 8],
                   cornerRadius=t.RADIUS, fill=t.MUTED)
        parts.append(row("filtering", [chip, push(), text("Only these", 12, t.MUTED_FG), switch(only)], gap=8,
                         sizingH="fill"))
        used += 26 + 10
    doc = postings[selected][0]
    footer = row("open", [button(f"Open document {doc}", "outline", True, "file-text"),
                          text(f"with the positions of “{term}”", 12, t.MUTED_FG)], gap=10)
    used += 32 + 10 + 18 + 10
    parts += [table("postings", table_header(columns, 9), items, width=width, height=height - used,
                    scroll=(0.0, 0.05), focus=focus), footer, caption(note)]
    return col("postings", parts, gap=10, width=width, sizingH="fixed")


# --- The BKD tree (TE-6) ----------------------------------------------------------------------------------
def tree_label(depth, glyph, label, color=None, strong=False):
    lead = [box_gap(depth * 16)] if depth else []
    return row("tree", lead + [icon(glyph, 13, t.MUTED_FG), text(label, 13, color or t.FG,
                                                                    "SemiBold" if strong else "Regular")], gap=6)


def box_gap(width):
    return row("indent", [], width=width, height=1, sizingH="fixed", sizingV="fixed")


GLYPH = {"open": "chevron-down", "closed": "chevron-right", "leaf": "circle-dot"}


def point_tree_pane(selected, focus, width=MIDDLE_W, height=PANES_H):
    columns = [("Cell", width - 24 - 60, "min"), ("Points", 60, "max")]
    items = []
    for k, (segment, path, low, high, size, how) in enumerate(PRICE_TREE):
        label = f"{segment}  {low:.2f} … {high:.2f}" if segment else f"{low:.2f} … {high:.2f}"
        cell = tree_label(len(path), GLYPH[how], label, strong=bool(segment))
        items.append(table_row([cell, text(num(size), 13, t.MUTED_FG)], columns, state(k == selected, focus),
                               padding=6))
    fmt = row("format", [text("Shown as", 12, t.MUTED_FG), select("Double", 104)], gap=8)
    head = pane_head("price", "1d × 8 B · 499 points in 499 documents · 3 segments", [])
    tree = table("tree", table_header(columns, 9), items, width=width, height=height - 40 - 10 - 36 - 10 - 28)
    return col("tree", [head, row("tools", [fmt, push(), text("0.15 … 499.23", 12, t.MUTED_FG)], sizingH="fill"),
                        tree, caption("Enter opens a cell, or a leaf's points")],
               gap=10, width=width, sizingH="fixed")


def leaf_pane(selected, focus, width=DETAILS_W, height=PANES_H):
    columns = [("Document", width - 24 - 110 - 84, "min"), ("price", 110, "max"), ("", 84, "max")]
    items = []
    for k, (doc, price) in enumerate(LEAF):
        dead = doc == 37
        items.append(table_row([text(num(doc), 13, t.FAINT_FG if dead else t.FG), text(f"{price:.2f}", 13, t.MUTED_FG),
                                deleted_badge() if dead else text("", 13)], columns, state(k == selected, focus),
                               padding=6))
    head = pane_head("Leaf of _0", "1.07 … 45.10 · 16 points · cell 0 › 0 › 0 › 0", [])
    footer = row("open", [button(f"Open document {LEAF[selected][0]}", "outline", True, "file-text")], gap=10)
    used = 40 + 10 + 32 + 10 + 18 + 10
    return col("leaf", [head, table("points", table_header(columns, 9), items, width=width, height=height - used,
                                    focus=focus), footer, caption("16 of 16 points")], gap=10, width=width,
               sizingH="fixed")


# --- The HNSW graphs (TE-7) -------------------------------------------------------------------------------
def graph_pane(selected, focus, width=MIDDLE_W, height=PANES_H):
    columns = [("Graph", width - 24 - 64, "min"), ("", 64, "max")]
    lines = [(tree_label(0, "chevron-down", "_0", strong=True), "199 vectors"),
             (tree_label(1, "circle-dot", "entry 171 → doc 172", t.MUTED_FG), "top L2"),
             (tree_label(1, "chevron-right", "Level 2"), "1 node"),
             (tree_label(1, "chevron-down", "Level 1"), "14 nodes")]
    for ordinal, doc, top in LEVEL_1:
        lines.append((tree_label(2, "circle-dot", f"{ordinal} → doc {doc}"), f"top L{top}"))
    lines += [(tree_label(1, "chevron-right", "Level 0"), "199 nodes"),
              (tree_label(0, "chevron-right", "_1", strong=True), "200 vectors"),
              (tree_label(0, "chevron-right", "_2", strong=True), "100 vectors")]
    items = [table_row([label, text(right, 12, t.MUTED_FG)], columns, state(k == selected, focus), padding=6)
             for k, (label, right) in enumerate(lines)]
    head = pane_head("embedding", "8 dimensions · float32 · cosine · M 16", [])
    tree = table("graph", table_header(columns, 9), items, width=width, height=height - 40 - 10 - 28,
                 scroll=(0.0, 0.8))
    return col("graph", [head, tree, caption("Enter expands a segment or level, or shows a node")], gap=10,
               width=width, sizingH="fixed")


def node_pane(selected, focus, width=DETAILS_W, height=PANES_H):
    # The neighbours of every level, top level first, in one list, as the session counts them.
    columns = [("Lvl", 36, "min"), ("Ord", 48, "min"), ("Document", width - 24 - 36 - 48 - 40 - 64 - 76, "min"),
               ("Top", 40, "max"), ("Score", 64, "max"), ("", 76, "max")]
    items = []
    for k, (ordinal, doc, top, score) in enumerate(NODE_6):
        dead = doc == 37
        items.append(table_row([text("L0", 12, t.MUTED_FG), text(str(ordinal), 13, t.FAINT_FG if dead else t.FG),
                                text(num(doc), 13, t.FAINT_FG if dead else t.FG), text(f"L{top}", 12, t.MUTED_FG),
                                text(f"{score:.4f}", 13, t.MUTED_FG), deleted_badge() if dead else text("", 13)],
                               columns, state(k == selected, focus), padding=6))
    walk = row("walk", [button("Back", "ghost", True, "arrow-left"), text("Walk", 12, t.MUTED_FG),
                        text("4", 13, t.MUTED_FG), icon("chevron-right", 12, t.FAINT_FG),
                        text("6", 13, t.FG, "SemiBold")], gap=6)
    head = pane_head("Node 6 · document 7", "segment _0 · on level 0 only · cosine scores", [])
    open_doc = row("open", [button(f"Open document {NODE_6[selected][1]}", "outline", True, "file-text")], gap=10)
    used = 40 + 10 + 32 + 10 + 32 + 10 + 18 + 10
    return col("node", [head, walk, table("neighbours", table_header(columns, 9), items, width=width,
                                          height=height - used, focus=focus), open_doc,
                        caption("Enter walks on to the selected neighbour")],
               gap=10, width=width, sizingH="fixed")


# --- The screen -------------------------------------------------------------------------------------------
def header(sub="demo · 22 fields with postings, points or vectors"):
    return col("page", [text("Terms", 20, t.FG, "SemiBold", letterSpacing=-0.2), text(sub, 13, t.MUTED_FG)], gap=6,
               sizingH="fill")


def panes(fields, middle, details):
    split = row("split", [middle, divider(), details], gap=24, crossAlign="min", sizingV="fill")
    return row("panes", [fields, split], gap=20, sizingH="fill", crossAlign="min", height=PANES_H, sizingV="fixed")


def frame(name, body_children, back="Overview", theme_name=None):
    return shell(name, Shell("Terms", opened=OPENED, enabled=READER, back=back), content(body_children, width=967),
                 actions=[])


def terms(theme="zinc-dark", name="Terms"):
    """body handed over from the overview's top term "the": its terms from there on, the postings focused."""
    t.use(theme)
    middle = terms_pane("body", "offsets · 2 161 terms in 499 documents", "the", THE, 0, False,
                        "22 terms from “the” on")
    details = postings_pane("the", "484 documents · 4 697 occurrences", FIRST_POSTINGS, 0, True,
                            "Document 1 · 100 of 484 loaded, more below")
    return frame(name, [header(), panes(fields_list("body"), middle, details)])


def terms_seek():
    """A term typed into the seek line: the terms from it on, the first selected and its one posting."""
    t.use("zinc-dark")
    terms_rows = [(term, 1, 1) for term, _ in SKU]
    middle = terms_pane("body", "offsets · 2 161 terms in 499 documents", "sku1", terms_rows, 0, True,
                        "From “sku1” on · 100 loaded, more below")
    details = postings_pane("sku10", "1 document · 1 occurrence", [(23, 1)], 0, False, "Document 23 · 1 of 1")
    return frame("Terms — seek", [header(), panes(fields_list("body"), middle, details)], back=None)


def terms_filter():
    """The documents screen's filter over the postings: its matches marked, a deleted posting among them."""
    t.use("zinc-dark")
    middle = terms_pane("body", "offsets · 2 161 terms in 499 documents", "the", THE, 0, False,
                        "22 terms from “the” on")
    matches = {31, 34, 37, 40, 42, 44}
    details = postings_pane("the", "484 documents · 41 in the filter", THE_POSTINGS, 7, True,
                            "Document 37 · 100 of 484 loaded", filtered=matches, deleted={37})
    return frame("Terms — filter", [header(), panes(fields_list("body"), middle, details)], back="Documents")


def terms_points():
    """price's BKD tree opened down to a leaf, its points shown as doubles; document 37 is deleted."""
    t.use("zinc-dark")
    return frame("Terms — points", [header(), panes(fields_list("price"), point_tree_pane(4, False),
                                                     leaf_pane(3, True))], back=None)


def terms_graph():
    """embedding's graph of _0 with level 1 open, and the walk 4 → 6: node 6's neighbours, 36 deleted."""
    t.use("zinc-dark")
    return frame("Terms — graph", [header(), panes(fields_list("embedding"), graph_pane(4, False),
                                                    node_pane(7, True))], back=None)


def state_box(title, node, width, height):
    body = col("body", [node], sizingH="fill", height=height, sizingV="fixed", crossAlign="center",
               mainAlign="center")
    return col(f"state/{title}", [text(title, 12, t.MUTED_FG, "SemiBold"), body], gap=12, width=width,
               sizingH="fixed", padding=18, cornerRadius=8, fill=t.CARD, stroke=t.BORDER, strokeWeight=1,
               strokeAlign="inside")


def terms_states():
    """What a pane shows on its way, failed, with a note, and a screen without any field to show."""
    t.use("zinc-dark")
    w = (967 - 24) / 2
    columns = term_columns(w - 36)
    waiting = table("waiting", table_header(columns, 9),
                    [placeholder_row(columns, [bar, 30, 30], padding=7) for bar in (90, 64, 120, 76, 100, 58)],
                    width=w - 36)
    failed = alert("Reading the terms failed", "read past EOF: MMapIndexInput(path=\"_2.tim\")")
    note = col("note", [row("loading", [spinner(13), text("Loading level 0 of _0…", 12, t.MUTED_FG)], gap=8),
                        row("note", [icon("info", 13, t.MUTED_FG), text("the walk's first node", 12, t.MUTED_FG)],
                            gap=8),
                        row("note", [icon("info", 13, t.MUTED_FG), text("no graph in this segment", 12, t.MUTED_FG)],
                            gap=8)], gap=12)
    empty = empty_state("inbox", "No field has postings, points or vectors",
                        "This index stores values only: its documents and commits show what it holds.", width=320)
    grid = col("grid", [row("a", [state_box("On its way", waiting, w, 230), state_box("Failed", failed, w, 230)],
                            gap=24, crossAlign="min"),
                        row("b", [state_box("A note, and work on a row", note, w, 200),
                                  state_box("Nothing to show", empty, w, 200)], gap=24, crossAlign="min")], gap=24)
    return frame("Terms — states", [header("A pane on its way, failed, with a note, and an index without terms"),
                                    grid], back=None)


def terms_compact():
    """Below the compact width: the field a select above the panes, the postings below the terms."""
    t.use("zinc-dark")
    width = 600
    fields_select = row("field", [text("Field", 13, t.MUTED_FG), select("body", 220), badge("offsets")], gap=10)
    middle = terms_pane("body", "2 161 terms", "the", THE[:6], 0, False, "22 terms from “the” on", height=360,
                        width=width)
    details = postings_pane("the", "484 documents", FIRST_POSTINGS[:4], 0, True, "Document 1 · 100 of 484",
                            height=330, width=width)
    body = content([header("demo · 22 fields"), fields_select, middle, divider(vertical=False), details], compact=True)
    s = Shell("Terms", collapsed=True, opened=OPENED, enabled=READER, back="Overview")
    return shell("Terms — compact", s, body, actions=[], size=(COMPACT + 56 + 40, 1040), compact=True)


FRAMES = [
    ("terms", terms),
    ("terms-zinc-light", lambda: terms("zinc-light", "Terms, zinc light")),
    ("terms-nord", lambda: terms("nord", "Terms, Nord")),
    ("terms-seek", terms_seek),
    ("terms-filter", terms_filter),
    ("terms-points", terms_points),
    ("terms-graph", terms_graph),
    ("terms-states", terms_states),
    ("terms-compact", terms_compact),
]
