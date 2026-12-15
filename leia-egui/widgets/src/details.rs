//! A details pane's parts (leia's ADR 0169): a section's heading, and its properties, each a label
//! in a column of its own and the value beside it. Every value offers to copy itself.

use egui::{Align, Response, RichText, Ui};

use crate::{
    layout::{self, GAP_M, GAP_S},
    theme::{self, Role, c},
};

/// A section's heading: its title, and a detail beside it, cut short where it doesn't fit.
pub fn section(ui: &mut Ui, title: &str, detail: &str) {
    layout::row(ui, 20.0, GAP_S, |ui| {
        theme::role(ui, Role::Strong, title);
        theme::role_cut(ui, Role::Secondary, detail);
    });
}

/// A [`section_with`]'s height: a small button's and a switch's, with room.
pub const SECTION_WITH: f32 = 28.0;

/// A [`section`] with `action` at its right, such as a button or a switch; answers the action's.
pub fn section_with<R>(
    ui: &mut Ui,
    title: &str,
    detail: &str,
    action: impl FnOnce(&mut Ui) -> R,
) -> R {
    layout::row(ui, SECTION_WITH, GAP_S, |ui| {
        theme::role(ui, Role::Strong, title);
        if !detail.is_empty() {
            theme::role_cut(ui, Role::Secondary, detail);
        }
        layout::at_right(ui, GAP_S, action)
    })
}

/// How a property's value is drawn.
#[derive(Clone, Copy, Debug, PartialEq, Eq)]
enum Value {
    /// On the row, whole.
    Line,
    /// On the row, cut short with "…" where it doesn't fit.
    Cut,
    /// Wrapped below its first line, the label at the top.
    Wrap,
}

/// Properties, each a label in a column of its own and its value beside it:
/// `Props::new(92.0).row(ui, "Flags", "IN-S")`.
#[derive(Clone, Copy, Debug)]
pub struct Props {
    label_width: f32,
    height: f32,
    size: f32,
    gap: f32,
    value: Value,
    mono: bool,
    top: bool,
}

impl Props {
    /// Labels in a column `label_width` wide, the values whole on their rows, 12 points.
    pub const fn new(label_width: f32) -> Self {
        Self {
            label_width,
            height: 16.0,
            size: 12.0,
            gap: GAP_S,
            value: Value::Line,
            mono: false,
            top: false,
        }
    }

    /// Values cut short with "…" where they don't fit.
    pub const fn cut(mut self) -> Self {
        self.value = Value::Cut;
        self
    }

    /// Values wrapped below their first line.
    pub const fn wrap(mut self) -> Self {
        self.value = Value::Wrap;
        self
    }

    /// The labels at the top of their cell, rather than in its middle.
    pub const fn top(mut self) -> Self {
        self.top = true;
        self
    }

    /// Rows `height` high, the labels' cells too; 16 by default.
    pub const fn height(mut self, height: f32) -> Self {
        self.height = height;
        self
    }

    /// Values in monospace.
    pub const fn mono(mut self) -> Self {
        self.mono = true;
        self
    }

    /// A dialog's larger properties: 13 points, rows of 18, the values further from their labels.
    pub const fn large(mut self) -> Self {
        self.size = 13.0;
        self.height = 18.0;
        self.gap = GAP_M;
        self
    }

    /// A property: `label` in its column, and `value` beside it; answers the value's response.
    pub fn row(&self, ui: &mut Ui, label: &str, value: &str) -> Response {
        let draw = |ui: &mut Ui| {
            let align = if self.top { Align::Min } else { Align::Center };
            layout::cell(ui, self.label_width, self.height, align, |ui| {
                theme::truncated(ui, label, self.size, c().muted_fg, false);
            });
            self.value(ui, value)
        };
        match self.value {
            Value::Wrap => layout::hbox_top(ui, self.gap, draw),
            Value::Line | Value::Cut => layout::row(ui, self.height, self.gap, draw),
        }
    }

    fn value(&self, ui: &mut Ui, value: &str) -> Response {
        let text = if self.mono {
            RichText::new(value)
                .monospace()
                .size(self.size)
                .color(c().fg)
        } else {
            theme::text(value, self.size, c().fg, false)
        };
        let label = egui::Label::new(text);
        let label = match self.value {
            Value::Line => label,
            Value::Cut => label.truncate(),
            Value::Wrap => label.wrap(),
        };
        let response = ui.add(label);
        theme::copy_menu(ui, &response, value.to_owned());
        response
    }
}

#[cfg(test)]
mod tests {
    use super::*;
    use crate::layout::tests::frame;

    #[test]
    fn properties_keep_their_labels_in_a_column_of_their_width() {
        frame(|ui| {
            let left = ui.max_rect().left();
            for label in ["Flags", "A label far longer than its column is wide"] {
                let value = Props::new(92.0).cut().row(ui, label, "value");
                assert_eq!(value.rect.left(), left + 92.0 + GAP_S, "{label}");
            }
            let wrapped = Props::new(84.0).wrap().row(ui, "Query", "body:red");
            assert_eq!(wrapped.rect.left(), left + 84.0 + GAP_S);
            let large = Props::new(96.0).large().row(ui, "Language", "English");
            assert_eq!(large.rect.left(), left + 96.0 + GAP_M);
        });
    }

    #[test]
    fn a_row_is_its_height_and_a_wrapped_value_grows_it() {
        frame(|ui| {
            let line = ui
                .scope(|ui| Props::new(92.0).row(ui, "Norm", "48"))
                .response
                .rect;
            assert_eq!(line.height(), 16.0);
            let large = ui
                .scope(|ui| Props::new(96.0).large().row(ui, "Language", "English"))
                .response
                .rect;
            assert_eq!(large.height(), 18.0);
            let wrapped = ui
                .allocate_ui(egui::vec2(160.0, 400.0), |ui| {
                    Props::new(92.0).wrap().row(
                        ui,
                        "Path",
                        "a value much longer than the 60 points beside its label",
                    )
                })
                .inner;
            assert!(
                wrapped.rect.height() > 30.0,
                "wrapped: {}",
                wrapped.rect.height()
            );
            assert!(wrapped.rect.right() <= 160.0 + 0.5);
        });
    }

    #[test]
    fn a_section_with_an_action_has_it_at_its_right_in_a_row_of_its_height() {
        frame(|ui| {
            let right = ui.max_rect().right();
            let top = ui.min_rect().bottom();
            let action = section_with(ui, "Term vector", "3 terms", |ui| {
                ui.add_sized(egui::vec2(60.0, 24.0), egui::Button::new("Load")) // not words
            });
            assert_eq!(action.rect.right(), right);
            assert_eq!(ui.min_rect().bottom() - top, SECTION_WITH);
        });
    }
}
