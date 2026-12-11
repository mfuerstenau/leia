"""The design tokens: the palettes of src/theme.rs, and the font. Change both together.

The components read the palette in use through this module's attributes (`t.FG`), so that
`use("nord")` before a frame is built draws the whole frame in Nord. A palette's `SIDE` is the
sidebar's own, which `with side():` draws in, as `theme::in_side` does.
"""

from contextlib import contextmanager

PALETTES = {
    # shadcn/ui's zinc, dark: the first look.
    "zinc-dark": {
        "BG": "#09090b", "CARD": "#0c0c0e", "MUTED": "#18181b", "ACCENT": "#27272a",
        "BORDER": "#27272a", "INPUT": "#3f3f46", "FG": "#fafafa", "MUTED_FG": "#a1a1aa",
        "FAINT_FG": "#52525b", "PRIMARY": "#fafafa", "PRIMARY_FG": "#18181b", "PRIMARY_HOVER": "#e4e4e7",
        "RED": "#f87171", "RED_SOFT": "#fca5a5", "RED_BORDER": "#7f1d1d", "RED_BG": "#1c0b0b",
        "GREEN": "#4ade80", "AMBER": "#fbbf24", "BLUE": "#60a5fa", "FOCUS": "#d4d4d8",
        "BACKDROP": "#000000b4", "SHADOW": "#00000080",
    },
    # shadcn/ui's zinc, light.
    "zinc-light": {
        "BG": "#ffffff", "CARD": "#ffffff", "MUTED": "#f4f4f5", "ACCENT": "#f4f4f5",
        "BORDER": "#e4e4e7", "INPUT": "#d4d4d8", "FG": "#09090b", "MUTED_FG": "#71717a",
        "FAINT_FG": "#a1a1aa", "PRIMARY": "#18181b", "PRIMARY_FG": "#fafafa", "PRIMARY_HOVER": "#27272a",
        "RED": "#dc2626", "RED_SOFT": "#b91c1c", "RED_BORDER": "#fecaca", "RED_BG": "#fef2f2",
        "GREEN": "#16a34a", "AMBER": "#d97706", "BLUE": "#2563eb", "FOCUS": "#18181b",
        "BACKDROP": "#00000050", "SHADOW": "#00000028",
    },
    # Nord (nordtheme.com), as leia's nord.theme uses it.
    "nord": {
        "BG": "#2e3440", "CARD": "#323845", "MUTED": "#3b4252", "ACCENT": "#434c5e",
        "BORDER": "#434c5e", "INPUT": "#4c566a", "FG": "#eceff4", "MUTED_FG": "#a5afc2",
        "FAINT_FG": "#7b88a1", "PRIMARY": "#88c0d0", "PRIMARY_FG": "#2e3440", "PRIMARY_HOVER": "#8fbcbb",
        "RED": "#bf616a", "RED_SOFT": "#e5a3a9", "RED_BORDER": "#7a3e46", "RED_BG": "#3a3340",
        "GREEN": "#a3be8c", "AMBER": "#ebcb8b", "BLUE": "#81a1c1", "FOCUS": "#88c0d0",
        "BACKDROP": "#0000008c", "SHADOW": "#0000006e",
    },
    # Nord with Aurora's accents in Frost's place, as leia's nord-aurora.theme uses them.
    "nord-aurora": {
        "BG": "#2e3440", "CARD": "#323845", "MUTED": "#3b4252", "ACCENT": "#434c5e",
        "BORDER": "#434c5e", "INPUT": "#4c566a", "FG": "#eceff4", "MUTED_FG": "#a5afc2",
        "FAINT_FG": "#7b88a1", "PRIMARY": "#d08770", "PRIMARY_FG": "#2e3440", "PRIMARY_HOVER": "#d7a191",
        "RED": "#bf616a", "RED_SOFT": "#e5a3a9", "RED_BORDER": "#7a3e46", "RED_BG": "#3a3340",
        "GREEN": "#a3be8c", "AMBER": "#ebcb8b", "BLUE": "#b48ead", "FOCUS": "#d08770",
        "BACKDROP": "#0000008c", "SHADOW": "#0000006e",
    },
    # Navy, blue and lime on white, as leia's acronym.theme uses them; the sidebar navy.
    "acronym": {
        "BG": "#ffffff", "CARD": "#ffffff", "MUTED": "#e8edf5", "ACCENT": "#d3dceb",
        "BORDER": "#d1dceb", "INPUT": "#b7c4d6", "FG": "#00204d", "MUTED_FG": "#5c6b82",
        "FAINT_FG": "#8c99ad", "PRIMARY": "#0065e2", "PRIMARY_FG": "#ffffff", "PRIMARY_HOVER": "#0f56b8",
        "RED": "#d92c33", "RED_SOFT": "#b4232a", "RED_BORDER": "#f5c2c4", "RED_BG": "#fdf1f1",
        "GREEN": "#5e8a0a", "AMBER": "#b26b00", "BLUE": "#2d69b9", "FOCUS": "#0065e2",
        "BACKDROP": "#00000050", "SHADOW": "#00000028",
        "SIDE": {
            "BG": "#00204d", "CARD": "#00204d", "MUTED": "#153d7d", "ACCENT": "#2c4f86",
            "BORDER": "#24406b", "INPUT": "#3a5580", "FG": "#ffffff", "MUTED_FG": "#c5d3e1",
            "FAINT_FG": "#8ea3c0", "PRIMARY": "#92bd11", "PRIMARY_FG": "#00204d", "PRIMARY_HOVER": "#a6cf2a",
            "RED": "#ff6b70", "RED_SOFT": "#ffa3a6", "RED_BORDER": "#7a1f2c", "RED_BG": "#2a1a3a",
            "GREEN": "#92bd11", "AMBER": "#f2b84b", "BLUE": "#6eb0e5", "FOCUS": "#6eb0e5",
            "BACKDROP": "#0000008c", "SHADOW": "#0000006e",
        },
    },
}

FONT = "Inter"
ICONS = "lucide"
MONO = "Hack"   # egui's monospace font, from epaint_default_fonts
RADIUS = 6

# The palette in use; set by use().
BG = CARD = MUTED = ACCENT = BORDER = INPUT = FG = MUTED_FG = FAINT_FG = PRIMARY = PRIMARY_FG = ""
PRIMARY_HOVER = RED = RED_SOFT = RED_BORDER = RED_BG = GREEN = AMBER = BLUE = FOCUS = BACKDROP = SHADOW = ""
THEME = ""
SIDE = None


def use(theme):
    """Draws what is built from now on in this palette."""
    globals().update({"SIDE": None, **PALETTES[theme]}, THEME=theme)


@contextmanager
def side():
    """Draws what is built inside it in the sidebar's colours, where the palette has its own."""
    if SIDE is None:
        yield
        return
    keys = list(SIDE)
    saved = {k: globals()[k] for k in keys}
    globals().update(SIDE, SIDE=None)
    try:
        yield
    finally:
        globals().update(saved, SIDE=PALETTES[THEME]["SIDE"])


use("zinc-dark")
