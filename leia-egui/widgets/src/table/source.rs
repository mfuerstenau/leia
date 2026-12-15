//! Where a table's rows come from, and what it tells its screen (leia's ADR 0169).
//!
//! A [`TableSource`] is read while the table draws: the rows in their shown order, the selection
//! and the sort. [`TableEvents`] are called once the table has drawn, so that a screen's events
//! may borrow what its source borrows from: a selection, a row activated, a sort asked for, and
//! the rows to load where the list was scrolled past what came (leia's ADR 0153).
//!
//! Two sources come with the table. [`Windowed`] is a window of a list that a session holds and
//! sorts (leia's ADR 0141), and [`WholeRows`] a list that came whole, which sorts itself, as a
//! list or as a tree, and keeps its sort in the table's memory.

use std::ops::Range;

use egui::{Context, Id};

use super::sort::{self, Sort, SortKey};

/// Where a list's sort stands while its source sorts it whole.
#[derive(Clone, Copy, Debug, PartialEq, Eq)]
pub enum Sorting<'a> {
    /// The list is loaded whole to be sorted: the rows loaded, of how many, if that is known.
    Loading { loaded: u64, total: Option<u64> },
    /// The list can't be sorted that way, and why: it keeps the order it had.
    Refused(&'a str),
}

/// The rows a table draws, in their shown order: a position is a row's place in it.
pub trait TableSource {
    type Row;

    /// Changes when the list is replaced by another; the scroll is kept per list.
    fn list(&self) -> i64;
    /// How many rows there are, loaded or not.
    fn size(&self) -> usize;
    /// The positions whose rows came; the others are drawn as placeholders.
    fn loaded(&self) -> Range<usize> {
        0..self.size()
    }
    /// The row at `position`, if it came.
    fn row(&self, position: usize) -> Option<&Self::Row>;
    /// The selected position.
    fn selected(&self) -> Option<usize>;
    /// More rows follow once the selection nears the end: a last row says they are loading.
    fn more(&self) -> bool {
        false
    }
    /// The sort the rows are shown in; its column's title has the arrow.
    fn sort(&self) -> Option<Sort>;
    /// Where the sort stands while the source sorts the list whole.
    fn sorting(&self) -> Option<Sorting<'_>> {
        None
    }
    /// The index of the row at `position` in the screen's data, which the events say.
    fn index(&self, position: usize) -> usize {
        position
    }
    /// Takes the frame's table: a source that sorts itself reads its sort from the table's memory.
    fn prepare(&mut self, _ctx: &Context, _table: Id) {}
    /// Sorts by `sort` itself, answering whether it did; if not, the events are asked to.
    fn sort_by(&mut self, _ctx: &Context, _table: Id, _sort: Sort) -> bool {
        false
    }
}

/// What a table tells its screen, once it has drawn. Every call has a default that does nothing.
pub trait TableEvents {
    /// Select the row of `index`: the session answers the window around it.
    fn select(&mut self, _index: usize) {}
    /// Enter or a double click (`double`) on the row of `index`: what the selection leads to.
    fn activate(&mut self, _index: usize, _double: bool) {}
    /// A titled column's header was clicked, or the keys asked: sort the list so.
    fn sort(&mut self, _sort: Sort) {}
    /// The list was scrolled past its window, or to the row that says more are loading: the last
    /// position in view, for the session to move the window to (leia's ADR 0153).
    fn load(&mut self, _last: usize) {}
    /// Stop the sort that loads the list whole.
    fn stop_sorting(&mut self) {}
}

/// A table nobody listens to.
impl TableEvents for () {}

/// What the table asked for in a frame, kept to be read afterwards: the events as fields.
#[derive(Default, Debug, PartialEq, Eq)]
pub struct TableResponse {
    pub select: Option<usize>,
    pub activate: Option<usize>,
    /// Whether a double click, not Enter, activated the row.
    pub double: bool,
    pub sort: Option<Sort>,
    pub load: Option<usize>,
    pub stop_sorting: bool,
}

impl TableEvents for TableResponse {
    fn select(&mut self, index: usize) {
        self.select = Some(index);
    }

    fn activate(&mut self, index: usize, double: bool) {
        self.activate = Some(index);
        self.double = double;
    }

    fn sort(&mut self, sort: Sort) {
        self.sort = Some(sort);
    }

    fn load(&mut self, last: usize) {
        self.load = Some(last);
    }

    fn stop_sorting(&mut self) {
        self.stop_sorting = true;
    }
}

/// A window of a list that a session holds and sorts (leia's ADR 0141): the rows from `offset`,
/// of `size` in all, in the session's order.
pub struct Windowed<'a, R> {
    pub list: i64,
    pub offset: usize,
    pub rows: &'a [R],
    pub size: usize,
    pub selected: Option<usize>,
    pub more: bool,
    pub sort: Option<Sort>,
    pub sorting: Option<Sorting<'a>>,
}

impl<'a, R> Windowed<'a, R> {
    /// The window of `rows` from `offset`, of `size` rows in all.
    pub fn new(list: i64, offset: usize, rows: &'a [R], size: usize) -> Self {
        Self {
            list,
            offset,
            rows,
            size: size.max(offset + rows.len()),
            selected: None,
            more: false,
            sort: None,
            sorting: None,
        }
    }

    /// `size` placeholders, for a list on its way.
    pub fn placeholders(size: usize) -> Self {
        Self {
            size,
            ..Self::new(0, 0, &[], 0)
        }
    }

    pub fn selection(mut self, selected: Option<usize>) -> Self {
        self.selected = selected;
        self
    }

    pub fn more(mut self, more: bool) -> Self {
        self.more = more;
        self
    }

    pub fn sorted(mut self, sort: Option<Sort>, sorting: Option<Sorting<'a>>) -> Self {
        self.sort = sort;
        self.sorting = sorting;
        self
    }
}

impl<R> TableSource for Windowed<'_, R> {
    type Row = R;

    fn list(&self) -> i64 {
        self.list
    }

    fn size(&self) -> usize {
        self.size
    }

    fn loaded(&self) -> Range<usize> {
        self.offset..self.offset + self.rows.len()
    }

    fn row(&self, position: usize) -> Option<&R> {
        position
            .checked_sub(self.offset)
            .and_then(|i| self.rows.get(i))
    }

    fn selected(&self) -> Option<usize> {
        self.selected
    }

    fn more(&self) -> bool {
        self.more
    }

    fn sort(&self) -> Option<Sort> {
        self.sort
    }

    fn sorting(&self) -> Option<Sorting<'_>> {
        self.sorting
    }
}

/// A row's key in a column: what [`WholeRows`] sorts by.
type Key<'a, R> = Box<dyn Fn(&'a R, usize) -> SortKey<'a> + 'a>;

/// A row's depth in a tree.
type Depth<'a, R> = Box<dyn Fn(&R) -> usize + 'a>;

/// A list that came whole and sorts itself, by the key of the column clicked; its sort is kept in
/// the table's memory, apart from the screen's state. The events say the rows' indexes in `rows`,
/// whatever the order shown, and so does [`selected`](Self::selected).
pub struct WholeRows<'a, R> {
    list: i64,
    rows: &'a [R],
    selected: Option<usize>,
    key: Key<'a, R>,
    /// Each row's depth, for a tree whose siblings sort under their parent.
    depth: Option<Depth<'a, R>>,
    /// The sort until the user chooses one.
    initial: Option<Sort>,
    sort: Option<Sort>,
    /// The rows' indexes in the order shown, and each index's position.
    shown: Vec<usize>,
    position: Vec<usize>,
}

impl<'a, R> WholeRows<'a, R> {
    /// `rows`, sortable by `key`, a row's key in a column.
    pub fn new(rows: &'a [R], key: impl Fn(&'a R, usize) -> SortKey<'a> + 'a) -> Self {
        Self {
            list: 0,
            rows,
            selected: None,
            key: Box::new(key),
            depth: None,
            initial: None,
            sort: None,
            shown: (0..rows.len()).collect(),
            position: (0..rows.len()).collect(),
        }
    }

    /// The list's id: a list replaced by another starts at the top.
    pub fn list(mut self, list: i64) -> Self {
        self.list = list;
        self
    }

    /// The selected row, by its index in the rows.
    pub fn selection(mut self, selected: Option<usize>) -> Self {
        self.selected = selected;
        self
    }

    /// The sort until the user chooses another.
    pub fn sorted_by(mut self, sort: Sort) -> Self {
        self.initial = Some(sort);
        self
    }

    /// The rows are a tree in pre-order, each with its depth: siblings sort under their parent.
    pub fn tree(mut self, depth: impl Fn(&R) -> usize + 'a) -> Self {
        self.depth = Some(Box::new(depth));
        self
    }

    /// The order shown: the rows' indexes in it.
    pub fn shown(&self) -> &[usize] {
        &self.shown
    }

    fn memory(table: Id) -> Id {
        table.with("leia-whole-rows-sort")
    }

    fn arrange(&mut self, sort: Option<Sort>) {
        self.sort = sort;
        self.shown = match sort {
            None => (0..self.rows.len()).collect(),
            Some(sort) => {
                let rows: &'a [R] = self.rows;
                let keys: Vec<SortKey<'a>> = rows
                    .iter()
                    .map(|row| (self.key)(row, sort.column))
                    .collect();
                match &self.depth {
                    Some(depth) => {
                        let depths: Vec<usize> = self.rows.iter().map(depth).collect();
                        sort::tree_order(&depths, &keys, sort.descending)
                    }
                    None => sort::order(&keys, sort.descending),
                }
            }
        };
        self.position = vec![0; self.rows.len()];
        for (at, &index) in self.shown.iter().enumerate() {
            self.position[index] = at;
        }
    }
}

/// A key that sorts each column by its cell's text, naturally: for a list whose columns are text,
/// from the same `texts` that its copy menu offers.
pub fn by_text<'a, R: 'a>(
    texts: impl Fn(&R) -> Vec<String> + 'a,
) -> impl Fn(&'a R, usize) -> SortKey<'a> + 'a {
    move |row, column| {
        let mut cells = texts(row);
        if column < cells.len() {
            SortKey::text(cells.swap_remove(column))
        } else {
            SortKey::None
        }
    }
}

impl<'a, R> TableSource for WholeRows<'a, R> {
    type Row = R;

    fn list(&self) -> i64 {
        self.list
    }

    fn size(&self) -> usize {
        self.rows.len()
    }

    fn row(&self, position: usize) -> Option<&R> {
        self.shown.get(position).map(|&i| &self.rows[i])
    }

    fn selected(&self) -> Option<usize> {
        self.selected.and_then(|i| self.position.get(i).copied())
    }

    fn sort(&self) -> Option<Sort> {
        self.sort
    }

    fn index(&self, position: usize) -> usize {
        self.shown.get(position).copied().unwrap_or(position)
    }

    fn prepare(&mut self, ctx: &Context, table: Id) {
        let chosen: Option<Option<Sort>> = ctx.data(|d| d.get_temp(Self::memory(table)));
        self.arrange(chosen.unwrap_or(self.initial));
    }

    fn sort_by(&mut self, ctx: &Context, table: Id, sort: Sort) -> bool {
        ctx.data_mut(|d| d.insert_temp(Self::memory(table), Some(sort)));
        self.arrange(Some(sort));
        true
    }
}

#[cfg(test)]
mod tests {
    use super::*;

    struct File {
        name: &'static str,
        size: u64,
    }

    const FILES: [File; 3] = [
        File {
            name: "b.txt",
            size: 30,
        },
        File {
            name: "a.txt",
            size: 100,
        },
        File {
            name: "c.txt",
            size: 2,
        },
    ];

    fn files() -> WholeRows<'static, File> {
        WholeRows::new(&FILES, |f: &File, column| match column {
            0 => SortKey::text(f.name),
            _ => SortKey::int(f.size),
        })
    }

    #[test]
    fn whole_rows_sort_themselves_and_say_the_rows_indexes() {
        let ctx = Context::default();
        let table = Id::unique("t");
        let mut rows = files().selection(Some(1));
        rows.prepare(&ctx, table);
        assert_eq!(rows.sort(), None);
        assert_eq!(rows.row(0).map(|f| f.name), Some("b.txt"));
        assert!(rows.sort_by(&ctx, table, Sort::by(0)));
        assert_eq!(rows.shown(), [1, 0, 2]);
        assert_eq!(rows.selected(), Some(0), "a.txt, selected, comes first");
        assert_eq!(rows.index(2), 2);
        assert!(rows.sort_by(&ctx, table, Sort::descending(1)));
        assert_eq!(rows.shown(), [1, 0, 2]);
        assert!(rows.sort_by(&ctx, table, Sort::by(1)));
        assert_eq!(rows.shown(), [2, 0, 1]);
        assert_eq!(rows.selected(), Some(2));
    }

    #[test]
    fn the_sort_chosen_outlives_the_frame_and_beats_the_initial_one() {
        let ctx = Context::default();
        let table = Id::unique("t");
        let mut first = files().sorted_by(Sort::by(0));
        first.prepare(&ctx, table);
        assert_eq!(first.shown(), [1, 0, 2]);
        first.sort_by(&ctx, table, Sort::by(1));
        let mut next = files().sorted_by(Sort::by(0));
        next.prepare(&ctx, table);
        assert_eq!(next.sort(), Some(Sort::by(1)));
        assert_eq!(next.shown(), [2, 0, 1]);
    }

    #[test]
    fn a_window_has_its_rows_from_its_offset() {
        let rows = [10, 11, 12];
        let window = Windowed::new(7, 100, &rows, 1000).selection(Some(101));
        assert_eq!(window.loaded(), 100..103);
        assert_eq!(window.row(101), Some(&11));
        assert_eq!(window.row(99), None);
        assert_eq!(window.row(103), None);
        assert_eq!(window.index(101), 101);
        assert_eq!(Windowed::<u8>::placeholders(8).size(), 8);
    }

    #[test]
    fn a_response_keeps_what_was_asked() {
        let mut r = TableResponse::default();
        r.select(3);
        r.activate(4, true);
        r.sort(Sort::by(1));
        r.load(99);
        assert_eq!(
            r,
            TableResponse {
                select: Some(3),
                activate: Some(4),
                double: true,
                sort: Some(Sort::by(1)),
                load: Some(99),
                stop_sorting: false,
            }
        );
    }
}
