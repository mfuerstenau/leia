//! A pane that fills a height exactly: a head band at its top, a foot band at its bottom, and the
//! body between them, which is what is left. Panes side by side with the same bands have their
//! bodies, such as their tables, at the same top and the same bottom, whatever their heads and
//! feet hold; and a pane never grows past its height, so the page around it doesn't scroll.

use egui::{Align, Id, Layout, Rect, Sense, Ui, UiBuilder, pos2, vec2};

/// The gap between a band and the body.
pub const GAP: f32 = 10.0;

/// How high the foot band is.
#[derive(Clone, Copy, Debug, PartialEq)]
pub enum Foot {
    /// This high, its gap above it included; its content top-down from its top.
    Fixed(f32),
    /// As high as its content was in the last frame, which this id keeps; a change draws again.
    /// It is drawn after the body, as the eye and Tab go.
    Measured(Id),
}

/// Draws a pane `height` high in the width available: `head` into the top `head_height` (its gap
/// below it included), `foot` at the bottom, and `body` between them, which gets the body's height.
pub fn bands<H, B, F>(
    ui: &mut Ui,
    height: f32,
    head_height: f32,
    foot: Foot,
    head: impl FnOnce(&mut Ui) -> H,
    body: impl FnOnce(&mut Ui, f32) -> B,
    draw_foot: impl FnOnce(&mut Ui) -> F,
) -> (H, B, F) {
    let width = ui.available_width();
    let rect = Rect::from_min_size(ui.cursor().min, vec2(width, height));
    let clip = ui.clip_rect();

    let head_rect = Rect::from_min_size(rect.min, vec2(width, head_height));
    let mut head_ui = child(ui, head_rect, Layout::top_down(Align::Min), clip);
    let h = head(&mut head_ui);

    let below_head = Rect::from_min_max(pos2(rect.left(), head_rect.bottom()), rect.max);
    let foot_height = match foot {
        Foot::Fixed(foot_height) => foot_height,
        Foot::Measured(id) => ui.ctx().data(|d| d.get_temp(id)).unwrap_or(0.0),
    };
    let body_rect = Rect::from_min_max(
        below_head.min,
        pos2(
            rect.right(),
            (rect.bottom() - foot_height).max(below_head.top()),
        ),
    );
    let mut body_ui = child(ui, body_rect, Layout::top_down(Align::Min), clip);
    let b = body(&mut body_ui, body_rect.height());

    let foot_rect = Rect::from_min_max(
        pos2(rect.left(), (body_rect.bottom() + GAP).min(rect.bottom())),
        rect.max,
    );
    let mut foot_ui = child(ui, foot_rect, Layout::top_down(Align::Min), clip);
    let f = draw_foot(&mut foot_ui);
    if let Foot::Measured(id) = foot {
        let drawn = foot_ui.min_rect().height();
        let measured = if drawn > 0.0 { drawn + GAP } else { 0.0 };
        if (measured - foot_height).abs() > 0.5 {
            ui.ctx().data_mut(|d| d.insert_temp(id, measured));
            ui.ctx().request_discard("the foot's height changed");
        }
    }

    ui.allocate_rect(rect, Sense::hover());
    (h, b, f)
}

/// A child in `rect`, clipped to it, that leaves the parent's cursor alone.
fn child(ui: &mut Ui, rect: Rect, layout: Layout, clip: Rect) -> Ui {
    let mut child = ui.new_child(UiBuilder::new().max_rect(rect).layout(layout));
    child.set_clip_rect(rect.intersect(clip));
    child
}

/// A pane's head: its title and the line below it, each cut short where it doesn't fit.
pub fn head(ui: &mut Ui, title: &str, sub: &str) {
    ui.vertical(|ui| {
        ui.spacing_mut().item_spacing.y = 2.0;
        crate::theme::truncated(ui, title, 16.0, crate::theme::c().fg, true);
        crate::theme::truncated(ui, sub, 12.0, crate::theme::c().muted_fg, false);
    });
}

/// A pane's [`head`] with `action` at its right, such as a button; answers the action's.
pub fn head_with<R>(ui: &mut Ui, title: &str, sub: &str, action: impl FnOnce(&mut Ui) -> R) -> R {
    ui.horizontal_top(|ui| {
        ui.with_layout(Layout::right_to_left(Align::Min), |ui| {
            let answer = action(ui);
            ui.with_layout(Layout::top_down(Align::Min), |ui| {
                head(ui, title, sub);
            });
            answer
        })
        .inner
    })
    .inner
}

#[cfg(test)]
mod tests {
    use egui::{Pos2, RawInput};

    use super::*;

    /// The body's rect, and the foot's, of a pane 400 high with a head of 90.
    fn drawn(foot: Foot, foot_items: usize) -> (Rect, Rect, f32) {
        let ctx = egui::Context::default();
        let mut body = Rect::NOTHING;
        let mut foot_rect = Rect::NOTHING;
        let mut top = 0.0;
        // Twice: a measured foot takes its height from the frame before.
        for _ in 0..2 {
            let input = RawInput {
                screen_rect: Some(Rect::from_min_size(Pos2::ZERO, vec2(600.0, 800.0))),
                ..RawInput::default()
            };
            let mut output = ctx.run_ui(input, |ui| {
                top = ui.cursor().top();
                bands(
                    ui,
                    400.0,
                    90.0,
                    foot,
                    |ui| ui.label("head"),
                    |ui, height| {
                        body = ui.max_rect();
                        assert_eq!(height, body.height());
                    },
                    |ui| {
                        for _ in 0..foot_items {
                            ui.add_sized(vec2(100.0, 20.0), egui::Label::new("foot"));
                        }
                        foot_rect = ui.min_rect();
                    },
                );
            });
            // Nothing paints here.
            output.textures_delta.clear();
        }
        (body, foot_rect, top)
    }

    #[test]
    fn the_body_is_what_the_bands_leave() {
        let (body, _, top) = drawn(Foot::Fixed(70.0), 1);
        assert_eq!(body.top(), top + 90.0);
        assert_eq!(body.height(), 400.0 - 90.0 - 70.0);
    }

    #[test]
    fn a_measured_foot_ends_at_the_bottom_and_the_body_above_it() {
        let (body, foot, top) = drawn(Foot::Measured(Id::unique("foot")), 2);
        assert!((foot.bottom() - (top + 400.0)).abs() < 0.5, "{foot:?}");
        assert!(
            (body.bottom() - (foot.top() - GAP)).abs() < 0.5,
            "{body:?} {foot:?}"
        );
        assert_eq!(body.top(), top + 90.0);
    }

    #[test]
    fn an_empty_measured_foot_leaves_the_body_all() {
        let (body, _, top) = drawn(Foot::Measured(Id::unique("foot")), 0);
        assert_eq!(body.bottom(), top + 400.0);
    }
}
