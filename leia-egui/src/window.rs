//! The window's own frame, in place of the window manager's: the title bar drags and maximizes the
//! window, its buttons minimize, maximize and close it, and a thin band along the edges resizes it.
//! `--native-frame` keeps the window manager's frame instead.

use egui::{
    Context, CornerRadius, CursorIcon, Id, LayerId, Order, PointerButton, Rect, Response, Sense,
    Stroke, StrokeKind, Ui, ViewportCommand, vec2,
};

use crate::{icons, theme};

/// The height of the title bar, and of the sidebar's top row beside it.
pub const BAR: f32 = 44.0;
const BUTTON: f32 = 46.0;
const EDGE: f32 = 5.0;
const CLOSE_HOVER: egui::Color32 = egui::Color32::from_rgb(0xe8, 0x11, 0x23);

fn maximized(ctx: &Context) -> bool {
    ctx.input(|i| i.viewport().maximized.unwrap_or(false))
}

/// Makes a rect drag the window and maximize it on a double click. Call it before drawing what
/// lies on it, so that the widgets on top keep their clicks.
pub fn drag_area(ui: &Ui, rect: Rect, id: &str) -> Response {
    // It clicks and drags, but isn't a focus stop.
    let response = ui.interact(rect, Id::unique(id), Sense::CLICK | Sense::DRAG);
    if response.double_clicked() {
        let max = maximized(ui.ctx());
        ui.ctx().send_viewport_cmd(ViewportCommand::Maximized(!max));
    } else if response.drag_started_by(PointerButton::Primary) {
        ui.ctx().send_viewport_cmd(ViewportCommand::StartDrag);
    }
    response
}

/// The three window buttons, left to right: minimize, maximize or restore, close.
pub fn buttons(ui: &mut Ui) {
    let ctx = ui.ctx().clone();
    if button(ui, icons::MINUS, false)
        .on_hover_text("Minimize")
        .clicked()
    {
        ctx.send_viewport_cmd(ViewportCommand::Minimized(true));
    }
    let max = maximized(&ctx);
    let (glyph, tip) = if max {
        (icons::COPY, "Restore")
    } else {
        (icons::SQUARE, "Maximize")
    };
    if button(ui, glyph, false).on_hover_text(tip).clicked() {
        ctx.send_viewport_cmd(ViewportCommand::Maximized(!max));
    }
    if button(ui, icons::X, true).clicked() {
        ctx.send_viewport_cmd(ViewportCommand::Close);
    }
}

fn button(ui: &mut Ui, glyph: &str, close: bool) -> Response {
    let (rect, response) = ui.allocate_exact_size(vec2(BUTTON, BAR), Sense::click());
    let hovered = response.hovered();
    let (fill, color) = match (hovered, close) {
        (true, true) => (CLOSE_HOVER, egui::Color32::WHITE),
        (true, false) => (theme::c().muted, theme::c().fg),
        (false, _) => (egui::Color32::TRANSPARENT, theme::c().muted_fg),
    };
    ui.painter().rect_filled(rect, 0.0, fill);
    // At the window's edge, the ring goes inside the button.
    theme::focus_ring_at(ui, &response, rect.shrink(4.0), theme::RADIUS);
    let size = if glyph == icons::COPY { 13.0 } else { 15.0 };
    theme::paint_icon(ui.painter(), rect.center(), glyph, size, color);
    response
}

/// The resize band along the edges and corners. Call it after the panels, so that its cursor wins.
pub fn resize_edges(ctx: &Context) {
    if maximized(ctx) {
        return;
    }
    let screen = ctx.content_rect();
    let Some(pos) = ctx.input(|i| i.pointer.hover_pos()) else {
        return;
    };
    let west = pos.x < screen.left() + EDGE;
    let east = pos.x > screen.right() - EDGE;
    let north = pos.y < screen.top() + EDGE;
    let south = pos.y > screen.bottom() - EDGE;
    use egui::ResizeDirection as D;
    let (direction, cursor) = match (north, south, west, east) {
        (true, _, true, _) => (D::NorthWest, CursorIcon::ResizeNorthWest),
        (true, _, _, true) => (D::NorthEast, CursorIcon::ResizeNorthEast),
        (_, true, true, _) => (D::SouthWest, CursorIcon::ResizeSouthWest),
        (_, true, _, true) => (D::SouthEast, CursorIcon::ResizeSouthEast),
        (true, ..) => (D::North, CursorIcon::ResizeNorth),
        (_, true, ..) => (D::South, CursorIcon::ResizeSouth),
        (_, _, true, _) => (D::West, CursorIcon::ResizeWest),
        (_, _, _, true) => (D::East, CursorIcon::ResizeEast),
        _ => return,
    };
    ctx.set_cursor_icon(cursor);
    if ctx.input(|i| i.pointer.primary_pressed()) {
        ctx.send_viewport_cmd(ViewportCommand::BeginResize(direction));
    }
}

/// A hairline around the window, so that it has an edge on any desktop.
pub fn outline(ctx: &Context) {
    if maximized(ctx) {
        return;
    }
    let painter = ctx.layer_painter(LayerId::new(Order::Foreground, Id::unique("leia-outline")));
    painter.rect_stroke(
        ctx.content_rect(),
        CornerRadius::ZERO,
        Stroke::new(1.0, theme::c().input),
        StrokeKind::Inside,
    );
}
