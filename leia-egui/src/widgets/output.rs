//! A long report as a window of lines around an anchor (leia's ADR 0146 §6): the view carries the
//! line count, the widest line and the lines near the anchor, with their `offset`; the pane draws the
//! whole report's height and width, the lines outside the window as placeholders. While it follows,
//! it shows the end as lines come; a scroll up stops that, and a scroll to the end, End or the
//! Follow switch starts it again. Each change of following, and each scroll that leaves the window,
//! asks the session to move the window (`scroll`), at most every 100 ms. Its text is selected as a
//! text field's, by the pointer, Shift, a double click or Ctrl+A, and Ctrl+C or the menu copies it;
//! the selection is kept by line and column, so that it stays as the pane scrolls, and a copy takes
//! the lines the view carries. The check's output is one; the log's lines are another
//! (`design/patterns-output.png`).

use egui::{
    CornerRadius, CursorIcon, Event, EventFilter, FontId, Id, Key, Modifiers, Pos2, Rect,
    ScrollArea, Sense, Stroke, StrokeKind, Ui, UiBuilder, containers::scroll_area::ScrollSource,
    pos2, vec2,
};

use crate::i18n::{Arg, Tr};
use crate::{
    theme::{self, c},
    widgets::{
        states::paint_skeleton,
        table::{keep_the_wheel, style_scroll_bar},
    },
};

/// A line's height: Hack at 12 px and its leading.
pub const LINE: f32 = 18.0;
/// The padding around the lines.
const PAD_X: f32 = 12.0;
const PAD_Y: f32 = 10.0;
/// The room the scroll bars take at the right and the bottom.
const BAR_ROOM: f32 = 14.0;
/// How far ←/→ scroll sideways, in characters, as the TUI's.
const COLUMN_STEP: f32 = 20.0;
/// How often a scroll may ask for lines, at most.
const ASK_EVERY: f64 = 0.1;

/// How a line reads.
#[derive(Clone, Copy, Debug, PartialEq, Eq)]
pub enum Tone {
    Plain,
    Warning,
    Error,
}

/// The report's window, as a view carries it.
pub struct Lines<'a> {
    /// Changes when the report starts anew, such as with each check: its scroll is kept per list.
    pub list: i64,
    pub count: usize,
    /// The widest line, in characters, for the sideways scroll.
    pub widest: usize,
    /// Whether the view follows the end.
    pub follow: bool,
    /// The first line the window carries.
    pub offset: usize,
    pub lines: &'a [(&'a str, Tone)],
}

/// What the pane asks of its session.
#[derive(Clone, Copy, Debug, Default, PartialEq, Eq)]
pub struct OutputResponse {
    /// Move the window to this top line, following the end or not.
    pub scroll: Option<(usize, bool)>,
    /// The selection went onto the clipboard: the lines copied, of the lines selected, which are
    /// more where the selection reaches past the lines the view carries.
    pub copied: Option<(usize, usize)>,
}

/// A place in the report: a line and a column, in characters.
#[derive(Clone, Copy, Debug, Default, PartialEq, Eq, PartialOrd, Ord)]
pub struct Spot {
    pub line: usize,
    pub column: usize,
}

/// A selection: where it started and where it ends now, either way round.
#[derive(Clone, Copy, Debug, PartialEq, Eq)]
pub struct Selection {
    pub anchor: Spot,
    pub cursor: Spot,
}

impl Selection {
    fn at(spot: Spot) -> Self {
        Self {
            anchor: spot,
            cursor: spot,
        }
    }

    /// A whole line.
    fn line(line: usize) -> Self {
        Self {
            anchor: Spot { line, column: 0 },
            cursor: Spot {
                line,
                column: usize::MAX,
            },
        }
    }

    /// Its start and its end.
    pub fn ordered(self) -> (Spot, Spot) {
        if self.anchor <= self.cursor {
            (self.anchor, self.cursor)
        } else {
            (self.cursor, self.anchor)
        }
    }

    fn is_empty(self) -> bool {
        self.anchor == self.cursor
    }
}

/// What the pane remembers of a report between frames.
#[derive(Clone, Default)]
struct Memory {
    /// Following as the pane last decided, until the view says the same.
    follow: Option<bool>,
    /// The scroll's offsets after the last frame.
    offset: egui::Vec2,
    /// A move to ask for, kept while the throttle holds it back.
    pending: Option<(usize, bool)>,
    /// What was asked last, and when.
    asked: Option<(usize, bool)>,
    asked_at: f64,
    /// The line a right-click landed on, for the copy menu.
    menu: Option<usize>,
    /// The text selected, by its lines and columns, which the scroll leaves where it is.
    selection: Option<Selection>,
}

pub struct Output<'a> {
    id: Id,
    title: &'a str,
    height: f32,
    /// What the pane says while it has no lines: a title and a line under it.
    empty: Option<(&'a str, &'a str)>,
    /// The line a pane shown the first time starts at, unless it follows.
    start_at: Option<usize>,
}

impl<'a> Output<'a> {
    pub fn new(id_salt: impl std::hash::Hash + std::fmt::Debug, title: &'a str) -> Self {
        Self {
            id: Id::unique(("leia-output", id_salt)),
            title,
            height: 300.0,
            empty: None,
            start_at: None,
        }
    }

    /// Starts a pane shown the first time at `line`, unless it follows: for the patterns' page.
    pub fn start_at(mut self, line: usize) -> Self {
        self.start_at = Some(line);
        self
    }

    /// What the pane says while it has no lines.
    pub fn empty(mut self, title: &'a str, body: &'a str) -> Self {
        self.empty = Some((title, body));
        self
    }

    /// The pane's height, its header not included.
    pub fn height(mut self, height: f32) -> Self {
        self.height = height;
        self
    }

    /// The id of the pane's focus stop.
    pub fn id(&self) -> Id {
        self.id
    }

    /// Draws the header and the pane over `report`.
    pub fn show(self, ui: &mut Ui, report: &Lines<'_>) -> OutputResponse {
        let tr = &crate::words::tr(ui.ctx());
        let memory_id = self.id.with(report.list);
        let remembered: Option<Memory> = ui.ctx().data(|d| d.get_temp(memory_id));
        let fresh = remembered.is_none();
        let mut memory = remembered.unwrap_or_default();
        if memory.follow == Some(report.follow) {
            memory.follow = None;
        }
        let mut follow = memory.follow.unwrap_or(report.follow);
        let mut out = OutputResponse::default();
        let rows = ((self.height - 2.0 * PAD_Y - BAR_ROOM) / LINE)
            .floor()
            .max(1.0) as usize;
        let shown_top = if follow {
            report.count.saturating_sub(rows)
        } else {
            ((memory.offset.y / LINE).floor().max(0.0) as usize).min(report.count)
        };

        // The header: the title, the lines shown, and Follow.
        let mut switched = None;
        theme::row(ui, 20.0, |ui| {
            ui.spacing_mut().item_spacing.x = 8.0;
            theme::label(ui, self.title, 13.0, c().fg, true);
            theme::label(
                ui,
                shown(tr, shown_top, rows, report.count),
                12.0,
                c().muted_fg,
                false,
            );
            ui.with_layout(egui::Layout::right_to_left(egui::Align::Center), |ui| {
                let switch = theme::switch(ui, follow).on_hover_text(tr.t(if follow {
                    "gui-output-follow-stop"
                } else {
                    "gui-output-follow-start"
                }));
                if switch.clicked() {
                    switched = Some(!follow);
                }
                theme::label(ui, tr.t("gui-output-follow"), 12.0, c().muted_fg, false);
            });
        });
        // 8 px between the header and the pane, whatever the page's spacing.
        ui.add_space(8.0 - ui.spacing().item_spacing.y);

        let font = FontId::monospace(12.0);
        let char_width = ui.fonts_mut(|f| f.glyph_width(&font, 'M')).max(1.0);
        let (rect, _) =
            ui.allocate_exact_size(vec2(ui.available_width(), self.height), Sense::hover());
        let pane = ui.interact(
            Rect::from_min_max(rect.min, rect.max - vec2(BAR_ROOM, BAR_ROOM)),
            self.id,
            Sense::click_and_drag(),
        );
        if pane.clicked() || pane.secondary_clicked() || pane.drag_started() {
            pane.request_focus();
        }
        // The report got shorter than where the selection starts, as a buffer that dropped lines.
        if memory
            .selection
            .is_some_and(|s| s.ordered().0.line >= report.count)
        {
            memory.selection = None;
        }
        let viewport = vec2(rect.width(), rect.height());
        let content = vec2(
            (report.widest as f32 * char_width + 2.0 * PAD_X).max(viewport.x),
            report.count as f32 * LINE + 2.0 * PAD_Y + BAR_ROOM,
        );
        let bottom = (content.y - viewport.y).max(0.0);

        // The keys, while the pane has the focus: up, down, a page, the ends, and sideways.
        let mut wanted = None;
        if pane.has_focus() {
            ui.memory_mut(|m| {
                m.set_focus_lock_filter(
                    self.id,
                    EventFilter {
                        vertical_arrows: true,
                        horizontal_arrows: true,
                        ..EventFilter::default()
                    },
                )
            });
            let page = rows.saturating_sub(1).max(1) as f32 * LINE;
            let step = COLUMN_STEP * char_width;
            let from = if follow {
                vec2(memory.offset.x, bottom)
            } else {
                memory.offset
            };
            if let Some(to) = keyed(ui, from, page, step, bottom, content.x - viewport.x) {
                wanted = Some(to);
                follow = to.y >= bottom - 0.5;
                memory.follow = Some(follow);
            }
            if report.count > 0 && ui.input_mut(|i| i.consume_key(Modifiers::COMMAND, Key::A)) {
                memory.selection = Some(Selection {
                    anchor: Spot::default(),
                    cursor: Spot {
                        line: report.count - 1,
                        column: usize::MAX,
                    },
                });
            }
            if memory.selection.is_some()
                && ui.input_mut(|i| i.consume_key(Modifiers::NONE, Key::Escape))
            {
                memory.selection = None;
            }
            let copy = ui.input(|i| i.events.iter().any(|e| matches!(e, Event::Copy)));
            if copy && let Some(selection) = memory.selection.filter(|s| !s.is_empty()) {
                let (from, to) = selection.ordered();
                let copied = selected_text(report.lines, report.offset, from, to);
                ui.ctx().copy_text(copied.text);
                out.copied = Some((copied.lines, copied.selected));
            }
        }

        // The selection, by the pointer: a drag selects, Shift extends, a double click takes the
        // line, a click lets go; a drag past the top or the bottom scrolls.
        if pane.hovered() || pane.dragged() {
            ui.ctx().set_cursor_icon(CursorIcon::Text);
        }
        let to_spot = |p: Pos2| spot_at(p - rect.min + memory.offset, char_width, report.count);
        let shift = ui.input(|i| i.modifiers.shift);
        if report.count > 0 {
            if pane.drag_started()
                && let Some(origin) = ui.input(|i| i.pointer.press_origin())
            {
                let at = to_spot(origin);
                memory.selection = Some(match memory.selection {
                    Some(s) if shift => Selection { cursor: at, ..s },
                    _ => Selection::at(at),
                });
                // Lines that come at the end would move what is selected.
                if follow {
                    follow = false;
                    memory.follow = Some(false);
                }
            }
            if pane.dragged()
                && let Some(p) = ui.input(|i| i.pointer.latest_pos())
                && let Some(selection) = &mut memory.selection
            {
                selection.cursor = to_spot(p);
                let past = if p.y < rect.top() {
                    -LINE
                } else if p.y > rect.bottom() - BAR_ROOM {
                    LINE
                } else {
                    0.0
                };
                if past != 0.0 {
                    let y = (memory.offset.y + past).clamp(0.0, bottom);
                    wanted = Some(vec2(memory.offset.x, y));
                    ui.ctx().request_repaint();
                }
            }
            if pane.double_clicked()
                && let Some(p) = pane.interact_pointer_pos()
            {
                memory.selection = Some(Selection::line(to_spot(p).line));
            } else if pane.clicked()
                && let Some(p) = pane.interact_pointer_pos()
            {
                memory.selection = match memory.selection {
                    Some(s) if shift => Some(Selection {
                        cursor: to_spot(p),
                        ..s
                    }),
                    _ => None,
                };
            }
        }
        if fresh
            && !follow
            && let Some(line) = self.start_at
        {
            wanted = Some(vec2(0.0, line as f32 * LINE));
        }
        if let Some(on) = switched {
            follow = on;
            memory.follow = Some(on);
            if !on {
                wanted = Some(vec2(memory.offset.x, bottom));
            }
            memory.pending = Some((ask_top(follow, shown_top, rows, report.count), follow));
        }

        let mut area = ScrollArea::both()
            .id_salt(memory_id)
            .auto_shrink(false)
            .max_height(viewport.y)
            // A drag selects.
            .scroll_source(ScrollSource {
                drag: egui::containers::scroll_area::DragScroll::Never,
                ..ScrollSource::default()
            });
        if follow {
            area = area.vertical_scroll_offset(bottom);
        } else if let Some(to) = wanted {
            area = area.vertical_scroll_offset(to.y);
        }
        if let Some(to) = wanted {
            area = area.horizontal_scroll_offset(to.x);
        }
        ui.painter()
            .rect_filled(rect, CornerRadius::same(8), c().card);
        let mut inner = ui.new_child(UiBuilder::new().max_rect(rect));
        inner.set_clip_rect(rect.intersect(ui.clip_rect()));
        style_scroll_bar(&mut inner);
        let selection = memory
            .selection
            .filter(|s| !s.is_empty())
            .map(Selection::ordered);
        let selected_fill = ui.visuals().selection.bg_fill;
        let output = area.show_viewport(&mut inner, |ui, view| {
            ui.set_width(content.x);
            ui.set_height(content.y);
            let origin = ui.max_rect().min;
            let first = ((view.min.y - PAD_Y) / LINE).floor().max(0.0) as usize;
            let last = (((view.max.y - PAD_Y) / LINE).ceil().max(0.0) as usize).min(report.count);
            for i in first.min(last)..last {
                let top = origin.y + PAD_Y + i as f32 * LINE;
                let at = pos2(origin.x + PAD_X, top + (LINE - 12.0) / 2.0 - 1.0);
                let loaded = i
                    .checked_sub(report.offset)
                    .and_then(|k| report.lines.get(k));
                if let Some((from, to)) = selection
                    && let Some((start, end)) = selected_columns(
                        i,
                        from,
                        to,
                        loaded.map(|(text, _)| text.chars().count()),
                        (view.width() / char_width) as usize,
                    )
                {
                    let left = at.x + start as f32 * char_width;
                    let band = Rect::from_min_max(
                        pos2(left, top),
                        pos2(left + (end - start) as f32 * char_width, top + LINE),
                    );
                    ui.painter().rect_filled(band, 0.0, selected_fill);
                }
                match loaded {
                    Some((text, tone)) => {
                        let color = match tone {
                            Tone::Plain => c().fg,
                            Tone::Warning => c().amber,
                            Tone::Error => c().red,
                        };
                        ui.painter()
                            .text(at, egui::Align2::LEFT_TOP, *text, font.clone(), color);
                    }
                    None => {
                        let w = skeleton_width(i);
                        paint_skeleton(
                            ui.painter(),
                            Rect::from_min_size(pos2(at.x, top + 5.0), vec2(w, 8.0)),
                            false,
                        );
                    }
                }
            }
        });
        let offset = output.state.clamped_offset();
        keep_the_wheel(
            ui,
            rect,
            content.y > viewport.y || content.x > viewport.x,
            true,
        );
        // A scroll of the user's, by the wheel or a bar: at the end, the pane follows again.
        if switched.is_none() && (offset.y - memory.offset.y).abs() > 0.5 && wanted.is_none() {
            let at_end = offset.y >= bottom - 0.5;
            if at_end != follow {
                follow = at_end;
                memory.follow = Some(follow);
            }
        }
        memory.offset = offset;
        let top = if follow {
            report.count.saturating_sub(rows)
        } else {
            ((offset.y / LINE).floor().max(0.0) as usize).min(report.count)
        };
        if switched.is_none()
            && let Some(ask) = scroll_ask(
                top,
                rows,
                report.count,
                follow,
                report.follow,
                report.offset,
                report.lines.len(),
            )
        {
            memory.pending = Some(ask);
        }
        if let Some(ask) = memory.pending {
            let now = ui.input(|i| i.time);
            if memory.asked == Some(ask) && ask.1 == report.follow {
                memory.pending = None;
            } else if now - memory.asked_at >= ASK_EVERY {
                memory.pending = None;
                memory.asked = Some(ask);
                memory.asked_at = now;
                out.scroll = Some(ask);
            } else {
                ui.ctx()
                    .request_repaint_after(std::time::Duration::from_millis(100));
            }
        }

        ui.painter().rect_stroke(
            rect,
            CornerRadius::same(8),
            Stroke::new(1.0, c().border),
            StrokeKind::Inside,
        );
        theme::focus_ring_at(ui, &pane, rect, 8);
        if report.count == 0 {
            let nothing = tr.t("gui-output-nothing-yet");
            let (title, body) = self.empty.unwrap_or((&nothing, ""));
            let middle = rect.center();
            ui.painter().text(
                middle - vec2(0.0, 10.0),
                egui::Align2::CENTER_CENTER,
                title,
                FontId::new(13.0, theme::semibold()),
                c().fg,
            );
            ui.painter().text(
                middle + vec2(0.0, 10.0),
                egui::Align2::CENTER_CENTER,
                body,
                FontId::proportional(12.0),
                c().muted_fg,
            );
        }
        // A right-click copies the line under the pointer, or every line the view carries.
        if pane.secondary_clicked()
            && let Some(p) = pane.interact_pointer_pos()
        {
            let line = ((p.y - rect.top() - PAD_Y + offset.y) / LINE).floor();
            memory.menu = (line >= 0.0).then_some(line as usize);
        }
        let menu_line = memory.menu;
        let mut menu_copied = None;
        pane.context_menu(|ui| {
            if let Some((from, to)) = selection
                && super::button::menu_item(ui, &tr.t("gui-action-copy")).clicked()
            {
                let copied = selected_text(report.lines, report.offset, from, to);
                ui.ctx().copy_text(copied.text);
                menu_copied = Some((copied.lines, copied.selected));
                ui.close();
            }
            let text = menu_line
                .and_then(|i| i.checked_sub(report.offset))
                .and_then(|k| report.lines.get(k));
            if let Some((text, _)) = text
                && super::button::menu_item(ui, &tr.t("gui-output-copy-line")).clicked()
            {
                ui.ctx().copy_text((*text).to_owned());
                ui.close();
            }
            if super::button::menu_item(ui, &tr.t("gui-output-copy-loaded")).clicked() {
                let all: Vec<&str> = report.lines.iter().map(|(t, _)| *t).collect();
                ui.ctx().copy_text(all.join("\n"));
                ui.close();
            }
        });
        if menu_copied.is_some() {
            out.copied = menu_copied;
        }
        ui.ctx().data_mut(|d| d.insert_temp(memory_id, memory));
        out
    }
}

/// The spot at `at`, a point in the report's content from its top left: the line under it, of
/// `count`, and the column nearest, in characters `char_width` wide.
pub fn spot_at(at: egui::Vec2, char_width: f32, count: usize) -> Spot {
    let line = ((at.y - PAD_Y) / LINE).floor().max(0.0) as usize;
    let column = ((at.x - PAD_X) / char_width).round().max(0.0) as usize;
    Spot {
        line: line.min(count.saturating_sub(1)),
        column,
    }
}

/// The columns of line `line` that the selection from `from` to `to` covers, if any: its
/// characters, `len` where it is loaded, else `room` of them, and a character more for the line's
/// end where the selection goes on below.
fn selected_columns(
    line: usize,
    from: Spot,
    to: Spot,
    len: Option<usize>,
    room: usize,
) -> Option<(usize, usize)> {
    if line < from.line || line > to.line {
        return None;
    }
    let len = len.unwrap_or(room);
    let start = if line == from.line {
        from.column.min(len)
    } else {
        0
    };
    let end = if line == to.line {
        to.column.min(len)
    } else {
        len + 1
    };
    (end > start).then_some((start, end))
}

/// What a copy of a selection takes.
#[derive(Debug, PartialEq, Eq)]
pub struct Copied {
    pub text: String,
    /// The lines copied: those the view carries.
    pub lines: usize,
    /// The lines selected.
    pub selected: usize,
}

/// The text from `from` to `to` of the lines the view carries, `lines` from line `offset`, a line
/// to a line of the text; the lines the view doesn't carry are left out.
pub fn selected_text(lines: &[(&str, Tone)], offset: usize, from: Spot, to: Spot) -> Copied {
    let mut text = Vec::new();
    for i in from.line..=to.line {
        let Some((line, _)) = i.checked_sub(offset).and_then(|k| lines.get(k)) else {
            continue;
        };
        let len = line.chars().count();
        let start = if i == from.line {
            from.column.min(len)
        } else {
            0
        };
        let end = if i == to.line {
            to.column.min(len)
        } else {
            len
        };
        text.push(
            line.chars()
                .skip(start)
                .take(end.saturating_sub(start))
                .collect::<String>(),
        );
    }
    Copied {
        lines: text.len(),
        text: text.join("\n"),
        selected: to.line - from.line + 1,
    }
}

/// `lines 3–40 of 212`, or that nothing came yet.
pub fn shown(tr: &Tr, top: usize, rows: usize, count: usize) -> String {
    if count == 0 {
        tr.t("gui-output-shown-none")
    } else {
        let first = top.min(count - 1) + 1;
        tr.t_args(
            "gui-output-shown",
            &[
                Arg::number("first", first as i64),
                Arg::number("last", (top + rows).min(count) as i64),
                Arg::number("count", count as i64),
            ],
        )
    }
}

/// The top line to ask for: the end's while following.
fn ask_top(follow: bool, top: usize, rows: usize, count: usize) -> usize {
    if follow {
        count.saturating_sub(rows)
    } else {
        top
    }
}

/// What a scroll asks the session for: a change of following, or, while not following, the lines
/// from `top` once those in view (`rows` of `count`) reach past the window of `len` lines from
/// `offset`. None while the view already says it.
pub fn scroll_ask(
    top: usize,
    rows: usize,
    count: usize,
    follow: bool,
    view_follow: bool,
    offset: usize,
    len: usize,
) -> Option<(usize, bool)> {
    if follow != view_follow {
        return Some((ask_top(follow, top, rows, count), follow));
    }
    if follow || count == 0 {
        return None;
    }
    let end = (top + rows).min(count);
    let inside = top >= offset && end <= offset + len;
    (!inside).then_some((top, false))
}

/// Where this frame's keys move the scroll from `from`, if anywhere.
fn keyed(
    ui: &Ui,
    from: egui::Vec2,
    page: f32,
    step: f32,
    bottom: f32,
    right: f32,
) -> Option<egui::Vec2> {
    let keys: Vec<Key> = ui.input(|i| {
        i.events
            .iter()
            .filter_map(|e| match e {
                Event::Key {
                    key,
                    pressed: true,
                    modifiers,
                    ..
                } if modifiers.is_none() => Some(*key),
                _ => None,
            })
            .collect()
    });
    let mut to = from;
    let mut moved = false;
    for key in keys {
        let (y, x) = match key {
            Key::ArrowUp => (to.y - LINE, to.x),
            Key::ArrowDown => (to.y + LINE, to.x),
            Key::PageUp => (to.y - page, to.x),
            Key::PageDown => (to.y + page, to.x),
            Key::Home => (0.0, to.x),
            Key::End => (bottom, to.x),
            Key::ArrowLeft => (to.y, to.x - step),
            Key::ArrowRight => (to.y, to.x + step),
            _ => continue,
        };
        ui.input_mut(|i| i.consume_key(Modifiers::NONE, key));
        to = vec2(x.clamp(0.0, right.max(0.0)), y.clamp(0.0, bottom));
        moved = true;
    }
    (moved && to != from).then_some(to)
}

/// A placeholder bar's width, about a line's, the same for a line each time.
fn skeleton_width(line: usize) -> f32 {
    120.0 + ((line * 37) % 260) as f32
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn shown_says_the_lines_in_view() {
        let tr = &crate::words::english();
        assert_eq!(shown(tr, 0, 10, 0), "nothing yet");
        assert_eq!(shown(tr, 0, 10, 4), "lines 1–4 of 4");
        assert_eq!(shown(tr, 30, 10, 212), "lines 31–40 of 212");
        assert_eq!(shown(tr, 205, 10, 212), "lines 206–212 of 212");
    }

    #[test]
    fn a_change_of_following_is_always_asked() {
        // Scrolled up from the end: the top shown, not following.
        assert_eq!(
            scroll_ask(40, 10, 212, false, true, 12, 200),
            Some((40, false))
        );
        // Back to the end: the end's top, following.
        assert_eq!(
            scroll_ask(0, 10, 212, true, false, 0, 200),
            Some((202, true))
        );
    }

    #[test]
    fn following_asks_nothing_more() {
        assert_eq!(scroll_ask(202, 10, 212, true, true, 12, 200), None);
        assert_eq!(scroll_ask(0, 10, 0, false, false, 0, 0), None);
    }

    #[test]
    fn a_scroll_inside_the_window_asks_nothing() {
        assert_eq!(scroll_ask(40, 10, 1000, false, false, 0, 201), None);
        assert_eq!(scroll_ask(191, 10, 1000, false, false, 0, 201), None);
    }

    #[test]
    fn a_scroll_past_the_window_asks_for_the_lines_from_its_top() {
        assert_eq!(
            scroll_ask(192, 10, 1000, false, false, 0, 201),
            Some((192, false))
        );
        assert_eq!(
            scroll_ask(5, 10, 1000, false, false, 100, 201),
            Some((5, false))
        );
        // The last lines, where fewer than a page remain.
        assert_eq!(scroll_ask(995, 10, 1000, false, false, 795, 205), None);
    }

    const LINES: [(&str, Tone); 3] = [
        ("INFO opened /data/demo", Tone::Plain),
        ("WARNING a slow segment", Tone::Warning),
        ("FINE read 12 terms", Tone::Plain),
    ];

    fn spot(line: usize, column: usize) -> Spot {
        Spot { line, column }
    }

    #[test]
    fn a_selection_copies_from_its_start_to_its_end_a_line_to_a_line() {
        // From "opened" on line 100 to "a slow" on line 101.
        let copied = selected_text(&LINES, 100, spot(100, 5), spot(101, 14));
        assert_eq!(copied.text, "opened /data/demo\nWARNING a slow");
        assert_eq!((copied.lines, copied.selected), (2, 2));
        // Within a line; a column past its end is its end.
        assert_eq!(
            selected_text(&LINES, 100, spot(102, 5), spot(102, 999)).text,
            "read 12 terms"
        );
    }

    #[test]
    fn a_selection_past_the_lines_loaded_copies_those_it_has() {
        let copied = selected_text(&LINES, 100, spot(98, 0), spot(101, usize::MAX));
        assert_eq!(
            copied.text,
            "INFO opened /data/demo\nWARNING a slow segment"
        );
        assert_eq!((copied.lines, copied.selected), (2, 4));
    }

    #[test]
    fn a_point_is_the_line_under_it_and_the_nearest_column() {
        let at = |x: f32, y: f32| spot_at(vec2(x, y), 7.0, 50);
        assert_eq!(at(PAD_X, PAD_Y), spot(0, 0));
        assert_eq!(at(PAD_X + 7.0 * 3.4, PAD_Y + LINE * 2.5), spot(2, 3));
        assert_eq!(at(PAD_X + 7.0 * 3.6, PAD_Y + LINE * 2.5), spot(2, 4));
        // Left of the text, and below the last line.
        assert_eq!(at(0.0, PAD_Y + LINE * 80.0), spot(49, 0));
    }

    #[test]
    fn the_selection_covers_its_lines_and_their_ends_between() {
        let (from, to) = (spot(3, 4), spot(5, 2));
        assert_eq!(selected_columns(2, from, to, Some(10), 80), None);
        assert_eq!(selected_columns(3, from, to, Some(10), 80), Some((4, 11)));
        assert_eq!(selected_columns(4, from, to, None, 80), Some((0, 81)));
        assert_eq!(selected_columns(5, from, to, Some(10), 80), Some((0, 2)));
        assert_eq!(
            selected_columns(3, spot(3, 4), spot(3, 4), Some(10), 80),
            None
        );
    }

    #[test]
    fn placeholders_keep_their_width() {
        assert_eq!(skeleton_width(3), skeleton_width(3));
        assert!((120.0..380.0).contains(&skeleton_width(1000)));
    }
}

/// The pane driven as a user would, through egui's input, without a window.
#[cfg(test)]
mod interaction {
    use egui::{Event, Modifiers, OutputCommand, PointerButton, RawInput, vec2};

    use super::*;
    use crate::theme::{self, Theme};

    const LINES: [(&str, Tone); 3] = [
        ("first line", Tone::Plain),
        ("second line", Tone::Plain),
        ("third line", Tone::Plain),
    ];

    struct Harness {
        ctx: egui::Context,
        time: f64,
        /// How far a frame moves the clock: within egui's double click, or past the throttle.
        step: f64,
        rect: Rect,
    }

    impl Harness {
        fn new() -> Self {
            let ctx = egui::Context::default();
            theme::apply(&ctx, Theme::ZincDark, true);
            Self {
                ctx,
                time: 0.0,
                step: 0.2,
                rect: Rect::NOTHING,
            }
        }

        /// A frame with `events`; answers the pane's response and what was copied.
        fn frame(&mut self, events: Vec<Event>) -> (OutputResponse, Option<String>) {
            self.time += self.step;
            let input = RawInput {
                screen_rect: Some(Rect::from_min_size(Pos2::ZERO, vec2(600.0, 400.0))),
                time: Some(self.time),
                events,
                ..RawInput::default()
            };
            let report = Lines {
                list: 1,
                count: 3,
                widest: 11,
                follow: false,
                offset: 0,
                lines: &LINES,
            };
            let mut out = OutputResponse::default();
            let mut rect = Rect::NOTHING;
            let mut output = self.ctx.run_ui(input, |ui| {
                let top = ui.cursor().min;
                out = Output::new("o", "Lines").height(200.0).show(ui, &report);
                rect = Rect::from_min_max(top, ui.cursor().min);
            });
            output.textures_delta.clear();
            self.rect = rect;
            let copied = output
                .platform_output
                .commands
                .iter()
                .find_map(|c| match c {
                    OutputCommand::CopyText(text) => Some(text.clone()),
                    _ => None,
                });
            (out, copied)
        }

        /// The point at `column` of `line`, in the pane below its header.
        fn at(&self, line: usize, column: usize) -> Pos2 {
            let char_width = self
                .ctx
                .fonts_mut(|f| f.glyph_width(&FontId::monospace(12.0), 'M'));
            let pane_top = self.rect.bottom() - 200.0;
            pos2(
                self.rect.left() + PAD_X + column as f32 * char_width + 1.0,
                pane_top + PAD_Y + (line as f32 + 0.5) * LINE,
            )
        }
    }

    fn button(at: Pos2, pressed: bool) -> Event {
        Event::PointerButton {
            pos: at,
            button: PointerButton::Primary,
            pressed,
            modifiers: Modifiers::NONE,
        }
    }

    #[test]
    fn a_drag_selects_across_lines_and_ctrl_c_copies_it() {
        let mut h = Harness::new();
        h.frame(vec![]);
        let (from, to) = (h.at(0, 6), h.at(1, 6));
        h.frame(vec![Event::PointerMoved(from), button(from, true)]);
        // Past the drag's threshold, in steps, to the end.
        let mid = from + vec2(0.0, 10.0);
        h.frame(vec![Event::PointerMoved(mid)]);
        h.frame(vec![Event::PointerMoved(to)]);
        h.frame(vec![button(to, false)]);
        let (out, copied) = h.frame(vec![Event::Copy]);
        assert_eq!(copied.as_deref(), Some("line\nsecond"));
        assert_eq!(out.copied, Some((2, 2)));
    }

    #[test]
    fn a_double_click_takes_the_line_and_esc_lets_go() {
        let mut h = Harness::new();
        h.step = 0.05;
        h.frame(vec![]);
        let at = h.at(2, 2);
        for _ in 0..2 {
            h.frame(vec![Event::PointerMoved(at), button(at, true)]);
            h.frame(vec![button(at, false)]);
        }
        let (_, copied) = h.frame(vec![Event::Copy]);
        assert_eq!(copied.as_deref(), Some("third line"));
        h.frame(vec![Event::Key {
            key: Key::Escape,
            physical_key: Some(Key::Escape),
            pressed: true,
            repeat: false,
            modifiers: Modifiers::NONE,
        }]);
        let (out, copied) = h.frame(vec![Event::Copy]);
        assert_eq!((out.copied, copied), (None, None));
    }
}
