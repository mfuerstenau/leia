//! A one-line text field as the frames draw it: an outline, an icon before the text if any, and a
//! red outline while its value is refused (with `alert::field_error` under it).

use egui::{Frame, Id, Margin, Response, Stroke, TextEdit, Ui};

use crate::theme::{self, c};

pub struct TextField<'a> {
    id: Id,
    text: &'a mut String,
    hint: &'a str,
    lead: Option<&'a str>,
    error: bool,
    width: Option<f32>,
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
        }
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
        let shown = Frame::new()
            .fill(c().bg)
            .stroke(Stroke::new(1.0, stroke))
            .corner_radius(theme::RADIUS)
            .inner_margin(Margin::symmetric(12, 8))
            .show(ui, |ui| {
                ui.set_width(width - 24.0);
                ui.horizontal(|ui| {
                    ui.spacing_mut().item_spacing.x = 8.0;
                    if let Some(glyph) = self.lead {
                        theme::icon(ui, glyph, 14.0, c().muted_fg);
                    }
                    let edit = TextEdit::singleline(self.text)
                        .id(self.id)
                        .frame(Frame::NONE)
                        .font(egui::FontId::proportional(13.0))
                        .text_color(c().fg)
                        .hint_text(theme::text(self.hint, 13.0, c().faint_fg, false))
                        .desired_width(ui.available_width());
                    ui.add(edit)
                })
                .inner
            });
        theme::focus_ring_at(ui, &shown.inner, shown.response.rect, theme::RADIUS);
        shown.inner
    }
}

/// A choice of a few values, outlined like a field, with a chevron. Answers the value chosen.
pub fn select(
    ui: &mut Ui,
    id_salt: impl std::hash::Hash + std::fmt::Debug,
    width: f32,
    value: &str,
    options: &[&str],
) -> Option<usize> {
    let mut chosen = None;
    let combo = egui::ComboBox::from_id_salt(Id::unique(("leia-select", id_salt)))
        .width(width - 24.0)
        .height(240.0)
        .selected_text(theme::text(value, 13.0, c().fg, false))
        .icon(chevron)
        .show_ui(ui, |ui| {
            for (i, option) in options.iter().enumerate() {
                if ui.selectable_label(*option == value, *option).clicked() {
                    chosen = Some(i);
                }
            }
        });
    theme::focus_ring(ui, &combo.response, theme::RADIUS);
    chosen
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
