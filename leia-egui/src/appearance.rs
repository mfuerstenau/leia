//! The title bar's Appearance button and its popup: the colour theme, reduced motion, the zoom and
//! the language (SH-9). Ctrl+T cycles the themes, and Ctrl +/−/0 zoom (eframe's), without it.

use egui::{Frame, Margin, PopupCloseBehavior, RectAlign, Sense, Stroke, Ui};

use crate::{
    i18n::Lang,
    icons, keys,
    language::Language,
    settings::{self, Settings},
    shell,
    theme::{self, Theme, Variant},
};

/// What the popup changed.
#[derive(Default)]
pub struct Changed {
    /// The theme, the motion or the zoom, which the settings hold.
    pub look: bool,
    /// The language chosen, which leia saves.
    pub language: Option<Lang>,
}

/// Draws the button and, while open, its popup; answers what changed.
pub fn button(
    ui: &mut Ui,
    settings: &mut Settings,
    reduced_by_flag: bool,
    language: &Language,
) -> Changed {
    let tr = &crate::words::tr(ui.ctx());
    let response =
        shell::icon_button(ui, icons::PALETTE).on_hover_text(tr.t("gui-appearance-title"));
    keys::cap(&response, "T");
    let mut changed = false;
    let mut chosen = None;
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
            heading(ui, &tr.t("gui-appearance-theme"));
            for option in Theme::ALL {
                if choice(ui, &option.name(tr), settings.theme == option)
                    && settings.theme != option
                {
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
                let caption = theme::label(
                    ui,
                    tr.t("gui-appearance-reduce-motion"),
                    13.0,
                    theme::c().fg,
                    false,
                );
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
            heading(ui, &tr.t("gui-appearance-zoom"));
            ui.horizontal(|ui| {
                ui.spacing_mut().item_spacing.x = 6.0;
                let zoom = settings.zoom;
                let step = |z: f32| settings::clamp_zoom((z * 10.0).round() / 10.0);
                if theme::small_button(ui, "−", Variant::Outline)
                    .on_hover_text(zoom_tip(tr, "gui-appearance-smaller", "−"))
                    .clicked()
                {
                    settings.zoom = step(zoom - 0.1);
                }
                let label = format!("{:.0} %", zoom * 100.0);
                if theme::small_button(ui, &label, Variant::Ghost)
                    .on_hover_text(zoom_tip(tr, "gui-appearance-zoom-reset", "0"))
                    .clicked()
                {
                    settings.zoom = 1.0;
                }
                if theme::small_button(ui, "+", Variant::Outline)
                    .on_hover_text(zoom_tip(tr, "gui-appearance-larger", "+"))
                    .clicked()
                {
                    settings.zoom = step(zoom + 0.1);
                }
                changed |= settings.zoom != zoom;
            });
            ui.add_space(8.0);
            theme::rule(ui);
            ui.add_space(8.0);
            heading(ui, &tr.t("gui-appearance-language"));
            let shown = &language.choice.lang;
            for (lang, name) in language.languages() {
                if choice(ui, &name, *shown == lang) && *shown != lang {
                    chosen = Some(lang);
                }
            }
            if language.this_run || !language.can_save {
                ui.add_space(2.0);
                ui.label(theme::text(
                    tr.t("gui-appearance-language-not-saved"),
                    12.0,
                    theme::c().muted_fg,
                    false,
                ));
            }
        });
    Changed {
        look: changed,
        language: chosen,
    }
}

/// A zoom button's tooltip with its key: `Smaller (Ctrl −)`.
fn zoom_tip(tr: &crate::i18n::Tr, key: &str, zoom_key: &str) -> String {
    tr.t_args(
        key,
        &[crate::i18n::Arg::text(
            "key",
            format!("{} {zoom_key}", tr.keys("Ctrl")),
        )],
    )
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
