"""The shell, as src/shell.rs, src/window.rs, src/appearance.rs and src/keys.rs draw it: the sidebar,
expanded or as a rail, the window's own title bar with its buttons, the Appearance popup and the
keyboard hints."""

import tokens as t
from ui import (ICON, badge, box, button, capped, col, floating, focused, gap, heading, icon, icon_button, kbd,
                popup, progress, radio, row, rule, spacer, spinner, switch, text, tooltip)

W, H = 1280, 800
SIDEBAR, RAIL = 232, 56
BAR = 44            # window::BAR, the title bar and the sidebar's top row
WINDOW_BUTTON = 46  # window::BUTTON
COMPACT = 640       # theme::COMPACT: below this content width, smaller margins and stacked columns

# The places of the sidebar: title, the TUI's key, the icon (screens/mod.rs).
INDEX = [("Open", "O", "folder-open"), ("Overview", "1", "layout-dashboard"), ("Terms", "2", "list"),
         ("Documents", "3", "file-text"), ("Search", "4", "search"), ("Commits", "5", "git-commit"),
         ("Check", "6", "shield-check")]
TOOLS = [("Analysis", "7", "flask"), ("Runtimes", "D", "package"), ("Log", "L", "scroll-text")]
TOOL_PLACES = {title for title, _, _ in TOOLS}


class Shell:
    """What the shell shows: the place, the sidebar's state, the hints, the open index."""

    def __init__(self, active="Open", collapsed=False, hints=False, focus=None, opened=None,
                 runtimes=("5 runtimes loaded", "success"), enabled=None, jobs=0, pressed=None, back=None):
        self.active = active
        self.collapsed = collapsed
        self.hints = hints
        self.focus = focus            # the name of the place or control with the keyboard focus
        self.opened = opened          # (name, "Lucene 10.3.1, with a reader") or None
        self.runtimes = runtimes
        # The places that can be entered; by default those that need no index.
        self.enabled = enabled if enabled is not None else {"Open"} | TOOL_PLACES
        self.jobs = jobs              # the jobs running, which the title bar's indicator counts (SH-6)
        self.pressed = pressed        # the title bar's button whose popover is open: "Jobs" or "Appearance"
        self.back = back              # the place a hand-off came from, which Back returns to


# --- The sidebar ------------------------------------------------------------------------------
def mark():
    return row("mark", [text("l", 14, t.PRIMARY_FG, "SemiBold")], width=24, height=24, sizingH="fixed",
               sizingV="fixed", mainAlign="center", fill=t.PRIMARY, cornerRadius=t.RADIUS)


def brand(collapsed):
    children = [mark()] if collapsed else [mark(), text("leia", 14, t.FG, "SemiBold")]
    return row("brand", children, gap=10, height=BAR, sizingV="fixed", sizingH="fill",
               padding=[0, 0, 0, 16 if collapsed else 18])


def place_color(s, title):
    if title not in s.enabled:
        return t.FAINT_FG
    return t.FG if title == s.active else t.MUTED_FG


def nav_item(s, title, key, glyph):
    active = title == s.active
    color = place_color(s, title)
    children = [icon(glyph, 15, color), text(title, 13, color, "SemiBold" if active else "Regular", sizingH="fill")]
    if s.hints:
        children.append(kbd(key))
    props = {"sizingH": "fill", "height": 30, "sizingV": "fixed", "padding": [0, 10, 0, 10],
             "cornerRadius": t.RADIUS, "gap": 10}
    if active:
        props["fill"] = t.MUTED
    node = row(f"nav/{title}", children, **props)
    return focused(node) if s.focus == title else node


def rail_item(s, title, key, glyph):
    active = title == s.active
    color = place_color(s, title)
    children = [icon(glyph, 16, color)]
    if s.hints:
        children.append(kbd(key))
    props = {"sizingH": "fill", "height": 36, "sizingV": "fixed", "mainAlign": "center", "gap": 3,
             "cornerRadius": t.RADIUS}
    if active:
        props["fill"] = t.MUTED
    node = row(f"rail/{title}", children, **props)
    return focused(node) if s.focus == title else node


def footer(s):
    line, tone = s.runtimes
    if s.collapsed:
        dot = {"type": "ellipse", "name": "dot", "width": 8, "height": 8,
               "props": {"fill": {"success": t.GREEN, "warning": t.AMBER, "error": t.RED}.get(tone, t.MUTED_FG)}}
        return row("status", [dot], sizingH="fill", height=28, sizingV="fixed", mainAlign="center")
    if s.opened:
        name, how = s.opened
        lines = [text(name, 12, t.FG, "SemiBold"), text(how, 12, t.MUTED_FG)]
    else:
        lines = [text("No index open", 12, t.MUTED_FG, "SemiBold"), text("Open an index", 12, t.FAINT_FG),
                 text("to browse and search it.", 12, t.FAINT_FG)]
    return col("footer", [col("index", lines, gap=2, padding=[0, 0, 0, 10]),
                          row("runtimes", [badge(line, tone)], padding=[0, 0, 0, 6])], gap=16)


def sidebar(s):
    groups = []
    for title, places in (("Index", INDEX), ("Tools", TOOLS)):
        if s.collapsed:
            items = [rail_item(s, *p) for p in places]
            if title == "Tools":
                items = [rule(), gap(4)] + items
            groups.append(col(f"nav/{title}", items, gap=4, sizingH="fill"))
        else:
            items = [nav_item(s, *p) for p in places]
            groups.append(col(f"nav/{title}", [col("heading", [heading(title)], padding=[8, 0, 4, 0])] + items,
                              gap=2, sizingH="fill"))
    m = 8 if s.collapsed else 12
    body = col("places", groups + [spacer(), footer(s)], gap=12 if s.collapsed else 24, sizingH="fill",
               sizingV="fill", padding=[12, m, 16, m])
    return col("sidebar", [brand(s.collapsed), body], gap=0, width=RAIL if s.collapsed else SIDEBAR,
               sizingH="fixed", sizingV="fill", fill=t.BG)


# --- The title bar ----------------------------------------------------------------------------
def window_buttons():
    buttons = []
    for glyph, size in (("minus", 15), ("square", 15), ("x", 15)):
        buttons.append(row(f"window/{glyph}", [icon(glyph, size)], width=WINDOW_BUTTON, height=BAR,
                           sizingH="fixed", sizingV="fixed", mainAlign="center"))
    return row("window-buttons", buttons, gap=0)


def capped_button(node, key, width, hints):
    """A fixed-width control with its floating key cap while the hints show (keys::cap)."""
    return capped(node, key, width) if hints else node


def titlebar(s, actions=(), compact=False):
    toggle = icon_button("panel-left-open" if s.collapsed else "panel-left-close")
    left = [row("toggle", [capped_button(toggle, "B", 28, s.hints)], padding=[0, 4, 0, 0])]
    if s.back:
        left.append(back_button(s.back))
    if not compact:
        left += [text("leia", 13, t.MUTED_FG), text("/", 13, t.FAINT_FG)]
    left.append(text(s.active, 13, t.FG, "SemiBold"))
    appearance = icon_button("palette", hovered=s.pressed == "Appearance")
    if s.focus == "Appearance":
        appearance = focused(appearance)
    indicator = [capped_button(jobs_indicator(s), "⇧J", JOBS_BUTTON, s.hints)] if s.jobs else []
    right = list(actions) + indicator + [capped_button(appearance, "T", 28, s.hints),
                             row("divider", [rule(vertical=True)], width=17, height=20, sizingH="fixed",
                                 sizingV="fixed", mainAlign="center"),
                             window_buttons()]
    return row("titlebar", [row("left", left, gap=8, padding=[0, 0, 0, 8]), spacer(), row("right", right, gap=8)],
               sizingH="fill", height=BAR, sizingV="fixed", gap=0)


def back_button(place):
    """Back to the place a hand-off came from, where it was (Alt+←)."""
    return row("back", [icon("arrow-left", 14, t.MUTED_FG), text(place, 13, t.MUTED_FG, "SemiBold")], gap=6,
               height=28, sizingV="fixed", padding=[0, 8, 0, 6], cornerRadius=t.RADIUS, stroke=t.BORDER,
               strokeWeight=1, strokeAlign="inside")


def index_status(s, compact=False):
    """What the title bar says of the open index, on a screen without actions of its own."""
    if s.opened:
        children = [badge("Lucene 10.3.1", "success")]
        if not compact:
            children.append(text(s.opened[0], 12, t.MUTED_FG))
        return [row("index", children, gap=8)]
    return [] if compact else [text("No index open", 12, t.FAINT_FG)]


# --- Running work (SH-6) -------------------------------------------------------------------------
JOBS_BUTTON = 44   # the indicator's width: a spinner and a count
JOBS_POPOVER = 360


def jobs_indicator(s):
    """The title bar's spinner and the number of jobs running; it opens their popover."""
    props = {"cornerRadius": t.RADIUS}
    if s.pressed == "Jobs":
        props["fill"] = t.MUTED
    node = row("jobs", [spinner(14, t.FG), text(str(s.jobs), 12, t.FG, "SemiBold")], gap=6, width=JOBS_BUTTON,
               height=28, sizingH="fixed", sizingV="fixed", mainAlign="center", **props)
    return focused(node) if s.focus == "Jobs" else node


def jobs_popover(jobs):
    """Every job running, with the screen it belongs to and its Cancel: (label, fraction | None, detail, place)."""
    items = []
    for label, fraction, detail, place in jobs:
        labels = row("labels", [text(label, 13, t.FG, "SemiBold", sizingH="fill"), text(detail, 12, t.MUTED_FG)],
                     gap=12, sizingH="fill")
        where = row("where", [text(place, 12, t.MUTED_FG), icon("chevron-right", 12, t.FAINT_FG)], gap=2)
        body = col("text", [labels, progress(JOBS_POPOVER - 24 - 28 - 12 - 12, fraction), where], gap=6,
                   sizingH="fill")
        items.append(row("job", [body, icon_button("x")], gap=12, sizingH="fill", crossAlign="min",
                         padding=[8, 6, 8, 6], cornerRadius=t.RADIUS))
    head = row("heading", [heading("Running"), spacer(), text(f"{len(jobs)} jobs", 12, t.FAINT_FG)],
               sizingH="fill", padding=[0, 6, 4, 6])
    return popup("jobs", [head] + items, width=JOBS_POPOVER)


def jobs_at(w):
    """Where the jobs popover opens: below the indicator, its right edge at the indicator's."""
    appearance_left, _ = appearance_at(w)
    indicator_right = appearance_left + 264 - 28 - 8
    return indicator_right - JOBS_POPOVER, BAR + 6


# --- Overlays ---------------------------------------------------------------------------------
def modal(node, size=(W, H), width=480, top=150):
    """A modal dialog over a backdrop that dims the window, centred across it."""
    w, h = size
    return [floating(box("backdrop", width=w, height=h, sizingH="fixed", sizingV="fixed", fill=t.BACKDROP), 0, 0),
            floating(node, (w - width) / 2, top)]


def place_tip(title, tip, width=280):
    """A sidebar place's tooltip, beside its item (the expanded sidebar)."""
    places = [p for p, _, _ in INDEX + TOOLS]
    i = places.index(title)
    y = BAR + 12 + 25 + 2 + i * 32
    if title in TOOL_PLACES:
        y += 24 + 25 + 2
    return floating(tooltip(tip, width), SIDEBAR + 8, y - 10)


# --- The window ---------------------------------------------------------------------------------
def content(children, width=640, compact=False):
    """The content, as main.rs lays it out: up to `width` wide, centred, with margins."""
    inner = col("column", children, gap=24, width=width, sizingH="fixed" if not compact else "fill")
    pad = [20, 20, 20, 20] if compact else [32, 40, 32, 40]
    return col("content", [inner], gap=0, sizingH="fill", sizingV="fill", crossAlign="center", padding=pad)


def shell(name, s, body, actions=None, size=(W, H), compact=False, overlays=()):
    """The whole window: sidebar, title bar and body, with the window's outline and any overlays."""
    w, h = size
    bar_actions = index_status(s, compact) if actions is None else actions
    main = col("main", [titlebar(s, bar_actions, compact), rule(), body], gap=0, sizingH="fill", sizingV="fill",
               fill=t.BG, clip=True)
    window = row("window", [sidebar(s), rule(vertical=True), main], gap=0, sizingH="fill", sizingV="fill",
                 crossAlign="min")
    layers = [window] + list(overlays)
    if s.hints:
        layers.append(legend(w, h))
    # window::outline: a hairline around the window.
    layers.append(floating(box("outline", width=w, height=h, sizingH="fixed", sizingV="fixed", stroke=t.INPUT,
                               strokeWeight=1, strokeAlign="inside"), 0, 0))
    return box(name, layers, layout="vertical", width=w, height=h, sizingH="fixed", sizingV="fixed", fill=t.BG,
               clip=True)


def legend(w, h):
    """The pill at the bottom of the window that says what the key caps mean (keys::legend)."""
    label = "Ctrl + the key shown  ·  Ctrl +/− zoom  ·  F6 next region"
    width = 400
    pill = row("legend", [kbd("Ctrl", True), text(label, 12, t.FG, "SemiBold")], gap=8, height=32, sizingV="fixed",
               width=width, sizingH="fixed", padding=[0, 12, 0, 12], cornerRadius=16, fill=t.CARD, stroke=t.BORDER,
               strokeWeight=1, strokeAlign="inside")
    return floating(pill, (w - width) / 2, h - 24 - 32)


def appearance_popup(theme="Zinc dark", reduced=False, zoom="100 %"):
    """The Appearance popup of the title bar (appearance.rs)."""
    choices = []
    for name in ("Zinc dark", "Zinc light", "Nord"):
        on = name == theme
        choices.append(row(f"theme/{name}", [radio(on), text(name, 13, t.FG, "SemiBold" if on else "Regular")],
                           gap=10, sizingH="fill", padding=[5, 6, 5, 6], cornerRadius=t.RADIUS))
    motion = row("motion", [switch(reduced), text("Reduce motion", 13, t.FG)], gap=10)
    zoom_row = row("zoom", [button("−", "outline", True), button(zoom, "ghost", True), button("+", "outline", True)],
                   gap=6)
    divider = col("divider", [rule()], sizingH="fill", padding=[8, 0, 8, 0])
    return popup("appearance", [col("heading", [heading("Theme")], padding=[0, 0, 2, 0])] + choices
                 + [divider, motion, divider, col("heading", [heading("Zoom")], padding=[0, 0, 2, 0]), zoom_row],
                 width=264)


def appearance_at(w):
    """Where the popup opens: below the Appearance button, its right edge at the button's."""
    button_right = w - 3 * WINDOW_BUTTON - 17 - 8
    return button_right - 264, BAR + 6


assert set(ICON) >= {g for _, _, g in INDEX + TOOLS}
