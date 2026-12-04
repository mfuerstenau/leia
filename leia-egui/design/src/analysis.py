"""The analysis (AN-1 to AN-6), as the analysis screen's session shows it (ADR 0140, ADR 0144, ADR 0153).

- the field the text is analyzed for, its analyzer in words, whether it is the field's own or the default,
  and the auto stop words (AN-4, AN-5);
- the text and what came of it, step by step: the text after each char filter, the tokens after the
  tokenizer and each token filter, the selected token's attributes (AN-2); the tokens a window that
  scrolls apart from the selection (`scrollAnalysis`);
- the analyzer as a dialog that edits its draft whole: standard, a preset with the options it takes, or a
  custom chain of components with their parameters, and the shingles and token limit around it; Try
  analyzes with it, and the server keeps it or says why not (AN-1, AN-3);
- the search for auto stop words, a job (AN-5);
- a document's value arriving from the documents screen, analyzed for its field (AN-6);
- the analysis outlives the index: it works without one, the search analyzes with it.

The tokens are leia's for the text below, with the custom chain, and the demo index's (docs/demo-index.md)
for the fields and the auto stop words, as `leia --rpc` answers them.
"""

import tokens as t
from documents import outline_icon, section
from overview import OPENED, READER, prop
from patterns import caption, divider
from shell import COMPACT, H, W, Shell, content, modal, shell
from ui import (alert, badge, button, checkbox, col, empty_state, floating, icon, input_field, job_row, mono, popup,
                push, row, rule, segmented, select, spinner, switch, table, table_header, table_row, text)

WIDTH = 967
DETAILS_W = 280
TOKENS_W = WIDTH - DETAILS_W - 2 * 24 - 1   # 638
PANES_H = 404

TEXT = "The Quick <b>brown</b> foxes jumped over the lazy dogs' kennels"
CHAIN = "htmlStrip › standard › englishPossessive › lowercase › stop(ignoreCase=true) › keywordRepeat › " \
        "porterStem › removeDuplicates"
CHAR_TEXT = "The Quick brown foxes jumped over the lazy dogs' kennels"

# (kind, name, tokens): the custom chain's steps.
STEPS = [("char", "htmlStrip", 0), ("stage", "standard", 10), ("stage", "englishPossessive", 10),
         ("stage", "lowercase", 10), ("stage", "stop", 8), ("stage", "keywordRepeat", 16),
         ("stage", "porterStem", 16), ("stage", "removeDuplicates", 13)]

# removeDuplicates' tokens: (term, position, increment, start, end, keyword).
TOKENS = [("quick", 1, 2, 4, 9, True), ("brown", 2, 1, 13, 22, True), ("foxes", 3, 1, 23, 28, True),
          ("fox", 3, 0, 23, 28, False), ("jumped", 4, 1, 29, 35, True), ("jump", 4, 0, 29, 35, False),
          ("over", 5, 1, 36, 40, True), ("lazy", 7, 2, 45, 49, True), ("lazi", 7, 0, 45, 49, False),
          ("dogs", 8, 1, 50, 54, True), ("dog", 8, 0, 50, 54, False), ("kennels", 9, 1, 56, 63, True),
          ("kennel", 9, 0, 56, 63, False)]

HEX = {"fox": "[66 6f 78]", "foxes": "[66 6f 78 65 73]", "kitchen": "[6b 69 74 63 68 65 6e]"}

FIELDS = ["id", "title", "title_key", "body", "keywords", "labels", "tagged", "category", "tags", "binary_key",
          "published", "updated", "note", "odd_text", "deleted_only"]

# The auto stop words of more than 30 % of the documents, more than 146 of them.
STOP_WORDS = [("body", ["a", "and", "backpack", "black", "blue", "bottle", "brown", "camera", "chair", "cotton",
                        "dog", "for", "fox", "green", "in", "is", "jacket", "knife", "lamp", "lazy", "leather",
                        "mug", "of", "on", "pencil", "quick", "red", "shirt", "small", "steel", "table", "the",
                        "to", "wallet", "white", "with", "wooden"]),
              ("tagged", ["a", "and", "of", "the"]), ("keywords", ["the"]), ("labels", ["the"]),
              ("title", ["the"])]


# --- The parts --------------------------------------------------------------------------------------------
def frame(name, children, back=None, overlays=(), hints=False, opened=OPENED, enabled=READER):
    return shell(name, Shell("Analysis", opened=opened, enabled=enabled, back=back, hints=hints),
                 content(children, width=WIDTH), actions=[], overlays=overlays)


def header(sub="demo · the search analyzes its queries with this analysis"):
    return col("page", [text("Analysis", 20, t.FG, "SemiBold", letterSpacing=-0.2), text(sub, 13, t.MUTED_FG)],
               gap=6, sizingH="fill")


def analyzer_bar(field="Any field", analyzer=CHAIN, own=None, stop_words=None, fields=True, drop=False,
                 buttons=True):
    """The field the text is analyzed for, its analyzer in words and whose it is; the analyzer, the stop words."""
    lead = [text("For", 12, t.MUTED_FG), select(field, 150)] if fields else \
        [text("For", 12, t.MUTED_FG), row("any", [select("Any field", 150)], opacity=0.45)]
    words = [mono(analyzer, 12, t.FG, sizingH="fill", textAutoResize="truncate", maxLines=1)]
    tags = []
    if own:
        tags.append(badge(own, "info" if own == "its own" else "neutral"))
    if stop_words:
        tags.append(badge(stop_words, "warning"))
    actions = []
    if drop:
        actions.append(button("Drop", "ghost", True, "x"))
    if buttons:
        actions += [button("Analyzer", "outline", True, "settings-2"), button("Stop words", "outline", True, "ban")]
    return row("analyzer", lead + [col("words", [row("w", words, sizingH="fill")], sizingH="fill")] + tags + actions,
               gap=10, sizingH="fill", padding=[8, 8, 8, 12], cornerRadius=8, fill=t.MUTED, stroke=t.BORDER,
               strokeWeight=1, strokeAlign="inside")


def text_block(value=TEXT, note=None, origin=None, placeholder=False, error=False):
    """The text, a few lines high; Ctrl+Enter or Analyze analyzes it."""
    area = col("text", [text(value, 13, t.FAINT_FG if placeholder else t.FG, sizingH="fill",
                             textAutoResize="height", lineHeight=20)],
               sizingH="fill", height=64, sizingV="fixed", padding=[10, 12, 10, 12], cornerRadius=t.RADIUS,
               stroke=t.RED if error else t.INPUT, strokeWeight=1, strokeAlign="inside", fill=t.BG)
    foot = []
    if origin:
        foot.append(row("origin", [icon("file-text", 13, t.MUTED_FG), text(origin, 12, t.MUTED_FG)], gap=6))
    if note:
        foot.append(text(note, 12, t.AMBER))
    foot += [push(), button("Analyze", "primary", True)]
    return col("text", [area, row("foot", foot, gap=10, sizingH="fill")], gap=8, sizingH="fill")


def steps_bar(steps, selected):
    """The steps in order, a chip each with its count, the selected one filled; ← and → step."""
    nodes = []
    for i, (kind, name, count) in enumerate(steps):
        if i:
            nodes.append(icon("chevron-right", 12, t.FAINT_FG))
        on = i == selected
        color = t.FG if on or kind == "stage" else t.MUTED_FG
        props = {"fill": t.ACCENT, "stroke": t.MUTED_FG} if on else {"fill": t.BG, "stroke": t.BORDER}
        nodes.append(row(f"step/{name}", [text(name, 12, color, "SemiBold" if on else "Regular"),
                                          text("text" if kind == "char" else str(count), 12, t.MUTED_FG)],
                         gap=6, padding=[5, 10, 5, 10], cornerRadius=t.RADIUS, strokeWeight=1,
                         strokeAlign="inside", **props))
    return row("steps", nodes, gap=6, sizingH="fill", wrap=True, crossGap=8)


def position(pos, inc, length=1):
    s = str(pos)
    if length > 1:
        s += f"–{pos + length - 1}"
    if inc > 1:
        s += " ·"
    return s


TOKEN_COLUMNS = [("Pos", 52, "max"), ("", 12, "min"), ("Term", TOKENS_W - 24 - 52 - 12 - 72 - 100, "min"),
                 ("Offsets", 72, "min"), ("Type", 100, "min")]


def tokens_table(tokens, selected, focus=True, height=PANES_H - 44 - 28, scroll=None):
    rows = []
    for i, (term, pos, inc, start, end, _) in enumerate(tokens):
        st = ("selected" if focus else "unfocused") if i == selected else "normal"
        stacked = inc == 0
        color = t.MUTED_FG if stacked else t.FG
        rows.append(table_row([text(position(pos, inc), 12, t.FAINT_FG if stacked else t.MUTED_FG),
                               text("", 12), text(term, 12, color), text(f"{start}–{end}", 12, t.MUTED_FG),
                               text("<ALPHANUM>", 12, t.MUTED_FG)], TOKEN_COLUMNS, st, padding=6))
    return table("tokens", table_header(TOKEN_COLUMNS, 8), rows, width=TOKENS_W, height=height, scroll=scroll,
                 focus=focus)


def tokens_pane(node, title, detail):
    return col("tokens", [row("head", [text(title, 13, t.FG, "SemiBold"), text(detail, 12, t.MUTED_FG)], gap=8),
                          node], gap=8, width=TOKENS_W, sizingH="fixed")


def token_details(term="fox", pos=3, inc=0, start=23, end=28, keyword=False, height=PANES_H - 44):
    attrs = [("TermToBytesRefAttribute", [("bytes", HEX.get(term, "[66 6f 78]"))]),
             ("TermFrequencyAttribute", [("termFrequency", "1")]),
             ("KeywordAttribute", [("keyword", "true" if keyword else "false")])]
    parts = [col("head", [text(term, 16, t.FG, "SemiBold"),
                          text("stacked on the token before it" if inc == 0 else f"position {pos}", 12,
                               t.MUTED_FG)], gap=4),
             col("props", [prop("position", str(pos)), prop("increment", str(inc)), prop("length", "1"),
                           prop("offsets", f"{start}–{end}"), prop("type", "<ALPHANUM>")], gap=4)]
    for name, kvs in attrs:
        parts += [rule(), section(name)]
        parts.append(col("kv", [row(f"kv/{k}", [text(k, 12, t.MUTED_FG, width=92, sizingH="fixed"),
                                                mono(v, 12, t.FG)], gap=8) for k, v in kvs], gap=4))
    return col("details", parts, gap=10, width=DETAILS_W, sizingH="fixed", height=height, sizingV="fixed",
               clip=True)


def panes(steps, selected, middle, details, height=PANES_H - 44):
    """The steps as a chain, then the tokens split from the selected token's details."""
    split_row = row("panes", [middle, divider(), details], gap=24, sizingH="fill", height=height, sizingV="fixed",
                    crossAlign="min")
    return col("analysis", [steps_bar(steps, selected), split_row], gap=16, sizingH="fill")


# --- The frames -------------------------------------------------------------------------------------------
def base(theme="zinc-dark", name="Analysis", overlays=(), hints=False, bar=None, block=None):
    t.use(theme)
    middle = tokens_pane(tokens_table(TOKENS, 3), "Tokens after removeDuplicates", "13 · 3 stacked")
    return frame(name, [header(), bar or analyzer_bar(own="the default"), block or text_block(),
                        panes(STEPS, 7, middle, token_details())], overlays=overlays, hints=hints)


def analysis(theme="zinc-dark", name="Analysis"):
    """A custom chain, kept as the default analyzer: the tokens after its last filter, fox stacked on foxes."""
    return base(theme, name)


def analysis_hints():
    return base(name="Analysis — Ctrl held", hints=True)


def analysis_char_filter():
    """The char filter's step: the text after it, the HTML gone, the offsets kept."""
    t.use("zinc-dark")
    page = col("page", [text(CHAR_TEXT, 13, t.FG, sizingH="fill", textAutoResize="height", lineHeight=22)],
               sizingH="fill", height=PANES_H - 44 - 28, sizingV="fixed", padding=[12, 14, 12, 14], cornerRadius=8,
               fill=t.BG, stroke=t.BORDER, strokeWeight=1, strokeAlign="inside")
    middle = col("tokens", [row("head", [text("Text after htmlStrip", 13, t.FG, "SemiBold"),
                                         text("a char filter changes the text, before any token", 12,
                                              t.MUTED_FG)], gap=8), page],
                 gap=8, width=TOKENS_W, sizingH="fixed")
    details = col("details", [], width=DETAILS_W, sizingH="fixed")
    return frame("Analysis — char filter", [header(), analyzer_bar(own="the default"), text_block(),
                                             panes(STEPS, 0, middle, details)])


# --- The analyzer dialog ----------------------------------------------------------------------------------
DIALOG_W, DIALOG_H = 760, 640


def component_row(name, params=(), fixed=False, selected=False):
    """A component of the chain: its grip, its name, its parameters as name=value, remove."""
    lead = [icon("grip-vertical", 13, t.FAINT_FG if not fixed else t.BG)]
    chips = [row(f"param/{k}", [mono(f"{k}={v}", 12, t.FG), icon("x", 11, t.FAINT_FG)], gap=6,
                 padding=[2, 6, 2, 8], cornerRadius=4, fill=t.ACCENT) for k, v in params]
    body = [select(name, 190)] + chips + [button("Parameter", "ghost", True, "plus"), push()]
    if not fixed:
        body.append(outline_icon("x"))
    props = {"fill": t.ACCENT} if selected else {}
    return row(f"component/{name}", lead + body, gap=8, sizingH="fill", padding=[4, 8, 4, 6], cornerRadius=t.RADIUS,
               **props)


def group(title, rows, add=None, note=None):
    head = [text(title, 13, t.FG, "SemiBold")]
    if note:
        head.append(text(note, 12, t.MUTED_FG))
    head.append(push())
    if add:
        head.append(button(add, "ghost", True, "plus"))
    return col(f"group/{title}", [row("head", head, gap=8, sizingH="fill")] + rows, gap=4, sizingH="fill")


def wrapper(title, summary, on, open_=False, rows=()):
    head = row("head", [icon("chevron-down" if open_ else "chevron-right", 14), text(title, 13, t.FG, "SemiBold"),
                        text(summary, 12, t.MUTED_FG), push(), switch(on)], gap=8, sizingH="fill")
    return col(f"wrapper/{title}", [head] + (list(rows) if open_ else []), gap=8, sizingH="fill")


def form_row(label, control, note=None):
    lead = [text(label, 13, t.FG)]
    if note:
        lead.append(text(note, 12, t.MUTED_FG))
    return row(label, [col("label", lead, gap=2, width=220, sizingH="fixed"), control], sizingH="fill", gap=16)


def analyzer_dialog(kind, body, error=None, field="the default analyzer", trying=False):
    head = row("head", [col("title", [text("Analyzer", 16, t.FG, "SemiBold"),
                                      text(f"For {field}; the search analyzes its queries with it too.", 12,
                                           t.MUTED_FG)], gap=2), push(), outline_icon("x")], gap=10, sizingH="fill")
    kinds = row("kinds", [segmented(["Standard", "Preset", "Custom"], kind), push(),
                          caption("Ctrl+← →")], gap=8, sizingH="fill")
    page = col("body", body, gap=14, sizingH="fill", sizingV="fill", clip=True)
    foot = []
    if error:
        foot.append(row("error", [icon("alert-circle", 14, t.RED),
                                  text(error, 12, t.RED, sizingH="fill", textAutoResize="height", lineHeight=18)],
                        gap=8, sizingH="fill", crossAlign="min"))
    actions = [push(), button("Cancel", "ghost", True)]
    if trying:
        actions.insert(0, row("trying", [spinner(13), text("Trying…", 12, t.MUTED_FG)], gap=6))
    actions.append(button("Try", "primary", True))
    node = col("dialog", [head, kinds, rule(), page, rule()] + foot + [row("actions", actions, gap=8,
                                                                            sizingH="fill")],
               gap=14, width=DIALOG_W, height=DIALOG_H, sizingH="fixed", sizingV="fixed", padding=20,
               cornerRadius=10, fill=t.CARD, stroke=t.BORDER, strokeWeight=1, strokeAlign="inside",
               effects=[{"type": "dropShadow", "color": t.SHADOW, "offset": [0, 16], "radius": 48}])
    return node


def custom_body():
    return [
        group("Char filters", [component_row("htmlStrip")], "Char filter", "before the tokenizer"),
        group("Tokenizer", [component_row("standard", fixed=True)], note="exactly one"),
        group("Token filters", [component_row("englishPossessive"), component_row("lowercase"),
                                component_row("stop", [("ignoreCase", "true")], selected=True),
                                component_row("keywordRepeat"), component_row("porterStem"),
                                component_row("removeDuplicates")], "Token filter", "in order; Alt+↑ ↓ moves"),
        form_row("Config folder", input_field("none: resources from the classpath", placeholder=True),
                 "for files the parameters name"),
        rule(),
        wrapper("Shingles", "off", False),
        wrapper("Token limit", "off", False)]


def over_analysis(name, node, theme="zinc-dark"):
    page = base(theme, name)
    layers = modal(node, width=DIALOG_W, top=(H - DIALOG_H) / 2 + 10)
    page["children"][1:1] = layers
    return page


def analysis_analyzer_custom():
    """The analyzer as a custom chain: the components with their parameters, in order; the wrappers closed."""
    t.use("zinc-dark")
    return over_analysis("Analysis — analyzer, custom", analyzer_dialog("Custom", custom_body()))


def analysis_analyzer_preset():
    """A preset: EnglishAnalyzer, which takes stop words and stem exclusions; the shingles around it open."""
    t.use("zinc-dark")
    body = [form_row("Analyzer", select("EnglishAnalyzer", 300), "org.apache.lucene.analysis.en"),
            form_row("Stop words", input_field("default: the analyzer's own", placeholder=True),
                     "words, or a file"),
            form_row("Stem exclusions", input_field("kennels, jumped", width=None),
                     "kept as they are"),
            row("not", [icon("info", 13, t.FAINT_FG),
                        text("EnglishAnalyzer takes no token length, stem override, Japanese, Korean or collation.",
                             12, t.FAINT_FG)], gap=6),
            rule(),
            wrapper("Shingles", "2–2 · unigrams always", True, open_=True, rows=[
                form_row("Size", row("size", [input_field("2", width=64), text("to", 12, t.MUTED_FG),
                                              input_field("3", width=64)], gap=8), "tokens per shingle"),
                form_row("Separator", input_field("␠", width=64)),
                form_row("Unigrams", segmented(["always", "never", "without shingles"], "always")),
                form_row("Filler", input_field("_", width=64), "for a removed token")]),
            wrapper("Token limit", "off", False)]
    return over_analysis("Analysis — analyzer, preset", analyzer_dialog("Preset", body, field="body"))


def analysis_analyzer_refused():
    """A try the server refused: why, under the chain, and the dialog stays open with the draft."""
    t.use("zinc-dark")
    body = custom_body()
    body[2] = group("Token filters", [component_row("englishPossessive"), component_row("lowercase"),
                                      component_row("stop", [("ignoreCase", "maybe"), ("wrong", "x")],
                                                    selected=True),
                                      component_row("keywordRepeat"), component_row("porterStem"),
                                      component_row("removeDuplicates")], "Token filter", "in order; Alt+↑ ↓ moves")
    error = "Invalid analyzer: token filter 'stop': Unknown parameters: {wrong=x}"
    return over_analysis("Analysis — analyzer refused", analyzer_dialog("Custom", body, error))


def analysis_picker():
    """+ Token filter: the components to choose from, filtered by what is typed."""
    t.use("zinc-dark")
    dialog = analyzer_dialog("Custom", custom_body())
    names = [("porterStem", "PorterStemFilterFactory"), ("portugueseLightStem", "PortugueseLightStemFilterFactory"),
             ("portugueseMinimalStem", "PortugueseMinimalStemFilterFactory"),
             ("portugueseStem", "PortugueseStemFilterFactory"), ("protectedTerm", "ProtectedTermFilterFactory")]
    items = [input_field("por", lead="search")]
    for i, (name, cls) in enumerate(names):
        props = {"fill": t.ACCENT} if i == 0 else {}
        items.append(row("item", [text(name, 13, t.FG), push(), text(cls, 12, t.FAINT_FG)], gap=10,
                         sizingH="fill", padding=[6, 10, 6, 10], cornerRadius=t.RADIUS, **props))
    items.append(caption("5 of 116 token filters"))
    menu = popup("picker", items, width=380, gap=2, padding=8)
    page = over_analysis("Analysis — picker", dialog)
    page["children"].append(floating(menu, (W - DIALOG_W) / 2 + DIALOG_W - 380 - 20, (H - DIALOG_H) / 2 + 210))
    return page


# --- The auto stop words ------------------------------------------------------------------------------------
def stop_words_dialog(running=False, found=True):
    head = row("head", [col("title", [text("Auto stop words", 16, t.FG, "SemiBold"),
                                      text("Terms in more documents than the threshold, as Lucene's "
                                           "QueryAutoStopWordAnalyzer finds them.", 12, t.MUTED_FG,
                                           width=520, sizingH="fixed", textAutoResize="height", lineHeight=18)],
                                  gap=2), push(), outline_icon("x")], gap=10, sizingH="fill", crossAlign="min")
    threshold = form_row("More than", row("t", [input_field("30", width=72),
                                                segmented(["% of the documents", "documents"],
                                                          "% of the documents")], gap=8))
    names = ["body", "title", "tagged", "keywords", "labels", "id", "category", "tags", "note"]
    checks = [row(n, [checkbox(False), text(n, 13, t.FG)], gap=8, width=130, sizingH="fixed") for n in names]
    grid = col("grid", [row(f"r{i}", checks[i:i + 4], gap=8) for i in range(0, len(checks), 4)], gap=8)
    fields = col("fields", [row("head", [text("Fields", 13, t.FG), text("none chosen: every indexed field", 12,
                                                                         t.MUTED_FG), push(),
                                         button("All", "ghost", True), button("None", "ghost", True)], gap=8,
                                sizingH="fill"), grid, caption("… and 6 more")], gap=8, sizingH="fill")
    parts = [head, threshold, fields, rule()]
    if running:
        parts.append(job_row("Finding the stop words", None, "2 113 terms scanned", width=520 - 48 + 40))
    elif found:
        parts.append(section("Found", "44 words in 5 fields · more than 146 documents",
                             [button("Clear", "ghost", True, "x")]))
        for field, words in STOP_WORDS:
            shown = ", ".join(words[:14]) + (", …" if len(words) > 14 else "")
            parts.append(row(f"found/{field}", [text(field, 12, t.FG, "SemiBold", width=72, sizingH="fixed"),
                                                text(f"{len(words)}", 12, t.MUTED_FG, width=24, sizingH="fixed"),
                                                text(shown, 12, t.MUTED_FG, sizingH="fill", textAutoResize="height",
                                                     lineHeight=18)], gap=8, sizingH="fill", crossAlign="min"))
    actions = [push(), button("Close", "ghost", True)]
    actions.append(button("Stop", "outline", True) if running else button("Find", "primary", True))
    parts.append(row("actions", actions, gap=8, sizingH="fill"))
    return col("dialog", parts, gap=16, width=600, sizingH="fixed", padding=24, cornerRadius=10, fill=t.CARD,
               stroke=t.BORDER, strokeWeight=1, strokeAlign="inside",
               effects=[{"type": "dropShadow", "color": t.SHADOW, "offset": [0, 16], "radius": 48}])


BODY_TOKENS = [("quick", 1, 1, 4, 9, True), ("brown", 2, 1, 10, 15, True), ("fox", 3, 1, 16, 19, True),
               ("kitchen", 7, 1, 30, 37, True)]
BODY_TEXT = "The quick brown fox is in the kitchen with a lamp and the wallet"


def body_page(name, overlays=(), theme="zinc-dark"):
    """body with the default analyzer and the stop words found: only kitchen is left."""
    t.use(theme)
    steps = [("stage", "StandardAnalyzer", 14), ("stage", "AutoStopWords", 1)]
    middle = tokens_pane(tokens_table([("kitchen", 7, 8, 30, 37, True)], 0), "Tokens after AutoStopWords",
                         "1 of 14: 13 were stop words")
    bar = analyzer_bar("body", "standard analyzer", "the default", "37 stop words · 44 in 5 fields")
    page = frame(name, [header(), bar, text_block(BODY_TEXT), panes(steps, 1, middle,
                                                                      token_details("kitchen", 7, 8, 30, 37, True))])
    page["children"][1:1] = list(overlays)
    return page


def analysis_stop_words():
    """The words found for body and four more fields, over 30 % of the documents."""
    t.use("zinc-dark")
    node = stop_words_dialog()
    return body_page("Analysis — stop words", modal(node, width=600, top=110))


def analysis_stop_words_running():
    t.use("zinc-dark")
    node = stop_words_dialog(running=True)
    return body_page("Analysis — finding stop words", modal(node, width=600, top=160))


# --- From the documents --------------------------------------------------------------------------------------
LOREM = "Fox budget señor a xl sku9712. Waterproof is dog the of wallet lamp table compact office…"


def analysis_value():
    """Analyze body of document 3 from the documents: for body, its own analyzer, EnglishAnalyzer; Back."""
    t.use("zinc-dark")
    tokens = [("fox", 0, 1, 0, 3, False), ("budget", 1, 1, 4, 10, False), ("señor", 2, 1, 11, 16, False),
              ("xl", 4, 2, 19, 21, False), ("sku9712", 5, 1, 22, 29, False), ("waterproof", 6, 1, 31, 41, False),
              ("dog", 8, 2, 45, 48, False), ("wallet", 11, 3, 56, 62, False), ("lamp", 12, 1, 63, 67, False),
              ("tabl", 13, 1, 68, 73, False), ("compact", 14, 1, 74, 81, False), ("offic", 15, 1, 82, 88, False)]
    steps = [("stage", "EnglishAnalyzer", 38)]
    middle = tokens_pane(tokens_table(tokens, 0, scroll=(0.0, 0.3)), "Tokens after EnglishAnalyzer", "38")
    bar = analyzer_bar("body", "EnglishAnalyzer", "its own", drop=True)
    block = text_block(LOREM, origin="doc 3 · body")
    return frame("Analysis — a document's value",
                 [header(), bar, block, panes(steps, 0, middle,
                                              token_details("fox", 0, 1, 0, 3, False))], back="Documents")


# --- States and compact ----------------------------------------------------------------------------------
def state_box(title, node, width, height):
    body = col("body", [node], sizingH="fill", height=height, sizingV="fixed", crossAlign="center",
               mainAlign="center")
    return col(f"state/{title}", [text(title, 12, t.MUTED_FG, "SemiBold"), body], gap=12, width=width,
               sizingH="fixed", padding=18, cornerRadius=8, fill=t.CARD, stroke=t.BORDER, strokeWeight=1,
               strokeAlign="inside")


def analysis_states():
    """Without an index, before the first analysis, the components loading or failed, a text too long, an
    analysis that failed."""
    t.use("zinc-dark")
    w = (WIDTH - 24) / 2
    no_index = col("no-index", [analyzer_bar("Any field", "standard analyzer", "the default", fields=False,
                                             buttons=False),
                                row("why", [icon("info", 13, t.FAINT_FG),
                                            text("No index open: any field, and no auto stop words.", 12,
                                                 t.FAINT_FG)], gap=6)], gap=10, width=w - 36, sizingH="fixed")
    first = empty_state("flask", "Analyze a text",
                        "Type a text and Analyze: each step of the analyzer, with the tokens it made.", width=340)
    loading = row("loading", [spinner(14), text("Loading the components…", 13, t.MUTED_FG)], gap=8)
    failed = alert("No loaded runtime has analysis",
                   "Install a runtime to analyze: the standard analyzer and the components come with it.",
                   [button("Install runtimes", "outline", True, "package")])
    too_long = col("long", [text_block("lorem ipsum dolor sit amet, consectetur adipiscing elit…",
                                       error=True),
                            row("e", [icon("alert-circle", 13, t.RED),
                                      text("The text is longer than 10000 characters.", 12, t.RED)], gap=6)],
                   gap=6, width=w - 36, sizingH="fixed")
    error = alert("The analysis failed", "Invalid analyzer: tokenizer 'pattern': Configuration Error: missing "
                                         "parameter 'pattern'")
    grid = col("grid", [
        row("a", [state_box("Without an index", no_index, w, 90), state_box("Before the first analysis", first, w, 90)],
            gap=24, crossAlign="min"),
        row("b", [state_box("The components loading", loading, w, 60),
                  state_box("No runtime with analysis", failed, w, 110)], gap=24, crossAlign="min"),
        row("c", [state_box("A text too long", too_long, w, 130), state_box("An analysis that failed", error, w, 130)],
            gap=24, crossAlign="min")], gap=24)
    head = col("page", [text("Analysis", 20, t.FG, "SemiBold", letterSpacing=-0.2),
                        text("Without an index, before an analysis, the components, a text too long, a failure",
                             13, t.MUTED_FG)], gap=6, sizingH="fill")
    return frame("Analysis — states", [head, grid])


def analysis_no_index():
    """No index open: the analysis works, for any field; the stop words need an index."""
    t.use("zinc-dark")
    middle = tokens_pane(tokens_table(TOKENS, 3), "Tokens after removeDuplicates", "13 · 3 stacked")
    bar = analyzer_bar("Any field", CHAIN, "the default", fields=False)
    s = Shell("Analysis")
    body = content([header("No index open: any field, the default analyzer; the search will analyze with it"), bar,
                    text_block(), panes(STEPS, 7, middle, token_details())], width=WIDTH)
    return shell("Analysis — no index", s, body, actions=None)


def analysis_compact():
    """Below the compact width: the steps as a select over the tokens, the details below them."""
    t.use("zinc-dark")
    width = 600
    bar = col("analyzer", [row("a", [text("For", 12, t.MUTED_FG), select("Any field", 150), push(),
                                     button("Analyzer", "outline", True, "settings-2"),
                                     button("Stop words", "outline", True, "ban")], gap=8, sizingH="fill"),
                           mono(CHAIN[:64] + "…", 12, t.FG)], gap=8, sizingH="fill", padding=[8, 8, 8, 12],
              cornerRadius=8, fill=t.MUTED, stroke=t.BORDER, strokeWeight=1, strokeAlign="inside")
    step = steps_bar(STEPS, 7)
    columns = [("Pos", 40, "max"), ("", 10, "min"), ("Term", width - 24 - 40 - 10 - 64 - 92, "min"),
               ("Offsets", 64, "min"), ("Type", 92, "min")]
    rows = [table_row([text(position(pos, inc), 12, t.MUTED_FG), text("", 12),
                       text(term, 12, t.MUTED_FG if inc == 0 else t.FG), text(f"{a}–{b}", 12, t.MUTED_FG),
                       text("<ALPHANUM>", 12, t.MUTED_FG)], columns, "selected" if i == 3 else "normal", padding=6)
            for i, (term, pos, inc, a, b, _) in enumerate(TOKENS[:8])]
    tbl = table("tokens", table_header(columns, 8), rows, height=300)
    more = col("details", [text("fox", 16, t.FG, "SemiBold"),
                           col("props", [prop("position", "3"), prop("increment", "0"), prop("offsets", "23–28")],
                               gap=4)], gap=8, sizingH="fill")
    body = content([header("demo"), bar, text_block(), step, tbl, divider(vertical=False), more], compact=True)
    s = Shell("Analysis", collapsed=True, opened=OPENED, enabled=READER)
    return shell("Analysis — compact", s, body, actions=[], size=(COMPACT + 56 + 40, 1000), compact=True)


FRAMES = [
    ("analysis", analysis),
    ("analysis-zinc-light", lambda: analysis("zinc-light", "Analysis, zinc light")),
    ("analysis-nord", lambda: analysis("nord", "Analysis, Nord")),
    ("analysis-hints", analysis_hints),
    ("analysis-char-filter", analysis_char_filter),
    ("analysis-analyzer-custom", analysis_analyzer_custom),
    ("analysis-analyzer-preset", analysis_analyzer_preset),
    ("analysis-analyzer-refused", analysis_analyzer_refused),
    ("analysis-picker", analysis_picker),
    ("analysis-stop-words", analysis_stop_words),
    ("analysis-stop-words-running", analysis_stop_words_running),
    ("analysis-value", analysis_value),
    ("analysis-no-index", analysis_no_index),
    ("analysis-states", analysis_states),
    ("analysis-compact", analysis_compact),
]
