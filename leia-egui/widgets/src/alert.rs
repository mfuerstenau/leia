//! Errors and their hints (feature SH-7 of leia's `docs/ui/features.md`): a failure says what
//! happened and what to do about it, beside what it belongs to.

use egui::{Frame, Margin, Stroke, Ui};

use super::states::{Action, actions};
use crate::{
    icons,
    theme::{self, Role, c},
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
        theme::role_wrap(ui, Role::Error, message);
    });
}

/// The frame of a [`strip`] and of a bar of controls like it: muted, bordered, the width whole.
pub fn panel<R>(ui: &mut Ui, add: impl FnOnce(&mut Ui) -> R) -> egui::InnerResponse<R> {
    Frame::new()
        .fill(c().muted)
        .stroke(Stroke::new(1.0, c().border))
        .corner_radius(8)
        .inner_margin(Margin {
            left: 12,
            right: 8,
            top: 6,
            bottom: 6,
        })
        .show(ui, |ui| {
            ui.set_width(ui.available_width());
            add(ui)
        })
}

/// A framed line of what a page shows by, such as the posting it came with: `glyph`, `label` and
/// `detail`, with `actions` as small buttons at its right; answers the one clicked.
pub fn strip(
    ui: &mut Ui,
    glyph: &str,
    label: &str,
    detail: &str,
    actions: &[&str],
) -> Option<usize> {
    panel(ui, |ui| {
        crate::layout::row(ui, 32.0, 8.0, |ui| {
            theme::icon(ui, glyph, 14.0, c().fg);
            theme::role(ui, Role::Strong, label);
            theme::role_cut(ui, Role::Label, detail);
            crate::layout::at_right(ui, 8.0, |ui| {
                let mut clicked = None;
                for (i, action) in actions.iter().enumerate().rev() {
                    if theme::small_button(ui, action, theme::Variant::Outline).clicked() {
                        clicked = Some(i);
                    }
                }
                clicked
            })
        })
    })
    .inner
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn a_panel_takes_the_width() {
        crate::layout::tests::frame(|ui| {
            let width = ui.available_width();
            let rect = panel(ui, |ui| ui.label("x")).response.rect; // not words
            assert_eq!(rect.width(), width);
        });
    }
}
