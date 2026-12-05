//! The frame around the screens (feature SH-2 of leia's `docs/ui/features.md`): the sidebar, whose
//! places are enabled by what the open index can do, expanded or as a rail of icons, and the title
//! bar, which is the window's own.

use egui::{Align, Color32, CornerRadius, Frame, Layout, Margin, Rect, Sense, Stroke, Ui, vec2};

use crate::{
    icons, keys,
    protocol::{Feature, OpenIndexResult, OpenMode, RuntimeFolder, RuntimeState},
    screens::{Nav, Needs, feature_name},
    theme::{self, Tone, Variant},
    window,
};

pub const SIDEBAR: f32 = 232.0;
pub const RAIL: f32 = 56.0;
/// Below this window width the sidebar is a rail, unless the user chose otherwise.
pub const NARROW: f32 = 900.0;

/// What decides whether a place can be used: the open index, the runtimes' states, and why the
/// index opened without a reader, if it did for want of a runtime.
#[derive(Clone, Copy, Default)]
pub struct Facts<'a> {
    pub opened: Option<&'a OpenIndexResult>,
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
}

/// Why a place can't be used, and what helps (SH-2): the sidebar's tooltip and the place's page.
#[derive(Clone, Debug, PartialEq)]
pub struct Blocked {
    pub glyph: &'static str,
    pub title: String,
    pub body: String,
    /// The tooltip: the reason in a line.
    pub tip: String,
    pub actions: Vec<(&'static str, Variant, Help)>,
}

/// Draws the sidebar, expanded or as a rail; answers the place clicked.
pub fn sidebar(
    ui: &mut Ui,
    active: Nav,
    collapsed: bool,
    frameless: bool,
    facts: Facts<'_>,
) -> Option<Nav> {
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
            for (title, places) in [("INDEX", &Nav::INDEX[..]), ("TOOLS", &Nav::TOOLS[..])] {
                ui.vertical(|ui| {
                    ui.spacing_mut().item_spacing.y = if collapsed { 4.0 } else { 2.0 };
                    if collapsed {
                        if title == "TOOLS" {
                            theme::rule(ui);
                            ui.add_space(8.0);
                        }
                    } else {
                        ui.label(
                            theme::text(title, 11.0, theme::c().faint_fg, true)
                                .extra_letter_spacing(0.6),
                        );
                        ui.add_space(4.0);
                    }
                    for place in places {
                        let blocked = blocked(*place, facts).map(|b| b.tip);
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

fn runtimes_line(runtimes: &[RuntimeFolder]) -> (String, Tone) {
    let loaded = runtimes
        .iter()
        .filter(|r| r.state == RuntimeState::Loaded)
        .count();
    match (loaded, runtimes.len()) {
        (_, 0) => ("Reading the runtimes…".to_owned(), Tone::Neutral),
        (l, n) if l == n => (format!("{n} runtimes loaded"), Tone::Success),
        (0, _) => ("No runtime loaded".to_owned(), Tone::Error),
        (l, n) => (format!("{l} of {n} runtimes loaded"), Tone::Warning),
    }
}

/// The index status and the runtimes; answers whether the runtimes were clicked.
fn footer(
    ui: &mut Ui,
    collapsed: bool,
    opened: Option<&OpenIndexResult>,
    runtimes: &[RuntimeFolder],
) -> bool {
    let (line, tone) = runtimes_line(runtimes);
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
            None => format!("No index open\n{line}"),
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
        clicked = badge.on_hover_text("Open the runtimes").clicked();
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
                        "to browse and search it.",
                        12.0,
                        theme::c().faint_fg,
                        false,
                    );
                    theme::label(ui, "Open an index", 12.0, theme::c().faint_fg, false);
                    theme::label(ui, "No index open", 12.0, theme::c().muted_fg, true);
                }
                Some(opened) => {
                    let mode = if opened.mode == OpenMode::Reader {
                        "with a reader"
                    } else {
                        "without a reader"
                    };
                    theme::label(
                        ui,
                        format!("Lucene {}, {mode}", opened.lucene_runtime),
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
        theme::label(ui, "leia", 14.0, theme::c().fg, true);
    }
}

/// Why a place can't be used, if it can't. A blocked place can still be entered: it shows why.
pub fn blocked(place: Nav, facts: Facts<'_>) -> Option<Blocked> {
    match place.needs() {
        Needs::Nothing => None,
        Needs::Runtime => no_runtime(facts.runtimes),
        Needs::Index(features) => {
            let Some(opened) = facts.opened else {
                return Some(Blocked {
                    glyph: icons::FOLDER_OPEN,
                    title: "No index open".into(),
                    body: "Open one to see its terms, documents and search.".into(),
                    tip: "Needs an open index".into(),
                    actions: vec![("Open an index", Variant::Primary, Help::Open)],
                });
            };
            if features.is_empty() || features.iter().any(|f| opened.features.contains(f)) {
                None
            } else if opened.mode == OpenMode::DirectoryOnly {
                Some(needs_reader(place, opened, facts.missing_runtime))
            } else {
                Some(lacks(place, opened, features))
            }
        }
    }
}

/// The analysis takes its components from a loaded runtime (S1); before leia said which are
/// loaded, nothing blocks it.
fn no_runtime(runtimes: &[RuntimeFolder]) -> Option<Blocked> {
    let none = !runtimes.is_empty() && runtimes.iter().all(|r| r.state != RuntimeState::Loaded);
    none.then(|| Blocked {
        glyph: icons::PACKAGE,
        title: "No runtime loaded".into(),
        body: "The analysis takes its components from a loaded runtime, and none is loaded.".into(),
        tip: "Needs a loaded runtime".into(),
        actions: vec![("Install runtimes", Variant::Primary, Help::Runtimes)],
    })
}

fn needs_reader(place: Nav, opened: &OpenIndexResult, missing: Option<&str>) -> Blocked {
    let name = file_name(&opened.path);
    let verb = if place.plural() { "need" } else { "needs" };
    let title = format!("{} {verb} a reader", place.title());
    let works = "It opened without a reader: its commits and the check work.";
    match missing {
        Some(message) => Blocked {
            glyph: icons::LOCK,
            title,
            body: format!("{}. {works}", without_dir(message, &opened.path)),
            tip: format!(
                "Needs a reader: {} isn't loaded, so {name} opened without one",
                runtime_named(message).unwrap_or("its runtime")
            ),
            actions: vec![
                ("Install runtimes", Variant::Primary, Help::Runtimes),
                ("Open with a reader", Variant::Outline, Help::OpenWithReader),
            ],
        },
        None => Blocked {
            glyph: icons::LOCK,
            title,
            body: format!("{name} opened without one: its commits and the check work."),
            tip: format!("Needs a reader: {name} opened without one"),
            actions: vec![("Open with a reader", Variant::Primary, Help::OpenWithReader)],
        },
    }
}

fn lacks(place: Nav, opened: &OpenIndexResult, features: &[Feature]) -> Blocked {
    let what = match features {
        [feature] => feature_name(*feature).to_lowercase(),
        _ => place.title().to_lowercase(),
    };
    let lucene = format!("Lucene {}", opened.lucene_runtime);
    Blocked {
        glyph: icons::BAN,
        title: format!("Not with {lucene}"),
        body: format!(
            "{} is read by the runtime of {lucene}, which has no {what}.",
            file_name(&opened.path)
        ),
        tip: format!("{lucene} has no {what}"),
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
                theme::label(ui, place.title(), 13.0, color, active);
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
        egui::Id::unique(("place", place.title())),
        Sense::click(),
    );
    finish(ui, response, active, blocked, None)
}

fn rail_item(ui: &mut Ui, place: Nav, active: bool, blocked: Option<&str>) -> bool {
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
    finish(ui, response, active, blocked, Some(place.title()))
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
        let toggle = icon_button(ui, glyph).on_hover_text(if collapsed {
            "Expand the sidebar"
        } else {
            "Collapse the sidebar"
        });
        keys::cap(&toggle, "B");
        bar.toggle_sidebar = toggle.clicked();
        ui.add_space(4.0);
        if let Some(back) = back {
            bar.back = back_button(ui, back.title())
                .on_hover_text(format!("Back to {} (Alt+←)", back.title()))
                .clicked();
            ui.add_space(4.0);
        }
        if !theme::compact(ui) {
            theme::label(ui, "leia", 13.0, theme::c().muted_fg, false);
            theme::label(ui, "/", 13.0, theme::c().faint_fg, false);
        }
        theme::label(ui, place.title(), 13.0, theme::c().fg, true);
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
    let font = egui::FontId::new(13.0, theme::semibold());
    let galley = ui
        .painter()
        .layout_no_wrap(title.to_owned(), font, theme::c().muted_fg);
    let size = vec2(6.0 + 14.0 + 6.0 + galley.size().x + 8.0, 28.0);
    let (rect, response) = ui.allocate_exact_size(size, Sense::click());
    let hovered = response.hovered();
    let color = if hovered {
        theme::c().fg
    } else {
        theme::c().muted_fg
    };
    let painter = ui.painter();
    painter.rect(
        rect,
        CornerRadius::same(theme::RADIUS),
        if hovered {
            theme::c().muted
        } else {
            egui::Color32::TRANSPARENT
        },
        Stroke::new(1.0, theme::c().border),
        egui::StrokeKind::Inside,
    );
    theme::paint_icon(
        painter,
        egui::pos2(rect.left() + 6.0 + 7.0, rect.center().y),
        icons::ARROW_LEFT,
        14.0,
        color,
    );
    painter.galley_with_override_text_color(
        egui::pos2(rect.left() + 26.0, rect.center().y - galley.size().y / 2.0),
        galley,
        color,
    );
    theme::focus_ring(ui, &response, theme::RADIUS);
    response.on_hover_cursor(egui::CursorIcon::PointingHand)
}

/// A 28 px square ghost button with an icon.
pub fn icon_button(ui: &mut Ui, glyph: &str) -> egui::Response {
    let (rect, response) = ui.allocate_exact_size(vec2(28.0, 28.0), Sense::click());
    let hovered = response.hovered();
    if hovered {
        ui.painter()
            .rect_filled(rect, CornerRadius::same(theme::RADIUS), theme::c().muted);
    }
    theme::paint_icon(
        ui.painter(),
        rect.center(),
        glyph,
        15.0,
        if hovered {
            theme::c().fg
        } else {
            theme::c().muted_fg
        },
    );
    theme::focus_ring(ui, &response, theme::RADIUS);
    response.on_hover_cursor(egui::CursorIcon::PointingHand)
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
    fn without_an_index_the_index_places_lead_to_open() {
        for place in [Nav::Overview, Nav::Terms, Nav::Commits, Nav::Check] {
            let blocked = blocked(place, facts(None)).unwrap();
            assert_eq!(blocked.title, "No index open");
            assert_eq!(helps(&blocked), [Help::Open]);
        }
        for place in [Nav::Open, Nav::Analysis, Nav::Runtimes, Nav::Log] {
            assert_eq!(blocked(place, facts(None)), None);
        }
    }

    #[test]
    fn an_index_with_a_reader_enables_what_its_runtime_has() {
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
            assert_eq!(blocked(place, facts(Some(&opened))), None);
        }
        let documents = blocked(Nav::Documents, facts(Some(&opened))).unwrap();
        assert_eq!(documents.title, "Not with Lucene 9.12.3");
        assert_eq!(documents.tip, "Lucene 9.12.3 has no documents");
        assert!(documents.actions.is_empty());
        let search = blocked(Nav::Search, facts(Some(&opened))).unwrap();
        assert_eq!(search.tip, "Lucene 9.12.3 has no search");
    }

    #[test]
    fn the_search_takes_any_of_its_modes() {
        let opened = index(OpenMode::Reader, &[Feature::StandardSearch]);
        assert_eq!(blocked(Nav::Search, facts(Some(&opened))), None);
    }

    #[test]
    fn without_a_reader_by_choice_open_with_one_helps() {
        let opened = index(
            OpenMode::DirectoryOnly,
            &[Feature::Commits, Feature::CheckIndex],
        );
        assert_eq!(blocked(Nav::Commits, facts(Some(&opened))), None);
        assert_eq!(blocked(Nav::Check, facts(Some(&opened))), None);
        let terms = blocked(Nav::Terms, facts(Some(&opened))).unwrap();
        assert_eq!(terms.title, "Terms need a reader");
        assert_eq!(terms.tip, "Needs a reader: demo opened without one");
        assert_eq!(helps(&terms), [Help::OpenWithReader]);
        let overview = blocked(Nav::Overview, facts(Some(&opened))).unwrap();
        assert_eq!(overview.title, "Overview needs a reader");
    }

    #[test]
    fn without_a_reader_for_want_of_a_runtime_it_names_the_runtime() {
        let opened = index(
            OpenMode::DirectoryOnly,
            &[Feature::Commits, Feature::CheckIndex],
        );
        let facts = Facts {
            opened: Some(&opened),
            missing_runtime: Some(MISSING),
            ..Facts::default()
        };
        let terms = blocked(Nav::Terms, facts).unwrap();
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
        let blocked_ = blocked(Nav::Analysis, with(&none)).unwrap();
        assert_eq!(blocked_.title, "No runtime loaded");
        assert_eq!(helps(&blocked_), [Help::Runtimes]);
        assert_eq!(blocked(Nav::Analysis, with(&one)), None);
        assert_eq!(blocked(Nav::Analysis, with(&[])), None);
    }

    #[test]
    fn a_runtime_is_named_as_leia_names_it() {
        assert_eq!(runtime_named(MISSING), Some("runtimes/lucene9"));
        assert_eq!(runtime_named("no runtime here"), None);
        assert_eq!(without_dir("odd message.", "/data/demo"), "odd message");
    }
}
