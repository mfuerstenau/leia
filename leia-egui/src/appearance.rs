//! The title bar's Appearance button and its popup: the colour theme, reduced motion and the zoom.
//! Ctrl+T cycles the themes, and Ctrl +/−/0 zoom (eframe's), without it.

use egui::{Frame, Margin, PopupCloseBehavior, RectAlign, Sense, Stroke, Ui};

use crate::{
    icons, keys,
    settings::{self, Settings},
    shell,
    theme::{self, Theme, Variant},
};

/// Draws the button and, while open, its popup; answers whether a setting changed.
pub fn button(ui: &mut Ui, settings: &mut Settings, reduced_by_flag: bool) -> bool {
    let response = shell::icon_button(ui, icons::PALETTE).on_hover_text("Appearance");
    keys::cap(&response, "T");
    let mut changed = false;
    let frame = Frame::new()
        .fill(theme::c().card)
        .stroke(Stroke::new(1.0, theme::c().border))
        .corner_radius(8)
        .inner_margin(Margin::same(12))
        .shadow(ui.visuals().popup_shadow);
    egui::Popup::from_toggle_button_response(&response)
        .close_behavior(PopupCloseBehavior::CloseOnClickOutside)
        .align(RectAlign::BOTTOM_END)
        .gap(6.0)
        .frame(frame)
        .width(240.0)
        .show(|ui| {
            ui.set_width(240.0);
            ui.spacing_mut().item_spacing.y = 4.0;
            heading(ui, "Theme");
            for option in Theme::ALL {
                if choice(ui, option.name(), settings.theme == option) && settings.theme != option {
                    settings.theme = option;
                    changed = true;
                }
            }
            ui.add_space(8.0);
            theme::rule(ui);
            ui.add_space(8.0);
            ui.horizontal(|ui| {
                ui.spacing_mut().item_spacing.x = 10.0;
                let reduced = reduced_by_flag || settings.reduced();
                let switch = ui
                    .add_enabled_ui(!reduced_by_flag, |ui| theme::switch(ui, reduced))
                    .inner;
                let caption = theme::label(ui, "Reduce motion", 13.0, theme::c().fg, false);
                let caption = caption.interact(Sense::CLICK);
                if !reduced_by_flag && (switch.clicked() || caption.clicked()) {
                    settings.reduced_motion = Some(!reduced);
                    changed = true;
                }
                if reduced_by_flag {
                    caption.on_hover_text("--reduced-motion");
                }
            });
            ui.add_space(8.0);
            theme::rule(ui);
            ui.add_space(8.0);
            heading(ui, "Zoom");
            ui.horizontal(|ui| {
                ui.spacing_mut().item_spacing.x = 6.0;
                let zoom = settings.zoom;
                let step = |z: f32| settings::clamp_zoom((z * 10.0).round() / 10.0);
                if theme::small_button(ui, "−", Variant::Outline)
                    .on_hover_text("Smaller (Ctrl −)")
                    .clicked()
                {
                    settings.zoom = step(zoom - 0.1);
                }
                let label = format!("{:.0} %", zoom * 100.0);
                if theme::small_button(ui, &label, Variant::Ghost)
                    .on_hover_text("Back to 100 % (Ctrl 0)")
                    .clicked()
                {
                    settings.zoom = 1.0;
                }
                if theme::small_button(ui, "+", Variant::Outline)
                    .on_hover_text("Larger (Ctrl +)")
                    .clicked()
                {
                    settings.zoom = step(zoom + 0.1);
                }
                changed |= settings.zoom != zoom;
            });
        });
    changed
}

fn heading(ui: &mut Ui, text: &str) {
    ui.label(theme::text(text, 11.0, theme::c().faint_fg, true).extra_letter_spacing(0.6));
    ui.add_space(2.0);
}

/// A theme as a row with a radio; the radio is its focus stop, the row clicks too.
fn choice(ui: &mut Ui, label: &str, on: bool) -> bool {
    let row = Frame::new()
        .corner_radius(theme::RADIUS)
        .inner_margin(Margin::symmetric(6, 5))
        .show(ui, |ui| {
            ui.set_width(ui.available_width());
            ui.horizontal(|ui| {
                ui.spacing_mut().item_spacing.x = 10.0;
                let radio = theme::radio(ui, on);
                theme::label(ui, label, 13.0, theme::c().fg, on);
                radio.clicked()
            })
            .inner
        });
    row.inner || row.response.interact(Sense::CLICK).clicked()
}
