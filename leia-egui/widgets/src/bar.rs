//! A bar of two groups of items: one group at its left, one at its right edge, on one row while
//! they fit side by side, else each below the other, the left one above, and a group that is wider
//! than the bar on rows of its own, item by item, an item never broken. Whether they fit is
//! measured, not guessed from the width: a language's longer labels, the zoom or a mode's other
//! controls wrap the bar where they would overlap or run past its edge.

use egui::{Align, Id, Layout, Ui, vec2};

/// The least room between the two groups on one row.
pub const GAP: f32 = 16.0;

/// The room between two rows of a wrapped bar.
const ROW_GAP: f32 = 8.0;

/// Which group `add` is asked for.
#[derive(Clone, Copy, Debug, PartialEq, Eq)]
pub enum Side {
    /// Laid out left to right from the bar's left edge.
    Left,
    /// Laid out right to left from the bar's right edge.
    Right,
}

/// A group's items as they are drawn: each laid out left to right, kept whole on a row, and
/// measured; it is allocated the width it had in the last frame, so that a wrapping row knows it
/// before it is drawn (a nested horizontal layout would take the whole row and never wrap).
pub struct Items<'a> {
    last: &'a [f32],
    widths: Vec<f32>,
    height: f32,
}

impl Items<'_> {
    /// Draws one item, which `add` lays out left to right, centred in the row's height.
    pub fn add<R>(&mut self, ui: &mut Ui, add: impl FnOnce(&mut Ui) -> R) -> R {
        let width = self.last.get(self.widths.len()).copied().unwrap_or(0.0);
        let inner = ui.allocate_ui_with_layout(
            vec2(width, self.height),
            Layout::left_to_right(Align::Center),
            add,
        );
        self.widths.push(inner.response.rect.width());
        inner.inner
    }
}

/// What a bar keeps between frames: each group's items' widths.
#[derive(Clone, Default)]
struct Widths {
    left: Vec<f32>,
    right: Vec<f32>,
}

/// A group's width on one row: its items and the spacing between them.
fn natural(widths: &[f32], spacing: f32) -> f32 {
    widths.iter().sum::<f32>() + spacing * widths.len().saturating_sub(1) as f32
}

/// Whether two measurements differ by an item or by more than half a point in one.
fn changed(a: &[f32], b: &[f32]) -> bool {
    a.len() != b.len() || a.iter().zip(b).any(|(a, b)| (a - b).abs() > 0.5)
}

/// Draws a group's items through `add`, measured against those of the last frame.
fn group(
    ui: &mut Ui,
    side: Side,
    last: &[f32],
    height: f32,
    add: &mut dyn FnMut(&mut Ui, Side, &mut Items),
) -> Vec<f32> {
    let mut items = Items {
        last,
        widths: Vec::new(),
        height,
    };
    add(ui, side, &mut items);
    items.widths
}

/// Draws the bar, its rows `height` high, `add` called once for each side with the group's
/// [`Items`], through which it draws each item; it sets the group's spacing itself. The items'
/// widths of the last frame, kept under `id`, decide the rows; a change of one draws again, so
/// the first frame that measures them is never shown. Answers whether it took more than one row.
pub fn two_sided(
    ui: &mut Ui,
    id: Id,
    height: f32,
    mut add: impl FnMut(&mut Ui, Side, &mut Items),
) -> bool {
    let last: Widths = ui.ctx().data(|d| d.get_temp(id)).unwrap_or_default();
    let available = ui.available_width();
    let spacing = ui.spacing().item_spacing.x;
    let one_row = natural(&last.left, spacing) + GAP + natural(&last.right, spacing) <= available;
    let layout = |side: Side| {
        let layout = match side {
            Side::Left => Layout::left_to_right(Align::Center),
            Side::Right => Layout::right_to_left(Align::Center),
        };
        layout.with_main_wrap(!one_row)
    };
    let mut drawn = Widths::default();
    ui.allocate_ui_with_layout(vec2(available, height), layout(Side::Left), |ui| {
        ui.spacing_mut().item_spacing.y = ROW_GAP;
        drawn.left = group(ui, Side::Left, &last.left, height, &mut add);
        if one_row {
            drawn.right = ui
                .with_layout(layout(Side::Right), |ui| {
                    group(ui, Side::Right, &last.right, height, &mut add)
                })
                .inner;
        }
    });
    if !one_row {
        ui.add_space(ROW_GAP - ui.spacing().item_spacing.y);
        ui.allocate_ui_with_layout(vec2(available, height), layout(Side::Right), |ui| {
            ui.spacing_mut().item_spacing.y = ROW_GAP;
            drawn.right = group(ui, Side::Right, &last.right, height, &mut add);
        });
    }
    if changed(&drawn.left, &last.left) || changed(&drawn.right, &last.right) {
        ui.ctx().data_mut(|d| d.insert_temp(id, drawn));
        ui.ctx()
            .request_discard("an item of a two-sided bar changed its width");
    }
    !one_row
}

#[cfg(test)]
mod tests {
    use egui::{Pos2, RawInput, Rect, Sense};

    use super::*;

    /// What a bar drew: each item's rect of either group, whether it took more than one row, and
    /// the bar's own rect.
    struct Drawn {
        left: Vec<Rect>,
        right: Vec<Rect>,
        wraps: bool,
        bar: Rect,
    }

    /// A bar of items `left` and `right` wide, as wide as each of `bar_widths` in turn; drawn
    /// twice at each width, as a measured bar takes its widths from the frame before.
    fn drawn(bar_widths: &[f32], left: &[f32], right: &[f32]) -> Drawn {
        let ctx = egui::Context::default();
        let mut out = Drawn {
            left: vec![],
            right: vec![],
            wraps: false,
            bar: Rect::NOTHING,
        };
        for width in bar_widths.iter().flat_map(|w| [*w, *w]) {
            let input = RawInput {
                screen_rect: Some(Rect::from_min_size(Pos2::ZERO, vec2(width, 400.0))),
                ..RawInput::default()
            };
            let mut output = ctx.run_ui(input, |ui| {
                out.bar = ui.max_rect();
                out.left.clear();
                out.right.clear();
                out.wraps = two_sided(ui, Id::unique("bar"), 34.0, |ui, side, items| {
                    let (widths, rects) = match side {
                        Side::Left => (left, &mut out.left),
                        Side::Right => (right, &mut out.right),
                    };
                    for w in widths {
                        let rect = items.add(ui, |ui| {
                            ui.allocate_exact_size(vec2(*w, 20.0), Sense::hover()).0
                        });
                        rects.push(rect);
                    }
                });
            });
            output.textures_delta.clear();
        }
        out
    }

    fn row(rects: &[Rect]) -> Rect {
        rects.iter().fold(Rect::NOTHING, |a, b| a.union(*b))
    }

    #[test]
    fn groups_that_fit_share_a_row_at_its_ends() {
        let d = drawn(&[800.0], &[150.0, 150.0], &[300.0]);
        let (left, right) = (row(&d.left), row(&d.right));
        assert!(!d.wraps);
        assert!(
            (left.center().y - right.center().y).abs() < 0.5,
            "{left:?} {right:?}"
        );
        assert!(right.left() - left.right() >= GAP, "{left:?} {right:?}");
        assert!(
            (right.right() - d.bar.right()).abs() < 0.5,
            "{right:?} {:?}",
            d.bar
        );
    }

    #[test]
    fn groups_that_would_overlap_take_a_row_each() {
        let d = drawn(&[600.0], &[150.0, 150.0], &[300.0]);
        let (left, right) = (row(&d.left), row(&d.right));
        assert!(d.wraps);
        assert!(right.top() >= left.bottom(), "{left:?} {right:?}");
        assert!(
            (right.right() - d.bar.right()).abs() < 0.5,
            "{right:?} {:?}",
            d.bar
        );
    }

    #[test]
    fn a_group_wider_than_the_bar_wraps_item_by_item_within_it() {
        let d = drawn(&[400.0], &[150.0, 150.0, 150.0], &[250.0, 250.0]);
        assert!(d.wraps);
        for item in d.left.iter().chain(&d.right) {
            assert!(d.bar.contains_rect(*item), "{item:?} beyond {:?}", d.bar);
        }
        assert!(d.left.iter().all(|r| r.width() == 150.0), "{:?}", d.left);
        assert!(d.left[2].top() > d.left[0].bottom(), "{:?}", d.left);
        assert!(
            d.right[0].top() >= row(&d.left).bottom(),
            "{:?} {:?}",
            d.left,
            d.right
        );
        assert!(d.right[1].top() > d.right[0].bottom(), "{:?}", d.right);
    }

    #[test]
    fn a_bar_wide_enough_again_takes_one_row_again() {
        let d = drawn(&[800.0, 400.0, 800.0], &[150.0, 150.0], &[300.0]);
        let (left, right) = (row(&d.left), row(&d.right));
        assert!(!d.wraps);
        assert!(
            (left.center().y - right.center().y).abs() < 0.5,
            "{left:?} {right:?}"
        );
    }
}
