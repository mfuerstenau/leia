//! The frame around the screens (feature SH-2 of leia's `docs/ui/features.md`): the sidebar, whose
//! places are enabled by what the open index can do, expanded or as a rail of icons, and the title
//! bar, which is the window's own.

use egui::{Align, Color32, CornerRadius, Frame, Layout, Margin, Rect, Sense, Stroke, Ui, vec2};

use crate::i18n::{Arg, Tr};
use crate::{
    format,
    protocol::{Feature, OpenIndexResult, OpenMode, RuntimeFolder, RuntimeState},
    screens::{Nav, Needs, feature_name},
    window,
};
use leia_widgets::button::{Button, IconButton, Size};
use leia_widgets::{
    icons, keys,
    theme::{self, Tone, Variant},
};

pub const SIDEBAR: f32 = 232.0;
pub const RAIL: f32 = 56.0;
/// Below this window width the sidebar is a rail, unless the user chose otherwise.
pub const NARROW: f32 = 900.0;

/// What decides whether a place can be used: the open index, the runtimes' states, why the index
/// opened without a reader, if it did for want of a runtime, and the host leia runs on.
#[derive(Clone, Copy, Default)]
pub struct Facts<'a> {
    pub opened: Option<&'a OpenIndexResult>,
    /// The host leia runs on in remote mode (ADR 0157); a place that needs a local leia is blocked
    /// there (leia's ADR 0158).
    pub remote: Option<&'a str>,
    /// Empty until leia answered `getRuntimes`.
    pub runtimes: &'a [RuntimeFolder],
    /// leia's `MISSING_RUNTIME` message from the open of the index now open.
    pub missing_runtime: Option<&'a str>,
}

/// An action that helps a blocked place.
#[derive(Clone, Copy, Debug, PartialEq, Eq)]
pub enum Help {
    /// The open window.
    Open,
    /// The open window, with the open index's path and a reader chosen.
    OpenWithReader,
    /// The runtimes window.
    Runtimes,
    /// Back to a local leia, from a remote one.
    Disconnect,
}

/// Why a place can't be used, and what helps (SH-2): the sidebar's tooltip and the place's page.
#[derive(Clone, Debug, PartialEq)]
pub struct Blocked {
    pub glyph: &'static str,
    pub title: String,
    pub body: String,
    /// The tooltip: the reason in a line.
    pub tip: String,
    pub actions: Vec<(String, Variant, Help)>,
}

/// Draws the sidebar, expanded or as a rail; answers the place clicked.
pub fn sidebar(
    ui: &mut Ui,
    active: Nav,
    collapsed: bool,
    frameless: bool,
    facts: Facts<'_>,
) -> Option<Nav> {
    let tr = &crate::words::tr(ui.ctx());
    let opened = facts.opened;
    let runtimes = facts.runtimes;
    let mut clicked = None;
    let top = Rect::from_min_size(ui.max_rect().min, vec2(ui.max_rect().width(), window::BAR));
    if frameless {
        window::drag_area(ui, top, "sidebar-drag");
    }
    ui.allocate_ui_with_layout(top.size(), Layout::left_to_right(Align::Center), |ui| {
        brand(ui, collapsed)
    });
    let margin = if collapsed { 8 } else { 12 };
    Frame::new()
        .inner_margin(Margin {
            left: margin,
            right: margin,
            top: 12,
            bottom: 16,
        })
        .show(ui, |ui| {
            ui.set_height(ui.available_height());
            ui.spacing_mut().item_spacing.y = if collapsed { 12.0 } else { 24.0 };
            for (title, places) in [
                (tr.t("gui-shell-section-index"), &Nav::INDEX[..]),
                (tr.t("gui-shell-section-tools"), &Nav::TOOLS[..]),
            ] {
                ui.vertical(|ui| {
                    ui.spacing_mut().item_spacing.y = if collapsed { 4.0 } else { 2.0 };
                    if collapsed {
                        if places[0] == Nav::TOOLS[0] {
                            theme::rule(ui);
                            ui.add_space(8.0);
                        }
                    } else {
                        ui.label(
                            theme::text(&title, 11.0, theme::c().faint_fg, true)
                                .extra_letter_spacing(0.6),
                        );
                        ui.add_space(4.0);
                    }
                    for place in places {
                        let blocked = blocked(tr, *place, facts).map(|b| b.tip);
                        let hit = if collapsed {
                            rail_item(ui, *place, *place == active, blocked.as_deref())
                        } else {
                            item(ui, *place, *place == active, blocked.as_deref())
                        };
                        if hit {
                            clicked = Some(*place);
                        }
                    }
                });
            }
            ui.with_layout(Layout::bottom_up(Align::Min), |ui| {
                if footer(ui, collapsed, opened, runtimes) {
                    clicked = Some(Nav::Runtimes);
                }
            });
        });
    clicked
}

fn runtimes_line(tr: &Tr, runtimes: &[RuntimeFolder]) -> (String, Tone) {
    let loaded = runtimes
        .iter()
        .filter(|r| r.state == RuntimeState::Loaded)
        .count();
    match (loaded, runtimes.len()) {
        (_, 0) => (tr.t("gui-shell-runtimes-reading"), Tone::Neutral),
        (l, n) if l == n => (
            format::counted(tr, "gui-shell-runtimes-loaded", n),
            Tone::Success,
        ),
        (0, _) => (tr.t("gui-shell-runtimes-none"), Tone::Error),
        (l, n) => (
            tr.t_args(
                "gui-shell-runtimes-some",
                &[
                    Arg::number("loaded", l as i64),
                    Arg::number("count", n as i64),
                ],
            ),
            Tone::Warning,
        ),
    }
}

/// The index status and the runtimes; answers whether the runtimes were clicked.
fn footer(
    ui: &mut Ui,
    collapsed: bool,
    opened: Option<&OpenIndexResult>,
    runtimes: &[RuntimeFolder],
) -> bool {
    let tr = &crate::words::tr(ui.ctx());
    let (line, tone) = runtimes_line(tr, runtimes);
    if collapsed {
        let width = ui.available_width();
        let (rect, response) = ui.allocate_exact_size(vec2(width, 28.0), Sense::click());
        theme::focus_ring(ui, &response, theme::RADIUS);
        ui.painter().circle_filled(rect.center(), 4.0, tone.color());
        if response.hovered() {
            ui.painter()
                .circle_stroke(rect.center(), 8.0, Stroke::new(1.0, theme::c().accent));
        }
        let status = match opened {
            Some(opened) => format!("{}\n{line}", file_name(&opened.path)),
            None => format!("{}\n{line}", tr.t("gui-shell-no-index")),
        };
        return response
            .on_hover_text(status)
            .on_hover_cursor(egui::CursorIcon::PointingHand)
            .clicked();
    }
    let mut clicked = false;
    ui.spacing_mut().item_spacing.y = 16.0;
    ui.horizontal(|ui| {
        ui.add_space(6.0);
        let badge = theme::badge(ui, &line, tone);
        let badge = ui.interact(
            badge.rect,
            egui::Id::unique("runtimes-badge"),
            Sense::click(),
        );
        theme::focus_ring(ui, &badge, theme::RADIUS);
        clicked = badge
            .on_hover_text(tr.t("gui-shell-runtimes-open"))
            .clicked();
    });
    ui.horizontal(|ui| {
        ui.add_space(10.0);
        ui.with_layout(Layout::bottom_up(Align::Min), |ui| {
            ui.spacing_mut().item_spacing.y = 2.0;
            // Bottom up: the last line first.
            match opened {
                None => {
                    theme::label(
                        ui,
                        tr.t("gui-shell-no-index-hint"),
                        12.0,
                        theme::c().faint_fg,
                        false,
                    );
                    theme::label(
                        ui,
                        tr.t("gui-shell-no-index-open"),
                        12.0,
                        theme::c().faint_fg,
                        false,
                    );
                    theme::label(
                        ui,
                        tr.t("gui-shell-no-index"),
                        12.0,
                        theme::c().muted_fg,
                        true,
                    );
                }
                Some(opened) => {
                    let key = if opened.mode == OpenMode::Reader {
                        "gui-shell-reader"
                    } else {
                        "gui-shell-no-reader"
                    };
                    theme::label(
                        ui,
                        tr.t_args(key, &[Arg::text("version", &opened.lucene_runtime)]),
                        12.0,
                        theme::c().muted_fg,
                        false,
                    );
                    ui.add(
                        egui::Label::new(theme::text(
                            file_name(&opened.path),
                            12.0,
                            theme::c().fg,
                            true,
                        ))
                        .truncate(),
                    );
                }
            }
        });
    });
    clicked
}

fn brand(ui: &mut Ui, collapsed: bool) {
    ui.add_space(if collapsed { 16.0 } else { 18.0 });
    ui.spacing_mut().item_spacing.x = 10.0;
    let (mark, _) = ui.allocate_exact_size(vec2(24.0, 24.0), Sense::hover());
    ui.painter()
        .rect_filled(mark, CornerRadius::same(theme::RADIUS), theme::c().primary);
    ui.painter().text(
        mark.center(),
        egui::Align2::CENTER_CENTER,
        "l",
        egui::FontId::new(14.0, theme::semibold()),
        theme::c().primary_fg,
    );
    if !collapsed {
        theme::label(ui, "leia", 14.0, theme::c().fg, true); // not words: the product's name
    }
}

/// Why a place can't be used, if it can't. A blocked place can still be entered: it shows why.
pub fn blocked(tr: &Tr, place: Nav, facts: Facts<'_>) -> Option<Blocked> {
    if place.local_only()
        && let Some(host) = facts.remote
    {
        return Some(remote_only(tr, place, host));
    }
    match place.needs() {
        Needs::Nothing => None,
        Needs::Runtime => no_runtime(tr, facts.runtimes),
        Needs::Index(features) => {
            let Some(opened) = facts.opened else {
                return Some(Blocked {
                    glyph: icons::FOLDER_OPEN,
                    title: tr.t("gui-blocked-no-index-title"),
                    body: tr.t("gui-blocked-no-index-body"),
                    tip: tr.t("gui-blocked-no-index-tip"),
                    actions: vec![(
                        tr.t("gui-blocked-no-index-action"),
                        Variant::Primary,
                        Help::Open,
                    )],
                });
            };
            if features.is_empty() || features.iter().any(|f| opened.features.contains(f)) {
                None
            } else if opened.mode == OpenMode::DirectoryOnly {
                Some(needs_reader(tr, place, opened, facts.missing_runtime))
            } else {
                Some(lacks(tr, place, opened, features))
            }
        }
    }
}

/// A place that only a local leia serves, such as the converter, which would write a copy of the
/// index on the host (leia's ADR 0158).
fn remote_only(tr: &Tr, place: Nav, host: &str) -> Blocked {
    let args = [Arg::text("place", place.title(tr)), Arg::text("host", host)];
    Blocked {
        glyph: icons::SERVER,
        title: tr.t_args("gui-blocked-remote-title", &args),
        body: tr.t_args("gui-blocked-remote-body", &args),
        tip: tr.t_args("gui-blocked-remote-tip", &args),
        actions: vec![(
            tr.t("gui-blocked-remote-action"),
            Variant::Primary,
            Help::Disconnect,
        )],
    }
}

/// The analysis takes its components from a loaded runtime (S1); before leia said which are
/// loaded, nothing blocks it.
fn no_runtime(tr: &Tr, runtimes: &[RuntimeFolder]) -> Option<Blocked> {
    let none = !runtimes.is_empty() && runtimes.iter().all(|r| r.state != RuntimeState::Loaded);
    none.then(|| Blocked {
        glyph: icons::PACKAGE,
        title: tr.t("gui-blocked-no-runtime-title"),
        body: tr.t("gui-blocked-no-runtime-body"),
        tip: tr.t("gui-blocked-no-runtime-tip"),
        actions: vec![(
            tr.t("gui-action-install-runtimes"),
            Variant::Primary,
            Help::Runtimes,
        )],
    })
}

fn needs_reader(tr: &Tr, place: Nav, opened: &OpenIndexResult, missing: Option<&str>) -> Blocked {
    let name = file_name(&opened.path);
    let key = if place.plural() {
        "gui-blocked-needs-reader-many"
    } else {
        "gui-blocked-needs-reader-one"
    };
    let title = tr.t_args(key, &[Arg::text("place", place.title(tr))]);
    let name_arg = || Arg::text("name", name);
    match missing {
        Some(message) => Blocked {
            glyph: icons::LOCK,
            title,
            body: tr.t_args(
                "gui-blocked-needs-reader-missing-body",
                &[Arg::text("reason", without_dir(message, &opened.path))],
            ),
            tip: tr.t_args(
                "gui-blocked-needs-reader-missing-tip",
                &[
                    Arg::text(
                        "runtime",
                        runtime_named(message).map_or_else(
                            || tr.t("gui-blocked-needs-reader-missing-its-runtime"),
                            str::to_owned,
                        ),
                    ),
                    name_arg(),
                ],
            ),
            actions: vec![
                (
                    tr.t("gui-action-install-runtimes"),
                    Variant::Primary,
                    Help::Runtimes,
                ),
                (
                    tr.t("gui-blocked-open-with-reader"),
                    Variant::Outline,
                    Help::OpenWithReader,
                ),
            ],
        },
        None => Blocked {
            glyph: icons::LOCK,
            title,
            body: tr.t_args("gui-blocked-needs-reader-chosen-body", &[name_arg()]),
            tip: tr.t_args("gui-blocked-needs-reader-chosen-tip", &[name_arg()]),
            actions: vec![(
                tr.t("gui-blocked-open-with-reader"),
                Variant::Primary,
                Help::OpenWithReader,
            )],
        },
    }
}

fn lacks(tr: &Tr, place: Nav, opened: &OpenIndexResult, features: &[Feature]) -> Blocked {
    let what = match features {
        [feature] => feature_name(tr, *feature),
        _ => place.title(tr),
    };
    let lucene = tr.t_args(
        "gui-lucene",
        &[Arg::text("version", &opened.lucene_runtime)],
    );
    let args = [
        Arg::text("lucene", &lucene),
        Arg::text("name", file_name(&opened.path)),
        Arg::text("what", &what),
    ];
    Blocked {
        glyph: icons::BAN,
        title: tr.t_args("gui-blocked-lacks-title", &args),
        body: tr.t_args("gui-blocked-lacks-body", &args),
        tip: tr.t_args("gui-blocked-lacks-tip", &args),
        actions: Vec::new(),
    }
}

/// leia's message without the folder it ends with (": /the/index"), which the page names already.
pub(crate) fn without_dir<'a>(message: &'a str, path: &str) -> &'a str {
    match message.rsplit_once(": ") {
        Some((head, dir)) if dir.starts_with(path.trim_end_matches('/')) => head,
        _ => message.trim_end_matches('.'),
    }
}

/// The runtime a `MISSING_RUNTIME` message names, such as `runtimes/lucene9`.
fn runtime_named(message: &str) -> Option<&str> {
    let start = message.find("runtimes/")?;
    let rest = &message[start..];
    let end = rest["runtimes/".len()..]
        .find(|c: char| !c.is_ascii_alphanumeric())
        .map_or(rest.len(), |i| i + "runtimes/".len());
    Some(&rest[..end])
}

fn colors(active: bool, blocked: Option<&str>) -> Color32 {
    match (active, blocked) {
        (true, _) => theme::c().fg,
        (false, Some(_)) => theme::c().faint_fg,
        (false, None) => theme::c().muted_fg,
    }
}

fn item(ui: &mut Ui, place: Nav, active: bool, blocked: Option<&str>) -> bool {
    let tr = &crate::words::tr(ui.ctx());
    let response = Frame::new()
        .fill(if active {
            theme::c().muted
        } else {
            Color32::TRANSPARENT
        })
        .corner_radius(theme::RADIUS)
        .inner_margin(Margin::symmetric(10, 6))
        .show(ui, |ui| {
            ui.set_width(ui.available_width());
            ui.horizontal(|ui| {
                let color = colors(active, blocked);
                ui.spacing_mut().item_spacing.x = 10.0;
                theme::icon(ui, place.icon(), 15.0, color);
                theme::label(ui, place.title(tr), 13.0, color, active);
                if keys::shown(ui.ctx()) {
                    ui.with_layout(Layout::right_to_left(Align::Center), |ui| {
                        theme::kbd(ui, place.key())
                    });
                }
            });
        })
        .response;
    // An id of its own: a focus stop that shares the frame's id loses the focus to it (egui calls
    // `ignore_focus` on the frame's id).
    let response = ui.interact(
        response.rect,
        egui::Id::unique(("place", place.slug())),
        Sense::click(),
    );
    finish(ui, response, active, blocked, None)
}

fn rail_item(ui: &mut Ui, place: Nav, active: bool, blocked: Option<&str>) -> bool {
    let tr = &crate::words::tr(ui.ctx());
    let width = ui.available_width();
    let (rect, response) = ui.allocate_exact_size(vec2(width, 36.0), Sense::click());
    if active {
        ui.painter()
            .rect_filled(rect, CornerRadius::same(theme::RADIUS), theme::c().muted);
    }
    // While the hints show, the icon moves left and its key sits beside it.
    let hinted = keys::shown(ui.ctx());
    let icon_at = rect.center() - vec2(if hinted { 8.0 } else { 0.0 }, 0.0);
    theme::paint_icon(
        ui.painter(),
        icon_at,
        place.icon(),
        16.0,
        colors(active, blocked),
    );
    if hinted {
        let size = theme::kbd_size(ui.painter(), place.key());
        let cap = Rect::from_min_size(
            egui::pos2(icon_at.x + 11.0, rect.center().y - size.y / 2.0),
            size,
        );
        theme::paint_kbd(ui.painter(), cap, place.key(), false);
    }
    finish(ui, response, active, blocked, Some(&place.title(tr)))
}

/// Hover, tooltip and click of a place, expanded or in the rail. A blocked place is a focus stop
/// and can be entered, so that a keyboard reaches its reason too; its tooltip says what it lacks.
fn finish(
    ui: &Ui,
    response: egui::Response,
    active: bool,
    blocked: Option<&str>,
    title: Option<&str>,
) -> bool {
    if response.hovered() && !active {
        ui.painter().rect(
            response.rect,
            CornerRadius::same(theme::RADIUS),
            Color32::TRANSPARENT,
            Stroke::new(1.0, theme::c().accent),
            egui::StrokeKind::Inside,
        );
    }
    theme::focus_ring(ui, &response, theme::RADIUS);
    let tip = match (blocked, title) {
        (Some(reason), Some(title)) => Some(format!("{title}: {reason}")),
        (Some(reason), None) => Some(reason.to_owned()),
        (None, title) => title.map(str::to_owned),
    };
    let response = response.on_hover_cursor(egui::CursorIcon::PointingHand);
    match tip {
        Some(tip) => response.on_hover_text(tip).clicked(),
        None => response.clicked(),
    }
}

/// What the title bar asks for.
#[derive(Default)]
pub struct TitleBar {
    pub toggle_sidebar: bool,
    /// Back was clicked: to the place a hand-off came from.
    pub back: bool,
}

/// Draws the title bar: the sidebar's toggle, the breadcrumbs, a drag area, what `actions` adds,
/// and the window's buttons.
pub fn titlebar(
    ui: &mut Ui,
    place: Nav,
    collapsed: bool,
    frameless: bool,
    back: Option<Nav>,
    actions: impl FnOnce(&mut Ui),
) -> TitleBar {
    let tr = &crate::words::tr(ui.ctx());
    let mut bar = TitleBar::default();
    if frameless {
        window::drag_area(ui, ui.max_rect(), "titlebar-drag");
    }
    ui.horizontal_centered(|ui| {
        ui.spacing_mut().item_spacing.x = 8.0;
        ui.add_space(8.0);
        let glyph = if collapsed {
            icons::PANEL_LEFT_OPEN
        } else {
            icons::PANEL_LEFT_CLOSE
        };
        let toggle = icon_button(ui, glyph).on_hover_text(tr.t(if collapsed {
            "gui-shell-sidebar-expand"
        } else {
            "gui-shell-sidebar-collapse"
        }));
        keys::cap(&toggle, "B");
        bar.toggle_sidebar = toggle.clicked();
        ui.add_space(4.0);
        if let Some(back) = back {
            bar.back = back_button(ui, &back.title(tr))
                .on_hover_text(tr.t_args(
                    "gui-shell-back",
                    &[Arg::text("place", back.title(tr)), Arg::key("key", "Alt+←")],
                ))
                .clicked();
            ui.add_space(4.0);
        }
        if !theme::compact(ui) {
            theme::label(ui, "leia", 13.0, theme::c().muted_fg, false); // not words: the product's name
            theme::label(ui, "/", 13.0, theme::c().faint_fg, false);
        }
        theme::label(ui, place.title(tr), 13.0, theme::c().fg, true);
        // The right side is laid out left to right, so that Tab visits it in the order it is seen,
        // and pushed right by its width in the last frame; a change of that width draws again.
        let id = egui::Id::unique("titlebar-right");
        let width: f32 = ui.ctx().data(|d| d.get_temp(id)).unwrap_or(0.0);
        ui.add_space((ui.available_width() - width).max(0.0));
        let start = ui.cursor().min.x;
        actions(ui);
        ui.spacing_mut().item_spacing.x = 0.0;
        if frameless {
            let (line, _) = ui.allocate_exact_size(vec2(17.0, 20.0), Sense::hover());
            ui.painter().vline(
                line.center().x,
                line.y_range(),
                Stroke::new(1.0, theme::c().border),
            );
            window::buttons(ui);
        } else {
            ui.add_space(16.0);
        }
        let used = ui.min_rect().right() - start;
        if (used - width).abs() > 0.5 {
            ui.ctx().data_mut(|d| d.insert_temp(id, used));
            ui.ctx()
                .request_discard("the title bar's right side changed its width");
        }
    });
    bar
}

/// Back to the place a hand-off came from: an arrow and the place's title, outlined.
fn back_button(ui: &mut Ui, title: &str) -> egui::Response {
    Button::new(title)
        .size(Size::Compact)
        .lead(icons::ARROW_LEFT)
        .show(ui)
}

/// A square ghost button with an icon, as high as the title bar's buttons.
pub fn icon_button(ui: &mut Ui, glyph: &str) -> egui::Response {
    IconButton::new(glyph).show(ui)
}

pub fn file_name(path: &str) -> &str {
    path.trim_end_matches('/')
        .rsplit('/')
        .next()
        .unwrap_or(path)
}

#[cfg(test)]
mod tests {
    use super::*;

    const MISSING: &str = "The index was written by Lucene 8.11.0; reading it needs the runtime \
                           runtimes/lucene9, which isn't loaded: /data/demo";

    fn index(mode: OpenMode, features: &[Feature]) -> OpenIndexResult {
        OpenIndexResult {
            features: features.to_vec(),
            indexes: Vec::new(),
            lucene_runtime: "9.12.3".into(),
            max_doc: None,
            mode,
            num_docs: None,
            path: "/data/demo".into(),
            server: None,
            skipped: Vec::new(),
        }
    }

    fn runtime(state: RuntimeState) -> RuntimeFolder {
        RuntimeFolder {
            folder: "lucene10".into(),
            index_majors: vec![9, 10],
            lucene_version: None,
            path: None,
            problem: None,
            state,
        }
    }

    fn facts(opened: Option<&OpenIndexResult>) -> Facts<'_> {
        Facts {
            opened,
            ..Facts::default()
        }
    }

    fn helps(blocked: &Blocked) -> Vec<Help> {
        blocked.actions.iter().map(|(.., help)| *help).collect()
    }

    #[test]
    fn the_converter_needs_a_leia_on_this_computer_and_the_others_dont() {
        let tr = &crate::words::english();
        let opened = index(OpenMode::Reader, &[Feature::IndexStats, Feature::Terms]);
        let remote = Facts {
            opened: Some(&opened),
            remote: Some("db1"),
            ..Facts::default()
        };
        let blocked_there = blocked(tr, Nav::Convert, remote).expect("blocked while remote");
        assert_eq!(blocked_there.title, "Only with a leia on this computer");
        assert_eq!(blocked_there.tip, "Not while connected to db1");
        assert!(blocked_there.body.contains("db1"), "{}", blocked_there.body);
        assert_eq!(helps(&blocked_there), [Help::Disconnect]);
        let without_index = Facts {
            remote: Some("db1"),
            ..Facts::default()
        };
        assert_eq!(
            helps(&blocked(tr, Nav::Convert, without_index).unwrap()),
            [Help::Disconnect],
            "the host first: no index opened there helps"
        );
        for place in [Nav::Overview, Nav::Terms, Nav::Open, Nav::Jars] {
            assert_eq!(blocked(tr, place, remote), None, "{place:?}");
        }
        assert_eq!(blocked(tr, Nav::Convert, facts(Some(&opened))), None);
    }

    #[test]
    fn without_an_index_the_index_places_lead_to_open() {
        let tr = &crate::words::english();
        for place in [Nav::Overview, Nav::Terms, Nav::Commits, Nav::Check] {
            let blocked = blocked(tr, place, facts(None)).unwrap();
            assert_eq!(blocked.title, "No index open");
            assert_eq!(helps(&blocked), [Help::Open]);
        }
        for place in [Nav::Open, Nav::Analysis, Nav::Runtimes, Nav::Log] {
            assert_eq!(blocked(tr, place, facts(None)), None);
        }
    }

    #[test]
    fn an_index_with_a_reader_enables_what_its_runtime_has() {
        let tr = &crate::words::english();
        let opened = index(
            OpenMode::Reader,
            &[
                Feature::IndexStats,
                Feature::Terms,
                Feature::Commits,
                Feature::CheckIndex,
            ],
        );
        for place in [Nav::Overview, Nav::Terms, Nav::Commits, Nav::Check] {
            assert_eq!(blocked(tr, place, facts(Some(&opened))), None);
        }
        let documents = blocked(tr, Nav::Documents, facts(Some(&opened))).unwrap();
        assert_eq!(documents.title, "Not with Lucene 9.12.3");
        assert_eq!(documents.tip, "Not in Lucene 9.12.3: Documents");
        assert!(documents.actions.is_empty());
        let search = blocked(tr, Nav::Search, facts(Some(&opened))).unwrap();
        assert_eq!(search.tip, "Not in Lucene 9.12.3: Search");
    }

    #[test]
    fn the_search_takes_any_of_its_modes() {
        let tr = &crate::words::english();
        let opened = index(OpenMode::Reader, &[Feature::StandardSearch]);
        assert_eq!(blocked(tr, Nav::Search, facts(Some(&opened))), None);
    }

    #[test]
    fn without_a_reader_by_choice_open_with_one_helps() {
        let tr = &crate::words::english();
        let opened = index(
            OpenMode::DirectoryOnly,
            &[Feature::Commits, Feature::CheckIndex],
        );
        assert_eq!(blocked(tr, Nav::Commits, facts(Some(&opened))), None);
        assert_eq!(blocked(tr, Nav::Check, facts(Some(&opened))), None);
        let terms = blocked(tr, Nav::Terms, facts(Some(&opened))).unwrap();
        assert_eq!(terms.title, "Terms need a reader");
        assert_eq!(terms.tip, "Needs a reader: demo opened without one");
        assert_eq!(helps(&terms), [Help::OpenWithReader]);
        let overview = blocked(tr, Nav::Overview, facts(Some(&opened))).unwrap();
        assert_eq!(overview.title, "Overview needs a reader");
    }

    #[test]
    fn without_a_reader_for_want_of_a_runtime_it_names_the_runtime() {
        let tr = &crate::words::english();
        let opened = index(
            OpenMode::DirectoryOnly,
            &[Feature::Commits, Feature::CheckIndex],
        );
        let facts = Facts {
            opened: Some(&opened),
            missing_runtime: Some(MISSING),
            ..Facts::default()
        };
        let terms = blocked(tr, Nav::Terms, facts).unwrap();
        assert_eq!(
            terms.body,
            "The index was written by Lucene 8.11.0; reading it needs the runtime \
             runtimes/lucene9, which isn't loaded. It opened without a reader: its commits and \
             the check work."
        );
        assert_eq!(
            terms.tip,
            "Needs a reader: runtimes/lucene9 isn't loaded, so demo opened without one"
        );
        assert_eq!(helps(&terms), [Help::Runtimes, Help::OpenWithReader]);
    }

    #[test]
    fn the_analysis_needs_a_loaded_runtime_once_leia_said_which() {
        let tr = &crate::words::english();
        let none = [
            runtime(RuntimeState::Missing),
            runtime(RuntimeState::Refused),
        ];
        let one = [
            runtime(RuntimeState::Missing),
            runtime(RuntimeState::Loaded),
        ];
        let with = |runtimes| Facts {
            runtimes,
            ..Facts::default()
        };
        let blocked_ = blocked(tr, Nav::Analysis, with(&none)).unwrap();
        assert_eq!(blocked_.title, "No runtime loaded");
        assert_eq!(helps(&blocked_), [Help::Runtimes]);
        assert_eq!(blocked(tr, Nav::Analysis, with(&one)), None);
        assert_eq!(blocked(tr, Nav::Analysis, with(&[])), None);
    }

    #[test]
    fn a_runtime_is_named_as_leia_names_it() {
        assert_eq!(runtime_named(MISSING), Some("runtimes/lucene9"));
        assert_eq!(runtime_named("no runtime here"), None);
        assert_eq!(without_dir("odd message.", "/data/demo"), "odd message");
    }
}
