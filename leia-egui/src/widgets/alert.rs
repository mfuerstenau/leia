//! Errors and their hints (feature SH-7 of leia's `docs/ui/features.md`): a failure says what
//! happened and what to do about it, beside what it belongs to.

use egui::{Frame, Margin, Stroke, Ui};

use super::states::{Action, actions};
use crate::{
    icons,
    theme::{self, c},
};

#[derive(Clone, Copy, Debug, PartialEq, Eq)]
pub enum Kind {
    /// An expected failure, with its reason and the actions that help.
    Error,
    /// What isn't the user's to fix: what to report, and where to look.
    Neutral,
}

/// An alert: its title, the reason and, if any, the actions that help. Answers the action clicked.
pub fn alert(
    ui: &mut Ui,
    kind: Kind,
    title: &str,
    body: &str,
    buttons: &[Action<'_>],
) -> Option<usize> {
    let (fg, soft, border, bg, glyph) = match kind {
        Kind::Error => (
            c().red,
            c().red_soft,
            c().red_border,
            c().red_bg,
            icons::ALERT_CIRCLE,
        ),
        Kind::Neutral => (c().fg, c().muted_fg, c().border, c().card, icons::INFO),
    };
    Frame::new()
        .fill(bg)
        .stroke(Stroke::new(1.0, border))
        .corner_radius(8)
        .inner_margin(Margin::symmetric(14, 12))
        .show(ui, |ui| {
            ui.set_width(ui.available_width());
            ui.horizontal_top(|ui| {
                ui.spacing_mut().item_spacing.x = 12.0;
                theme::icon(ui, glyph, 16.0, fg);
                ui.vertical(|ui| {
                    ui.spacing_mut().item_spacing.y = 6.0;
                    theme::label(ui, title, 13.0, fg, true);
                    theme::paragraph(ui, body, 13.0, soft);
                    if buttons.is_empty() {
                        None
                    } else {
                        actions(ui, buttons, true)
                    }
                })
                .inner
            })
            .inner
        })
        .inner
}

/// A value refused, under the field it belongs to: the reason in red.
pub fn field_error(ui: &mut Ui, message: &str) {
    ui.horizontal_top(|ui| {
        ui.spacing_mut().item_spacing.x = 6.0;
        theme::icon(ui, icons::ALERT_CIRCLE, 13.0, c().red);
        theme::paragraph(ui, message, 12.0, c().red);
    });
}
