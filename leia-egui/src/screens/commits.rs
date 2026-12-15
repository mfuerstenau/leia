//! The commits (features CO-1 to CO-4 of leia's `docs/ui/features.md`): the commits of each index
//! directory of the open path, newest first, the opened one marked and an unreadable one with why;
//! the selected commit whole, its segments in a table and the details of the commit or of the
//! segment, whichever was chosen last. All of it is the commits session's `CommitsView` (leia's
//! ADR 0145); this side keeps which of the two the details show, as the TUI does.
//!
//! It is the first place that needs no reader: an index opened without one shows its commits too.
//! The view says where a segment's documents are, or why they are nowhere; Enter on a segment, or
//! its Documents button, hands it to the documents, pinned (DO-6). The documents hand a document's
//! segment back (CO-3). What the segments suggest, measured against Lucene's TieredMergePolicy, is
//! in the details of the commit and of a segment, and its count under the segments' head (CO-4).

use std::collections::{BTreeMap, HashMap};

use crate::i18n::{Arg, Tr};

use egui::{Align, Key, Layout, Modifiers, ScrollArea, Ui, vec2};

use crate::{
    format::{num, size},
    methods::{
        MarkCommits, ReadCommitsAgain, RestoreCommits, SelectCommit, SelectCommitSegment,
        SelectCommitsIndex, ShowCommitsSegment, StartCommitsScreen,
    },
    protocol::{
        Commit, CommitFile, CommitsFetch, CommitsJump, CommitsMarkParams, CommitsRowParams,
        CommitsSegmentParams, CommitsView, DiskUsage, FieldFormats, GetCommitResult, Message,
        OpenIndexResult, Segment, SessionChanged, SessionParams, StartCommitsParams,
        UnreadableCommit,
    },
    rpc::{Call, Client},
    screens::{HandOff, Nav, documents},
    session::Session,
    shell, words,
};
use leia_widgets::{
    alert::{Kind, alert},
    icons, keys, split,
    states::empty_state,
    table::{Column, HEADER, Height, ROW, SortKey, Table, TableResponse, WholeRows, Width},
    theme::{self, Tone, Variant, c},
};

/// What a commit or segment shows where it has nothing, as leia-client's `CommitText.NONE`.
const NONE: &str = "–";
/// The commits shown without a scroll; a directory keeps few.
const COMMIT_ROWS: usize = 6;
/// The details' width beside the segments.
const DETAILS_W: f32 = 350.0;
/// Neither side of the split narrower than this.
const MIN_SIDE: f32 = 260.0;
/// Below this width, the details go below the segments, as the overview's below its fields.
const STACKED: f32 = 860.0;
/// The panes' least height, and their height when stacked.
const MIN_HEIGHT: f32 = 280.0;
const STACKED_HEIGHT: f32 = 420.0;
/// The marks kept, as leia keeps them (`CommitsSession.MAX_MARKS`).
const MAX_MARKS: usize = 64;
/// The bar of the segments by size (CO-2): its height, a segment's least width and the gap between
/// two.
const BAR_H: f32 = 14.0;
const BAR_MIN: f32 = 4.0;
const BAR_GAP: f32 = 2.0;
/// The line of the commit's merge hints under the segments' head (CO-4).
const SUMMARY_H: f32 = 18.0;

/// A hand-off to the commits.
#[derive(Clone, Debug, PartialEq)]
pub enum Show {
    /// A document's segment, from the documents (CO-3): the opened commit, the segment selected.
    Segment { index: i32, segment: String },
}

/// What the details show: the selected commit or its selected segment.
#[derive(Clone, Copy, Debug, Default, PartialEq, Eq)]
enum Subject {
    #[default]
    Commit,
    Segment,
}

#[derive(Default)]
pub struct CommitsScreen {
    session: Session<CommitsView>,
    /// A hand-off, sent once the session is live.
    pending: Option<Show>,
    subject: Subject,
    /// The segments take the focus in the next frame.
    focus_segments: bool,
    /// What the details showed at each mark, for Back (MK-1); the session keeps the selection.
    marks: HashMap<i64, Subject>,
}

/// What the screen's parts ask of the session.
#[derive(Clone, Debug, PartialEq)]
enum Ask {
    Index(i32),
    Commit(i32),
    Segment(i32),
    ReadAgain,
}

impl CommitsScreen {
    /// Starts the commits' session once they are shown, and again once leia ended it, as it does
    /// when another index opens.
    pub fn ensure_started(&mut self, client: &impl Call) {
        self.session.ensure_started(client, |c| {
            c.call::<StartCommitsScreen>(StartCommitsParams {})
        });
    }

    /// Another index opened: a start that failed is tried again for it; a hand-off and the marks
    /// were the last one's.
    pub fn index_changed(&mut self) {
        if self.session.view().is_none() && self.session.error.is_some() && !self.session.busy() {
            self.session.forget();
        }
        self.pending = None;
        self.marks.clear();
        self.subject = Subject::Commit;
    }

    /// Whether the first view is still to come.
    pub fn waiting(&self) -> bool {
        self.session.view().is_none() && self.session.error.is_none()
    }

    /// Whether a call is in flight or leia reads for the view.
    pub fn busy(&self) -> bool {
        self.session.busy()
            || self.pending.is_some()
            || self.session.view().is_some_and(|v| v.loading)
    }

    /// Takes the answers and this frame's notifications, and sends a hand-off once it can.
    pub fn poll(&mut self, client: &impl Call, changes: &[SessionChanged]) {
        self.session.update(client, changes);
        if let Some(session) = self.live().map(|v| v.session)
            && let Some(Show::Segment { index, segment }) = self.pending.take()
        {
            self.session
                .push(client.call::<ShowCommitsSegment>(CommitsSegmentParams {
                    session,
                    index,
                    segment,
                }));
        }
    }

    /// Shows what another screen handed over.
    pub fn show(&mut self, show: Show) {
        self.subject = Subject::Segment;
        self.focus_segments = true;
        self.pending = Some(show);
    }

    /// Keeps where the view is under `mark`, before a hand-off leaves it (MK-1); whether it could.
    pub fn mark(&mut self, client: &impl Call, mark: i64) -> bool {
        let Some(session) = self.live().map(|v| v.session) else {
            return false;
        };
        self.session
            .push(client.call::<MarkCommits>(CommitsMarkParams { session, mark }));
        self.marks.insert(mark, self.subject);
        if self.marks.len() > MAX_MARKS
            && let Some(oldest) = self.marks.keys().min().copied()
        {
            self.marks.remove(&oldest);
        }
        true
    }

    /// Brings the view back to where `mark` kept it.
    pub fn restore(&mut self, client: &impl Call, mark: i64) {
        if let Some(session) = self.live().map(|v| v.session) {
            self.session
                .push(client.call::<RestoreCommits>(CommitsMarkParams { session, mark }));
            if let Some(subject) = self.marks.get(&mark) {
                self.subject = *subject;
                self.focus_segments = *subject == Subject::Segment;
            }
        }
    }

    /// The live view, for an operation: none once leia ended the session.
    fn live(&self) -> Option<&CommitsView> {
        self.session.view().filter(|_| !self.session.closed())
    }

    fn act(&mut self, client: &impl Call, ask: Ask) {
        let Some(session) = self.live().map(|v| v.session) else {
            return;
        };
        let call = match ask {
            Ask::Index(row) => {
                self.subject = Subject::Commit;
                client.call::<SelectCommitsIndex>(CommitsRowParams { session, row })
            }
            Ask::Commit(row) => {
                self.subject = Subject::Commit;
                client.call::<SelectCommit>(CommitsRowParams { session, row })
            }
            Ask::Segment(row) => {
                self.subject = Subject::Segment;
                client.call::<SelectCommitSegment>(CommitsRowParams { session, row })
            }
            Ask::ReadAgain => client.call::<ReadCommitsAgain>(SessionParams { session }),
        };
        self.session.push(call);
    }

    /// The title bar's action: read the commits again, Ctrl+R.
    pub fn actions(&mut self, ui: &mut Ui, client: &Client) {
        if self.live().is_none() {
            return;
        }
        let tr = &crate::words::tr(ui.ctx());
        let again = theme::small_button(ui, &tr.t("gui-action-read-again"), Variant::Outline)
            .on_hover_text(tr.t("gui-commits-read-again-tip"));
        keys::cap(&again, "R");
        if again.clicked() || ui.input_mut(|i| i.consume_key(Modifiers::CTRL, Key::R)) {
            self.act(client, Ask::ReadAgain);
        }
    }

    /// Draws the commits of `opened`; answers a hand-off to the documents, if one was asked for.
    pub fn ui(
        &mut self,
        ui: &mut Ui,
        client: &Client,
        opened: &OpenIndexResult,
    ) -> Option<HandOff> {
        let tr = &crate::words::tr(ui.ctx());
        let Some(view) = self.session.view().cloned() else {
            theme::page_header(
                ui,
                &Nav::Commits.title(tr),
                &tr.t("gui-commits-description"),
            );
            if let Some(error) = &self.session.error {
                alert(
                    ui,
                    Kind::Error,
                    &tr.t("gui-commits-not-started"),
                    &error.message,
                    &[],
                );
            } else {
                theme::spinner(ui, 16.0);
            }
            return None;
        };
        let mut asks = Vec::new();
        if let Some(row) = header(ui, &view, opened) {
            asks.push(Ask::Index(row));
        }
        if let Some(error) = &self.session.error {
            alert(
                ui,
                Kind::Error,
                &tr.t("gui-error-didnt-work"),
                &error.text(tr),
                &[],
            );
        }
        let mut out = None;
        match view.list {
            CommitsFetch::NotLoaded => {
                theme::row(ui, 20.0, |ui| {
                    ui.spacing_mut().item_spacing.x = 8.0;
                    theme::spinner(ui, 14.0);
                    theme::label(
                        ui,
                        tr.t("common-commits-reading"),
                        13.0,
                        c().muted_fg,
                        false,
                    );
                });
            }
            CommitsFetch::Failed => {
                let error = words::opt(tr, &view.list_error).unwrap_or_default();
                if alert(
                    ui,
                    Kind::Error,
                    &tr.t("gui-commits-list-failed"),
                    &error,
                    &[(&tr.t("gui-action-read-again"), Variant::Outline)],
                )
                .is_some()
                {
                    asks.push(Ask::ReadAgain);
                }
            }
            CommitsFetch::Loaded if view.commits.is_empty() && view.unreadable.is_empty() => {
                ui.add_space(40.0);
                empty_state(
                    ui,
                    icons::GIT_COMMIT,
                    &tr.t("gui-commits-none-title"),
                    &tr.t("gui-commits-none-body"),
                    &[],
                );
            }
            CommitsFetch::Loaded => {
                let segments_id = segments_table_id();
                let commits_id = commits_table_id();
                if self.focus_segments && view.commit.is_some() {
                    ui.memory_mut(|m| m.request_focus(segments_id));
                    self.focus_segments = false;
                } else if ui.memory(|m| m.focused()).is_none() {
                    ui.memory_mut(|m| m.request_focus(commits_id));
                }
                let answer = commits_table(ui, &view);
                if let Some(row) = answer.select {
                    asks.push(Ask::Commit(row as i32));
                }
                if answer.activate.is_some() {
                    self.subject = Subject::Segment;
                    self.focus_segments = true;
                }
                ui.add_space(16.0);
                let subject = self.subject;
                let (segments, details) = if ui.available_width() < STACKED {
                    let segments = segments_pane(ui, &view, STACKED_HEIGHT);
                    theme::rule(ui);
                    (segments, details_pane(ui, &view, subject, STACKED_HEIGHT))
                } else {
                    let height = theme::room_below(ui, MIN_HEIGHT);
                    split::split(
                        ui,
                        "commits", // not words: the split's id
                        ui.available_width() - DETAILS_W - 49.0,
                        MIN_SIDE,
                        |ui| segments_pane(ui, &view, height),
                        |ui| details_pane(ui, &view, subject, height),
                    )
                };
                if let Some(row) = segments.select {
                    asks.push(Ask::Segment(row as i32));
                }
                if segments.activate.is_some() || details.jump {
                    out = jump(&view);
                }
                if details.read_again {
                    asks.push(Ask::ReadAgain);
                }
                // The details follow the table that has the focus, as the TUI's follow its panel.
                if ui.memory(|m| m.has_focus(commits_id)) {
                    self.subject = Subject::Commit;
                } else if ui.memory(|m| m.has_focus(segments_id)) {
                    self.subject = Subject::Segment;
                }
            }
        }
        for ask in asks {
            self.act(client, ask);
        }
        out
    }
}

/// The documents of the selected segment, where the view says they are.
fn jump(view: &CommitsView) -> Option<HandOff> {
    let jump = view.documents.as_ref()?;
    jump.does.as_ref()?;
    Some(HandOff::Documents(documents::Show::Segment {
        index: jump.index,
        segment: jump.segment.clone(),
    }))
}

fn commits_table_id() -> egui::Id {
    Table::new("commits-commits", &[]).id()
}

fn segments_table_id() -> egui::Id {
    Table::new("commits-segments", &[]).id()
}

/// The title, what is shown, and the picker of the index directories when there are several;
/// answers the one picked.
fn header(ui: &mut Ui, view: &CommitsView, opened: &OpenIndexResult) -> Option<i32> {
    let tr = &crate::words::tr(ui.ctx());
    let mut picked = None;
    theme::row(ui, 52.0, |ui| {
        ui.with_layout(Layout::right_to_left(Align::Center), |ui| {
            if view.indexes.len() > 1 {
                let shown = view
                    .indexes
                    .get(view.index_row as usize)
                    .map_or("", String::as_str);
                let width = if theme::compact(ui) { 150.0 } else { 200.0 };
                let names: Vec<&str> = view.indexes.iter().map(String::as_str).collect();
                picked = leia_widgets::field::select(ui, "commits-index", width, shown, &names)
                    .map(|i| i as i32)
                    .filter(|i| *i != view.index_row);
                theme::label(ui, tr.t("common-column-index"), 12.0, c().muted_fg, false);
            }
            ui.with_layout(Layout::top_down(Align::Min), |ui| {
                ui.spacing_mut().item_spacing.y = 6.0;
                theme::label(ui, Nav::Commits.title(tr), 20.0, c().fg, true);
                theme::truncated(ui, subtitle(tr, view, opened), 13.0, c().muted_fg, false);
            });
        });
    });
    picked
}

/// What is shown: the open path, its index directories or commits, and the opened commit.
fn subtitle(tr: &crate::i18n::Tr, view: &CommitsView, opened: &OpenIndexResult) -> String {
    let mut parts = vec![shell::file_name(&opened.path).to_owned()];
    if view.indexes.len() > 1 {
        parts.push(crate::format::counted(
            tr,
            "gui-commits-index-directories",
            view.indexes.len(),
        ));
    } else if view.list == CommitsFetch::Loaded {
        parts.push(crate::format::counted(
            tr,
            "gui-count-commits",
            view.commits.len(),
        ));
    }
    if !view.reader_open {
        parts.push(tr.t("gui-commits-no-reader"));
    } else if let Some(current) = view.commits.iter().find(|c| c.current) {
        parts.push(tr.t_args(
            "gui-commits-file-opened",
            &[Arg::text("file", &current.segments_file)],
        ));
    }
    parts.join(" · ")
}

/// A row of the commits: a commit, or after them a `segments_N` that can't be read.
enum CommitRow<'a> {
    Commit(&'a Commit),
    Unreadable(&'a UnreadableCommit),
}

fn commit_rows(view: &CommitsView) -> Vec<CommitRow<'_>> {
    view.commits
        .iter()
        .map(CommitRow::Commit)
        .chain(view.unreadable.iter().map(CommitRow::Unreadable))
        .collect()
}

/// The commits (CO-1), the opened one marked; an unreadable one in red, with why.
fn commits_table(ui: &mut Ui, view: &CommitsView) -> leia_widgets::table::TableResponse {
    let tr = &crate::words::tr(ui.ctx());
    let titles = [
        tr.t("common-column-generation"),
        tr.t("common-column-file"),
        tr.t("common-column-segments"),
        tr.t("common-column-docs"),
        tr.t("common-column-deleted"),
        tr.t("common-column-lucene"),
        tr.t("common-column-user-data"),
    ];
    let columns = [
        Column::spacer(Width::Fixed(24.0)),
        Column::right(&titles[0], Width::Fixed(48.0)),
        Column::spacer(Width::Fixed(16.0)),
        Column::left(&titles[1], Width::Fixed(120.0)),
        Column::right(&titles[2], Width::Fixed(76.0)),
        Column::right(&titles[3], Width::Fixed(64.0)),
        Column::right(&titles[4], Width::Fixed(72.0)),
        Column::spacer(Width::Fixed(16.0)),
        Column::left(&titles[5], Width::Fixed(80.0)),
        Column::left(&titles[6], Width::Fill(1.0)),
    ];
    let rows = commit_rows(view);
    let mut whole = WholeRows::new(&rows, commit_key)
        .list(view.session * 1000 + i64::from(view.index_row))
        .selection(
            usize::try_from(view.commit_row)
                .ok()
                .filter(|r| *r < rows.len()),
        );
    let height = if rows.len() <= COMMIT_ROWS {
        Height::Auto
    } else {
        Height::Fixed(HEADER + 1.0 + COMMIT_ROWS as f32 * ROW)
    };
    let mut out = TableResponse::default();
    Table::new("commits-commits", &columns)
        .height(height)
        .show_copyable(
            ui,
            &mut whole,
            &mut out,
            |ui, row, column, _| match row {
                CommitRow::Commit(commit) => commit_cell(ui, commit, column),
                CommitRow::Unreadable(u) => match column {
                    0 => {
                        theme::icon(ui, icons::CIRCLE_X, 13.0, c().red);
                    }
                    3 => {
                        theme::truncated(ui, &u.segments_file, 13.0, c().red, true);
                    }
                    9 => {
                        theme::truncated(ui, first_line(&u.message), 12.0, c().red, false);
                    }
                    _ => {}
                },
            },
            |row| match row {
                CommitRow::Commit(commit) => vec![
                    String::new(),
                    commit.generation.to_string(),
                    String::new(),
                    commit.segments_file.clone(),
                    commit.segment_count.to_string(),
                    commit.max_doc.to_string(),
                    commit.del_count.to_string(),
                    String::new(),
                    commit.lucene_version.clone(),
                    user_data(&commit.user_data),
                ],
                CommitRow::Unreadable(u) => {
                    let mut texts = vec![String::new(); 10];
                    texts[3] = u.segments_file.clone();
                    texts[9] = u.message.clone();
                    texts
                }
            },
        );
    out
}

/// A commit's key in a column of the commits' table; an unreadable one has its file and why.
fn commit_key<'a>(row: &'a CommitRow<'a>, column: usize) -> SortKey<'a> {
    match (row, column) {
        (CommitRow::Commit(c), 1) => SortKey::int(c.generation),
        (CommitRow::Commit(c), 3) => SortKey::text(c.segments_file.as_str()),
        (CommitRow::Commit(c), 4) => SortKey::int(c.segment_count),
        (CommitRow::Commit(c), 5) => SortKey::int(c.max_doc),
        (CommitRow::Commit(c), 6) => SortKey::int(c.del_count),
        (CommitRow::Commit(c), 8) => SortKey::text(c.lucene_version.as_str()),
        (CommitRow::Commit(c), 9) => SortKey::text(user_data(&c.user_data)),
        (CommitRow::Unreadable(u), 3) => SortKey::text(u.segments_file.as_str()),
        (CommitRow::Unreadable(u), 9) => SortKey::text(first_line(&u.message)),
        _ => SortKey::None,
    }
}

/// A segment's key in a column of the segments' table: sizes in bytes, never as shown.
fn segment_key(s: &Segment, column: usize) -> SortKey<'_> {
    match column {
        0 => SortKey::text(s.name.as_str()),
        1 => SortKey::int(s.max_doc),
        2 => SortKey::int(s.doc_base),
        3 => SortKey::int(s.del_count),
        4 => SortKey::opt_int(s.size_in_bytes),
        6 => SortKey::text(s.lucene_version.as_str()),
        7 => SortKey::opt_text(s.codec.as_deref()),
        8 => SortKey::int(i32::from(s.compound)),
        _ => SortKey::None,
    }
}

fn commit_cell(ui: &mut Ui, commit: &Commit, column: usize) {
    let tr = &crate::words::tr(ui.ctx());
    let (fg, muted, faint) = (c().fg, c().muted_fg, c().faint_fg);
    match column {
        0 if commit.current => {
            theme::icon(ui, icons::CIRCLE_DOT, 13.0, c().green)
                .on_hover_text(tr.t("gui-commits-opened-commit"));
        }
        1 => {
            theme::label(ui, commit.generation.to_string(), 12.0, muted, false);
        }
        3 => {
            theme::truncated(ui, &commit.segments_file, 13.0, fg, commit.current);
        }
        4 => {
            theme::label(ui, num(tr, commit.segment_count), 12.0, fg, false);
        }
        5 => {
            theme::label(ui, num(tr, commit.max_doc), 12.0, fg, false);
        }
        6 => {
            let color = if commit.del_count > 0 { fg } else { muted };
            theme::label(ui, num(tr, commit.del_count), 12.0, color, false);
        }
        8 => {
            theme::truncated(ui, &commit.lucene_version, 12.0, muted, false);
        }
        9 => {
            let data = user_data(&commit.user_data);
            if data.is_empty() {
                theme::label(ui, NONE, 12.0, faint, false);
            } else {
                theme::truncated(ui, data, 12.0, muted, false);
            }
        }
        _ => {}
    }
}

/// The selected commit's segments (CO-2); or why there are none to show.
fn segments_pane(
    ui: &mut Ui,
    view: &CommitsView,
    height: f32,
) -> leia_widgets::table::TableResponse {
    let tr = &crate::words::tr(ui.ctx());
    ui.spacing_mut().item_spacing.y = 8.0;
    let unreadable = selected_unreadable(view).is_some();
    let segments = view
        .commit
        .as_ref()
        .filter(|_| !unreadable)
        .map(|c| &c.segments[..]);
    theme::row(ui, 20.0, |ui| {
        ui.spacing_mut().item_spacing.x = 8.0;
        theme::label(ui, tr.t("common-column-segments"), 13.0, c().fg, true);
        if let Some(segments) = segments {
            theme::truncated(ui, segments_detail(tr, segments), 12.0, c().muted_fg, false);
        }
    });
    if unreadable {
        empty_state(
            ui,
            icons::CIRCLE_X,
            &tr.t("gui-commits-no-segments-title"),
            &tr.t("gui-commits-no-segments-body"),
            &[],
        );
        return Default::default();
    }
    match view.details {
        CommitsFetch::NotLoaded => {
            theme::spinner(ui, 14.0);
            return Default::default();
        }
        CommitsFetch::Failed => return Default::default(),
        CommitsFetch::Loaded => {}
    }
    let segments = segments.unwrap_or_default();
    let selected = usize::try_from(view.segment_row)
        .ok()
        .filter(|r| *r < segments.len());
    let bar = size_bar(ui, segments, selected);
    if hints_summary(ui, tr, &view.merge_hints) {
        // The commit's details show the hints: they follow the commits' table, as on a click there.
        ui.memory_mut(|m| m.request_focus(commits_table_id()));
    }
    let mut whole = WholeRows::new(segments, segment_key)
        .list(view.commit.as_ref().map_or(0, |c| c.commit.generation))
        .selection(selected);
    let room = height
        - 28.0
        - bar.map_or(0.0, |_| BAR_H + 8.0)
        - if view.merge_hints.is_empty() {
            0.0
        } else {
            SUMMARY_H + 8.0
        };
    let table_height = if HEADER + 1.0 + segments.len() as f32 * ROW <= room {
        Height::Auto
    } else {
        Height::Fixed(room)
    };
    let titles = [
        tr.t("common-column-name"),
        tr.t("common-column-docs"),
        tr.t("common-column-base"),
        tr.t("common-column-deleted"),
        tr.t("common-column-size"),
        tr.t("common-column-lucene"),
        tr.t("common-column-codec"),
    ];
    let columns = [
        Column::left(&titles[0], Width::Fixed(56.0)),
        Column::right(&titles[1], Width::Fixed(56.0)),
        Column::right(&titles[2], Width::Fixed(56.0)),
        Column::right(&titles[3], Width::Fixed(64.0)),
        Column::right(&titles[4], Width::Fixed(84.0)),
        Column::spacer(Width::Fixed(16.0)),
        Column::left(&titles[5], Width::Fixed(64.0)),
        Column::left(&titles[6], Width::Fill(1.0)),
        Column::left("CFS", Width::Fixed(40.0)), // not words: the compound file system's abbreviation
    ];
    let mut answer = TableResponse::default();
    Table::new("commits-segments", &columns)
        .height(table_height)
        .show_copyable(
            ui,
            &mut whole,
            &mut answer,
            |ui, s, column, _| segment_cell(ui, s, column),
            |s| {
                vec![
                    s.name.clone(),
                    s.max_doc.to_string(),
                    s.doc_base.to_string(),
                    s.del_count.to_string(),
                    s.size_in_bytes.map_or_else(String::new, |b| size(tr, b)),
                    String::new(),
                    s.lucene_version.clone(),
                    s.codec.clone().unwrap_or_default(),
                    yes_no(tr, s.compound),
                ]
            },
        );
    // A segment chosen on the bar is chosen as on the table, which takes the focus for the details.
    if let Some(Some(row)) = bar {
        answer.select = Some(row);
        ui.memory_mut(|m| m.request_focus(segments_table_id()));
    }
    answer
}

/// The count of the commit's merge hints (CO-4), a warning icon before it; nothing without any.
/// Answers whether it was clicked, which shows the commit's details with them.
fn hints_summary(ui: &mut Ui, tr: &Tr, hints: &[Message]) -> bool {
    if hints.is_empty() {
        return false;
    }
    let count = i64::try_from(hints.len()).unwrap_or(i64::MAX);
    theme::row(ui, SUMMARY_H, |ui| {
        ui.spacing_mut().item_spacing.x = 6.0;
        let icon = theme::icon(ui, icons::ALERT_TRIANGLE, 13.0, c().amber);
        let label = theme::label(
            ui,
            tr.t_args("gui-commits-merge-summary", &[Arg::number("count", count)]),
            12.0,
            c().muted_fg,
            false,
        );
        let response = icon
            .union(label)
            .interact(egui::Sense::CLICK)
            .on_hover_cursor(egui::CursorIcon::PointingHand)
            .on_hover_text(tr.t("gui-commits-merge-summary-tip"));
        response.clicked()
    })
}

/// The segments as a bar (CO-2), each as wide as its size and its deleted share red at its end,
/// the selected one outlined; a segment's size and deletions under the pointer. Answers `None`
/// without a bar, as without a size, else the segment clicked, if one was.
fn size_bar(ui: &mut Ui, segments: &[Segment], selected: Option<usize>) -> Option<Option<usize>> {
    let tr = &crate::words::tr(ui.ctx());
    let width = ui.available_width();
    let count = segments.len();
    let gap = if count as f32 * (BAR_MIN + BAR_GAP) <= width {
        BAR_GAP
    } else {
        0.0
    };
    let widths = bar_widths(
        segments,
        width - gap * count.saturating_sub(1) as f32,
        BAR_MIN,
    )?;
    // Not a focus stop: the table is the keyboard's way to a segment.
    let (rect, response) = ui.allocate_exact_size(vec2(width, BAR_H), egui::Sense::CLICK);
    let painter = ui.painter();
    let mut x = rect.left();
    for (i, (segment, w)) in segments.iter().zip(&widths).enumerate() {
        if *w > 0.0 {
            let part = egui::Rect::from_min_size(egui::pos2(x, rect.top()), vec2(*w, BAR_H));
            let tone = if i % 2 == 0 {
                c().blue
            } else {
                c().blue.gamma_multiply(0.55)
            };
            painter.rect_filled(part, egui::CornerRadius::same(2), tone);
            let deleted = deleted_width(segment, *w);
            if deleted > 0.0 {
                let end = egui::Rect::from_min_max(
                    egui::pos2(part.right() - deleted, part.top()),
                    part.max,
                );
                painter.rect_filled(end, egui::CornerRadius::same(2), c().red);
            }
            if selected == Some(i) {
                painter.rect_stroke(
                    part.expand(1.0),
                    egui::CornerRadius::same(3),
                    egui::Stroke::new(2.0, c().fg),
                    egui::StrokeKind::Outside,
                );
            }
        }
        x += w + gap;
    }
    let hovered = response
        .hover_pos()
        .and_then(|p| segment_at(&widths, gap, p.x - rect.left()));
    let response = match hovered {
        Some(i) => response
            .on_hover_text_at_pointer(bar_tip(tr, &segments[i]))
            .on_hover_cursor(egui::CursorIcon::PointingHand),
        None => response,
    };
    Some(hovered.filter(|_| response.clicked()))
}

/// A segment on the bar: its name, size and deleted documents.
fn bar_tip(tr: &Tr, s: &Segment) -> String {
    tr.t_args(
        "gui-commits-bar-tip",
        &[
            Arg::text("name", &s.name),
            Arg::text(
                "size",
                s.size_in_bytes
                    .map_or_else(|| NONE.to_owned(), |b| size(tr, b)),
            ),
            Arg::number("deleted", i64::from(s.del_count)),
            Arg::number("docs", i64::from(s.max_doc)),
        ],
    )
}

/// The width of each segment on a bar of `width`: with room for `min` each, `min` each and the rest
/// by size, a segment without a size the narrowest; else by size alone. `None` if no segment has a
/// size.
fn bar_widths(segments: &[Segment], width: f32, min: f32) -> Option<Vec<f32>> {
    let sizes: Vec<Option<f64>> = segments
        .iter()
        .map(|s| s.size_in_bytes.filter(|b| *b >= 0).map(|b| b as f64))
        .collect();
    let sized = sizes.iter().flatten().count();
    if sized == 0 {
        return None;
    }
    let total: f64 = sizes.iter().flatten().sum();
    let each = segments.len() as f32 * min <= width;
    let base = if each { min } else { 0.0 };
    let rest = f64::from(width - base * segments.len() as f32);
    Some(
        sizes
            .iter()
            .map(|size| {
                let share = match size {
                    // Sizes of 0 alone share the rest alike.
                    Some(_) if total <= 0.0 => rest / sized as f64,
                    Some(b) => rest * b / total,
                    None => 0.0,
                };
                base + share as f32
            })
            .collect(),
    )
}

/// The width of a segment's `width` that its deleted documents take: their share, but 2 px at
/// least while there are some.
fn deleted_width(s: &Segment, width: f32) -> f32 {
    if s.del_count <= 0 || s.max_doc <= 0 {
        return 0.0;
    }
    let share = width * s.del_count as f32 / s.max_doc as f32;
    share.max(2.0).min(width)
}

/// The segment at `x` on a bar of `widths` with `gap` between two: a gap belongs to the segment
/// before it.
fn segment_at(widths: &[f32], gap: f32, x: f32) -> Option<usize> {
    if x < 0.0 {
        return None;
    }
    let mut end = 0.0;
    for (i, w) in widths.iter().enumerate() {
        end += w;
        if x < end || (i + 1 < widths.len() && x < end + gap) {
            return Some(i);
        }
        end += gap;
    }
    None
}

fn segment_cell(ui: &mut Ui, s: &Segment, column: usize) {
    let tr = &crate::words::tr(ui.ctx());
    let (fg, muted, faint) = (c().fg, c().muted_fg, c().faint_fg);
    match column {
        0 => {
            theme::truncated(ui, &s.name, 13.0, fg, true);
        }
        1 => {
            theme::label(ui, num(tr, s.max_doc), 12.0, fg, false);
        }
        2 => {
            theme::label(ui, num(tr, s.doc_base), 12.0, muted, false);
        }
        3 => {
            let color = if s.del_count > 0 { fg } else { muted };
            theme::label(ui, num(tr, s.del_count), 12.0, color, false);
        }
        4 => match s.size_in_bytes {
            Some(bytes) => {
                theme::label(ui, size(tr, bytes), 12.0, fg, false);
            }
            None => {
                theme::label(ui, "?", 12.0, faint, false);
            }
        },
        6 => {
            theme::truncated(ui, &s.lucene_version, 12.0, muted, false);
        }
        7 => {
            theme::truncated(ui, s.codec.as_deref().unwrap_or(NONE), 12.0, muted, false);
        }
        8 => {
            theme::label(ui, yes_no(tr, s.compound), 12.0, muted, false);
        }
        _ => {}
    }
}

/// The segments' count and the documents they span: `3 · documents 0–499`.
fn segments_detail(tr: &Tr, segments: &[Segment]) -> String {
    let docs: i64 = segments.iter().map(|s| i64::from(s.max_doc)).sum();
    if docs == 0 {
        return segments.len().to_string();
    }
    tr.t_args(
        "gui-commits-segments-span",
        &[
            Arg::number("count", segments.len() as i64),
            Arg::text("last", (docs - 1).to_string()),
        ],
    )
}

/// The unreadable `segments_N` selected, if the selection is one.
fn selected_unreadable(view: &CommitsView) -> Option<&UnreadableCommit> {
    let row = usize::try_from(view.commit_row).ok()?;
    row.checked_sub(view.commits.len())
        .and_then(|i| view.unreadable.get(i))
}

/// What the details ask.
#[derive(Default)]
struct DetailsAnswer {
    jump: bool,
    read_again: bool,
}

/// The details of the commit, or of its segment: whichever was chosen last.
fn details_pane(ui: &mut Ui, view: &CommitsView, subject: Subject, height: f32) -> DetailsAnswer {
    let tr = &crate::words::tr(ui.ctx());
    let mut answer = DetailsAnswer::default();
    if let Some(unreadable) = selected_unreadable(view) {
        theme::label(ui, &unreadable.segments_file, 16.0, c().fg, true);
        ui.add_space(8.0);
        theme::paragraph(ui, tr.t("common-commits-could-not-read"), 12.0, c().red);
        theme::paragraph(ui, &unreadable.message, 12.0, c().red);
        return answer;
    }
    match view.details {
        CommitsFetch::NotLoaded => {
            theme::row(ui, 20.0, |ui| {
                ui.spacing_mut().item_spacing.x = 8.0;
                theme::spinner(ui, 14.0);
                theme::label(
                    ui,
                    tr.t("common-commits-reading-commit"),
                    13.0,
                    c().muted_fg,
                    false,
                );
            });
            return answer;
        }
        CommitsFetch::Failed => {
            let file = view.commits.get(view.commit_row as usize).map_or_else(
                || tr.t("gui-commits-the-commit"),
                |c| c.segments_file.clone(),
            );
            answer.read_again = alert(
                ui,
                Kind::Error,
                &tr.t_args("gui-commits-cannot-read", &[Arg::text("file", file)]),
                &words::opt(tr, &view.commit_error).unwrap_or_default(),
                &[(&tr.t("gui-action-read-again"), Variant::Outline)],
            )
            .is_some();
            return answer;
        }
        CommitsFetch::Loaded => {}
    }
    let Some(details) = &view.commit else {
        return answer;
    };
    let segment = details.segments.get(view.segment_row as usize);
    let shown = match (subject, segment) {
        (Subject::Segment, Some(s)) => Some(s),
        _ => None,
    };
    ScrollArea::vertical()
        .id_salt((
            "commits-details",
            details.commit.generation,
            shown.map(|s| s.name.clone()),
        ))
        .max_height(height)
        .auto_shrink([false, true])
        .show(ui, |ui| {
            ui.spacing_mut().item_spacing.y = 10.0;
            match shown {
                Some(segment) => {
                    answer.jump = segment_details(
                        ui,
                        segment,
                        details,
                        view.documents.as_ref(),
                        &view.segment_merge_hints,
                        view.segment_disk_usage.as_ref(),
                    );
                }
                None => commit_details(
                    ui,
                    details,
                    &view.merge_hints,
                    view.disk_usage.as_ref(),
                    view.reader_open,
                ),
            }
        });
    answer
}

/// A commit whole: what it is, where it stands to the opened one, what its segments suggest
/// (CO-4), its user data, its bytes by what its files hold (CO-5) and its files.
fn commit_details(
    ui: &mut Ui,
    details: &GetCommitResult,
    merge_hints: &[Message],
    disk: Option<&DiskUsage>,
    reader_open: bool,
) {
    let tr = &crate::words::tr(ui.ctx());
    let commit = &details.commit;
    ui.vertical(|ui| {
        ui.spacing_mut().item_spacing.y = 4.0;
        theme::row(ui, 24.0, |ui| {
            ui.spacing_mut().item_spacing.x = 8.0;
            theme::truncated(ui, &commit.segments_file, 16.0, c().fg, true);
            if commit.current {
                theme::badge(ui, &tr.t("gui-commits-badge-opened"), Tone::Success);
            }
        });
        theme::paragraph(
            ui,
            tr.t_args(
                "common-commits-generation",
                &[
                    Arg::text("generation", commit.generation.to_string()),
                    Arg::text("version", commit.version.to_string()),
                    Arg::text("lucene", &commit.lucene_version),
                ],
            ),
            12.0,
            c().muted_fg,
        );
    });
    ui.vertical(|ui| {
        ui.spacing_mut().item_spacing.y = 4.0;
        pair(
            ui,
            &tr.t("common-column-segments"),
            &num(tr, commit.segment_count),
            92.0,
            false,
        );
        pair(
            ui,
            &tr.t("common-place-documents"),
            &tr.t_args(
                "gui-commits-docs-deleted",
                &[
                    Arg::number("docs", i64::from(commit.max_doc)),
                    Arg::number("deleted", i64::from(commit.del_count)),
                ],
            ),
            92.0,
            false,
        );
        if reader_open {
            let reader = tr.t(if commit.current {
                "gui-commits-reader-opened"
            } else {
                "gui-commits-reader-not-opened"
            });
            pair(ui, &tr.t("common-reader"), &reader, 92.0, false);
        }
    });
    if !merge_hints.is_empty() {
        theme::rule(ui);
        section(ui, &tr.t("common-commits-merge-hints"), "");
        hints(ui, tr, merge_hints);
    }
    theme::rule(ui);
    section(ui, &tr.t("common-column-user-data"), "");
    pairs(ui, &sorted(&commit.user_data), 80.0);
    if let Some(disk) = disk {
        theme::rule(ui);
        disk_usage(ui, tr, disk);
    }
    theme::rule(ui);
    section(
        ui,
        &tr.t("gui-commits-files"),
        &files_detail(tr, &details.files),
    );
    files(ui, &details.files, true);
}

/// Merge hints (CO-4), each with a warning icon and wrapped beside it; nothing without any.
fn hints(ui: &mut Ui, tr: &Tr, hints: &[Message]) {
    if hints.is_empty() {
        return;
    }
    ui.vertical(|ui| {
        ui.spacing_mut().item_spacing.y = 6.0;
        for hint in hints {
            ui.horizontal_top(|ui| {
                ui.spacing_mut().item_spacing.x = 8.0;
                theme::icon(ui, icons::ALERT_TRIANGLE, 13.0, c().amber);
                theme::paragraph(ui, words::text(tr, hint), 12.0, c().fg);
            });
        }
    });
}

/// A segment whole (CO-2): its documents and the jump to them, versions, generations,
/// diagnostics, attributes, formats, its bytes by what its files hold (CO-5) and its files;
/// answers whether its documents were asked for.
fn segment_details(
    ui: &mut Ui,
    segment: &Segment,
    details: &GetCommitResult,
    documents: Option<&CommitsJump>,
    merge_hints: &[Message],
    disk: Option<&DiskUsage>,
) -> bool {
    let tr = &crate::words::tr(ui.ctx());
    let version = segment.lucene_version.as_str();
    let mut jump = false;
    ui.vertical(|ui| {
        ui.spacing_mut().item_spacing.y = 4.0;
        theme::row(ui, 24.0, |ui| {
            ui.spacing_mut().item_spacing.x = 10.0;
            theme::label(ui, &segment.name, 16.0, c().fg, true);
            theme::truncated(
                ui,
                documents_span(tr, segment.doc_base, segment.max_doc),
                12.0,
                c().muted_fg,
                false,
            );
        });
        let min = segment
            .min_lucene_version
            .as_deref()
            .filter(|m| *m != version);
        let mut lucene = vec![
            Arg::text("version", version),
            Arg::text("codec", segment.codec.as_deref().unwrap_or(NONE)),
        ];
        let key = match min {
            Some(min) => {
                lucene.push(Arg::text("min", min));
                "gui-commits-lucene-codec-min"
            }
            None => "common-commits-lucene-codec",
        };
        theme::paragraph(ui, tr.t_args(key, &lucene), 12.0, c().muted_fg);
    });
    if let Some(documents) = documents.filter(|d| d.segment == segment.name) {
        ui.vertical(|ui| {
            ui.spacing_mut().item_spacing.y = 6.0;
            let button = ui
                .add_enabled_ui(documents.does.is_some(), |ui| {
                    theme::small_button(
                        ui,
                        &tr.t_args(
                            "gui-commits-documents-of",
                            &[Arg::text("segment", &segment.name)],
                        ),
                        Variant::Outline,
                    )
                })
                .inner;
            keys::cap(&button, "⏎");
            let button = match &documents.does {
                Some(does) => button.on_hover_text(capitalized(&words::text(tr, does))),
                None => button
                    .on_disabled_hover_text(words::opt(tr, &documents.note).unwrap_or_default()),
            };
            jump = button.clicked();
            if let Some(note) = &documents.note {
                theme::paragraph(ui, words::text(tr, note), 12.0, c().muted_fg);
            }
        });
    }
    ui.vertical(|ui| {
        ui.spacing_mut().item_spacing.y = 4.0;
        let mut deleted = tr.t_args(
            "common-commits-deleted",
            &[Arg::number("count", i64::from(segment.del_count))],
        );
        // Soft deletes came with Lucene 7.4, index sorting with 6.2, blocks with 9.10.
        if at_least(version, 7, 4) {
            deleted.push_str(" · ");
            deleted.push_str(&tr.t_args(
                "common-commits-soft-deleted",
                &[Arg::number("count", i64::from(segment.soft_del_count))],
            ));
        }
        pair(ui, &tr.t("common-column-deleted"), &deleted, 92.0, false);
        pair(
            ui,
            &tr.t("gui-commits-compound"),
            &yes_no(tr, segment.compound),
            92.0,
            false,
        );
        if at_least(version, 9, 10) {
            pair(
                ui,
                &tr.t("gui-commits-blocks"),
                &yes_no(tr, segment.has_blocks),
                92.0,
                false,
            );
        }
        pair(
            ui,
            &tr.t("common-column-size"),
            &segment
                .size_in_bytes
                .map_or_else(|| tr.t("common-unknown"), |b| size(tr, b)),
            92.0,
            false,
        );
        if at_least(version, 6, 2) {
            pair(
                ui,
                &tr.t("common-column-sorted-by"),
                &segment
                    .index_sort
                    .clone()
                    .unwrap_or_else(|| tr.t("common-commits-no-index-sort")),
                92.0,
                false,
            );
        }
        pair(
            ui,
            &tr.t("gui-commits-generations"),
            &tr.t_args(
                "gui-commits-generations-value",
                &[
                    Arg::text("deletes", generation(segment.del_gen)),
                    Arg::text("field-infos", generation(segment.field_infos_gen)),
                    Arg::text("doc-values", generation(segment.doc_values_gen)),
                ],
            ),
            92.0,
            false,
        );
        // Lucene 10.6 writes doc values overlays if its writer is set to (leia's ADR 0132).
        if at_least(version, 10, 6) {
            pair(
                ui,
                &tr.t("gui-commits-overlays"),
                &overlays(tr, segment.overlay_fields, segment.overlay_layers),
                92.0,
                false,
            );
        }
        pair(
            ui,
            &tr.t("gui-commits-id"),
            segment.id.as_deref().unwrap_or(NONE),
            92.0,
            true,
        );
    });
    hints(ui, tr, merge_hints);
    theme::rule(ui);
    section(ui, &tr.t("common-commits-diagnostics"), "");
    let diagnostics: Vec<(String, String)> = sorted(&segment.diagnostics)
        .into_iter()
        .map(|(k, v)| {
            let v = diagnostic(tr, &k, &v);
            (k, v)
        })
        .collect();
    pairs(ui, &diagnostics, 136.0);
    theme::rule(ui);
    section(ui, &tr.t("common-commits-attributes"), "");
    pairs(ui, &sorted(&segment.attributes), 136.0);
    // An index before Lucene 4 has no codec (leia's ADR 0045).
    if let Some(formats) = &segment.formats {
        theme::rule(ui);
        section(ui, &tr.t("common-commits-codec-formats"), "");
        let rows: Vec<(String, String)> = [
            ("common-commits-format-postings", Some(&formats.postings)),
            (
                "common-commits-format-doc-values",
                Some(&formats.doc_values),
            ),
            (
                "common-commits-format-stored-fields",
                Some(&formats.stored_fields),
            ),
            (
                "common-commits-format-term-vectors",
                Some(&formats.term_vectors),
            ),
            ("common-commits-format-norms", Some(&formats.norms)),
            ("common-commits-format-points", formats.points.as_ref()),
            (
                "common-commits-format-knn-vectors",
                formats.knn_vectors.as_ref(),
            ),
            (
                "common-commits-format-field-infos",
                Some(&formats.field_infos),
            ),
            (
                "common-commits-format-segment-info",
                Some(&formats.segment_info),
            ),
            ("common-commits-format-live-docs", Some(&formats.live_docs)),
            ("common-commits-format-compound", Some(&formats.compound)),
        ]
        .into_iter()
        .map(|(k, v)| (tr.t(k), v.map_or_else(|| NONE.to_owned(), Clone::clone)))
        .collect();
        pairs(ui, &rows, 96.0);
    }
    theme::rule(ui);
    section(ui, &tr.t("common-commits-field-formats"), "");
    if let Some(error) = &segment.field_infos_error {
        theme::paragraph(
            ui,
            tr.t_args("common-commits-unreadable", &[Arg::text("error", error)]),
            12.0,
            c().red,
        );
    } else {
        let kinds = field_formats(tr, &segment.field_formats);
        if kinds.is_empty() {
            theme::label(ui, tr.t("common-none"), 12.0, c().faint_fg, false);
        }
        for (kind, formats) in kinds {
            for (format, fields) in formats {
                ui.vertical(|ui| {
                    ui.spacing_mut().item_spacing.y = 2.0;
                    theme::row(ui, 16.0, |ui| {
                        ui.spacing_mut().item_spacing.x = 8.0;
                        theme::label(ui, &kind, 12.0, c().fg, true);
                        mono(ui, &format, c().blue);
                    });
                    theme::paragraph(ui, fields.join(", "), 12.0, c().muted_fg);
                });
            }
        }
    }
    let files_of: Vec<CommitFile> = details
        .files
        .iter()
        .filter(|f| f.segment.as_deref() == Some(segment.name.as_str()))
        .cloned()
        .collect();
    if let Some(disk) = disk {
        theme::rule(ui);
        disk_usage(ui, tr, disk);
    }
    theme::rule(ui);
    section(ui, &tr.t("gui-commits-files"), &files_detail(tr, &files_of));
    files(ui, &files_of, false);
    jump
}

fn section(ui: &mut Ui, title: &str, detail: &str) {
    theme::row(ui, 20.0, |ui| {
        ui.spacing_mut().item_spacing.x = 8.0;
        theme::label(ui, title, 13.0, c().fg, true);
        theme::truncated(ui, detail, 12.0, c().muted_fg, false);
    });
}

/// A key in a column of `width` and its value beside it, wrapped; in monospace if `mono`.
fn pair(ui: &mut Ui, key: &str, value: &str, width: f32, mono_value: bool) {
    ui.horizontal_top(|ui| {
        ui.spacing_mut().item_spacing.x = 8.0;
        ui.allocate_ui_with_layout(
            vec2(width, 16.0),
            Layout::left_to_right(Align::Center),
            |ui| {
                ui.set_width(width);
                theme::truncated(ui, key, 12.0, c().muted_fg, false);
            },
        );
        if mono_value {
            mono(ui, value, c().fg);
        } else {
            theme::paragraph(ui, value, 12.0, c().fg);
        }
    });
}

/// The pairs of a section, in monospace; "none" without.
fn pairs(ui: &mut Ui, items: &[(String, String)], width: f32) {
    if items.is_empty() {
        let tr = crate::words::tr(ui.ctx());
        theme::label(ui, tr.t("common-none"), 12.0, c().faint_fg, false);
        return;
    }
    ui.vertical(|ui| {
        ui.spacing_mut().item_spacing.y = 4.0;
        for (key, value) in items {
            pair(ui, key, value, width, true);
        }
    });
}

/// The files, each with its size, and with `with_segment` the segment it belongs to: the name on
/// one line, in what the size and the segment leave.
fn files(ui: &mut Ui, files: &[CommitFile], with_segment: bool) {
    let tr = &crate::words::tr(ui.ctx());
    if files.is_empty() {
        theme::label(ui, tr.t("common-none"), 12.0, c().faint_fg, false);
        return;
    }
    ui.vertical(|ui| {
        ui.spacing_mut().item_spacing.y = 4.0;
        let (name_w, size_w, segment_w) = file_columns(ui.available_width(), with_segment);
        for file in files {
            theme::row(ui, 18.0, |ui| {
                ui.spacing_mut().item_spacing.x = FILE_GAP;
                fixed(ui, name_w, Align::Min, |ui| {
                    mono_truncated(ui, &file.name, c().fg);
                });
                fixed(ui, size_w, Align::Max, |ui| match file.size {
                    Some(bytes) => theme::label(ui, size(tr, bytes), 12.0, c().muted_fg, false),
                    None => theme::label(
                        ui,
                        tr.t("common-commits-file-missing"),
                        12.0,
                        c().red,
                        false,
                    ),
                });
                if with_segment {
                    fixed(ui, segment_w, Align::Min, |ui| {
                        theme::truncated(
                            ui,
                            file.segment.as_deref().unwrap_or(""),
                            12.0,
                            c().faint_fg,
                            false,
                        );
                    });
                }
            });
        }
    });
}

/// The disk usage (CO-5): its size and files beside the heading, a row per group with its name, a
/// bar of its share, its size and its share, then what compound files and files without a size hide.
fn disk_usage(ui: &mut Ui, tr: &Tr, usage: &DiskUsage) {
    section(
        ui,
        &tr.t("common-commits-disk-usage"),
        &disk_detail(tr, usage),
    );
    ui.vertical(|ui| {
        ui.spacing_mut().item_spacing.y = 4.0;
        if usage.groups.is_empty() {
            theme::label(ui, tr.t("common-none"), 12.0, c().faint_fg, false);
        }
        let (name_w, bar_w, size_w, share_w) = disk_columns(ui.available_width());
        for group in &usage.groups {
            theme::row(ui, 18.0, |ui| {
                ui.spacing_mut().item_spacing.x = FILE_GAP;
                fixed(ui, name_w, Align::Min, |ui| {
                    theme::truncated(ui, words::text(tr, &group.name), 12.0, c().fg, false);
                });
                if bar_w > 0.0 {
                    fixed(ui, bar_w, Align::Min, |ui| {
                        share_bar(ui, bar_w, share_width(group.bytes, usage.bytes, bar_w));
                    });
                }
                fixed(ui, size_w, Align::Max, |ui| {
                    theme::label(ui, size(tr, group.bytes), 12.0, c().muted_fg, false);
                });
                fixed(ui, share_w, Align::Max, |ui| {
                    theme::label(ui, words::text(tr, &group.share), 12.0, c().muted_fg, false);
                });
            });
        }
        for note in &usage.notes {
            theme::paragraph(ui, words::text(tr, note), 12.0, c().muted_fg);
        }
    });
}

/// The disk usage's size and files: `1.0 MiB · 42 files`.
fn disk_detail(tr: &Tr, usage: &DiskUsage) -> String {
    format!(
        "{} · {}",
        size(tr, usage.bytes),
        crate::format::counted(tr, "common-count-files", usage.files)
    )
}

/// The narrowest bar of a share worth drawing; below it, the bar is left out.
const SHARE_BAR_MIN: f32 = 40.0;

/// The disk usage's columns in `width`: the name's, the bar's (0 without room), the size's and the
/// share's.
fn disk_columns(width: f32) -> (f32, f32, f32, f32) {
    let (name, size, share) = (104.0, 76.0, 36.0);
    let bar = (width - name - size - share - 3.0 * FILE_GAP).min(160.0);
    if bar >= SHARE_BAR_MIN {
        (name, bar, size, share)
    } else {
        (
            (width - size - share - 2.0 * FILE_GAP).max(40.0),
            0.0,
            size,
            share,
        )
    }
}

/// The width of `bytes`' share of `total` on a bar of `width`: 2 at least for any bytes.
fn share_width(bytes: i64, total: i64, width: f32) -> f32 {
    if bytes <= 0 || total <= 0 {
        return 0.0;
    }
    (width * bytes as f32 / total as f32).clamp(2.0, width)
}

/// A bar of a share: `filled` of `width` on its track.
fn share_bar(ui: &mut Ui, width: f32, filled: f32) {
    let (rect, _) = ui.allocate_exact_size(vec2(width, 6.0), egui::Sense::hover());
    let painter = ui.painter();
    painter.rect_filled(rect, egui::CornerRadius::same(3), c().accent);
    if filled > 0.0 {
        let part = egui::Rect::from_min_size(rect.min, vec2(filled, 6.0));
        painter.rect_filled(part, egui::CornerRadius::same(3), c().blue);
    }
}

/// The room between the files' columns.
const FILE_GAP: f32 = 12.0;

/// The files' columns in `width`: the name's, the size's and, `with_segment`, the segment's.
fn file_columns(width: f32, with_segment: bool) -> (f32, f32, f32) {
    let size = 76.0;
    let segment = if with_segment { 56.0 } else { 0.0 };
    let gaps = FILE_GAP * if with_segment { 2.0 } else { 1.0 };
    ((width - size - segment - gaps).max(60.0), size, segment)
}

/// A cell `width` wide, its content at `align`.
fn fixed<R>(ui: &mut Ui, width: f32, align: Align, add: impl FnOnce(&mut Ui) -> R) -> R {
    let layout = match align {
        Align::Max => Layout::right_to_left(Align::Center),
        _ => Layout::left_to_right(Align::Center),
    };
    ui.allocate_ui_with_layout(vec2(width, 18.0), layout, |ui| {
        ui.set_width(width);
        add(ui)
    })
    .inner
}

/// A monospace line cut short with "…" where it doesn't fit; its copy menu copies it whole.
fn mono_truncated(ui: &mut Ui, text: &str, color: egui::Color32) {
    let response = ui.add(
        egui::Label::new(
            egui::RichText::new(text)
                .monospace()
                .size(12.0)
                .color(color),
        )
        .truncate(),
    );
    theme::copy_menu(ui, &response, text.to_owned());
}

fn mono(ui: &mut Ui, text: &str, color: egui::Color32) {
    let response = ui.add(
        egui::Label::new(
            egui::RichText::new(text)
                .monospace()
                .size(12.0)
                .color(color),
        )
        .wrap(),
    );
    theme::copy_menu(ui, &response, text.to_owned());
}

// --- The words, those the TUI shows too (`common.ftl`'s `common-commits-*`, leia's ADR 0155) -------

fn yes_no(tr: &crate::i18n::Tr, b: bool) -> String {
    tr.t(if b { "common-yes" } else { "common-no" })
}

fn capitalized(s: &str) -> String {
    let mut chars = s.chars();
    chars.next().map_or_else(String::new, |first| {
        first.to_uppercase().chain(chars).collect()
    })
}

fn first_line(s: &str) -> &str {
    s.lines().next().unwrap_or("")
}

/// The pairs by key.
fn sorted(map: &HashMap<String, String>) -> Vec<(String, String)> {
    map.iter()
        .map(|(k, v)| (k.clone(), v.clone()))
        .collect::<BTreeMap<_, _>>()
        .into_iter()
        .collect()
}

/// The user data in one line: `key=value` pairs by key.
fn user_data(map: &HashMap<String, String>) -> String {
    sorted(map)
        .into_iter()
        .map(|(k, v)| format!("{k}={v}"))
        .collect::<Vec<_>>()
        .join(", ")
}

/// A size in bytes, as leia-client's `Units.size`: `351 B`, `524.6 KiB`, `1.0 MiB`.
/// The files' count and their size: `42 files · 1.0 MiB`; the size unknown if one's is.
fn files_detail(tr: &crate::i18n::Tr, files: &[CommitFile]) -> String {
    let total: Option<i64> = files.iter().map(|f| f.size).sum();
    let count = crate::format::counted(tr, "common-count-files", files.len());
    match total {
        Some(total) => format!("{count} · {}", size(tr, total)),
        None => tr.t_args(
            "gui-commits-files-size-unknown",
            &[Arg::text("count", count)],
        ),
    }
}

/// The documents of a segment that starts at `base`: `Documents 400–499`.
fn documents_span(tr: &crate::i18n::Tr, base: i32, max_doc: i32) -> String {
    tr.t_args(
        "common-commits-documents",
        &[
            Arg::number("count", i64::from(max_doc)),
            Arg::text("first", base.to_string()),
            Arg::text("last", (base + max_doc - 1).to_string()),
        ],
    )
}

fn generation(generation: Option<i64>) -> String {
    generation.map_or_else(|| NONE.to_owned(), |g| g.to_string())
}

/// The doc values overlays of a segment (leia's ADR 0132): `2 fields, 4 layers`; a dash without.
fn overlays(tr: &crate::i18n::Tr, fields: i32, layers: i32) -> String {
    if fields == 0 {
        return NONE.to_owned();
    }
    tr.t_args(
        "common-commits-overlays",
        &[
            Arg::number("fields", i64::from(fields)),
            Arg::number("layers", i64::from(layers)),
        ],
    )
}

/// Whether `version`, such as `4.10.4` or `2.x`, is `major.minor` or later; true for one that
/// doesn't parse, so that nothing is left out.
fn at_least(version: &str, major: u32, minor: u32) -> bool {
    let mut parts = version.splitn(3, '.');
    let Some(its_major) = parts.next().and_then(|p| p.parse::<u32>().ok()) else {
        return true;
    };
    let its_minor = parts
        .next()
        .and_then(|p| p.parse::<u32>().ok())
        .unwrap_or(0);
    if its_major != major {
        its_major > major
    } else {
        its_minor >= minor
    }
}

/// A diagnostic's value; Lucene's `timestamp` in milliseconds also as a UTC time.
fn diagnostic(tr: &crate::i18n::Tr, key: &str, value: &str) -> String {
    match value.parse::<i64>() {
        Ok(millis) if key == "timestamp" => tr.t_args(
            "common-commits-timestamp",
            &[Arg::text("value", value), Arg::date("time", millis)],
        ),
        _ => value.to_owned(),
    }
}

/// A kind of format a field uses: its postings', doc values' or vectors'.
type FormatOf = fn(&FieldFormats) -> Option<&String>;

/// The formats the fields of a segment use (leia's ADR 0037): for postings, doc values and KNN
/// vectors, in that order, each format by name with the fields that use it; a kind no field uses
/// is left out. Each kind in words.
fn field_formats(
    tr: &crate::i18n::Tr,
    fields: &[FieldFormats],
) -> Vec<(String, BTreeMap<String, Vec<String>>)> {
    let kinds: [(&'static str, FormatOf); 3] = [
        ("common-commits-format-postings", |f| f.postings.as_ref()),
        ("common-commits-format-doc-values", |f| {
            f.doc_values.as_ref()
        }),
        ("common-commits-format-knn-vectors", |f| {
            f.knn_vectors.as_ref()
        }),
    ];
    kinds
        .into_iter()
        .filter_map(|(kind, format)| {
            let mut of_format: BTreeMap<String, Vec<String>> = BTreeMap::new();
            for field in fields {
                if let Some(name) = format(field) {
                    of_format
                        .entry(name.clone())
                        .or_default()
                        .push(field.field.clone());
                }
            }
            (!of_format.is_empty()).then(|| (tr.t(kind), of_format))
        })
        .collect()
}

#[cfg(test)]
mod tests;
