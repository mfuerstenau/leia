//! What a list or a place shows when it has nothing, has it on its way, or can't have it yet
//! (feature SH-2 of leia's `docs/ui/features.md`): skeletons, the empty state and the reasons.

use egui::{Align, CornerRadius, Frame, Layout, Margin, Rect, Sense, Stroke, Ui, vec2};

use crate::theme::{self, Variant, c};

use super::button::{Button, Size};

/// Paints a placeholder bar, where a value is still on its way; `on_accent` on a selected row, whose
/// fill would hide the bar's own colour.
pub fn paint_skeleton(painter: &egui::Painter, rect: Rect, on_accent: bool) {
    let color = if on_accent { c().faint_fg } else { c().accent };
    painter.rect_filled(rect, CornerRadius::same(4), color);
}

/// The icon on its disc, `size` across.
fn disc(ui: &mut Ui, glyph: &str, size: f32, icon: f32) {
    let (rect, _) = ui.allocate_exact_size(vec2(size, size), Sense::hover());
    ui.painter()
        .circle_filled(rect.center(), size / 2.0, c().muted);
    theme::paint_icon(ui.painter(), rect.center(), glyph, icon, c().muted_fg);
}

/// An action that helps: its label and its look.
pub type Action<'a> = (&'a str, Variant);

/// The width of a row of buttons, as `actions` lays it out.
pub fn actions_width(ui: &Ui, buttons: &[Action<'_>], small: bool) -> f32 {
    let spacing = 8.0 * buttons.len().saturating_sub(1) as f32;
    buttons
        .iter()
        .map(|(label, _)| {
            let size = if small { Size::Small } else { Size::Regular };
            Button::new(label).size(size).width(ui)
        })
        .sum::<f32>()
        + spacing
}

/// A row of buttons, small or not; answers the one clicked.
pub fn actions(ui: &mut Ui, actions: &[Action<'_>], small: bool) -> Option<usize> {
    let mut clicked = None;
    ui.horizontal(|ui| {
        ui.spacing_mut().item_spacing.x = 8.0;
        for (i, (label, variant)) in actions.iter().enumerate() {
            let button = if small {
                theme::small_button(ui, label, *variant)
            } else {
                theme::button(ui, label, *variant)
            };
            if button.clicked() {
                clicked = Some(i);
            }
        }
    });
    clicked
}

/// A list with nothing in it, or a place that can't be entered yet: its icon, what is the matter,
/// and the actions that help, centred in the width it has. Answers the action clicked.
pub fn empty_state(
    ui: &mut Ui,
    glyph: &str,
    title: &str,
    body: &str,
    buttons: &[Action<'_>],
) -> Option<usize> {
    let width = ui.available_width().min(360.0);
    ui.with_layout(Layout::top_down(Align::Center), |ui| {
        ui.spacing_mut().item_spacing.y = 4.0;
        disc(ui, glyph, 40.0, 18.0);
        ui.add_space(10.0);
        theme::label(ui, title, 14.0, c().fg, true);
        ui.allocate_ui_with_layout(vec2(width, 0.0), Layout::top_down(Align::Center), |ui| {
            ui.add(
                egui::Label::new(theme::text(body, 13.0, c().muted_fg, false))
                    .wrap()
                    .halign(Align::Center),
            );
        });
        if buttons.is_empty() {
            None
        } else {
            ui.add_space(10.0);
            // Centred: the row as wide as its buttons.
            let width = actions_width(ui, buttons, false);
            ui.allocate_ui_with_layout(
                vec2(width, 32.0),
                Layout::left_to_right(Align::Center),
                |ui| actions(ui, buttons, false),
            )
            .inner
        }
    })
    .inner
}

/// Why a place is disabled, as a card: its icon, what it lacks, and the action that helps where
/// one does (SH-2). Answers the action clicked.
pub fn reason_card(
    ui: &mut Ui,
    glyph: &str,
    title: &str,
    body: &str,
    buttons: &[Action<'_>],
) -> Option<usize> {
    Frame::new()
        .stroke(Stroke::new(1.0, c().border))
        .corner_radius(8)
        .inner_margin(Margin::same(16))
        .show(ui, |ui| {
            ui.set_width(ui.available_width());
            ui.horizontal_top(|ui| {
                ui.spacing_mut().item_spacing.x = 12.0;
                disc(ui, glyph, 32.0, 15.0);
                ui.vertical(|ui| {
                    ui.spacing_mut().item_spacing.y = 4.0;
                    theme::label(ui, title, 13.0, c().fg, true);
                    theme::paragraph(ui, body, 12.0, c().muted_fg);
                    if buttons.is_empty() {
                        None
                    } else {
                        ui.add_space(4.0);
                        actions(ui, buttons, true)
                    }
                })
                .inner
            })
            .inner
        })
        .inner
}
