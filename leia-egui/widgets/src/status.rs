//! Lines that say how something went or what to know about it (leia's ADR 0169): an icon in a
//! tone's colour and the words beside it, wrapped, such as an export's outcome or a plan's
//! warning.

use egui::Ui;

use crate::{
    layout::{self, GAP_M, GAP_S},
    theme::{self, Role, Tone, c},
};

/// The gap between a line's icon and its words.
const GAP: f32 = GAP_M - 2.0;

/// How something ended: `glyph` in `tone`'s colour, 16 points, and `line`, red where it failed.
pub fn outcome(ui: &mut Ui, glyph: &str, tone: Tone, line: &str) {
    layout::hbox_top(ui, GAP, |ui| {
        theme::icon(ui, glyph, 16.0, tone.color());
        let colour = if tone == Tone::Error { c().red } else { c().fg };
        theme::paragraph(ui, line, 13.0, colour);
    });
}

/// A line to know: `glyph` in `tone`'s colour, 14 points, and `line`.
pub fn note(ui: &mut Ui, glyph: &str, tone: Tone, line: &str) {
    layout::hbox_top(ui, GAP, |ui| {
        theme::icon(ui, glyph, 14.0, tone.color());
        theme::role_wrap(ui, Role::Body, line);
    });
}

/// A small line to know, such as a finding or a hint: `glyph` in `tone`'s colour, 13 points, and
/// `line`, 12 points, muted where the tone is neutral.
pub fn hint(ui: &mut Ui, glyph: &str, tone: Tone, line: &str) {
    layout::hbox_top(ui, GAP_S, |ui| {
        theme::icon(ui, glyph, 13.0, tone.color());
        let colour = if tone == Tone::Neutral {
            c().muted_fg
        } else {
            c().fg
        };
        theme::paragraph(ui, line, 12.0, colour);
    });
}

/// A line of what is being done, such as a listing read: a spinner, 14 points, and `line`, 13
/// points, muted, on a row 20 high.
pub fn busy(ui: &mut Ui, line: &str) {
    layout::row(ui, BUSY, GAP_S, |ui| {
        theme::spinner(ui, 14.0);
        theme::role(ui, Role::Label, line);
    });
}

/// A smaller [`busy`], beside a hint or under a table: the spinner 13 points, `line` 12.
pub fn busy_hint(ui: &mut Ui, line: &str) {
    layout::row(ui, BUSY, GAP_S, |ui| {
        theme::spinner(ui, 13.0);
        theme::role(ui, Role::Secondary, line);
    });
}

/// A [`busy`] line's height.
pub const BUSY: f32 = 20.0;

#[cfg(test)]
mod tests {
    use super::*;
    use crate::{icons, layout::tests::frame};

    #[test]
    fn a_line_wraps_beside_its_icon() {
        frame(|ui| {
            let short = ui
                .scope(|ui| outcome(ui, icons::CHECK, Tone::Success, "Exported"))
                .response
                .rect;
            let long = ui
                .allocate_ui(egui::vec2(200.0, 400.0), |ui| {
                    note(
                        ui,
                        icons::INFO,
                        Tone::Neutral,
                        "A warning of the plan, long enough to wrap below its first line",
                    );
                    ui.min_rect()
                })
                .inner;
            assert!(long.height() > short.height());
            assert!(long.width() <= 200.0 + 0.5);
        });
    }

    #[test]
    fn a_busy_line_is_a_row_of_its_height() {
        frame(|ui| {
            let top = ui.min_rect().bottom();
            busy(ui, "Reading the commits");
            assert_eq!(ui.min_rect().bottom() - top, BUSY);
            let top = ui.min_rect().bottom() + ui.spacing().item_spacing.y;
            busy_hint(ui, "Explaining");
            assert_eq!(ui.min_rect().bottom() - top, BUSY);
        });
    }

    #[test]
    fn a_hint_wraps_beside_its_smaller_icon() {
        frame(|ui| {
            let rect = ui
                .allocate_ui(egui::vec2(160.0, 400.0), |ui| {
                    hint(
                        ui,
                        icons::INFO,
                        Tone::Neutral,
                        "A hint long enough to wrap below its line",
                    );
                    ui.min_rect()
                })
                .inner;
            assert!(rect.height() > 20.0);
            assert!(rect.width() <= 160.0 + 0.5);
        });
    }
}
