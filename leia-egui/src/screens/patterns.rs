//! The test screen of the shared patterns (`--screen patterns [--pattern <name>]`): each pattern of
//! `design/src/patterns.py` drawn by the widgets of `crate::widgets`, with the frames' data and a
//! windowed list of its own, so that it can be screenshot beside its frame without an index. Not
//! in the sidebar; the title bar switches the patterns.

use std::time::{Duration, Instant};

use egui::{Align, Frame, Layout, Margin, Stroke, Ui, vec2};

use crate::{
    format::num,
    rpc::{Call, Method, Pending},
    screens::Nav,
    widgets::{
        browser::Browse,
        jobs::{self, Job},
        path::{PathField, PathLook},
    },
};
use leia_widgets::{
    alert::{self, Kind},
    dialog::Dialog,
    field::{self, TextField},
    icons, keys,
    output::{self, Lines, Output},
    popover::{self, FormAnswer},
    split,
    states::{self, Action},
    table::{
        Column, Height, RowState, Sort, SortKey, Sorting, Table, TableResponse, WholeRows, Width,
        Windowed,
    },
    theme::{self, Tone, Variant, c},
};

#[derive(Clone, Copy, Debug, PartialEq, Eq)]
pub enum Pattern {
    Table,
    Split,
    Jobs,
    Errors,
    States,
    Blocked,
    Dialog,
    Popover,
    Output,
    Browser,
    Remote,
}

impl Pattern {
    pub const ALL: [Pattern; 11] = [
        Pattern::Table,
        Pattern::Split,
        Pattern::Jobs,
        Pattern::Errors,
        Pattern::States,
        Pattern::Blocked,
        Pattern::Dialog,
        Pattern::Popover,
        Pattern::Output,
        Pattern::Browser,
        Pattern::Remote,
    ];

    pub fn slug(self) -> &'static str {
        match self {
            Pattern::Table => "table",
            Pattern::Split => "split",
            Pattern::Jobs => "jobs",
            Pattern::Errors => "errors",
            Pattern::States => "states",
            Pattern::Blocked => "blocked",
            Pattern::Dialog => "dialog",
            Pattern::Popover => "popover",
            Pattern::Output => "output",
            Pattern::Browser => "browser",
            Pattern::Remote => "remote",
        }
    }

    pub fn from_slug(slug: &str) -> Option<Pattern> {
        Pattern::ALL.into_iter().find(|p| p.slug() == slug)
    }

    fn title(self) -> &'static str {
        match self {
            Pattern::Table => "Table",
            Pattern::Split => "Split",
            Pattern::Jobs => "Jobs",
            Pattern::Errors => "Errors",
            Pattern::States => "States",
            Pattern::Blocked => "Blocked",
            Pattern::Dialog => "Dialog",
            Pattern::Popover => "Popover",
            Pattern::Output => "Output",
            Pattern::Browser => "Browser",
            Pattern::Remote => "Remote",
        }
    }

    /// The content's width, as the frame has it.
    pub fn width(self) -> f32 {
        match self {
            Pattern::Errors | Pattern::Remote => 720.0,
            _ => 967.0,
        }
    }
}

// --- A windowed list of its own ------------------------------------------------------------------

/// A term of the fake list, with its row.
#[derive(Clone, Debug, PartialEq)]
pub struct Term {
    pub row: usize,
    pub term: String,
    pub docs: u32,
    pub freq: u32,
}

/// The frames' terms of `body` around `lucky`, from row 2 083 on.
const FRAME_FIRST: usize = 2083;
const FRAME_TERMS: [(&str, u32, u32); 14] = [
    ("lucerne", 3, 3),
    ("lucid", 41, 48),
    ("lucidity", 6, 6),
    ("luck", 288, 351),
    ("luckier", 12, 12),
    ("luckily", 97, 99),
    ("luckless", 2, 2),
    ("lucky", 412, 1380),
    ("lucrative", 64, 71),
    ("lucre", 4, 4),
    ("ludicrous", 38, 40),
    ("luggage", 119, 156),
    ("lukewarm", 27, 29),
    ("lull", 33, 36),
];

/// The term of a row: the frames' around 2 083, else made up, in term order.
pub fn term(row: usize) -> Term {
    if let Some((term, docs, freq)) = row
        .checked_sub(FRAME_FIRST)
        .and_then(|k| FRAME_TERMS.get(k))
    {
        return Term {
            row,
            term: (*term).into(),
            docs: *docs,
            freq: *freq,
        };
    }
    const CONSONANTS: &[u8] = b"bcdfghklmnprstvz";
    const VOWELS: &[u8] = b"aeiou";
    let syllables = CONSONANTS.len() * VOWELS.len();
    // Three syllables, consonant first: a row's term sorts after the row before's.
    let mut k = row * (syllables * syllables * syllables) / TOTAL;
    let mut word = Vec::new();
    for _ in 0..3 {
        let s = k % syllables;
        k /= syllables;
        word.splice(
            0..0,
            [CONSONANTS[s / VOWELS.len()], VOWELS[s % VOWELS.len()]],
        );
    }
    let hash = (row as u64).wrapping_mul(0x9e37_79b9_7f4a_7c15) >> 40;
    let docs = 1 + (hash % 480) as u32;
    let freq = docs + (hash / 480 % u64::from(docs)) as u32;
    Term {
        row,
        term: String::from_utf8(word).unwrap_or_default(),
        docs,
        freq,
    }
}

/// A report of `REPORT` lines as a session keeps it (leia's ADR 0146 §6), in this process: a scroll
/// is answered after a while with the lines around its top, or around the end while following.
pub struct FakeReport {
    follow: bool,
    anchor: usize,
    /// Whether it answers at all; the far pane's never does, so that its placeholders stay.
    answers: bool,
    pending: Option<(usize, bool, Instant)>,
}

/// The fake report's length, and the lines its window carries on either side of the anchor.
const REPORT: usize = 145;
const REPORT_WINDOW: usize = 5;

impl FakeReport {
    pub fn new(follow: bool) -> Self {
        Self {
            follow,
            anchor: if follow { REPORT - 1 } else { 0 },
            answers: follow,
            pending: None,
        }
    }

    pub fn scroll(&mut self, top: usize, follow: bool) {
        if self.answers {
            self.pending = Some((top, follow, Instant::now() + DELAY));
        }
    }

    pub fn poll(&mut self, now: Instant) {
        if let Some((top, follow, due)) = self.pending
            && due <= now
        {
            self.pending = None;
            self.follow = follow;
            self.anchor = if follow { REPORT - 1 } else { top };
        }
    }

    pub fn busy(&self) -> bool {
        self.pending.is_some()
    }

    fn offset(&self) -> usize {
        self.anchor.saturating_sub(REPORT_WINDOW * 6)
    }

    /// The lines of the window, as `report` hands them on.
    pub fn lines(&self) -> Vec<(String, output::Tone)> {
        (self.offset()..(self.anchor + REPORT_WINDOW * 6 + 1).min(REPORT))
            .map(report_line)
            .collect()
    }

    pub fn report<'a>(&self, lines: &'a [(&'a str, output::Tone)]) -> Lines<'a> {
        Lines {
            list: 1,
            count: REPORT,
            widest: 120,
            follow: self.follow,
            offset: self.offset(),
            lines,
        }
    }
}

/// A line of the fake report: a check of five indexes, each of a segment, one of them broken.
fn report_line(i: usize) -> (String, output::Tone) {
    const SEGMENT: [&str; 12] = [
        "1 of 1: name=_0 maxDoc=3",
        "    version=10.6.0",
        "    codec=Lucene104",
        "    compound=true",
        "    test: open reader.........OK [took 0.004 sec]",
        "    test: check integrity.....OK [took 0.001 sec]",
        "    test: check live docs.....OK [took 0.000 sec]",
        "    test: field infos.........OK [33 fields] [took 0.000 sec]",
        "    test: terms, freq, prox...OK [2549 terms; 12696 terms/docs pairs] [took 0.057 sec]",
        "",
        "No problems were detected with this index.",
        "",
    ];
    let k = i % 29;
    let index = i / 29 + 1;
    let line = match k {
        0 => format!("Checking index {index} of 5: /data/indexes/index-{index}"),
        1 => "Checking with Lucene 10.6.0, 20 threads".to_owned(),
        2 => "0.00% total deletions; 3 documents; 0 deletions".to_owned(),
        3..=14 => SEGMENT[k - 3].to_owned(),
        _ => format!("    diagnostics = {{source=flush, lucene.version=10.6.0, line={i}}}"),
    };
    let tone = if index == 2 && k == 7 {
        output::Tone::Error
    } else if index == 2 && k == 8 {
        output::Tone::Warning
    } else {
        output::Tone::Plain
    };
    let line = match tone {
        output::Tone::Error => "    test: open reader.........FAILED".to_owned(),
        output::Tone::Warning => {
            "    WARNING: exorciseIndex() would remove reference to this segment".to_owned()
        }
        output::Tone::Plain => line,
    };
    (line, tone)
}

/// The rows of the fake list.
const TOTAL: usize = 5000;
/// How long the fake session takes to answer.
const DELAY: Duration = Duration::from_millis(250);

/// A windowed list as a screen session keeps it (leia's ADR 0141), in this process: a selection is
/// answered after a while with the rows around it, and the rows loaded grow as it nears their end.
pub struct FakeTerms {
    list: i64,
    window: usize,
    loaded: usize,
    offset: usize,
    rows: Vec<Term>,
    selected: Option<usize>,
    /// The row asked for, whether it is a selection or a scroll, and when it is answered.
    pending: Option<(usize, bool, Instant)>,
    /// The sort asked for, and the rows by position once it is done.
    sort: Option<Sort>,
    order: Option<Vec<usize>>,
    /// While the list loads whole to be sorted: when the next rows come.
    sorting: Option<Instant>,
}

impl FakeTerms {
    /// The list with `loaded` rows, `selected` answered.
    pub fn new(loaded: usize, selected: usize) -> Self {
        let window = 100;
        let offset = selected.saturating_sub(window);
        Self {
            list: 1,
            window,
            loaded,
            offset,
            rows: (offset..(selected + window + 1).min(loaded))
                .map(term)
                .collect(),
            selected: Some(selected),
            pending: None,
            sort: None,
            order: None,
            sorting: None,
        }
    }

    /// A list whose selection has moved to `selected`, while the rows came for another one, from
    /// `offset` on.
    pub fn waiting(loaded: usize, selected: usize, offset: usize) -> Self {
        let mut terms = Self::new(loaded, offset);
        terms.offset = offset;
        terms.rows = (offset..(offset + 200).min(loaded)).map(term).collect();
        terms.selected = Some(selected);
        terms
    }

    pub fn select(&mut self, row: usize) {
        self.pending = Some((row, true, Instant::now() + DELAY));
    }

    /// The rows in view reach to `row`, past the slice: the slice moves there, the selection stays
    /// (ADR 0153).
    pub fn scroll(&mut self, row: usize) {
        self.pending = Some((row, false, Instant::now() + DELAY));
    }

    /// Stops a sort that loads the list: it keeps its order.
    pub fn stop_sort(&mut self) {
        if self.sorting.take().is_some() {
            self.sort = self.order.as_ref().and(self.sort);
        }
    }

    /// What a table asked of the list.
    pub fn answer_table(&mut self, answer: &TableResponse) {
        if let Some(row) = answer.select {
            self.select(row);
        }
        if let Some(row) = answer.load {
            self.scroll(row);
        }
        if let Some(sort) = answer.sort {
            self.sort(sort);
        }
        if answer.stop_sorting {
            self.stop_sort();
        }
    }

    /// Sorts the list as a title or the keys ask: leia's client loads it whole first, a page at a
    /// time, then orders it (ADR 0170); the selection stays on its term.
    pub fn sort(&mut self, sort: Sort) {
        self.sort = Some(sort);
        self.sorting = Some(Instant::now() + DELAY);
    }

    /// The term at `position` in the order shown.
    fn natural(&self, position: usize) -> usize {
        self.order
            .as_ref()
            .and_then(|order| order.get(position).copied())
            .unwrap_or(position)
    }

    /// Seeks the first term from `prefix` on: another list, in term order.
    pub fn seek(&mut self, prefix: &str) {
        self.sort = None;
        self.order = None;
        self.sorting = None;
        let at = (0..TOTAL).collect::<Vec<_>>();
        let row = at.partition_point(|r| term(*r).term.as_str() < prefix);
        self.list += 1;
        self.loaded = self.loaded.max((row + 1).min(TOTAL));
        self.select(row.min(TOTAL - 1));
    }

    /// Takes the answer that is due; answers whether one was.
    pub fn poll(&mut self, now: Instant) -> bool {
        if let Some(due) = self.sorting
            && due <= now
        {
            self.loaded = (self.loaded + 1600).min(TOTAL);
            if self.loaded < TOTAL {
                self.sorting = Some(now + DELAY);
            } else {
                self.order_rows();
            }
            return true;
        }
        match self.pending {
            Some((row, select, due)) if due <= now => {
                self.pending = None;
                self.answer(row, select);
                true
            }
            _ => false,
        }
    }

    pub fn busy(&self) -> bool {
        self.pending.is_some() || self.sorting.is_some()
    }

    /// The list loaded whole: ordered by the sort, the selection on its term.
    fn order_rows(&mut self) {
        self.sorting = None;
        let selected = self.selected.map(|s| self.natural(s));
        let Some(sort) = self.sort else {
            return;
        };
        let terms: Vec<Term> = (0..TOTAL).map(term).collect();
        let keys: Vec<SortKey<'_>> = terms
            .iter()
            .map(|t| match sort.column {
                0 => SortKey::int(t.row),
                1 => SortKey::text(t.term.as_str()),
                2 => SortKey::int(t.docs),
                _ => SortKey::int(t.freq),
            })
            .collect();
        let order = leia_widgets::table::sort::order(&keys, sort.descending);
        self.selected = selected.and_then(|n| order.iter().position(|&i| i == n));
        self.order = Some(order);
        self.answer(self.selected.unwrap_or(0), true);
    }

    fn answer(&mut self, row: usize, select: bool) {
        let row = row.min(TOTAL - 1);
        while self.loaded < TOTAL && row + self.window >= self.loaded {
            self.loaded = (self.loaded + 100).min(TOTAL);
        }
        let row = row.min(self.loaded - 1);
        self.offset = row.saturating_sub(self.window);
        let end = (row + self.window + 1).min(self.loaded);
        self.rows = (self.offset..end).map(|p| term(self.natural(p))).collect();
        if select {
            self.selected = Some(row);
        }
    }

    pub fn window(&self) -> Windowed<'_, Term> {
        let sorting = self.sorting.map(|_| Sorting::Loading {
            loaded: self.loaded as u64,
            total: Some(TOTAL as u64),
        });
        Windowed::new(self.list, self.offset, &self.rows, self.loaded)
            .selection(self.selected)
            .more(self.loaded < TOTAL && sorting.is_none())
            .sorted(if sorting.is_some() { None } else { self.sort }, sorting)
    }

    pub fn selected(&self) -> Option<Term> {
        self.selected.map(|s| term(self.natural(s)))
    }
}

// --- The screen ----------------------------------------------------------------------------------

/// The settings of the Parser form, as the popover pattern edits them.
#[derive(Clone, Default)]
struct Parser {
    field: usize,
    and: bool,
    slop: String,
    wildcard: bool,
}

pub struct PatternsScreen {
    pub pattern: Pattern,
    terms: FakeTerms,
    past: FakeTerms,
    following: FakeReport,
    far: FakeReport,
    seek: String,
    field: usize,
    postings: Option<usize>,
    running: Vec<Job>,
    inline: Vec<Job>,
    query: String,
    search: String,
    mode: usize,
    parser: Parser,
    draft: Parser,
    dialog: bool,
    /// What `--pattern` opens at the start, once: the jobs' or the Parser's popover.
    open_once: bool,
    /// The pattern whose table got the focus.
    focused: Option<Pattern>,
    /// The path line of the browser's page, and its browser.
    path: PathField,
    /// The remote page's form, and ssh's questions asked so far: the host's key, then a password.
    remote_form: crate::remote::connector::Form,
    remote_input: crate::screens::remote::Input,
    remote_asked: u64,
    remote_since: Instant,
}

const FIELDS: [&str; 3] = ["body", "title", "tags"];
const MODES: [&str; 5] = ["Query", "Term", "Doc values", "Like", "Nearest"];

fn running_jobs() -> Vec<Job> {
    let job = |label: &str, fraction, detail: &str, place| Job {
        label: label.into(),
        fraction,
        detail: detail.into(),
        place: Some(place),
        link: None,
        failed: false,
        done: false,
    };
    vec![
        job(
            "Counting the terms of body",
            Some(0.62),
            "62 %",
            Nav::Overview,
        ),
        job(
            "Scanning the stored fields",
            None,
            "18 of 42 segments",
            Nav::Overview,
        ),
        job(
            "Exporting the terms of body",
            None,
            "1,204,553 terms",
            Nav::Terms,
        ),
        job(
            "Installing lucene9",
            Some(0.44),
            "6.2 of 14.1 MB",
            Nav::Runtimes,
        ),
    ]
}

impl PatternsScreen {
    pub fn new(pattern: Option<Pattern>) -> Self {
        let mut inline = running_jobs();
        inline.truncate(2);
        inline[0].detail = "62 % · queued: title, tags".into();
        let parser = Parser {
            slop: "0".into(),
            ..Parser::default()
        };
        Self {
            pattern: pattern.unwrap_or(Pattern::Table),
            terms: FakeTerms::new(2097, 2090),
            following: FakeReport::new(true),
            far: FakeReport::new(false),
            past: FakeTerms::waiting(2097, 1987, 1990),
            seek: String::new(),
            field: 0,
            postings: Some(2),
            running: running_jobs(),
            inline,
            query: "title:(foo".into(),
            search: "lucky OR luck*".into(),
            mode: 0,
            draft: parser.clone(),
            parser,
            dialog: true,
            open_once: pattern.is_some(),
            focused: None,
            path: PathField::new("pattern-path"),
            remote_form: crate::remote::connector::Form {
                destination: "ana@index-host".into(),
                command: "~/leia/leia".into(),
                key: crate::remote::connector::key_field("~/.ssh/index_ed25519"),
                verbose: true,
                problem: None,
            },
            remote_input: crate::screens::remote::Input::default(),
            remote_asked: 1,
            remote_since: Instant::now(),
        }
    }

    pub fn poll(&mut self) {
        let now = Instant::now();
        self.terms.poll(now);
        self.past.poll(now);
        self.following.poll(now);
    }

    pub fn busy(&self) -> bool {
        self.terms.busy() || self.past.busy() || self.following.busy()
    }

    /// The title bar's part: the patterns to switch between, and the jobs' indicator.
    pub fn actions(&mut self, ui: &mut Ui) -> Option<Nav> {
        let titles: Vec<&str> = Pattern::ALL.iter().map(|p| p.title()).collect();
        let at = Pattern::ALL
            .iter()
            .position(|p| *p == self.pattern)
            .unwrap_or(0);
        let chosen = if theme::compact(ui) {
            field::select(ui, "pattern", 130.0, titles[at], &titles)
        } else {
            theme::segmented(ui, &titles, at)
        };
        if let Some(i) = chosen {
            self.go(Pattern::ALL[i]);
        }
        if self.pattern != Pattern::Jobs {
            return None;
        }
        let open = std::mem::take(&mut self.open_once);
        let action = jobs::jobs_indicator(ui, &self.running, open);
        if let Some(i) = action.cancel {
            self.running.remove(i);
        }
        action.go
    }

    fn go(&mut self, pattern: Pattern) {
        self.pattern = pattern;
        self.focused = None;
        self.dialog = pattern == Pattern::Dialog;
    }

    pub fn ui(&mut self, ui: &mut Ui) -> Option<Nav> {
        match self.pattern {
            Pattern::Table | Pattern::Dialog => self.table_page(ui),
            Pattern::Split => self.split_page(ui),
            Pattern::Jobs => self.jobs_page(ui),
            Pattern::Errors => return self.errors_page(ui),
            Pattern::States => self.states_page(ui),
            Pattern::Blocked => return self.blocked_page(ui),
            Pattern::Popover => self.popover_page(ui),
            Pattern::Output => self.output_page(ui),
            Pattern::Browser => self.browser_page(ui),
            Pattern::Remote => self.remote_page(ui),
        }
        None
    }

    /// Gives a page's main table the focus, once, as the frames draw it.
    fn focus_once(&mut self, ui: &Ui, table: egui::Id) {
        if self.focused != Some(self.pattern) {
            self.focused = Some(self.pattern);
            ui.memory_mut(|m| m.request_focus(table));
            keys::show_focus(ui.ctx());
        }
    }

    // --- Table, and the dialog over it ---------------------------------------------------------
    /// A report as a window of lines (ADR 0146 §6): following its end on the left; on the right
    /// dragged far up, its lines placeholders, as the fake there never answers.
    fn output_page(&mut self, ui: &mut Ui) {
        theme::page_header(
            ui,
            "Output",
            "A long report as a window of lines around an anchor, scrolled by the screen.",
        );
        let half = (ui.available_width() - 24.0) / 2.0;
        ui.horizontal_top(|ui| {
            ui.spacing_mut().item_spacing.x = 24.0;
            ui.vertical(|ui| {
                ui.set_width(half);
                ui.spacing_mut().item_spacing.y = 10.0;
                let owned = self.following.lines();
                let lines: Vec<(&str, output::Tone)> =
                    owned.iter().map(|(t, k)| (t.as_str(), *k)).collect();
                let pane = Output::new("patterns-following", "Output").height(520.0);
                self.focus_once(ui, pane.id());
                if let Some((top, follow)) = pane.show(ui, &self.following.report(&lines)).scroll {
                    self.following.scroll(top, follow);
                }
                caption(
                    ui,
                    "Following: each new line scrolls the pane; scrolling up stops it, Follow or \
                     the end starts it again.",
                );
            });
            ui.vertical(|ui| {
                ui.set_width(half);
                ui.spacing_mut().item_spacing.y = 10.0;
                let owned = self.far.lines();
                let lines: Vec<(&str, output::Tone)> =
                    owned.iter().map(|(t, k)| (t.as_str(), *k)).collect();
                Output::new("patterns-far", "Output")
                    .height(520.0)
                    .start_at(60)
                    .show(ui, &self.far.report(&lines));
                caption(
                    ui,
                    "Dragged to line 61: the window the view carries reaches only so far, and the \
                     rest come once leia sends the lines around the new top.",
                );
            });
        });
    }

    fn table_page(&mut self, ui: &mut Ui) {
        let tr = &crate::words::tr(ui.ctx());
        theme::page_header(
            ui,
            "Terms",
            "The terms of a field in term order, as a window around the selection.",
        );
        let width = ui.available_width();
        let left = (width - 24.0) * 0.594;
        let right = width - 24.0 - left;
        ui.horizontal_top(|ui| {
            ui.spacing_mut().item_spacing.x = 24.0;
            ui.vertical(|ui| {
                ui.set_width(left);
                ui.spacing_mut().item_spacing.y = 10.0;
                self.seek_line(ui, left);
                let table = Table::new("terms", &TERM_COLUMNS).height(Height::Fixed(520.0));
                self.focus_once(ui, table.id());
                let answer = table.collect(ui, &mut self.terms.window(), term_cell);
                self.terms.answer_table(&answer);
                let w = self.terms.window();
                let more = if w.more { "more below" } else { "the end" };
                caption(
                    ui,
                    &format!(
                        "Row {} · {} loaded · {more}",
                        num(tr, w.selected.unwrap_or(0)),
                        num(tr, w.size)
                    ),
                );
            });
            ui.vertical(|ui| {
                ui.set_width(right);
                ui.spacing_mut().item_spacing.y = 10.0;
                theme::row(ui, 34.0, |ui| {
                    theme::label(ui, "Scrolled above the slice", 13.0, c().fg, true)
                });
                let answer = Table::new("terms/past", &TERM_COLUMNS)
                    .height(Height::Fixed(520.0))
                    .collect(ui, &mut self.past.window(), term_cell);
                self.past.answer_table(&answer);
                caption(
                    ui,
                    "The rows outside the slice wait as placeholders until leia sends the rows \
                     scrolled to. The selection stays where it was.",
                );
            });
        });
        if self.pattern == Pattern::Dialog {
            self.dialog(ui);
        }
    }

    fn seek_line(&mut self, ui: &mut Ui, width: f32) {
        ui.horizontal(|ui| {
            ui.spacing_mut().item_spacing.x = 8.0;
            let select_width = 112.0;
            let response = TextField::new("seek", &mut self.seek)
                .hint("Seek a term…")
                .lead(icons::SEARCH)
                .width(width - select_width - 8.0)
                .show(ui);
            if response.lost_focus() && ui.input(|i| i.key_pressed(egui::Key::Enter)) {
                self.terms.seek(self.seek.trim());
            }
            if let Some(i) = field::select(ui, "field", select_width, FIELDS[self.field], &FIELDS) {
                self.field = i;
            }
        });
    }

    fn dialog(&mut self, ui: &mut Ui) {
        if !self.dialog {
            ui.horizontal(|ui| {
                if theme::small_button(ui, "Ask again", Variant::Outline).clicked() {
                    self.dialog = true;
                }
            });
            return;
        }
        const ACTIONS: [Action<'static>; 2] = [
            ("Cancel", Variant::Outline),
            ("Replace", Variant::Destructive),
        ];
        let answer = Dialog::new(
            "replace",
            "Replace body.txt?",
            "~/exports/body.txt already exists: 48.2 MB, written today at 09:14. The export of \
             the terms of body writes it anew.",
        )
        .width(440.0)
        .actions(&ACTIONS, 0, 0)
        .show(ui.ctx(), |_| {});
        if answer.action.is_some() || answer.escaped {
            self.dialog = false;
        }
    }

    // --- Browser -------------------------------------------------------------------------------
    /// The path browser (ADR 0156) over a made-up home, opened at the start: a file to write.
    fn browser_page(&mut self, ui: &mut Ui) {
        theme::page_header(ui, "Export", "The terms of body to a file.");
        if std::mem::take(&mut self.open_once) {
            self.path.set("~/exports/body.txt");
            self.path.browse(&MadeUp, Browse::Save);
        }
        let look = PathLook {
            hint: "~/exports/terms.txt",
            lead: Some(icons::FILE_DOWN),
            pick: Some((Browse::Save, "Export to")),
            ..PathLook::default()
        };
        self.path.show(ui, &MadeUp, look);
    }

    // --- Remote --------------------------------------------------------------------------------
    /// The Remote place connecting, with ssh's lines, and ssh's questions as dialogs: the host's
    /// key to trust, then a password.
    fn remote_page(&mut self, ui: &mut Ui) {
        use crate::remote::{askpass, endpoint::RemoteTarget};
        use crate::screens::remote as screen;
        theme::page_header(
            ui,
            "Remote",
            "leia on another machine, over the system's ssh: leia-gui then shows that machine's \
             indexes, paths and runtimes.",
        );
        let target = RemoteTarget::new("ana@index-host", "~/leia/leia", true);
        let lines = [
            "connecting: /usr/bin/ssh -T -x -o ServerAliveInterval=15 -v -- ana@index-host '~/leia/leia --rpc'"
                .to_owned(),
            "debug1: Connecting to index-host [10.0.0.7] port 22.".to_owned(),
            "debug1: Connection established.".to_owned(),
            "ssh asks to trust the host's key".to_owned(),
        ];
        let status = screen::Status::Connecting {
            target: &target,
            seconds: self.remote_since.elapsed().as_secs().min(4),
            asking: self.remote_asked <= 2,
        };
        theme::card(ui, |ui| {
            screen::form_view(ui, &mut self.remote_form, &[], status, &lines, true);
        });
        let prompt = match self.remote_asked {
            1 => askpass::Prompt {
                id: 1,
                kind: askpass::Kind::HostKey,
                text: "The authenticity of host 'index-host (10.0.0.7)' can't be established.\n\
                       ED25519 key fingerprint is SHA256:3dpVNkFp0hBRfSvvL5HuUUprIMsY7jZFfKVKiq0vLIM.\n\
                       This key is not known by any other names.\n\
                       Are you sure you want to continue connecting (yes/no/[fingerprint])?"
                    .into(),
            },
            2 => askpass::Prompt {
                id: 2,
                kind: askpass::Kind::Secret,
                text: "ana@index-host's password:".into(),
            },
            _ => return,
        };
        if screen::prompt_dialog(ui.ctx(), "ana@index-host", &prompt, &mut self.remote_input)
            .is_some()
        {
            self.remote_asked += 1;
        }
    }

    // --- Split ---------------------------------------------------------------------------------
    fn split_page(&mut self, ui: &mut Ui) {
        let tr = &crate::words::tr(ui.ctx());
        if !theme::compact(ui) {
            theme::page_header(
                ui,
                "Terms",
                "A list and the details of its selection; the divider moves the split.",
            );
        }
        let compact = theme::compact(ui);
        let terms = &self.terms;
        let selected = terms.selected().unwrap_or_else(|| term(0));
        let seek = &mut self.seek;
        let field = &mut self.field;
        let postings = &mut self.postings;
        let mut table_id = None;
        let (answer, ()) = split::split(
            ui,
            "terms",
            340.0,
            240.0,
            |ui| {
                ui.spacing_mut().item_spacing.y = 10.0;
                let width = ui.available_width();
                ui.horizontal(|ui| {
                    ui.spacing_mut().item_spacing.x = 8.0;
                    TextField::new("split-seek", seek)
                        .hint("Seek a term…")
                        .lead(icons::SEARCH)
                        .width(width - 120.0)
                        .show(ui);
                    if let Some(i) =
                        field::select(ui, "split-field", 112.0, FIELDS[*field], &FIELDS)
                    {
                        *field = i;
                    }
                });
                let table = Table::new("split-terms", &SHORT_TERM_COLUMNS)
                    .height(Height::Fixed(if compact { 230.0 } else { 560.0 }));
                table_id = Some(table.id());
                // Without the # column: its sorts are the list's, a column on.
                let mut window = terms.window();
                window.sort = window.sort.map(|s| Sort {
                    column: s.column.saturating_sub(1),
                    ..s
                });
                let mut answer = table.collect(ui, &mut window, short_term_cell);
                answer.sort = answer.sort.map(|s| Sort {
                    column: s.column + 1,
                    ..s
                });
                answer
            },
            |ui| {
                ui.spacing_mut().item_spacing.y = 12.0;
                theme::row(ui, 40.0, |ui| {
                    ui.vertical(|ui| {
                        ui.spacing_mut().item_spacing.y = 2.0;
                        theme::label(ui, &selected.term, 16.0, c().fg, true);
                        theme::label(
                            ui,
                            format!(
                                "body · {} documents · {} occurrences",
                                num(tr, selected.docs as usize),
                                num(tr, selected.freq as usize)
                            ),
                            12.0,
                            c().muted_fg,
                            false,
                        );
                    });
                    ui.with_layout(Layout::right_to_left(Align::Center), |ui| {
                        theme::small_button(ui, "Search", Variant::Outline);
                    });
                });
                let mut rows =
                    WholeRows::new(&POSTINGS, |posting: &Posting, column| match column {
                        0 => SortKey::int(posting.doc),
                        1 => SortKey::int(posting.freq),
                        _ => SortKey::text(posting.positions),
                    })
                    .selection(*postings);
                let answer =
                    Table::new("postings", &POSTING_COLUMNS).collect(ui, &mut rows, posting_cell);
                if let Some(row) = answer.select {
                    *postings = Some(row);
                }
            },
        );
        self.terms.answer_table(&answer);
        if let Some(id) = table_id {
            self.focus_once(ui, id);
        }
    }

    // --- Running work ---------------------------------------------------------------------------
    fn jobs_page(&mut self, ui: &mut Ui) {
        theme::page_header(
            ui,
            "Overview",
            "demo · 184 220 documents · 42 segments · Lucene 10.3.1",
        );
        if !self.inline.is_empty() {
            let mut cancel = None;
            Frame::new()
                .fill(c().card)
                .stroke(Stroke::new(1.0, c().border))
                .corner_radius(8)
                .inner_margin(Margin::same(18))
                .show(ui, |ui| {
                    ui.set_width(ui.available_width());
                    ui.spacing_mut().item_spacing.y = 14.0;
                    for (i, job) in self.inline.iter().enumerate() {
                        if i > 0 {
                            theme::rule(ui);
                        }
                        if jobs::job_row(ui, job, &[("Cancel", Variant::Ghost)]).is_some() {
                            cancel = Some(i);
                        }
                    }
                });
            if let Some(i) = cancel {
                self.inline.remove(i);
            }
        }
        Table::new("fields", &FIELD_COLUMNS)
            .row_height(35.0)
            .static_rows()
            .show(
                ui,
                &mut WholeRows::new(
                    &OVERVIEW_FIELDS,
                    |field: &OverviewField, column| match column {
                        0 => SortKey::text(field.name),
                        1 => SortKey::text(field.kind),
                        _ => SortKey::text(field.terms),
                    },
                ),
                &mut (),
                field_cell,
            );
    }

    // --- Errors ---------------------------------------------------------------------------------
    fn errors_page(&mut self, ui: &mut Ui) -> Option<Nav> {
        let mut nav = None;
        theme::page_header(
            ui,
            "Errors and hints",
            "Each failure says what happened and what to do about it.",
        );
        section(
            ui,
            "An expected failure",
            "Its reason, and the actions that help (MISSING_RUNTIME)",
            |ui| {
                let actions = [
                    ("Open without a reader", Variant::Outline),
                    ("Install runtimes", Variant::Ghost),
                ];
                if alert::alert(
                    ui,
                    Kind::Error,
                    "No runtime reads this index",
                    "It was written by Lucene 8.11, which the runtime lucene9 reads, and lucene9 \
                     isn't installed.",
                    &actions,
                ) == Some(1)
                {
                    nav = Some(Nav::Runtimes);
                }
            },
        );
        section(
            ui,
            "A value refused",
            "At the field it belongs to (INVALID_QUERY)",
            |ui| {
                ui.spacing_mut().item_spacing.y = 8.0;
                theme::label(ui, "Query", 13.0, c().fg, true);
                let refused = self.query == "title:(foo";
                TextField::new("query", &mut self.query)
                    .lead(icons::SEARCH)
                    .error(refused)
                    .show(ui);
                if refused {
                    alert::field_error(
                        ui,
                        "Cannot parse 'title:(foo': Encountered \"<EOF>\" at column 10.",
                    );
                }
            },
        );
        section(
            ui,
            "A job that failed",
            "Where it ran, with what to do next",
            |ui| {
                let failed = Job {
                    label: "Counting the terms of body".into(),
                    fraction: Some(1.0),
                    detail: "Failed: read past EOF in _4.tim".into(),
                    place: Some(Nav::Overview),
                    link: None,
                    failed: true,
                    done: false,
                };
                if jobs::job_row(
                    ui,
                    &failed,
                    &[("Retry", Variant::Outline), ("Show log", Variant::Ghost)],
                ) == Some(1)
                {
                    nav = Some(Nav::Log);
                }
            },
        );
        section(
            ui,
            "An unexpected failure",
            "Not the user's to fix: what to report, and where to look",
            |ui| {
                if alert::alert(
                    ui,
                    Kind::Neutral,
                    "leia stopped answering",
                    "The call getPostings got no answer: leia's process ended with exit status 1. \
                     The log says why.",
                    &[
                        ("Copy details", Variant::Outline),
                        ("Open the log", Variant::Ghost),
                    ],
                ) == Some(1)
                {
                    nav = Some(Nav::Log);
                }
            },
        );
        nav
    }

    // --- States ---------------------------------------------------------------------------------
    fn states_page(&mut self, ui: &mut Ui) {
        theme::page_header(
            ui,
            "States",
            "A list with nothing in it, a list on its way, and a place that can't be entered yet.",
        );
        let half = (ui.available_width() - 24.0) / 2.0;
        ui.horizontal_top(|ui| {
            ui.spacing_mut().item_spacing.x = 24.0;
            state_card(ui, half, "Empty", true, |ui| {
                ui.add_space(64.0);
                states::empty_state(
                    ui,
                    icons::INBOX,
                    "No terms",
                    "body has no postings: it stores values only.",
                    &[],
                );
            });
            state_card(ui, half, "Loading", false, |ui| {
                ui.add_space(4.0);
                let mut loading = Windowed::<Term>::placeholders(5);
                Table::new("loading", &LOADING_COLUMNS)
                    .row_height(33.0)
                    .static_rows()
                    .show(ui, &mut loading, &mut (), |_, _, _, _| {});
            });
        });
        theme::section_title(
            ui,
            "Why a place is disabled",
            "What it lacks, and the action that helps where one does (SH-2)",
        );
        let reasons: [(&str, &str, &str, &[Action<'_>]); 4] = [
            (
                icons::FOLDER_OPEN,
                "No index open",
                "Open one to see its terms, documents and search.",
                &[("Open an index", Variant::Outline)],
            ),
            (
                icons::LOCK,
                "Needs a reader",
                "demo opened without one: only its commits and the check work.",
                &[("Reopen with a reader", Variant::Outline)],
            ),
            (
                icons::PACKAGE,
                "Needs the runtime lucene9",
                "It reads indexes of Lucene 8.x, such as demo.",
                &[("Install lucene9", Variant::Outline)],
            ),
            (
                icons::BAN,
                "This field has no points",
                "price holds doc values only, so it has no BKD tree.",
                &[],
            ),
        ];
        for pair in reasons.chunks(2) {
            ui.horizontal_top(|ui| {
                ui.spacing_mut().item_spacing.x = 24.0;
                for (glyph, title, body, actions) in pair {
                    ui.vertical(|ui| {
                        ui.set_width(half);
                        states::reason_card(ui, glyph, title, body, actions);
                    });
                }
            });
        }
    }

    fn blocked_page(&mut self, ui: &mut Ui) -> Option<Nav> {
        ui.add_space(180.0);
        let answer = states::empty_state(
            ui,
            icons::LOCK,
            "Terms need a reader",
            "demo was written by Lucene 8.11, which the runtime lucene9 reads, and lucene9 isn't \
             installed. It opened without a reader: its commits and the check work.",
            &[
                ("Install runtimes", Variant::Primary),
                ("Reopen with a reader", Variant::Outline),
            ],
        );
        (answer == Some(0)).then_some(Nav::Runtimes)
    }

    // --- A popup form ----------------------------------------------------------------------------
    fn popover_page(&mut self, ui: &mut Ui) {
        theme::page_header(ui, "Search", "demo · body");
        ui.horizontal(|ui| {
            ui.spacing_mut().item_spacing.x = 12.0;
            if let Some(mode) = theme::segmented(ui, &MODES, self.mode) {
                self.mode = mode;
            }
            TextField::new("search", &mut self.search)
                .lead(icons::SEARCH)
                .show(ui);
        });
        let open = std::mem::take(&mut self.open_once);
        theme::row(ui, 32.0, |ui| {
            ui.spacing_mut().item_spacing.x = 8.0;
            let parser = popover::popover_button(ui, "Parser");
            let draft = &mut self.draft;
            match popover::popover_form(
                ui,
                &parser,
                "Parser",
                "How the query line is read.",
                380.0,
                open,
                |ui| parser_rows(ui, draft),
            ) {
                Some(FormAnswer::Apply) => self.parser = self.draft.clone(),
                Some(FormAnswer::Cancel) => self.draft = self.parser.clone(),
                None => {}
            }
            for (name, description) in [
                ("Scoring", "How the hits are scored and sorted."),
                ("Fields", "The stored fields each hit shows."),
                ("Analyzer", "How the query's text is analyzed."),
            ] {
                let button = popover::popover_button(ui, name);
                popover::popover_form(ui, &button, name, description, 320.0, false, |ui| {
                    theme::paragraph(ui, "Not on this test screen.", 13.0, c().muted_fg);
                });
            }
            ui.with_layout(Layout::right_to_left(Align::Center), |ui| {
                theme::label(ui, "412 hits", 12.0, c().muted_fg, false);
            });
        });
        Table::new("hits", &HIT_COLUMNS)
            .row_height(33.0)
            .static_rows()
            .show(
                ui,
                &mut WholeRows::new(&HITS, |hit: &Hit, column| match column {
                    0 => SortKey::int(hit.doc),
                    1 => SortKey::float(f64::from(hit.score)),
                    _ => SortKey::text(hit.title),
                }),
                &mut (),
                hit_cell,
            );
    }
}

fn parser_rows(ui: &mut Ui, draft: &mut Parser) {
    popover::form_row(ui, "Default field", |ui| {
        if let Some(i) = field::select(ui, "default-field", 220.0, FIELDS[draft.field], &FIELDS) {
            draft.field = i;
        }
    });
    popover::form_row(ui, "Operator", |ui| {
        if let Some(i) = theme::segmented(ui, &["OR", "AND"], usize::from(draft.and)) {
            draft.and = i == 1;
        }
    });
    popover::form_row(ui, "Phrase slop", |ui| {
        TextField::new("slop", &mut draft.slop).width(80.0).show(ui);
    });
    theme::row(ui, 36.0, |ui| {
        ui.vertical(|ui| {
            ui.spacing_mut().item_spacing.y = 2.0;
            theme::label(ui, "Leading wildcard", 13.0, c().fg, false);
            theme::label(
                ui,
                "*ing reads every term of the field.",
                12.0,
                c().muted_fg,
                false,
            );
        });
        ui.with_layout(Layout::right_to_left(Align::Center), |ui| {
            if theme::switch(ui, draft.wildcard).clicked() {
                draft.wildcard = !draft.wildcard;
            }
        });
    });
}

// --- The tables' columns and cells ----------------------------------------------------------------

const TERM_COLUMNS: [Column<'static>; 5] = [
    Column::left("#", Width::Fixed(56.0)),
    Column::left("Term", Width::Fill(1.0)),
    Column::right("Docs", Width::Fixed(90.0)),
    Column::right("Frequency", Width::Fixed(90.0)),
    // Room for the scroll bar.
    Column::spacer(Width::Fixed(12.0)),
];

const SHORT_TERM_COLUMNS: [Column<'static>; 4] = [
    Column::left("Term", Width::Fill(1.0)),
    Column::right("Docs", Width::Fixed(80.0)),
    Column::right("Frequency", Width::Fixed(80.0)),
    Column::spacer(Width::Fixed(12.0)),
];

const LOADING_COLUMNS: [Column<'static>; 3] = [
    Column::left("Term", Width::Fill(1.0)),
    Column::right("Docs", Width::Fixed(60.0)),
    Column::right("Frequency", Width::Fixed(80.0)),
];

fn term_color(state: RowState, normal: egui::Color32) -> egui::Color32 {
    if state == RowState::Normal {
        normal
    } else {
        c().fg
    }
}

fn term_cell(ui: &mut Ui, term: &Term, column: usize, state: RowState) {
    let tr = &crate::words::tr(ui.ctx());
    match column {
        0 => theme::label(ui, num(tr, term.row), 12.0, c().faint_fg, false),
        1 => theme::label(ui, &term.term, 13.0, c().fg, false),
        2 => theme::label(
            ui,
            num(tr, term.docs as usize),
            13.0,
            term_color(state, c().muted_fg),
            false,
        ),
        3 => theme::label(
            ui,
            num(tr, term.freq as usize),
            13.0,
            term_color(state, c().muted_fg),
            false,
        ),
        _ => return,
    };
}

fn short_term_cell(ui: &mut Ui, term: &Term, column: usize, state: RowState) {
    if column < 3 {
        term_cell(ui, term, column + 1, state);
    }
}

struct Posting {
    doc: usize,
    freq: u32,
    positions: &'static str,
}

const POSTINGS: [Posting; 10] = [
    Posting {
        doc: 4,
        freq: 3,
        positions: "12, 88, 140",
    },
    Posting {
        doc: 17,
        freq: 1,
        positions: "5",
    },
    Posting {
        doc: 31,
        freq: 2,
        positions: "44, 61",
    },
    Posting {
        doc: 58,
        freq: 1,
        positions: "230",
    },
    Posting {
        doc: 102,
        freq: 5,
        positions: "3, 19, 20, 77, 91",
    },
    Posting {
        doc: 115,
        freq: 1,
        positions: "8",
    },
    Posting {
        doc: 163,
        freq: 2,
        positions: "17, 33",
    },
    Posting {
        doc: 190,
        freq: 1,
        positions: "71",
    },
    Posting {
        doc: 214,
        freq: 4,
        positions: "2, 9, 54, 66",
    },
    Posting {
        doc: 260,
        freq: 1,
        positions: "12",
    },
];

const POSTING_COLUMNS: [Column<'static>; 4] = [
    Column::left("Document", Width::Fixed(90.0)),
    Column::right("Freq", Width::Fixed(60.0)),
    Column::spacer(Width::Fixed(24.0)),
    Column::left("Positions", Width::Fill(1.0)),
];

fn posting_cell(ui: &mut Ui, posting: &Posting, column: usize, state: RowState) {
    let tr = &crate::words::tr(ui.ctx());
    match column {
        0 => {
            theme::label(ui, num(tr, posting.doc), 13.0, c().fg, false);
            if posting.doc == 58 {
                theme::badge(ui, "deleted", Tone::Warning);
            }
        }
        1 => {
            theme::label(
                ui,
                posting.freq.to_string(),
                13.0,
                term_color(state, c().muted_fg),
                false,
            );
        }
        3 => {
            theme::label(
                ui,
                posting.positions,
                13.0,
                term_color(state, c().muted_fg),
                false,
            );
        }
        _ => {}
    }
}

/// A field of the overview, with how far its term count is.
struct OverviewField {
    name: &'static str,
    kind: &'static str,
    terms: &'static str,
}

const OVERVIEW_FIELDS: [OverviewField; 5] = [
    OverviewField {
        name: "body",
        kind: "text",
        terms: "62 %",
    },
    OverviewField {
        name: "title",
        kind: "text",
        terms: "queued",
    },
    OverviewField {
        name: "price",
        kind: "points",
        terms: "—",
    },
    OverviewField {
        name: "tags",
        kind: "keyword",
        terms: "queued",
    },
    OverviewField {
        name: "embedding",
        kind: "vectors",
        terms: "—",
    },
];

const FIELD_COLUMNS: [Column<'static>; 3] = [
    Column::left("Field", Width::Fill(300.0)),
    Column::left("Kind", Width::Fill(200.0)),
    Column::right("Terms", Width::Fill(377.0)),
];

fn field_cell(ui: &mut Ui, field: &OverviewField, column: usize, _: RowState) {
    match column {
        0 => {
            theme::label(ui, field.name, 13.0, c().fg, field.name == "body");
        }
        1 => {
            theme::label(ui, field.kind, 13.0, c().muted_fg, false);
        }
        _ => match field.terms {
            "queued" => {
                theme::badge(ui, "queued", Tone::Neutral);
            }
            "—" => {
                theme::label(ui, "—", 13.0, c().faint_fg, false);
            }
            terms => {
                // Right to left: the spinner at the edge.
                theme::spinner(ui, 13.0);
                theme::label(ui, terms, 12.0, c().muted_fg, false);
            }
        },
    }
}

struct Hit {
    doc: usize,
    score: f32,
    title: &'static str,
}

const HITS: [Hit; 6] = [
    Hit {
        doc: 102,
        score: 7.41,
        title: "Lucky streak at the harbour",
    },
    Hit {
        doc: 4,
        score: 6.88,
        title: "The luck of the draw",
    },
    Hit {
        doc: 214,
        score: 6.12,
        title: "Lucky numbers, unlucky days",
    },
    Hit {
        doc: 31,
        score: 5.97,
        title: "Of luggage and luck",
    },
    Hit {
        doc: 163,
        score: 5.40,
        title: "A lucky find in the archive",
    },
    Hit {
        doc: 17,
        score: 4.92,
        title: "Luck, a field guide",
    },
];

const HIT_COLUMNS: [Column<'static>; 4] = [
    Column::left("Document", Width::Fixed(110.0)),
    Column::right("Score", Width::Fixed(90.0)),
    Column::spacer(Width::Fixed(24.0)),
    Column::left("title", Width::Fill(1.0)),
];

fn hit_cell(ui: &mut Ui, hit: &Hit, column: usize, _: RowState) {
    let tr = &crate::words::tr(ui.ctx());
    match column {
        0 => theme::label(ui, num(tr, hit.doc), 13.0, c().fg, false),
        1 => theme::label(ui, format!("{:.2}", hit.score), 13.0, c().muted_fg, false),
        3 => theme::label(ui, hit.title, 13.0, c().muted_fg, false),
        _ => return,
    };
}

// --- Bits of the pages ----------------------------------------------------------------------------

/// A number with its thousands apart, as the frames write it.
fn caption(ui: &mut Ui, text: &str) {
    theme::paragraph(ui, text, 12.0, c().faint_fg);
}

fn section(ui: &mut Ui, title: &str, description: &str, add: impl FnOnce(&mut Ui)) {
    ui.vertical(|ui| {
        ui.spacing_mut().item_spacing.y = 12.0;
        theme::section_title(ui, title, description);
        add(ui);
    });
}

fn state_card(ui: &mut Ui, width: f32, title: &str, centred: bool, add: impl FnOnce(&mut Ui)) {
    Frame::new()
        .fill(c().card)
        .stroke(Stroke::new(1.0, c().border))
        .corner_radius(8)
        .inner_margin(Margin::same(18))
        .show(ui, |ui| {
            // The margins and the outline.
            ui.set_width(width - 38.0);
            ui.set_height(256.0);
            ui.spacing_mut().item_spacing.y = 12.0;
            theme::label(ui, title, 12.0, c().muted_fg, true);
            ui.allocate_ui_with_layout(
                vec2(ui.available_width(), 230.0),
                Layout::top_down(if centred { Align::Center } else { Align::Min }),
                add,
            );
        });
}

/// A made-up machine for the browser's page: every folder holds the same entries, under the home
/// `/home/ana`, and a new folder is made at once.
struct MadeUp;

impl Call for MadeUp {
    fn call<M: Method>(&self, params: M::Params) -> Pending<M::Result> {
        let params = serde_json::to_value(params).unwrap_or_default();
        let home = "/home/ana";
        let answer = match M::NAME {
            "listDirectory" => {
                let typed = params["path"].as_str().unwrap_or_default();
                let mut path = match typed.strip_prefix('~') {
                    Some(rest) => format!("{home}{rest}"),
                    None if typed.is_empty() => home.to_owned(),
                    None => typed.to_owned(),
                };
                let mut name = None;
                if path
                    .rsplit('/')
                    .next()
                    .is_some_and(|last| last.contains('.'))
                {
                    let (folder, file) = path.rsplit_once('/').unwrap_or((home, ""));
                    name = Some(file.to_owned());
                    path = folder.to_owned();
                }
                let path = path.trim_end_matches('/').to_owned();
                let path = if path.is_empty() {
                    "/".to_owned()
                } else {
                    path
                };
                let parent = (path != "/")
                    .then(|| {
                        path.rsplit_once('/')
                            .map(|(p, _)| if p.is_empty() { "/" } else { p })
                    })
                    .flatten();
                let hidden = params["hidden"].as_bool().unwrap_or(false);
                let folder = |name: &str| {
                    serde_json::json!({"name": name, "directory": true,
                        "hidden": name.starts_with('.'), "modified": 1_765_270_440_000_i64})
                };
                let file = |name: &str, size: i64, modified: i64| {
                    serde_json::json!({"name": name, "directory": false, "hidden": false,
                        "size": size, "modified": modified})
                };
                let mut entries = vec![folder("archive"), folder("indexes"), folder("reports")];
                if hidden {
                    entries.insert(0, folder(".cache"));
                }
                if params["files"].is_string() {
                    entries.extend([
                        file("body.txt", 50_541_363, 1_765_271_640_000),
                        file("terms-title.json", 1_482_211, 1_764_839_100_000),
                        file("terms.txt", 351, 1_764_150_000_000),
                    ]);
                }
                Ok(serde_json::json!({
                    "path": path, "name": name, "parent": parent, "entries": entries,
                    "truncated": false, "roots": ["/"], "home": home,
                }))
            }
            "createDirectory" => {
                let parent = params["parent"].as_str().unwrap_or(home);
                let name = params["name"].as_str().unwrap_or_default();
                Ok(serde_json::json!({"path": format!("{parent}/{name}")}))
            }
            _ => Ok(serde_json::Value::Null),
        };
        Pending::ready(answer)
    }
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn made_up_terms_are_in_term_order() {
        let terms: Vec<String> = (0..FRAME_FIRST).map(|r| term(r).term).collect();
        assert!(terms.windows(2).all(|w| w[0] <= w[1]));
        assert_eq!(term(2090).term, "lucky");
    }

    #[test]
    fn a_selection_brings_the_rows_around_it() {
        let terms = FakeTerms::new(2097, 2090);
        let window = terms.window();
        assert_eq!(window.selected, Some(2090));
        assert_eq!(window.offset, 1990);
        assert_eq!(window.rows.len(), 2097 - 1990);
        assert_eq!(window.rows[0].row, 1990);
        assert!(window.more);
    }

    #[test]
    fn nearing_the_end_loads_more_until_there_is_none() {
        let mut terms = FakeTerms::new(2097, 2090);
        terms.select(2096);
        assert!(terms.busy());
        assert!(!terms.poll(Instant::now()));
        assert!(terms.poll(Instant::now() + DELAY));
        assert_eq!(terms.window().size, 2197);
        assert_eq!(terms.window().selected, Some(2096));
        terms.select(TOTAL + 10);
        terms.poll(Instant::now() + DELAY);
        let window = terms.window();
        assert_eq!(window.size, TOTAL);
        assert_eq!(window.selected, Some(TOTAL - 1));
        assert!(!window.more);
    }

    #[test]
    fn a_scroll_moves_the_slice_and_keeps_the_selection() {
        let mut terms = FakeTerms::new(2097, 2090);
        terms.scroll(1500);
        assert!(terms.poll(Instant::now() + DELAY));
        let window = terms.window();
        assert_eq!(window.selected, Some(2090));
        assert_eq!(window.offset, 1400);
        assert_eq!(window.rows[0].row, 1400);
    }

    #[test]
    fn a_sort_loads_the_list_whole_then_orders_it_with_the_selection_on_its_term() {
        let mut terms = FakeTerms::new(200, 10);
        let chosen = term(10).term;
        terms.sort(Sort::descending(2));
        assert_eq!(
            terms.window().sorting,
            Some(Sorting::Loading {
                loaded: 200,
                total: Some(TOTAL as u64)
            })
        );
        let mut now = Instant::now();
        while terms.busy() {
            now += DELAY;
            terms.poll(now);
        }
        let window = terms.window();
        assert_eq!(window.sort, Some(Sort::descending(2)));
        assert_eq!(window.sorting, None);
        assert_eq!(window.size, TOTAL);
        assert!(window.rows.windows(2).all(|w| w[0].docs >= w[1].docs));
        let at = window.selected.unwrap() - window.offset;
        assert_eq!(window.rows[at].term, chosen);
    }

    #[test]
    fn a_seek_returns_a_sorted_list_to_term_order() {
        let mut terms = FakeTerms::new(TOTAL, 10);
        terms.sort(Sort::by(1));
        terms.poll(Instant::now() + DELAY);
        terms.seek("d");
        terms.poll(Instant::now() + 2 * DELAY);
        assert_eq!(terms.window().sort, None);
    }

    #[test]
    fn a_seek_is_another_list() {
        let mut terms = FakeTerms::new(2097, 2090);
        let list = terms.window().list;
        terms.seek("d");
        terms.poll(Instant::now() + DELAY);
        let window = terms.window();
        assert_ne!(window.list, list);
        let row = window.selected.unwrap();
        assert!(term(row).term.as_str() >= "d");
        assert!(term(row - 1).term.as_str() < "d");
    }

    #[test]
    fn a_waiting_list_has_its_selection_outside_its_rows() {
        let terms = FakeTerms::waiting(2097, 1987, 1990);
        let window = terms.window();
        assert_eq!(window.selected, Some(1987));
        assert_eq!(window.offset, 1990);
        assert!(!terms.busy());
    }

    #[test]
    fn patterns_are_named_by_their_slugs() {
        for pattern in Pattern::ALL {
            assert_eq!(Pattern::from_slug(pattern.slug()), Some(pattern));
        }
        assert_eq!(Pattern::from_slug("nope"), None);
    }
}
