//! A modal question: its title, what it asks, anything to choose, and the actions. The focus starts
//! on the action the caller names, once per question: Cancel for a destructive one.

use egui::{Frame, Id, Key, Margin, Modifiers, Stroke, Ui};

use super::states::{Action, actions_width};
use crate::{
    keys,
    theme::{self, Role, c},
};

/// The frame of a modal: the card's fill and border, `margin` inside, lifted by the window's
/// shadow.
pub fn frame(ctx: &egui::Context, margin: i8) -> Frame {
    Frame::new()
        .fill(c().card)
        .stroke(Stroke::new(1.0, c().border))
        .corner_radius(10)
        .inner_margin(Margin::same(margin))
        .shadow(ctx.global_style().visuals.window_shadow)
}

/// What the user answered.
#[derive(Default, Debug)]
pub struct DialogAnswer {
    /// The action clicked, by its index.
    pub action: Option<usize>,
    /// Esc was pressed.
    pub escaped: bool,
}

/// A modal dialog.
pub struct Dialog<'a> {
    id: Id,
    title: &'a str,
    body: &'a str,
    width: f32,
    actions: &'a [Action<'a>],
    /// The actions at the left, before the others at the right.
    leading: usize,
    focus: usize,
}

impl<'a> Dialog<'a> {
    pub fn new(
        id_salt: impl std::hash::Hash + std::fmt::Debug,
        title: &'a str,
        body: &'a str,
    ) -> Self {
        Self {
            id: Id::unique(("leia-dialog", id_salt)),
            title,
            body,
            width: 440.0,
            actions: &[],
            leading: 0,
            focus: 0,
        }
    }

    pub fn width(mut self, width: f32) -> Self {
        self.width = width;
        self
    }

    /// The actions; the first `leading` at the left, the rest at the right; `focus` the one the
    /// focus starts on.
    pub fn actions(mut self, actions: &'a [Action<'a>], leading: usize, focus: usize) -> Self {
        self.actions = actions;
        self.leading = leading;
        self.focus = focus;
        self
    }

    /// Shows the dialog over everything, with `extra` between the question and the actions.
    pub fn show(self, ctx: &egui::Context, extra: impl FnOnce(&mut Ui)) -> DialogAnswer {
        let mut answer = DialogAnswer::default();
        let question = Id::unique((self.title, self.body));
        egui::Modal::new(self.id)
            .frame(frame(ctx, 24))
            .backdrop_color(c().backdrop)
            .show(ctx, |ui| {
                ui.set_width(self.width.min(ui.ctx().content_rect().width() - 96.0));
                ui.spacing_mut().item_spacing.y = 20.0;
                ui.vertical(|ui| {
                    ui.spacing_mut().item_spacing.y = 6.0;
                    theme::role(ui, Role::PaneTitle, self.title);
                    theme::role_wrap(ui, Role::Label, self.body);
                });
                extra(ui);
                crate::layout::row(ui, 36.0, crate::layout::GAP_S, |ui| {
                    let (left, right) = self.actions.split_at(self.leading.min(self.actions.len()));
                    for (i, (label, variant)) in left.iter().enumerate() {
                        let button = theme::button(ui, label, *variant);
                        self.focus_once(ui, &button, i, question);
                        if button.clicked() {
                            answer.action = Some(i);
                        }
                    }
                    let room = ui.available_width() - actions_width(ui, right, false);
                    ui.add_space(room.max(0.0));
                    for (j, (label, variant)) in right.iter().enumerate() {
                        let i = left.len() + j;
                        let button = theme::button(ui, label, *variant);
                        self.focus_once(ui, &button, i, question);
                        if button.clicked() {
                            answer.action = Some(i);
                        }
                    }
                });
            });
        if answer.action.is_none() && ctx.input_mut(|i| i.consume_key(Modifiers::NONE, Key::Escape))
        {
            answer.escaped = true;
        }
        answer
    }

    /// Gives the named action the focus, once for each question.
    fn focus_once(&self, ui: &Ui, button: &egui::Response, index: usize, question: Id) {
        if index != self.focus {
            return;
        }
        let asked = self.id.with("focused");
        if ui.ctx().data(|d| d.get_temp::<Id>(asked)) != Some(question) {
            ui.ctx().data_mut(|d| d.insert_temp(asked, question));
            button.request_focus();
            keys::show_focus(ui.ctx());
        }
    }
}

/// The actions at the right of a dialog's foot, small, in their order; answers the one clicked.
pub fn footer(ui: &mut Ui, actions: &[Action<'_>]) -> Option<usize> {
    let mut clicked = None;
    crate::layout::row(ui, 36.0, crate::layout::GAP_S, |ui| {
        crate::layout::at_right(ui, crate::layout::GAP_S, |ui| {
            for (i, (label, variant)) in actions.iter().enumerate().rev() {
                if theme::small_button(ui, label, *variant).clicked() {
                    clicked = Some(i);
                }
            }
        });
    });
    clicked
}

/// A dialog's close button, an X, with its tip that Esc closes it too.
pub fn close_button(ui: &mut Ui) -> egui::Response {
    crate::button::IconButton::new(crate::icons::X)
        .show(ui)
        .on_hover_text(crate::words::text(
            ui.ctx(),
            crate::words::Text::Close { key: "Esc" },
        ))
}

/// A window's own dialog, as the export and convert windows are: its title and what it does, a
/// close button, and `add` below them, over the backdrop. Answers whether the close button was
/// clicked; Esc is the caller's, whose meaning differs by state.
pub fn window(
    ctx: &egui::Context,
    id_salt: &str,
    width: f32,
    title: &str,
    body: &str,
    add: impl FnOnce(&mut Ui),
) -> bool {
    let mut closed = false;
    egui::Modal::new(Id::unique(("leia-window", id_salt)))
        .frame(frame(ctx, 24))
        .backdrop_color(c().backdrop)
        .show(ctx, |ui| {
            ui.set_width(width.min(ui.ctx().content_rect().width() - 48.0));
            ui.spacing_mut().item_spacing.y = 20.0;
            ui.horizontal_top(|ui| {
                let room = ui.available_width() - 36.0;
                ui.vertical(|ui| {
                    ui.set_width(room);
                    ui.spacing_mut().item_spacing.y = 6.0;
                    theme::role(ui, Role::PaneTitle, title);
                    if !body.is_empty() {
                        theme::role_wrap(ui, Role::Label, body);
                    }
                });
                closed = crate::layout::at_right_top(ui, |ui| close_button(ui).clicked());
            });
            add(ui);
        });
    closed
}
