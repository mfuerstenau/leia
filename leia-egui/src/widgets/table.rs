//! A table over a window of a long list (leia's ADR 0141): the view carries the rows around the
//! selection, with their `offset`, the list's `size` and its `list` id, and the table draws the
//! whole list's height, the rows outside the window as placeholders. The table asks its session to
//! move the window by selecting: with the keys, a click, or by scrolling the selection out of view,
//! when the selection follows the view to its middle row. A short list, whole, is drawn the same
//! way, without scrolling and, if it has nothing to select, without a focus stop.

use std::ops::Range;

use egui::{
    Align, Color32, CornerRadius, Event, EventFilter, Id, Key, Layout, Modifiers, Rect, ScrollArea,
    Sense, Stroke, StrokeKind, Ui, UiBuilder, pos2, vec2,
};

use crate::icons;
use crate::theme::{self, c};

/// The header's height, as the frames have it (12 px text, 10 px of padding).
pub const HEADER: f32 = 36.0;
/// A one-line row's height, its rule included.
pub const ROW: f32 = 31.0;
/// The padding at the rows' left and right.
const PAD: f32 = 12.0;
/// The room of a sorted column's arrow after its title.
const SORT_ARROW: f32 = 16.0;
/// How often scrolling may move the selection, at most.
const FOLLOW_EVERY: f64 = 0.1;

#[derive(Clone, Copy, Debug, PartialEq)]
pub enum Width {
    Fixed(f32),
    /// A share of what the fixed columns leave.
    Fill(f32),
}

#[derive(Clone, Copy, Debug, PartialEq, Eq)]
pub enum Side {
    Left,
    /// Numbers.
    Right,
}

#[derive(Clone, Copy, Debug)]
pub struct Column<'a> {
    pub title: &'a str,
    pub width: Width,
    pub side: Side,
    /// A click on its header asks for the list sorted by it.
    pub sortable: bool,
}

impl<'a> Column<'a> {
    pub const fn left(title: &'a str, width: Width) -> Self {
        Self {
            title,
            width,
            side: Side::Left,
            sortable: false,
        }
    }

    pub const fn right(title: &'a str, width: Width) -> Self {
        Self {
            title,
            width,
            side: Side::Right,
            sortable: false,
        }
    }

    pub const fn sortable(mut self) -> Self {
        self.sortable = true;
        self
    }
}

/// A list's window, as a view carries it: the rows from `offset`, of `size` rows in all.
pub struct Window<'a, R> {
    /// Changes when the list is replaced by another; the scroll is kept per list.
    pub list: i64,
    pub offset: usize,
    pub rows: &'a [R],
    /// The rows loaded or visible, which the scroll covers.
    pub size: usize,
    pub selected: Option<usize>,
    /// More rows follow once the selection nears the end: a last row says they are loading.
    pub more: bool,
}

impl<'a, R> Window<'a, R> {
    /// A list that comes whole, with nothing selected.
    pub fn whole(rows: &'a [R]) -> Self {
        Self {
            list: 0,
            offset: 0,
            rows,
            size: rows.len(),
            selected: None,
            more: false,
        }
    }
}

/// How a row is drawn.
#[derive(Clone, Copy, Debug, PartialEq, Eq)]
pub enum RowState {
    Normal,
    /// The selection, while its table has the focus.
    Selected,
    /// The selection, while its table hasn't.
    Unfocused,
}

#[derive(Clone, Copy, Debug, PartialEq)]
pub enum Height {
    /// Every row, without a scroll: for short lists.
    Auto,
    /// The table's height, the header included.
    Fixed(f32),
}

/// What the table asks of its session.
#[derive(Default, Debug)]
pub struct TableResponse {
    /// Select this row: the session answers the window around it.
    pub select: Option<usize>,
    /// Enter or a double click: what the view says the selection leads to.
    pub activate: Option<usize>,
    /// A sortable column's header was clicked: sort by it, or turn its sort around.
    pub sort: Option<usize>,
}

pub struct Table<'c> {
    id: Id,
    columns: &'c [Column<'c>],
    row_height: f32,
    height: Height,
    selectable: bool,
    hover: bool,
    /// The column the list is sorted by, and whether descending: its header shows the arrow.
    sorted: Option<(usize, bool)>,
}

/// What the table remembers of a list between frames.
#[derive(Clone, Default)]
struct Memory {
    /// The view's selection in the last frame; a change means an answer came.
    seen: Option<Option<usize>>,
    /// The selection asked for, shown until the view answers.
    asked: Option<usize>,
    /// The scroll's offset after the last frame.
    offset: f32,
    /// The user scrolled the selection out of view, and it hasn't followed yet.
    scrolled: bool,
    followed_at: f64,
}

impl<'c> Table<'c> {
    pub fn new(id_salt: impl std::hash::Hash + std::fmt::Debug, columns: &'c [Column<'c>]) -> Self {
        Self {
            id: Id::unique(("leia-table", id_salt)),
            columns,
            row_height: ROW,
            height: Height::Auto,
            selectable: true,
            hover: false,
            sorted: None,
        }
    }

    pub fn row_height(mut self, height: f32) -> Self {
        self.row_height = height;
        self
    }

    pub fn height(mut self, height: Height) -> Self {
        self.height = height;
        self
    }

    /// Without a selection and its keys, and so without a focus stop; the rows light under the
    /// pointer instead, for their own controls.
    pub fn static_rows(mut self) -> Self {
        self.selectable = false;
        self.hover = true;
        self
    }

    /// The column the list is sorted by, and whether descending (leia's ADR 0130).
    pub fn sorted(mut self, sorted: Option<(usize, bool)>) -> Self {
        self.sorted = sorted;
        self
    }

    /// The id of the table's focus stop.
    pub fn id(&self) -> Id {
        self.id
    }

    /// Draws the table; `cell` draws a loaded row's cell into a `Ui` of the cell's size.
    pub fn show<R>(
        self,
        ui: &mut Ui,
        window: &Window<'_, R>,
        mut cell: impl FnMut(&mut Ui, &R, usize, RowState),
    ) -> TableResponse {
        let total = window.size + usize::from(window.more);
        let width = ui.available_width();
        let height = match self.height {
            Height::Auto => HEADER + 1.0 + total as f32 * self.row_height,
            Height::Fixed(h) => h,
        };
        let (rect, _) = ui.allocate_exact_size(vec2(width, height), Sense::hover());
        let sense = if self.selectable {
            Sense::click()
        } else {
            Sense::hover()
        };
        let table = ui.interact(rect, self.id, sense);
        let focused = self.selectable && table.has_focus();
        if self.selectable && table.clicked() {
            table.request_focus();
        }

        let memory_id = self.id.with(window.list);
        let mut memory: Memory = ui.ctx().data(|d| d.get_temp(memory_id)).unwrap_or_default();
        let mut out = TableResponse::default();

        // An answer came: what was asked is now the view's.
        let fresh = memory.seen.is_none();
        let mut keep = None;
        if memory.seen != Some(window.selected) {
            memory.seen = Some(window.selected);
            memory.asked = None;
            keep = window.selected;
        }
        let mut shown = memory.asked.or(window.selected);

        let body = Rect::from_min_max(pos2(rect.left(), rect.top() + HEADER + 1.0), rect.max);
        let viewport = body.height();
        let page = ((viewport / self.row_height).floor() as usize)
            .saturating_sub(1)
            .max(1);

        if focused {
            ui.memory_mut(|m| {
                m.set_focus_lock_filter(
                    self.id,
                    EventFilter {
                        vertical_arrows: true,
                        ..EventFilter::default()
                    },
                )
            });
            if let Some(target) = keyed(ui, shown, window.size, page) {
                memory.asked = Some(target);
                memory.scrolled = false;
                shown = Some(target);
                keep = Some(target);
                out.select = Some(target);
            }
            if let Some(selected) = shown
                && ui.input_mut(|i| i.consume_key(Modifiers::NONE, Key::Enter))
            {
                out.activate = Some(selected);
            }
        }

        let forced = keep
            .filter(|_| self.height != Height::Auto)
            .and_then(|row| {
                if fresh {
                    Some(centred(row, viewport, self.row_height, total))
                } else {
                    scroll_to_keep(memory.offset, viewport, row, self.row_height)
                }
            });
        let widths = widths(self.columns, width - 2.0 * PAD);
        // A child that leaves the parent's cursor alone: the rect is allocated already.
        let mut inner = ui.new_child(UiBuilder::new().max_rect(rect));
        {
            let ui = &mut inner;
            ui.set_clip_rect(rect.intersect(ui.clip_rect()));
            out.sort = self.header(ui, rect, &widths);
            ui.painter().hline(
                rect.x_range(),
                rect.top() + HEADER + 0.5,
                Stroke::new(1.0, c().border),
            );
            let mut draw = |ui: &mut Ui, range: Range<usize>, origin: f32| {
                for i in range {
                    let top = origin + i as f32 * self.row_height;
                    let row =
                        Rect::from_min_size(pos2(rect.left(), top), vec2(width, self.row_height));
                    let state = match shown {
                        Some(s) if s == i && focused => RowState::Selected,
                        Some(s) if s == i && self.selectable => RowState::Unfocused,
                        _ => RowState::Normal,
                    };
                    let response = ui.interact(row, self.id.with(("row", i)), Sense::CLICK);
                    if self.selectable && response.clicked() {
                        table.request_focus();
                        memory.asked = Some(i);
                        memory.scrolled = false;
                        shown = Some(i);
                        out.select = Some(i);
                    }
                    if self.selectable && response.double_clicked() {
                        out.activate = Some(i);
                    }
                    let hovered = self.hover && response.hovered();
                    self.paint_row(ui, row, i, state, hovered);
                    if i >= window.size {
                        loading_row(ui, row);
                    } else if let Some(r) = in_slice(i, window.offset, window.rows.len())
                        .then(|| &window.rows[i - window.offset])
                    {
                        let mut x = row.left() + PAD;
                        for (column, w) in widths.iter().enumerate() {
                            let at =
                                Rect::from_min_size(pos2(x, row.top()), vec2(*w, row.height()));
                            let layout = match self.columns[column].side {
                                Side::Left => Layout::left_to_right(Align::Center),
                                Side::Right => Layout::right_to_left(Align::Center),
                            };
                            let mut cell_ui =
                                ui.new_child(UiBuilder::new().max_rect(at).layout(layout));
                            cell_ui.spacing_mut().item_spacing.x = 8.0;
                            cell(&mut cell_ui, r, column, state);
                            x += w;
                        }
                    } else {
                        self.placeholder(ui, row, i, &widths, state);
                    }
                }
            };

            if self.height == Height::Auto {
                draw(ui, 0..total, body.top());
            } else {
                let mut area = ScrollArea::vertical()
                    .id_salt(memory_id)
                    .auto_shrink(false)
                    .max_height(viewport);
                if let Some(offset) = forced {
                    area = area.vertical_scroll_offset(offset);
                }
                let mut body_ui = ui.new_child(UiBuilder::new().max_rect(body));
                style_scroll_bar(&mut body_ui);
                let row_height = self.row_height;
                let output = area.show_viewport(&mut body_ui, |ui, view| {
                    ui.set_height(total as f32 * row_height);
                    let first = (view.min.y / row_height).floor().max(0.0) as usize;
                    let last = ((view.max.y / row_height).ceil() as usize).min(total);
                    draw(ui, first..last, ui.max_rect().top());
                });
                let offset = output.state.clamped_offset().y;
                if forced.is_none() && (offset - memory.offset).abs() > 0.5 {
                    memory.scrolled = true;
                }
                memory.offset = offset;
                if self.selectable && memory.scrolled {
                    let seen = visible(offset, viewport, row_height, window.size);
                    let now = ui.input(|i| i.time);
                    match shown.and_then(|s| follow(&seen, s)).or_else(|| {
                        // Nothing selected yet: the view's middle row is.
                        shown.is_none().then(|| follow(&seen, usize::MAX)).flatten()
                    }) {
                        Some(target) if now - memory.followed_at >= FOLLOW_EVERY => {
                            memory.asked = Some(target);
                            memory.scrolled = false;
                            memory.followed_at = now;
                            out.select = Some(target);
                        }
                        Some(_) => ui
                            .ctx()
                            .request_repaint_after(std::time::Duration::from_millis(100)),
                        None => memory.scrolled = false,
                    }
                }
            }
        }
        ui.painter().rect_stroke(
            rect,
            CornerRadius::same(8),
            Stroke::new(1.0, c().border),
            StrokeKind::Inside,
        );
        if self.selectable {
            theme::focus_ring_at(ui, &table, rect, 8);
        }
        ui.ctx().data_mut(|d| d.insert_temp(memory_id, memory));
        out
    }

    /// The titles; a sortable one is a button, and the sorted one has its arrow after it.
    fn header(&self, ui: &Ui, rect: Rect, widths: &[f32]) -> Option<usize> {
        let mut x = rect.left() + PAD;
        let y = rect.top() + HEADER / 2.0;
        let font = egui::FontId::new(12.0, theme::semibold());
        let mut clicked = None;
        for (index, (column, w)) in self.columns.iter().zip(widths).enumerate() {
            let arrow =
                self.sorted
                    .filter(|(sorted, _)| *sorted == index)
                    .map(|(_, descending)| {
                        if descending {
                            icons::ARROW_DOWN
                        } else {
                            icons::ARROW_UP
                        }
                    });
            let hovered = column.sortable && {
                let area = Rect::from_min_size(pos2(x, rect.top()), vec2(*w, HEADER));
                let response = ui.interact(area, self.id.with(("head", index)), Sense::click());
                if response.clicked() {
                    clicked = Some(index);
                }
                response.hovered()
            };
            if hovered {
                ui.ctx().set_cursor_icon(egui::CursorIcon::PointingHand);
            }
            let color = if arrow.is_some() || hovered {
                c().fg
            } else {
                c().muted_fg
            };
            let title = ui
                .painter()
                .layout_no_wrap(column.title.to_owned(), font.clone(), color);
            let room = title.size().x + arrow.map_or(0.0, |_| SORT_ARROW);
            let left = match column.side {
                Side::Left => x,
                Side::Right => x + w - room,
            };
            ui.painter()
                .galley(pos2(left, y - title.size().y / 2.0), title, color);
            if let Some(glyph) = arrow {
                theme::paint_icon(
                    ui.painter(),
                    pos2(left + room - SORT_ARROW / 2.0 + 2.0, y),
                    glyph,
                    12.0,
                    c().fg,
                );
            }
            x += w;
        }
        clicked
    }

    fn paint_row(&self, ui: &Ui, row: Rect, index: usize, state: RowState, hovered: bool) {
        let painter = ui.painter();
        let fill = match state {
            RowState::Selected => c().accent,
            RowState::Unfocused => c().muted,
            RowState::Normal if hovered => c().muted,
            RowState::Normal => Color32::TRANSPARENT,
        };
        painter.rect_filled(row, 0.0, fill);
        if state == RowState::Selected {
            let edge = Rect::from_min_size(row.min, vec2(2.0, row.height()));
            painter.rect_filled(edge, 0.0, c().primary);
        }
        if index > 0 {
            painter.hline(row.x_range(), row.top() + 0.5, Stroke::new(1.0, c().border));
        }
    }

    fn placeholder(&self, ui: &Ui, row: Rect, index: usize, widths: &[f32], state: RowState) {
        let mut x = row.left() + PAD;
        for (column, w) in widths.iter().enumerate() {
            let side = self.columns[column].side;
            // A column without a title is a spacer.
            if self.columns[column].title.is_empty() {
                x += w;
                continue;
            }
            let bar = skeleton_width(index, column, *w, side);
            let left = match side {
                Side::Left => x,
                Side::Right => x + w - bar,
            };
            let at = Rect::from_min_size(pos2(left, row.center().y - 4.0), vec2(bar, 8.0));
            super::states::paint_skeleton(ui.painter(), at, state != RowState::Normal);
            x += w;
        }
    }
}

/// The last row of a list with more to come.
fn loading_row(ui: &mut Ui, row: Rect) {
    let at = Rect::from_min_size(
        pos2(row.left() + PAD, row.top()),
        vec2(row.width() - 2.0 * PAD, row.height()),
    );
    let mut ui = ui.new_child(
        UiBuilder::new()
            .max_rect(at)
            .layout(Layout::left_to_right(Align::Center)),
    );
    ui.spacing_mut().item_spacing.x = 8.0;
    theme::spinner(&mut ui, 13.0);
    theme::label(&mut ui, "Loading more…", 12.0, c().muted_fg, false);
}

/// The scroll bar of the frames: a 6 px thumb in the input colour, over the rows' padding.
fn style_scroll_bar(ui: &mut Ui) {
    let style = ui.style_mut();
    let scroll = &mut style.spacing.scroll;
    scroll.floating = true;
    scroll.bar_width = 6.0;
    scroll.floating_width = 6.0;
    scroll.floating_allocated_width = 0.0;
    scroll.bar_inner_margin = 4.0;
    scroll.bar_outer_margin = 4.0;
    scroll.handle_min_length = 24.0;
    scroll.foreground_color = false;
    scroll.dormant_background_opacity = 0.0;
    scroll.active_background_opacity = 0.0;
    scroll.interact_background_opacity = 0.0;
    scroll.dormant_handle_opacity = 1.0;
    scroll.active_handle_opacity = 1.0;
    scroll.interact_handle_opacity = 1.0;
    let widgets = &mut style.visuals.widgets;
    widgets.inactive.bg_fill = c().input;
    widgets.hovered.bg_fill = c().muted_fg;
    widgets.active.bg_fill = c().muted_fg;
    for w in [
        &mut widgets.inactive,
        &mut widgets.hovered,
        &mut widgets.active,
    ] {
        w.corner_radius = CornerRadius::same(3);
    }
}

/// The columns' widths in `room`: the fixed ones, and the rest shared by the filling ones.
pub fn widths(columns: &[Column<'_>], room: f32) -> Vec<f32> {
    let fixed: f32 = columns
        .iter()
        .map(|c| match c.width {
            Width::Fixed(w) => w,
            Width::Fill(_) => 0.0,
        })
        .sum();
    let shares: f32 = columns
        .iter()
        .map(|c| match c.width {
            Width::Fill(s) => s,
            Width::Fixed(_) => 0.0,
        })
        .sum();
    let left = (room - fixed).max(0.0);
    columns
        .iter()
        .map(|c| match c.width {
            Width::Fixed(w) => w,
            Width::Fill(s) if shares > 0.0 => left * s / shares,
            Width::Fill(_) => 0.0,
        })
        .collect()
}

/// The selection the keys of this frame lead to, if any.
fn keyed(ui: &Ui, selected: Option<usize>, size: usize, page: usize) -> Option<usize> {
    let moves: Vec<Move> = ui.input(|i| {
        i.events
            .iter()
            .filter_map(|e| match e {
                Event::Key {
                    key,
                    pressed: true,
                    modifiers,
                    ..
                } if modifiers.is_none() => Move::of(*key),
                _ => None,
            })
            .collect()
    });
    if moves.is_empty() {
        return None;
    }
    ui.input_mut(|i| {
        for key in [
            Key::ArrowUp,
            Key::ArrowDown,
            Key::PageUp,
            Key::PageDown,
            Key::Home,
            Key::End,
        ] {
            while i.consume_key(Modifiers::NONE, key) {}
        }
    });
    let start = selected;
    let end = moves
        .into_iter()
        .fold(start, |at, m| key_target(m, at, size, page));
    end.filter(|e| Some(*e) != start)
}

#[derive(Clone, Copy, Debug, PartialEq, Eq)]
pub enum Move {
    Up,
    Down,
    PageUp,
    PageDown,
    Home,
    End,
}

impl Move {
    fn of(key: Key) -> Option<Move> {
        Some(match key {
            Key::ArrowUp => Move::Up,
            Key::ArrowDown => Move::Down,
            Key::PageUp => Move::PageUp,
            Key::PageDown => Move::PageDown,
            Key::Home => Move::Home,
            Key::End => Move::End,
            _ => return None,
        })
    }
}

/// Where a key moves the selection in a list of `size` rows; nothing selected starts at the top.
pub fn key_target(m: Move, selected: Option<usize>, size: usize, page: usize) -> Option<usize> {
    if size == 0 {
        return None;
    }
    let last = size - 1;
    let Some(at) = selected else {
        return Some(if m == Move::End { last } else { 0 });
    };
    Some(match m {
        Move::Up => at.saturating_sub(1),
        Move::Down => (at + 1).min(last),
        Move::PageUp => at.saturating_sub(page),
        Move::PageDown => (at + page).min(last),
        Move::Home => 0,
        Move::End => last,
    })
}

/// The rows wholly in view, of `size`.
pub fn visible(offset: f32, viewport: f32, row: f32, size: usize) -> Range<usize> {
    let first = (offset / row).ceil().max(0.0) as usize;
    let last = (((offset + viewport) / row).floor().max(0.0) as usize).min(size);
    first..last.max(first)
}

/// Where the selection follows the view: its middle row, unless the selection is in view.
pub fn follow(visible: &Range<usize>, selected: usize) -> Option<usize> {
    (!visible.is_empty() && !visible.contains(&selected))
        .then(|| visible.start + (visible.end - visible.start) / 2)
}

/// The offset that just brings `row` into view, if it isn't.
pub fn scroll_to_keep(offset: f32, viewport: f32, row: usize, height: f32) -> Option<f32> {
    let top = row as f32 * height;
    if top < offset {
        Some(top)
    } else if top + height > offset + viewport {
        Some((top + height - viewport).max(0.0))
    } else {
        None
    }
}

/// The offset that puts `row` in the middle of the view, as when a list is first shown.
fn centred(row: usize, viewport: f32, height: f32, total: usize) -> f32 {
    let max = (total as f32 * height - viewport).max(0.0);
    (row as f32 * height + height / 2.0 - viewport / 2.0).clamp(0.0, max)
}

/// Whether a row is in the window that came.
pub fn in_slice(index: usize, offset: usize, len: usize) -> bool {
    index >= offset && index < offset + len
}

/// A placeholder bar's width: about a value's, a number's shorter, the same for a row each time.
pub fn skeleton_width(index: usize, column: usize, room: f32, side: Side) -> f32 {
    let mut h = (index as u64)
        .wrapping_mul(0x9e37_79b9_7f4a_7c15)
        .wrapping_add((column as u64).wrapping_mul(0xbf58_476d_1ce4_e5b9));
    h ^= h >> 31;
    let t = (h % 1000) as f32 / 1000.0;
    let width = match side {
        Side::Left => (room * (0.3 + t * 0.45)).clamp(24.0, 120.0),
        Side::Right => 24.0 + t * 12.0,
    };
    width.min(room)
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn keys_move_within_the_list() {
        assert_eq!(key_target(Move::Down, Some(4), 10, 5), Some(5));
        assert_eq!(key_target(Move::Down, Some(9), 10, 5), Some(9));
        assert_eq!(key_target(Move::Up, Some(0), 10, 5), Some(0));
        assert_eq!(key_target(Move::PageDown, Some(7), 10, 5), Some(9));
        assert_eq!(key_target(Move::PageUp, Some(3), 10, 5), Some(0));
        assert_eq!(key_target(Move::Home, Some(3), 10, 5), Some(0));
        assert_eq!(key_target(Move::End, Some(3), 10, 5), Some(9));
    }

    #[test]
    fn keys_start_a_selection_and_need_rows() {
        assert_eq!(key_target(Move::Down, None, 10, 5), Some(0));
        assert_eq!(key_target(Move::End, None, 10, 5), Some(9));
        assert_eq!(key_target(Move::Down, None, 0, 5), None);
    }

    #[test]
    fn only_whole_rows_are_visible() {
        assert_eq!(visible(0.0, 100.0, 31.0, 1000), 0..3);
        assert_eq!(visible(10.0, 100.0, 31.0, 1000), 1..3);
        assert_eq!(visible(62.0, 93.0, 31.0, 1000), 2..5);
        assert_eq!(visible(0.0, 100.0, 31.0, 2), 0..2);
    }

    #[test]
    fn the_selection_follows_to_the_middle_row() {
        assert_eq!(follow(&(10..20), 15), None);
        assert_eq!(follow(&(10..20), 3), Some(15));
        assert_eq!(follow(&(10..20), 20), Some(15));
        assert_eq!(follow(&(0..0), 3), None);
    }

    #[test]
    fn the_scroll_keeps_the_selection_in_view() {
        assert_eq!(scroll_to_keep(0.0, 100.0, 2, 31.0), None);
        assert_eq!(scroll_to_keep(0.0, 100.0, 3, 31.0), Some(24.0));
        assert_eq!(scroll_to_keep(62.0, 100.0, 1, 31.0), Some(31.0));
    }

    #[test]
    fn a_first_view_centres_the_selection() {
        assert_eq!(centred(50, 310.0, 31.0, 100), 50.0 * 31.0 + 15.5 - 155.0);
        assert_eq!(centred(1, 310.0, 31.0, 100), 0.0);
        assert_eq!(centred(99, 310.0, 31.0, 100), 100.0 * 31.0 - 310.0);
    }

    #[test]
    fn rows_outside_the_window_are_placeholders() {
        assert!(in_slice(100, 100, 50));
        assert!(in_slice(149, 100, 50));
        assert!(!in_slice(150, 100, 50));
        assert!(!in_slice(99, 100, 50));
    }

    #[test]
    fn placeholder_bars_stay_put_and_fit() {
        let left = |i, room| skeleton_width(i, 1, room, Side::Left);
        assert_eq!(left(7, 200.0), left(7, 200.0));
        assert!(left(7, 20.0) <= 20.0);
        assert!(skeleton_width(7, 2, 90.0, Side::Right) <= 36.0);
        let widths: Vec<_> = (0..10).map(|i| left(i, 200.0)).collect();
        assert!(widths.windows(2).any(|w| w[0] != w[1]));
    }

    #[test]
    fn filling_columns_share_what_is_left() {
        let columns = [
            Column::left("#", Width::Fixed(56.0)),
            Column::left("Term", Width::Fill(2.0)),
            Column::right("Docs", Width::Fill(1.0)),
        ];
        assert_eq!(widths(&columns, 356.0), vec![56.0, 200.0, 100.0]);
    }
}

/// The table driven as a user would, through egui's input, without a window.
#[cfg(test)]
mod interaction {
    use egui::{
        Event, Id, Key, Modifiers, MouseWheelSource, MouseWheelUnit, PointerButton, Pos2, RawInput,
        Rect, TouchPhase, vec2,
    };

    use super::*;
    use crate::theme::Theme;

    const COLUMNS: [Column<'static>; 2] = [
        Column::left("Row", Width::Fill(1.0)),
        Column::right("Value", Width::Fixed(80.0)).sortable(),
    ];

    struct Harness {
        ctx: egui::Context,
        time: f64,
        /// Where the table's top left was in the last frame.
        origin: Pos2,
    }

    impl Harness {
        fn new() -> Self {
            let ctx = egui::Context::default();
            theme::apply(&ctx, Theme::ZincDark, true);
            Self {
                ctx,
                time: 0.0,
                origin: Pos2::ZERO,
            }
        }

        fn frame(&mut self, events: Vec<Event>, window: &Window<'_, usize>) -> TableResponse {
            // Each frame later than the follow's throttle.
            self.time += 0.2;
            let input = RawInput {
                screen_rect: Some(Rect::from_min_size(Pos2::ZERO, vec2(600.0, 500.0))),
                time: Some(self.time),
                events,
                ..RawInput::default()
            };
            let mut out = None;
            let mut origin = Pos2::ZERO;
            let mut output = self.ctx.run_ui(input, |ui| {
                origin = ui.cursor().min;
                out = Some(Table::new("t", &COLUMNS).height(Height::Fixed(400.0)).show(
                    ui,
                    window,
                    |_, _, _, _| {},
                ));
            });
            // Nothing paints here.
            output.textures_delta.clear();
            self.origin = origin;
            out.unwrap_or_default()
        }

        /// The middle of row `row`, while the list isn't scrolled.
        fn row_at(&self, row: usize) -> Pos2 {
            self.origin + vec2(100.0, HEADER + 1.0 + (row as f32 + 0.5) * ROW)
        }
    }

    fn rows(n: usize) -> Vec<usize> {
        (0..n).collect()
    }

    fn window(rows: &[usize], size: usize, selected: usize) -> Window<'_, usize> {
        Window {
            list: 1,
            offset: 0,
            rows,
            size,
            selected: Some(selected),
            more: false,
        }
    }

    fn key(key: Key) -> Event {
        Event::Key {
            key,
            physical_key: Some(key),
            pressed: true,
            repeat: false,
            modifiers: Modifiers::NONE,
        }
    }

    fn press(at: Pos2, pressed: bool) -> Event {
        Event::PointerButton {
            pos: at,
            button: PointerButton::Primary,
            pressed,
            modifiers: Modifiers::NONE,
        }
    }

    #[test]
    fn the_keys_select_once_the_table_has_the_focus() {
        let rows = rows(101);
        let window = window(&rows, 1000, 3);
        let mut h = Harness::new();
        h.frame(vec![], &window);
        h.ctx
            .memory_mut(|m| m.request_focus(Id::unique(("leia-table", "t"))));
        h.frame(vec![], &window);
        assert_eq!(h.frame(vec![key(Key::ArrowDown)], &window).select, Some(4));
        // Until the view answers, the keys go on from what was asked.
        assert_eq!(h.frame(vec![key(Key::ArrowDown)], &window).select, Some(5));
        assert_eq!(h.frame(vec![key(Key::End)], &window).select, Some(999));
        assert_eq!(h.frame(vec![key(Key::Enter)], &window).activate, Some(999));
    }

    #[test]
    fn a_click_on_a_sortable_header_asks_for_its_sort() {
        let rows = rows(10);
        let window = window(&rows, 10, 0);
        let mut h = Harness::new();
        h.frame(vec![], &window);
        // The second column, Value, is sortable; its title is at the right edge.
        let value = h.origin + vec2(560.0, HEADER / 2.0);
        h.frame(
            vec![Event::PointerMoved(value), press(value, true)],
            &window,
        );
        assert_eq!(h.frame(vec![press(value, false)], &window).sort, Some(1));
        let row = h.origin + vec2(100.0, HEADER / 2.0);
        h.frame(vec![Event::PointerMoved(row), press(row, true)], &window);
        let answer = h.frame(vec![press(row, false)], &window);
        assert_eq!(answer.sort, None, "Row isn't sortable");
        assert_eq!(answer.select, None, "a header isn't a row");
    }

    #[test]
    fn a_click_selects_its_row() {
        let rows = rows(101);
        let window = window(&rows, 1000, 0);
        let mut h = Harness::new();
        h.frame(vec![], &window);
        let at = h.row_at(5);
        h.frame(vec![Event::PointerMoved(at), press(at, true)], &window);
        let answer = h.frame(vec![press(at, false)], &window);
        assert_eq!(answer.select, Some(5));
    }

    #[test]
    fn the_selection_follows_a_scroll_to_the_middle_row() {
        let rows = rows(101);
        let window = window(&rows, 1000, 0);
        let mut h = Harness::new();
        h.frame(vec![], &window);
        let over = h.row_at(3);
        h.frame(vec![Event::PointerMoved(over)], &window);
        let wheel = Event::MouseWheel {
            unit: MouseWheelUnit::Point,
            delta: vec2(0.0, -620.0),
            phase: TouchPhase::Move,
            source: MouseWheelSource::Wheel,
            modifiers: Modifiers::NONE,
        };
        let mut selected = None;
        for events in [vec![wheel], vec![], vec![], vec![]] {
            if let Some(row) = h.frame(events, &window).select {
                selected = Some(row);
            }
        }
        // Up to 620 points down, as far as egui's wheel has taken it: about rows 18 to 31 in
        // view, of 31 points each, whose middle the selection follows to.
        let row = selected.expect("the selection follows the view");
        assert!((18..=28).contains(&row), "the middle row, not {row}");
    }
}
