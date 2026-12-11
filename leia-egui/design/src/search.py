"""The search (SE-1 to SE-13), as the search screen's session shows it (ADR 0140, ADR 0143, ADR 0153).

- the query line with its mode and field, the toggles, and the settings as popovers that edit a record
  and send it whole: the parser (SE-2), the similarity and sort (SE-3), the stored fields per hit (SE-4),
  More-Like-This (SE-7);
- the hits as a window that scrolls apart from the selection (`scrollSearch`), with their matches marked;
  the selected hit's details: its highlights per field, the actions, the parsed query;
- a term search (SE-5), doc values (SE-6), More-Like-This (SE-7), the nearest vectors (SE-8) and the
  recall check (SE-9), each a mode of the line;
- the explanation of a hit (SE-10), a hit's value with every match (SE-11), the regex scan (SE-12), and
  the hits as the documents' filter (SE-13);
- an explanation pinned and compared with another (SE-14, ADR 0161): the scores, a row per clause, and
  both trees, side by side on a wide details pane, else one above the other;
- a hit opened on the documents screen: the walk through the hits, the fields that match.

The numbers are the demo index's (docs/demo-index.md), as `leia --rpc` answers them.
"""

import tokens as t
from documents import DOC_1_SUB, fields_pane, field_head, outline_icon, section, split as doc_split, strip
from documents import header as doc_header
from overview import OPENED, READER, prop
from patterns import caption, divider, num
from shell import COMPACT, H, Shell, content, shell
from ui import (alert, badge, button, checkbox, col, empty_state, floating, icon, icon_button, input_field, mono,
                popup, push,
                row, rule, segmented, select, spinner, switch, table, table_header, table_row, text, tooltip,
                wrapped)

DETAILS_W = 350
LIST_W = 967 - 24 - 1 - 24 - DETAILS_W   # 568
PANES_H = 488
LEFT = 232 + 1 + 40                      # the content's left edge
TOP = 44 + 1 + 32                        # the content's top edge
MARK = t.AMBER


def marked(parts, size=12, color=None, name="marked"):
    """A text with its matches marked, as the viewer marks them: the amber at a third behind the match."""
    nodes = []
    for s, on in parts:
        if not s:
            continue
        # FigCraft trims a text's spaces at its ends: no-break ones keep them.
        s = s.replace(" ", "\u00a0")
        if on:
            nodes.append(row("match", [text(s, size, t.FG)], gap=0, cornerRadius=2, fill=t.AMBER + "59",
                             padding=[0, 1, 0, 1]))
        else:
            nodes.append(text(s, size, color or t.MUTED_FG))
    return row(name, nodes, gap=0, clip=True, sizingH="fill")


def cut_parts(parts, n):
    """The parts up to `n` characters, an ellipsis after."""
    out, left = [], n
    for s, on in parts:
        if left <= 0:
            break
        if len(s) > left:
            out.append((s[:left - 1].rstrip() + "…", on))
            break
        out.append((s, on))
        left -= len(s)
    return out


# --- The demo index's answers ---------------------------------------------------------------------------
LINE = "title:lamp AND body:qu*"
# title:lamp AND body:qu*: (doc, score, [(field, passage parts)]).
HITS = [
    (223, 2.8514, [("title", [("Red ", False), ("lamp", True)]),
                   ("body", [("The ", False), ("quick", True),
                             (" notebook the wallet of the table xl is in model office notebook the lamp sku7993.",
                              False)])]),
    (344, 2.6398, [("title", [("Lamp", True), (" sport small", False)]),
                   ("body", [("Durable lazy backpack fox edition lazy recycled of model lamp ", False),
                             ("quick", True), (" brown and ", False), ("quick", True), (" the sku1671.", False)])]),
    (93, 2.4716, [("title", [("The ", False), ("lamp", True), (" of budget", False)]),
                  ("body", [("A chair ", False), ("quick", True),
                            (" wooden backpack the the a pencil pack the the sku8922.", False)])]),
    (156, 2.4716, [("title", [("Quick ", False), ("lamp", True), (" to white", False)]),
                   ("body", [("The the ", False), ("quick", True), (" speaker sku2106.", False)])]),
    (427, 2.4716, [("title", [("The the ", False), ("lamp", True), (" speaker", False)]),
                   ("body", [("Ultra the a camera and leather steel in with the large the in the modern the ",
                              False), ("quick", True), (" sku7329.", False)])]),
    (196, 2.3347, [("title", [("Bottle for of ", False), ("lamp", True), (" blue", False)]),
                   ("body", [("Portable ", False), ("quick", True), (" and with the ", False), ("quick", True),
                             (" black black inch gift on a heavy gift is sku2110.", False)])]),
    (137, 2.2211, [("title", [("Mini quick with classic ", False), ("lamp", True), (" pencil", False)]),
                   ("body", [("The for in a wireless fox wooden knife black ", False), ("quick", True),
                             (" mug knife leather with a sku1987.", False)])]),
    (315, 2.2211, [("title", [("To jacket modern edition ", False), ("lamp", True), (" speaker", False)]),
                   ("body", [("Dog pan mug brown black ", False), ("quick", True),
                             (" cotton for with wireless budget shirt chair sku6672.", False)])]),
    (489, 2.2211, [("title", [("The ", False), ("lamp", True), (" zebra backpack handmade for", False)]),
                   ("body", [("Brown fox compact winter ", False), ("quick", True),
                             (" the a naïve bottle wooden the with of sku2213.", False)])]),
    (313, 2.1253, [("title", [("東京 the waterproof the ", False), ("lamp", True), (" the", False)]),
                   ("body", [("A ", False), ("quick", True),
                             (" compact waterproof and of black 2024 and with xl budget office organic sku6723.",
                              False)])]),
]

EXPLAIN_223 = [
    (0, True, "2.8514276", "sum of:"),
    (1, True, "1.8514276", "weight(title:lamp in 23) [BM25Similarity], result of:"),
    (2, True, "1.8514276", "score(freq=1.0), computed as boost * idf * tf from:"),
    (3, True, "3.2441936", "idf, computed as log(1 + (N - n + 0.5) / (n + 0.5)) from:"),
    (4, True, "19", "n, number of documents containing term"),
    (4, True, "499", "N, total number of documents with field"),
    (3, True, "0.5706896", "tf, computed as freq / (freq + k1 * (1 - b + b * dl / avgdl)) from:"),
    (4, True, "1.0", "freq, occurrences of term within document"),
    (4, True, "1.2", "k1, term saturation parameter"),
    (4, True, "0.75", "b, length normalization parameter"),
    (4, True, "2.0", "dl, length of field"),
    (4, True, "3.97996", "avgdl, average length of field"),
    (1, True, "1.0", "body:qu*"),
]

LIKE_HITS = [(223, 7.740, "body", [("The", True), (" quick ", False), ("notebook", True), (" the wallet", False)]),
             (408, 5.148, "body", [("Cotton", True), (" portable with large cm for black table blue ", False),
                                   ("the", True)]),
             (217, 4.977, "body", [("Xl", True), (" ", False), ("is", True), (" ergonomic", False)]),
             (197, 4.944, "tagged", [("Wireless in ", False), ("a", True), (" wallet of quick on sku7539.", False)]),
             (381, 4.904, "body", [("Garden for pro wallet ", False), ("is", True), (" ", False),
                                   ("leather", True)]),
             (42, 4.836, "body", [("the", True), (" and ", False), ("dog", True)]),
             (246, 4.784, "body", [("In", True), (" steel light ", False), ("in", True)]),
             (349, 4.775, "body", [("Cm premium ", False), ("dog", True), (" camera ", False), ("in", True)])]
LIKE_TERMS = [("body", "the", 9, 484, 9.2741), ("body", "of", 6, 361, 7.9378), ("body", "xl", 2, 97, 5.2593),
              ("body", "lazy", 3, 235, 5.2523), ("body", "watt", 2, 106, 5.0836),
              ("body", "notebook", 2, 119, 4.8542), ("body", "is", 3, 280, 4.7288),
              ("body", "waterproof", 2, 146, 4.4484)]

KNN_HITS = [(42, 1.0, "Compact to dog light notebook a"), (411, 0.9681, "Shirt outdoor brown"),
            (98, 0.9674, "White on and quick quick"), (491, 0.9637, "Ergonomic dog the xxl"),
            (381, 0.9590, "Of kettle"), (401, 0.9553, "2024 pencil"), (404, 0.9546, "Table garden the and small"),
            (442, 0.9493, "Knife a"), (452, 0.9423, "Is the"), (337, 0.9416, "With the a pan a for")]

DV_HITS = [(12, "With small red"), (21, "The pack señor notebook model with"), (26, "For the"),
           (27, "To to version with"), (38, "The classic vintage"), (42, "Compact to dog light notebook a"),
           (43, "Ergonomic brown cotton"), (45, "Durable the the"), (56, "With winter a vintage jacket")]

SCAN_HITS = [(1, "_source", [('y","category":"outdoor","price":313.97,"', False), ("quantity", True),
                             ('":302,"rating":3.3', False)]),
             (1, "json", [('"escaped":"', False), ("quote", True), (' \\" slash \\\\ tab \\t', False)]),
             (2, "_source", [('e cm","category":"toys","price":347.35,"', False), ("quantity", True),
                             ('":-34,"rating":4.3', False)]),
             (2, "json", [('"escaped":"', False), ("quote", True), (' \\" slash \\\\ tab \\t', False)]),
             (2, "lines", [("the the notebook ↵ line 6: camera edition ", False), ("quick", True),
                           (" travel ↵ line 7", False)]),
             (3, "_source", [('f","category":"clothing","price":20.51,"', False), ("quantity", True),
                             ('":17,"rating":2.3', False)]),
             (3, "json", [('"escaped":"', False), ("quote", True), (' \\" slash \\\\ tab \\t', False)]),
             (4, "body", [("get to the brown pencil sku3476. Bottle ", False), ("quick", True),
                          (" and large wireless", False)]),
             (4, "_source", [('with","category":"toys","price":347.34,"', False), ("quantity", True),
                             ('":170,"rating":2.5', False)])]


# --- The parts --------------------------------------------------------------------------------------------
def frame(name, children, back=None, overlays=(), hints=False, place="Search", width=967):
    return shell(name, Shell(place, opened=OPENED, enabled=READER, back=back, hints=hints),
                 content(children, width=width), actions=[], overlays=overlays)


def header(sub="demo · 500 documents · the analyzer is the analysis screen's, standard"):
    return col("page", [text("Search", 20, t.FG, "SemiBold", letterSpacing=-0.2), text(sub, 13, t.MUTED_FG)],
               gap=6, sizingH="fill")


def pressed(node):
    """A popover button while its popover is open."""
    node["props"]["fill"] = t.ACCENT
    return node


SETTINGS = {
    "Parser": ("Parser", "settings-2"),
    "Like": ("More like this", "settings-2"),
    "Scoring": ("BM25", "arrow-down-wide-narrow"),
    "Fields": ("36 fields per hit", "columns-3"),
}


def settings_buttons(names=("Parser", "Scoring", "Fields"), open_=None, labels=None):
    out = []
    for name in names:
        label, glyph = SETTINGS[name]
        if labels and name in labels:
            label = labels[name]
        b = button(label, "outline", True, glyph)
        out.append(pressed(b) if name == open_ else b)
    return out


def query_bar(mode="Classic", field="title", line=LINE, placeholder=False, error=False, mode_w=150,
              field_label="Default field"):
    """The mode, the field and the line; Enter searches."""
    parts = [select(mode, mode_w)]
    if field is not None:
        parts.append(row("field", [text(field_label, 12, t.MUTED_FG), select(field, 140)], gap=8))
    parts += [input_field(line, placeholder=placeholder, lead="search", error=error),
              button("Search", "primary", False)]
    return row("query", parts, gap=10, sizingH="fill")


def options_bar(toggles, settings, note=None):
    parts = list(toggles) + [push()]
    if note:
        parts.append(text(note, 12, t.MUTED_FG))
    return row("options", parts + list(settings), gap=10, sizingH="fill")


def labelled_switch(label, on):
    return row(f"toggle/{label}", [switch(on), text(label, 12, t.MUTED_FG)], gap=6)


def classic_toggles(operator="OR", exact=False, highlights="The field's terms"):
    return [segmented(["OR", "AND"], operator), labelled_switch("Exact count", exact),
            row("highlights", [text("Highlights", 12, t.MUTED_FG), select(highlights, 170)], gap=8)]


def query_block(bar, options, error=None):
    parts = [bar, options]
    if error:
        parts.insert(1, row("error", [icon("alert-circle", 13, t.RED), text(error, 12, t.RED)], gap=6))
    return col("query", parts, gap=10, sizingH="fill")


HIT_COLUMNS_W = LIST_W - 24


def hit_columns(sorted_by=False):
    rest = HIT_COLUMNS_W - 34 - 48 - 64 - 12
    cols = [("#", 34, "max"), ("Doc", 48, "max"), ("Score", 64, "max"), ("", 12, "min")]
    if sorted_by:
        cols.append(("Sorted by", 80, "min"))
        rest -= 80
    cols.append(("Matches", rest, "min"))
    return cols


def match_cell(fields, width_chars=64, source=False):
    """The first passage of each field that matches, its name before it."""
    nodes = []
    if source:
        nodes.append(icon("diamond", 11, t.FG))
    left = width_chars
    for name, parts in fields:
        if left <= 8:
            break
        nodes.append(text(name + ":", 12, t.FAINT_FG))
        shown = cut_parts(parts, left - len(name) - 2)
        nodes.append(marked(shown, 12, t.MUTED_FG, name="passage"))
        left -= sum(len(s) for s, _ in shown) + len(name) + 3
    return row("matches", nodes, gap=5, clip=True, sizingH="fill")


def hits_table(rows, selected, focus=True, sorted_by=None, height=PANES_H - 36, scroll=None, tail=None,
               columns=None, offset=0, pinned=None, width=LIST_W):
    columns = columns or hit_columns(sorted_by is not None)
    items = []
    for i, (doc, score, cells) in enumerate(rows):
        st = ("selected" if focus else "unfocused") if doc == selected else "normal"
        mark = icon("pin", 11, t.FG) if doc == pinned else text("", 12)
        lead = [text(str(offset + i + 1), 12, t.FAINT_FG), text(num(doc), 12, t.FG),
                text(f"{score:.4f}" if score is not None else "—", 12, t.MUTED_FG), mark]
        if sorted_by is not None:
            lead.append(text(sorted_by[i], 12, t.FG))
        items.append(table_row(lead + [cells], columns, st, padding=7))
    if tail:
        items.append(table_row([text("", 12)] * (len(columns) - 1) + [row("tail", [spinner(12), text(tail, 12)],
                                                                         gap=6)], columns, padding=7))
    return table("hits", table_header(columns, 8), items, width=width, height=height, scroll=scroll, focus=focus)


def hits_foot(total, took, more=None):
    parts = [caption(f"{total} in {took} ms")]
    if more:
        parts += [push(), caption(more)]
    return row("foot", parts, gap=8, sizingH="fill")


def hits_pane(table_node, foot):
    return col("hits", [table_node, foot], gap=10, width=LIST_W, sizingH="fixed")


def hit_head(doc, words, actions=None, deleted=False):
    title = [text(f"Document {doc}", 16, t.FG, "SemiBold")]
    if deleted:
        title.append(badge("deleted", "warning"))
    if actions is None:
        actions = [button("Open", "outline", True, "file-text"), button("Go to", "ghost", True, "chevron-down")]
    lines = [row("name", title + [push()] + actions, gap=6, sizingH="fill"), text(words, 12, t.MUTED_FG)]
    return col("head", lines, gap=6, sizingH="fill")


def hit_actions(explain=True, view=True):
    """What the hit leads to besides its document: every match of a value, the score, the like."""
    parts = []
    if view:
        parts.append(button("View matches", "outline", True, "eye"))
    if explain:
        parts.append(button("Explain", "outline", True, "sigma"))
    parts.append(button("Like this", "ghost", True, "copy"))
    return row("actions", parts, gap=6)


def highlight_block(name, source, passages):
    lines = [row("head", [text(name, 13, t.FG, "SemiBold"), text(f"offsets from {source}", 12, t.MUTED_FG)],
                 gap=8)]
    for index, parts in passages:
        lines.append(row("passage", [text(f"[{index}]", 12, t.FAINT_FG), marked(parts, 12, t.FG)], gap=8,
                         sizingH="fill", crossAlign="min"))
    return col(f"highlight/{name}", lines, gap=6, sizingH="fill")


def query_props(parsed, rewritten, more=()):
    rows = [prop("Parsed", parsed), prop("Rewritten", rewritten)] + [prop(a, b) for a, b in more]
    return col("props", rows, gap=4, sizingH="fill")


def details(children, height=PANES_H):
    return col("details", children, gap=12, width=DETAILS_W, sizingH="fixed", height=height, sizingV="fixed",
               clip=True)


def panes(left, right, height=PANES_H):
    return row("split", [left, divider(), right], gap=24, sizingH="fill", height=height, sizingV="fixed",
               crossAlign="min")


def classic_rows(width_chars=64):
    return [(doc, score, match_cell(fields, width_chars)) for doc, score, fields in HITS]


def hit_223_details():
    title, body = HITS[0][2]
    return details([
        hit_head(223, "hit 1 of 10 · score 2.8514"),
        hit_actions(),
        rule(), section("Highlights", "the field's terms"),
        highlight_block("title", "analysis", [(0, title[1])]),
        highlight_block("body", "postings and term vectors", [(0, body[1])]),
        rule(), section("Query"),
        query_props("+title:lamp +body:qu*", "+title:lamp +body:qu*", [("Similarity", "BM25, Lucene's default")])])


# --- The frames -------------------------------------------------------------------------------------------
def base(theme="zinc-dark", name="Search", open_=None, overlays=(), hints=False, right=None):
    t.use(theme)
    bar = query_block(query_bar(), options_bar(classic_toggles(), settings_buttons(open_=open_)))
    table_node = hits_table(classic_rows(), 223, focus=open_ is None)
    left = hits_pane(table_node, hits_foot("10 hits", 20, "all fetched"))
    return frame(name, [header(), bar, panes(left, right or hit_223_details())], overlays=overlays, hints=hints)


def search(theme="zinc-dark", name="Search"):
    """title:lamp AND body:qu*, ten hits, the first selected: its highlights, the actions, the query."""
    return base(theme, name)


def search_hints():
    """Ctrl held: the keys of the screen on what they do."""
    return base(name="Search — Ctrl held", hints=True)


# The settings' popovers, each below its button at the options' row.
OPTIONS_Y = TOP + 44 + 24 + 36 + 10 + 34 + 6


def form_row(label, control, note=None):
    lead = [text(label, 13, t.FG)]
    if note:
        lead.append(text(note, 12, t.MUTED_FG))
    return row(label, [col("label", lead, gap=2, sizingH="fill"), control], sizingH="fill", gap=16)


def popover(title, description, rows, width=420):
    actions = row("actions", [push(), button("Cancel", "ghost", True), button("Apply", small=True)], gap=8,
                  sizingH="fill")
    head = col("heading", [text(title, 14, t.FG, "SemiBold"), text(description, 12, t.MUTED_FG)], gap=2,
               padding=[0, 0, 4, 0])
    return popup(title, [head] + rows + [rule(), actions], width=width, gap=10, padding=16)


def search_parser():
    """The parser's options: Lucene's defaults, the date resolution and its locale and zone, a date field's own."""
    rows = [form_row("Phrase slop", input_field("0", width=80)),
            form_row("Fuzzy edits", segmented(["0", "1", "2"], "2")),
            form_row("Fuzzy prefix", input_field("0", width=80)),
            form_row("Leading wildcard", switch(False), "*ing reads every term of the field"),
            form_row("Position increments", switch(True)),
            form_row("Split on whitespace", switch(False)),
            rule(),
            form_row("Date resolution", select("Day", 150)),
            form_row("Locale, time zone", row("lz", [input_field("en-US", width=90), input_field("UTC", width=90)],
                                              gap=8)),
            form_row("updated", select("Hour", 150), "per field"),
            caption("+ a field's own resolution")]
    pop = popover("Parser", "How the query line is read, in classic syntax.", rows)
    x = LEFT + 967 - 420 - 270
    return base(name="Search — parser", open_="Parser", overlays=[floating(pop, x, OPTIONS_Y)])


def sort_level(n, target, field, read_as, value, missing, order):
    head = row("head", [text(n, 12, t.MUTED_FG, "SemiBold"), push(), outline_icon("x")], sizingH="fill")
    grid = col("grid", [
        row("a", [select(target, 110), select(field, 140), segmented(["↑", "↓"], order)], gap=8),
        row("b", [text("Read as", 12, t.MUTED_FG), select(read_as, 104), text("Value", 12, t.MUTED_FG),
                  select(value, 84), text("Missing", 12, t.MUTED_FG), select(missing, 116)], gap=6)], gap=8)
    return col(f"level/{n}", [head, grid], gap=8, sizingH="fill", padding=10, cornerRadius=8, fill=t.MUTED)


def search_scoring():
    """The similarity with its k1 and b, and two sort levels: price as double, descending; then tags."""
    rows = [form_row("Similarity", segmented(["BM25", "Classic", "Boolean"], "BM25")),
            form_row("k1, b", row("kb", [input_field("1.20", width=72), input_field("0.75", width=72)], gap=8),
                     "term saturation, length normalization"),
            rule(),
            text("Sort", 13, t.FG, "SemiBold"),
            sort_level("Sort by", "Field", "price", "Double", "Min", "Lucene's", "↓"),
            sort_level("Then by", "Field", "tags", "String", "Max", "Last", "↑"),
            caption("Two levels at most; without one, the hits come by score.")]
    pop = popover("Similarity and sort", "How the hits are scored and in what order.", rows, width=520)
    x = LEFT + 967 - 520 - 140
    labels = {"Scoring": "BM25 · price ↓ · tags MAX last"}
    t.use("zinc-dark")
    bar = query_block(query_bar(), options_bar(classic_toggles(), settings_buttons(open_="Scoring",
                                                                                     labels=labels)))
    sorted_rows = [(51, None, match_cell([("title", [("Desk ", False), ("lamp", True), (" with steel", False)]),
                                          ("body", [("Classic ", False), ("quick", True), (" lamp", False)])], 50)),
                   (466, None, match_cell([("title", [("Lamp", True), (" for office", False)])], 50))]
    table_node = hits_table(sorted_rows, 51, focus=False, sorted_by=["495.49 · eco", "489.12 · –"])
    left = hits_pane(table_node, hits_foot("10 hits", 21, "sorted by price ↓, then tags"))
    return frame("Search — scoring", [header(), bar, panes(left, hit_223_details())],
                 overlays=[floating(pop, x, OPTIONS_Y)])


def search_hit_fields():
    """The stored fields per hit: which a hit shows when nothing is highlighted, and which a regex scans."""
    names = ["id", "title", "title_key", "body", "keywords", "labels", "tagged", "category", "tags",
             "binary_key", "price", "quantity"]
    checks = [row(n, [checkbox(n in ("id", "title", "price")), text(n, 13, t.FG)], gap=8, width=124,
                  sizingH="fixed") for n in names]
    grid = col("grid", [row(f"r{i}", checks[i:i + 3], gap=8) for i in range(0, len(checks), 3)], gap=8)
    rows = [row("quick", [button("All", "ghost", True), button("None", "ghost", True), push(),
                          caption("3 of 36")], gap=6, sizingH="fill"),
            grid, caption("… and 24 more, below")]
    pop = popover("Stored fields per hit", "What a hit shows when it has no highlights.", rows, width=420)
    x = LEFT + 967 - 420
    return base(name="Search — hit fields", open_="Fields", overlays=[floating(pop, x, OPTIONS_Y)])


def search_like():
    """More like document 223, with Lucene's limits: its terms by score, the source marked first."""
    t.use("zinc-dark")
    bar = query_block(query_bar("More like document", None, "223", mode_w=190),
                      options_bar([labelled_switch("Exact count", False),
                                   row("highlights", [text("Highlights", 12, t.MUTED_FG),
                                                      select("The field's terms", 170)], gap=8)],
                                  settings_buttons(("Like", "Scoring", "Fields"),
                                                   labels={"Like": "6 fields · tf ≥ 2 · df ≥ 5 · 25 terms"})))
    rows = [(doc, score, match_cell([(f, parts)], 64, source=doc == 223)) for doc, score, f, parts in LIKE_HITS]
    table_node = hits_table(rows, 223, focus=True, tail="Loading more…", scroll=(0.0, 0.08))
    left = hits_pane(table_node, hits_foot("485 hits", 18, "the first 100 fetched; more at the end"))
    columns = [("Term", 96, "min"), ("Field", 64, "min"), ("tf", 30, "max"), ("df", 40, "max"),
               ("Score", DETAILS_W - 24 - 96 - 64 - 30 - 40, "max")]
    items = [table_row([text(term, 12, t.FG), text(f, 12, t.MUTED_FG), text(str(tf), 12, t.MUTED_FG),
                        text(str(df), 12, t.MUTED_FG), text(f"{score:.4f}", 12, t.MUTED_FG)], columns, padding=5)
             for f, term, tf, df, score in LIKE_TERMS]
    right = details([
        hit_head(223, "hit 1 of 485 · the source, ◆"),
        hit_actions(),
        rule(), section("Terms of document 223", "25 at most, best first"),
        table("terms", table_header(columns, 7), items, width=DETAILS_W),
        caption("From body's term vector; title and tagged analyzed from their stored text.")])
    return frame("Search — more like this", [header(), bar, panes(left, right)])


def explain_rows():
    out = []
    for depth, match, value, desc in EXPLAIN_223:
        lead = [icon("chevron-down" if depth < 4 and desc.endswith(":") else "dot", 12, t.FAINT_FG)]
        line = row("node", lead + [text(value, 12, t.FG if match else t.RED, "SemiBold"),
                                   text(desc, 12, t.MUTED_FG)], gap=6, padding=[0, 0, 0, depth * 14],
                   sizingH="fill", clip=True)
        out.append(line)
    return out


def search_explain():
    """Document 223 explained: BM25's sum, idf and tf, and the prefix clause's constant score."""
    right = details([
        hit_head(223, "hit 1 of 10 · score 2.8514"),
        hit_actions(explain=False),
        rule(), section("Explanation", "matches · 2.8514276", [button("Close", "ghost", True, "x")]),
        col("tree", explain_rows(), gap=5, sizingH="fill")])
    return base(name="Search — explain", right=right)


def search_explaining():
    right = details([
        hit_head(223, "hit 1 of 10 · score 2.8514"), hit_actions(explain=False),
        rule(), row("job", [spinner(14), text("Explaining document 223…", 13, t.FG), push(),
                            button("Cancel", "ghost", True)], gap=8, sizingH="fill")])
    return base(name="Search — explaining", right=right)


# --- An explanation pinned and compared (SE-14) ----------------------------------------------------------
# Document 344 for the same query: title:lamp scores less, body:qu* alike.
EXPLAIN_344 = [
    (0, True, "2.6397614", "sum of:"),
    (1, True, "1.6397614", "weight(title:lamp in 44) [BM25Similarity], result of:"),
    (1, True, "1.0", "body:qu*"),
]
# Document 12, asked for by its id: it doesn't match title:lamp.
EXPLAIN_12 = [
    (0, False, "0.0", "Failure to meet condition(s) of required/prohibited clause(s)"),
    (1, False, "0.0", "no match on required clause (title:lamp)"),
    (1, True, "1.0", "body:qu*"),
]
FOLDED_223 = [node for node in EXPLAIN_223 if node[0] <= 1]


def tree_rows(nodes):
    """A tree folded to its clauses: a chevron where a node has parts."""
    out = []
    for depth, match, value, desc in nodes:
        lead = [icon("chevron-down" if depth == 0 else ("chevron-right" if "result of" in desc else "dot"), 12,
                     t.FAINT_FG)]
        out.append(row("node", lead + [text(value, 12, t.FG if match else t.RED, "SemiBold"),
                                       text(desc, 12, t.MUTED_FG)], gap=6, padding=[0, 0, 0, depth * 14],
                       sizingH="fill", clip=True))
    return out


def tree_block(title, nodes):
    return col(f"tree/{title}", [text(title, 12, t.MUTED_FG, "SemiBold")] + tree_rows(nodes), gap=5,
               sizingH="fill", clip=True)


def clause_table(rows, pinned, shown, width):
    """The clauses compared: the clause, both values and the difference; a value missing is a dash in amber."""
    columns = [("Clause", width - 24 - 3 * 76, "min"), (f"Doc {pinned}", 76, "max"), (f"Doc {shown}", 76, "max"),
               ("Δ", 76, "max")]
    items = []
    for clause, p, s_, d in rows:
        cell = lambda v: text(v, 12, t.FG) if v else text("–", 12, t.AMBER, "SemiBold")
        items.append(table_row([mono(clause, 12, t.FG), cell(p), cell(s_), text(d, 12, t.MUTED_FG)], columns,
                               padding=6))
    return table("clauses", table_header(columns, 7), items, width=width)


def compare_section(pinned, shown, scores, rows, trees, width, side_by_side):
    head = section(f"Compared with Doc {pinned}", None,
                   [icon_button("pin-off")])
    p_score, s_score, diff = scores
    numbers = row("scores", [col("pinned", [text(f"Doc {pinned}", 12, t.MUTED_FG), text(p_score, 15, t.FG, "SemiBold")],
                                 gap=2),
                             col("shown", [text(f"Doc {shown}", 12, t.MUTED_FG), text(s_score, 15, t.FG, "SemiBold")],
                                 gap=2),
                             col("diff", [text("Δ", 12, t.MUTED_FG), text(diff, 15, t.FG, "SemiBold")], gap=2)],
                  gap=28)
    left, right = tree_block(f"Pinned · Doc {pinned}", trees[0]), tree_block(f"Shown · Doc {shown}", trees[1])
    both = (row("trees", [left, divider(), right], gap=16, sizingH="fill", crossAlign="min") if side_by_side
            else col("trees", [left, rule(), right], gap=12, sizingH="fill"))
    return col("compare", [head, numbers, clause_table(rows, pinned, shown, width), both], gap=12,
               sizingH="fill")


def search_explain_pinned():
    """Document 223 explained and pinned: the pin in its row and the explanation's head, Unpin beside it."""
    t.use("zinc-dark")
    bar = query_block(query_bar(), options_bar(classic_toggles(), settings_buttons()))
    table_node = hits_table(classic_rows(), 223, pinned=223)
    left = hits_pane(table_node, hits_foot("10 hits", 20, "all fetched"))
    right = details([
        hit_head(223, "hit 1 of 10 · score 2.8514"),
        hit_actions(explain=False),
        rule(), section("Explanation", "matches · 2.8514276 · pinned", [icon_button("pin-off")]),
        text("Explain another hit to compare it with this one (Ctrl+X).", 12, t.MUTED_FG),
        col("tree", tree_rows(FOLDED_223), gap=5, sizingH="fill")])
    return frame("Search — explanation pinned", [header(), bar, panes(left, right)])


def search_explain_compare():
    """Hit 344 explained beside the pinned 223, the details pane dragged wide: the trees side by side."""
    t.use("zinc-dark")
    wide = 600
    narrow = 967 - 24 - 1 - 24 - wide
    bar = query_block(query_bar(), options_bar(classic_toggles(), settings_buttons()))
    columns = [("#", 30, "max"), ("Doc", 44, "max"), ("Score", 60, "max"), ("", 14, "min"),
               ("Matches", narrow - 24 - 30 - 44 - 60 - 14, "min")]
    rows = [(doc, score, match_cell(fields, 22)) for doc, score, fields in HITS]
    table_node = hits_table(rows, 344, focus=False, pinned=223, columns=columns, width=narrow)
    left = col("hits", [table_node, hits_foot("10 hits", 20)], gap=10, width=narrow, sizingH="fixed")
    compare = compare_section(223, 344, ("2.8514276", "2.6397614", "+0.2116662"),
                              [("title:lamp", "1.8514276", "1.6397614", "+0.2116662"), ("body:qu*", "1.0", "1.0", "0")],
                              (FOLDED_223, EXPLAIN_344), wide, True)
    right = col("details", [hit_head(344, "hit 2 of 10 · score 2.6398"), hit_actions(explain=False), rule(), compare],
                gap=12, width=wide, sizingH="fixed", height=PANES_H, sizingV="fixed", clip=True)
    return frame("Search — explanations compared", [header(), bar, panes(left, right)])


def search_explain_compare_compact():
    """Document 12, asked for by its id, against the pinned 223 in the usual details pane: the trees stacked,
    title:lamp a clause of the pinned one only."""
    t.use("zinc-dark")
    bar = query_block(query_bar(), options_bar(classic_toggles(), settings_buttons()))
    table_node = hits_table(classic_rows(), 223, focus=False, pinned=223)
    left = hits_pane(table_node, hits_foot("10 hits", 20, "all fetched"))
    compare = compare_section(223, 12, ("2.8514276", "0.0", "+2.8514276"),
                              [("title:lamp", "1.8514276", None, "+1.8514276"), ("body:qu*", "1.0", "1.0", "0")],
                              (FOLDED_223, EXPLAIN_12), DETAILS_W, False)
    right = details([section("Doc 12", None), text("Not a hit: it doesn't match the query.", 13, t.FG), rule(),
                     compare])
    return frame("Search — explanations compared, stacked", [header(), bar, panes(left, right)])


# --- Why a document doesn't match (SE-15) -----------------------------------------------------------------
# Document 12, asked for by its id, doesn't match title:lamp AND body:qu*: its title holds lamps.
EXPLAIN_12_WHY = [
    (0, False, "0.0", "Failure to meet condition(s) of required/prohibited clause(s)"),
    (1, False, "0.0", "no match on required clause (title:lamp)"),
    (1, True, "1.0", "body:qu*"),
]


def why_hint(message, jump=None, checked=True):
    """A hint: a warning's icon, or an info's for what wasn't checked, its words wrapped, and the link to where it
    leads."""
    glyph = icon("alert-triangle", 13, t.AMBER) if checked else icon("info", 13, t.MUTED_FG)
    parts = [col("lead", [glyph], padding=[3, 0, 0, 0]), wrapped(message, 12, t.FG)]
    if jump:
        parts.append(button(jump[0], "ghost", True, jump[1]))
    return row("hint", parts, gap=8, sizingH="fill", crossAlign="min")


def why_section(hints=(), running=None, note=None):
    """Why not: the hints, or the look while it runs with Cancel, or that none was found."""
    body = [why_hint(*hint) for hint in hints]
    if running:
        body.append(row("job", [spinner(13), text(running, 12, t.MUTED_FG), push(), button("Cancel", "ghost", True)],
                        gap=8, sizingH="fill"))
    if note:
        body.append(wrapped(note, 12, t.MUTED_FG))
    return col("why", [section("Why not")] + body, gap=8, sizingH="fill")


def why_details(why, explain=EXPLAIN_12_WHY):
    return details([section("Doc 12", None), text("Not a hit: it doesn't match the query.", 13, t.FG), why, rule(),
                    section("Explanation", "doesn't match · 0.0", [icon_button("pin")]),
                    col("tree", tree_rows(explain), gap=5, sizingH="fill")])


def why_frame(name, why, explain=EXPLAIN_12_WHY, line=LINE):
    t.use("zinc-dark")
    bar = query_block(query_bar(line=line), options_bar(classic_toggles(), settings_buttons()))
    table_node = hits_table(classic_rows(), 223, focus=False)
    left = hits_pane(table_node, hits_foot("10 hits", 20, "all fetched"))
    return frame(name, [header(), bar, panes(left, why_details(why, explain))])


def search_explain_why_not():
    """Document 12 doesn't match: its title holds lamps, not lamp; Document shows its title."""
    return why_frame("Search — why not", why_section([
        ("The document has lamps in title, not lamp: the stemming may differ.", ("Document", "file-text"))]))


def search_explain_why_not_checking():
    """The look for why while it rebuilds the document's terms, with Cancel."""
    return why_frame("Search — why not, looking", why_section(
        running="Rebuilding the document's terms: 12,288 of 48,113…"))


def search_explain_why_not_nowhere():
    """title:lampshade AND body:qu*: no document has lampshade, Terms shows its neighbours; body's terms not checked."""
    explain = [(0, False, "0.0", "Failure to meet condition(s) of required/prohibited clause(s)"),
               (1, False, "0.0", "no match on required clause (title:lampshade)"),
               (1, True, "1.0", "body:qu*")]
    return why_frame("Search — why not, a term in no document", why_section([
        ("No document has lampshade in title: the index may be analyzed otherwise.", ("Terms", "list")),
        ("The document's terms in body weren't checked: 1,482,113 terms to go through.", None, False)]),
        explain, "title:lampshade AND body:qu*")


def search_docvalues():
    """category's doc values, kitchen: 80 documents, which score alike."""
    t.use("zinc-dark")
    bar = query_block(query_bar("Doc values", "category", "kitchen", field_label="Field"),
                      options_bar([labelled_switch("Exact count", True), text("sorted · text", 12, t.MUTED_FG)],
                                  settings_buttons(("Scoring", "Fields"),
                                                   labels={"Fields": "id, title"})))
    columns = hit_columns()
    rows = [(doc, 1.0, row("fields", [text("title:", 12, t.FAINT_FG), text(title, 12, t.MUTED_FG)], gap=5))
            for doc, title in DV_HITS]
    left = hits_pane(hits_table(rows, 12, columns=columns), hits_foot("80 hits", 2, "all fetched"))
    right = details([
        hit_head(12, "hit 1 of 80 · score 1.0"),
        hit_actions(explain=True, view=False),
        rule(), section("Stored", "id, title"),
        col("props", [prop("id", "doc-0012"), prop("title", "With small red")], gap=4),
        rule(), section("Query"),
        query_props("category:[[6b 69 74 63 68 65 6e] TO [6b 69 74 63 68 65 6e]]", "the same"),
        rule(),
        wrapped("One value, several, a range or a prefix: kitchen   \"new york\" boston   [a TO c}   kit*. "
                "A document matches if any of its values does.", 12, t.MUTED_FG)])
    return frame("Search — doc values", [header(), bar, panes(left, right)])


def search_knn():
    """The 10 nearest to document 42's embedding, and the recall check over 100 sampled targets."""
    t.use("zinc-dark")
    line = query_bar("Nearest vectors", "embedding", "42", field_label="Field")
    second = row("knn", [text("Filter", 12, t.MUTED_FG),
                         input_field("category:kitchen  (classic syntax, optional)", placeholder=True),
                         text("k", 12, t.MUTED_FG), input_field("10", width=64), labelled_switch("Exact", False)],
                 gap=10, sizingH="fill")
    opts = options_bar([segmented(["OR", "AND"], "OR"), text("embedding · 8d float32, cosine", 12, t.MUTED_FG)],
                       [button("Check recall", "outline", True, "target")] + settings_buttons(("Parser", "Fields")))
    bar = col("query", [line, second, opts], gap=10, sizingH="fill")
    rows = [(doc, score, row("fields", [text("title:", 12, t.FAINT_FG), text(title, 12, t.MUTED_FG)], gap=5))
            for doc, score, title in KNN_HITS]
    left = hits_pane(hits_table(rows, 42, focus=False, height=PANES_H - 36 - 42),
                     hits_foot("10 hits", 6, "approximate, the graph"))
    columns = [("Target", 70, "max"), ("", 12, "min"), ("Recall", 60, "max"), ("", 12, "min"),
               ("Missed", DETAILS_W - 24 - 70 - 12 - 60 - 12, "min")]
    items = [table_row([text(num(d), 12, t.FG), text("", 12), text("1.00", 12, t.MUTED_FG), text("", 12),
                        text("–", 12, t.FAINT_FG)], columns, "selected" if d == 3 else "normal", padding=5)
             for d in (3, 8, 13, 18, 23, 28)]
    right = details([
        section("Recall check", "k 10 · 100 targets", [button("Close", "ghost", True, "x")]),
        col("props", [prop("Recall", "1.000 mean, 1.00 lowest"), prop("Perfect", "100 of 100 targets"),
                      prop("Score drift", "0.0 mean, 0.0 most")], gap=4),
        caption("The approximate search found every one of the exact nearest documents."),
        table("recall", table_header(columns, 7), items, width=DETAILS_W),
        caption("Worst first; Enter on a target searches its nearest.")], height=PANES_H - 42)
    return frame("Search — nearest", [header(), bar, panes(left, right, PANES_H - 42)])


def search_regex():
    """qu\\w+ over the stored values: 1 603 values in 486 documents, as a window that scrolls on its own."""
    t.use("zinc-dark")
    bar = query_block(query_bar("Regex over stored values", None, "qu\\w+", mode_w=220),
                      options_bar([labelled_switch("Ignore case", False), labelled_switch("Deleted too", False)],
                                  settings_buttons(("Fields",), labels={"Fields": "all fields"})))
    columns = [("Doc", 48, "max"), ("", 12, "min"), ("Field", 84, "min"),
               ("Value", HIT_COLUMNS_W - 48 - 12 - 84, "min")]
    items = []
    for i, (doc, field, parts) in enumerate(SCAN_HITS):
        st = "selected" if i == 0 else "normal"
        items.append(table_row([text(num(doc), 12, t.FG), text("", 12), text(field, 12, t.MUTED_FG),
                                marked(cut_parts(parts, 54), 12, t.MUTED_FG)], columns, st, padding=7))
    table_node = table("scan", table_header(columns, 8), items, width=LIST_W, height=PANES_H - 36,
                       scroll=(0.0, 0.03), focus=True)
    left = hits_pane(table_node, hits_foot("1 603 values in 486 documents", 47, "every document read"))
    right = details([
        hit_head(1, "_source[0] · 219 bytes · 1 match", actions=[button("Open", "outline", True, "file-text")]),
        row("actions", [button("View matches", "outline", True, "eye")], gap=6),
        rule(), section("Match"),
        marked(cut_parts(SCAN_HITS[0][2], 60), 12, t.FG),
        rule(), section("Scan"),
        col("props", [prop("Read", "500 documents"), prop("Matched", "486 documents, 1 603 values"),
                      prop("Took", "47 ms")], gap=4),
        rule(),
        wrapped("A Java regular expression, found anywhere in each stored text value and in each binary value "
                "that is UTF-8: sku\\d{4}   (?i)lamp   \"name\":\\s*\"[^\"]*\"", 12, t.MUTED_FG)])
    return frame("Search — regex", [header(), bar, panes(left, right)])


def search_scanning():
    """The regex scan while it reads: its hits as they come, how far it is, Cancel."""
    t.use("zinc-dark")
    bar = query_block(query_bar("Regex over stored values", None, "qu\\w+", mode_w=220),
                      options_bar([labelled_switch("Ignore case", False), labelled_switch("Deleted too", False)],
                                  settings_buttons(("Fields",), labels={"Fields": "all fields"})))
    from ui import job_row
    job = job_row("Scanning stored values", 0.42, "210 of 500 documents · 688 values", width=967)
    columns = [("Doc", 48, "max"), ("", 12, "min"), ("Field", 84, "min"),
               ("Value", HIT_COLUMNS_W - 48 - 12 - 84, "min")]
    items = [table_row([text(num(doc), 12, t.FG), text("", 12), text(field, 12, t.MUTED_FG),
                        marked(cut_parts(parts, 54), 12, t.MUTED_FG)], columns,
                       "selected" if i == 0 else "normal", padding=7) for i, (doc, field, parts) in
             enumerate(SCAN_HITS[:6])]
    left = hits_pane(table("scan", table_header(columns, 8), items, width=LIST_W, height=PANES_H - 36 - 60),
                     hits_foot("688 values so far", 20))
    right = details([hit_head(1, "_source[0] · 219 bytes · 1 match",
                              actions=[button("Open", "outline", True, "file-text")])], height=PANES_H - 60)
    return frame("Search — scanning", [header(), bar, job, panes(left, right, PANES_H - 60)])


def search_go_to():
    """The hit's Go to menu: its document with its matches, the documents of all hits as a filter, with the
    deleted ones too; the more like it; the nearest is for a vector field."""
    items = [("file-text", "Document 223", "Enter", None), ("list-filter", "The 10 hits as the documents' filter",
                                                            None, None),
             ("list-filter", "The same, deleted documents too", None, None),
             ("copy", "Documents like 223", None, None),
             ("target", "Documents nearest to 223", None, "a vector field's search")]
    nodes = []
    for glyph, does, key, why in items:
        color = t.FAINT_FG if why else t.FG
        line = [icon(glyph, 14, t.FAINT_FG if why else t.MUTED_FG), text(does, 13, color), push()]
        if why:
            line.append(text(why, 12, t.FAINT_FG))
        elif key:
            line.append(text(key, 12, t.FAINT_FG))
        props = {"fill": t.ACCENT} if not nodes else {}
        nodes.append(row("item", line, gap=10, sizingH="fill", padding=[7, 10, 7, 10], cornerRadius=t.RADIUS,
                         **props))
    menu = popup("go-to", nodes, width=320, gap=2, padding=6)
    x = LEFT + 967 - 320
    y = TOP + 44 + 24 + 36 + 10 + 34 + 24 + 32 + 4
    return base(name="Search — go to", overlays=[floating(menu, x, y)])


# --- On the documents screen ---------------------------------------------------------------------------------
HIT_FIELDS = [
    (0, "id", "I--S----", None, "doc-0223", False),
    (1, "title", "IN-S----", 2, "Red lamp", False),
    (3, "body", "IN-SV---", 47, "Fox budget señor a xl sku9712. Waterproof is dog…", False),
    (6, "tagged", "INPSV---", 12, "A durable knife a black small shirt volt and sku9771.", False),
    (7, "category", "I----D--", None, "dv: home", False),
    (10, "price", "---S-DT-", None, "97.57", False),
    (11, "quantity", "---S-DT-", None, "832", False),
]


def search_on_documents():
    """Enter on hit 1: document 223 with the fields that match marked, title's match in its value, and the
    walk through the hits; Back returns to the search where it was."""
    t.use("zinc-dark")
    walk = [button("Previous", "outline", True, "chevron-left"), button("Next", "outline", True, "chevron-right")]
    hit = strip("search", "title:lamp AND body:qu*", "a search hit · matches in 2 fields", walk)
    value = col("value", [marked([("Red ", False), ("lamp", True)], 12, t.FG),
                          row("foot", [text("", 12), push(), button("View", "outline", True, "eye")], gap=8,
                              sizingH="fill")], gap=8, sizingH="fill", padding=[10, 12, 10, 12], cornerRadius=8,
                fill=t.CARD, stroke=t.BORDER, strokeWeight=1, strokeAlign="inside")
    right = col("details", [
        field_head("title", "indexed, norm, stored",
                   [("Flags", "IN-S----"), ("Indexed", "positions"), ("Norm", "2 → length 2")]),
        rule(), section("Matches", "1 in 1 value · offsets from analysis"),
        rule(), section("Stored", "1 value · string"), value], gap=12, width=DETAILS_W, sizingH="fixed")
    left = fields_pane(HIT_FIELDS, "title", True, height=572 - 28 - 10 - 44, scroll=None)
    # the matching fields' names in amber, as the TUI marks them
    from documents import fields_table
    left["children"][0] = fields_table(HIT_FIELDS, "title", True, height=572 - 28 - 10 - 44, scroll=None,
                                       matched=("title", "body"))
    return frame("Search — on the documents", [doc_header(223, "of 0–499 · segment _1, 23 of 200–399 · matches in 2",
                                                          segment="_1"), hit,
                                               doc_split(left, right, 572 - 44)], back="Search",
                 place="Documents")


def search_filter_on_documents():
    """The hits as the documents' filter: document 93 of the ten, ← and → step through them."""
    t.use("zinc-dark")
    chip = strip("list-filter", "title:lamp AND body:qu*", "1 of 10 · ← and → step through them",
                 [button("Clear", "ghost", True, "filter-x")])
    rows = [(0, "id", "I--S----", None, "doc-0093", False), (1, "title", "IN-S----", 4, "The lamp of budget", False),
            (3, "body", "IN-SV---", 45, "A chair quick wooden backpack the the a pencil…", False),
            (7, "category", "I----D--", None, "dv: garden", False), (10, "price", "---S-DT-", None, "57.42", False)]
    from documents import fields_table
    left = fields_pane(rows, "title", True, height=572 - 28 - 10 - 44, scroll=None)
    left["children"][0] = fields_table(rows, "title", True, height=572 - 28 - 10 - 44, scroll=None)
    right = col("details", [field_head("title", "indexed, norm, stored",
                                       [("Flags", "IN-S----"), ("Indexed", "positions"), ("Norm", "4 → length 4")]),
                            rule(), section("Stored", "1 value · string"),
                            col("v", [text("The lamp of budget", 12, t.FG)], padding=[10, 12, 10, 12],
                                cornerRadius=8, fill=t.CARD, stroke=t.BORDER, strokeWeight=1, strokeAlign="inside",
                                sizingH="fill")], gap=12, width=DETAILS_W, sizingH="fixed")
    return frame("Search — filter on the documents",
                 [doc_header(93, "of 0–499 · segment _0, 93 of 0–199", filtered=True), chip,
                  doc_split(left, right, 572 - 44)], back="Search", place="Documents")


# --- States and compact ----------------------------------------------------------------------------------
def state_box(title, node, width, height):
    body = col("body", [node], sizingH="fill", height=height, sizingV="fixed", crossAlign="center",
               mainAlign="center")
    return col(f"state/{title}", [text(title, 12, t.MUTED_FG, "SemiBold"), body], gap=12, width=width,
               sizingH="fixed", padding=18, cornerRadius=8, fill=t.CARD, stroke=t.BORDER, strokeWeight=1,
               strokeAlign="inside")


def search_states():
    """No search yet, no hits, a query that can't be read, a search running, the vectors lacking (SH-2), and a
    field the runtime can't search."""
    t.use("zinc-dark")
    w = (967 - 24) / 2
    first = empty_state("search", "Search the index",
                        "Classic syntax: fox  title:fox  +fox -dog  \"quick fox\"~2  qu*  title:[a TO m]", width=340)
    none = empty_state("search-x", "No document matches", "title:zebra AND body:quick: 0 hits in 3 ms.", width=340)
    failed = alert("The query can't be read",
                   "Cannot parse 'title:(lamp': Encountered \"<EOF>\" at line 1, column 11.")
    running = col("running", [row("labels", [spinner(14), text("Searching", 13, t.FG, "SemiBold"), push(),
                                             text("37% of the documents", 12, t.MUTED_FG)], gap=8, sizingH="fill"),
                              row("bar", [__import__("ui").progress(w - 36 - 70, 0.37), button("Cancel", "ghost", True)],
                                  gap=10)], gap=8, width=w - 36, sizingH="fixed")
    lacking = col("lacking", [
        row("m", [select("Nearest vectors", 180)], opacity=0.45),
        tooltip("lucene7 can't search vectors: Lucene 7.7 has no KNN vectors.", 300)], gap=8)
    line_error = col("line", [input_field("[1, 2]", lead="search", error=True),
                              row("e", [icon("alert-circle", 13, t.RED),
                                        text("embedding has 8 dimensions, the target 2", 12, t.RED)], gap=6)],
                     gap=8, width=w - 36, sizingH="fixed")
    grid = col("grid", [
        row("a", [state_box("Before the first search", first, w, 120), state_box("No hits", none, w, 120)],
            gap=24, crossAlign="min"),
        row("b", [state_box("A query that can't be read", failed, w, 90),
                  state_box("A target that can't be read", line_error, w, 90)], gap=24, crossAlign="min"),
        row("c", [state_box("A search running", running, w, 60),
                  state_box("A mode the runtime lacks (SH-2)", lacking, w, 60)], gap=24, crossAlign="min")], gap=24)
    head = col("page", [text("Search", 20, t.FG, "SemiBold", letterSpacing=-0.2),
                        text("Before a search, none found, a query or target that can't be read, a search running, "
                             "a mode lacking", 13, t.MUTED_FG)], gap=6, sizingH="fill")
    return frame("Search — states", [head, grid])


def search_compact():
    """Below the compact width: the line under the mode, the settings in one row, the details below the hits."""
    t.use("zinc-dark")
    width = 600
    mode = row("mode", [select("Classic", 140), select("title", 140), push(), button("Search", "primary", True)],
               gap=8, sizingH="fill")
    line = input_field(LINE, lead="search")
    opts = row("options", [segmented(["OR", "AND"], "OR"), push()] + settings_buttons(labels={
        "Parser": "Parser", "Scoring": "BM25", "Fields": "36"}), gap=6, sizingH="fill")
    columns = [("#", 28, "max"), ("Doc", 44, "max"), ("Score", 60, "max"), ("", 10, "min"),
               ("Matches", width - 24 - 28 - 44 - 60 - 10, "min")]
    rows = [(doc, score, match_cell(fields, 40)) for doc, score, fields in HITS[:6]]
    items = [table_row([text(str(i + 1), 12, t.FAINT_FG), text(num(doc), 12, t.FG),
                        text(f"{score:.4f}", 12, t.MUTED_FG), text("", 12), cells], columns,
                       "selected" if i == 0 else "normal", padding=7) for i, (doc, score, cells) in enumerate(rows)]
    table_node = table("hits", table_header(columns, 8), items, width=width, height=260)
    title, body = HITS[0][2]
    more = col("details", [hit_head(223, "hit 1 of 10 · score 2.8514"), hit_actions(),
                           highlight_block("title", "analysis", [(0, title[1])])], gap=12, sizingH="fill")
    body_node = content([header("demo · 500 documents"), col("q", [mode, line, opts], gap=10, sizingH="fill"),
                         table_node, divider(vertical=False), more], compact=True)
    s = Shell("Search", collapsed=True, opened=OPENED, enabled=READER)
    return shell("Search — compact", s, body_node, actions=[], size=(COMPACT + 56 + 40, 1000), compact=True)


FRAMES = [
    ("search", search),
    ("search-zinc-light", lambda: search("zinc-light", "Search, zinc light")),
    ("search-nord", lambda: search("nord", "Search, Nord")),
    ("search-hints", search_hints),
    ("search-parser", search_parser),
    ("search-scoring", search_scoring),
    ("search-hit-fields", search_hit_fields),
    ("search-go-to", search_go_to),
    ("search-explain", search_explain),
    ("search-explaining", search_explaining),
    ("search-explain-pinned", search_explain_pinned),
    ("search-explain-compare", search_explain_compare),
    ("search-explain-compare-compact", search_explain_compare_compact),
    ("search-explain-why-not", search_explain_why_not),
    ("search-explain-why-not-checking", search_explain_why_not_checking),
    ("search-explain-why-not-nowhere", search_explain_why_not_nowhere),
    ("search-like", search_like),
    ("search-docvalues", search_docvalues),
    ("search-knn", search_knn),
    ("search-regex", search_regex),
    ("search-scanning", search_scanning),
    ("search-on-documents", search_on_documents),
    ("search-filter-on-documents", search_filter_on_documents),
    ("search-states", search_states),
    ("search-compact", search_compact),
]
