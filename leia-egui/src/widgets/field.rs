//! A one-line text field as the frames draw it: an outline, an icon before the text if any, and a
//! red outline while its value is refused (with `alert::field_error` under it).

use egui::{Align, Frame, Id, Layout, Margin, Response, Stroke, TextEdit, Ui, vec2};

use super::button::Size;
use crate::theme::{self, c};

/// A field's height, as a regular button's (`widgets::button::Size::Regular`); a small field's is
/// a small button's, beside them in a toolbar.
pub const HEIGHT: f32 = Size::Regular.height();
/// The room at the text's left and right.
const PAD_X: i8 = 12;

pub struct TextField<'a> {
    id: Id,
    text: &'a mut String,
    hint: &'a str,
    lead: Option<&'a str>,
    error: bool,
    width: Option<f32>,
    size: Size,
    password: bool,
}

impl<'a> TextField<'a> {
    pub fn new(id_salt: impl std::hash::Hash + std::fmt::Debug, text: &'a mut String) -> Self {
        Self {
            id: Id::unique(("leia-field", id_salt)),
            text,
            hint: "",
            lead: None,
            error: false,
            width: None,
            size: Size::Regular,
            password: false,
        }
    }

    /// Its text shown as dots: a password.
    pub fn password(mut self, password: bool) -> Self {
        self.password = password;
        self
    }

    /// The text edit's id, to give it the focus.
    pub fn id(&self) -> Id {
        self.id
    }

    pub fn hint(mut self, hint: &'a str) -> Self {
        self.hint = hint;
        self
    }

    /// An icon before the text.
    pub fn lead(mut self, glyph: &'a str) -> Self {
        self.lead = Some(glyph);
        self
    }

    pub fn error(mut self, error: bool) -> Self {
        self.error = error;
        self
    }

    /// As high as the buttons of `size`, with which it shares a row.
    pub fn size(mut self, size: Size) -> Self {
        self.size = size;
        self
    }

    /// The field's width; else all that is left.
    pub fn width(mut self, width: f32) -> Self {
        self.width = Some(width);
        self
    }

    /// Draws the field; answers the text edit's response.
    pub fn show(self, ui: &mut Ui) -> Response {
        let focused = ui.memory(|m| m.has_focus(self.id));
        let stroke = match (self.error, focused) {
            (true, _) => c().red,
            (false, true) => c().muted_fg,
            (false, false) => c().input,
        };
        let width = self.width.unwrap_or_else(|| ui.available_width());
        let shown = frame(ui, width, self.size.height(), stroke, |ui| {
            if let Some(glyph) = self.lead {
                theme::icon(ui, glyph, 14.0, c().muted_fg);
            }
            let edit = TextEdit::singleline(self.text)
                .id(self.id)
                .password(self.password)
                .frame(Frame::NONE)
                .margin(Margin::ZERO)
                .font(egui::FontId::proportional(13.0))
                .text_color(c().fg)
                .hint_text(theme::text(self.hint, 13.0, c().faint_fg, false))
                .desired_width(ui.available_width())
                .min_size(vec2(0.0, ui.available_height()))
                .align(egui::Align2::LEFT_CENTER);
            ui.add(edit)
        });
        theme::focus_ring_at(ui, &shown.inner, shown.response.rect, theme::RADIUS);
        shown.inner
    }
}

/// A field's outline, `width` wide and `height` high, its stroke in `stroke`: `add` lays its
/// content out left to right, centred, between the paddings. Every field is drawn in one.
pub fn frame<R>(
    ui: &mut Ui,
    width: f32,
    height: f32,
    stroke: egui::Color32,
    add: impl FnOnce(&mut Ui) -> R,
) -> egui::InnerResponse<R> {
    let frame = Frame::new()
        .fill(c().bg)
        .stroke(Stroke::new(1.0, stroke))
        .corner_radius(theme::RADIUS)
        .inner_margin(Margin::symmetric(PAD_X, 0));
    // The stroke is outside the inner margin: the content gets what both leave.
    let inner = vec2(
        width - frame.total_margin().sum().x,
        height - frame.total_margin().sum().y,
    );
    frame.show(ui, |ui| {
        ui.allocate_ui_with_layout(inner, Layout::left_to_right(Align::Center), |ui| {
            ui.set_min_size(inner);
            ui.spacing_mut().item_spacing.x = 8.0;
            add(ui)
        })
        .inner
    })
}

/// A choice of a few values, outlined like a field, with a chevron, as high as the fields and
/// buttons of its size: a field's by default, a small button's in a toolbar of them.
#[must_use]
pub struct Select<'a> {
    id: Id,
    value: &'a str,
    options: &'a [&'a str],
    width: f32,
    size: Size,
}

impl<'a> Select<'a> {
    pub fn new(
        id_salt: impl std::hash::Hash + std::fmt::Debug,
        value: &'a str,
        options: &'a [&'a str],
    ) -> Self {
        Self {
            id: Id::unique(("leia-select", id_salt)),
            value,
            options,
            width: 160.0,
            size: Size::Regular,
        }
    }

    /// Its width, the chevron's included.
    pub fn width(mut self, width: f32) -> Self {
        self.width = width;
        self
    }

    pub fn size(mut self, size: Size) -> Self {
        self.size = size;
        self
    }

    /// Draws it; answers the option chosen.
    pub fn show(self, ui: &mut Ui) -> Option<usize> {
        let mut chosen = None;
        let combo = ui.scope(|ui| {
            let height = self.size.height();
            let font = egui::FontId::proportional(13.0);
            let row = ui.fonts_mut(|f| f.row_height(&font));
            ui.spacing_mut().interact_size.y = height;
            ui.spacing_mut().button_padding.y = ((height - row) / 2.0).max(0.0);
            egui::ComboBox::from_id_salt(self.id)
                .width(self.width)
                .height(240.0)
                .selected_text(theme::text(self.value, 13.0, c().fg, false))
                .icon(chevron)
                .show_ui(ui, |ui| {
                    for (i, option) in self.options.iter().enumerate() {
                        if ui
                            .selectable_label(*option == self.value, *option)
                            .clicked()
                        {
                            chosen = Some(i);
                        }
                    }
                })
                .response
        });
        theme::focus_ring(ui, &combo.inner, theme::RADIUS);
        chosen
    }
}

/// A select of a field's height, `width` wide; answers the option chosen.
pub fn select(
    ui: &mut Ui,
    id_salt: impl std::hash::Hash + std::fmt::Debug,
    width: f32,
    value: &str,
    options: &[&str],
) -> Option<usize> {
    Select::new(id_salt, value, options).width(width).show(ui)
}

/// The chevron of a select, for `egui::ComboBox::icon`: up while it is open.
pub fn chevron(ui: &Ui, rect: egui::Rect, _: &egui::style::WidgetVisuals, open: bool) {
    let glyph = if open {
        crate::icons::CHEVRON_UP
    } else {
        crate::icons::CHEVRON_DOWN
    };
    theme::paint_icon(ui.painter(), rect.center(), glyph, 14.0, c().muted_fg);
}

#[cfg(test)]
mod tests {
    use egui::{Pos2, RawInput, Rect};

    use super::*;
    use crate::theme::Theme;

    /// The rect a field takes in a column `column` wide, with `width` set or not.
    fn drawn(column: f32, width: Option<f32>) -> Rect {
        let ctx = egui::Context::default();
        theme::apply(&ctx, Theme::ZincDark, true);
        let mut rect = Rect::NOTHING;
        let input = RawInput {
            screen_rect: Some(Rect::from_min_size(Pos2::ZERO, vec2(800.0, 600.0))),
            ..RawInput::default()
        };
        let mut output = ctx.run_ui(input, |ui| {
            let mut text = String::new();
            rect = ui
                .allocate_ui_with_layout(vec2(column, 100.0), Layout::top_down(Align::Min), |ui| {
                    let mut field = TextField::new("f", &mut text)
                        .hint("Filter fields…")
                        .lead(crate::icons::LIST_FILTER);
                    if let Some(w) = width {
                        field = field.width(w);
                    }
                    field.show(ui);
                    ui.min_rect()
                })
                .inner;
        });
        output.textures_delta.clear();
        rect
    }

    #[test]
    fn a_field_ends_where_its_column_does() {
        let rect = drawn(212.0, None);
        assert_eq!(rect.width(), 212.0);
        assert_eq!(rect.height(), HEIGHT);
    }

    #[test]
    fn a_select_is_as_high_as_a_field_or_a_small_button_and_leaves_the_spacing_alone() {
        let ctx = egui::Context::default();
        theme::apply(&ctx, Theme::ZincDark, true);
        let (mut height, mut small, mut after) = (0.0, 0.0, 0.0);
        let input = RawInput {
            screen_rect: Some(Rect::from_min_size(Pos2::ZERO, vec2(800.0, 600.0))),
            ..RawInput::default()
        };
        let mut output = ctx.run_ui(input, |ui| {
            let before = ui.cursor().top();
            select(ui, "x", 130.0, "INFO", &["INFO", "FINE"]);
            height = ui.cursor().top() - before - ui.spacing().item_spacing.y;
            let before = ui.cursor().top();
            Select::new("y", "INFO", &["INFO"])
                .size(Size::Small)
                .show(ui);
            small = ui.cursor().top() - before - ui.spacing().item_spacing.y;
            after = ui.spacing().interact_size.y;
        });
        output.textures_delta.clear();
        assert_eq!(height, HEIGHT);
        assert_eq!(small, Size::Small.height());
        assert_eq!(after, ctx.global_style().spacing.interact_size.y);
    }

    #[test]
    fn a_select_is_as_wide_as_asked() {
        let ctx = egui::Context::default();
        theme::apply(&ctx, Theme::ZincDark, true);
        let mut width = 0.0;
        let input = RawInput {
            screen_rect: Some(Rect::from_min_size(Pos2::ZERO, vec2(800.0, 600.0))),
            ..RawInput::default()
        };
        let mut output = ctx.run_ui(input, |ui| {
            let left = ui.cursor().left();
            ui.horizontal(|ui| {
                select(ui, "x", 130.0, "INFO", &["INFO", "FINE"]);
                width = ui.cursor().left() - left - ui.spacing().item_spacing.x;
            });
        });
        output.textures_delta.clear();
        assert_eq!(width, 130.0);
    }

    #[test]
    fn a_field_is_as_wide_as_asked() {
        assert_eq!(drawn(600.0, Some(180.0)).width(), 180.0);
    }
}
