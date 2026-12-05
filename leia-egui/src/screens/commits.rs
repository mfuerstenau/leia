//! The commits (features CO-1 to CO-3 of leia's `docs/ui/features.md`): the commits of each index
//! directory of the open path, newest first, the opened one marked and an unreadable one with why;
//! the selected commit whole, its segments in a table and the details of the commit or of the
//! segment, whichever was chosen last. All of it is the commits session's `CommitsView` (leia's
//! ADR 0145); this side keeps which of the two the details show, as the TUI does.
//!
//! It is the first place that needs no reader: an index opened without one shows its commits too.
//! The view says where a segment's documents are, or why they are nowhere; Enter on a segment, or
//! its Documents button, hands it to the documents, pinned (DO-6). The documents hand a document's
//! segment back (CO-3).

use std::collections::{BTreeMap, HashMap};

use egui::{Align, Key, Layout, Modifiers, ScrollArea, Ui, vec2};

use crate::{
    format::{count, num, size},
    icons, keys,
    methods::{
        MarkCommits, ReadCommitsAgain, RestoreCommits, SelectCommit, SelectCommitSegment,
        SelectCommitsIndex, ShowCommitsSegment, StartCommitsScreen,
    },
    protocol::{
        Commit, CommitFile, CommitsFetch, CommitsJump, CommitsMarkParams, CommitsRowParams,
        CommitsSegmentParams, CommitsView, FieldFormats, GetCommitResult, OpenIndexResult, Segment,
        SessionChanged, SessionParams, StartCommitsParams, UnreadableCommit,
    },
    rpc::{Call, Client},
    screens::{HandOff, documents},
    session::Session,
    shell,
    theme::{self, Tone, Variant, c},
    widgets::{
        alert::{Kind, alert},
        split,
        states::empty_state,
        table::{Column, HEADER, Height, ROW, Table, Width, Window},
    },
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
        let again = theme::small_button(ui, "Read again", Variant::Outline)
            .on_hover_text("Read the commits of this index directory again");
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
        let Some(view) = self.session.view().cloned() else {
            theme::page_header(
                ui,
                "Commits",
                "The commits of the index and their segments.",
            );
            if let Some(error) = &self.session.error {
                alert(
                    ui,
                    Kind::Error,
                    "The commits didn't start",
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
            alert(ui, Kind::Error, "That didn't work", &error.to_string(), &[]);
        }
        let mut out = None;
        match view.list {
            CommitsFetch::NotLoaded => {
                theme::row(ui, 20.0, |ui| {
                    ui.spacing_mut().item_spacing.x = 8.0;
                    theme::spinner(ui, 14.0);
                    theme::label(ui, "Reading the commits…", 13.0, c().muted_fg, false);
                });
            }
            CommitsFetch::Failed => {
                let error = view.list_error.as_deref().unwrap_or("");
                if alert(
                    ui,
                    Kind::Error,
                    "The commits can't be listed",
                    error,
                    &[("Read again", Variant::Outline)],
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
                    "No commits",
                    "This index directory has no segments_N file.",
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
                        "commits",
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
    let mut picked = None;
    theme::row(ui, 52.0, |ui| {
        ui.with_layout(Layout::right_to_left(Align::Center), |ui| {
            if view.indexes.len() > 1 {
                let shown = view
                    .indexes
                    .get(view.index_row as usize)
                    .map_or("", String::as_str);
                let width = if theme::compact(ui) { 150.0 } else { 200.0 };
                let combo = egui::ComboBox::from_id_salt("commits-index")
                    .width(width)
                    .selected_text(theme::text(shown, 13.0, c().fg, false))
                    .icon(crate::widgets::field::chevron)
                    .show_ui(ui, |ui| {
                        for (i, index) in view.indexes.iter().enumerate() {
                            if ui
                                .selectable_label(i as i32 == view.index_row, index)
                                .clicked()
                                && i as i32 != view.index_row
                            {
                                picked = Some(i as i32);
                            }
                        }
                    });
                theme::focus_ring(ui, &combo.response, theme::RADIUS);
                theme::label(ui, "Index", 12.0, c().muted_fg, false);
            }
            ui.with_layout(Layout::top_down(Align::Min), |ui| {
                ui.spacing_mut().item_spacing.y = 6.0;
                theme::label(ui, "Commits", 20.0, c().fg, true);
                theme::truncated(ui, subtitle(view, opened), 13.0, c().muted_fg, false);
            });
        });
    });
    picked
}

/// What is shown: the open path, its index directories or commits, and the opened commit.
fn subtitle(view: &CommitsView, opened: &OpenIndexResult) -> String {
    let mut parts = vec![shell::file_name(&opened.path).to_owned()];
    if view.indexes.len() > 1 {
        parts.push(format!("{} index directories", view.indexes.len()));
    } else if view.list == CommitsFetch::Loaded {
        parts.push(count(view.commits.len(), "commit"));
    }
    if !view.reader_open {
        parts.push("without a reader".to_owned());
    } else if let Some(current) = view.commits.iter().find(|c| c.current) {
        parts.push(format!("{} opened", current.segments_file));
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

const COMMIT_COLUMNS: [Column<'static>; 10] = [
    Column::left("", Width::Fixed(24.0)),
    Column::right("Gen", Width::Fixed(48.0)),
    Column::left("", Width::Fixed(16.0)),
    Column::left("File", Width::Fixed(120.0)),
    Column::right("Segments", Width::Fixed(76.0)),
    Column::right("Docs", Width::Fixed(64.0)),
    Column::right("Deleted", Width::Fixed(72.0)),
    Column::left("", Width::Fixed(16.0)),
    Column::left("Lucene", Width::Fixed(80.0)),
    Column::left("User data", Width::Fill(1.0)),
];

/// The commits (CO-1), the opened one marked; an unreadable one in red, with why.
fn commits_table(ui: &mut Ui, view: &CommitsView) -> crate::widgets::table::TableResponse {
    let rows = commit_rows(view);
    let window = Window {
        list: view.session * 1000 + i64::from(view.index_row),
        selected: usize::try_from(view.commit_row)
            .ok()
            .filter(|r| *r < rows.len()),
        ..Window::whole(&rows)
    };
    let height = if rows.len() <= COMMIT_ROWS {
        Height::Auto
    } else {
        Height::Fixed(HEADER + 1.0 + COMMIT_ROWS as f32 * ROW)
    };
    Table::new("commits-commits", &COMMIT_COLUMNS)
        .height(height)
        .show_copyable(
            ui,
            &window,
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
        )
}

fn commit_cell(ui: &mut Ui, commit: &Commit, column: usize) {
    let (fg, muted, faint) = (c().fg, c().muted_fg, c().faint_fg);
    match column {
        0 if commit.current => {
            theme::icon(ui, icons::CIRCLE_DOT, 13.0, c().green).on_hover_text("The opened commit");
        }
        1 => {
            theme::label(ui, commit.generation.to_string(), 12.0, muted, false);
        }
        3 => {
            theme::truncated(ui, &commit.segments_file, 13.0, fg, commit.current);
        }
        4 => {
            theme::label(ui, num(commit.segment_count), 12.0, fg, false);
        }
        5 => {
            theme::label(ui, num(commit.max_doc), 12.0, fg, false);
        }
        6 => {
            let color = if commit.del_count > 0 { fg } else { muted };
            theme::label(ui, num(commit.del_count), 12.0, color, false);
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

const SEGMENT_COLUMNS: [Column<'static>; 9] = [
    Column::left("Name", Width::Fixed(56.0)),
    Column::right("Docs", Width::Fixed(56.0)),
    Column::right("Base", Width::Fixed(56.0)),
    Column::right("Deleted", Width::Fixed(64.0)),
    Column::right("Size", Width::Fixed(84.0)),
    Column::left("", Width::Fixed(16.0)),
    Column::left("Lucene", Width::Fixed(64.0)),
    Column::left("Codec", Width::Fill(1.0)),
    Column::left("CFS", Width::Fixed(40.0)),
];

/// The selected commit's segments (CO-2); or why there are none to show.
fn segments_pane(
    ui: &mut Ui,
    view: &CommitsView,
    height: f32,
) -> crate::widgets::table::TableResponse {
    ui.spacing_mut().item_spacing.y = 8.0;
    let unreadable = selected_unreadable(view).is_some();
    let segments = view
        .commit
        .as_ref()
        .filter(|_| !unreadable)
        .map(|c| &c.segments[..]);
    theme::row(ui, 20.0, |ui| {
        ui.spacing_mut().item_spacing.x = 8.0;
        theme::label(ui, "Segments", 13.0, c().fg, true);
        if let Some(segments) = segments {
            theme::truncated(ui, segments_detail(segments), 12.0, c().muted_fg, false);
        }
    });
    if unreadable {
        empty_state(
            ui,
            icons::CIRCLE_X,
            "No segments",
            "This commit can't be read: the details say why.",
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
    let window = Window {
        list: view.commit.as_ref().map_or(0, |c| c.commit.generation),
        selected: usize::try_from(view.segment_row)
            .ok()
            .filter(|r| *r < segments.len()),
        ..Window::whole(segments)
    };
    let room = height - 28.0;
    let table_height = if HEADER + 1.0 + segments.len() as f32 * ROW <= room {
        Height::Auto
    } else {
        Height::Fixed(room)
    };
    Table::new("commits-segments", &SEGMENT_COLUMNS)
        .height(table_height)
        .show_copyable(
            ui,
            &window,
            |ui, s, column, _| segment_cell(ui, s, column),
            |s| {
                vec![
                    s.name.clone(),
                    s.max_doc.to_string(),
                    s.doc_base.to_string(),
                    s.del_count.to_string(),
                    s.size_in_bytes.map_or_else(String::new, size),
                    String::new(),
                    s.lucene_version.clone(),
                    s.codec.clone().unwrap_or_default(),
                    yes_no(s.compound).to_owned(),
                ]
            },
        )
}

fn segment_cell(ui: &mut Ui, s: &Segment, column: usize) {
    let (fg, muted, faint) = (c().fg, c().muted_fg, c().faint_fg);
    match column {
        0 => {
            theme::truncated(ui, &s.name, 13.0, fg, true);
        }
        1 => {
            theme::label(ui, num(s.max_doc), 12.0, fg, false);
        }
        2 => {
            theme::label(ui, num(s.doc_base), 12.0, muted, false);
        }
        3 => {
            let color = if s.del_count > 0 { fg } else { muted };
            theme::label(ui, num(s.del_count), 12.0, color, false);
        }
        4 => match s.size_in_bytes {
            Some(bytes) => {
                theme::label(ui, size(bytes), 12.0, fg, false);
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
            theme::label(ui, yes_no(s.compound), 12.0, muted, false);
        }
        _ => {}
    }
}

/// The segments' count and the documents they span: `3 · documents 0–499`.
fn segments_detail(segments: &[Segment]) -> String {
    let docs: i64 = segments.iter().map(|s| i64::from(s.max_doc)).sum();
    if docs == 0 {
        return segments.len().to_string();
    }
    format!("{} · documents 0–{}", segments.len(), docs - 1)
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
    let mut answer = DetailsAnswer::default();
    if let Some(unreadable) = selected_unreadable(view) {
        theme::label(ui, &unreadable.segments_file, 16.0, c().fg, true);
        ui.add_space(8.0);
        theme::paragraph(ui, "Could not be read:", 12.0, c().red);
        theme::paragraph(ui, &unreadable.message, 12.0, c().red);
        return answer;
    }
    match view.details {
        CommitsFetch::NotLoaded => {
            theme::row(ui, 20.0, |ui| {
                ui.spacing_mut().item_spacing.x = 8.0;
                theme::spinner(ui, 14.0);
                theme::label(ui, "Reading the commit…", 13.0, c().muted_fg, false);
            });
            return answer;
        }
        CommitsFetch::Failed => {
            let file = view
                .commits
                .get(view.commit_row as usize)
                .map_or("The commit", |c| c.segments_file.as_str());
            answer.read_again = alert(
                ui,
                Kind::Error,
                &format!("{file} can't be read"),
                view.commit_error.as_deref().unwrap_or(""),
                &[("Read again", Variant::Outline)],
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
                    answer.jump = segment_details(ui, segment, details, view.documents.as_ref());
                }
                None => commit_details(ui, details, view.reader_open),
            }
        });
    answer
}

/// A commit whole: what it is, where it stands to the opened one, its user data and its files.
fn commit_details(ui: &mut Ui, details: &GetCommitResult, reader_open: bool) {
    let commit = &details.commit;
    ui.vertical(|ui| {
        ui.spacing_mut().item_spacing.y = 4.0;
        theme::row(ui, 24.0, |ui| {
            ui.spacing_mut().item_spacing.x = 8.0;
            theme::truncated(ui, &commit.segments_file, 16.0, c().fg, true);
            if commit.current {
                theme::badge(ui, "opened", Tone::Success);
            }
        });
        theme::paragraph(
            ui,
            format!(
                "Generation {} · version {} · Lucene {}",
                commit.generation, commit.version, commit.lucene_version
            ),
            12.0,
            c().muted_fg,
        );
    });
    ui.vertical(|ui| {
        ui.spacing_mut().item_spacing.y = 4.0;
        pair(ui, "Segments", &num(commit.segment_count), 92.0, false);
        pair(
            ui,
            "Documents",
            &format!(
                "{} · {} deleted",
                num(commit.max_doc),
                num(commit.del_count)
            ),
            92.0,
            false,
        );
        if reader_open {
            let reader = if commit.current {
                "the opened commit"
            } else {
                "not the opened commit: its documents aren't on the other screens"
            };
            pair(ui, "Reader", reader, 92.0, false);
        }
    });
    theme::rule(ui);
    section(ui, "User data", "");
    pairs(ui, &sorted(&commit.user_data), 80.0);
    theme::rule(ui);
    section(ui, "Files", &files_detail(&details.files));
    files(ui, &details.files, true);
}

/// A segment whole (CO-2): its documents and the jump to them, versions, generations,
/// diagnostics, attributes, formats and files; answers whether its documents were asked for.
fn segment_details(
    ui: &mut Ui,
    segment: &Segment,
    details: &GetCommitResult,
    documents: Option<&CommitsJump>,
) -> bool {
    let version = segment.lucene_version.as_str();
    let mut jump = false;
    ui.vertical(|ui| {
        ui.spacing_mut().item_spacing.y = 4.0;
        theme::row(ui, 24.0, |ui| {
            ui.spacing_mut().item_spacing.x = 10.0;
            theme::label(ui, &segment.name, 16.0, c().fg, true);
            theme::truncated(
                ui,
                documents_span(segment.doc_base, segment.max_doc),
                12.0,
                c().muted_fg,
                false,
            );
        });
        let min = segment
            .min_lucene_version
            .as_deref()
            .filter(|m| *m != version)
            .map(|m| format!(" (parts from {m})"))
            .unwrap_or_default();
        theme::paragraph(
            ui,
            format!(
                "Lucene {version}{min} · codec {}",
                segment.codec.as_deref().unwrap_or(NONE)
            ),
            12.0,
            c().muted_fg,
        );
    });
    if let Some(documents) = documents.filter(|d| d.segment == segment.name) {
        ui.vertical(|ui| {
            ui.spacing_mut().item_spacing.y = 6.0;
            let button = ui
                .add_enabled_ui(documents.does.is_some(), |ui| {
                    theme::small_button(
                        ui,
                        &format!("Documents of {}", segment.name),
                        Variant::Outline,
                    )
                })
                .inner;
            keys::cap(&button, "⏎");
            let button = match &documents.does {
                Some(does) => button.on_hover_text(capitalized(does)),
                None => button.on_disabled_hover_text(documents.note.clone().unwrap_or_default()),
            };
            jump = button.clicked();
            if let Some(note) = &documents.note {
                theme::paragraph(ui, note, 12.0, c().muted_fg);
            }
        });
    }
    ui.vertical(|ui| {
        ui.spacing_mut().item_spacing.y = 4.0;
        let mut deleted = format!("{} deleted", num(segment.del_count));
        // Soft deletes came with Lucene 7.4, index sorting with 6.2, blocks with 9.10.
        if at_least(version, 7, 4) {
            deleted.push_str(&format!(" · {} soft-deleted", num(segment.soft_del_count)));
        }
        pair(ui, "Deleted", &deleted, 92.0, false);
        pair(ui, "Compound", yes_no(segment.compound), 92.0, false);
        if at_least(version, 9, 10) {
            pair(ui, "Blocks", yes_no(segment.has_blocks), 92.0, false);
        }
        pair(
            ui,
            "Size",
            &segment
                .size_in_bytes
                .map_or_else(|| "unknown".to_owned(), size),
            92.0,
            false,
        );
        if at_least(version, 6, 2) {
            pair(
                ui,
                "Sorted by",
                segment
                    .index_sort
                    .as_deref()
                    .unwrap_or("document id (no index sort)"),
                92.0,
                false,
            );
        }
        pair(
            ui,
            "Generations",
            &format!(
                "deletes {} · field infos {} · doc values {}",
                generation(segment.del_gen),
                generation(segment.field_infos_gen),
                generation(segment.doc_values_gen)
            ),
            92.0,
            false,
        );
        // Lucene 10.6 writes doc values overlays if its writer is set to (leia's ADR 0132).
        if at_least(version, 10, 6) {
            pair(
                ui,
                "Overlays",
                &overlays(segment.overlay_fields, segment.overlay_layers),
                92.0,
                false,
            );
        }
        pair(ui, "Id", segment.id.as_deref().unwrap_or(NONE), 92.0, true);
    });
    theme::rule(ui);
    section(ui, "Diagnostics", "");
    let diagnostics: Vec<(String, String)> = sorted(&segment.diagnostics)
        .into_iter()
        .map(|(k, v)| {
            let v = diagnostic(&k, &v);
            (k, v)
        })
        .collect();
    pairs(ui, &diagnostics, 136.0);
    theme::rule(ui);
    section(ui, "Attributes", "");
    pairs(ui, &sorted(&segment.attributes), 136.0);
    // An index before Lucene 4 has no codec (leia's ADR 0045).
    if let Some(formats) = &segment.formats {
        theme::rule(ui);
        section(ui, "Codec formats", "");
        let rows: Vec<(String, String)> = [
            ("postings", Some(&formats.postings)),
            ("doc values", Some(&formats.doc_values)),
            ("stored fields", Some(&formats.stored_fields)),
            ("term vectors", Some(&formats.term_vectors)),
            ("norms", Some(&formats.norms)),
            ("points", formats.points.as_ref()),
            ("KNN vectors", formats.knn_vectors.as_ref()),
            ("field infos", Some(&formats.field_infos)),
            ("segment info", Some(&formats.segment_info)),
            ("live docs", Some(&formats.live_docs)),
            ("compound", Some(&formats.compound)),
        ]
        .into_iter()
        .map(|(k, v)| {
            (
                k.to_owned(),
                v.map_or_else(|| NONE.to_owned(), Clone::clone),
            )
        })
        .collect();
        pairs(ui, &rows, 96.0);
    }
    theme::rule(ui);
    section(ui, "Field formats", "");
    if let Some(error) = &segment.field_infos_error {
        theme::paragraph(ui, format!("Could not be read: {error}"), 12.0, c().red);
    } else {
        let kinds = field_formats(&segment.field_formats);
        if kinds.is_empty() {
            theme::label(ui, "none", 12.0, c().faint_fg, false);
        }
        for (kind, formats) in kinds {
            for (format, fields) in formats {
                ui.vertical(|ui| {
                    ui.spacing_mut().item_spacing.y = 2.0;
                    theme::row(ui, 16.0, |ui| {
                        ui.spacing_mut().item_spacing.x = 8.0;
                        theme::label(ui, kind, 12.0, c().fg, true);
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
    theme::rule(ui);
    section(ui, "Files", &files_detail(&files_of));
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
        theme::label(ui, "none", 12.0, c().faint_fg, false);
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
    if files.is_empty() {
        theme::label(ui, "none", 12.0, c().faint_fg, false);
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
                    Some(bytes) => theme::label(ui, size(bytes), 12.0, c().muted_fg, false),
                    None => theme::label(ui, "missing", 12.0, c().red, false),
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

// --- The words, as the TUI's (leia-tui's `Commits`, leia-client's `CommitText`) -------------------

/// `n` and the noun, in the plural unless `n` is 1.
fn yes_no(b: bool) -> &'static str {
    if b { "yes" } else { "no" }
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
fn files_detail(files: &[CommitFile]) -> String {
    let total: Option<i64> = files.iter().map(|f| f.size).sum();
    let count = count(files.len(), "file");
    match total {
        Some(total) => format!("{count} · {}", size(total)),
        None => format!("{count} · size unknown"),
    }
}

/// The documents of a segment that starts at `base`: `Documents 400–499`.
fn documents_span(base: i32, max_doc: i32) -> String {
    match max_doc {
        0 => "No documents".to_owned(),
        1 => format!("Document {base}"),
        _ => format!("Documents {base}–{}", base + max_doc - 1),
    }
}

fn generation(generation: Option<i64>) -> String {
    generation.map_or_else(|| NONE.to_owned(), |g| g.to_string())
}

/// The doc values overlays of a segment (leia's ADR 0132): `2 fields, 4 layers`; a dash without.
fn overlays(fields: i32, layers: i32) -> String {
    if fields == 0 {
        return NONE.to_owned();
    }
    let fields = if fields == 1 {
        "1 field".to_owned()
    } else {
        format!("{fields} fields")
    };
    let layers = if layers == 1 {
        "1 layer".to_owned()
    } else {
        format!("{layers} layers")
    };
    format!("{fields}, {layers}")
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
fn diagnostic(key: &str, value: &str) -> String {
    match value.parse::<i64>() {
        Ok(millis) if key == "timestamp" => format!("{value} ({})", utc_time(millis)),
        _ => value.to_owned(),
    }
}

/// `2026-11-30 00:47:15 UTC`, as leia-client's `Units.utcTime`.
fn utc_time(millis: i64) -> String {
    let seconds = millis.div_euclid(1000);
    let (days, of_day) = (seconds.div_euclid(86_400), seconds.rem_euclid(86_400));
    // Howard Hinnant's days_from_civil, backwards.
    let z = days + 719_468;
    let era = z.div_euclid(146_097);
    let doe = z.rem_euclid(146_097);
    let yoe = (doe - doe / 1460 + doe / 36_524 - doe / 146_096) / 365;
    let doy = doe - (365 * yoe + yoe / 4 - yoe / 100);
    let mp = (5 * doy + 2) / 153;
    let day = doy - (153 * mp + 2) / 5 + 1;
    let month = if mp < 10 { mp + 3 } else { mp - 9 };
    let year = yoe + era * 400 + i64::from(month <= 2);
    format!(
        "{year:04}-{month:02}-{day:02} {:02}:{:02}:{:02} UTC",
        of_day / 3600,
        of_day % 3600 / 60,
        of_day % 60
    )
}

/// A kind of format a field uses: its postings', doc values' or vectors'.
type FormatOf = fn(&FieldFormats) -> Option<&String>;

/// The formats the fields of a segment use (leia's ADR 0037): for postings, doc values and KNN
/// vectors, in that order, each format by name with the fields that use it; a kind no field uses
/// is left out.
fn field_formats(fields: &[FieldFormats]) -> Vec<(&'static str, BTreeMap<String, Vec<String>>)> {
    let kinds: [(&'static str, FormatOf); 3] = [
        ("postings", |f| f.postings.as_ref()),
        ("doc values", |f| f.doc_values.as_ref()),
        ("KNN vectors", |f| f.knn_vectors.as_ref()),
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
            (!of_format.is_empty()).then_some((kind, of_format))
        })
        .collect()
}

#[cfg(test)]
mod tests;
