//! A popup form anchored to its button, such as a search's settings: a title with what the form is
//! for, its rows, then Cancel and Apply. The button stays pressed while the form is open; Esc and
//! Cancel close it and give the focus back to the button.

use egui::{
    Align, CornerRadius, FocusDirection, Frame, Key, Layout, Margin, Modifiers, PopupCloseBehavior,
    RectAlign, Response, Sense, Stroke, StrokeKind, Ui, vec2,
};

use crate::{
    icons,
    theme::{self, Variant, c},
};

/// How a form was left.
#[derive(Clone, Copy, Debug, PartialEq, Eq)]
pub enum FormAnswer {
    Apply,
    Cancel,
}

/// A small outline button with a chevron, pressed while its popover is open.
pub fn popover_button(ui: &mut Ui, label: &str) -> Response {
    let font = egui::FontId::new(13.0, theme::semibold());
    let galley = ui.painter().layout_no_wrap(label.to_owned(), font, c().fg);
    let size = vec2(12.0 + 14.0 + 6.0 + galley.size().x + 12.0, 32.0);
    let (rect, response) = ui.allocate_exact_size(size, Sense::click());
    let open = egui::Popup::is_id_open(ui.ctx(), egui::Popup::default_response_id(&response));
    let fill = if open {
        c().accent
    } else if response.hovered() {
        c().muted
    } else {
        egui::Color32::TRANSPARENT
    };
    ui.painter().rect(
        rect,
        CornerRadius::same(theme::RADIUS),
        fill,
        Stroke::new(1.0, c().input),
        StrokeKind::Inside,
    );
    let chevron = if open {
        icons::CHEVRON_UP
    } else {
        icons::CHEVRON_DOWN
    };
    theme::paint_icon(
        ui.painter(),
        egui::pos2(rect.left() + 12.0 + 7.0, rect.center().y),
        chevron,
        14.0,
        c().fg,
    );
    ui.painter().galley(
        egui::pos2(rect.left() + 32.0, rect.center().y - galley.size().y / 2.0),
        galley,
        c().fg,
    );
    theme::focus_ring(ui, &response, theme::RADIUS);
    response.on_hover_cursor(egui::CursorIcon::PointingHand)
}

/// The form of `button`, while it is open: `rows` between the heading and Cancel and Apply.
/// `open` opens it (for screenshots). Answers how it was left.
pub fn popover_form(
    ui: &mut Ui,
    button: &Response,
    title: &str,
    description: &str,
    width: f32,
    open: bool,
    rows: impl FnOnce(&mut Ui),
) -> Option<FormAnswer> {
    let ctx = ui.ctx().clone();
    let popup_id = egui::Popup::default_response_id(button);
    if open {
        egui::Popup::open_id(&ctx, popup_id);
    }
    let was_open = egui::Popup::is_id_open(&ctx, popup_id);
    let mut answer = None;
    if was_open && ctx.input_mut(|i| i.consume_key(Modifiers::NONE, Key::Escape)) {
        answer = Some(FormAnswer::Cancel);
    }
    // Opened from the keyboard: the focus goes on to the form's first control.
    let opened_id = popup_id.with("opened");
    let opened_before: bool = ctx.data(|d| d.get_temp(opened_id)).unwrap_or(false);
    let frame = Frame::new()
        .fill(c().card)
        .stroke(Stroke::new(1.0, c().border))
        .corner_radius(8)
        .inner_margin(Margin::same(16))
        .shadow(ui.visuals().popup_shadow);
    egui::Popup::from_toggle_button_response(button)
        .close_behavior(PopupCloseBehavior::CloseOnClickOutside)
        .align(RectAlign::BOTTOM_START)
        .gap(6.0)
        .frame(frame)
        .width(width - 32.0)
        .show(|ui| {
            ui.set_width(width - 32.0);
            ui.spacing_mut().item_spacing.y = 14.0;
            ui.vertical(|ui| {
                ui.spacing_mut().item_spacing.y = 2.0;
                theme::label(ui, title, 14.0, c().fg, true);
                theme::label(ui, description, 12.0, c().muted_fg, false);
            });
            rows(ui);
            theme::rule(ui);
            theme::row(ui, 32.0, |ui| {
                ui.with_layout(Layout::right_to_left(Align::Center), |ui| {
                    ui.spacing_mut().item_spacing.x = 8.0;
                    if theme::small_button(ui, "Apply", Variant::Primary).clicked() {
                        answer = Some(FormAnswer::Apply);
                    }
                    if theme::small_button(ui, "Cancel", Variant::Ghost).clicked() {
                        answer = Some(FormAnswer::Cancel);
                    }
                });
            });
        });
    let is_open = egui::Popup::is_id_open(&ctx, popup_id);
    if is_open && !opened_before && button.has_focus() {
        ctx.memory_mut(|m| m.move_focus(FocusDirection::Next));
    }
    ctx.data_mut(|d| d.insert_temp(opened_id, is_open && answer.is_none()));
    if answer.is_some() {
        egui::Popup::close_id(&ctx, popup_id);
        button.request_focus();
    }
    answer
}

/// A row of a form: its label at the left, its control at the right.
pub fn form_row<R>(ui: &mut Ui, label: &str, control: impl FnOnce(&mut Ui) -> R) -> R {
    theme::row(ui, 36.0, |ui| {
        theme::label(ui, label, 13.0, c().fg, false);
        theme::trailing(ui, egui::Id::unique(("leia-form-row", label)), control)
    })
}
