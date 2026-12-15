//! Lines that say how something went or what to know about it (leia's ADR 0169): an icon in a
//! tone's colour and the words beside it, wrapped, such as an export's outcome or a plan's
//! warning.

use egui::Ui;

use crate::{
    layout::{self, GAP_M},
    theme::{self, Tone, c},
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
        theme::paragraph(ui, line, 13.0, c().fg);
    });
}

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
}
