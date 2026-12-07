//! A list and the details of its selection, side by side, with a divider that moves the split; in a
//! compact width the details go below the list.

use egui::{
    CornerRadius, EventFilter, Id, Key, Modifiers, Rect, Sense, Stroke, StrokeKind, Ui, UiBuilder,
    pos2, vec2,
};

use crate::{
    icons,
    theme::{self, c},
};

/// The space on each side of the divider.
const GAP: f32 = 24.0;
/// How far an arrow key moves the divider.
const STEP: f32 = 24.0;

/// Draws `list` and `details` split; `initial` is the list's width until the divider is moved, and
/// neither side gets narrower than `min`.
pub fn split<L, D>(
    ui: &mut Ui,
    id_salt: impl std::hash::Hash + std::fmt::Debug,
    initial: f32,
    min: f32,
    list: impl FnOnce(&mut Ui) -> L,
    details: impl FnOnce(&mut Ui) -> D,
) -> (L, D) {
    let id = Id::unique(("leia-split", id_salt));
    if theme::compact(ui) {
        return stacked(ui, list, details);
    }
    let width = ui.available_width();
    let room = width - 2.0 * GAP - 1.0;
    let mut left: f32 = ui.ctx().data(|d| d.get_temp(id)).unwrap_or(initial);
    left = clamp(left, room, min);
    let top = ui.cursor().min;

    let list_rect = Rect::from_min_size(top, vec2(left, ui.available_height()));
    let mut list_ui = ui.new_child(UiBuilder::new().max_rect(list_rect));
    let l = list(&mut list_ui);
    let details_left = top.x + left + 2.0 * GAP + 1.0;
    let details_rect = Rect::from_min_size(
        pos2(details_left, top.y),
        vec2(width - left - 2.0 * GAP - 1.0, ui.available_height()),
    );
    let mut details_ui = ui.new_child(UiBuilder::new().max_rect(details_rect));
    let d = details(&mut details_ui);
    let height = list_ui
        .min_rect()
        .height()
        .max(details_ui.min_rect().height());
    ui.allocate_rect(
        Rect::from_min_size(top, vec2(width, height)),
        Sense::hover(),
    );

    let x = top.x + left + GAP + 0.5;
    let line = Rect::from_min_size(pos2(x - 6.0, top.y), vec2(12.0, height));
    let response = ui.interact(line, id, Sense::drag() | Sense::FOCUSABLE);
    let mut moved = 0.0;
    if response.dragged() {
        moved += response.drag_delta().x;
    }
    if response.has_focus() {
        ui.memory_mut(|m| {
            m.set_focus_lock_filter(
                id,
                EventFilter {
                    horizontal_arrows: true,
                    ..EventFilter::default()
                },
            )
        });
        ui.input_mut(|i| {
            if i.consume_key(Modifiers::NONE, Key::ArrowLeft) {
                moved -= STEP;
            }
            if i.consume_key(Modifiers::NONE, Key::ArrowRight) {
                moved += STEP;
            }
        });
    }
    if moved != 0.0 {
        ui.ctx()
            .data_mut(|d| d.insert_temp(id, clamp(left + moved, room, min)));
        ui.ctx().request_repaint();
    }
    let active = response.hovered() || response.dragged();
    ui.painter().vline(
        x,
        top.y..=top.y + height,
        Stroke::new(1.0, if active { c().muted_fg } else { c().border }),
    );
    grip(ui, pos2(x, top.y + height.min(500.0) / 2.0), true);
    theme::focus_ring_at(ui, &response, line, 3);
    response
        .on_hover_cursor(egui::CursorIcon::ResizeHorizontal)
        .on_hover_text(
            crate::words::tr(ui.ctx())
                .t_args("gui-split-drag", &[crate::i18n::Arg::key("keys", "←/→")]),
        );
    (l, d)
}

/// The list, a rule with its grip, and the details below.
fn stacked<L, D>(
    ui: &mut Ui,
    list: impl FnOnce(&mut Ui) -> L,
    details: impl FnOnce(&mut Ui) -> D,
) -> (L, D) {
    let l = list(ui);
    let (rect, _) = ui.allocate_exact_size(vec2(ui.available_width(), 1.0), Sense::hover());
    ui.painter().rect_filled(rect, 0.0, c().border);
    grip(ui, pos2(rect.center().x, rect.center().y), false);
    let d = details(ui);
    (l, d)
}

/// The grip in the divider's middle, which says that it drags.
fn grip(ui: &Ui, center: egui::Pos2, vertical: bool) {
    let size = if vertical {
        vec2(12.0, 24.0)
    } else {
        vec2(24.0, 12.0)
    };
    let rect = Rect::from_center_size(center, size);
    ui.painter().rect(
        rect,
        CornerRadius::same(3),
        c().muted,
        Stroke::new(1.0, c().border),
        StrokeKind::Inside,
    );
    let painter = ui.painter();
    if vertical {
        theme::paint_icon(painter, center, icons::GRIP_VERTICAL, 12.0, c().faint_fg);
    } else {
        // The glyph turned: three pairs of dots across.
        for dx in [-4.0, 0.0, 4.0] {
            for dy in [-2.0, 2.0] {
                painter.circle_filled(center + vec2(dx, dy), 1.0, c().faint_fg);
            }
        }
    }
}

fn clamp(left: f32, room: f32, min: f32) -> f32 {
    left.clamp(min.min(room / 2.0), (room - min).max(room / 2.0))
}

#[cfg(test)]
mod tests {
    use super::clamp;

    #[test]
    fn neither_side_gets_too_narrow() {
        assert_eq!(clamp(340.0, 900.0, 240.0), 340.0);
        assert_eq!(clamp(100.0, 900.0, 240.0), 240.0);
        assert_eq!(clamp(800.0, 900.0, 240.0), 660.0);
        assert_eq!(clamp(100.0, 300.0, 240.0), 150.0);
    }
}
