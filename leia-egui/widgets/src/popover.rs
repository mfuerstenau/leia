//! A popup form anchored to its button, such as a search's settings: a title with what the form is
//! for, its rows, then Cancel and Apply. The button stays pressed while the form is open; Esc and
//! Cancel close it and give the focus back to the button. A menu below its button, and the
//! frame that both, and any popup, are drawn in.

use egui::{
    FocusDirection, Frame, Key, Margin, Modifiers, PopupCloseBehavior, RectAlign, Response, Stroke,
    Ui,
};

use super::button::{Button, Side, Size};
use crate::theme::{self, Role, Variant, c};

/// How a form was left.
#[derive(Clone, Copy, Debug, PartialEq, Eq)]
pub enum FormAnswer {
    Apply,
    Cancel,
}

/// The frame of a popup: the card's fill and border, `margin` inside, lifted by the popup's shadow.
pub fn frame(ctx: &egui::Context, margin: i8) -> Frame {
    Frame::new()
        .fill(c().card)
        .stroke(Stroke::new(1.0, c().border))
        .corner_radius(8)
        .inner_margin(Margin::same(margin))
        .shadow(ctx.global_style().visuals.popup_shadow)
}

/// A menu's margin inside its [`frame`].
pub const MENU_MARGIN: i8 = 6;

/// The menu of `button` while it is open, below it and at its right edge, `width` wide with its
/// frame: `add` with its items 2 apart; closed by a click outside. Answers `add`'s, if open.
pub fn menu<R>(button: &Response, width: f32, add: impl FnOnce(&mut Ui) -> R) -> Option<R> {
    egui::Popup::from_toggle_button_response(button)
        .close_behavior(PopupCloseBehavior::CloseOnClickOutside)
        .align(RectAlign::BOTTOM_END)
        .gap(6.0)
        .frame(frame(&button.ctx, MENU_MARGIN))
        .width(width)
        .show(|ui| {
            ui.set_width(width - 2.0 * f32::from(MENU_MARGIN));
            ui.spacing_mut().item_spacing.y = 2.0;
            add(ui)
        })
        .map(|shown| shown.inner)
}

/// A [`menu`]'s head: what it is about, cut short, and a line about it, wrapped, inset as the
/// items' texts are, with a rule below them.
pub fn menu_head(ui: &mut Ui, title: &str, sub: &str) {
    Frame::new()
        .inner_margin(Margin {
            left: 8,
            right: 8,
            top: 4,
            bottom: 6,
        })
        .show(ui, |ui| {
            ui.spacing_mut().item_spacing.y = 2.0;
            theme::role_cut(ui, Role::Strong, title);
            theme::role_wrap(ui, Role::Secondary, sub);
        });
    theme::rule(ui);
    ui.add_space(4.0);
}

/// A small outline button with a chevron, pressed while its popover is open.
pub fn popover_button(ui: &mut Ui, label: &str) -> Response {
    Button::new(label)
        .size(Size::Small)
        .chevron(Side::Lead)
        .show(ui)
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
    let words = crate::words::words(&ctx);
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
    egui::Popup::from_toggle_button_response(button)
        .close_behavior(PopupCloseBehavior::CloseOnClickOutside)
        .align(RectAlign::BOTTOM_START)
        .gap(6.0)
        .frame(frame(&ctx, 16))
        .width(width - 32.0)
        .show(|ui| {
            ui.set_width(width - 32.0);
            ui.spacing_mut().item_spacing.y = 14.0;
            ui.vertical(|ui| {
                ui.spacing_mut().item_spacing.y = 2.0;
                theme::label(ui, title, 14.0, c().fg, true);
                theme::role(ui, Role::Secondary, description);
            });
            rows(ui);
            theme::rule(ui);
            crate::layout::row(ui, 32.0, crate::layout::GAP_S, |ui| {
                crate::layout::at_right(ui, crate::layout::GAP_S, |ui| {
                    if theme::small_button(
                        ui,
                        &words.text(crate::words::Text::Apply),
                        Variant::Primary,
                    )
                    .clicked()
                    {
                        answer = Some(FormAnswer::Apply);
                    }
                    if theme::small_button(
                        ui,
                        &words.text(crate::words::Text::Cancel),
                        Variant::Ghost,
                    )
                    .clicked()
                    {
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
    crate::layout::row(ui, 36.0, crate::layout::GAP_S, |ui| {
        theme::role(ui, Role::Body, label);
        theme::trailing(ui, egui::Id::unique(("leia-form-row", label)), control)
    })
}
