"""A document and its fields (DO-1 to DO-8), as the documents screen's session shows them (ADR 0140, ADR 0142).

- a document's fields, a row each, sortable by number or name, the empty ones dimmed or hidden (DO-1);
- the selected field's details: its flags in words, how it is indexed, the norm and the length it
  stands for (ADR 0154), its stored values, doc values in the format chosen (DO-3), its vector, its
  term vector (DO-4) and the rebuild of what it was indexed with, a job (DO-5);
- the steps from document to document, from segment to segment with the pin, and through the
  filter (DO-6, DO-7); a posting from the terms with where its term occurs and the walk (DO-8, TE-5);
- the viewer of a stored value whole (DO-2): text, hex, JSON and delimited, in a dialog;
- the jumps out, drawn here and wired with their screens: the terms (now), the search, the analysis,
  the commit, the documents like this one and the nearest.

The numbers are the demo index's (docs/demo-index.md), as `leia --rpc` answers them.
"""

import tokens as t
from overview import LIST_W, OPENED, READER, prop, sorted_header
from patterns import caption, divider, num
from shell import COMPACT, H, W, Shell, content, modal, shell
from ui import (alert, badge, button, col, dialog, empty_state, floating, focused, icon, input_field, mono,
                placeholder_row, popup, push, row, rule, segmented, select, skeleton, spinner, switch, table,
                table_header, table_row, text, tooltip, wrapped)

DETAILS_W = 350
PANES_H = 572

# Document 1's rows: (number, name, flags, norm, the value column, empty), in field-number order.
DOC_1 = [
    (0, "id", "I--S----", None, "doc-0001", False),
    (1, "title", "IN-S----", 5, "The cm heavy the lazy", False),
    (2, "title_key", "IN------", 1, "", False),
    (3, "body", "IN-SV---", 48, "Camera waterproof zebra the fox model wireless t…", False),
    (4, "keywords", "IN------", 2, "", False),
    (5, "labels", "IN------", 2, "", False),
    (6, "tagged", "INPSV---", 14, "Inch is knife premium summer lamp xxl the premiu…", False),
    (7, "category", "I----D--", None, "dv: outdoor", False),
    (8, "tags", "I--S-D--", None, "limited (+2 more)", False),
    (9, "binary_key", "I--S----", None, "0xff000180", False),
    (10, "price", "---S-DT-", None, "313.97", False),
    (11, "quantity", "---S-DT-", None, "302", False),
    (12, "rating", "---S-DT-", None, "3.3", False),
    (13, "timestamp", "---S-DT-", None, "1778370396732", False),
    (14, "published", "I--S----", None, "20260509", False),
    (15, "updated", "I--S----", None, "2026050923", False),
    (16, "scores", "-----D--", None, "dv: -89, -80", False),
    (17, "weight", "-----D--", None, "dv: 4611370766453471969", False),
    (18, "location", "-----DT-", None, "dv: 5382349992126598727", False),
    (19, "checksum", "-----D--", None, "dv: 0xe32fcee2b876bd2b", False),
    (20, "embedding", "-------K", None, "[2.8253179, 0.61078143, -0.41986775, …] 8d", False),
    (21, "fingerprint", "-------K", None, "[-113, -110, 24, …] 16d", False),
    (22, "_source", "---S----", None, '{"id":"doc-0001","title":"The cm heavy the lazy"…', False),
    (23, "json", "---S----", None, '{"order":1,"total":2.50,"big":123456789012345678… (+8 more)', False),
    (24, "csv", "---S----", None, "doc-0001,The cm heavy the lazy,Köln,302,,outdoor", False),
    (25, "tsv", "---S----", None, "doc-0001\\tKöln\\t313.97\\toutdoor", False),
    (26, "kv", "---S----", None, "id=doc-0001;city=Köln;price=313.97;tags=limited,…", False),
    (27, "log", "---S----", None, "2026-05-09T23:46:36.732Z|ERROR|order-service|ord…", False),
    (28, "unit_separated", "---S----", None, "name␞The cm heavy the lazy␟city␞Köln␟qty␞302", False),
    (29, "lines", "---S----", None, "line 1: in the stainless white\\nline 2: naïve ch…", False),
    (30, "mixed", "---S----", None, "text 1 (+6 more)", False),
    (31, "note", "I-------", None, "", True),
    (32, "empty_string", "--------", None, "", True),
    (33, "odd_text", "I-------", None, "", True),
    (34, "blob", "--------", None, "", True),
    (35, "deleted_only", "I-------", None, "", True),
]
BODY_1 = ("Camera waterproof zebra the fox model wireless the in of to the sku1164. Knife the the wireless for a "
          "the handmade the leather office and table a is the fox sku3733. Speaker watt wooden the the ergonomic "
          "waterproof kettle in 2025 red wooden the portable kettle the sku2522. With the of is the the with a "
          "sku7923.")
# body's term vector in document 1, its first terms: (term, freq, positions with offsets).
TERM_VECTOR = [("2025", 1, "40 [225–229]"), ("a", 3, "18 [100–101], 26 [144–145], 55 [302–303]"),
               ("and", 1, "24 [134–137]"), ("camera", 1, "0 [0–6]"), ("ergonomic", 1, "36 [194–203]"),
               ("for", 1, "17 [96–99]")]
# Where "the" occurs in body of document 1: the posting's positions with their offsets.
THE_POSITIONS = ("3 [24–27], 7 [47–50], 11 [60–63], 14 [79–82], 15 [83–86], 19 [102–105], 21 [115–118], "
                 "28 [149–152], 34 [186–189], 35 [190–193], 43 [241–244], …")
# title rebuilt from its postings: (term, freq, positions).
TITLE_REBUILT = [("cm", 1, "1"), ("heavy", 1, "2"), ("lazy", 1, "4"), ("the", 2, "0, 3")]

# The jumps out of the selected field, as the view lists them: (glyph, what it does, why it can't).
JUMPS = {
    "body": [("list", "Terms of body", None), ("flask", "Analyze body", None),
             ("git-commit", "Commit of segment _0", None), ("file-search", "Documents like this one", None)],
    "price": [("list-tree", "Points of price", None), ("search", "Search the doc values of price", None),
              ("git-commit", "Commit of segment _0", None), ("file-search", "Documents like this one", None),
              ("waypoints", "Nearest documents", "price has no vector")],
}


def state(on, focus):
    return ("selected" if focus else "unfocused") if on else "normal"


def outline_icon(glyph, on=False, enabled=True):
    """A 32 px square outline button with an icon; filled while it is on, such as the pin."""
    props = {"cornerRadius": t.RADIUS, "stroke": t.INPUT, "strokeWeight": 1, "strokeAlign": "inside"}
    if on:
        props["fill"] = t.ACCENT
    color = (t.FG if on else t.MUTED_FG) if enabled else t.FAINT_FG
    return row(f"icon-button/{glyph}", [icon(glyph, 15, color)], width=32, height=32, sizingH="fixed",
               sizingV="fixed", mainAlign="center", **props)


# --- The header: the document, its segment, the steps ------------------------------------------------------
def navigation(doc, segment="_0", pinned=False, filtered=False):
    """Previous and next (through the filter's matches while one is set), Go to, and the segment's steps
    and its pin."""
    steps = row("steps", [outline_icon("chevron-left"), outline_icon("chevron-right")], gap=6)
    go = row("go", [text("Go to", 12, t.MUTED_FG), input_field(str(doc), width=78)], gap=8)
    seg = row("segment", [outline_icon("chevrons-left"), text(segment, 13, t.FG, "SemiBold"),
                          outline_icon("chevrons-right"), outline_icon("pin", on=pinned)], gap=6)
    parts = [steps, go, rule(vertical=True), seg]
    if filtered:
        parts[0] = row("steps", [outline_icon("chevron-left"), outline_icon("chevron-right")], gap=6)
    return row("navigation", parts, gap=14, height=32, sizingV="fixed")


def header(doc, sub, deleted=False, pinned=False, filtered=False, segment="_0"):
    title = [text(f"Document {doc}", 20, t.FG, "SemiBold", letterSpacing=-0.2)]
    if deleted:
        title.append(badge("deleted", "warning"))
    left = col("page", [row("title", title, gap=10), text(sub, 13, t.MUTED_FG)], gap=6)
    return row("header", [left, push(), navigation(doc, segment, pinned, filtered)], sizingH="fill",
               crossAlign="min")


def strip(lead, label, detail, actions=(), tone=None):
    """A line under the header for what the document came with: a posting's term, or the filter."""
    parts = [icon(lead, 14, t.FG), text(label, 13, t.FG, "SemiBold"), text(detail, 13, tone or t.MUTED_FG), push()]
    return row("strip", parts + list(actions), gap=8, sizingH="fill", padding=[6, 8, 6, 12],
               cornerRadius=8, fill=t.MUTED, stroke=t.BORDER, strokeWeight=1, strokeAlign="inside")


# --- The fields (DO-1) ---------------------------------------------------------------------------------------
def field_columns(width):
    return [("#", 34, "max"), ("", 10, "min"), ("Field", 120, "min"), ("Flags", 78, "min"), ("Norm", 40, "max"),
            ("", 12, "min"), ("Value", width - 24 - 34 - 10 - 120 - 78 - 40 - 12, "min")]


def cut(s, n):
    """As a cell cuts a text that doesn't fit: its beginning and an ellipsis."""
    return s if len(s) <= n else s[:n - 1].rstrip() + "…"


def field_row(number, name, flags, norm, value, empty, columns, st, matched=False):
    dim = t.FAINT_FG if empty else None
    name_color = t.AMBER if matched else (dim or t.FG)
    cells = [text(str(number), 12, t.FAINT_FG), text("", 12), text(name, 13, name_color),
             mono(flags, 12, dim or t.MUTED_FG), text(str(norm) if norm is not None else "—", 12, dim or t.MUTED_FG),
             text("", 12), text(cut(value, 36), 12, dim or t.MUTED_FG)]
    return table_row(cells, columns, st, padding=6)


def fields_table(rows, selected, focus=True, width=LIST_W, height=PANES_H - 28 - 10, sort="#", descending=False,
                 scroll=(0.0, 0.45), matched=()):
    columns = field_columns(width)
    items = [field_row(*r, columns, state(r[1] == selected, focus), matched=r[1] in matched) for r in rows]
    head = sorted_header([(title if title in ("#", "Field") else title, w, a) for title, w, a in columns], sort,
                         descending)
    return table("fields", head, items, width=width, height=height, scroll=scroll, focus=focus)


def fields_footer(shown=36, empty=5, hide=False, numbers="Long"):
    note = f"{shown} fields · {empty} empty" + (", hidden" if hide else "")
    return row("footer", [caption(note), push(), text("Hide empty", 12, t.MUTED_FG), switch(hide),
                          text("Doc values as", 12, t.MUTED_FG), select(numbers, 104)], gap=8, sizingH="fill")


def fields_pane(rows=DOC_1, selected="body", focus=True, hide=False, numbers="Long", **table_args):
    return col("fields", [fields_table(rows, selected, focus, **table_args), fields_footer(hide=hide,
                                                                                         numbers=numbers)],
               gap=10, width=LIST_W, sizingH="fixed")


# --- The selected field (DO-1 to DO-5) ------------------------------------------------------------------------
def section(title, detail=None, actions=()):
    parts = [text(title, 13, t.FG, "SemiBold")]
    if detail:
        parts.append(text(detail, 12, t.MUTED_FG))
    return row(f"section/{title}", parts + [push()] + list(actions), gap=8, sizingH="fill")


def field_head(name, words, props, jumps=True, terms=("Terms", "list")):
    """The field, its flags in words and how it is indexed; the jump to its terms, and the menu of the others."""
    actions = [button(terms[0], "outline", True, terms[1]), button("Go to", "ghost", True, "chevron-down")] \
        if jumps else []
    lines = [row("name", [text(name, 16, t.FG, "SemiBold"), push()] + actions, sizingH="fill", gap=6),
             text(words, 12, t.MUTED_FG)]
    grid = col("props", [prop(label, value) for label, value in props], gap=4)
    return col("head", lines + [grid], gap=10, sizingH="fill")


def value_box(lines, cut=None):
    """A stored value's beginning, a few lines of it, with its type; the viewer shows it whole."""
    body = [wrapped(line, 12, t.FG) for line in lines]
    foot = [text(cut or "", 12, t.FAINT_FG), push(), button("View", "outline", True, "eye")]
    return col("value", body + [row("foot", foot, sizingH="fill", gap=8)], gap=8, sizingH="fill",
               padding=[10, 12, 10, 12], cornerRadius=8, fill=t.CARD, stroke=t.BORDER, strokeWeight=1,
               strokeAlign="inside")


def term_lines(terms, width=DETAILS_W):
    columns = [("Term", 96, "min"), ("Freq", 36, "max"), ("", 12, "min"), ("Positions", width - 24 - 96 - 36 - 12,
                                                                           "min")]
    items = [table_row([text(term, 12, t.FG), text(f"×{freq}", 12, t.MUTED_FG), text("", 12),
                        text(cut(where, 30), 12, t.MUTED_FG)], columns, padding=5) for term, freq, where in terms]
    return table("terms", table_header(columns, 7), items, width=width)


def rebuild_offer():
    return row("rebuild", [text("Rebuilds the terms it was indexed with", 12, t.MUTED_FG), push(),
                           button("Rebuild", "outline", True, "hammer")], sizingH="fill")


def body_details(term_vector=True, hit=False):
    parts = [field_head("body", "indexed, norm, stored, term vector",
                        [("Flags", "IN-SV---"), ("Indexed", "offsets"), ("Field has", "norms, term vectors"),
                         ("Norm", "48 → length 56–59")])]
    if hit:
        parts += [rule(), section("Term “the”", "×15 · 1 of 484"), wrapped(THE_POSITIONS, 12, t.FG)]
    parts += [rule(), section("Stored", "1 value · string"), value_box([BODY_1[:150] + "…"])]
    if term_vector:
        parts += [rule(), section("Term vector", "32 terms"), term_lines(TERM_VECTOR)]
    else:
        parts += [rule(), section("Term vector", None, [button("Load", "outline", True, "list")])]
    parts += [rule(), section("Rebuilt"), rebuild_offer()]
    return col("details", parts, gap=12, width=DETAILS_W, sizingH="fixed", height=PANES_H, sizingV="fixed",
               clip=True)


def split(left, right, height=PANES_H):
    return row("split", [left, divider(), right], gap=24, sizingH="fill", height=height, sizingV="fixed",
               crossAlign="min")


def frame(name, children, back=None, overlays=(), hints=False):
    return shell(name, Shell("Documents", opened=OPENED, enabled=READER, back=back, hints=hints),
                 content(children, width=967), actions=[], overlays=overlays)


DOC_1_SUB = "of 0–499 · segment _0, 1 of 0–199"


def documents(theme="zinc-dark", name="Documents"):
    """Document 1, body selected with its term vector loaded."""
    t.use(theme)
    return frame(name, [header(1, DOC_1_SUB), split(fields_pane(focus=True), body_details())])


def documents_hit():
    """A posting of "the" in body, handed over from the terms: where the term occurs, and the walk through
    the term's documents."""
    t.use("zinc-dark")
    walk = [button("Previous", "outline", True, "chevron-left"), button("Next", "outline", True, "chevron-right")]
    hit = strip("list", "body:the", "document 1 of 484 with the term", walk)
    return frame("Documents — hit", [header(1, DOC_1_SUB), hit,
                                     split(fields_pane(focus=False, height=PANES_H - 28 - 10 - 44),
                                           body_details(term_vector=False, hit=True), PANES_H - 44)],
                 back="Terms")


FILTERED = [
    (0, "id", "I--S----", None, "doc-0013", False),
    (1, "title", "IN-S----", 5, "Organic quick of the the", False),
    (3, "body", "IN-SV---", 47, "Lamp waterproof the steel in sku3120. The a the…", False),
    (7, "category", "I----D--", None, "dv: garden", False),
    (10, "price", "---S-DT-", None, "57.42", False),
    (31, "note", "IN-S----", 9, "Note for doc-0013: For steel a premium steel and …", False),
]


def documents_filter():
    """The documents that store note: the second of 49, its note selected; the steps go through them."""
    t.use("zinc-dark")
    clear = [button("Clear", "ghost", True, "filter-x")]
    chip = strip("list-filter", "stored:note", "2 of 49 · ← and → step through them", clear)
    details = col("details", [
        field_head("note", "indexed, norm, stored",
                   [("Flags", "IN-S----"), ("Indexed", "positions"), ("Field has", "norms"),
                    ("Norm", "9 → length 9")]),
        rule(), section("Stored", "1 value · string"),
        value_box(["Note for doc-0013: For steel a premium steel and brown sku3869."]),
        rule(), section("Rebuilt"), rebuild_offer()], gap=12, width=DETAILS_W, sizingH="fixed")
    rows = [r for r in FILTERED]
    return frame("Documents — filter", [header(13, "of 0–499 · segment _0, 13 of 0–199", filtered=True), chip,
                                        split(fields_pane(rows, "note", True, hide=True,
                                                          height=PANES_H - 28 - 10 - 44, scroll=None),
                                              details, PANES_H - 44)])


def documents_rebuild():
    """title rebuilt from its postings, in position order; the segment _0 pinned, so that the steps stay in it."""
    t.use("zinc-dark")
    rebuilt = col("tokens", [text("In position order", 12, t.MUTED_FG), mono("the cm heavy the lazy", 13, t.FG)],
                  gap=6, sizingH="fill", padding=[10, 12, 10, 12], cornerRadius=8, fill=t.CARD, stroke=t.BORDER,
                  strokeWeight=1, strokeAlign="inside")
    details = col("details", [
        field_head("title", "indexed, norm, stored",
                   [("Flags", "IN-S----"), ("Indexed", "positions"), ("Field has", "norms"),
                    ("Norm", "5 → length 5")]),
        rule(), section("Stored", "1 value · string"), value_box(["The cm heavy the lazy"]),
        rule(), section("Rebuilt", "4 terms, from the postings", [button("Again", "ghost", True, "refresh-cw")]),
        rebuilt, term_lines(TITLE_REBUILT)], gap=12, width=DETAILS_W, sizingH="fixed")
    sub = "of 0–499 · segment _0 pinned, 1 of 0–199: the steps stay in it"
    return frame("Documents — rebuild", [header(1, sub, pinned=True), split(fields_pane(selected="title"),
                                                                            details)])


def jumps_menu(field):
    items = []
    for glyph, does, why in JUMPS[field]:
        color = t.FAINT_FG if why else t.FG
        line = [icon(glyph, 14, t.FAINT_FG if why else t.MUTED_FG), text(does, 13, color)]
        if why:
            line += [push(), text(why, 12, t.FAINT_FG)]
        props = {"fill": t.ACCENT} if not items else {}
        items.append(row("item", line, gap=10, sizingH="fill", padding=[7, 10, 7, 10], cornerRadius=t.RADIUS,
                         **props))
    return popup("jumps", items, width=300, gap=2, padding=6)


def documents_jumps():
    """price selected, its Go to menu open: the points, a search of its doc values, the commit, the
    documents like this one; the nearest it can't make, with why. Only the terms are wired now."""
    t.use("zinc-dark")
    details = col("details", [
        field_head("price", "stored, doc values, points",
                   [("Flags", "---S-DT-"), ("Indexed", "not indexed"),
                    ("Field has", "numeric doc values, points 1×8B")], terms=("Points", "list-tree")),
        rule(), section("Stored", "1 value · double"), value_box(["313.97"]),
        rule(), section("Doc values", "numeric, as double bits"), mono("313.97", 12, t.FG),
        rule(), section("Rebuilt"),
        row("rebuild", [text("Rebuilds the points it was indexed with", 12, t.MUTED_FG), push(),
                        button("Rebuild", "outline", True, "hammer")], sizingH="fill")],
        gap=12, width=DETAILS_W, sizingH="fixed")
    # Below the Go to button, its right edge at the details' right edge.
    x = 232 + 1 + 40 + 967 - 300 - 30
    y = 44 + 1 + 32 + 58 + 24 + 34
    return frame("Documents — jumps", [header(1, DOC_1_SUB), split(fields_pane(selected="price",
                                                                               numbers="Double"), details)],
                 overlays=[floating(jumps_menu("price"), x, y)])


# --- The viewer (DO-2) ------------------------------------------------------------------------------------
VIEWER_W, VIEWER_H = 1000, 660


def viewer(title, detail, mode, body, status, value=None, overlays=()):
    """The viewer: the value's field, its place among the field's values and its type; the modes; the
    value; where it stands."""
    modes = segmented(["Text", "Hex", "JSON", "Delimited"], mode)
    head = row("head", [col("title", [text(title, 16, t.FG, "SemiBold"), text(detail, 12, t.MUTED_FG)], gap=2),
                        push(), modes, button("Copy", "ghost", True, "copy"), outline_icon("x")],
               gap=10, sizingH="fill")
    page = col("page", body, gap=0, sizingH="fill", sizingV="fill", padding=[12, 14, 12, 14], cornerRadius=8,
               fill=t.BG, stroke=t.BORDER, strokeWeight=1, strokeAlign="inside", clip=True)
    foot = [text(status, 12, t.MUTED_FG), push()]
    if value:
        foot += [outline_icon("chevron-left"), text(value, 12, t.MUTED_FG), outline_icon("chevron-right")]
    node = col("viewer", [head, page, row("foot", foot, gap=8, sizingH="fill")], gap=14, width=VIEWER_W,
               height=VIEWER_H, sizingH="fixed", sizingV="fixed", padding=20, cornerRadius=10, fill=t.CARD,
               stroke=t.BORDER, strokeWeight=1, strokeAlign="inside", effects=[{"type": "dropShadow",
                                                                                 "color": t.SHADOW,
                                                                                 "offset": [0, 16],
                                                                                 "radius": 48}])
    return node


def over_documents(name, node, overlays=()):
    base = documents()
    base["name"] = name
    layers = modal(node, width=VIEWER_W, top=(H - VIEWER_H) / 2 + 10)
    base["children"][1:1] = layers + list(overlays)
    return base


LINES_1 = ["line 1: in the stainless white", "line 2: naïve chair camera steel", "line 3: the table summer bottle",
           "line 4: is set naïve of", "line 5: 2025 on wallet of", "line 6: recycled mug shirt blue",
           "line 7: to modern smörgåsbord in", "line 8: waterproof classic black premium",
           "line 9: is kitchen speaker a", "line 10: rechargeable large wireless grüße",
           "line 11: señor max the shirt", "line 12: wooden the leather wooden", "line 13: in large on the",
           "line 14: the the a summer", "line 15: brown 東京 in brown", "line 16: the lamp a red",
           "line 17: wallet black heavy notebook", "line 18: señor compact with is",
           "line 19: green with xl wallet", "line 20: the fox wooden wallet"]


def documents_viewer():
    """lines of document 1 as text, its lines as they are."""
    t.use("zinc-dark")
    body = [text(line, 13, t.FG, lineHeight=22) for line in LINES_1]
    node = viewer("lines", "document 1 · string · 640 chars", "Text", body, "Lines 1–20 of 20", "value 1 of 1")
    return over_documents("Documents — viewer", node)


BLOB = ("ff776c8e17207b2b6bef04116cf1f412c58481205ed85abef197e8895c5b8c926c5831d144dac048335147eb43c9b7c7e11686a1fb7d"
        "6902dfd4acf999d68a4d352c938dc9ae6fdcbfad38c5a33c3addcc02f0bb0ba005a175e2947518397039300f0f5c7c4e95926717a0"
        "61073b2e012145d94bb75191e0f75b4306f7f92123f049e332fac1c245f716bb324f5b12d00cf812c12c36690d5cc61d99f8c96ae6"
        "dd07e1ac201e4ece3186620740e43118d0f1cb831bfd3c25cd92d43a01a422dab25d4e4b9348661f473a005502656d3c42b3fcd239"
        "ef4a612af1f8f89c6d188600a092c639cc2a34657e9f79a0dd4d114ba6f271c08ad0d285728af078275fe3aa09a77ebebd39a3255e"
        "a2b08b77249d69ac940bed2f429da47ba622e6ade01967b2858110b0654b18c0e57b18ce38ba2efd3aab80dd1b7a8387c3e35c0958")


def hex_lines(hexdigits, width=16, rows=24):
    data = bytes.fromhex(hexdigits)
    lines = []
    for k in range(rows):
        chunk = data[k * width:(k + 1) * width]
        if not chunk:
            break
        hexes = " ".join(f"{b:02x}" for b in chunk).ljust(3 * width - 1)
        ascii_ = "".join(chr(b) if 0x20 <= b < 0x7f else "." for b in chunk)
        lines.append(row("hex", [mono(f"{k * width:08x}", 13, t.FAINT_FG), mono(hexes, 13, t.FG),
                                 mono(ascii_, 13, t.MUTED_FG)], gap=24))
    return lines


def documents_viewer_hex():
    """blob of document 42, 100 000 random bytes: cut by the document's fetch, fetched whole, not UTF-8, so
    hex."""
    t.use("zinc-dark")
    node = viewer("blob", "document 42 · binary · 100 000 B, fetched whole", "Hex", hex_lines(BLOB),
                  "Bytes 0–383 of 100 000", "value 1 of 1")
    return over_documents("Documents — viewer, hex", node)


JSON_LINES = [
    [("{", "p")],
    [("  ", "p"), ('"id"', "k"), (": ", "p"), ('"doc-0042"', "s"), (",", "p")],
    [("  ", "p"), ('"title"', "k"), (": ", "p"), ('"Compact to dog light notebook a"', "s"), (",", "p")],
    [("  ", "p"), ('"category"', "k"), (": ", "p"), ('"kitchen"', "s"), (",", "p")],
    [("  ", "p"), ('"price"', "k"), (": ", "p"), ("422.01", "n"), (",", "p")],
    [("  ", "p"), ('"quantity"', "k"), (": ", "p"), ("590", "n"), (",", "p")],
    [("  ", "p"), ('"rating"', "k"), (": ", "p"), ("4.3", "n"), (",", "p")],
    [("  ", "p"), ('"tags"', "k"), (": [", "p")],
    [("    ", "p"), ('"eco"', "s")],
    [("  ],", "p")],
    [("  ", "p"), ('"warehouse"', "k"), (": {", "p")],
    [("    ", "p"), ('"city"', "k"), (": ", "p"), ('"Hamburg"', "s"), (",", "p")],
    [("    ", "p"), ('"open"', "k"), (": ", "p"), ("false", "l"), (",", "p")],
    [("    ", "p"), ('"manager"', "k"), (": ", "p"), ("null", "l")],
    [("  },", "p")],
    [("  ", "p"), ('"dimensions"', "k"), (": {},", "p")],
    [("  ", "p"), ('"history"', "k"), (": [", "p")],
    [("    {", "p")],
    [("      ", "p"), ('"n"', "k"), (": ", "p"), ("0", "n"), (",", "p")],
    [("      ", "p"), ('"event"', "k"), (": ", "p"), ('"the 東京 rechargeable"', "s")],
    [("    },", "p")],
    [("    {", "p")],
    [("      ", "p"), ('"n"', "k"), (": ", "p"), ("1", "n"), (",", "p")],
]


def json_line(parts):
    colors = {"p": t.MUTED_FG, "k": t.BLUE, "s": t.GREEN, "n": t.AMBER, "l": t.RED}
    return row("json", [mono(s, 13, colors[kind]) for s, kind in parts], gap=0)


def documents_viewer_json():
    """_source of document 42: 108 KiB of JSON, cut by the document's fetch and fetched whole, then
    pretty-printed."""
    t.use("zinc-dark")
    node = viewer("_source", "document 42 · binary, UTF-8 · 110 303 B, fetched whole", "JSON",
                  [json_line(parts) for parts in JSON_LINES], "Lines 1–23 of 12 058", "value 1 of 1")
    return over_documents("Documents — viewer, JSON", node)


KV = [("id", "doc-0001"), ("city", "Köln"), ("price", "313.97"), ("tags", "limited,eco,local"),
      ("formula", "a=b+c"), ("flag", None), ("very_long_key_name_for_a…", "yes")]


def delimited_form():
    rows = [row("items", [text("Items", 13, t.FG, sizingH="fill"), input_field(";", width=120)], sizingH="fill",
                gap=16),
            row("kv", [text("Key/value", 13, t.FG, sizingH="fill"), input_field("=", width=120)], sizingH="fill",
                gap=16),
            text("Escapes: \\t \\n \\r \\0 \\\\ \\xHH \\u{H…}", 12, t.MUTED_FG)]
    actions = row("actions", [push(), button("Cancel", "ghost", True), button("Apply", small=True)], gap=8,
                  sizingH="fill")
    return popup("delimited", [col("heading", [text("Delimited", 14, t.FG, "SemiBold"),
                                               text("Where the value splits into items, and an item into its key "
                                                    "and value.", 12, t.MUTED_FG, width=268, sizingH="fixed",
                                                    textAutoResize="height")], gap=2)] + rows + [rule(), actions],
                 width=300, gap=14, padding=16)


def documents_viewer_delimited():
    """kv of document 1 split at ; and =: the keys aligned, an item without = alone; the form that sets
    them open."""
    t.use("zinc-dark")
    lines = []
    for k, (key, value) in enumerate(KV, 1):
        cells = [mono(f"{k:>2}", 13, t.FAINT_FG), mono(key.ljust(26), 13, t.BLUE)]
        if value is not None:
            cells.append(mono(value, 13, t.FG))
        lines.append(row("item", cells, gap=16))
    node = viewer("kv", "document 1 · string · 118 chars", "Delimited", lines,
                  "7 items · split at ; then =", "value 1 of 1")
    # Below the Delimited segment of the modes.
    x = (W - VIEWER_W) / 2 + VIEWER_W - 20 - 32 - 10 - 72 - 10 - 300
    y = (H - VIEWER_H) / 2 + 10 + 20 + 40
    return over_documents("Documents — viewer, delimited", node, overlays=[floating(delimited_form(), x, y)])


# --- States and compact ----------------------------------------------------------------------------------
def state_box(title, node, width, height):
    body = col("body", [node], sizingH="fill", height=height, sizingV="fixed", crossAlign="center",
               mainAlign="center")
    return col(f"state/{title}", [text(title, 12, t.MUTED_FG, "SemiBold"), body], gap=12, width=width,
               sizingH="fixed", padding=18, cornerRadius=8, fill=t.CARD, stroke=t.BORDER, strokeWeight=1,
               strokeAlign="inside")


def documents_states():
    """The document on its way, one that can't be read, a deleted one, an index without documents; a
    rebuild running; what the runtime can't do."""
    t.use("zinc-dark")
    w = (967 - 24) / 2
    columns = field_columns(w - 36)
    waiting = table("waiting", table_header(columns, 7),
                    [placeholder_row(columns, [16, 0, 70, 56, 20, 0, 140], padding=6) for _ in range(5)],
                    width=w - 36)
    failed = alert("Document 212 can't be read", "read past EOF: MMapIndexInput(path=\"_1.fdt\")",
                   [button("Next document", "outline", True, "chevron-right")])
    deleted = col("deleted", [row("t", [text("Document 37", 16, t.FG, "SemiBold"), badge("deleted", "warning")],
                                  gap=10),
                              wrapped("Its fields are still in the segment until a merge drops them; the walk and "
                                      "the filter pass over it.", 12)], gap=8, width=w - 36, sizingH="fixed")
    empty = empty_state("inbox", "No documents", "This index has no documents: its commits show what it holds.",
                        width=320)
    job = col("job", [row("labels", [spinner(14), text("Rebuilding body", 13, t.FG, "SemiBold"), push(),
                                     text("1 204 of 5 000 terms", 12, t.MUTED_FG)], gap=8, sizingH="fill"),
                      row("bar", [box_bar(w - 36 - 70, 0.24), button("Cancel", "ghost", True)], gap=10)],
              gap=8, width=w - 36, sizingH="fixed")
    lacking = col("lacking", [
        row("tv", [text("Term vector", 13, t.FG, "SemiBold"), push(),
                   row("b", [button("Load", "outline", True, "list")], opacity=0.45)], sizingH="fill"),
        tooltip("lucene3 can't read term vectors: Lucene 3.6 lacks the API leia reads them with.", 300)],
        gap=8, width=w - 36, sizingH="fixed")
    grid = col("grid", [
        row("a", [state_box("On its way", waiting, w, 170), state_box("Failed", failed, w, 170)], gap=24,
            crossAlign="min"),
        row("b", [state_box("Deleted", deleted, w, 110), state_box("Nothing to show", empty, w, 110)], gap=24,
            crossAlign="min"),
        row("c", [state_box("A rebuild running", job, w, 70), state_box("What the runtime lacks (SH-2)", lacking,
                                                                       w, 70)], gap=24, crossAlign="min")], gap=24)
    head = col("page", [text("Documents", 20, t.FG, "SemiBold", letterSpacing=-0.2),
                        text("A document on its way, failed, deleted, none; a rebuild; a feature lacking", 13,
                             t.MUTED_FG)], gap=6, sizingH="fill")
    return frame("Documents — states", [head, grid])


def box_bar(width, fraction):
    from ui import progress
    return progress(width, fraction)


def documents_compact():
    """Below the compact width: the steps under the title, the details below the fields."""
    t.use("zinc-dark")
    width = 600
    title = col("page", [text("Document 1", 20, t.FG, "SemiBold", letterSpacing=-0.2),
                         text(DOC_1_SUB, 13, t.MUTED_FG)], gap=6)
    nav = row("navigation", [outline_icon("chevron-left"), outline_icon("chevron-right"),
                             input_field("1", width=70), push(), text("_0", 13, t.FG, "SemiBold"),
                             outline_icon("chevrons-left"), outline_icon("chevrons-right"), outline_icon("pin")],
              gap=6, sizingH="fill")
    table_node = fields_table(DOC_1[:7], "body", True, width=width, height=260, scroll=(0.0, 0.2))
    details = col("details", [field_head("body", "indexed, norm, stored, term vector",
                                         [("Norm", "48 → length 56–59")]),
                              section("Stored", "1 value · string"), value_box([BODY_1[:110] + "…"])],
                  gap=12, sizingH="fill")
    body = content([title, nav, table_node, divider(vertical=False), details], compact=True)
    s = Shell("Documents", collapsed=True, opened=OPENED, enabled=READER)
    return shell("Documents — compact", s, body, actions=[], size=(COMPACT + 56 + 40, 1000), compact=True)


FRAMES = [
    ("documents", documents),
    ("documents-zinc-light", lambda: documents("zinc-light", "Documents, zinc light")),
    ("documents-nord", lambda: documents("nord", "Documents, Nord")),
    ("documents-hit", documents_hit),
    ("documents-filter", documents_filter),
    ("documents-rebuild", documents_rebuild),
    ("documents-jumps", documents_jumps),
    ("documents-viewer", documents_viewer),
    ("documents-viewer-hex", documents_viewer_hex),
    ("documents-viewer-json", documents_viewer_json),
    ("documents-viewer-delimited", documents_viewer_delimited),
    ("documents-states", documents_states),
    ("documents-compact", documents_compact),
]
