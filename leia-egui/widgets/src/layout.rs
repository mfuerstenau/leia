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

/// A row of items `gap` apart, centred on the row's height: egui's `horizontal`. For text and
/// icons: egui places each item once, so a text before a taller control, such as a select, is
/// centred on the height known so far, 18, and sits high. A row with a control is a [`row`].
pub fn hbox<R>(ui: &mut Ui, gap: f32, add: impl FnOnce(&mut Ui) -> R) -> R {
    ui.horizontal(|ui| {
        ui.spacing_mut().item_spacing.x = gap;
        add(ui)
    })
    .inner
}

/// A row `height` high, its items `gap` apart and centred on that height whatever their order: a
/// row that holds a control, at the control's height (`button::Size::height`, which the fields
/// and selects share), so that a label before it lines up.
pub fn row<R>(ui: &mut Ui, height: f32, gap: f32, add: impl FnOnce(&mut Ui) -> R) -> R {
    ui.allocate_ui_with_layout(
        vec2(ui.available_width(), height),
        Layout::left_to_right(Align::Center),
        |ui| {
            ui.spacing_mut().item_spacing.x = gap;
            add(ui)
        },
    )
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

/// The items of `add` at the right edge of what is left of the row, the first one rightmost, `gap`
/// apart and centred on the row's height: a right-to-left layout, such as a pane's buttons.
pub fn at_right<R>(ui: &mut Ui, gap: f32, add: impl FnOnce(&mut Ui) -> R) -> R {
    ui.with_layout(Layout::right_to_left(Align::Center), |ui| {
        ui.spacing_mut().item_spacing.x = gap;
        add(ui)
    })
    .inner
}

/// [`at_right`] at the row's top, with the row's gap: for items beside a text of several lines.
pub fn at_right_top<R>(ui: &mut Ui, add: impl FnOnce(&mut Ui) -> R) -> R {
    ui.with_layout(Layout::right_to_left(Align::Min), add).inner
}

/// Items left to right, `gap_x` apart, wrapped onto the next line `gap_y` below where the width
/// ends: egui's `horizontal_wrapped`, for chips and tags.
pub fn flow<R>(ui: &mut Ui, gap_x: f32, gap_y: f32, add: impl FnOnce(&mut Ui) -> R) -> R {
    ui.horizontal_wrapped(|ui| {
        ui.spacing_mut().item_spacing = vec2(gap_x, gap_y);
        add(ui)
    })
    .inner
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

/// A cell `width` wide and `height` high, its items at its right edge, the first one rightmost,
/// centred on its height: a column of numbers or sizes.
pub fn cell_right<R>(ui: &mut Ui, width: f32, height: f32, add: impl FnOnce(&mut Ui) -> R) -> R {
    ui.allocate_ui_with_layout(
        vec2(width, height),
        Layout::right_to_left(Align::Center),
        |ui| {
            ui.set_width(width);
            add(ui)
        },
    )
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
                let button = at_right_top(ui, |ui| sized(ui, 50.0, 20.0));
                (text, after, button)
            });
            assert_eq!(after.left() - text.left(), 92.0 + GAP_S);
            assert_eq!(button.right(), right);
        });
    }

    /// Draws a row's items, handed to it.
    type Lay = fn(&mut Ui, &mut dyn FnMut(&mut Ui));

    /// The vertical centres of a text and, after it, a control 36 high, in a row drawn by `lay`.
    fn centres(lay: Lay) -> (f32, f32) {
        let (mut text, mut control) = (0.0, 0.0);
        frame(|ui| {
            lay(ui, &mut |ui| {
                text = ui.label("Delimiter").rect.center().y; // not words
                control = ui
                    .add_sized(vec2(80.0, 36.0), egui::Button::new("Tab")) // not words
                    .rect
                    .center()
                    .y;
            });
        });
        (text, control)
    }

    #[test]
    fn a_row_of_a_known_height_centres_a_text_on_the_control_after_it() {
        let (text, control) = centres(|ui, add| row(ui, 36.0, GAP_S, |ui| add(ui)));
        assert_eq!(text, control);
    }

    #[test]
    fn a_box_centres_a_text_on_the_height_known_before_a_taller_control() {
        // egui lays out once: hbox can't know the control's height when it places the text.
        let (text, control) = centres(|ui, add| hbox(ui, GAP_S, |ui| add(ui)));
        assert!(text < control);
    }

    #[test]
    fn items_at_the_right_are_centred_on_the_row_and_gap_apart() {
        frame(|ui| {
            let right = ui.max_rect().right();
            let (first, second) = row(ui, 36.0, GAP_S, |ui| {
                sized(ui, 10.0, 10.0);
                at_right(ui, GAP_M, |ui| {
                    (sized(ui, 50.0, 20.0), sized(ui, 30.0, 20.0))
                })
            });
            assert_eq!(first.right(), right);
            assert_eq!(first.left() - second.right(), GAP_M);
            assert_eq!(first.center().y, ui.min_rect().top() + 18.0);
        });
    }

    #[test]
    fn a_cell_at_the_right_ends_its_items_at_its_right_edge() {
        frame(|ui| {
            let cell = ui.cursor().min;
            let item = cell_right(ui, 80.0, 18.0, |ui| sized(ui, 30.0, 10.0));
            assert_eq!(item.right(), cell.x + 80.0);
            assert_eq!(item.center().y, cell.y + 9.0);
        });
    }

    #[test]
    fn a_flow_wraps_at_its_width_with_both_gaps() {
        frame(|ui| {
            let items = cell(ui, 100.0, 0.0, Align::Min, |ui| {
                flow(ui, GAP_S, GAP_XS, |ui| {
                    (0..3).map(|_| sized(ui, 40.0, 20.0)).collect::<Vec<_>>()
                })
            });
            assert_eq!(items[1].left() - items[0].right(), GAP_S);
            assert_eq!(items[2].left(), items[0].left());
            assert_eq!(items[2].top() - items[0].bottom(), GAP_XS);
        });
    }
}
