//! The buttons, as shadcn/ui draws them: flat, 6 px radius, the label semibold. A size fixes the
//! height, the label's size and the padding, so that every button of a size is as high as the
//! others, whatever its label (a glyph from a fallback font, such as "…", doesn't make it higher):
//! 28 px with a 12 px label, 32 px or 36 px with a 13 px one. A field and a select are as high as
//! the buttons of their size, a regular one's by default, and so is the segmented control. Menus'
//! items are of one height too, and the window's own buttons are drawn here, at the title bar's.

use egui::{
    Color32, CornerRadius, FontId, Popup, Response, Sense, Stroke, StrokeKind, Ui, pos2, vec2,
};

use crate::{
    icons,
    theme::{self, Variant, c},
};

/// The room between an icon and the label.
const ICON_GAP: f32 = 6.0;
/// An icon's size beside a label.
const ICON: f32 = 14.0;

#[derive(Clone, Copy, Debug, PartialEq, Eq)]
pub enum Size {
    /// 28 px, a 12 px label: the title bar's.
    Compact,
    /// 32 px, a 13 px label: beside a list, in a toolbar.
    Small,
    /// 36 px, a 13 px label, as high as a field.
    Regular,
}

impl Size {
    pub const fn height(self) -> f32 {
        match self {
            Size::Compact => 28.0,
            Size::Small => 32.0,
            Size::Regular => 36.0,
        }
    }

    pub const fn text(self) -> f32 {
        match self {
            Size::Compact => 12.0,
            Size::Small | Size::Regular => 13.0,
        }
    }

    /// The padding at the label's left and right.
    pub const fn padding(self) -> f32 {
        match self {
            Size::Compact => 8.0,
            Size::Small => 12.0,
            Size::Regular => 16.0,
        }
    }

    fn font(self) -> FontId {
        FontId::new(self.text(), theme::semibold())
    }
}

/// Where a chevron goes: before the label or after it.
#[derive(Clone, Copy, Debug, PartialEq, Eq)]
pub enum Side {
    Lead,
    Trail,
}

/// A dot's width, as a status badge draws it.
const DOT: f32 = 6.0;

/// A button: an icon or a chevron, a status dot, a label and a chevron, each if any, in that order.
#[must_use]
pub struct Button<'a> {
    label: &'a str,
    variant: Variant,
    size: Size,
    lead: Option<&'a str>,
    dot: Option<Color32>,
    /// Pressed while the popup of `egui::Popup::from_toggle_button_response` is open.
    popup: bool,
    /// A chevron that turns as the popup opens.
    chevron: Option<Side>,
}

impl<'a> Button<'a> {
    pub fn new(label: &'a str) -> Self {
        Self {
            label,
            variant: Variant::Outline,
            size: Size::Regular,
            lead: None,
            dot: None,
            popup: false,
            chevron: None,
        }
    }

    pub fn variant(mut self, variant: Variant) -> Self {
        self.variant = variant;
        self
    }

    pub fn size(mut self, size: Size) -> Self {
        self.size = size;
        self
    }

    /// An icon before the label.
    pub fn lead(mut self, glyph: &'a str) -> Self {
        self.lead = Some(glyph);
        self
    }

    /// A status dot in `color` before the label.
    pub fn dot(mut self, color: Color32) -> Self {
        self.dot = Some(color);
        self
    }

    /// Opens a popup: pressed while it is open.
    pub fn popup(mut self) -> Self {
        self.popup = true;
        self
    }

    /// Opens a popup, with a chevron on `side` that turns as it opens.
    pub fn chevron(mut self, side: Side) -> Self {
        self.popup = true;
        self.chevron = Some(side);
        self
    }

    /// The parts' widths, in order, a gap between each two.
    fn parts(&self, ui: &Ui) -> Vec<f32> {
        let mut parts = Vec::new();
        if self.lead.is_some() || self.chevron == Some(Side::Lead) {
            parts.push(ICON);
        }
        if self.dot.is_some() {
            parts.push(DOT);
        }
        if !self.label.is_empty() {
            parts.push(
                ui.painter()
                    .layout_no_wrap(self.label.to_owned(), self.size.font(), c().fg)
                    .size()
                    .x,
            );
        }
        if self.chevron == Some(Side::Trail) {
            parts.push(ICON);
        }
        parts
    }

    /// The button's width: its parts', their gaps and its padding.
    pub fn width(&self, ui: &Ui) -> f32 {
        let parts = self.parts(ui);
        let gaps = ICON_GAP * parts.len().saturating_sub(1) as f32;
        parts.iter().sum::<f32>() + gaps + 2.0 * self.size.padding()
    }

    pub fn show(self, ui: &mut Ui) -> Response {
        let size = vec2(self.width(ui), self.size.height());
        let (rect, response) = ui.allocate_exact_size(size, Sense::click());
        let open = self.popup && Popup::is_id_open(ui.ctx(), Popup::default_response_id(&response));
        let enabled = ui.is_enabled();
        let look = Look::of(self.variant, response.hovered() && enabled, open);
        let alpha = if enabled { 1.0 } else { 0.5 };
        let painter = ui.painter();
        painter.rect(
            rect,
            CornerRadius::same(theme::RADIUS),
            look.fill.gamma_multiply(alpha),
            look.stroke
                .map_or(Stroke::NONE, |s| Stroke::new(1.0, s.gamma_multiply(alpha))),
            StrokeKind::Inside,
        );
        let fg = look.fg.gamma_multiply(alpha);
        let mid = rect.center().y;
        let chevron = if open {
            icons::CHEVRON_UP
        } else {
            icons::CHEVRON_DOWN
        };
        let mut x = rect.left() + self.size.padding();
        let icon = |x: &mut f32, glyph: &str| {
            theme::paint_icon(painter, pos2(*x + ICON / 2.0, mid), glyph, ICON, fg);
            *x += ICON + ICON_GAP;
        };
        let lead = if self.chevron == Some(Side::Lead) {
            Some(chevron)
        } else {
            self.lead
        };
        if let Some(glyph) = lead {
            icon(&mut x, glyph);
        }
        if let Some(color) = self.dot {
            painter.circle_filled(
                pos2(x + DOT / 2.0, mid),
                DOT / 2.0,
                color.gamma_multiply(alpha),
            );
            x += DOT + ICON_GAP;
        }
        if !self.label.is_empty() {
            let font = self.size.font();
            // Centred on the font's line, not the galley's, which a fallback glyph makes higher.
            let line = ui.fonts_mut(|f| f.row_height(&font));
            let galley = ui.painter().layout_no_wrap(self.label.to_owned(), font, fg);
            x += galley.size().x + ICON_GAP;
            ui.painter().galley_with_override_text_color(
                pos2(x - galley.size().x - ICON_GAP, mid - line / 2.0),
                galley,
                fg,
            );
        }
        if self.chevron == Some(Side::Trail) {
            theme::paint_icon(ui.painter(), pos2(x + ICON / 2.0, mid), chevron, ICON, fg);
        }
        theme::focus_ring(ui, &response, theme::RADIUS);
        if enabled {
            response.on_hover_cursor(egui::CursorIcon::PointingHand)
        } else {
            response
        }
    }
}

/// The label `label(name)` makes, its `name` cut short with "…" where a button of `size` would be
/// wider than `max`: the name whole when it fits, "…" alone at the least. The name is cut, not the
/// label, so that the words around it stay, wherever a language puts them.
pub fn fitted(ui: &Ui, size: Size, max: f32, name: &str, label: impl Fn(&str) -> String) -> String {
    let fits = |label: &str| Button::new(label).size(size).width(ui) <= max;
    let whole = label(name);
    if fits(&whole) {
        return whole;
    }
    let cut = |chars: usize| {
        let end = name
            .char_indices()
            .nth(chars)
            .map_or(name.len(), |(i, _)| i);
        label(&format!("{}…", &name[..end]))
    };
    // The most characters of the name that fit, between none and all but one.
    let (mut fit, mut over) = (0, name.chars().count());
    while over - fit > 1 {
        let mid = usize::midpoint(fit, over);
        if fits(&cut(mid)) {
            fit = mid;
        } else {
            over = mid;
        }
    }
    cut(fit)
}

/// The close button's fill under the pointer, as the desktops have it.
const CLOSE_HOVER: Color32 = Color32::from_rgb(0xe8, 0x11, 0x23);

/// A square button with an icon alone, as high as the buttons of its size; or one of the window's
/// own buttons, as wide and high as the title bar has them.
#[must_use]
pub struct IconButton<'a> {
    glyph: &'a str,
    variant: Variant,
    size: Size,
    on: bool,
    glyph_size: f32,
    /// A window button this big, the close button if so: square corners, the close one red.
    window: Option<(egui::Vec2, bool)>,
}

impl<'a> IconButton<'a> {
    pub fn new(glyph: &'a str) -> Self {
        Self {
            glyph,
            variant: Variant::Ghost,
            size: Size::Compact,
            on: false,
            glyph_size: 15.0,
            window: None,
        }
    }

    pub fn variant(mut self, variant: Variant) -> Self {
        self.variant = variant;
        self
    }

    pub fn size(mut self, size: Size) -> Self {
        self.size = size;
        self
    }

    pub fn on(mut self, on: bool) -> Self {
        self.on = on;
        self
    }

    /// The icon's size, where a glyph draws larger than the others.
    pub fn glyph_size(mut self, size: f32) -> Self {
        self.glyph_size = size;
        self
    }

    /// One of the window's own buttons, `extent` big, at the window's edge; `close` reddens.
    pub fn window(mut self, extent: egui::Vec2, close: bool) -> Self {
        self.window = Some((extent, close));
        self
    }

    pub fn show(self, ui: &mut Ui) -> Response {
        let side = self.size.height();
        let extent = self.window.map_or(vec2(side, side), |(extent, _)| extent);
        let (rect, response) = ui.allocate_exact_size(extent, Sense::click());
        let enabled = ui.is_enabled();
        let hovered = response.hovered() && enabled;
        let mut color = if !enabled {
            c().faint_fg
        } else if self.on || hovered {
            c().fg
        } else {
            c().muted_fg
        };
        if let Some((_, close)) = self.window {
            let fill = match (hovered, close) {
                (true, true) => CLOSE_HOVER,
                (true, false) => c().muted,
                (false, _) => Color32::TRANSPARENT,
            };
            if hovered && close {
                color = Color32::WHITE;
            }
            ui.painter().rect_filled(rect, 0.0, fill);
            // At the window's edge, the ring goes inside the button.
            theme::focus_ring_at(ui, &response, rect.shrink(4.0), theme::RADIUS);
        } else {
            let look = Look::of(self.variant, hovered, self.on);
            ui.painter().rect(
                rect,
                CornerRadius::same(theme::RADIUS),
                look.fill,
                look.stroke.map_or(Stroke::NONE, |s| Stroke::new(1.0, s)),
                StrokeKind::Inside,
            );
            theme::focus_ring(ui, &response, theme::RADIUS);
        }
        theme::paint_icon(
            ui.painter(),
            rect.center(),
            self.glyph,
            self.glyph_size,
            color,
        );
        if enabled && self.window.is_none() {
            response.on_hover_cursor(egui::CursorIcon::PointingHand)
        } else {
            response
        }
    }
}

/// A menu item's height.
const MENU_ITEM: f32 = Size::Compact.height();

/// An item of a menu across its width: an icon, the label and a shortcut at the right, each but
/// the label if any, the row lit under the pointer or with the focus; dimmed in a disabled `Ui`.
#[must_use]
pub struct MenuItem<'a> {
    label: &'a str,
    icon: Option<&'a str>,
    key: Option<&'a str>,
}

impl<'a> MenuItem<'a> {
    pub fn new(label: &'a str) -> Self {
        Self {
            label,
            icon: None,
            key: None,
        }
    }

    pub fn icon(mut self, glyph: &'a str) -> Self {
        self.icon = Some(glyph);
        self
    }

    pub fn key(mut self, key: &'a str) -> Self {
        self.key = Some(key);
        self
    }

    pub fn show(self, ui: &mut Ui) -> Response {
        let (rect, response) =
            ui.allocate_exact_size(vec2(ui.available_width(), MENU_ITEM), Sense::click());
        let enabled = ui.is_enabled();
        let painter = ui.painter();
        if enabled && (response.hovered() || response.has_focus()) {
            painter.rect_filled(rect, CornerRadius::same(theme::RADIUS), c().muted);
        }
        let color = if enabled { c().fg } else { c().faint_fg };
        let mid = rect.center().y;
        let mut x = rect.left() + 8.0;
        if let Some(glyph) = self.icon {
            theme::paint_icon(painter, pos2(x + ICON / 2.0, mid), glyph, ICON, color);
            x += ICON + 10.0;
        }
        // The label ends in `…` where it would run into the key or out of the item.
        let key_width = self.key.map_or(0.0, |key| {
            ui.fonts_mut(|f| {
                f.layout_no_wrap(key.to_owned(), FontId::proportional(12.0), c().faint_fg)
                    .size()
                    .x
            }) + 12.0
        });
        let mut job = egui::text::LayoutJob::simple_singleline(
            self.label.to_owned(),
            FontId::proportional(13.0),
            color,
        );
        job.wrap = egui::text::TextWrapping::truncate_at_width(
            (rect.right() - 8.0 - key_width - x).max(0.0),
        );
        let galley = ui.fonts_mut(|f| f.layout_job(job));
        let painter = ui.painter();
        painter.galley(pos2(x, mid - galley.size().y / 2.0), galley, color);
        if let Some(key) = self.key {
            painter.text(
                pos2(rect.right() - 8.0, mid),
                egui::Align2::RIGHT_CENTER,
                key,
                FontId::proportional(12.0),
                c().faint_fg,
            );
        }
        theme::focus_ring(ui, &response, theme::RADIUS);
        if enabled {
            response.on_hover_cursor(egui::CursorIcon::PointingHand)
        } else {
            response
        }
    }
}

/// An item of a menu with its label alone.
pub fn menu_item(ui: &mut Ui, label: &str) -> Response {
    MenuItem::new(label).show(ui)
}

/// A choice of a few options side by side, the chosen one raised, as high as the buttons and
/// fields of its size. Answers the option clicked, unless it is the chosen one.
#[must_use]
pub struct Segmented<'a> {
    options: &'a [&'a str],
    active: usize,
}

/// The room around the options, inside the control.
const SEGMENT_INSET: f32 = 3.0;

impl<'a> Segmented<'a> {
    pub fn new(options: &'a [&'a str], active: usize) -> Self {
        Self { options, active }
    }

    /// Its size: a field's, beside which it sits in the forms.
    const SIZE: Size = Size::Regular;

    pub fn show(self, ui: &mut Ui) -> Option<usize> {
        let font = FontId::new(Self::SIZE.text(), theme::semibold());
        let line = ui.fonts_mut(|f| f.row_height(&font));
        let galleys: Vec<_> = self
            .options
            .iter()
            .map(|o| {
                ui.painter()
                    .layout_no_wrap((*o).to_owned(), font.clone(), c().fg)
            })
            .collect();
        let pad = Self::SIZE.padding();
        let inner = Self::SIZE.height() - 2.0 * SEGMENT_INSET;
        let width = galleys.iter().map(|g| g.size().x + 2.0 * pad).sum::<f32>()
            + 2.0 * (galleys.len().saturating_sub(1)) as f32
            + 2.0 * SEGMENT_INSET;
        let (rect, whole) =
            ui.allocate_exact_size(vec2(width, Self::SIZE.height()), Sense::hover());
        ui.painter()
            .rect_filled(rect, CornerRadius::same(theme::RADIUS), c().muted);
        let mut clicked = None;
        let mut x = rect.left() + SEGMENT_INSET;
        for (i, galley) in galleys.into_iter().enumerate() {
            let on = i == self.active;
            let item = egui::Rect::from_min_size(
                pos2(x, rect.top() + SEGMENT_INSET),
                vec2(galley.size().x + 2.0 * pad, inner),
            );
            let response = ui.interact(item, whole.id.with(("leia-segment", i)), Sense::click());
            if on {
                ui.painter()
                    .rect_filled(item, CornerRadius::same(4), c().bg);
            }
            let color = if on || response.hovered() {
                c().fg
            } else {
                c().muted_fg
            };
            ui.painter().galley_with_override_text_color(
                pos2(item.left() + pad, item.center().y - line / 2.0),
                galley,
                color,
            );
            theme::focus_ring(ui, &response, 4);
            if response.clicked() && !on {
                clicked = Some(i);
            }
            x = item.right() + 2.0;
        }
        clicked
    }
}

/// How a variant looks, hovered or pressed.
struct Look {
    fill: Color32,
    fg: Color32,
    stroke: Option<Color32>,
}

impl Look {
    fn of(variant: Variant, hovered: bool, on: bool) -> Self {
        let lit = |base: Color32| {
            if on {
                c().accent
            } else if hovered {
                c().muted
            } else {
                base
            }
        };
        match variant {
            Variant::Primary => Look {
                fill: if hovered {
                    c().primary_hover
                } else {
                    c().primary
                },
                fg: c().primary_fg,
                stroke: None,
            },
            Variant::Outline => Look {
                fill: lit(Color32::TRANSPARENT),
                fg: c().fg,
                stroke: Some(c().input),
            },
            Variant::Ghost => Look {
                fill: lit(Color32::TRANSPARENT),
                fg: if hovered || on { c().fg } else { c().muted_fg },
                stroke: None,
            },
            Variant::Destructive => Look {
                fill: if hovered {
                    c().red_bg
                } else {
                    Color32::TRANSPARENT
                },
                fg: c().red,
                stroke: None,
            },
        }
    }
}

#[cfg(test)]
mod tests {
    use egui::{Pos2, RawInput, Rect};

    use super::*;
    use crate::theme::Theme;

    /// The rects of the buttons `add` draws, in order.
    fn drawn(add: impl Fn(&mut Ui) -> Vec<Response>) -> Vec<Rect> {
        let ctx = egui::Context::default();
        theme::apply(&ctx, Theme::ZincDark, true);
        let mut rects = Vec::new();
        let input = RawInput {
            screen_rect: Some(Rect::from_min_size(Pos2::ZERO, vec2(800.0, 600.0))),
            ..RawInput::default()
        };
        let mut output = ctx.run_ui(input, |ui| {
            rects = add(ui).into_iter().map(|r| r.rect).collect();
        });
        output.textures_delta.clear();
        rects
    }

    #[test]
    fn buttons_of_a_size_are_as_high_whatever_their_label() {
        for size in [Size::Compact, Size::Small, Size::Regular] {
            let rects = drawn(|ui| {
                vec![
                    Button::new("Export…").size(size).show(ui),
                    Button::new("Open document 388").size(size).show(ui),
                    Button::new("Search")
                        .size(size)
                        .variant(Variant::Ghost)
                        .show(ui),
                    Button::new("Fields")
                        .size(size)
                        .chevron(Side::Lead)
                        .show(ui),
                    Button::new("")
                        .size(size)
                        .lead(icons::DATABASE)
                        .dot(c().green)
                        .chevron(Side::Trail)
                        .show(ui),
                    Button::new("Back")
                        .size(size)
                        .lead(icons::ARROW_LEFT)
                        .show(ui),
                    IconButton::new(icons::X).size(size).show(ui),
                ]
            });
            for rect in rects {
                assert_eq!(rect.height(), size.height(), "{size:?}");
            }
        }
    }

    #[test]
    fn a_segmented_control_is_as_high_as_a_field_and_menu_items_as_each_other() {
        let rects = drawn(|ui| {
            let before = ui.cursor().top();
            Segmented::new(&["OR", "AND"], 0).show(ui);
            let segmented = ui.cursor().top() - before - ui.spacing().item_spacing.y;
            let items = vec![
                menu_item(ui, "Copy"),
                MenuItem::new("Reopen")
                    .icon(icons::ROTATE_CW)
                    .key("Ctrl+Shift+R")
                    .show(ui),
            ];
            assert_eq!(segmented, crate::widgets::field::HEIGHT);
            items
        });
        for rect in rects {
            assert_eq!(rect.height(), MENU_ITEM);
        }
    }

    #[test]
    fn an_icon_takes_its_room_beside_the_label() {
        let rects = drawn(|ui| {
            vec![
                Button::new("Back").size(Size::Small).show(ui),
                Button::new("Back")
                    .size(Size::Small)
                    .lead(icons::ARROW_LEFT)
                    .show(ui),
            ]
        });
        assert_eq!(rects[1].width() - rects[0].width(), ICON + ICON_GAP);
    }

    /// What `fitted` answers, and the width of a small button with it.
    fn fit(max: f32, name: &str, label: impl Fn(&str) -> String) -> (String, f32) {
        let out = std::cell::RefCell::new((String::new(), 0.0));
        drawn(|ui| {
            let fitted = fitted(ui, Size::Small, max, name, &label);
            let width = Button::new(&fitted).size(Size::Small).width(ui);
            *out.borrow_mut() = (fitted, width);
            vec![]
        });
        out.into_inner()
    }

    #[test]
    fn a_name_that_fits_is_kept_whole() {
        let (label, _) = fit(400.0, "title", |n| format!("Analyze for {n}"));
        assert_eq!(label, "Analyze for title");
    }

    #[test]
    fn a_long_name_is_cut_short_and_the_words_around_it_stay() {
        let name = "a_very_long_field_name_that_no_details_panel_has_room_for_at_all";
        let (label, width) = fit(220.0, name, |n| format!("Für {n} analysieren"));
        assert!(width <= 220.0, "{width}");
        assert!(label.starts_with("Für a_very"), "{label}");
        assert!(label.ends_with("… analysieren"), "{label}");
    }

    #[test]
    fn a_name_is_cut_between_characters_and_at_the_least_to_an_ellipsis() {
        let (label, width) = fit(160.0, &"äöü€😀".repeat(20), |n| format!("Docs {n}"));
        assert!(width <= 160.0, "{width}");
        assert!(label.ends_with('…'), "{label}");
        let (label, _) = fit(0.0, "name", |n| format!("Analyze for {n}"));
        assert_eq!(label, "Analyze for …");
    }
}
