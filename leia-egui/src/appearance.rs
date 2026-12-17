//! The title bar's Appearance button and its popup: the colour theme, reduced motion, the zoom,
//! the language (SH-9), the file dialog (leia's ADR 0168) and the renderer, which applies from the
//! next start. Ctrl+T cycles the themes, Ctrl +/−/0 zoom (eframe's), and so does Ctrl and the
//! wheel ([`WheelZoom`]), without it.

use egui::{Frame, Margin, PopupCloseBehavior, RectAlign, Sense, Ui};
use leia_widgets::popover;

use crate::{
    i18n::Lang,
    language::Language,
    renderer::{self, Choice},
    settings::{self, Settings},
    shell,
    widgets::picker::{self, FileDialog},
};
use leia_widgets::layout;
use leia_widgets::{
    icons, keys,
    theme::{self, Role, Theme, Variant},
};

/// What the popup changed.
#[derive(Default)]
pub struct Changed {
    /// The theme, the motion, the zoom, the file dialog or the renderer, which the settings hold.
    pub look: bool,
    /// The language chosen, which leia saves.
    pub language: Option<Lang>,
    /// The update check at start turned on or off, which leia saves (ADR 0171).
    pub update_check: Option<bool>,
}

/// Draws the button and, while open, its popup; answers what changed.
pub fn button(
    ui: &mut Ui,
    settings: &mut Settings,
    reduced_by_flag: bool,
    language: &Language,
    update_check: Option<bool>,
) -> Changed {
    let tr = &crate::words::tr(ui.ctx());
    let response =
        shell::icon_button(ui, icons::PALETTE).on_hover_text(tr.t("gui-appearance-title"));
    keys::cap(&response, "T");
    let mut changed = false;
    let mut chosen = None;
    let mut checked = None;
    egui::Popup::from_toggle_button_response(&response)
        .close_behavior(PopupCloseBehavior::CloseOnClickOutside)
        .align(RectAlign::BOTTOM_END)
        .gap(6.0)
        .frame(popover::frame(ui.ctx(), 12))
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
                    layout::hbox(ui, 10.0, |ui| {
                        let reduced = reduced_by_flag || settings.reduced();
                        let switch = ui
                            .add_enabled_ui(!reduced_by_flag, |ui| theme::switch(ui, reduced))
                            .inner;
                        let caption =
                            theme::role(ui, Role::Body, tr.t("gui-appearance-reduce-motion"));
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
                    layout::hbox(ui, 6.0, |ui| {
                        let zoom = settings.zoom;
                        if theme::small_button(ui, "−", Variant::Outline)
                            .on_hover_text(zoom_tip(tr, "gui-appearance-smaller", "−"))
                            .clicked()
                        {
                            settings.zoom = settings::zoom_step(zoom, -1);
                        }
                        let label = zoom_label(zoom);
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
                            settings.zoom = settings::zoom_step(zoom, 1);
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
                    // leia's choice, not the GUI's: unknown until leia answered (ADR 0171).
                    if let Some(on) = update_check {
                        ui.add_space(8.0);
                        theme::rule(ui);
                        ui.add_space(8.0);
                        layout::hbox(ui, 10.0, |ui| {
                            let switch = theme::switch(ui, on);
                            let caption =
                                theme::role(ui, Role::Body, tr.t("gui-update-appearance"));
                            if switch.clicked() || caption.interact(Sense::CLICK).clicked() {
                                checked = Some(!on);
                            }
                        });
                    }
                });
        });
    Changed {
        look: changed,
        language: chosen,
        update_check: checked,
    }
}

/// How long the zoom shows after the keys or the wheel changed it, in seconds, and how much of it
/// it fades for.
const ZOOM_SHOWN: f64 = 1.2;
const ZOOM_FADE: f64 = 0.3;

/// The zoom as a percentage: `120 %`.
pub fn zoom_label(zoom: f32) -> String {
    format!("{:.0} %", zoom * 100.0)
}

/// The zoom, in the middle of the window for a moment after the keys or the wheel changed it at
/// `since` (egui's time), fading out unless motion is reduced; answers whether it still shows.
pub fn show_zoom(ctx: &egui::Context, zoom: f32, since: f64) -> bool {
    let age = ctx.input(|i| i.time) - since;
    if !(0.0..ZOOM_SHOWN).contains(&age) {
        return false;
    }
    let fading = age > ZOOM_SHOWN - ZOOM_FADE && !theme::reduced_motion();
    let opacity = if fading {
        ((ZOOM_SHOWN - age) / ZOOM_FADE) as f32
    } else {
        1.0
    };
    egui::Area::new(egui::Id::unique("leia-zoom-shown")) // not words: the area's id
        .order(egui::Order::Tooltip)
        .anchor(egui::Align2::CENTER_CENTER, egui::Vec2::ZERO)
        .interactable(false)
        .show(ctx, |ui| {
            ui.multiply_opacity(opacity);
            // Never wrapped: an area takes the width it had, which a zoom shrinks.
            ui.style_mut().wrap_mode = Some(egui::TextWrapMode::Extend);
            popover::frame(ctx, 12).show(ui, |ui| {
                theme::role(ui, Role::PaneTitle, zoom_label(zoom));
            });
        });
    if fading {
        ctx.request_repaint();
    } else {
        ctx.request_repaint_after_secs((ZOOM_SHOWN - ZOOM_FADE - age).max(0.0) as f32);
    }
    true
}

/// The zoom of the keys, Ctrl +/−/0, which eframe sets on egui itself: a factor that changed from
/// one frame to the next and isn't the app's own is the keys'. The app's own change shows in
/// egui a frame late, and is then the zoom saved, so it isn't taken for the keys'.
#[derive(Default)]
pub struct KeysZoom {
    /// egui's factor in the frame before.
    seen: Option<f32>,
}

impl KeysZoom {
    /// The zoom to save, within the limits, if egui's `factor` is a change of the keys from the
    /// zoom `saved`.
    pub fn adopt(&mut self, factor: f32, saved: f32) -> Option<f32> {
        let differs = |a: f32, b: f32| (a - b).abs() > 0.001;
        let changed = self.seen.is_some_and(|seen| differs(seen, factor));
        self.seen = Some(factor);
        (changed && differs(factor, saved)).then(|| settings::clamp_zoom(factor))
    }
}

/// How far the wheel, turned with Ctrl, goes for a step of the zoom: a notch is 40 points, which
/// egui makes a zoom of `e^(40/200)`, so that a notch, and each of many at once, is one step just
/// under it, and a touchpad's swipe or pinch steps as it adds up.
const WHEEL_STEP: f32 = 0.19;

/// The wheel's zoom, turned with Ctrl, in the steps of the keys rather than continuous, so that
/// the zoom stays on the tenths that Appearance shows and is saved once a step.
#[derive(Default)]
pub struct WheelZoom {
    /// What the turn has added up to, as the logarithm of the zoom egui asked for.
    turned: f32,
}

impl WheelZoom {
    /// The steps that a frame's zoom delta (`InputState::zoom_delta`) completes; a frame without
    /// one ends the turn, and what is left of it.
    pub fn steps(&mut self, delta: f32) -> i32 {
        if !delta.is_finite() || delta <= 0.0 || (delta - 1.0).abs() < f32::EPSILON {
            self.turned = 0.0;
            return 0;
        }
        self.turned += delta.ln();
        let steps = (self.turned / WHEEL_STEP).trunc();
        self.turned -= steps * WHEEL_STEP;
        steps as i32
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
            layout::hbox(ui, 10.0, |ui| {
                let radio = theme::radio(ui, on);
                theme::label(ui, label, 13.0, theme::c().fg, on);
                radio.clicked()
            })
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

    /// The steps of `frames`, each frame's zoom delta as egui reports it.
    fn wheeled(frames: &[f32]) -> i32 {
        let mut wheel = WheelZoom::default();
        frames.iter().map(|delta| wheel.steps(*delta)).sum()
    }

    /// A notch of a wheel, which egui spreads over frames: 40 points at 1/200 a point.
    fn notch(up: bool) -> Vec<f32> {
        let ln = if up { 0.2 } else { -0.2 };
        vec![(ln / 4.0_f32).exp(); 4]
    }

    #[test]
    fn a_notch_of_the_wheel_is_one_step() {
        assert_eq!(wheeled(&notch(true)), 1);
        assert_eq!(wheeled(&notch(false)), -1);
    }

    #[test]
    fn notches_in_a_row_step_once_each_and_a_pause_drops_what_is_left() {
        let mut frames = notch(true);
        frames.extend(notch(true));
        assert_eq!(wheeled(&frames), 2);
        let mut paused = vec![1.04; 3];
        paused.push(1.0);
        paused.extend(vec![1.04; 3]);
        assert_eq!(
            wheeled(&paused),
            0,
            "the rest of a turn doesn't add to the next"
        );
    }

    /// Whether the zoom shows `age` seconds after it changed, drawn in a frame of its own.
    fn shown_after(age: f64) -> bool {
        let ctx = egui::Context::default();
        theme::apply(&ctx, Theme::ZincDark, true);
        let mut shown = false;
        let input = egui::RawInput {
            time: Some(10.0),
            ..Default::default()
        };
        let mut output = ctx.run_ui(input, |ui| {
            shown = show_zoom(ui.ctx(), 1.2, 10.0 - age);
        });
        output.textures_delta.clear();
        shown
    }

    #[test]
    fn the_zoom_shows_as_a_percentage_for_a_moment() {
        assert_eq!(zoom_label(1.2), "120 %");
        assert_eq!(zoom_label(0.75), "75 %");
        assert!(shown_after(0.0));
        assert!(shown_after(1.0), "still, while it fades");
        assert!(!shown_after(ZOOM_SHOWN + 0.01), "then no more");
        assert!(!shown_after(-1.0), "nor before");
    }

    /// The zooms that `KeysZoom` adopts of the factors egui has in successive frames, while the
    /// app's own zoom is `saved`.
    fn adopted(saved: f32, factors: &[f32]) -> Vec<Option<f32>> {
        let mut keys = KeysZoom::default();
        let mut saved = saved;
        factors
            .iter()
            .map(|factor| {
                let adopted = keys.adopt(*factor, saved);
                if let Some(zoom) = adopted {
                    saved = zoom;
                }
                adopted
            })
            .collect()
    }

    #[test]
    fn the_keys_zoom_is_adopted_frame_after_frame() {
        assert_eq!(
            adopted(1.0, &[1.0, 1.1, 1.2, 1.3, 1.3, 1.0]),
            vec![None, Some(1.1), Some(1.2), Some(1.3), None, Some(1.0)]
        );
    }

    #[test]
    fn the_apps_own_zoom_is_not_adopted_while_egui_catches_up() {
        // The app asked for 1.5 at the start, and egui shows it a frame later.
        assert_eq!(adopted(1.5, &[1.0, 1.5, 1.5]), vec![None, None, None]);
        // The wheel stepped to 1.1 while egui still had 1.0.
        assert_eq!(adopted(1.1, &[1.0, 1.0, 1.1]), vec![None, None, None]);
    }

    #[test]
    fn a_zoom_beyond_the_limits_is_kept_within_them() {
        assert_eq!(adopted(2.0, &[2.0, 2.1, 2.0]), vec![None, Some(2.0), None]);
    }

    /// The zoom's area, its width and height, after a few frames at each of `zooms`.
    fn zoom_areas(zooms: &[f32]) -> Vec<egui::Vec2> {
        let ctx = egui::Context::default();
        theme::apply(&ctx, Theme::ZincDark, true);
        let mut sizes = Vec::new();
        let mut time = 0.0;
        for zoom in zooms {
            ctx.set_zoom_factor(*zoom);
            let since = time;
            for _ in 0..3 {
                let input = egui::RawInput {
                    time: Some(time),
                    screen_rect: Some(egui::Rect::from_min_size(
                        egui::Pos2::ZERO,
                        egui::vec2(800.0, 600.0),
                    )),
                    ..Default::default()
                };
                let mut output = ctx.run_ui(input, |ui| {
                    show_zoom(ui.ctx(), *zoom, since);
                });
                output.textures_delta.clear();
                time += 0.01;
            }
            let id = egui::LayerId::new(egui::Order::Tooltip, egui::Id::unique("leia-zoom-shown"));
            let rect = ctx.memory(|m| m.area_rect(id.id)).expect("the zoom shows");
            sizes.push(rect.size());
        }
        sizes
    }

    #[test]
    fn the_zoom_stays_on_one_line_whatever_the_zoom_was() {
        let sizes = zoom_areas(&[1.0, 2.0, 1.0, 1.1]);
        let line = sizes[0].y;
        for size in &sizes {
            assert!((size.y - line).abs() < 1.0, "one line: {sizes:?}");
            assert!(size.x > size.y, "wider than high: {sizes:?}");
        }
    }

    /// The steps that egui's input makes of a wheel's `notches` turned with Ctrl, over a second
    /// of frames.
    fn through_egui(notches: f32) -> i32 {
        let ctx = egui::Context::default();
        let mut wheel = WheelZoom::default();
        let mut steps = 0;
        for frame in 0..60 {
            let mut input = egui::RawInput {
                time: Some(f64::from(frame) / 60.0),
                ..Default::default()
            };
            if frame == 0 {
                input.events.push(egui::Event::MouseWheel {
                    unit: egui::MouseWheelUnit::Line,
                    delta: egui::vec2(0.0, notches),
                    phase: egui::TouchPhase::Move,
                    source: egui::MouseWheelSource::Wheel,
                    modifiers: egui::Modifiers::CTRL,
                });
            }
            let mut output = ctx.run_ui(input, |ui| {
                steps += wheel.steps(ui.input(|i| i.zoom_delta()));
            });
            output.textures_delta.clear();
        }
        steps
    }

    #[test]
    fn egui_makes_a_notch_with_ctrl_one_step() {
        assert_eq!(through_egui(1.0), 1);
        assert_eq!(through_egui(-1.0), -1);
        assert_eq!(through_egui(3.0), 3);
    }

    #[test]
    fn a_touchpads_small_deltas_add_up() {
        assert_eq!(wheeled(&[1.01; 40]), 2, "a slow pinch or swipe steps too");
        assert_eq!(wheeled(&[1.0; 10]), 0);
    }
}
