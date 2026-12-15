//! A table over a list (leia's ADR 0169), whole or a window of it (leia's ADR 0141). Its rows come
//! from a [`TableSource`], in the order shown, and what the user asks for goes to its
//! [`TableEvents`] once it has drawn: a row selected or activated, a sort, the rows to load.
//!
//! A window's source carries the rows around the selection, with their offset, the list's size and
//! its id, and the table draws the whole list's height, the rows outside the window as
//! placeholders. The selection moves by the keys and clicks alone, a click on a cell's text
//! included; a scroll leaves it where it is, and asks for the rows in view where they reach past
//! the window or to the row that says more are loading (leia's ADR 0153). A short list, whole, is
//! drawn the same way, without scrolling and, if it has nothing to select, without a focus stop.
//!
//! Every titled column sorts: a click on its title, or Alt+S for the next column and Alt+Shift+S
//! for the other direction while the table has the focus. A whole list sorts itself
//! ([`WholeRows`]); a window's session sorts its list whole, and while it loads it to do so, the
//! last row says how far it got, with Stop. A right-click on a row offers its cell and the whole
//! row as text, where the table knows its texts (`show_copyable`).

pub mod sort;
pub mod source;

use std::ops::Range;

use egui::{
    Align, Color32, CornerRadius, Event, EventFilter, Id, Key, Layout, Modifiers, Pos2, Rect,
    ScrollArea, Sense, Stroke, StrokeKind, Ui, UiBuilder, pos2, vec2,
};

pub use sort::{Sort, SortKey};
pub use source::{Sorting, TableEvents, TableResponse, TableSource, WholeRows, Windowed, by_text};

use crate::icons;
use crate::theme::{self, Role, c};
use crate::words::{self, Text};

/// The header's height, as the frames have it (12 px text, 10 px of padding).
pub const HEADER: f32 = 36.0;
/// A one-line row's height, its rule included.
pub const ROW: f32 = 31.0;
/// The padding at the rows' left and right.
const PAD: f32 = 12.0;
/// The room of a sorted column's arrow after its title.
const SORT_ARROW: f32 = 16.0;
/// How often a scroll may ask for rows, at most.
const SCROLL_EVERY: f64 = 0.1;
/// The room the scroll bar takes at the right of a list that scrolls: the bar and its margins.
const SCROLL_ROOM: f32 = 14.0;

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

/// A column: a titled one sorts, a click on its title asks for it; one without a title is a
/// spacer, or holds a mark or a button, and doesn't.
#[derive(Clone, Copy, Debug)]
pub struct Column<'a> {
    pub title: &'a str,
    pub width: Width,
    pub side: Side,
}

impl<'a> Column<'a> {
    pub const fn left(title: &'a str, width: Width) -> Self {
        Self {
            title,
            width,
            side: Side::Left,
        }
    }

    pub const fn right(title: &'a str, width: Width) -> Self {
        Self {
            title,
            width,
            side: Side::Right,
        }
    }

    /// A column without a title: a spacer, a mark or a row's button.
    pub const fn spacer(width: Width) -> Self {
        Self::left("", width)
    }

    /// Whether a click on its title sorts by it: every titled column does.
    pub const fn sortable(&self) -> bool {
        !self.title.is_empty()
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

pub struct Table<'c> {
    id: Id,
    columns: &'c [Column<'c>],
    row_height: f32,
    height: Height,
    selectable: bool,
    hover: bool,
    /// ←/→ stay with the table for its screen, instead of moving the focus.
    horizontal_arrows: bool,
    /// The pointer is a hand over a row, as over a link: a row that is chosen or opened.
    pointing: bool,
}

/// A row's cells as text, in full, for its copy menu.
type RowTexts<'a, R> = dyn Fn(&R) -> Vec<String> + 'a;

/// What the table remembers of a list between frames.
#[derive(Clone, Default)]
struct Memory {
    /// The view's selection in the last frame; a change means an answer came.
    seen: Option<Option<usize>>,
    /// The selection asked for, shown until the view answers.
    asked: Option<usize>,
    /// The scroll's offset after the last frame.
    offset: f32,
    /// The user scrolled, and the rows in view haven't been asked for yet.
    scrolled: bool,
    /// When the rows in view were last asked for, and which.
    asked_at: f64,
    scrolled_to: Option<usize>,
    /// The copy menu of a right-clicked row, where it opened.
    menu: Option<CopyMenu>,
}

/// A right-clicked row's texts: the cell under the pointer and the whole row.
#[derive(Clone)]
struct CopyMenu {
    at: Pos2,
    cell: String,
    row: String,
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
            horizontal_arrows: false,
            pointing: false,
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

    /// Keeps ←/→ while the table has the focus, for the screen's own use of them, such as the
    /// documents' steps.
    pub fn horizontal_arrows(mut self) -> Self {
        self.horizontal_arrows = true;
        self
    }

    /// The pointer is a hand over a row, whose click chooses it, as in a file browser.
    pub fn pointing(mut self) -> Self {
        self.pointing = true;
        self
    }

    /// The id of the table's focus stop.
    pub fn id(&self) -> Id {
        self.id
    }

    /// Draws the table over `source`; `cell` draws a loaded row's cell into a `Ui` of the cell's
    /// size, and `events` hear what was asked once it is drawn.
    pub fn show<S: TableSource>(
        self,
        ui: &mut Ui,
        source: &mut S,
        events: &mut impl TableEvents,
        cell: impl FnMut(&mut Ui, &S::Row, usize, RowState),
    ) {
        self.draw(ui, source, events, cell, None);
    }

    /// Draws the table as [`show`](Self::show) does; `texts` gives a row's cells as text, in full,
    /// which a right-click on the row offers to copy.
    pub fn show_copyable<S: TableSource>(
        self,
        ui: &mut Ui,
        source: &mut S,
        events: &mut impl TableEvents,
        cell: impl FnMut(&mut Ui, &S::Row, usize, RowState),
        texts: impl Fn(&S::Row) -> Vec<String>,
    ) {
        self.draw(ui, source, events, cell, Some(&texts));
    }

    /// Draws the table and answers what was asked, as a [`TableResponse`].
    pub fn collect<S: TableSource>(
        self,
        ui: &mut Ui,
        source: &mut S,
        cell: impl FnMut(&mut Ui, &S::Row, usize, RowState),
    ) -> TableResponse {
        let mut out = TableResponse::default();
        self.draw(ui, source, &mut out, cell, None);
        out
    }

    /// Draws the table as [`show_copyable`](Self::show_copyable) does and answers what was asked,
    /// as a [`TableResponse`].
    pub fn collect_copyable<S: TableSource>(
        self,
        ui: &mut Ui,
        source: &mut S,
        cell: impl FnMut(&mut Ui, &S::Row, usize, RowState),
        texts: impl Fn(&S::Row) -> Vec<String>,
    ) -> TableResponse {
        let mut out = TableResponse::default();
        self.draw(ui, source, &mut out, cell, Some(&texts));
        out
    }

    fn draw<S: TableSource>(
        self,
        ui: &mut Ui,
        source: &mut S,
        events: &mut impl TableEvents,
        mut cell: impl FnMut(&mut Ui, &S::Row, usize, RowState),
        texts: Option<&RowTexts<'_, S::Row>>,
    ) {
        source.prepare(ui.ctx(), self.id);
        let size = source.size();
        let sorting = source.sorting().map(owned_sorting);
        let total = size + usize::from(source.more() || sorting.is_some());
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

        let memory_id = self.id.with(source.list());
        let mut memory: Memory = ui.ctx().data(|d| d.get_temp(memory_id)).unwrap_or_default();
        let mut out = Asked::default();

        // A sort asked by the keys or a title: a source that sorts itself does so before the rows
        // are drawn, and the selection follows its row.
        let mut sort_asked = None;
        if focused {
            sort_asked = keyed_sort(ui, self.columns, source.sort());
        }

        // An answer came: what was asked is now the view's.
        let mut selected = source.selected();
        let fresh = memory.seen.is_none();
        let mut keep = None;
        if memory.seen != Some(selected) {
            memory.seen = Some(selected);
            memory.asked = None;
            keep = selected;
        }
        let mut shown = memory.asked.or(selected);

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
                        horizontal_arrows: self.horizontal_arrows,
                        ..EventFilter::default()
                    },
                )
            });
            if let Some(target) = keyed(ui, shown, size, page) {
                memory.asked = Some(target);
                memory.scrolled = false;
                shown = Some(target);
                keep = Some(target);
                out.select = Some(target);
            }
            if let Some(selected) = shown
                && ui.input_mut(|i| i.consume_key(Modifiers::NONE, Key::Enter))
            {
                out.activate = Some((selected, false));
            }
        }

        let scrolls = self.height != Height::Auto && total as f32 * self.row_height > viewport;
        let widths = fitted(ui, self.columns, content_room(width, scrolls));
        // A click on a title, before the rows: a source that sorts itself shows the new order in
        // this frame already.
        let mut inner = ui.new_child(UiBuilder::new().max_rect(rect));
        inner.set_clip_rect(rect.intersect(inner.clip_rect()));
        if let Some(column) = self.header(&inner, rect, &widths, source.sort()) {
            sort_asked = Some(Sort::clicked(source.sort(), column));
        }
        if let Some(sort) = sort_asked {
            let before = shown.map(|p| source.index(p));
            if source.sort_by(ui.ctx(), self.id, sort) {
                // The selection keeps its row, wherever it now is.
                selected = source.selected();
                memory.seen = Some(selected);
                memory.asked = None;
                shown = match before {
                    Some(index) => (0..size).find(|&p| source.index(p) == index),
                    None => None,
                };
                keep = shown;
            } else {
                out.sort = Some(sort);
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
        // A click lands on a cell's text, above the row: it is the row's click all the same, unless
        // it lands on the scroll bar or on something drawn above the table, such as a menu.
        let pointer = ui.input(|i| i.pointer.interact_pos());
        let (clicked, double, secondary) = ui.input(|i| {
            (
                i.pointer.primary_clicked(),
                i.pointer
                    .button_double_clicked(egui::PointerButton::Primary),
                i.pointer.secondary_clicked(),
            )
        });
        let layer = ui.layer_id();
        let ctx = ui.ctx().clone();
        let on_row = |row: Rect| {
            pointer.filter(|p| {
                row.contains(*p)
                    && body.contains(*p)
                    && (!scrolls || p.x < rect.right() - SCROLL_ROOM)
                    && ctx.layer_id_at(*p) == Some(layer)
            })
        };
        let loaded = source.loaded();
        {
            let ui = &mut inner;
            ui.painter().hline(
                rect.x_range(),
                rect.top() + HEADER + 0.5,
                Stroke::new(1.0, c().border),
            );
            let source = &*source;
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
                    let at = on_row(row);
                    let a_row = i < size;
                    if a_row && self.selectable && (response.clicked() || (clicked && at.is_some()))
                    {
                        table.request_focus();
                        memory.asked = Some(i);
                        shown = Some(i);
                        out.select = Some(i);
                    }
                    if a_row
                        && self.selectable
                        && (response.double_clicked() || (double && at.is_some()))
                    {
                        out.activate = Some((i, true));
                    }
                    if let (Some(texts), Some(at)) = (texts, at.filter(|_| secondary))
                        && let Some(r) = source.row(i).filter(|_| a_row)
                    {
                        let cells = texts(r);
                        let column = column_at(at.x, row.left() + PAD, &widths).unwrap_or(0);
                        memory.menu = Some(CopyMenu {
                            at,
                            cell: cells.get(column).cloned().unwrap_or_default(),
                            row: row_text(&cells),
                        });
                    }
                    let hovered = self.hover && response.hovered();
                    if self.pointing && self.selectable && a_row && response.contains_pointer() {
                        ui.ctx().set_cursor_icon(egui::CursorIcon::PointingHand);
                    }
                    self.paint_row(ui, row, i, state, hovered);
                    if i >= size {
                        match &sorting {
                            Some(sorting) => {
                                if sorting_row(ui, row, sorting) {
                                    out.stop_sorting = true;
                                }
                            }
                            None => loading_row(ui, row),
                        }
                    } else if let Some(r) = source.row(i) {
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
                            // A click on a cell's text chooses the row, and the row copies it: no
                            // text cursor and no selection of the text.
                            cell_ui.style_mut().interaction.selectable_labels = false;
                            // The cells' own text has no copy menu: the row's offers it.
                            theme::set_in_cells(cell_ui.ctx(), true);
                            cell(&mut cell_ui, r, column, state);
                            theme::set_in_cells(cell_ui.ctx(), false);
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
                keep_the_wheel(ui, body, scrolls, false);
                let offset = output.state.clamped_offset().y;
                if forced.is_none() && (offset - memory.offset).abs() > 0.5 {
                    memory.scrolled = true;
                }
                memory.offset = offset;
                if memory.scrolled {
                    let seen = in_view(offset, viewport, row_height, total);
                    let now = ui.input(|i| i.time);
                    let window = (loaded.start, loaded.end.saturating_sub(loaded.start));
                    match scroll_target(&seen, window.0, window.1, size) {
                        Some(target) if memory.scrolled_to == Some(target) => {
                            memory.scrolled = false;
                        }
                        Some(target) if now - memory.asked_at >= SCROLL_EVERY => {
                            memory.scrolled = false;
                            memory.asked_at = now;
                            memory.scrolled_to = Some(target);
                            out.load = Some(target);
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
        if let Some(menu) = memory.menu.clone()
            && !copy_menu(ui, self.id.with("copy-menu"), &menu)
        {
            memory.menu = None;
        }
        ui.ctx().data_mut(|d| d.insert_temp(memory_id, memory));
        out.tell(&*source, events);
    }

    /// The titles; a sortable one is a button, and the sorted one has its arrow after it.
    fn header(&self, ui: &Ui, rect: Rect, widths: &[f32], sorted: Option<Sort>) -> Option<usize> {
        let mut x = rect.left() + PAD;
        let y = rect.top() + HEADER / 2.0;
        let font = egui::FontId::new(12.0, theme::semibold());
        let mut clicked = None;
        for (index, (column, w)) in self.columns.iter().zip(widths).enumerate() {
            let arrow = sorted.filter(|s| s.column == index).map(|s| {
                if s.descending {
                    icons::ARROW_DOWN
                } else {
                    icons::ARROW_UP
                }
            });
            let hovered = column.sortable() && {
                let area = Rect::from_min_size(pos2(x, rect.top()), vec2(*w, HEADER));
                let response = ui
                    .interact(area, self.id.with(("head", index)), Sense::click())
                    .on_hover_text(words::text(
                        ui.ctx(),
                        Text::SortBy {
                            column: column.title,
                        },
                    ));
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
            // A title wider than its column, in a narrow table, ends in "…" before the next one.
            let arrow_room = arrow.map_or(0.0, |_| SORT_ARROW);
            let mut job = egui::text::LayoutJob::simple_singleline(
                column.title.to_owned(),
                font.clone(),
                color,
            );
            job.wrap = egui::text::TextWrapping::truncate_at_width((w - PAD - arrow_room).max(0.0));
            let title = ui.painter().layout_job(job);
            let room = title.size().x + arrow_room;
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

/// What a frame asked for, by position, told to the events once the table is drawn.
#[derive(Default)]
struct Asked {
    select: Option<usize>,
    activate: Option<(usize, bool)>,
    sort: Option<Sort>,
    load: Option<usize>,
    stop_sorting: bool,
}

impl Asked {
    /// Tells `events`, a row by its index in the screen's data.
    fn tell<S: TableSource>(self, source: &S, events: &mut impl TableEvents) {
        if let Some(position) = self.select {
            events.select(source.index(position));
        }
        if let Some((position, double)) = self.activate {
            events.activate(source.index(position), double);
        }
        if let Some(sort) = self.sort {
            events.sort(sort);
        }
        if let Some(last) = self.load {
            events.load(last);
        }
        if self.stop_sorting {
            events.stop_sorting();
        }
    }
}

/// A source's sorting, apart from the source's borrow.
#[derive(Clone, Debug, PartialEq)]
enum OwnedSorting {
    Loading { loaded: u64, total: Option<u64> },
    Refused(String),
}

fn owned_sorting(sorting: Sorting<'_>) -> OwnedSorting {
    match sorting {
        Sorting::Loading { loaded, total } => OwnedSorting::Loading { loaded, total },
        Sorting::Refused(why) => OwnedSorting::Refused(why.to_owned()),
    }
}

/// The last row while a list is sorted whole: how far its loading got, with Stop, or why it can't
/// be sorted. Answers whether Stop was clicked.
fn sorting_row(ui: &mut Ui, row: Rect, sorting: &OwnedSorting) -> bool {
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
    match sorting {
        OwnedSorting::Loading { loaded, total } => {
            theme::spinner(&mut ui, 13.0);
            let text = words::text(
                ui.ctx(),
                Text::Sorting {
                    loaded: *loaded,
                    total: *total,
                },
            );
            theme::role(&mut ui, Role::Secondary, text);
            let stop = words::text(ui.ctx(), Text::StopSorting);
            theme::small_button(&mut ui, &stop, theme::Variant::Ghost).clicked()
        }
        OwnedSorting::Refused(why) => {
            theme::icon(&mut ui, icons::ALERT_TRIANGLE, 13.0, c().amber);
            theme::role_cut(&mut ui, Role::Secondary, why);
            false
        }
    }
}

/// The sort the keys of this frame ask for: Alt+S the next titled column, Alt+Shift+S the other
/// direction. Alt, since the screens' Ctrl+S and Ctrl+Shift+S are their own (the overview's and the
/// documents' sort, the search's scoring and its order).
pub const SORT_KEYS: [(Modifiers, Key); 2] = [
    (Modifiers::ALT, Key::S),
    (Modifiers::ALT.plus(Modifiers::SHIFT), Key::S),
];

fn keyed_sort(ui: &Ui, columns: &[Column<'_>], sort: Option<Sort>) -> Option<Sort> {
    let [(next, key), (reverse, _)] = SORT_KEYS;
    if crate::keys::consume_exact(ui.ctx(), next, key) {
        let from = sort.map_or(0, |s| s.column + 1);
        return next_sortable(columns, from).map(Sort::by);
    }
    if crate::keys::consume_exact(ui.ctx(), reverse, key) {
        return match sort {
            Some(s) => Some(Sort {
                descending: !s.descending,
                ..s
            }),
            None => next_sortable(columns, 0).map(Sort::descending),
        };
    }
    None
}

/// The first titled column from `from` on, round to the start.
pub fn next_sortable(columns: &[Column<'_>], from: usize) -> Option<usize> {
    let n = columns.len();
    (0..n)
        .map(|k| (from + k) % n)
        .find(|&i| columns[i].sortable())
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
    let loading = crate::words::text(ui.ctx(), crate::words::Text::LoadingMore);
    crate::status::busy_hint(&mut ui, &loading);
}

/// A list that scrolls keeps the wheel over it, also at its ends: egui would hand what it can't
/// use to the page's scroll, which would move the whole page a little. `both` keeps the sideways
/// wheel too.
pub fn keep_the_wheel(ui: &Ui, area: Rect, scrolls: bool, both: bool) {
    if scrolls && ui.rect_contains_pointer(area) {
        ui.input_mut(|i| {
            i.smooth_scroll_delta.y = 0.0;
            if both {
                i.smooth_scroll_delta.x = 0.0;
            }
        });
    }
}

/// The scroll bar of the frames: a 6 px thumb in the input colour, over the rows' padding.
pub fn style_scroll_bar(ui: &mut Ui) {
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

/// The width a column's title needs: the text, a sort arrow if it sorts, and a gap before the next
/// title. A language's longer title widens a fixed column rather than being cut by it.
fn title_room(ui: &Ui, column: &Column<'_>) -> f32 {
    let title = ui.painter().layout_no_wrap(
        column.title.to_owned(),
        egui::FontId::new(12.0, theme::semibold()),
        c().fg,
    );
    title.size().x + if column.sortable() { SORT_ARROW } else { 0.0 } + PAD
}

/// [`widths`], with each fixed column at least as wide as its title, and each filling one too
/// while the fixed ones have room beyond their titles to give it.
pub fn fitted(ui: &Ui, columns: &[Column<'_>], room: f32) -> Vec<f32> {
    let titles: Vec<f32> = columns
        .iter()
        .map(|column| title_room(ui, column).ceil())
        .collect();
    let columns: Vec<Column<'_>> = columns
        .iter()
        .zip(&titles)
        .map(|(column, title)| match column.width {
            Width::Fixed(w) => Column {
                width: Width::Fixed(w.max(*title)),
                ..*column
            },
            Width::Fill(_) => *column,
        })
        .collect();
    let mut found = widths(&columns, room);
    give_fill_its_title(&columns, &titles, &mut found);
    found
}

/// Widens each filling column narrower than its title with what the titled fixed columns have
/// beyond their titles, each giving its share of the shortfall; a spacer keeps its width.
fn give_fill_its_title(columns: &[Column<'_>], titles: &[f32], found: &mut [f32]) {
    let short: f32 = columns
        .iter()
        .zip(titles)
        .zip(found.iter())
        .filter(|((c, _), _)| matches!(c.width, Width::Fill(_)) && !c.title.is_empty())
        .map(|((_, title), w)| (title - w).max(0.0))
        .sum();
    let slack = |c: &Column<'_>, title: f32, w: f32| match c.width {
        Width::Fixed(_) if !c.title.is_empty() => (w - title).max(0.0),
        _ => 0.0,
    };
    let spare: f32 = columns
        .iter()
        .zip(titles)
        .zip(found.iter())
        .map(|((c, title), w)| slack(c, *title, *w))
        .sum();
    if short <= 0.0 || spare <= 0.0 {
        return;
    }
    let given = short.min(spare);
    for ((c, title), w) in columns.iter().zip(titles).zip(found.iter_mut()) {
        match c.width {
            Width::Fixed(_) => *w -= given * slack(c, *title, *w) / spare,
            Width::Fill(_) if !c.title.is_empty() && *title > *w => {
                *w += given * (*title - *w) / short;
            }
            Width::Fill(_) => {}
        }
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

/// The rows in view, whole or in part, of `total`.
pub fn in_view(offset: f32, viewport: f32, row: f32, total: usize) -> Range<usize> {
    let first = (offset / row).floor().max(0.0) as usize;
    let last = (((offset + viewport) / row).ceil().max(0.0) as usize).min(total);
    first.min(last)..last
}

/// The row a scroll asks the session for, where the rows in view (`seen`, of the loaded `size`
/// and the row after them that says more are loading) reach past the window of `len` rows from
/// `offset`: the last of them that is loaded. None while every row in view came.
pub fn scroll_target(seen: &Range<usize>, offset: usize, len: usize, size: usize) -> Option<usize> {
    if seen.is_empty() || size == 0 || (seen.start >= offset && seen.end <= offset + len) {
        return None;
    }
    Some((seen.end - 1).min(size - 1))
}

/// The width the columns share in a table `width` wide: the rows' padding and, where the list
/// scrolls, the scroll bar's room taken off.
pub fn content_room(width: f32, scrolls: bool) -> f32 {
    width - 2.0 * PAD - if scrolls { SCROLL_ROOM } else { 0.0 }
}

/// The column at `x`, of columns `widths` wide from `left`.
pub fn column_at(x: f32, left: f32, widths: &[f32]) -> Option<usize> {
    let mut edge = left;
    for (i, w) in widths.iter().enumerate() {
        edge += w;
        if x < edge {
            return Some(i);
        }
    }
    None
}

/// A row's cells as one line of text, as a spreadsheet takes it: separated by tabs.
pub fn row_text(cells: &[String]) -> String {
    cells.join("\t")
}

/// The copy menu of a right-clicked row, at the pointer: Copy (the cell) and Copy row. Answers
/// whether it stays open: a choice, Esc or a click elsewhere closes it.
fn copy_menu(ui: &Ui, id: Id, menu: &CopyMenu) -> bool {
    let ctx = ui.ctx();
    let words = crate::words::words(ctx);
    let mut open = true;
    let area = egui::Area::new(id)
        .order(egui::Order::Foreground)
        .fixed_pos(menu.at)
        .show(ctx, |ui| {
            egui::Frame::popup(ui.style())
                .corner_radius(theme::RADIUS)
                .show(ui, |ui| {
                    ui.set_min_width(120.0);
                    if super::button::menu_item(ui, &words.text(crate::words::Text::Copy)).clicked()
                    {
                        ctx.copy_text(menu.cell.clone());
                        open = false;
                    }
                    if super::button::menu_item(ui, &words.text(crate::words::Text::CopyRow))
                        .clicked()
                    {
                        ctx.copy_text(menu.row.clone());
                        open = false;
                    }
                });
        });
    let elsewhere = ctx.input(|i| {
        i.pointer.any_pressed()
            && i.pointer
                .interact_pos()
                .is_some_and(|p| !area.response.rect.contains(p))
    });
    if elsewhere || ctx.input_mut(|i| i.consume_key(Modifiers::NONE, Key::Escape)) {
        open = false;
    }
    open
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

/// The line under a table, such as how many rows it has: faint, cut short where it doesn't fit.
pub fn caption(ui: &mut Ui, text: impl Into<String>) {
    theme::role_cut(ui, Role::Faint, text);
}

/// The line under a table with a second text at its right edge, such as what is fetched.
pub fn caption_pair(ui: &mut Ui, left: &str, right: &str) {
    crate::layout::row(ui, 18.0, crate::layout::GAP_S, |ui| {
        theme::role_cut(ui, Role::Faint, left);
        crate::layout::at_right(ui, crate::layout::GAP_S, |ui| {
            theme::role_cut(ui, Role::Faint, right);
        });
    });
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
    fn a_scroll_asks_for_rows_only_past_the_window_or_the_loading_row() {
        // In view inside the window: nothing to ask.
        assert_eq!(scroll_target(&(10..20), 0, 100, 100), None);
        // Past the window's end, or before its start: the last row in view.
        assert_eq!(scroll_target(&(95..110), 0, 100, 1000), Some(109));
        assert_eq!(scroll_target(&(40..55), 50, 100, 1000), Some(54));
        // The loading row (index 100 of 100 loaded) in view: the last row loaded.
        assert_eq!(scroll_target(&(90..101), 0, 100, 100), Some(99));
        assert_eq!(scroll_target(&(0..0), 0, 100, 100), None);
    }

    #[test]
    fn rows_partly_in_view_count() {
        assert_eq!(in_view(0.0, 100.0, 31.0, 1000), 0..4);
        assert_eq!(in_view(10.0, 100.0, 31.0, 1000), 0..4);
        assert_eq!(in_view(62.0, 93.0, 31.0, 4), 2..4);
    }

    #[test]
    fn a_scrolling_list_keeps_room_for_its_scroll_bar() {
        assert_eq!(content_room(300.0, false), 300.0 - 2.0 * PAD);
        assert_eq!(content_room(300.0, true), 300.0 - 2.0 * PAD - SCROLL_ROOM);
    }

    #[test]
    fn the_column_under_the_pointer_and_a_row_as_text() {
        let widths = [36.0, 200.0, 64.0];
        assert_eq!(column_at(10.0, 12.0, &widths), Some(0));
        assert_eq!(column_at(60.0, 12.0, &widths), Some(1));
        assert_eq!(column_at(250.0, 12.0, &widths), Some(2));
        assert_eq!(column_at(400.0, 12.0, &widths), None);
        assert_eq!(
            row_text(&["3".into(), "body".into(), "offsets".into()]),
            "3\tbody\toffsets"
        );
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

    #[test]
    fn a_fixed_column_is_at_least_as_wide_as_its_title() {
        let columns = [
            Column::left("#", Width::Fixed(56.0)),
            Column::left("Eine sehr lange Überschrift", Width::Fixed(56.0)),
            Column::right("Term", Width::Fill(1.0)),
        ];
        let ctx = egui::Context::default();
        theme::apply(&ctx, crate::theme::Theme::ZincDark, true);
        let mut found = Vec::new();
        let mut output = ctx.run_ui(egui::RawInput::default(), |ui| {
            found = fitted(ui, &columns, 400.0);
        });
        output.textures_delta.clear();
        assert_eq!(found[0], 56.0, "a short title leaves the width");
        assert!(found[1] > 120.0, "a long one widens it: {}", found[1]);
        assert!((found[0] + found[1] + found[2] - 400.0).abs() < 0.5);
    }

    #[test]
    fn a_filling_column_takes_its_titles_room_from_the_fixed_ones() {
        let columns = [
            Column::right("Size", Width::Fixed(120.0)),
            Column::spacer(Width::Fixed(40.0)),
            Column::left("A rather long title", Width::Fill(1.0)),
            Column::left("#", Width::Fixed(80.0)),
        ];
        let ctx = egui::Context::default();
        theme::apply(&ctx, crate::theme::Theme::ZincDark, true);
        let (mut found, mut titles) = (Vec::new(), Vec::new());
        let mut output = ctx.run_ui(egui::RawInput::default(), |ui| {
            found = fitted(ui, &columns, 280.0);
            titles = columns.iter().map(|c| title_room(ui, c).ceil()).collect();
        });
        output.textures_delta.clear();
        assert!(
            found[2] >= titles[2] - 0.5,
            "the filling column fits its title: {found:?}"
        );
        assert_eq!(found[1], 40.0, "a spacer keeps its width");
        assert!(
            found[0] >= titles[0] && found[3] >= titles[3],
            "nor do titles get cut: {found:?}"
        );
        assert!(
            (found.iter().sum::<f32>() - 280.0).abs() < 0.5,
            "the room stays: {found:?}"
        );
    }

    #[test]
    fn without_room_to_spare_a_filling_column_keeps_its_share() {
        let columns = [
            Column::spacer(Width::Fixed(30.0)),
            Column::left("A rather long title", Width::Fill(1.0)),
        ];
        let ctx = egui::Context::default();
        theme::apply(&ctx, crate::theme::Theme::ZincDark, true);
        let mut found = Vec::new();
        let mut output = ctx.run_ui(egui::RawInput::default(), |ui| {
            found = fitted(ui, &columns, 80.0);
        });
        output.textures_delta.clear();
        assert_eq!(found, vec![30.0, 50.0]);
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

    const COLUMNS: [Column<'static>; 3] = [
        Column::left("Row", Width::Fill(1.0)),
        Column::spacer(Width::Fixed(40.0)),
        Column::right("Value", Width::Fixed(80.0)),
    ];

    struct Harness {
        ctx: egui::Context,
        time: f64,
        /// Where the table's top left was in the last frame.
        origin: Pos2,
        /// Whether the cells draw their values as labels, which take the pointer as text does.
        labels: bool,
    }

    impl Harness {
        fn new() -> Self {
            let ctx = egui::Context::default();
            theme::apply(&ctx, Theme::ZincDark, true);
            Self {
                ctx,
                time: 0.0,
                origin: Pos2::ZERO,
                labels: false,
            }
        }

        fn frame(&mut self, events: Vec<Event>, window: &mut Windowed<'_, usize>) -> TableResponse {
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
                let labels = self.labels;
                out = Some(
                    Table::new("t", &COLUMNS)
                        .height(Height::Fixed(400.0))
                        .collect(ui, window, |ui, row, _, _| {
                            if labels {
                                ui.label(format!("row {row}, a value as long as a sentence"));
                            }
                        }),
                );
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

    fn window(rows: &[usize], size: usize, selected: usize) -> Windowed<'_, usize> {
        Windowed::new(1, 0, rows, size).selection(Some(selected))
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
        let mut window = window(&rows, 1000, 3);
        let mut h = Harness::new();
        h.frame(vec![], &mut window);
        h.ctx
            .memory_mut(|m| m.request_focus(Id::unique(("leia-table", "t"))));
        h.frame(vec![], &mut window);
        assert_eq!(
            h.frame(vec![key(Key::ArrowDown)], &mut window).select,
            Some(4)
        );
        // Until the view answers, the keys go on from what was asked.
        assert_eq!(
            h.frame(vec![key(Key::ArrowDown)], &mut window).select,
            Some(5)
        );
        assert_eq!(h.frame(vec![key(Key::End)], &mut window).select, Some(999));
        let enter = h.frame(vec![key(Key::Enter)], &mut window);
        assert_eq!((enter.activate, enter.double), (Some(999), false));
    }

    #[test]
    fn a_double_click_activates_its_row_and_says_so() {
        let rows = rows(101);
        let mut window = window(&rows, 1000, 0);
        let mut h = Harness::new();
        h.frame(vec![], &mut window);
        let at = h.row_at(5);
        h.frame(vec![Event::PointerMoved(at), press(at, true)], &mut window);
        // The second press within egui's double click's time, the harness's frames being 0.2 s.
        h.frame(vec![press(at, false), press(at, true)], &mut window);
        let answer = h.frame(vec![press(at, false)], &mut window);
        assert_eq!((answer.activate, answer.double), (Some(5), true));
    }

    /// A double click at the desktop's pace, 0.4 s between the clicks: two clicks at egui's
    /// default of 0.3 s, a double click once leia takes the desktop's time (issue #4).
    #[test]
    fn a_slow_double_click_activates_its_row_at_the_desktops_pace() {
        let rows = rows(101);
        let mut window = window(&rows, 1000, 0);
        let slow = |h: &mut Harness, window: &mut Windowed<'_, usize>| {
            h.frame(vec![], window);
            let at = h.row_at(5);
            h.frame(vec![Event::PointerMoved(at), press(at, true)], window);
            h.frame(vec![press(at, false)], window);
            h.frame(vec![press(at, true)], window);
            h.frame(vec![press(at, false)], window).activate
        };
        assert_eq!(
            slow(&mut Harness::new(), &mut window),
            None,
            "egui's default is too short"
        );
        let mut h = Harness::new();
        crate::input::apply_double_click(&h.ctx, 0.5);
        assert_eq!(slow(&mut h, &mut window), Some(5));
    }

    /// Clicks the header at `x` from the table's left; answers what the frame asked for.
    fn click_header(h: &mut Harness, window: &mut Windowed<'_, usize>, x: f32) -> TableResponse {
        let at = h.origin + vec2(x, HEADER / 2.0);
        h.frame(vec![Event::PointerMoved(at), press(at, true)], window);
        h.frame(vec![press(at, false)], window)
    }

    #[test]
    fn a_click_on_a_titled_header_asks_for_its_sort_and_a_spacer_asks_nothing() {
        let rows = rows(10);
        let mut window = window(&rows, 10, 0);
        let mut h = Harness::new();
        h.frame(vec![], &mut window);
        // Value's title is at the right edge.
        assert_eq!(
            click_header(&mut h, &mut window, 560.0).sort,
            Some(Sort::by(2))
        );
        // The window's session answered: sorted by Value. A second click turns it round.
        let mut sorted = Windowed::new(1, 0, &rows, 10)
            .selection(Some(0))
            .sorted(Some(Sort::by(2)), None);
        assert_eq!(
            click_header(&mut h, &mut sorted, 560.0).sort,
            Some(Sort::descending(2))
        );
        let answer = click_header(&mut h, &mut window, 100.0);
        assert_eq!(answer.sort, Some(Sort::by(0)), "Row sorts too");
        assert_eq!(answer.select, None, "a header isn't a row");
        // The spacer, between 600 - 2 * 12 - 80 - 40 and 600 - 2 * 12 - 80.
        assert_eq!(click_header(&mut h, &mut window, 470.0).sort, None);
    }

    #[test]
    fn whole_rows_sort_at_a_click_and_the_selection_keeps_its_row() {
        // Rows 0..10 whose values fall: row 3 is the fourth by Row and the seventh by Value.
        let values: Vec<usize> = (0..10).collect();
        let key = |r: &usize, column: usize| match column {
            0 => SortKey::int(*r as i64),
            _ => SortKey::int(100 - *r as i64),
        };
        let mut h = Harness::new();
        let frame = |h: &mut Harness, events: Vec<Event>, selected: usize| {
            h.time += 0.2;
            let input = RawInput {
                screen_rect: Some(Rect::from_min_size(Pos2::ZERO, vec2(600.0, 500.0))),
                time: Some(h.time),
                events,
                ..RawInput::default()
            };
            let mut out = TableResponse::default();
            let mut shown = Vec::new();
            let mut output = h.ctx.run_ui(input, |ui| {
                h.origin = ui.cursor().min;
                let mut whole = WholeRows::new(&values, key)
                    .list(1)
                    .selection(Some(selected));
                Table::new("t", &COLUMNS).height(Height::Fixed(400.0)).show(
                    ui,
                    &mut whole,
                    &mut out,
                    |_, _, _, _| {},
                );
                shown = whole.shown().to_vec();
            });
            output.textures_delta.clear();
            (out, shown)
        };
        frame(&mut h, vec![], 3);
        let at = h.origin + vec2(560.0, HEADER / 2.0);
        frame(&mut h, vec![Event::PointerMoved(at), press(at, true)], 3);
        let (out, shown) = frame(&mut h, vec![press(at, false)], 3);
        assert_eq!(out.sort, None, "the rows sort themselves");
        assert_eq!(shown, [9, 8, 7, 6, 5, 4, 3, 2, 1, 0]);
        // A click on the first row shown selects row 9.
        let first = h.row_at(0);
        frame(
            &mut h,
            vec![Event::PointerMoved(first), press(first, true)],
            3,
        );
        let (out, _) = frame(&mut h, vec![press(first, false)], 3);
        assert_eq!(out.select, Some(9), "the events say the rows' indexes");
    }

    #[test]
    fn the_keys_sort_a_focused_table() {
        let rows = rows(10);
        let mut window = window(&rows, 10, 0);
        let mut h = Harness::new();
        h.frame(vec![], &mut window);
        h.ctx
            .memory_mut(|m| m.request_focus(Id::unique(("leia-table", "t"))));
        h.frame(vec![], &mut window);
        let press = |modifiers| Event::Key {
            key: Key::S,
            physical_key: Some(Key::S),
            pressed: true,
            repeat: false,
            modifiers,
        };
        let (alt, alt_shift) = (Modifiers::ALT, Modifiers::ALT | Modifiers::SHIFT);
        assert_eq!(
            h.frame(vec![press(Modifiers::CTRL | Modifiers::SHIFT)], &mut window)
                .sort,
            None,
            "the screens' own keys are left alone"
        );
        assert_eq!(
            h.frame(vec![press(alt)], &mut window).sort,
            Some(Sort::by(0))
        );
        let mut by_row = Windowed::new(1, 0, &rows, 10)
            .selection(Some(0))
            .sorted(Some(Sort::by(0)), None);
        assert_eq!(
            h.frame(vec![press(alt)], &mut by_row).sort,
            Some(Sort::by(2)),
            "the spacer is passed over"
        );
        assert_eq!(
            h.frame(vec![press(alt_shift)], &mut by_row).sort,
            Some(Sort::descending(0))
        );
    }

    #[test]
    fn a_list_sorted_whole_says_how_far_it_got_and_stops() {
        let rows = rows(10);
        let mut window = window(&rows, 10, 0).sorted(
            Some(Sort::by(2)),
            Some(Sorting::Loading {
                loaded: 1000,
                total: Some(5000),
            }),
        );
        let mut h = Harness::new();
        h.frame(vec![], &mut window);
        // The row after the ten: its Stop at its right.
        let row = h.row_at(10);
        // Stop sits after the text, at the left part of the row; find it by clicking along it.
        let mut stopped = false;
        for x in (40..400).step_by(8) {
            let at = Pos2::new(h.origin.x + x as f32, row.y);
            h.frame(vec![Event::PointerMoved(at), press(at, true)], &mut window);
            if h.frame(vec![press(at, false)], &mut window).stop_sorting {
                stopped = true;
                break;
            }
        }
        assert!(stopped, "Stop stops the sort");
    }

    #[test]
    fn a_click_selects_its_row() {
        let rows = rows(101);
        let mut window = window(&rows, 1000, 0);
        let mut h = Harness::new();
        h.frame(vec![], &mut window);
        let at = h.row_at(5);
        h.frame(vec![Event::PointerMoved(at), press(at, true)], &mut window);
        let answer = h.frame(vec![press(at, false)], &mut window);
        assert_eq!(answer.select, Some(5));
    }

    fn wheel(points: f32) -> Event {
        Event::MouseWheel {
            unit: MouseWheelUnit::Point,
            delta: vec2(0.0, -points),
            phase: TouchPhase::Move,
            source: MouseWheelSource::Wheel,
            modifiers: Modifiers::NONE,
        }
    }

    /// Scrolls down by `points` over row 3, and answers what the frames asked for.
    fn scrolled(
        h: &mut Harness,
        window: &mut Windowed<'_, usize>,
        points: f32,
    ) -> (Vec<usize>, Vec<usize>) {
        h.frame(vec![], window);
        let over = h.row_at(3);
        h.frame(vec![Event::PointerMoved(over)], window);
        let (mut selects, mut scrolls) = (Vec::new(), Vec::new());
        for events in [vec![wheel(points)], vec![], vec![], vec![], vec![]] {
            let answer = h.frame(events, window);
            selects.extend(answer.select);
            scrolls.extend(answer.load);
        }
        (selects, scrolls)
    }

    #[test]
    fn a_scroll_past_the_window_keeps_the_selection_and_asks_for_the_rows_in_view() {
        let rows = rows(20);
        let mut window = window(&rows, 1000, 0);
        let (selects, scrolls) = scrolled(&mut Harness::new(), &mut window, 620.0);
        assert!(selects.is_empty(), "a scroll doesn't select: {selects:?}");
        // Up to 620 points down, as far as egui's wheel has taken it: about rows 18 to 32 in view,
        // of 31 points each, the last of which leia's window is to reach.
        let last = *scrolls.last().expect("the rows in view are asked for");
        assert!(
            (25..=33).contains(&last),
            "the last row in view, not {last}"
        );
    }

    #[test]
    fn a_scroll_within_the_window_asks_for_nothing() {
        let rows = rows(101);
        let mut window = window(&rows, 1000, 0);
        let (selects, scrolls) = scrolled(&mut Harness::new(), &mut window, 620.0);
        assert!(selects.is_empty());
        assert!(scrolls.is_empty(), "{scrolls:?}");
    }

    #[test]
    fn the_loading_row_in_view_asks_for_the_next_page() {
        let rows = rows(20);
        let mut window = window(&rows, 20, 0).more(true);
        let (selects, scrolls) = scrolled(&mut Harness::new(), &mut window, 2000.0);
        assert!(selects.is_empty());
        assert_eq!(scrolls.last(), Some(&19));
    }

    /// The page's scroll after wheeling `points` down over a table of `n` rows, 300 high, at the
    /// top of a page taller than the screen.
    fn page_after_wheel(n: usize, points: f32) -> f32 {
        let ctx = egui::Context::default();
        theme::apply(&ctx, Theme::ZincDark, true);
        let rows = rows(n);
        let mut window = window(&rows, n, 0);
        let mut page = 0.0;
        let mut time = 0.0;
        let over = Pos2::new(100.0, 150.0);
        let mut events = vec![vec![Event::PointerMoved(over)]];
        events.extend((0..4).map(|_| vec![wheel(points)]));
        events.extend((0..20).map(|_| vec![]));
        for frame in events {
            time += 0.05;
            let input = RawInput {
                screen_rect: Some(Rect::from_min_size(Pos2::ZERO, vec2(600.0, 500.0))),
                time: Some(time),
                events: frame,
                ..RawInput::default()
            };
            let mut output = ctx.run_ui(input, |ui| {
                let shown = egui::ScrollArea::vertical().id_salt("page").show(ui, |ui| {
                    Table::new("t", &COLUMNS).height(Height::Fixed(300.0)).show(
                        ui,
                        &mut window,
                        &mut (),
                        |_, _, _, _| {},
                    );
                    ui.add_space(600.0);
                });
                page = shown.state.clamped_offset().y;
            });
            output.textures_delta.clear();
        }
        page
    }

    #[test]
    fn a_wheel_past_a_scrolling_tables_end_leaves_the_page_where_it_is() {
        assert_eq!(page_after_wheel(100, 4000.0), 0.0);
    }

    #[test]
    fn a_wheel_over_a_table_that_doesnt_scroll_scrolls_the_page() {
        assert!(page_after_wheel(3, 200.0) > 0.0);
    }

    #[test]
    fn a_click_on_a_cells_text_selects_its_row() {
        let rows = rows(101);
        let mut window = window(&rows, 1000, 0);
        let mut h = Harness::new();
        h.labels = true;
        h.frame(vec![], &mut window);
        let at = h.row_at(5);
        h.frame(vec![Event::PointerMoved(at), press(at, true)], &mut window);
        let answer = h.frame(vec![press(at, false)], &mut window);
        assert_eq!(answer.select, Some(5));
    }
}
