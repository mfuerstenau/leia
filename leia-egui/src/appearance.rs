//! The title bar's Appearance button and its popup: the colour theme, reduced motion, the zoom,
//! the language (SH-9), the file dialog (leia's ADR 0168) and the renderer, which applies from the
//! next start. Ctrl+T cycles the themes, and Ctrl +/−/0 zoom (eframe's), without it.

use egui::{Frame, Margin, PopupCloseBehavior, RectAlign, Sense, Stroke, Ui};

use crate::{
    i18n::Lang,
    language::Language,
    renderer::{self, Choice},
    settings::{self, Settings},
    shell,
    widgets::picker::{self, FileDialog},
};
use leia_widgets::{
    icons, keys,
    theme::{self, Theme, Variant},
};

/// What the popup changed.
#[derive(Default)]
pub struct Changed {
    /// The theme, the motion, the zoom, the file dialog or the renderer, which the settings hold.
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
            // Below the button, within the window: the rest scrolls.
            let room = ui.ctx().content_rect().bottom() - response.rect.bottom() - 32.0;
            egui::ScrollArea::vertical()
                .max_height(room.max(120.0))
                .show(ui, |ui| {
                    ui.set_width(240.0);
                    ui.spacing_mut().item_spacing.y = 4.0;
                    heading(ui, &tr.t("gui-appearance-theme"));
                    for option in Theme::ALL {
                        if choice(ui, &theme_name(tr, option), settings.theme == option)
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
                    heading(ui, &tr.t("common-language"));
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
                    ui.add_space(8.0);
                    theme::rule(ui);
                    ui.add_space(8.0);
                    changed |= file_dialog_choice(ui, tr, settings);
                    ui.add_space(8.0);
                    theme::rule(ui);
                    ui.add_space(8.0);
                    changed |= renderer_choice(ui, tr, settings);
                });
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

/// The dialog a path field opens where it lists this computer: the system's, where the desktop
/// has one, or leia's own; answers whether the choice changed.
fn file_dialog_choice(ui: &mut Ui, tr: &crate::i18n::Tr, settings: &mut Settings) -> bool {
    let mut changed = false;
    heading(ui, &tr.t("gui-appearance-file-dialog"));
    let available = picker::available();
    for option in FileDialog::ALL {
        let (name, enabled) = match option {
            FileDialog::System => (tr.t("gui-appearance-file-dialog-system"), available),
            FileDialog::Leia => (tr.t("gui-appearance-file-dialog-leia"), true),
        };
        // Without a system's dialog, leia's own opens whatever is saved.
        let on =
            settings.file_dialog == option && enabled || option == FileDialog::Leia && !available;
        let clicked = ui.add_enabled_ui(enabled, |ui| choice(ui, &name, on)).inner;
        if clicked && enabled && settings.file_dialog != option {
            settings.file_dialog = option;
            changed = true;
        }
    }
    let note = if available {
        tr.t("gui-appearance-file-dialog-remote")
    } else {
        tr.t("gui-appearance-file-dialog-none")
    };
    ui.add_space(2.0);
    ui.label(theme::text(note, 12.0, theme::c().muted_fg, false));
    changed
}

/// The renderer to prefer from the next start, and what draws the window now; answers whether
/// the choice changed.
fn renderer_choice(ui: &mut Ui, tr: &crate::i18n::Tr, settings: &mut Settings) -> bool {
    let mut changed = false;
    heading(ui, &tr.t("gui-appearance-renderer"));
    for option in Choice::offered() {
        let name = match option.backend() {
            Some(backend) => renderer::backend_name(backend),
            None => tr.t("gui-appearance-renderer-auto"),
        };
        if choice(ui, &name, settings.renderer == option) && settings.renderer != option {
            settings.renderer = option;
            changed = true;
        }
    }
    let note = |ui: &mut Ui, text: String| {
        ui.label(theme::text(text, 12.0, theme::c().muted_fg, false));
    };
    if let Some(used) = renderer::used() {
        ui.add_space(2.0);
        note(
            ui,
            tr.t_args(
                "gui-appearance-renderer-in-use",
                &[
                    crate::i18n::Arg::text("backend", renderer::backend_name(used.backend)),
                    crate::i18n::Arg::text("adapter", &used.adapter),
                ],
            ),
        );
        if settings.renderer != used.choice {
            note(ui, tr.t("gui-appearance-renderer-next-start"));
        }
    }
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

/// A theme's name in the language chosen.
pub fn theme_name(tr: &crate::i18n::Tr, theme: Theme) -> String {
    tr.t(match theme {
        Theme::ZincDark => "gui-theme-zinc-dark",
        Theme::ZincLight => "gui-theme-zinc-light",
        Theme::Nord => "gui-theme-nord",
        Theme::NordAurora => "gui-theme-nord-aurora",
        Theme::Acronym => "gui-theme-acronym",
    })
}

#[cfg(test)]
mod tests {
    use super::*;

    /// The file dialog's section, drawn once with `settings`; answers whether it changed them.
    fn drawn(settings: &mut Settings) -> bool {
        let ctx = egui::Context::default();
        theme::apply(&ctx, Theme::ZincDark, true);
        let tr = crate::words::english();
        let mut changed = true;
        let mut output = ctx.run_ui(egui::RawInput::default(), |ui| {
            changed = file_dialog_choice(ui, &tr, settings);
        });
        output.textures_delta.clear();
        changed
    }

    #[test]
    fn the_file_dialogs_section_draws_either_choice_and_changes_nothing_unasked() {
        for dialog in FileDialog::ALL {
            let mut settings = Settings {
                file_dialog: dialog,
                ..Settings::default()
            };
            assert!(!drawn(&mut settings));
            assert_eq!(settings.file_dialog, dialog);
        }
    }
}
