"""The shared patterns of the index screens (step 2 of the foundations).

- a long list as a window around its selection (ADR 0141), with the selection following the view;
- a list and its details, side by side and stacked;
- running work: inline, and the title bar's indicator with its popover (SH-6);
- errors with their hints (SH-7);
- empty, loading and disabled states, and a place that can't be entered yet (SH-2);
- a modal question, and a popup form anchored to its button;
- a long output as a window of lines around an anchor (ADR 0146 §6), following its end or scrolled away.
"""

import tokens as t
from shell import W, Shell, content, jobs_at, jobs_popover, modal, place_tip, shell
from ui import (alert, badge, button, card, col, dialog, empty_state, floating, focused, icon, input_field, job_row,
                placeholder_row, popup, push, row, rule, section_title, segmented, select, spinner, switch, table,
                table_header, table_row, text, wrapped)

OPENED = ("demo", "Lucene 10.3.1, with a reader")
READER = {"Open", "Overview", "Terms", "Documents", "Search", "Commits", "Check", "Analysis", "Runtimes", "Jars", "Log"}

# The terms of `body` around the selection: (term, documents, occurrences).
TERMS = [("lucerne", 3, 3), ("lucid", 41, 48), ("lucidity", 6, 6), ("luck", 288, 351), ("luckier", 12, 12),
         ("luckily", 97, 99), ("luckless", 2, 2), ("lucky", 412, 1380), ("lucrative", 64, 71),
         ("lucre", 4, 4), ("ludicrous", 38, 40), ("luggage", 119, 156), ("lukewarm", 27, 29), ("lull", 33, 36)]
FIRST = 2083        # the row of the first term shown
SELECTED = 7        # lucky
LOADED = FIRST + 14  # the rows loaded, up to the last shown; more follow


def num(n):
    return f"{n:,}".replace(",", " ")


def page(title, description):
    return col("page", [text(title, 20, t.FG, "SemiBold", letterSpacing=-0.2), wrapped(description, 13)], gap=6,
               sizingH="fill")


def caption(s, width=None):
    """A line under a list; with a width, it wraps."""
    if width:
        return text(s, 12, t.FAINT_FG, width=width, sizingH="fixed", textAutoResize="height", lineHeight=18)
    return text(s, 12, t.FAINT_FG)


# --- A long list as a window around its selection (ADR 0141) --------------------------------------
def term_columns(width, numbers=True):
    """#, Term, Docs, Frequency in a table `width` wide (12 px of padding a side, 12 for the scroll bar)."""
    if not numbers:
        return [("Term", width - 36 - 160, "min"), ("Docs", 80, "max"), ("Frequency", 80, "max")]
    return [("#", 56, "min"), ("Term", width - 36 - 56 - 180, "min"), ("Docs", 90, "max"), ("Frequency", 90, "max")]


def term_cells(i, term, docs, freq, numbers=True, color=None):
    cells = [text(term, 13, color or t.FG), text(num(docs), 13, color or t.MUTED_FG),
             text(num(freq), 13, color or t.MUTED_FG)]
    return ([text(num(i), 12, t.FAINT_FG)] if numbers else []) + cells


def loading_row(columns, label="Loading more…"):
    return table_row([row("loading", [spinner(13), text(label, 12, t.MUTED_FG)], gap=8)], columns[:1] + [
        (title, w, a) for title, w, a in columns[1:]], padding=8)


def terms_table(width, height, focus=True, numbers=True, state="selected", loading=True):
    columns = term_columns(width, numbers)
    rows = []
    for k, (term, docs, freq) in enumerate(TERMS):
        rows.append(table_row(term_cells(FIRST + k, term, docs, freq, numbers), columns,
                              state if k == SELECTED else "normal", padding=7))
    if loading:
        rows.append(loading_row(columns))
    first = (FIRST - 1) / (LOADED + 1)
    return table("terms", table_header(columns, 10), rows, width=width, height=height,
                 scroll=(first / (1 - len(TERMS) / (LOADED + 1)), len(TERMS) / (LOADED + 1)), focus=focus)


def terms_past_slice(width, height):
    """The same list scrolled above its slice: placeholders until the rows around the new selection come."""
    columns = term_columns(width)
    slice_start = FIRST + SELECTED - 100   # ADR 0141 §1: the slice runs from selected − window
    top = slice_start - 10
    rows = []
    shown = [("lollipop", 9, 9), ("lone", 77, 80), ("lonely", 141, 158), ("loner", 8, 8), ("long", 1902, 3310)]
    for i in range(top, top + 15):
        if i < slice_start:
            rows.append(placeholder_row(columns, [34, [70, 52, 96, 60, 84, 44, 72, 58, 90, 66][i - top], 30, 30],
                                        padding=7))
        else:
            term, docs, freq = shown[(i - slice_start) % len(shown)]
            rows.append(table_row(term_cells(i, term, docs, freq), columns, padding=7))
    return table("terms/past", table_header(columns, 10), rows, width=width, height=height,
                 scroll=((top - 1) / (LOADED + 1 - 15), 15 / (LOADED + 1)), focus=True)


def seek_line(width):
    return row("seek", [input_field("Seek a term…", placeholder=True, lead="search", width=width - 120),
                        select("body", 112)], gap=8, width=width, sizingH="fixed")


def patterns_table(theme="zinc-dark", name="Patterns — table"):
    t.use(theme)
    left, right, height = 560, 383, 520
    main = col("loaded", [seek_line(left), terms_table(left, height),
                          caption(f"Row {num(FIRST + SELECTED)} · {num(LOADED)} loaded · more below")],
               gap=10, width=left, sizingH="fixed")
    past = col("past", [row("title", [text("Scrolled above the slice", 13, t.FG, "SemiBold")], height=34,
                            sizingV="fixed"),
                        terms_past_slice(right, height),
                        caption("The rows outside the slice wait as placeholders until leia sends the rows "
                                "scrolled to. The selection stays where it was.", right)],
               gap=10, width=right, sizingH="fixed")
    body = content([page("Terms", "The terms of a field in term order, as a window around the selection."),
                    row("tables", [main, past], gap=24, crossAlign="min")], width=967)
    return shell(name, Shell("Terms", opened=OPENED, enabled=READER), body)


# --- A list and its details ---------------------------------------------------------------------
POSTINGS = [(4, 3, "12, 88, 140"), (17, 1, "5"), (31, 2, "44, 61"), (58, 1, "230"), (102, 5, "3, 19, 20, 77, 91"),
            (115, 1, "8"), (163, 2, "17, 33"), (190, 1, "71"), (214, 4, "2, 9, 54, 66"), (260, 1, "12")]
POSTING_COLUMNS = [("Document", 90, "min"), ("Freq", 60, "max"), ("", 24, "min"), ("Positions", 200, "min")]


def details(width):
    columns = POSTING_COLUMNS[:3] + [("Positions", width - 24 - 174, "min")]
    rows = []
    for k, (doc, freq, positions) in enumerate(POSTINGS):
        doc_cell = row("doc", [text(num(doc), 13, t.FG)] + ([badge("deleted", "warning")] if doc == 58 else []),
                       gap=8)
        rows.append(table_row([doc_cell, text(str(freq), 13, t.MUTED_FG), text("", 13),
                               text(positions, 13, t.MUTED_FG)], columns, "selected" if k == 2 else "normal",
                              padding=7))
    head = row("head", [col("term", [text("lucky", 16, t.FG, "SemiBold"),
                                     text("body · 412 documents · 1 380 occurrences", 12, t.MUTED_FG)], gap=2),
                        push(), button("Search", "outline", True, "search")], sizingH="fill")
    return col("details", [head, table("postings", table_header(columns, 10), rows, focus=True)], gap=12,
               sizingH="fill")


def divider(vertical=True):
    """The split's divider: a rule with a grip in its middle, which drags."""
    grip = row("grip", [icon("grip-vertical", 12, t.FAINT_FG)], width=12 if vertical else 24,
               height=24 if vertical else 12, sizingH="fixed", sizingV="fixed", mainAlign="center",
               cornerRadius=3, fill=t.MUTED, stroke=t.BORDER, strokeWeight=1, strokeAlign="inside",
               rotation=0 if vertical else 90)
    if vertical:
        return row("divider", [col("line", [rule(vertical=True)], sizingV="fill", width=1, sizingH="fixed"),
                               floating(grip, -6, 240)], gap=0, width=1, sizingH="fixed", sizingV="fill")
    return col("divider", [rule(), floating(grip, 260, -6)], gap=0, sizingH="fill", height=1, sizingV="fixed")


def patterns_split():
    t.use("zinc-dark")
    list_width = 340
    terms = col("list", [seek_line(list_width),
                         terms_table(list_width, 560, focus=False, numbers=False, state="unfocused")], gap=10,
                width=list_width, sizingH="fixed")
    body = content([page("Terms", "A list and the details of its selection; the divider moves the split."),
                    row("split", [terms, divider(), details(560)], gap=24, sizingH="fill", crossAlign="min")],
                   width=967)
    return shell("Patterns — split", Shell("Terms", opened=OPENED, enabled=READER), body)


def patterns_split_compact():
    """Below 640 px of content, the details go below the list."""
    t.use("zinc-dark")
    width = 543
    terms_rows = [table_row(term_cells(0, *TERMS[k], numbers=False), term_columns(width, False),
                            "unfocused" if k == SELECTED else "normal", padding=7) for k in range(4, 10)]
    terms = table("terms", table_header(term_columns(width, False), 10), terms_rows, width=width, height=230,
                  scroll=(0.62, 0.05))
    body = content([col("list", [seek_line(width), terms], gap=10, sizingH="fill"), divider(vertical=False),
                    details(width)], compact=True)
    s = Shell("Terms", collapsed=True, opened=OPENED, enabled=READER)
    return shell("Patterns — split, compact", s, body, size=(640, 760), compact=True)


# --- Running work (SH-6) --------------------------------------------------------------------------
JOBS = [("Counting the terms of body", 0.62, "62 %", "Overview"),
        ("Scanning the stored fields", None, "18 of 42 segments", "Overview"),
        ("Exporting the terms of body", None, "1 204 553 terms", "Export"),
        ("Installing lucene9", 0.44, "6.2 of 14.1 MB", "Runtimes")]
FIELDS = [("body", "text", ("62 %", None)), ("title", "text", ("queued", "neutral")),
          ("price", "points", ("—", None)), ("tags", "keyword", ("queued", "neutral")),
          ("embedding", "vectors", ("—", None))]
FIELD_COLUMNS = [("Field", 300, "min"), ("Kind", 200, "min"), ("Terms", 377, "max")]


def overview_fields():
    rows = []
    for k, (name, kind, (terms, tone)) in enumerate(FIELDS):
        if terms == "62 %":
            value = row("scan", [text("62 %", 12, t.MUTED_FG), spinner(13)], gap=8)
        elif tone:
            value = badge(terms, tone)
        else:
            value = text(terms, 13, t.FAINT_FG)
        rows.append(table_row([text(name, 13, t.FG, "SemiBold" if k == 0 else "Regular"), text(kind, 13, t.MUTED_FG),
                               value], FIELD_COLUMNS, padding=9))
    return table("fields", table_header(FIELD_COLUMNS), rows)


def patterns_jobs():
    t.use("zinc-dark")
    running = card("running", [job_row("Counting the terms of body", 0.62, "62 % · queued: title, tags", 895),
                               rule(),
                               job_row("Scanning the stored fields", None, "18 of 42 segments", 895)],
                   gap=14, padding=18)
    body = content([page("Overview", "demo · 184 220 documents · 42 segments · Lucene 10.3.1"), running,
                    overview_fields()], width=967)
    x, y = jobs_at(W)
    s = Shell("Overview", opened=OPENED, enabled=READER, jobs=len(JOBS), pressed="Jobs")
    return shell("Patterns — jobs", s, body, overlays=[floating(jobs_popover(JOBS), x, y)])


# --- Errors and hints (SH-7) ----------------------------------------------------------------------
def patterns_errors():
    t.use("zinc-dark")
    width = 640
    expected = alert("No runtime reads this index",
                     "It was written by Lucene 8.11, which the runtime lucene9 reads, and lucene9 isn't installed.",
                     [button("Open without a reader", "outline", True), button("Install runtimes", "ghost", True)])
    query = col("query", [text("Query", 13, t.FG, "SemiBold"),
                          input_field("title:(foo", error=True, lead="search"),
                          row("message", [icon("alert-circle", 13, t.RED),
                                          text("Cannot parse 'title:(foo': Encountered \"<EOF>\" at column 10.", 12,
                                               t.RED)], gap=6)], gap=8, sizingH="fill")
    failed = job_row("Counting the terms of body", 1.0, "Failed: read past EOF in _4.tim", width, failed=True,
                     actions=[button("Retry", "outline", True), button("Show log", "ghost", True)],
                     actions_width=150)
    unexpected = alert("leia stopped answering",
                       "The call getPostings got no answer: leia's process ended with exit status 1. "
                       "The log says why.",
                       [button("Copy details", "outline", True), button("Open the log", "ghost", True)],
                       tone="neutral")
    sections = [
        ("An expected failure", "Its reason, and the actions that help (MISSING_RUNTIME)", expected),
        ("A value refused", "At the field it belongs to (INVALID_QUERY)", query),
        ("A job that failed", "Where it ran, with what to do next", failed),
        ("An unexpected failure", "Not the user's to fix: what to report, and where to look", unexpected),
    ]
    items = [col(title, [section_title(title, sub), node], gap=12, sizingH="fill") for title, sub, node in sections]
    body = content([page("Errors and hints", "Each failure says what happened and what to do about it.")] + items,
                   width=width)
    return shell("Patterns — errors", Shell("Search", opened=OPENED, enabled=READER), body)


# --- States ---------------------------------------------------------------------------------------
REASONS = [
    ("folder-open", "No index open", "Open one to see its terms, documents and search.", [button("Open an index", "outline", True)]),
    ("lock", "Needs a reader", "demo opened without one: only its commits and the check work.",
     [button("Reopen with a reader", "outline", True)]),
    ("package", "Needs the runtime lucene9", "It reads indexes of Lucene 8.x, such as demo.",
     [button("Install lucene9", "outline", True)]),
    ("ban", "This field has no points", "price holds doc values only, so it has no BKD tree.", []),
]


def state_card(title, node, height=230):
    body = col("body", [node], sizingH="fill", height=height, sizingV="fixed", crossAlign="center",
               mainAlign="center")
    return col(f"state/{title}", [heading_line(title), body], gap=12, width=471, sizingH="fixed", padding=18,
               cornerRadius=8, fill=t.CARD, stroke=t.BORDER, strokeWeight=1, strokeAlign="inside")


def heading_line(title):
    return text(title, 12, t.MUTED_FG, "SemiBold")


def loading_table():
    columns = term_columns(435, numbers=False)
    rows = [placeholder_row(columns, [w, 30, 30], padding=8) for w in (90, 64, 120, 76, 100)]
    return table("loading", table_header(columns, 10), rows, width=435)


def reason_card(glyph, title, body, actions):
    disc = row("disc", [icon(glyph, 15, t.MUTED_FG)], width=32, height=32, sizingH="fixed", sizingV="fixed",
               mainAlign="center", cornerRadius=16, fill=t.MUTED)
    lines = [text(title, 13, t.FG, "SemiBold"), wrapped(body, 12)]
    if actions:
        lines.append(row("actions", actions, gap=8))
    return row(f"reason/{title}", [disc, col("text", lines, gap=4, sizingH="fill")], gap=12, width=471,
               sizingH="fixed", crossAlign="min", padding=16, cornerRadius=8, stroke=t.BORDER, strokeWeight=1,
               strokeAlign="inside")


def patterns_states():
    t.use("zinc-dark")
    empty = state_card("Empty", empty_state("inbox", "No terms", "body has no postings: it stores values only.",
                                            width=300))
    loading = state_card("Loading", loading_table())
    reasons = [reason_card(*r) for r in REASONS]
    grid = col("grid", [row("states", [empty, loading], gap=24, crossAlign="min"),
                        section_title("Why a place is disabled",
                                      "What it lacks, and the action that helps where one does (SH-2)"),
                        row("reasons-1", reasons[:2], gap=24, crossAlign="min"),
                        row("reasons-2", reasons[2:], gap=24, crossAlign="min")], gap=16)
    body = content([page("States", "A list with nothing in it, a list on its way, and a place that can't be "
                                   "entered yet."), grid], width=967)
    return shell("Patterns — states", Shell("Terms", opened=OPENED, enabled=READER), body)


def patterns_blocked():
    """demo opened without a reader, because lucene9 is missing: Terms says why, and what helps."""
    t.use("zinc-dark")
    enabled = {"Open", "Commits", "Check", "Analysis", "Runtimes", "Jars", "Log"}
    s = Shell("Terms", focus="Terms", opened=("demo", "Lucene 8.11, without a reader"), enabled=enabled,
              runtimes=("4 of 5 runtimes loaded", "warning"))
    place = empty_state("lock", "Terms need a reader",
                        "demo was written by Lucene 8.11, which the runtime lucene9 reads, and lucene9 isn't "
                        "installed. It opened without a reader: its commits and the check work.",
                        [button("Install runtimes"), button("Reopen with a reader", "outline")], width=420)
    body = col("content", [place], sizingH="fill", sizingV="fill", crossAlign="center", mainAlign="center",
               padding=[0, 40, 80, 40])
    tip = place_tip("Terms", "Needs a reader: lucene9 isn't installed, so demo opened without one.")
    return shell("Patterns — blocked", s, body, actions=[text("demo", 12, t.MUTED_FG)],
                 overlays=[tip])


# --- Dialogs and popup forms ----------------------------------------------------------------------
def patterns_dialog():
    t.use("zinc-dark")
    question = dialog("Replace body.txt?",
                      "~/exports/body.txt already exists: 48.2 MB, written today at 09:14. The export of the "
                      "terms of body writes it anew.",
                      actions=[push(), focused(button("Cancel", "outline"), t.CARD), button("Replace", "destructive")],
                      width=440)
    base = patterns_table()
    base["name"] = "Patterns — dialog"
    t.use("zinc-dark")
    base["children"][1:1] = modal(question, width=440, top=200)
    return base


PARSER = [("Default field", select("body", 220)),
          ("Operator", segmented(["OR", "AND"], "OR")),
          ("Phrase slop", input_field("0", width=80))]


def parser_popover():
    rows = [row(label, [text(label, 13, t.FG, sizingH="fill"), control], sizingH="fill", gap=16)
            for label, control in PARSER]
    rows.append(row("wildcard", [col("text", [text("Leading wildcard", 13, t.FG),
                                              text("*ing reads every term of the field.", 12, t.MUTED_FG)], gap=2,
                                     sizingH="fill"), switch(False)], sizingH="fill", gap=16))
    actions = row("actions", [push(), button("Cancel", "ghost", True), button("Apply", small=True)], gap=8,
                  sizingH="fill")
    return popup("parser", [col("heading", [text("Parser", 14, t.FG, "SemiBold"),
                                            text("How the query line is read.", 12, t.MUTED_FG)], gap=2,
                                padding=[0, 0, 6, 0])] + rows + [rule(), actions], width=380, gap=14, padding=16)


HITS = [(102, 7.41, "Lucky streak at the harbour"), (4, 6.88, "The luck of the draw"),
        (214, 6.12, "Lucky numbers, unlucky days"), (31, 5.97, "Of luggage and luck"),
        (163, 5.40, "A lucky find in the archive"), (17, 4.92, "Luck, a field guide")]
HIT_COLUMNS = [("Document", 110, "min"), ("Score", 90, "max"), ("", 24, "min"), ("title", 643, "min")]


def patterns_popover():
    t.use("zinc-dark")
    settings = ["Parser", "Scoring", "Fields", "Analyzer"]
    buttons = []
    for name in settings:
        b = button(name, "outline", True, "chevron-down" if name != "Parser" else "chevron-up")
        if name == "Parser":   # pressed while its popover is open
            b["props"].pop("fills", None)
            b["props"]["fill"] = t.ACCENT
        buttons.append(b)
    query = row("query", [segmented(["Query", "Term", "Doc values", "Like", "Nearest"], "Query"),
                          input_field("lucky OR luck*", lead="search")], gap=12, sizingH="fill")
    rows = [table_row([text(num(doc), 13, t.FG), text(f"{score:.2f}", 13, t.MUTED_FG), text("", 13),
                       text(title, 13, t.MUTED_FG)], HIT_COLUMNS, padding=8) for doc, score, title in HITS]
    hits = table("hits", table_header(HIT_COLUMNS, 10), rows)
    body = content([page("Search", "demo · body"), query,
                    row("settings", buttons + [push(), text("412 hits", 12, t.MUTED_FG)], gap=8, sizingH="fill"),
                    hits], width=967)
    # Below the Parser button: the content's left edge, past the page and the query line.
    x, y = 232 + 1 + 40 + 0, 44 + 1 + 32 + 50 + 24 + 36 + 24 + 32 + 6
    return shell("Patterns — popover", Shell("Search", opened=OPENED, enabled=READER), body,
                 overlays=[floating(parser_popover(), x, y)])


# --- A long output as a window around an anchor (ADR 0146 §6) --------------------------------------
def patterns_output():
    """A report thousands of lines long, as the check's and the log's: on the left it follows its end as lines
    come; on the right it was dragged far up, and the lines there wait as placeholders until the view moves its
    window to them."""
    import check
    import check_output
    t.use("zinc-dark")
    half = (967 - 24) // 2
    tail = [line for line in check_output.TESTS[100:146]]
    following = col("following", [check.output(check_output.TESTS[:146], 146 - 27, 146, 520, width=half),
                                  caption("Following: each new line scrolls the pane; scrolling up stops it, "
                                          "Follow or the end starts it again.", half)], gap=10, width=half,
                    sizingH="fixed")
    far = col("far", [check.output(tail[:6], 60, 146, 520, follow=False, placeholders=True, width=half),
                      caption("Dragged to line 61: the window the view carries reaches only so far, and the rest "
                              "come once leia sends the lines around the new top.", half)],
              gap=10, width=half, sizingH="fixed")
    body = content([page("Output", "A long report as a window of lines around an anchor, scrolled by the screen."),
                    row("panes", [following, far], gap=24, crossAlign="min")], width=967)
    return shell("Patterns — output", Shell("Check", opened=OPENED, enabled=READER), body)


FRAMES = [
    ("patterns-table", patterns_table),
    ("patterns-table-zinc-light", lambda: patterns_table("zinc-light", "Patterns — table, zinc light")),
    ("patterns-table-nord", lambda: patterns_table("nord", "Patterns — table, Nord")),
    ("patterns-split", patterns_split),
    ("patterns-split-compact", patterns_split_compact),
    ("patterns-jobs", patterns_jobs),
    ("patterns-errors", patterns_errors),
    ("patterns-states", patterns_states),
    ("patterns-blocked", patterns_blocked),
    ("patterns-dialog", patterns_dialog),
    ("patterns-popover", patterns_popover),
    ("patterns-output", patterns_output),
]
