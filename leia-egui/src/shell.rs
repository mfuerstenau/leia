//! The frame around the screens (feature SH-2 of leia's `docs/ui/features.md`): the sidebar, whose
//! places are enabled by what the open index can do, expanded or as a rail of icons, and the title
//! bar, which is the window's own.

use egui::{Align, Color32, CornerRadius, Frame, Layout, Margin, Rect, Sense, Stroke, Ui, vec2};

use crate::{
    icons, keys,
    protocol::{OpenIndexResult, OpenMode, RuntimeFolder, RuntimeState},
    screens::{Nav, Needs},
    theme::{self, Tone},
    window,
};

pub const SIDEBAR: f32 = 232.0;
pub const RAIL: f32 = 56.0;
/// Below this window width the sidebar is a rail, unless the user chose otherwise.
pub const NARROW: f32 = 900.0;

/// Draws the sidebar, expanded or as a rail; answers the place clicked.
pub fn sidebar(
    ui: &mut Ui,
    active: Nav,
    collapsed: bool,
    frameless: bool,
    opened: Option<&OpenIndexResult>,
    runtimes: &[RuntimeFolder],
) -> Option<Nav> {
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
                        let blocked = blocked(*place, opened);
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

/// Why a place can't be entered, if it can't.
pub fn blocked(place: Nav, opened: Option<&OpenIndexResult>) -> Option<String> {
    match place.needs() {
        Needs::Nothing => None,
        Needs::Index(feature) => match (opened, feature) {
            (None, _) => Some("Needs an open index".into()),
            (Some(opened), Some(feature)) if !opened.features.contains(&feature) => {
                Some(if opened.mode == OpenMode::DirectoryOnly {
                    "Needs an index opened with a reader".into()
                } else {
                    format!(
                        "The runtime of this index lacks {}",
                        crate::screens::feature_name(feature)
                    )
                })
            }
            _ => None,
        },
    }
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
        sense(blocked),
    );
    finish(ui, response, active, blocked, None)
}

fn rail_item(ui: &mut Ui, place: Nav, active: bool, blocked: Option<&str>) -> bool {
    let width = ui.available_width();
    let (rect, response) = ui.allocate_exact_size(vec2(width, 36.0), sense(blocked));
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

/// A place senses clicks, and so is a focus stop, unless it is blocked.
fn sense(blocked: Option<&str>) -> Sense {
    if blocked.is_some() {
        Sense::hover()
    } else {
        Sense::click()
    }
}

/// Hover, tooltip and click of a place, expanded or in the rail.
fn finish(
    ui: &Ui,
    response: egui::Response,
    active: bool,
    blocked: Option<&str>,
    title: Option<&str>,
) -> bool {
    if response.hovered() && !active && blocked.is_none() {
        ui.painter().rect(
            response.rect,
            CornerRadius::same(theme::RADIUS),
            Color32::TRANSPARENT,
            Stroke::new(1.0, theme::c().accent),
            egui::StrokeKind::Inside,
        );
    }
    theme::focus_ring(ui, &response, theme::RADIUS);
    match (blocked, title) {
        (Some(reason), Some(title)) => {
            response.on_hover_text(format!("{title}: {reason}"));
            false
        }
        (Some(reason), None) => {
            response.on_hover_text(reason);
            false
        }
        (None, title) => {
            let response = response.on_hover_cursor(egui::CursorIcon::PointingHand);
            let response = match title {
                Some(title) => response.on_hover_text(title),
                None => response,
            };
            response.clicked()
        }
    }
}

/// What the title bar asks for.
#[derive(Default)]
pub struct TitleBar {
    pub toggle_sidebar: bool,
}

/// Draws the title bar: the sidebar's toggle, the breadcrumbs, a drag area, what `actions` adds,
/// and the window's buttons.
pub fn titlebar(
    ui: &mut Ui,
    place: Nav,
    collapsed: bool,
    frameless: bool,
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
