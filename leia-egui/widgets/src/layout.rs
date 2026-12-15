//! The boxes the screens are laid out in, with the gaps of the design (leia's ADR 0169): a row or
//! a column of items a gap apart, the items at a row's right edge, and a cell of a fixed width.
//! They are egui's own layouts with the spacing set once, so that a screen says the gap it means
//! instead of setting `item_spacing` before its items.

use egui::{Align, Layout, Ui, vec2};

/// The gaps between items, in points: the design's scale.
pub const GAP_XS: f32 = 4.0;
pub const GAP_S: f32 = 8.0;
pub const GAP_M: f32 = 12.0;
pub const GAP_L: f32 = 16.0;
pub const GAP_XL: f32 = 24.0;

/// A row of items `gap` apart, centred on the row's height: egui's `horizontal`.
pub fn hbox<R>(ui: &mut Ui, gap: f32, add: impl FnOnce(&mut Ui) -> R) -> R {
    ui.horizontal(|ui| {
        ui.spacing_mut().item_spacing.x = gap;
        add(ui)
    })
    .inner
}

/// A row of items `gap` apart, at the row's top: egui's `horizontal_top`, for items of different
/// heights, such as a label beside a wrapped paragraph.
pub fn hbox_top<R>(ui: &mut Ui, gap: f32, add: impl FnOnce(&mut Ui) -> R) -> R {
    ui.horizontal_top(|ui| {
        ui.spacing_mut().item_spacing.x = gap;
        add(ui)
    })
    .inner
}

/// A column of items `gap` apart: egui's `vertical`.
pub fn vbox<R>(ui: &mut Ui, gap: f32, add: impl FnOnce(&mut Ui) -> R) -> R {
    ui.vertical(|ui| {
        ui.spacing_mut().item_spacing.y = gap;
        add(ui)
    })
    .inner
}

/// The items of `add` at the right edge of what is left of the row, the first one rightmost, at
/// the row's top: a right-to-left layout.
pub fn at_right<R>(ui: &mut Ui, add: impl FnOnce(&mut Ui) -> R) -> R {
    ui.with_layout(Layout::right_to_left(Align::Min), add).inner
}

/// A cell `width` wide and `height` high, its items left to right and aligned by `align`, as the
/// labels of a column beside their values.
pub fn cell<R>(
    ui: &mut Ui,
    width: f32,
    height: f32,
    align: Align,
    add: impl FnOnce(&mut Ui) -> R,
) -> R {
    ui.allocate_ui_with_layout(vec2(width, height), Layout::left_to_right(align), |ui| {
        ui.set_width(width);
        add(ui)
    })
    .inner
}

#[cfg(test)]
pub(crate) mod tests {
    use egui::{Pos2, RawInput, Rect};

    use super::*;

    /// Runs `add` in a frame of a 600 by 400 screen, twice, as layouts that measure need.
    pub(crate) fn frame(mut add: impl FnMut(&mut Ui)) {
        let ctx = egui::Context::default();
        for _ in 0..2 {
            let input = RawInput {
                screen_rect: Some(Rect::from_min_size(Pos2::ZERO, vec2(600.0, 400.0))),
                ..RawInput::default()
            };
            let mut output = ctx.run_ui(input, &mut add);
            output.textures_delta.clear();
        }
    }

    fn sized(ui: &mut Ui, w: f32, h: f32) -> Rect {
        ui.allocate_exact_size(vec2(w, h), egui::Sense::hover()).0
    }

    #[test]
    fn a_row_puts_its_gap_between_its_items_and_a_column_too() {
        frame(|ui| {
            let (a, b) = hbox(ui, GAP_M, |ui| {
                (sized(ui, 40.0, 10.0), sized(ui, 40.0, 20.0))
            });
            assert_eq!(b.left() - a.right(), GAP_M);
            assert_eq!(a.center().y, b.center().y, "centred");
            let (c, d) = hbox_top(ui, GAP_S, |ui| {
                (sized(ui, 40.0, 10.0), sized(ui, 40.0, 20.0))
            });
            assert_eq!(d.left() - c.right(), GAP_S);
            assert_eq!(c.top(), d.top(), "at the top");
            let (e, f) = vbox(ui, GAP_XS, |ui| {
                (sized(ui, 40.0, 10.0), sized(ui, 40.0, 10.0))
            });
            assert_eq!(f.top() - e.bottom(), GAP_XS);
        });
    }

    #[test]
    fn items_at_the_right_end_at_the_rows_edge_and_a_cell_keeps_its_width() {
        frame(|ui| {
            let right = ui.max_rect().right();
            let (text, after, button) = hbox_top(ui, GAP_S, |ui| {
                let text = cell(ui, 92.0, 16.0, Align::Center, |ui| sized(ui, 30.0, 12.0));
                let after = sized(ui, 10.0, 10.0);
                let button = at_right(ui, |ui| sized(ui, 50.0, 20.0));
                (text, after, button)
            });
            assert_eq!(after.left() - text.left(), 92.0 + GAP_S);
            assert_eq!(button.right(), right);
        });
    }
}
