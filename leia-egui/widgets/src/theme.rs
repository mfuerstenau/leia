//! The look: shadcn/ui's "zinc" palette, dark, flat and quiet, as `design/src/frames.py` draws it.
//! The tokens are those of the design; change both together. The widgets are drawn here, so that
//! the screens stay declarative.

use std::sync::{
    Arc,
    atomic::{AtomicBool, AtomicU8, Ordering},
};

use egui::{
    Color32, CornerRadius, FontData, FontDefinitions, FontFamily, FontId, Frame, Margin, Rect,
    Response, RichText, Sense, Shadow, Stroke, StrokeKind, TextStyle, Ui, pos2, vec2,
};

/// The colours of a theme. The names are shadcn/ui's tokens.
pub struct Palette {
    /// The window, the sidebar.
    pub bg: Color32,
    /// Cards and dialogs.
    pub card: Color32,
    /// The active place, the segmented control, hovered ghost buttons.
    pub muted: Color32,
    pub accent: Color32,
    /// Hairlines, 1 px.
    pub border: Color32,
    /// The outlines of inputs and checkboxes.
    pub input: Color32,
    pub fg: Color32,
    /// Descriptions.
    pub muted_fg: Color32,
    /// Disabled places, hints.
    pub faint_fg: Color32,
    pub primary: Color32,
    pub primary_fg: Color32,
    pub primary_hover: Color32,
    pub red: Color32,
    pub red_soft: Color32,
    pub red_border: Color32,
    pub red_bg: Color32,
    pub green: Color32,
    pub amber: Color32,
    pub blue: Color32,
    /// The keyboard focus ring.
    pub focus: Color32,
    /// Behind a modal dialog.
    pub backdrop: Color32,
    /// The shadow of dialogs and popups, at its darkest.
    pub shadow: Color32,
    /// Built on egui's dark visuals, or its light ones.
    pub dark: bool,
    /// The sidebar's own colours, where they differ from the content's: what `in_side` draws in.
    pub side: Option<&'static Palette>,
}

const fn rgb(hex: u32) -> Color32 {
    Color32::from_rgb((hex >> 16) as u8, (hex >> 8) as u8, hex as u8)
}

/// shadcn/ui's zinc, dark: the prototype's first look.
const ZINC_DARK: Palette = Palette {
    bg: rgb(0x09090b),
    card: rgb(0x0c0c0e),
    muted: rgb(0x18181b),
    accent: rgb(0x27272a),
    border: rgb(0x27272a),
    input: rgb(0x3f3f46),
    fg: rgb(0xfafafa),
    muted_fg: rgb(0xa1a1aa),
    faint_fg: rgb(0x52525b),
    primary: rgb(0xfafafa),
    primary_fg: rgb(0x18181b),
    primary_hover: rgb(0xe4e4e7),
    red: rgb(0xf87171),
    red_soft: rgb(0xfca5a5),
    red_border: rgb(0x7f1d1d),
    red_bg: rgb(0x1c0b0b),
    green: rgb(0x4ade80),
    amber: rgb(0xfbbf24),
    blue: rgb(0x60a5fa),
    focus: rgb(0xd4d4d8),
    backdrop: Color32::from_black_alpha(180),
    shadow: Color32::from_black_alpha(128),
    dark: true,
    side: None,
};

/// shadcn/ui's zinc, light: the opposite of the dark one.
const ZINC_LIGHT: Palette = Palette {
    bg: rgb(0xffffff),
    card: rgb(0xffffff),
    muted: rgb(0xf4f4f5),
    accent: rgb(0xf4f4f5),
    border: rgb(0xe4e4e7),
    input: rgb(0xd4d4d8),
    fg: rgb(0x09090b),
    muted_fg: rgb(0x71717a),
    faint_fg: rgb(0xa1a1aa),
    primary: rgb(0x18181b),
    primary_fg: rgb(0xfafafa),
    primary_hover: rgb(0x27272a),
    red: rgb(0xdc2626),
    red_soft: rgb(0xb91c1c),
    red_border: rgb(0xfecaca),
    red_bg: rgb(0xfef2f2),
    green: rgb(0x16a34a),
    amber: rgb(0xd97706),
    blue: rgb(0x2563eb),
    focus: rgb(0x18181b),
    backdrop: Color32::from_black_alpha(80),
    shadow: Color32::from_black_alpha(40),
    dark: false,
    side: None,
};

/// Nord (nordtheme.com), as leia's `nord.theme` uses it.
const NORD: Palette = Palette {
    bg: rgb(0x2e3440),
    card: rgb(0x323845),
    muted: rgb(0x3b4252),
    accent: rgb(0x434c5e),
    border: rgb(0x434c5e),
    input: rgb(0x4c566a),
    fg: rgb(0xeceff4),
    muted_fg: rgb(0xa5afc2),
    faint_fg: rgb(0x7b88a1),
    primary: rgb(0x88c0d0),
    primary_fg: rgb(0x2e3440),
    primary_hover: rgb(0x8fbcbb),
    red: rgb(0xbf616a),
    red_soft: rgb(0xe5a3a9),
    red_border: rgb(0x7a3e46),
    red_bg: rgb(0x3a3340),
    green: rgb(0xa3be8c),
    amber: rgb(0xebcb8b),
    blue: rgb(0x81a1c1),
    focus: rgb(0x88c0d0),
    backdrop: Color32::from_black_alpha(140),
    shadow: Color32::from_black_alpha(110),
    dark: true,
    side: None,
};

/// Nord with Aurora's accents in Frost's place: Polar Night, Snow Storm text, Aurora's orange
/// leading and its purple second, as leia's `nord-aurora.theme` uses them.
const NORD_AURORA: Palette = Palette {
    primary: rgb(0xd08770),
    primary_hover: rgb(0xd7a191),
    blue: rgb(0xb48ead),
    focus: rgb(0xd08770),
    ..NORD
};

/// Acronym's sidebar: white and pale blue on navy, the active place a deeper blue, lime for the mark.
const ACRONYM_SIDE: Palette = Palette {
    bg: rgb(0x00204d),
    card: rgb(0x00204d),
    muted: rgb(0x153d7d),
    accent: rgb(0x2c4f86),
    border: rgb(0x24406b),
    input: rgb(0x3a5580),
    fg: rgb(0xffffff),
    muted_fg: rgb(0xc5d3e1),
    faint_fg: rgb(0x8ea3c0),
    primary: rgb(0x92bd11),
    primary_fg: rgb(0x00204d),
    primary_hover: rgb(0xa6cf2a),
    red: rgb(0xff6b70),
    red_soft: rgb(0xffa3a6),
    red_border: rgb(0x7a1f2c),
    red_bg: rgb(0x2a1a3a),
    green: rgb(0x92bd11),
    amber: rgb(0xf2b84b),
    blue: rgb(0x6eb0e5),
    focus: rgb(0x6eb0e5),
    backdrop: Color32::from_black_alpha(140),
    shadow: Color32::from_black_alpha(110),
    dark: true,
    side: None,
};

/// Acronym: navy, blue and lime on white, after a light console look, as leia's `acronym.theme`
/// uses them; the sidebar navy (`ACRONYM_SIDE`). The lime is darkened where it is text.
const ACRONYM: Palette = Palette {
    bg: rgb(0xffffff),
    card: rgb(0xffffff),
    muted: rgb(0xe8edf5),
    accent: rgb(0xd3dceb),
    border: rgb(0xd1dceb),
    input: rgb(0xb7c4d6),
    fg: rgb(0x00204d),
    muted_fg: rgb(0x5c6b82),
    faint_fg: rgb(0x8c99ad),
    primary: rgb(0x0065e2),
    primary_fg: rgb(0xffffff),
    primary_hover: rgb(0x0f56b8),
    red: rgb(0xd92c33),
    red_soft: rgb(0xb4232a),
    red_border: rgb(0xf5c2c4),
    red_bg: rgb(0xfdf1f1),
    green: rgb(0x5e8a0a),
    amber: rgb(0xb26b00),
    blue: rgb(0x2d69b9),
    focus: rgb(0x0065e2),
    backdrop: Color32::from_black_alpha(80),
    shadow: Color32::from_black_alpha(40),
    dark: false,
    side: Some(&ACRONYM_SIDE),
};

/// The colour themes.
#[derive(Clone, Copy, Debug, PartialEq, Eq)]
pub enum Theme {
    ZincDark,
    ZincLight,
    Nord,
    NordAurora,
    Acronym,
}

impl Theme {
    pub const ALL: [Theme; 5] = [
        Theme::ZincDark,
        Theme::ZincLight,
        Theme::Nord,
        Theme::NordAurora,
        Theme::Acronym,
    ];

    /// Its name in the settings and on the command line.
    pub fn slug(self) -> &'static str {
        match self {
            Theme::ZincDark => "zinc-dark",
            Theme::ZincLight => "zinc-light",
            Theme::Nord => "nord",              // not words: a slug
            Theme::NordAurora => "nord-aurora", // not words: a slug
            Theme::Acronym => "acronym",        // not words: a slug
        }
    }

    pub fn from_slug(slug: &str) -> Option<Theme> {
        Theme::ALL.into_iter().find(|t| t.slug() == slug)
    }

    /// The theme after this one, for Ctrl+T.
    pub fn next(self) -> Theme {
        let at = Theme::ALL.iter().position(|t| *t == self).unwrap_or(0);
        Theme::ALL[(at + 1) % Theme::ALL.len()]
    }

    pub fn palette(self) -> &'static Palette {
        match self {
            Theme::ZincDark => &ZINC_DARK,
            Theme::ZincLight => &ZINC_LIGHT,
            Theme::Nord => &NORD,
            Theme::NordAurora => &NORD_AURORA,
            Theme::Acronym => &ACRONYM,
        }
    }
}

static THEME: AtomicU8 = AtomicU8::new(0);
static REDUCED_MOTION: AtomicBool = AtomicBool::new(false);
static IN_SIDE: AtomicBool = AtomicBool::new(false);

/// The current theme.
pub fn current() -> Theme {
    Theme::ALL[usize::from(THEME.load(Ordering::Relaxed)) % Theme::ALL.len()]
}

/// The current theme's colours: the sidebar's own while `in_side` draws.
pub fn c() -> &'static Palette {
    if IN_SIDE.load(Ordering::Relaxed) {
        side()
    } else {
        current().palette()
    }
}

/// The current theme's sidebar colours, the content's where it has none of its own.
pub fn side() -> &'static Palette {
    let palette = current().palette();
    palette.side.unwrap_or(palette)
}

/// Draws `f` in the sidebar's colours: every `c()` inside it answers `side()`.
pub fn in_side<R>(f: impl FnOnce() -> R) -> R {
    struct Reset(bool);
    impl Drop for Reset {
        fn drop(&mut self) {
            IN_SIDE.store(self.0, Ordering::Relaxed);
        }
    }
    let _reset = Reset(IN_SIDE.swap(true, Ordering::Relaxed));
    f()
}

/// Switches the theme and the motion, and restyles the app.
pub fn set(ctx: &egui::Context, theme: Theme, reduced_motion: bool) {
    let index = Theme::ALL.iter().position(|t| *t == theme).unwrap_or(0);
    THEME.store(index as u8, Ordering::Relaxed);
    REDUCED_MOTION.store(reduced_motion, Ordering::Relaxed);
    apply_visuals(ctx);
}

/// Whether motion is reduced: no animations, no smooth scrolling, a still spinner.
pub fn reduced_motion() -> bool {
    REDUCED_MOTION.load(Ordering::Relaxed)
}

pub const RADIUS: u8 = 6;
const SEMIBOLD: &str = "semibold"; // not words: a font's name
const ICONS: &str = "icons"; // not words: a font's name

/// Sets the fonts, then the theme's style.
pub fn apply(ctx: &egui::Context, theme: Theme, reduced_motion: bool) {
    let mut fonts = FontDefinitions::default();
    fonts.font_data.insert(
        "inter".into(), // not words: a font's name
        Arc::new(FontData::from_static(include_bytes!(
            "../assets/fonts/Inter-Regular.ttf" // not words: a file
        ))),
    );
    fonts.font_data.insert(
        "inter-semibold".into(),
        Arc::new(FontData::from_static(include_bytes!(
            "../assets/fonts/Inter-SemiBold.ttf" // not words: a file
        ))),
    );
    fonts
        .families
        .get_mut(&FontFamily::Proportional)
        .unwrap()
        .insert(0, "inter".into()); // not words: a font's name
    fonts.families.insert(
        FontFamily::Name(SEMIBOLD.into()),
        vec!["inter-semibold".into(), "inter".into()], // not words: a font's name
    );
    // Lucide, shadcn/ui's icons (ISC, assets/fonts/Lucide-LICENSE.txt), in a family of its own.
    fonts.font_data.insert(
        "lucide".into(), // not words: a font's name
        Arc::new(FontData::from_static(include_bytes!(
            "../assets/fonts/lucide.ttf"
        ))),
    );
    fonts
        .families
        .insert(FontFamily::Name(ICONS.into()), vec!["lucide".into()]); // not words: a font's name
    ctx.set_fonts(fonts);
    set(ctx, theme, reduced_motion);
}

/// Sets the sizes, spacing, colours and motion of the whole app, from the current theme.
///
/// egui holds a dark and a light style and picks one by the system's theme, which it learns
/// only on the first frame, after this first runs: both get leia's look, and egui's theme is
/// the palette's, so that a light system doesn't bring in egui's own light style (issue #2).
fn apply_visuals(ctx: &egui::Context) {
    let c = c();
    let reduced = reduced_motion();
    ctx.set_theme(if c.dark {
        egui::ThemePreference::Dark
    } else {
        egui::ThemePreference::Light
    });
    ctx.all_styles_mut(|style| {
        style.text_styles = [
            (TextStyle::Small, FontId::proportional(12.0)),
            (TextStyle::Body, FontId::proportional(13.0)),
            (TextStyle::Button, FontId::proportional(13.0)),
            (TextStyle::Heading, FontId::new(20.0, semibold())),
            (TextStyle::Monospace, FontId::monospace(12.0)),
        ]
        .into();
        style.spacing.item_spacing = vec2(8.0, 8.0);
        style.spacing.button_padding = vec2(12.0, 6.0);
        style.spacing.interact_size.y = 18.0;
        style.spacing.combo_width = 320.0;
        style.animation_time = if reduced {
            0.0
        } else {
            egui::Style::default().animation_time
        };
        style.scroll_animation = if reduced {
            egui::style::ScrollAnimation::none()
        } else {
            egui::style::ScrollAnimation::default()
        };

        let visuals = &mut style.visuals;
        *visuals = if c.dark {
            egui::Visuals::dark()
        } else {
            egui::Visuals::light()
        };
        visuals.panel_fill = c.bg;
        visuals.window_fill = c.card;
        visuals.window_stroke = Stroke::new(1.0, c.border);
        visuals.window_corner_radius = CornerRadius::same(10);
        visuals.window_shadow = Shadow {
            offset: [0, 16],
            blur: 48,
            spread: 0,
            color: c.shadow,
        };
        visuals.popup_shadow = Shadow {
            offset: [0, 8],
            blur: 24,
            spread: 0,
            color: c.shadow.gamma_multiply(0.75),
        };
        visuals.menu_corner_radius = CornerRadius::same(RADIUS);
        visuals.extreme_bg_color = c.bg;
        visuals.faint_bg_color = c.muted;
        visuals.error_fg_color = c.red;
        visuals.warn_fg_color = c.amber;
        visuals.hyperlink_color = c.fg;
        visuals.selection.bg_fill = c.input;
        visuals.selection.stroke = Stroke::new(1.0, c.fg);
        visuals.text_cursor.stroke = Stroke::new(1.5, c.fg);
        let widgets = &mut visuals.widgets;
        for (state, bg, stroke, fg) in [
            (&mut widgets.noninteractive, c.bg, c.border, c.muted_fg),
            (&mut widgets.inactive, c.bg, c.input, c.fg),
            (&mut widgets.hovered, c.muted, c.muted_fg, c.fg),
            (&mut widgets.active, c.accent, c.fg, c.fg),
            (&mut widgets.open, c.muted, c.muted_fg, c.fg),
        ] {
            state.bg_fill = bg;
            state.weak_bg_fill = bg;
            state.bg_stroke = Stroke::new(1.0, stroke);
            state.fg_stroke = Stroke::new(1.0, fg);
            state.corner_radius = CornerRadius::same(RADIUS);
            state.expansion = 0.0;
        }
    });
}

pub fn semibold() -> FontFamily {
    FontFamily::Name(SEMIBOLD.into())
}

/// The font of the icons of `crate::icons`.
pub fn icon_font(size: f32) -> FontId {
    FontId::new(size, FontFamily::Name(ICONS.into()))
}

/// An icon of `crate::icons`, as a label.
pub fn icon(ui: &mut Ui, glyph: &str, size: f32, color: Color32) -> Response {
    ui.label(RichText::new(glyph).font(icon_font(size)).color(color))
}

/// Paints an icon centred on a point.
pub fn paint_icon(
    painter: &egui::Painter,
    center: egui::Pos2,
    glyph: &str,
    size: f32,
    color: Color32,
) {
    painter.text(
        center,
        egui::Align2::CENTER_CENTER,
        glyph,
        icon_font(size),
        color,
    );
}

/// Below this width the content is compact: smaller margins, stacked columns.
pub const COMPACT: f32 = 640.0;

/// Whether the content is compact, as the frame decided for this frame (`set_compact`).
pub fn compact(ui: &Ui) -> bool {
    ui.ctx()
        .data(|d| d.get_temp::<bool>(egui::Id::unique("leia-compact")))
        .unwrap_or(false)
}

pub fn set_compact(ctx: &egui::Context, compact: bool) {
    ctx.data_mut(|d| d.insert_temp(egui::Id::unique("leia-compact"), compact));
}

const PAGE_BOTTOM: &str = "leia-page-bottom";

/// The page's bottom edge, its margin taken off, where it is in this frame: it moves with the
/// page's scroll as the cursor does, so that what is below the cursor doesn't grow as it scrolls.
pub fn set_page_bottom(ctx: &egui::Context, bottom: f32) {
    ctx.data_mut(|d| d.insert_temp(egui::Id::unique(PAGE_BOTTOM), bottom));
}

/// The height from the cursor to the page's bottom edge, at least `min`: what a pane that fills
/// the page has. Outside a page, the clip rect's bottom with the page's margin taken off.
pub fn room_below(ui: &Ui, min: f32) -> f32 {
    let bottom = ui
        .ctx()
        .data(|d| d.get_temp::<f32>(egui::Id::unique(PAGE_BOTTOM)))
        .unwrap_or_else(|| ui.clip_rect().bottom() - 32.0);
    (bottom - ui.cursor().top()).max(min)
}

/// Text in a size and colour, regular or semibold.
pub fn text(s: impl Into<String>, size: f32, color: Color32, strong: bool) -> RichText {
    let text = RichText::new(s).size(size).color(color);
    if strong {
        text.family(semibold())
    } else {
        text
    }
}

pub fn label(
    ui: &mut Ui,
    s: impl Into<String>,
    size: f32,
    color: Color32,
    strong: bool,
) -> Response {
    let s = s.into();
    let response = ui.label(text(s.clone(), size, color, strong));
    copy_menu(ui, &response, s);
    response
}

/// A one-line label cut short with "…" where it doesn't fit; its copy menu copies it whole.
pub fn truncated(
    ui: &mut Ui,
    s: impl Into<String>,
    size: f32,
    color: Color32,
    strong: bool,
) -> Response {
    let s = s.into();
    let response = ui.add(egui::Label::new(text(s.clone(), size, color, strong)).truncate());
    copy_menu(ui, &response, s);
    response
}

/// A wrapped paragraph in the muted colour.
pub fn paragraph(ui: &mut Ui, s: impl Into<String>, size: f32, color: Color32) {
    let s = s.into();
    let response = ui.add(egui::Label::new(text(s.clone(), size, color, false)).wrap());
    copy_menu(ui, &response, s);
}

const IN_CELLS: &str = "leia-in-cells";

/// Whether what is drawn next is a table's cell, whose row has a copy menu of its own.
pub fn set_in_cells(ctx: &egui::Context, in_cells: bool) {
    ctx.data_mut(|d| d.insert_temp(egui::Id::unique(IN_CELLS), in_cells));
}

/// A right-click on a text offers to copy it, in full; a table's cells leave it to their row's.
pub fn copy_menu(ui: &Ui, response: &Response, s: String) {
    let in_cells = ui
        .ctx()
        .data(|d| d.get_temp::<bool>(egui::Id::unique(IN_CELLS)))
        .unwrap_or(false);
    if in_cells {
        return;
    }
    response.context_menu(|ui| {
        let copy = crate::words::text(ui.ctx(), crate::words::Text::Copy);
        if crate::button::menu_item(ui, &copy).clicked() {
            ui.ctx().copy_text(s);
            ui.close();
        }
    });
}

#[derive(Clone, Copy, Debug, PartialEq, Eq)]
pub enum Variant {
    Primary,
    Outline,
    Ghost,
    Destructive,
}

/// A regular button, 36 px high (`widgets::button`).
pub fn button(ui: &mut Ui, label: &str, variant: Variant) -> Response {
    crate::button::Button::new(label).variant(variant).show(ui)
}

/// A small button, 32 px high (`widgets::button`).
pub fn small_button(ui: &mut Ui, label: &str, variant: Variant) -> Response {
    crate::button::Button::new(label)
        .variant(variant)
        .size(crate::button::Size::Small)
        .show(ui)
}

/// A key cap, as the sidebar shows the keys: 18 px high, whatever the row.
pub fn kbd(ui: &mut Ui, key: &str) {
    let size = kbd_size(ui.painter(), key);
    let (rect, _) = ui.allocate_exact_size(size, Sense::hover());
    paint_kbd(ui.painter(), rect, key, false);
}

/// The size of a key cap.
pub fn kbd_size(painter: &egui::Painter, key: &str) -> egui::Vec2 {
    let galley = painter.layout_no_wrap(key.to_owned(), FontId::proportional(11.0), c().muted_fg);
    vec2((galley.size().x + 10.0).max(18.0), 18.0)
}

/// Paints a key cap into a rect: outlined in the layout, filled when it floats over a widget.
pub fn paint_kbd(painter: &egui::Painter, rect: Rect, key: &str, floating: bool) {
    let (fill, stroke, color) = if floating {
        (c().muted, c().input, c().fg)
    } else {
        (Color32::TRANSPARENT, c().border, c().muted_fg)
    };
    let galley = painter.layout_no_wrap(key.to_owned(), FontId::proportional(11.0), color);
    painter.rect(
        rect,
        CornerRadius::same(4),
        fill,
        Stroke::new(1.0, stroke),
        StrokeKind::Inside,
    );
    painter.galley(rect.center() - galley.size() / 2.0, galley, color);
}

#[derive(Clone, Copy, Debug, PartialEq, Eq)]
pub enum Tone {
    Success,
    Warning,
    Error,
    Info,
    Neutral,
}

impl Tone {
    pub fn color(self) -> Color32 {
        match self {
            Tone::Success => c().green,
            Tone::Warning => c().amber,
            Tone::Error => c().red,
            Tone::Info => c().blue,
            Tone::Neutral => c().muted_fg,
        }
    }
}

/// An outlined badge with a coloured dot, drawn as one widget so that it wraps like a word.
pub fn badge(ui: &mut Ui, label_text: &str, tone: Tone) -> Response {
    let color = if tone == Tone::Neutral {
        c().muted_fg
    } else {
        c().fg
    };
    let galley =
        ui.painter()
            .layout_no_wrap(label_text.to_owned(), FontId::new(12.0, semibold()), color);
    let size = vec2(galley.size().x + 30.0, 22.0);
    let (rect, response) = ui.allocate_exact_size(size, Sense::hover());
    let painter = ui.painter();
    painter.rect_stroke(
        rect,
        CornerRadius::same(RADIUS),
        Stroke::new(1.0, c().border),
        StrokeKind::Inside,
    );
    painter.circle_filled(pos2(rect.left() + 11.0, rect.center().y), 3.0, tone.color());
    painter.galley(
        pos2(rect.left() + 20.0, rect.center().y - galley.size().y / 2.0),
        galley,
        color,
    );
    response
}

/// A 16 px checkbox; clicking it answers a click, the caller decides.
pub fn checkbox(ui: &mut Ui, checked: bool) -> Response {
    let (rect, response) = ui.allocate_exact_size(vec2(16.0, 16.0), Sense::click());
    let painter = ui.painter();
    let hovered = response.hovered() && ui.is_enabled();
    if checked {
        painter.rect_filled(rect, CornerRadius::same(4), c().primary);
        let points = [pos2(-4.5, 0.5), pos2(-1.5, 3.5), pos2(4.5, -3.5)]
            .map(|p| rect.center() + p.to_vec2());
        painter.line(points.to_vec(), Stroke::new(1.75, c().primary_fg));
    } else {
        painter.rect_stroke(
            rect,
            CornerRadius::same(4),
            Stroke::new(1.0, if hovered { c().muted_fg } else { c().input }),
            StrokeKind::Inside,
        );
    }
    focus_ring(ui, &response, 4);
    response.on_hover_cursor(egui::CursorIcon::PointingHand)
}

/// A radio button, 16 px.
pub fn radio(ui: &mut Ui, on: bool) -> Response {
    let (rect, response) = ui.allocate_exact_size(vec2(16.0, 16.0), Sense::click());
    let painter = ui.painter();
    painter.circle_stroke(
        rect.center(),
        7.5,
        Stroke::new(1.0, if on { c().primary } else { c().input }),
    );
    if on {
        painter.circle_filled(rect.center(), 4.0, c().primary);
    }
    focus_ring(ui, &response, 8);
    response
}

/// A switch, 32 × 18 px, animated.
pub fn switch(ui: &mut Ui, on: bool) -> Response {
    let (rect, response) = ui.allocate_exact_size(vec2(32.0, 18.0), Sense::click());
    let t = ui.ctx().animate_bool_responsive(response.id, on);
    let painter = ui.painter();
    painter.rect_filled(
        rect,
        CornerRadius::same(9),
        if on { c().primary } else { c().accent },
    );
    let x = egui::lerp(rect.left() + 9.0..=rect.right() - 9.0, t);
    painter.circle_filled(
        pos2(x, rect.center().y),
        7.0,
        if on { c().bg } else { c().muted_fg },
    );
    focus_ring(ui, &response, 9);
    response.on_hover_cursor(egui::CursorIcon::PointingHand)
}

/// A segmented control, as high as a field (`widgets::button::Segmented`).
pub fn segmented(ui: &mut Ui, options: &[&str], active: usize) -> Option<usize> {
    crate::button::Segmented::new(options, active).show(ui)
}

/// A card: a bordered panel, slightly lifted from the background.
pub fn card<R>(ui: &mut Ui, add: impl FnOnce(&mut Ui) -> R) -> R {
    Frame::new()
        .fill(c().card)
        .stroke(Stroke::new(1.0, c().border))
        .corner_radius(CornerRadius::same(8))
        .inner_margin(Margin::same(24))
        .show(ui, |ui| {
            ui.set_width(ui.available_width());
            ui.spacing_mut().item_spacing.y = 20.0;
            add(ui)
        })
        .inner
}

/// The margins of an [`inset`] and a [`tile`]: 14 at the sides, 12 above and below.
pub const BOX_MARGIN: Margin = Margin::symmetric(14, 12);

/// An inset: the page's background, bordered, the width whole, for what is read in it, such as
/// a value, a plan or a report.
pub fn inset<R>(ui: &mut Ui, add: impl FnOnce(&mut Ui) -> R) -> R {
    boxed(ui, c().bg, c().border, add)
}

/// A tile: a small card, bordered in `stroke`, the width whole, such as a figure among others
/// or a callout; [`card`] is the larger one.
pub fn tile<R>(ui: &mut Ui, stroke: Color32, add: impl FnOnce(&mut Ui) -> R) -> R {
    boxed(ui, c().card, stroke, add)
}

fn boxed<R>(ui: &mut Ui, fill: Color32, stroke: Color32, add: impl FnOnce(&mut Ui) -> R) -> R {
    Frame::new()
        .fill(fill)
        .stroke(Stroke::new(1.0, stroke))
        .corner_radius(CornerRadius::same(8))
        .inner_margin(BOX_MARGIN)
        .show(ui, |ui| {
            ui.set_width(ui.available_width());
            add(ui)
        })
        .inner
}

/// A horizontal hairline across the available width.
pub fn rule(ui: &mut Ui) {
    let (rect, _) = ui.allocate_exact_size(vec2(ui.available_width(), 1.0), Sense::hover());
    ui.painter().rect_filled(rect, 0.0, c().border);
}

/// A progress bar of a fixed width.
pub fn progress(ui: &mut Ui, width: f32, fraction: f32, color: Color32) {
    let (rect, _) = ui.allocate_exact_size(vec2(width, 6.0), Sense::hover());
    let painter = ui.painter();
    painter.rect_filled(rect, CornerRadius::same(3), c().accent);
    let filled = Rect::from_min_size(
        rect.min,
        vec2((width * fraction.clamp(0.0, 1.0)).max(2.0), 6.0),
    );
    painter.rect_filled(filled, CornerRadius::same(3), color);
}

/// A progress bar without a fraction: a segment sweeping along, or, with reduced motion, standing
/// where the frames draw it.
pub fn progress_indeterminate(ui: &mut Ui, width: f32, color: Color32) {
    let (rect, _) = ui.allocate_exact_size(vec2(width, 6.0), Sense::hover());
    let painter = ui.painter();
    painter.rect_filled(rect, CornerRadius::same(3), c().accent);
    let length = width * 0.28;
    let start = if reduced_motion() {
        0.3
    } else {
        ui.ctx().request_repaint();
        // Once across in 1.6 s, entering at the left and leaving at the right.
        let t = (ui.input(|i| i.time) / 1.6).fract() as f32;
        t * (1.0 + 0.28) - 0.28
    };
    let left = rect.left() + width * start;
    let segment = Rect::from_min_max(
        pos2(left.max(rect.left()), rect.top()),
        pos2((left + length).min(rect.right()), rect.bottom()),
    );
    if segment.width() > 0.0 {
        painter.rect_filled(segment, CornerRadius::same(3), color);
    }
}

/// A titled section: a title and a muted line under it.
pub fn section_title(ui: &mut Ui, title: &str, description: &str) {
    ui.vertical(|ui| {
        ui.spacing_mut().item_spacing.y = 2.0;
        label(ui, title, 14.0, c().fg, true);
        label(ui, description, 12.0, c().muted_fg, false);
    });
}

/// The page's title and its description.
pub fn page_header(ui: &mut Ui, title: &str, description: &str) {
    ui.vertical(|ui| {
        ui.spacing_mut().item_spacing.y = 6.0;
        label(ui, title, 20.0, c().fg, true);
        paragraph(ui, description, 13.0, c().muted_fg);
    });
}

/// Lays `add` out left to right at the right edge of the row, pushed there by its width in the
/// last frame; a change of that width draws again. Unlike a right-to-left layout, it keeps the
/// order of what it adds, for the eye and for Tab.
pub fn trailing<R>(ui: &mut Ui, id: egui::Id, add: impl FnOnce(&mut Ui) -> R) -> R {
    let width: f32 = ui.ctx().data(|d| d.get_temp(id)).unwrap_or(0.0);
    ui.add_space((ui.available_width() - width).max(0.0));
    let start = ui.cursor().min.x;
    let inner = ui
        .scope(|ui| {
            ui.spacing_mut().item_spacing.x = 8.0;
            add(ui)
        })
        .inner;
    let used = ui.min_rect().right() - start;
    if (used - width).abs() > 0.5 {
        ui.ctx().data_mut(|d| d.insert_temp(id, used));
        ui.ctx()
            .request_discard("a trailing part changed its width");
    }
    inner
}

/// A spinner in the muted colour.
pub fn spinner(ui: &mut Ui, size: f32) {
    if reduced_motion() {
        // Still: egui's spinner turns, and repaints all the time to do so.
        icon(ui, crate::icons::LOADER, size, c().muted_fg);
        return;
    }
    ui.add(egui::Spinner::new().size(size).color(c().muted_fg));
}

/// Space of a fixed size.
pub fn gap(ui: &mut Ui, size: f32) {
    ui.add_space(size);
}

/// Marks a focus stop, and paints the keyboard focus ring around it while it has the focus and the
/// focus came from the keyboard.
pub fn focus_ring(ui: &Ui, response: &Response, radius: u8) {
    focus_ring_at(ui, response, response.rect, radius);
}

/// The focus ring around a rect of one's own, such as the frame around a text field.
pub fn focus_ring_at(ui: &Ui, response: &Response, rect: Rect, radius: u8) {
    crate::keys::focusable(ui.ctx(), response.id);
    if response.has_focus() && crate::keys::focus_visible(ui.ctx()) {
        ui.painter().rect_stroke(
            rect.expand(2.0),
            CornerRadius::same(radius.saturating_add(2)),
            Stroke::new(2.0, c().focus),
            StrokeKind::Inside,
        );
    }
}

/// The roles of the design's text, each a size, a colour and a weight (leia's ADR 0169).
#[derive(Clone, Copy, Debug, PartialEq, Eq)]
pub enum Role {
    /// The text of a page: 13 points.
    Body,
    /// Body text that stands out: 13 points, semibold.
    Strong,
    /// A label beside a control or in a form: 13 points, muted.
    Label,
    /// A small text in the text's colour: 12 points.
    Small,
    /// What stands beside the text, a detail or a label: 12 points, muted.
    Secondary,
    /// What can be passed over, such as a caption: 12 points, faint.
    Faint,
    /// What went wrong: 12 points, red.
    Error,
    /// A pane's title: 16 points, semibold.
    PaneTitle,
}

impl Role {
    /// The role's size, colour and whether it is semibold.
    pub fn style(self) -> (f32, Color32, bool) {
        match self {
            Role::Body => (13.0, c().fg, false),
            Role::Strong => (13.0, c().fg, true),
            Role::Label => (13.0, c().muted_fg, false),
            Role::Small => (12.0, c().fg, false),
            Role::Secondary => (12.0, c().muted_fg, false),
            Role::Faint => (12.0, c().faint_fg, false),
            Role::Error => (12.0, c().red, false),
            Role::PaneTitle => (16.0, c().fg, true),
        }
    }
}

/// `s` as `role` reads, whole, with its copy menu.
pub fn role(ui: &mut Ui, role: Role, s: impl Into<String>) -> Response {
    let (size, color, strong) = role.style();
    label(ui, s, size, color, strong)
}

/// `s` as `role` reads, on one line, cut short with "…" where it doesn't fit.
pub fn role_cut(ui: &mut Ui, role: Role, s: impl Into<String>) -> Response {
    let (size, color, strong) = role.style();
    truncated(ui, s, size, color, strong)
}

/// `s` as `role` reads, wrapped where it doesn't fit, with its copy menu.
pub fn role_wrap(ui: &mut Ui, role: Role, s: impl Into<String>) {
    let (size, color, strong) = role.style();
    let s = s.into();
    let response = ui.add(egui::Label::new(text(s.clone(), size, color, strong)).wrap());
    copy_menu(ui, &response, s);
}

/// A wrapped value in monospace, 12 points, with its copy menu.
pub fn mono(ui: &mut Ui, s: &str, color: Color32) -> Response {
    let response =
        ui.add(egui::Label::new(RichText::new(s).monospace().size(12.0).color(color)).wrap());
    copy_menu(ui, &response, s.to_owned());
    response
}

#[cfg(test)]
mod tests {
    use super::*;

    fn contrast(a: Color32, b: Color32) -> f32 {
        fn luminance(c: Color32) -> f32 {
            let lin = |v: u8| {
                let v = f32::from(v) / 255.0;
                if v <= 0.039_28 {
                    v / 12.92
                } else {
                    ((v + 0.055) / 1.055).powf(2.4)
                }
            };
            0.2126 * lin(c.r()) + 0.7152 * lin(c.g()) + 0.0722 * lin(c.b())
        }
        let (la, lb) = (luminance(a), luminance(b));
        (la.max(lb) + 0.05) / (la.min(lb) + 0.05)
    }

    #[test]
    fn only_acronym_has_a_sidebar_of_its_own() {
        for theme in Theme::ALL {
            assert_eq!(
                theme.palette().side.is_some(),
                theme == Theme::Acronym,
                "{theme:?}"
            );
        }
    }

    #[test]
    fn acronyms_text_reads_on_its_content_and_on_its_sidebar() {
        for palette in [&ACRONYM, &ACRONYM_SIDE] {
            for text in [palette.fg, palette.muted_fg, palette.red, palette.green] {
                assert!(
                    contrast(text, palette.bg) >= 4.0,
                    "{text:?} on {:?}",
                    palette.bg
                );
            }
            assert!(contrast(palette.faint_fg, palette.bg) >= 2.8);
            assert!(contrast(palette.primary_fg, palette.primary) >= 4.5);
        }
    }

    /// The look is set before the first frame, where egui doesn't know the system's theme yet;
    /// a system theme other than the palette's must not swap in egui's own style (issue #2).
    #[test]
    fn the_systems_theme_doesnt_replace_the_palettes_look() {
        for (theme, system) in [
            (Theme::ZincDark, egui::Theme::Light),
            (Theme::ZincLight, egui::Theme::Dark),
        ] {
            let ctx = egui::Context::default();
            apply(&ctx, theme, true);
            let mut output = ctx.run_ui(
                egui::RawInput {
                    system_theme: Some(system),
                    ..Default::default()
                },
                |_| {},
            );
            output.textures_delta.clear();
            let visuals = &ctx.global_style().visuals;
            assert_eq!(visuals.dark_mode, theme.palette().dark, "{theme:?}");
            assert_eq!(visuals.window_fill, theme.palette().card, "{theme:?}");
        }
    }

    #[test]
    fn in_side_is_undone_after_it_even_nested() {
        in_side(|| {
            in_side(|| assert!(IN_SIDE.load(Ordering::Relaxed)));
            assert!(IN_SIDE.load(Ordering::Relaxed));
        });
        assert!(!IN_SIDE.load(Ordering::Relaxed));
    }

    #[test]
    fn an_inset_and_a_tile_take_the_width_within_their_margins_and_border() {
        crate::layout::tests::frame(|ui| {
            let width = ui.available_width();
            let inner = inset(ui, |ui| ui.available_width());
            assert_eq!(inner, width - 30.0);
            let inner = crate::layout::cell(ui, 200.0, 0.0, egui::Align::Min, |ui| {
                tile(ui, c().amber, |ui| ui.min_rect().width())
            });
            assert_eq!(inner, 200.0 - 30.0);
        });
    }

    #[test]
    fn a_wrapped_role_grows_below_its_first_line() {
        crate::layout::tests::frame(|ui| {
            let one = ui
                .scope(|ui| role_wrap(ui, Role::Secondary, "x"))
                .response
                .rect; // not words
            let many = ui
                .allocate_ui(egui::vec2(80.0, 400.0), |ui| {
                    role_wrap(ui, Role::Secondary, "a text that wraps in eighty points"); // not words
                    ui.min_rect()
                })
                .inner;
            assert!(many.height() > one.height());
            assert_eq!(Role::Label.style(), (13.0, c().muted_fg, false));
        });
    }
}
