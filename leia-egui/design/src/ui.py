"""The components, as src/theme.rs draws them: each a FigCraft node tree (a dict for create_node).

They read the palette in use from tokens (`t.FG`), so a frame takes the palette set before it is built.
"""

import tokens as t

# Lucide's codepoints in widgets/assets/fonts/lucide.ttf (lucide-static 1.87.0), as widgets/src/icons.rs has them.
ICON = {
    "folder-open": "", "layout-dashboard": "", "list": "", "file-text": "",
    "search": "", "git-commit": "", "shield-check": "", "flask": "",
    "package": "", "scroll-text": "", "panel-left-close": "", "panel-left-open": "",
    "minus": "", "square": "", "copy": "", "x": "", "palette": "",
    "loader": "", "chevron-down": "", "chevron-right": "", "chevron-up": "",
    "alert-circle": "", "alert-triangle": "", "info": "", "inbox": "",
    "lock": "", "circle-x": "", "refresh-cw": "", "list-filter": "",
    "ellipsis": "", "check": "", "arrow-up": "", "arrow-down": "",
    "grip-vertical": "", "ban": "", "database": "", "activity": "",
    "circle-dashed": "", "plus": "+",
    "arrow-left": "", "chevron-left": "", "list-tree": "", "waypoints": "",
    "file-down": "", "circle-dot": "",
    "pin": "\ue259", "pin-off": "\ue2b6", "eye": "\ue0ba", "hammer": "\ue0ec", "chevrons-left": "\ue072",
    "chevrons-right": "\ue073", "filter-x": "\ue3b5", "arrow-right": "\ue049", "file-search": "\ue0cb",
    "settings-2": "\ue245", "arrow-down-wide-narrow": "\ue047", "columns-3": "\ue099", "sigma": "\ue201",
    "target": "\ue180", "diamond": "\ue2d2", "search-x": "\ue4ad", "dot": "\ue44f",
    "puzzle": "\ue29c", "rotate-cw": "\ue149", "folder-x": "\ue33e", "external-link": "\ue0b9",
}

FOCUS_RING = "focus"


# --- Primitives -------------------------------------------------------------------------------
def text(s, size=13, color=None, style="Regular", **props):
    return {"type": "text", "text": s, "name": s[:24] or "text",
            "props": {"fontFamily": t.FONT, "fontStyle": style, "fontSize": size, "fill": color or t.FG, **props}}


def mono(s, size=12, color=None, **props):
    """Text in egui's monospace font, Hack: flags, hex and JSON."""
    return {"type": "text", "text": s, "name": s[:24] or "mono",
            "props": {"fontFamily": t.MONO, "fontStyle": "Regular", "fontSize": size, "fill": color or t.FG, **props}}


def wrapped(s, size=13, color=None, **props):
    return text(s, size, color or t.MUTED_FG, sizingH="fill", textAutoResize="height", lineHeight=size * 1.5,
                **props)


def icon(name, size=15, color=None):
    """A Lucide icon, as egui draws it: a glyph of the icon font."""
    return {"type": "text", "text": ICON[name], "name": f"icon/{name}",
            "props": {"fontFamily": t.ICONS, "fontStyle": "Regular", "fontSize": size, "fill": color or t.MUTED_FG,
                      "lineHeight": size}}


def box(name, children=(), **props):
    if "fill" not in props:
        props.setdefault("fills", [])
    # Unlike FigCraft's, a frame doesn't clip unless asked: focus rings and key caps reach outside.
    props.setdefault("clip", False)
    return {"type": "frame", "name": name, "props": props, "children": list(children)}


def row(name, children, gap=8, **props):
    props = {"layout": "horizontal", "gap": gap, "crossAlign": "center", "sizingH": "hug", "sizingV": "hug", **props}
    return box(name, children, **props)


def col(name, children, gap=8, **props):
    props = {"layout": "vertical", "gap": gap, "sizingH": "hug", "sizingV": "hug", **props}
    return box(name, children, **props)


def rule(vertical=False, color=None):
    if vertical:
        return {"type": "rectangle", "name": "rule", "width": 1, "props": {"fill": color or t.BORDER, "sizingV": "fill"}}
    return {"type": "rectangle", "name": "rule", "height": 1, "props": {"fill": color or t.BORDER, "sizingH": "fill"}}


def spacer():
    return box("spacer", sizingH="fill", sizingV="fill", width=1, height=1)


def push():
    """Space that pushes what follows it in a row to the right, without growing the row's height."""
    return box("push", sizingH="fill", sizingV="fixed", width=1, height=1)


def gap(size):
    return box("gap", width=size, height=size, sizingH="fixed", sizingV="fixed")


def floating(node, x, y):
    """A child placed by hand inside an auto-layout parent, over its siblings."""
    node = dict(node)
    node["props"] = {**node.get("props", {}), "absolute": True}
    node.update(x=x, y=y)
    return node


def focused(node, surface=None):
    """The keyboard focus ring: 2 px of the focus colour around the node, as theme::focus_ring.

    It is a spread shadow, which follows the node's shape only where the node is filled, so a node
    without a fill of its own takes the surface it sits on.
    """
    props = dict(node["props"])
    if "fill" not in props:
        props.pop("fills", None)
        props["fill"] = surface or t.BG
    ring = {"type": "dropShadow", "color": t.FOCUS, "offset": [0, 0], "radius": 0, "spread": 2}
    props["effects"] = props.get("effects", []) + [ring]
    return {**node, "props": props, "name": node["name"] + "/" + FOCUS_RING}


def shadow(radius=48, y=16):
    return {"type": "dropShadow", "color": t.SHADOW, "offset": [0, y], "radius": radius}


# --- Components ---------------------------------------------------------------------------------
def button(label, variant="primary", small=False, lead=None):
    fill, color, stroke = {
        "primary": (t.PRIMARY, t.PRIMARY_FG, None),
        "secondary": (t.ACCENT, t.FG, None),
        "outline": (None, t.FG, t.INPUT),
        "ghost": (None, t.MUTED_FG, None),
        "destructive": (None, t.RED, None),
    }[variant]
    props = {"cornerRadius": t.RADIUS, "padding": [6, 12, 6, 12] if small else [8, 16, 8, 16]}
    if fill:
        props["fill"] = fill
    if stroke:
        props.update(stroke=stroke, strokeWeight=1, strokeAlign="inside")
    children = [icon(lead, 14, color)] if lead else []
    children.append(text(label, 13, color, "SemiBold"))
    return row(f"button/{variant}", children, gap=6, **props)


def icon_button(name, color=None, hovered=False):
    """The 28 px square ghost button with an icon, as shell::icon_button."""
    props = {"cornerRadius": t.RADIUS}
    if hovered:
        props["fill"] = t.MUTED
    return row(f"icon-button/{name}", [icon(name, 15, color or (t.FG if hovered else t.MUTED_FG))],
               width=28, height=28, sizingH="fixed", sizingV="fixed", mainAlign="center", **props)


def kbd(key, floating_cap=False):
    """A key cap: outlined in the layout, filled when it floats over a widget (theme::paint_kbd)."""
    fill, stroke, color = (t.MUTED, t.INPUT, t.FG) if floating_cap else (None, t.BORDER, t.MUTED_FG)
    props = {"cornerRadius": 4, "stroke": stroke, "strokeWeight": 1, "strokeAlign": "inside",
             "height": 18, "sizingV": "fixed", "minWidth": 18, "padding": [0, 5, 0, 5], "mainAlign": "center"}
    if fill:
        props["fill"] = fill
    return row("kbd", [text(key, 11, color)], **props)


def cap_width(key):
    """About the width of a key cap, for placing a floating one by hand."""
    return max(18, round(6.6 * len(key)) + 10)


def capped(node, key, width):
    """A floating key cap at a node's top-right corner, as keys::cap: the node must be `width` wide."""
    return row(node["name"] + "/capped", [node, floating(kbd(key, True), width - cap_width(key) + 6, -6)], gap=0,
               clip=False)


def badge(label, tone="neutral"):
    color = {"success": t.GREEN, "warning": t.AMBER, "error": t.RED, "info": t.BLUE, "neutral": t.MUTED_FG}[tone]
    dot = {"type": "ellipse", "name": "dot", "width": 6, "height": 6, "props": {"fill": color}}
    return row(f"badge/{tone}", [dot, text(label, 12, t.FG if tone != "neutral" else t.MUTED_FG, "SemiBold")],
               gap=6, padding=[2, 8, 2, 8], cornerRadius=t.RADIUS, stroke=t.BORDER, strokeWeight=1,
               strokeAlign="inside")


def checkbox(checked, enabled=True):
    if checked:
        check = {"type": "vector", "name": "check", "path": "M0 4 L3 7 L9 0", "width": 9, "height": 7,
                 "props": {"stroke": t.PRIMARY_FG, "strokeWeight": 1.75, "fills": []}}
        return row("checkbox/on", [check], width=16, height=16, sizingH="fixed", sizingV="fixed",
                   mainAlign="center", fill=t.PRIMARY if enabled else t.FAINT_FG, cornerRadius=4)
    return box("checkbox/off", width=16, height=16, cornerRadius=4, stroke=t.INPUT, strokeWeight=1,
               strokeAlign="inside")


def radio(on):
    dot = [{"type": "ellipse", "name": "dot", "width": 8, "height": 8, "props": {"fill": t.PRIMARY}}] if on else []
    return row("radio", dot, width=16, height=16, sizingH="fixed", sizingV="fixed", mainAlign="center",
               cornerRadius=8, stroke=t.PRIMARY if on else t.INPUT, strokeWeight=1, strokeAlign="inside")


def switch(on):
    knob = {"type": "ellipse", "name": "knob", "width": 14, "height": 14, "props": {"fill": t.BG if on else t.MUTED_FG}}
    return row("switch", [knob], width=32, height=18, sizingH="fixed", sizingV="fixed", padding=2,
               mainAlign="max" if on else "min", cornerRadius=9, fill=t.PRIMARY if on else t.ACCENT)


def segmented(options, active):
    items = []
    for option in options:
        on = option == active
        props = {"padding": [4, 12, 4, 12], "cornerRadius": 4}
        if on:
            props.update(fill=t.BG)
        items.append(row(f"segment/{option}", [text(option, 12, t.FG if on else t.MUTED_FG, "SemiBold")], **props))
    return row("segmented", items, gap=2, padding=3, cornerRadius=t.RADIUS, fill=t.MUTED)


def input_field(value, placeholder=False, lead=None, trail=None, error=False, width=None):
    children = [icon(lead, 14)] if lead else []
    children.append(text(value, 13, t.FAINT_FG if placeholder else t.FG, sizingH="fill"))
    if trail:
        children.append(trail)
    props = {"padding": [8, 12, 8, 12], "cornerRadius": t.RADIUS, "stroke": t.RED if error else t.INPUT,
             "strokeWeight": 1, "strokeAlign": "inside", "fill": t.BG}
    if width:
        props.update(width=width, sizingH="fixed")
    else:
        props["sizingH"] = "fill"
    return row("input", children, gap=8, **props)


def select(value, width=320):
    return row("select", [text(value, 13, t.FG, sizingH="fill"), icon("chevron-down", 14)], width=width,
               sizingH="fixed", padding=[8, 12, 8, 12], cornerRadius=t.RADIUS, stroke=t.INPUT, strokeWeight=1,
               strokeAlign="inside", gap=12)


def progress(width, fraction, color=None, start=0.0):
    """A progress bar; `fraction` None draws the indeterminate one, a segment caught mid-sweep."""
    if fraction is None:
        start, fraction = 0.3, 0.28
    bar = {"type": "rectangle", "name": "value", "width": max(2, round(width * fraction)), "height": 6,
           "props": {"fill": color or t.PRIMARY, "cornerRadius": 3}}
    lead = [box("lead", width=round(width * start), height=6, sizingH="fixed", sizingV="fixed")] if start else []
    return row("progress", lead + [bar], width=width, height=6, sizingH="fixed", sizingV="fixed", gap=0,
               fill=t.ACCENT, cornerRadius=3)


def card(name, children, width=None, gap=20, padding=24):
    props = {"padding": padding, "cornerRadius": 8, "fill": t.CARD, "stroke": t.BORDER, "strokeWeight": 1,
             "strokeAlign": "inside"}
    if width:
        props.update(width=width, sizingH="fixed")
    else:
        props.update(sizingH="fill")
    return col(name, children, gap=gap, **props)


def popup(name, children, width, gap=4, padding=12):
    """A popup or popover: a card with the dialog's shadow (appearance.rs)."""
    return col(name, children, gap=gap, width=width, sizingH="fixed", padding=padding, cornerRadius=8,
               fill=t.CARD, stroke=t.BORDER, strokeWeight=1, strokeAlign="inside", effects=[shadow(24, 8)])


def field(label, control, description=None):
    children = [text(label, 13, t.FG, "SemiBold"), control]
    if description:
        children.append(wrapped(description, 12))
    return col(f"field/{label}", children, gap=8, sizingH="fill")


def heading(s):
    """A small heading in capitals, as the sidebar's groups and the popups have."""
    return text(s.upper(), 11, t.FAINT_FG, "SemiBold", letterSpacing=0.6)


def alert(title, body, actions=(), tone="error"):
    """An alert: a title, the reason and, if any, the actions that help (theme::alert_with)."""
    fg, soft, border, bg, glyph = {
        "error": (t.RED, t.RED_SOFT, t.RED_BORDER, t.RED_BG, "alert-circle"),
        "neutral": (t.FG, t.MUTED_FG, t.BORDER, t.CARD, "info"),
    }[tone]
    lines = [text(title, 13, fg, "SemiBold"), wrapped(body, 13, soft)]
    if actions:
        lines.append(row("actions", list(actions), gap=8))
    return row("alert", [icon(glyph, 16, fg), col("text", lines, gap=6, sizingH="fill")],
               gap=12, sizingH="fill", crossAlign="min", padding=[12, 14, 12, 14], cornerRadius=8,
               fill=bg, stroke=border, strokeWeight=1, strokeAlign="inside")


def section_title(title, description):
    return col("section", [text(title, 14, t.FG, "SemiBold"), text(description, 12, t.MUTED_FG)], gap=2)


def page_header(title, description):
    return col("header", [text(title, 20, t.FG, "SemiBold", letterSpacing=-0.2), wrapped(description, 13)],
               gap=6, sizingH="fill")


def spinner(size=14, color=None):
    return icon("loader", size, color)


def skeleton(width, height=8, on_accent=False):
    """A placeholder bar, where a row or a value is still on its way."""
    return {"type": "rectangle", "name": "skeleton", "width": width, "height": height,
            "props": {"fill": t.FAINT_FG if on_accent else t.ACCENT, "cornerRadius": height / 2}}


def tooltip(s, width=None):
    """A tooltip: a small popup beside what it explains."""
    props = {"padding": [6, 10, 6, 10], "cornerRadius": t.RADIUS, "fill": t.CARD, "stroke": t.BORDER,
             "strokeWeight": 1, "strokeAlign": "inside", "effects": [shadow(16, 4)]}
    label = wrapped(s, 12, t.FG) if width else text(s, 12, t.FG)
    if width:
        props.update(width=width, sizingH="fixed")
    return col("tooltip", [label], gap=0, **props)


def empty_state(glyph, title, body, actions=(), width=360):
    """What a list or a place shows when it has nothing, or can't have anything yet."""
    disc = row("disc", [icon(glyph, 18, t.MUTED_FG)], width=40, height=40, sizingH="fixed", sizingV="fixed",
               mainAlign="center", cornerRadius=20, fill=t.MUTED)
    children = [disc, col("text", [text(title, 14, t.FG, "SemiBold", textAlign="center"),
                                   wrapped(body, 13, textAlign="center")], gap=4, width=width,
                          sizingH="fixed", crossAlign="center")]
    if actions:
        children.append(row("actions", list(actions), gap=8))
    return col("empty", children, gap=14, crossAlign="center")


def job_row(label, fraction, detail, width=520, failed=False, actions=None, actions_width=70):
    """A job running where it was started: its label, how far it is, and Cancel (SH-6)."""
    lead = icon("circle-x", 15, t.RED) if failed else spinner(15, t.MUTED_FG)
    color = t.RED if failed else None
    labels = row("labels", [text(label, 13, t.FG, "SemiBold", sizingH="fill"),
                            text(detail, 12, t.RED if failed else t.MUTED_FG)], sizingH="fill", gap=12)
    bar = progress(width - 15 - 12 - 12 - actions_width, 1.0 if failed else fraction, color)
    if actions is None:
        actions = [button("Cancel", "ghost", True)]
    return row("job", [lead, col("text", [labels, bar], gap=8, sizingH="fill")] + list(actions), gap=12,
               width=width, sizingH="fixed", crossAlign="center")


def dialog(title, body, children=(), actions=(), width=480):
    """A modal dialog: a title, what it asks, anything to choose, and the actions (theme::dialog)."""
    header = col("header", [text(title, 16, t.FG, "SemiBold"), wrapped(body, 13)], gap=6, sizingH="fill")
    parts = [header] + list(children) + [row("actions", list(actions), gap=8, sizingH="fill")]
    return col("dialog", parts, gap=20, width=width, sizingH="fixed", padding=24, cornerRadius=10, fill=t.CARD,
               stroke=t.BORDER, strokeWeight=1, strokeAlign="inside", effects=[shadow()])


# --- Tables -------------------------------------------------------------------------------------
# A column is (title, width, align): align "min" or "max" (numbers).
def cell(child, width, align="min"):
    return row("cell", [child], width=width, sizingH="fixed", mainAlign=align)


def table_header(columns, padding=12):
    return row("head", [cell(text(title, 12, t.MUTED_FG, "SemiBold"), w, a) for title, w, a in columns],
               sizingH="fill", padding=[padding, 12, padding, 12], gap=0)


def table_row(cells, columns, state="normal", padding=10):
    """A row: `selected` while its table has the focus, `unfocused` while not, else `normal`.

    The focused selection has a mark at its left edge, so that it reads without colour too.
    """
    props = {"sizingH": "fill", "padding": [padding, 12, padding, 12], "gap": 0}
    if state == "selected":
        props["fill"] = t.ACCENT
    elif state == "unfocused":
        props["fill"] = t.MUTED
    if state == "selected":
        props.update(stroke=t.PRIMARY, strokeWeight=2, strokeAlign="inside", strokeSides=[0, 0, 0, 2],
                     padding=[padding, 12, padding, 10])
    return row(f"row/{state}", [cell(c, w, a) for c, (_, w, a) in zip(cells, columns)], **props)


def placeholder_row(columns, widths, state="normal", padding=10):
    """A row outside the loaded slice: bars of about its values' widths until they come."""
    cells = [skeleton(w, on_accent=state == "selected") if w else text("", 13) for w in widths]
    return table_row([row("bar", [c], height=16, sizingV="fixed") for c in cells], columns, state, padding)


def scrollbar(height, top, length):
    """The scroll bar of a long list: the thumb at `top`, `length` of the track (both fractions)."""
    thumb = {"type": "rectangle", "name": "thumb", "width": 6, "height": max(24, round(height * length)),
             "props": {"fill": t.INPUT, "cornerRadius": 3}}
    return col("scrollbar", [gap(round((height - thumb["height"]) * top)), thumb], gap=0, width=6, height=height,
               sizingH="fixed", sizingV="fixed")


def table(name, header, rows, width=None, height=None, scroll=None, focus=False):
    """A table in its outline: header, rule, rows. With `scroll` (top, length) and a height, a scroll bar."""
    body = []
    for i, r in enumerate(rows):
        if i:
            body.append(rule())
        body.append(r)
    props = {"cornerRadius": 8, "stroke": t.BORDER, "strokeWeight": 1, "strokeAlign": "inside", "clip": True}
    if width:
        props.update(width=width, sizingH="fixed")
    else:
        props["sizingH"] = "fill"
    if height:
        props.update(height=height, sizingV="fixed")
    children = [header, rule()] + body
    if scroll and height and width:
        head_h = 41
        children.append(floating(scrollbar(height - head_h - 8, *scroll), width - 10, head_h + 4))
    node = col(name, children, gap=0, fill=t.BG, **props)
    return focused(node) if focus else node
