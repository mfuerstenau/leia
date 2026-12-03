"""Builds design/leia-egui.figcraft and its PNGs through FigCraft's MCP server.

    python3 design/src/frames.py

The frames are those of the first look-and-feel round (README.md): the shell with the open window
(as a form, and failed) and the runtimes window (choosing, and installing with a failed download).
The tokens are those of src/theme.rs; change both together.
"""

import os

from fc import REPO, Client

# --- Tokens (shadcn/ui "zinc", dark) ------------------------------------------------------------
BG = "#09090b"
CARD = "#0c0c0e"
MUTED = "#18181b"
ACCENT = "#27272a"
BORDER = "#27272a"
INPUT = "#3f3f46"
FG = "#fafafa"
MUTED_FG = "#a1a1aa"
FAINT_FG = "#52525b"
PRIMARY = "#fafafa"
PRIMARY_FG = "#18181b"
RED = "#f87171"
GREEN = "#4ade80"
AMBER = "#fbbf24"
BLUE = "#60a5fa"
FONT = "Inter"

W, H = 1280, 800
SIDEBAR = 232


# --- Primitives -------------------------------------------------------------------------------
def text(s, size=13, color=FG, style="Regular", **props):
    return {"type": "text", "text": s, "name": s[:24],
            "props": {"fontFamily": FONT, "fontStyle": style, "fontSize": size, "fill": color, **props}}


def wrapped(s, size=13, color=MUTED_FG, **props):
    return text(s, size, color, sizingH="fill", textAutoResize="height", lineHeight=size * 1.5, **props)


def box(name, children=(), **props):
    if "fill" not in props:
        props.setdefault("fills", [])
    return {"type": "frame", "name": name, "props": props, "children": list(children)}


def row(name, children, gap=8, **props):
    props = {"layout": "horizontal", "gap": gap, "crossAlign": "center", "sizingH": "hug", "sizingV": "hug", **props}
    return box(name, children, **props)


def col(name, children, gap=8, **props):
    props = {"layout": "vertical", "gap": gap, "sizingH": "hug", "sizingV": "hug", **props}
    return box(name, children, **props)


def rule(vertical=False):
    if vertical:
        return {"type": "rectangle", "name": "rule", "width": 1, "props": {"fill": BORDER, "sizingV": "fill"}}
    return {"type": "rectangle", "name": "rule", "height": 1, "props": {"fill": BORDER, "sizingH": "fill"}}


def spacer():
    return box("spacer", sizingH="fill", sizingV="fill", width=1, height=1)


# --- Components ---------------------------------------------------------------------------------
def button(label, variant="primary", small=False):
    fill, color, stroke = {
        "primary": (PRIMARY, PRIMARY_FG, None),
        "secondary": (ACCENT, FG, None),
        "outline": (None, FG, INPUT),
        "ghost": (None, MUTED_FG, None),
        "destructive": (None, RED, None),
    }[variant]
    props = {"cornerRadius": 6, "padding": [6, 12, 6, 12] if small else [8, 16, 8, 16]}
    if fill:
        props["fill"] = fill
    if stroke:
        props.update(stroke=stroke, strokeWeight=1, strokeAlign="inside")
    return row(f"button/{variant}", [text(label, 13, color, "SemiBold")], **props)


def kbd(key):
    return row("kbd", [text(key, 11, MUTED_FG)], padding=[1, 5, 1, 5], cornerRadius=4,
               stroke=BORDER, strokeWeight=1, strokeAlign="inside")


def badge(label, tone="neutral"):
    color = {"success": GREEN, "warning": AMBER, "error": RED, "info": BLUE, "neutral": MUTED_FG}[tone]
    dot = {"type": "ellipse", "name": "dot", "width": 6, "height": 6, "props": {"fill": color}}
    return row(f"badge/{tone}", [dot, text(label, 12, FG if tone != "neutral" else MUTED_FG, "SemiBold")],
               gap=6, padding=[2, 8, 2, 8], cornerRadius=6, stroke=BORDER, strokeWeight=1, strokeAlign="inside")


def checkbox(checked, enabled=True):
    if checked:
        check = {"type": "vector", "name": "check", "path": "M0 4 L3 7 L9 0", "width": 9, "height": 7,
                 "props": {"stroke": PRIMARY_FG, "strokeWeight": 1.75, "fills": []}}
        return row("checkbox/on", [check], width=16, height=16, sizingH="fixed", sizingV="fixed",
                   mainAlign="center", fill=PRIMARY if enabled else FAINT_FG, cornerRadius=4)
    return box("checkbox/off", width=16, height=16, cornerRadius=4, stroke=INPUT, strokeWeight=1, strokeAlign="inside")


def switch(on):
    knob = {"type": "ellipse", "name": "knob", "width": 14, "height": 14, "props": {"fill": BG if on else MUTED_FG}}
    return row("switch", [knob], width=32, height=18, sizingH="fixed", sizingV="fixed", padding=2,
               mainAlign="max" if on else "min", cornerRadius=9, fill=PRIMARY if on else ACCENT)


def segmented(options, active):
    items = []
    for option in options:
        on = option == active
        props = {"padding": [4, 12, 4, 12], "cornerRadius": 4}
        if on:
            props.update(fill=BG)
        items.append(row(f"segment/{option}", [text(option, 12, FG if on else MUTED_FG, "SemiBold")], **props))
    return row("segmented", items, gap=2, padding=3, cornerRadius=6, fill=MUTED)


def input_field(value, hint=None, focused=False):
    children = [text(value, 13, FG, sizingH="fill")]
    if hint:
        children.append(kbd(hint))
    return row("input", children, sizingH="fill", padding=[8, 12, 8, 12], cornerRadius=6,
               stroke=MUTED_FG if focused else INPUT, strokeWeight=1, strokeAlign="inside")


def progress(width, fraction, color=PRIMARY):
    bar = {"type": "rectangle", "name": "value", "width": max(2, round(width * fraction)), "height": 6,
           "props": {"fill": color, "cornerRadius": 3}}
    return row("progress", [bar], width=width, height=6, sizingH="fixed", sizingV="fixed", gap=0,
               fill=ACCENT, cornerRadius=3)


def card(name, children, width=None, gap=20, padding=24):
    props = {"padding": padding, "cornerRadius": 8, "fill": CARD, "stroke": BORDER, "strokeWeight": 1,
             "strokeAlign": "inside"}
    if width:
        props.update(width=width, sizingH="fixed")
    else:
        props.update(sizingH="fill")
    return col(name, children, gap=gap, **props)


def field(label, control, description=None):
    children = [text(label, 13, FG, "SemiBold"), control]
    if description:
        children.append(wrapped(description, 12))
    return col(f"field/{label}", children, gap=8, sizingH="fill")


# --- The shell ----------------------------------------------------------------------------------
NAV = [
    ("Index", [("Open", "O", "enabled"), ("Overview", "1", "disabled"), ("Terms", "2", "disabled"),
               ("Documents", "3", "disabled"), ("Search", "4", "disabled"), ("Commits", "5", "disabled"),
               ("Check", "6", "disabled")]),
    ("Tools", [("Analysis", "7", "enabled"), ("Runtimes", "D", "enabled"), ("Log", "L", "enabled")]),
]


def nav_item(label, key, state, active):
    color = FG if active else (FAINT_FG if state == "disabled" else MUTED_FG)
    props = {"sizingH": "fill", "padding": [6, 10, 6, 10], "cornerRadius": 6, "mainAlign": "spaceBetween"}
    if active:
        props["fill"] = MUTED
    return row(f"nav/{label}", [text(label, 13, color, "SemiBold" if active else "Regular"), kbd(key)], **props)


def sidebar(active, runtimes_line, runtimes_tone):
    groups = []
    for title, items in NAV:
        groups.append(col(f"nav/{title}", [text(title.upper(), 11, FAINT_FG, "SemiBold", letterSpacing=0.6)]
                          + [nav_item(label, key, state, label == active) for label, key, state in items],
                          gap=2, sizingH="fill"))
    mark = row("mark", [text("l", 14, PRIMARY_FG, "Bold")], width=24, height=24, sizingH="fixed", sizingV="fixed",
               mainAlign="center", fill=PRIMARY, cornerRadius=6)
    brand = row("brand", [mark, col("name", [text("leia", 14, FG, "SemiBold"),
                                             text("Lucene index inspector", 11, MUTED_FG)], gap=0)],
                gap=10, padding=[4, 6, 4, 6])
    hint = col("hint", [text("No index open", 12, MUTED_FG, "SemiBold"),
                        wrapped("Open an index to browse its terms, documents and search it.", 12, FAINT_FG)],
               gap=4, sizingH="fill", padding=[0, 10, 0, 10])
    status = row("status", [badge(runtimes_line, runtimes_tone)], padding=[0, 6, 0, 6])
    return col("sidebar", [brand] + groups + [spacer(), hint, status], gap=24, width=SIDEBAR,
               sizingH="fixed", sizingV="fill", padding=[20, 12, 20, 12], fill=BG)


def topbar(crumbs, right):
    parts = []
    for i, crumb in enumerate(crumbs):
        if i:
            parts.append(text("/", 13, FAINT_FG))
        parts.append(text(crumb, 13, FG if i == len(crumbs) - 1 else MUTED_FG, "SemiBold" if i == len(crumbs) - 1 else "Regular"))
    return row("topbar", [row("crumbs", parts, gap=8), row("actions", right, gap=8)], sizingH="fill",
               height=52, sizingV="fixed", padding=[0, 24, 0, 24], mainAlign="spaceBetween")


def page_header(title, description):
    return col("header", [text(title, 20, FG, "SemiBold", letterSpacing=-0.2), wrapped(description, 13)],
               gap=6, sizingH="fill")


def shell(name, active, crumbs, actions, body, runtimes=("5 runtimes loaded", "success")):
    main = col("main", [topbar(crumbs, actions), rule(), body], gap=0, sizingH="fill", sizingV="fill", fill=BG)
    return row(name, [sidebar(active, *runtimes), rule(vertical=True), main], gap=0, width=W, height=H,
               sizingH="fixed", sizingV="fixed", crossAlign="min", fill=BG)


def content(children, width=640):
    return col("content", children, gap=24, width=width + 80, sizingH="fixed", sizingV="fill",
               padding=[32, 40, 32, 40])


# --- Open -------------------------------------------------------------------------------------
RECENT = ["~/indexes/wikipedia-en", "~/Work/leia/leia-core/build/test-indexes/demo",
          "/srv/elasticsearch/data/nodes/0/indices/k2X9a/0/index"]


def open_form(error=None):
    recent = [row(f"recent/{i}", [text(path, 13, MUTED_FG, sizingH="fill"), text(age, 12, FAINT_FG)],
                  sizingH="fill", padding=[6, 10, 6, 10], cornerRadius=6, **({"fill": MUTED} if i == 0 else {}))
              for i, (path, age) in enumerate(zip(RECENT, ["2 h ago", "yesterday", "3 days ago"]))]
    path_field = [text("Path", 13, FG, "SemiBold"),
                  input_field("~/indexes/products-2019" if error else "~/indexes/wikipedia-en", "Tab", focused=True)]
    if error:
        path_field.append(alert(*error))
    path_field.append(col("recent", [text("Recent", 12, FAINT_FG, "SemiBold")] + recent, gap=2, sizingH="fill"))
    options = row("options", [
        field("Directory", segmented(["FS", "MMAP", "NIO"], "FS"), "How Lucene reads the files."),
        col("reader", [text("Read documents", 13, FG, "SemiBold"),
                       row("switch-row", [switch(True), text("Open a reader", 13, MUTED_FG)], gap=10),
                       wrapped("Without one, only the commits and the check work.", 12)], gap=8, sizingH="fill"),
    ], gap=24, sizingH="fill", crossAlign="min")
    footer = row("footer", [text("A folder with an index, or with indexes below it.", 12, FAINT_FG, sizingH="fill"),
                            button("Open index")], sizingH="fill", gap=16)
    return card("open", [col("path", path_field, gap=8, sizingH="fill"), rule(), options, rule(), footer])


def alert(title, body, actions):
    icon = row("icon", [text("!", 11, RED, "Bold")], width=18, height=18, sizingH="fixed", sizingV="fixed",
               mainAlign="center", cornerRadius=9, stroke="#7f1d1d", strokeWeight=1, strokeAlign="inside")
    return row("alert", [icon, col("text", [text(title, 13, RED, "SemiBold"), wrapped(body, 13, "#fca5a5"),
                                            row("actions", actions, gap=8)], gap=6, sizingH="fill")],
               gap=12, sizingH="fill", crossAlign="min", padding=[12, 14, 12, 14], cornerRadius=8,
               fill="#1c0b0b", stroke="#7f1d1d", strokeWeight=1, strokeAlign="inside")


def open_frame(name, error=None):
    body = content([page_header("Open an index", "Read-only: leia never writes to an index."), open_form(error)])
    return shell(name, "Open", ["leia", "Open"], [text("No index open", 12, FAINT_FG)], body,
                 runtimes=("4 of 5 runtimes loaded", "warning") if error else ("5 runtimes loaded", "success"))


# --- Runtimes ---------------------------------------------------------------------------------
RUNTIMES = [
    ("lucene10", "Lucene 10.6.0", "9.x, 10.x", ("Loaded", "success"), "18.4 MB", False),
    ("lucene9", "Lucene 9.12.3", "8.x", ("Missing", "error"), "14.1 MB", True),
    ("lucene7", "Lucene 7.7.3", "6.x, 7.x", ("Loaded", "success"), "9.6 MB", False),
    ("lucene5", "Lucene 5.5.5", "4.x, 5.x", ("Incomplete", "warning"), "7.2 MB", True),
    ("lucene3", "Lucene 3.6.2", "2.x, 3.x", ("Loaded", "success"), "3.1 MB", False),
]
COLUMNS = [("", 28), ("Runtime", 220), ("Reads indexes of", 160), ("State", 140), ("Download", 92)]


def cell(child, width, align="min"):
    return row("cell", [child], width=width, sizingH="fixed", mainAlign=align)


def table_row(cells, selected=False):
    props = {"sizingH": "fill", "padding": [10, 12, 10, 12], "gap": 0}
    if selected:
        props["fill"] = MUTED
    return row("row", [cell(c, w, "max" if i == len(cells) - 1 else "min") for i, (c, (_, w)) in
                       enumerate(zip(cells, COLUMNS))], **props)


def runtimes_table():
    head = row("head", [cell(text(title, 12, MUTED_FG, "SemiBold"), w, "max" if i == len(COLUMNS) - 1 else "min")
                        for i, (title, w) in enumerate(COLUMNS)], sizingH="fill", padding=[8, 12, 8, 12], gap=0)
    rows = [head, rule()]
    for i, (folder, name, reads, (state, tone), size, checked) in enumerate(RUNTIMES):
        rows.append(table_row([checkbox(checked),
                               col("name", [text(name, 13, FG, "SemiBold"), text(folder, 12, FAINT_FG)], gap=2),
                               text(reads, 13, MUTED_FG), badge(state, tone),
                               text(size if checked else "—", 13, FG if checked else FAINT_FG)], selected=i == 1))
        rows.append(rule())
    rows.pop()
    return col("table", rows, gap=0, sizingH="fill", cornerRadius=8, stroke=BORDER, strokeWeight=1,
               strokeAlign="inside", clip=True)


def unused_files():
    item = row("unused", [checkbox(True),
                          col("text", [text("lucene9/lucene-core-9.11.0.jar", 13, FG, "SemiBold"),
                                       text("Listed by no runtime: left by an older leia.", 12, MUTED_FG)], gap=2,
                              sizingH="fill"),
                          text("3.9 MB", 13, MUTED_FG)], gap=12, sizingH="fill", padding=[10, 12, 10, 12],
               cornerRadius=8, stroke=BORDER, strokeWeight=1, strokeAlign="inside")
    return col("unused-files", [section_title("Unused files", "Removed with the install, unless unchecked."), item],
               gap=12, sizingH="fill")


def section_title(title, description):
    return col("section", [text(title, 14, FG, "SemiBold"), text(description, 12, MUTED_FG)], gap=2)


def select(value):
    chevron = {"type": "vector", "name": "chevron", "path": "M0 0 L4 4 L8 0", "width": 8, "height": 4,
               "props": {"stroke": MUTED_FG, "strokeWeight": 1.5, "fills": []}}
    return row("select", [text(value, 13, FG, sizingH="fill"), chevron], width=320, sizingH="fixed",
               padding=[8, 12, 8, 12], cornerRadius=6, stroke=INPUT, strokeWeight=1, strokeAlign="inside", gap=12)


def runtimes_choose():
    mirror = row("mirror", [col("label", [text("Download from", 13, FG, "SemiBold"),
                                          text("Tried first; the others follow if it fails.", 12, MUTED_FG)],
                                gap=2, sizingH="fill"),
                            select("Maven Central · repo1.maven.org")], sizingH="fill", gap=24)
    footer = row("footer", [text("2 runtimes · 7 jars · 21.3 MB to download · 1 file to remove", 13, MUTED_FG,
                                 sizingH="fill"), button("Cancel", "ghost"), button("Install 2 runtimes")],
                 sizingH="fill", gap=8)
    body = content([page_header("Runtimes", "leia reads each Lucene version with a runtime of its own, "
                                            "downloaded into ~/.local/share/leia/runtimes."),
                    runtimes_table(), unused_files(), rule(), mirror, footer], width=720)
    return shell("Runtimes — choose", "Runtimes", ["leia", "Runtimes"], [button("Read again", "outline", True)],
                 body, runtimes=("3 of 5 runtimes loaded", "warning"))


JARS = [("lucene9", [("lucene-core-9.12.3.jar", 1.0, "4.1 MB"), ("lucene-backward-codecs-9.12.3.jar", 0.38, "failed"),
                     ("lucene-queryparser-9.12.3.jar", 0.0, "waiting")]),
        ("lucene5", [("lucene-analyzers-common-5.5.5.jar", 1.0, "1.6 MB")])]


def runtimes_installing():
    groups = []
    for folder, jars in JARS:
        lines = []
        for name, fraction, note in jars:
            color = RED if note == "failed" else (GREEN if fraction == 1.0 else PRIMARY)
            lines.append(row("jar", [text(name, 13, FG, sizingH="fill"), progress(160, fraction, color),
                                     row("note", [text(note, 12, RED if note == "failed" else MUTED_FG)], width=64,
                                         sizingH="fixed", mainAlign="max")], gap=16, sizingH="fill"))
        groups.append(col(folder, [text(folder, 12, MUTED_FG, "SemiBold")] + lines, gap=10, sizingH="fill"))
    overall = col("overall", [row("labels", [text("Installing 2 runtimes", 14, FG, "SemiBold", sizingH="fill"),
                                             text("9.4 of 21.3 MB", 12, MUTED_FG)], sizingH="fill"),
                              progress(640, 0.44)], gap=10, sizingH="fill")
    install = card("install", [overall, rule()] + groups, gap=20)
    body = content([page_header("Runtimes", "leia reads each Lucene version with a runtime of its own, "
                                            "downloaded into ~/.local/share/leia/runtimes."), install], width=720)
    return shell("app", "Runtimes", ["leia", "Runtimes"], [button("Cancel install", "outline", True)], body,
                 runtimes=("3 of 5 runtimes loaded", "warning"))


def radio(on):
    dot = [{"type": "ellipse", "name": "dot", "width": 8, "height": 8, "props": {"fill": PRIMARY}}] if on else []
    return row("radio", dot, width=16, height=16, sizingH="fixed", sizingV="fixed", mainAlign="center",
               cornerRadius=8, stroke=PRIMARY if on else INPUT, strokeWeight=1, strokeAlign="inside")


def retry_dialog():
    mirrors = [("Maven Central", "repo1.maven.org", "HTTP 503 Service Unavailable", False),
               ("Google", "maven-central.storage-download.googleapis.com", None, True),
               ("Aliyun", "maven.aliyun.com", None, False)]
    options = []
    for name, host, failure, on in mirrors:
        options.append(row("mirror", [radio(on),
                                      col("text", [text(name, 13, FG, "SemiBold"),
                                                   text(failure or host, 12, RED if failure else MUTED_FG)], gap=2,
                                          sizingH="fill")],
                           gap=12, sizingH="fill", padding=[10, 12, 10, 12], cornerRadius=6,
                           stroke=MUTED_FG if on else BORDER, strokeWeight=1, strokeAlign="inside"))
    return col("dialog", [
        col("header", [text("Download failed", 16, FG, "SemiBold"),
                       wrapped("lucene-backward-codecs-9.12.3.jar could not be downloaded from Maven Central. "
                               "Retry from another mirror, skip lucene9, or stop.", 13)], gap=6, sizingH="fill"),
        col("mirrors", options, gap=8, sizingH="fill"),
        row("actions", [button("Stop install", "destructive"), spacer(), button("Skip lucene9", "outline"),
                        button("Retry from Google")], gap=8, sizingH="fill"),
    ], gap=20, width=480, sizingH="fixed", padding=24, cornerRadius=10, fill=CARD, stroke=BORDER, strokeWeight=1,
        strokeAlign="inside", effects=[{"type": "dropShadow", "color": "#00000080", "offset": [0, 16], "radius": 48}])


def runtimes_retry():
    app = runtimes_installing()
    scrim = {"type": "rectangle", "name": "scrim", "width": W, "height": H, "props": {"fill": "#000000b3"}}
    return {"type": "frame", "name": "Runtimes — retry", "width": W, "height": H,
            "props": {"fill": BG, "clip": True}, "children": [app, scrim, retry_dialog()]}


# --- Build ------------------------------------------------------------------------------------
FRAMES = [
    ("open-form", lambda: open_frame("Open — form")),
    ("open-failed", lambda: open_frame("Open — failed", (
        "No runtime reads this index",
        "It was written by Lucene 8.11, which the runtime lucene9 reads, and lucene9 isn't installed.",
        [button("Open without a reader", "outline", True), button("Install runtimes", "ghost", True)]))),
    ("runtimes-choose", runtimes_choose),
    ("runtimes-retry", runtimes_retry),
]


def main():
    design = os.path.join(REPO, "design")
    client = Client()
    try:
        for i, (slug, build) in enumerate(FRAMES):
            node = build()
            node.update(x=i * (W + 160), y=0)
            created = client.tool("create_node", outline=True, **node)
            frame = created["id"]
            if slug == "runtimes-retry":
                dialog = created["children"][2]["id"]
                client.tool("set_properties", ids=[dialog], props={"x": (W - 480) / 2, "y": 150})
            client.tool("export", ids=[frame], path=os.path.join(design, f"{slug}.png"), scale=1)
            print("frame", slug, frame)
        client.tool("save_file", path=os.path.join(design, "leia-egui.figcraft"))
    finally:
        client.close()


if __name__ == "__main__":
    main()
