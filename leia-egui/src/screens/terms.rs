//! The terms and the index structures (features TE-1 to TE-10 of leia's `docs/ui/features.md`):
//! the fields that have postings, points, vectors or doc values; a field's terms around a typed
//! term and the selected term's postings, through the documents' filter where one is set; a point
//! field's BKD tree down to a leaf's points; a vector field's HNSW graphs, a node's neighbours and
//! the walk from node to node; a field's doc values as a whole, a sorted field's values around a
//! typed one, their count and their comparison with the terms (leia's ADR 0167). All of it is the terms session's `TermsView` (leia's ADR 0140, ADR 0141):
//! each long list a window around its selection, which the tables move by selecting.
//!
//! A posting, point or node leads to its document on the documents, a posting with where its term
//! occurs; the other jumps out (a term to the search, the export) come with their screens.

use egui::{Align, Id, Key, Layout, Modifiers, Ui, vec2};

use crate::{
    format::{self, NONE, num},
    i18n::Arg,
    list_sort,
    methods::{
        CancelTermsDocValues, CompareTermsDocValues, CountTermsDocValues, FilterTerms, FocusTerms,
        MarkTerms, NumberTermsDocValues, OpenTermsRow, OrderTerms, RestoreTerms, ScrollTerms,
        SeekTerms, SelectTermsRow, ShowTermsField, ShowTermsNode, StartTermsScreen,
        StepTermsPosting, WalkBackTerms,
    },
    protocol::{
        BytesValue, DocValueEntry, DocValuesNumber, DocValuesType, Feature, IndexField,
        IndexOptions, KnnGraphNeighbour, KnnGraphRow, KnnGraphRowKind, LeafPoint, ListColumn,
        OpenIndexResult, PointEncoding, PointTreeRow, PointValue, Posting, SessionChanged,
        SessionParams, StartTermsParams, TermEntry, TermsColumn, TermsDocValueList,
        TermsDocValueSearch, TermsDocValues, TermsDocValuesComparison, TermsDocValuesStats,
        TermsDocumentKind, TermsFieldRow, TermsFilterParams, TermsFocusParams, TermsHit,
        TermsKnnGraph, TermsMarkParams, TermsNodeParams, TermsNumberParams, TermsOpen,
        TermsOrderParams, TermsPointTree, TermsPostingList, TermsRowKind, TermsRowParams,
        TermsScrollParams, TermsSeekParams, TermsShowParams, TermsStepParams, TermsTermList,
        TermsView, VectorEncoding, VectorSimilarity,
    },
    rpc::{Call, Client},
    session::Session,
    values::ValueTexts,
    widgets::jobs::{Job, job_row},
    words,
};
use leia_widgets::{
    alert::{Kind, alert},
    bands::{self, Foot},
    field::{TextField, select},
    icons, split, states,
    table::{Column, Height, Sort, SortKey, Table, TableResponse, WholeRows, Width, Windowed},
    theme::{self, Tone, Variant, c},
};

use super::{Nav, documents, search};

/// The rows the session sends on each side of a selection (ADR 0141): a few screens' worth.
const WINDOW: i32 = 100;
/// The fields' column, beside the other two.
const FIELDS_W: f32 = 212.0;
/// Below this width, the field is a select above the two lists.
const NARROW: f32 = 860.0;
/// The lists' height at least, and in a compact width each.
const MIN_HEIGHT: f32 = 420.0;
const STACKED_HEIGHT: f32 = 420.0;

/// A hand-off to the terms: a field's row of a kind, its terms around a term.
#[derive(Clone, Debug)]
pub struct Show {
    pub field: String,
    pub kind: TermsRowKind,
    pub term: Option<BytesValue>,
    /// A graph's node, by its document: the documents' jump from a vector.
    pub node: Option<i32>,
}

#[derive(Default)]
pub struct TermsScreen {
    session: Session<TermsView>,
    /// A hand-off, sent once the session is live.
    pending: Option<Show>,
    /// The seek line as typed, and the list whose `from` it shows.
    seek: String,
    seek_list: Option<i64>,
    points: ValueTexts,
    focus: FocusSync,
    /// A search of the selected term, asked in this frame (SE-5 from TE-2).
    search_out: Option<search::Show>,
    /// The terms of this field to export, asked in this frame (XC-1 from TE-1).
    export_out: Option<String>,
    /// The fields' filter as typed: the fields whose name has it, in any case.
    field_filter: String,
}

impl TermsScreen {
    /// The search the terms asked for, once.
    pub fn take_search(&mut self) -> Option<search::Show> {
        self.search_out.take()
    }

    /// The field whose terms the terms asked to export, once.
    pub fn take_export(&mut self) -> Option<String> {
        self.export_out.take()
    }

    /// Starts the terms' session once they are shown, and again once leia ended it, as it does
    /// when another index opens.
    pub fn ensure_started(&mut self, client: &impl Call) {
        self.session.ensure_started(client, |c| {
            c.call::<StartTermsScreen>(StartTermsParams {
                window: Some(WINDOW),
                filter: None,
            })
        });
    }

    /// Another index opened: a start that failed is tried again for it; the point texts and a
    /// hand-off were the last one's.
    pub fn index_changed(&mut self) {
        if self.session.view().is_none() && self.session.error.is_some() && !self.session.busy() {
            self.session.forget();
        }
        self.points = ValueTexts::default();
        self.pending = None;
    }

    /// Whether the first view is still to come.
    pub fn waiting(&self) -> bool {
        self.session.view().is_none() && self.session.error.is_none()
    }

    /// Whether a call is in flight or leia fetches for the view.
    pub fn busy(&self) -> bool {
        self.session.busy()
            || self.pending.is_some()
            || self.points.busy()
            || self
                .session
                .view()
                .is_some_and(|v| v.loading || v.waiting || v.stepping)
    }

    /// Takes the answers and this frame's notifications, and sends a hand-off once it can.
    pub fn poll(&mut self, client: &impl Call, changes: &[SessionChanged]) {
        self.session.update(client, changes);
        self.points.poll();
        if let Some(session) = self.live().map(|v| v.session)
            && let Some(show) = self.pending.take()
        {
            match show.node {
                Some(doc_id) if show.kind == TermsRowKind::Graph => {
                    self.session
                        .push(client.call::<ShowTermsNode>(TermsNodeParams {
                            session,
                            field: show.field,
                            doc_id,
                        }));
                }
                _ => self
                    .session
                    .push(client.call::<ShowTermsField>(show_params(session, show))),
            }
        }
    }

    /// The posting the walk of the documents is at, and whether a step waits for the next page.
    pub fn hit(&self) -> Option<(&TermsHit, bool)> {
        let view = self.live()?;
        Some((view.hit.as_ref()?, view.stepping))
    }

    /// Whether a call is in flight: a step's view is still to come.
    pub fn calling(&self) -> bool {
        self.session.busy()
    }

    /// Steps to the next or previous posting of the selected term, as the documents' walk does.
    pub fn step_posting(&mut self, client: &impl Call, forward: bool) -> bool {
        let Some(session) = self.live().map(|v| v.session) else {
            return false;
        };
        self.session
            .push(client.call::<StepTermsPosting>(TermsStepParams { session, forward }));
        true
    }

    /// The documents' filter, for the postings to be marked with or narrowed to (ADR 0032).
    pub fn set_filter(&mut self, client: &impl Call, filter: Option<i64>) {
        let Some(view) = self.live() else {
            return;
        };
        if view.filter == filter {
            return;
        }
        let only = filter.is_some() && view.only_filtered;
        let session = view.session;
        self.session
            .push(client.call::<FilterTerms>(TermsFilterParams {
                session,
                filter,
                only_filtered: only,
            }));
    }

    /// Shows a field's row of a kind, from a term on: a hand-off from another screen.
    pub fn show(&mut self, show: Show) {
        self.pending = Some(show);
    }

    /// Keeps where the view is under `mark`, before a hand-off leaves it (MK-1); whether it could.
    pub fn mark(&mut self, client: &impl Call, mark: i64) -> bool {
        let Some(session) = self.live().map(|v| v.session) else {
            return false;
        };
        self.session
            .push(client.call::<MarkTerms>(TermsMarkParams { session, mark }));
        true
    }

    /// Brings the view back to where `mark` kept it.
    pub fn restore(&mut self, client: &impl Call, mark: i64) {
        if let Some(session) = self.live().map(|v| v.session) {
            self.session
                .push(client.call::<RestoreTerms>(TermsMarkParams { session, mark }));
        }
    }

    /// The live view, for an operation: none once leia ended the session.
    fn live(&self) -> Option<&TermsView> {
        self.session.view().filter(|_| !self.session.closed())
    }

    fn select(&mut self, client: &impl Call, column: TermsColumn, row: usize) {
        if let Some(session) = self.live().map(|v| v.session) {
            self.session
                .push(client.call::<SelectTermsRow>(TermsRowParams {
                    session,
                    column,
                    row: row as i32,
                }));
        }
    }

    /// The rows of `column` in view reach past its window: the session moves the window there, and
    /// fetches the next page at the end; the selection stays (ADR 0153).
    fn scroll(&mut self, client: &impl Call, column: TermsColumn, row: usize) {
        if let Some(session) = self.live().map(|v| v.session) {
            self.session
                .push(client.call::<ScrollTerms>(TermsScrollParams {
                    session,
                    column,
                    row: row as i32,
                }));
        }
    }

    /// Sorts `column`'s list by `by`, or back to its own order (ADR 0170): leia loads it whole first.
    fn order(
        &mut self,
        client: &impl Call,
        column: TermsColumn,
        by: Option<ListColumn>,
        descending: bool,
    ) {
        if let Some(session) = self.live().map(|v| v.session) {
            self.session
                .push(client.call::<OrderTerms>(TermsOrderParams {
                    session,
                    column,
                    by,
                    descending,
                }));
        }
    }

    fn focus_column(&mut self, client: &impl Call, column: TermsColumn) {
        if let Some(session) = self.live().map(|v| v.session) {
            self.session
                .push(client.call::<FocusTerms>(TermsFocusParams { session, column }));
        }
    }

    fn open(&mut self, client: &impl Call) {
        if let Some(session) = self.live().map(|v| v.session) {
            self.session
                .push(client.call::<OpenTermsRow>(SessionParams { session }));
        }
    }

    fn walk_back(&mut self, client: &impl Call) {
        if let Some(session) = self.live().map(|v| v.session) {
            self.session
                .push(client.call::<WalkBackTerms>(SessionParams { session }));
        }
    }

    fn seek(&mut self, client: &impl Call, text: String) {
        if let Some(session) = self.live().map(|v| v.session) {
            self.session
                .push(client.call::<SeekTerms>(TermsSeekParams { session, text }));
        }
    }

    /// Counts the selected row's doc values (TE-9), compares them with the terms (TE-10), or stops
    /// the count and the comparison that run.
    fn doc_values_op(&mut self, client: &impl Call, op: DocValuesOp) {
        if let Some(session) = self.live().map(|v| v.session) {
            let params = SessionParams { session };
            let call = match op {
                DocValuesOp::Count => client.call::<CountTermsDocValues>(params),
                DocValuesOp::Compare => client.call::<CompareTermsDocValues>(params),
                DocValuesOp::Cancel => client.call::<CancelTermsDocValues>(params),
            };
            self.session.push(call);
        }
    }

    /// Reads the doc values rows' numbers as `number`.
    fn number(&mut self, client: &impl Call, number: DocValuesNumber) {
        if let Some(session) = self.live().map(|v| v.session) {
            self.session
                .push(client.call::<NumberTermsDocValues>(TermsNumberParams { session, number }));
        }
    }

    fn only_filtered(&mut self, client: &impl Call, filter: i64, only: bool) {
        if let Some(session) = self.live().map(|v| v.session) {
            self.session
                .push(client.call::<FilterTerms>(TermsFilterParams {
                    session,
                    filter: Some(filter),
                    only_filtered: only,
                }));
        }
    }

    /// Draws the terms of `opened`; answers a hand-off to the documents, if one was asked for.
    /// Draws the terms of `opened`; `export_blocked` says why a field's terms can't be exported
    /// now. Answers a document to show, if one was asked for.
    pub fn ui(
        &mut self,
        ui: &mut Ui,
        client: &Client,
        opened: &OpenIndexResult,
        export_blocked: Option<&str>,
    ) -> Option<documents::Show> {
        let tr = &crate::words::tr(ui.ctx());
        let Some(view) = self.session.view().cloned() else {
            theme::page_header(ui, &Nav::Terms.title(tr), &tr.t("gui-terms-description"));
            if let Some(error) = &self.session.error {
                alert(
                    ui,
                    Kind::Error,
                    &tr.t("gui-terms-not-started"),
                    &error.message,
                    &[],
                );
            } else {
                theme::spinner(ui, 16.0);
            }
            return None;
        };
        self.follow_seek(&view);
        theme::page_header(
            ui,
            &Nav::Terms.title(tr),
            &format!(
                "{} · {}",
                crate::shell::file_name(&opened.path),
                fields_caption(tr, field_count(&view.rows))
            ),
        );
        if let Some(error) = &self.session.error {
            alert(
                ui,
                Kind::Error,
                &tr.t("gui-error-didnt-work"),
                &error.text(tr),
                &[],
            );
        }
        if let Some(note) = words::opt(tr, &view.note) {
            theme::row(ui, 18.0, |ui| {
                ui.spacing_mut().item_spacing.x = 8.0;
                theme::icon(ui, icons::INFO, 13.0, c().muted_fg);
                theme::label(ui, note, 12.0, c().muted_fg, false);
            });
        }
        if view.rows.is_empty() {
            ui.add_space(40.0);
            states::empty_state(
                ui,
                icons::INBOX,
                &tr.t("gui-terms-no-fields-title"),
                &tr.t("gui-terms-no-fields-body"),
                &[],
            );
            return None;
        }
        if let Some(tree) = &view.point_tree {
            let shown: Vec<(&str, &PointValue)> = shown_points(tree)
                .into_iter()
                .map(|p| (tree.field.as_str(), p))
                .collect();
            self.points.ask(client, &shown, &[]);
        }
        self.keys(ui, client, &view);

        let compact = theme::compact(ui);
        let narrow = ui.available_width() < NARROW;
        let height = if compact {
            STACKED_HEIGHT
        } else {
            theme::room_below(ui, MIN_HEIGHT)
        };
        let ctx = PaneCtx {
            features: &opened.features,
            height,
            points: &self.points,
            export_blocked,
        };
        let mut asked = Asked::default();
        let mut seek = self.seek.clone();
        if narrow {
            if let Some(row) = field_select(ui, &view) {
                asked.select = Some((TermsColumn::Fields, row));
            }
            let (middle, details) = split::split(
                ui,
                "terms", // not words: the split's id
                (ui.available_width() - 49.0) / 2.0,
                260.0,
                |ui| middle(ui, &view, &ctx, &mut seek),
                |ui| details(ui, &view, &ctx),
            );
            asked.take(TermsColumn::Terms, middle);
            asked.take(TermsColumn::Postings, details);
        } else {
            ui.horizontal_top(|ui| {
                ui.spacing_mut().item_spacing.x = 20.0;
                let filter = &mut self.field_filter;
                let fields = ui
                    .allocate_ui_with_layout(
                        vec2(FIELDS_W, height),
                        Layout::top_down(Align::Min),
                        |ui| {
                            ui.set_width(FIELDS_W);
                            fields_column(ui, &view, &ctx, filter)
                        },
                    )
                    .inner;
                asked.take(TermsColumn::Fields, fields);
                ui.vertical(|ui| {
                    ui.set_width(ui.available_width());
                    let (middle, details) = split::split(
                        ui,
                        "terms", // not words: the split's id
                        (ui.available_width() - 49.0) * 0.48,
                        260.0,
                        |ui| middle(ui, &view, &ctx, &mut seek),
                        |ui| details(ui, &view, &ctx),
                    );
                    asked.take(TermsColumn::Terms, middle);
                    asked.take(TermsColumn::Postings, details);
                });
            });
        }
        self.act(ui, client, &view, asked, seek)
    }

    /// The seek line shows where the terms start, until the user types another.
    fn follow_seek(&mut self, view: &TermsView) {
        let (list, from) = sought(view);
        if list != self.seek_list {
            self.seek_list = list;
            self.seek = from
                .filter(|from| !from.binary)
                .map(|from| from.value.clone())
                .unwrap_or_default();
        }
    }

    /// The screen's keys: Backspace walks back on a graph, Ctrl+Shift+F shows only the filter's
    /// postings or all; Ctrl+F (to the seek line) is the seek line's own.
    fn keys(&mut self, ui: &mut Ui, client: &impl Call, view: &TermsView) {
        if let Some(filter) = view.filter
            && ui.input_mut(|i| i.consume_key(Modifiers::CTRL | Modifiers::SHIFT, Key::F))
        {
            self.only_filtered(client, filter, !view.only_filtered);
        }
        let on_details = ui.memory(|m| m.focused()) == Some(table_id(TermsColumn::Postings));
        if on_details
            && view.graph.as_ref().is_some_and(|g| g.walk.len() > 1)
            && ui.input_mut(|i| i.consume_key(Modifiers::NONE, Key::Backspace))
        {
            self.walk_back(client);
        }
    }

    fn act(
        &mut self,
        ui: &Ui,
        client: &impl Call,
        view: &TermsView,
        asked: Asked,
        seek: String,
    ) -> Option<documents::Show> {
        let mut out = None;
        if asked.search.is_some() {
            self.search_out = asked.search.clone();
        }
        if asked.export.is_some() {
            self.export_out = asked.export.clone();
        }
        if seek != self.seek {
            self.seek = seek.clone();
            self.seek(client, seek);
        }
        for (column, row) in asked.scroll {
            self.scroll(client, column, row);
        }
        for (column, sort) in asked.sort {
            if let Some((by, descending)) = list_sort::asked(sort, list_columns(view, column)) {
                self.order(client, column, Some(by), descending);
            }
        }
        for column in asked.stop {
            if !list_columns(view, column).is_empty() {
                self.order(client, column, None, false);
            }
        }
        if let Some((column, row)) = asked.select {
            self.select(client, column, row);
        }
        let on_doc_values = selected_row(view).is_some_and(|r| r.kind == TermsRowKind::DocValues);
        if asked.document.is_some() {
            out = asked.document;
        } else if on_doc_values && asked.activate == Some(TermsColumn::Terms) {
            // Enter on a value searches its documents: the pane asked for it, if the index can.
        } else if asked.activate == Some(view.focus) && view.open == TermsOpen::Document {
            out = document_show(view);
        } else if asked.activate.is_some() {
            if asked.activate != Some(view.focus) {
                // Enter on a row of a column that isn't the session's yet: focus it first.
                if let Some(column) = asked.activate {
                    self.focus_column(client, column);
                }
            }
            self.open(client);
        }
        if asked.walk_back {
            self.walk_back(client);
        }
        if let Some((field, encoding)) = asked.encoding {
            self.points.choose(field, encoding);
        }
        if let Some((filter, only)) = asked.only {
            self.only_filtered(client, filter, only);
        }
        if let Some(op) = asked.doc_values {
            self.doc_values_op(client, op);
        }
        if let Some(number) = asked.number {
            self.number(client, number);
        }
        let focused = ui.memory(|m| m.focused());
        let shown = COLUMNS
            .into_iter()
            .find(|column| focused == Some(table_id(*column)));
        match self.focus.after(view.focus, shown) {
            FocusStep::Tell(column) => self.focus_column(client, column),
            FocusStep::Follow(column) => {
                if focused.is_none() || shown.is_some() {
                    ui.memory_mut(|m| m.request_focus(table_id(column)));
                }
            }
            FocusStep::Nothing => {}
        }
        out
    }
}

/// The document the focused selection points at, for the documents: a posting with its term,
/// else a point's or a node's document.
fn document_show(view: &TermsView) -> Option<documents::Show> {
    let document = view.document.as_ref()?;
    match (&document.kind, &view.hit) {
        (TermsDocumentKind::Posting, Some(hit)) => Some(documents::Show::Hit(hit.clone())),
        _ => Some(documents::Show::Point {
            field: document.field.clone(),
            doc_id: document.doc_id,
        }),
    }
}

/// What the button below a pane opens: the selected posting, whether its list has the focus or
/// not, or the point's or node's document the focused selection points at.
fn pane_document(view: &TermsView, postings: bool) -> Option<documents::Show> {
    if postings {
        return view.hit.clone().map(documents::Show::Hit);
    }
    let document = view.document.as_ref()?;
    Some(documents::Show::Point {
        field: document.field.clone(),
        doc_id: document.doc_id,
    })
}

/// Opens the selection's document on the documents: a posting with where its term occurs.
fn open_document(ui: &mut Ui, view: &TermsView, postings: bool) -> Option<documents::Show> {
    open_document_or_search(ui, view, postings, false).0
}

/// Opens the selection's document, as `open_document`; with `search`, the selected term's search
/// beside it at the right, for the term to be searched (SE-5 from TE-2). Answers which was asked.
fn open_document_or_search(
    ui: &mut Ui,
    view: &TermsView,
    postings: bool,
    search: bool,
) -> (Option<documents::Show>, Option<search::Show>) {
    let tr = &crate::words::tr(ui.ctx());
    let mut searched = None;
    let show = theme::row(ui, 32.0, |ui| {
        ui.spacing_mut().item_spacing.x = 10.0;
        if search && let Some(term) = &view.search {
            ui.with_layout(Layout::right_to_left(Align::Center), |ui| {
                let button = theme::small_button(ui, &Nav::Search.title(tr), Variant::Ghost)
                    .on_hover_text(tr.t_args(
                        "gui-terms-search-tip",
                        &[
                            Arg::text("term", &term.term.value),
                            Arg::text("field", &term.field),
                        ],
                    ));
                if button.clicked() {
                    searched = Some(search::Show::Term {
                        field: term.field.clone(),
                        term: term.term.clone(),
                    });
                }
                ui.with_layout(Layout::left_to_right(Align::Center), |ui| {
                    ui.spacing_mut().item_spacing.x = 10.0;
                    open_document_row(ui, view, postings)
                })
                .inner
            })
            .inner
        } else {
            open_document_row(ui, view, postings)
        }
    });
    (show, searched)
}

fn open_document_row(ui: &mut Ui, view: &TermsView, postings: bool) -> Option<documents::Show> {
    let tr = &crate::words::tr(ui.ctx());
    {
        let show = pane_document(view, postings)?;
        let doc_id = match &show {
            documents::Show::Hit(hit) => hit.doc_id,
            documents::Show::Point { doc_id, .. } => *doc_id,
            _ => return None,
        };
        let button = theme::small_button(
            ui,
            &tr.t_args(
                "gui-terms-open-document",
                &[Arg::number("doc", i64::from(doc_id))],
            ),
            Variant::Outline,
        )
        .on_hover_text(tr.t_args("gui-terms-open-document-tip", &[Arg::key("key", "Enter")]));
        if let documents::Show::Hit(hit) = &show {
            theme::truncated(
                ui,
                tr.t_args(
                    "gui-terms-with-positions",
                    &[Arg::text("term", &hit.term.value)],
                ),
                12.0,
                c().muted_fg,
                false,
            );
        }
        button.clicked().then_some(show)
    }
}

const COLUMNS: [TermsColumn; 3] = [
    TermsColumn::Fields,
    TermsColumn::Terms,
    TermsColumn::Postings,
];

/// The focus stop of a column's table; the same for each of its lists, so that the focus stays
/// as the field or its kind changes.
fn table_id(column: TermsColumn) -> Id {
    let salt = match column {
        TermsColumn::Fields => "terms-fields",
        TermsColumn::Terms => "terms-middle",
        TermsColumn::Postings => "terms-details",
    };
    Table::new(salt, &[]).id()
}

fn show_params(session: i64, show: Show) -> TermsShowParams {
    TermsShowParams {
        session,
        field: show.field,
        kind: show.kind,
        term: show.term,
    }
}

/// The fields of the rows: a field with terms and doc values has a row of each.
fn field_count<'a>(rows: impl IntoIterator<Item = &'a TermsFieldRow>) -> usize {
    let mut names: Vec<&str> = rows.into_iter().map(|r| r.field.name.as_str()).collect();
    names.sort_unstable();
    names.dedup();
    names.len()
}

fn fields_caption(tr: &crate::i18n::Tr, fields: usize) -> String {
    format::counted(tr, "gui-terms-fields-with", fields)
}

/// The row a hand-off of `field` shows: its terms, else its points, else its graphs, else its doc
/// values; none if the index can't show any of them.
pub fn kind_of(field: &IndexField, features: &[Feature]) -> Option<TermsRowKind> {
    if field.index_options != IndexOptions::None && features.contains(&Feature::Terms) {
        Some(TermsRowKind::Terms)
    } else if field.point_dimension_count > 0 && features.contains(&Feature::Points) {
        Some(TermsRowKind::Points)
    } else if field.vector_dimension > 0 && features.contains(&Feature::KnnGraph) {
        Some(TermsRowKind::Graph)
    } else if field.doc_values_type != DocValuesType::None && features.contains(&Feature::DocValues)
    {
        Some(TermsRowKind::DocValues)
    } else {
        None
    }
}

/// What a hand-off of a kind is called on its button.
pub fn kind_title(tr: &crate::i18n::Tr, kind: TermsRowKind) -> String {
    tr.t(match kind {
        TermsRowKind::Terms => "common-place-terms",
        TermsRowKind::Points => "gui-terms-point-tree",
        TermsRowKind::Graph => "common-hnsw-graph",
        TermsRowKind::DocValues => "common-column-doc-values",
    })
}

/// Keeps the session's focus and egui's in step: a table that takes the keyboard's focus tells
/// the session, which then knows what Enter does there; a focus that the session moved (a hand-off,
/// Enter on a field) moves the keyboard's focus with it.
#[derive(Default)]
struct FocusSync {
    /// The session's focus in the last view.
    seen: Option<TermsColumn>,
    /// The column told to the session, until its view says so.
    told: Option<TermsColumn>,
}

#[derive(Debug, PartialEq, Eq)]
enum FocusStep {
    Nothing,
    /// The keyboard went to this column's table: tell the session.
    Tell(TermsColumn),
    /// The session moved its focus to this column: take the keyboard there.
    Follow(TermsColumn),
}

impl FocusSync {
    fn after(&mut self, session: TermsColumn, keyboard: Option<TermsColumn>) -> FocusStep {
        if self.told == Some(session) {
            self.told = None;
        }
        let moved = self.seen != Some(session);
        self.seen = Some(session);
        if let Some(column) = keyboard
            && column != session
            && self.told.is_none()
        {
            if moved && keyboard != self.told {
                // The session moved while the keyboard stayed: the keyboard follows.
                return FocusStep::Follow(session);
            }
            self.told = Some(column);
            return FocusStep::Tell(column);
        }
        if moved && self.told.is_none() && keyboard != Some(session) {
            return FocusStep::Follow(session);
        }
        FocusStep::Nothing
    }
}

/// What the tables and controls asked for in a frame.
#[derive(Default)]
struct Asked {
    select: Option<(TermsColumn, usize)>,
    scroll: Vec<(TermsColumn, usize)>,
    /// A header clicked, or its keys, on a list that leia sorts (ADR 0170).
    sort: Vec<(TermsColumn, Sort)>,
    /// Stop on a list's sorting row: back to its own order.
    stop: Vec<TermsColumn>,
    activate: Option<TermsColumn>,
    walk_back: bool,
    encoding: Option<(String, PointEncoding)>,
    only: Option<(i64, bool)>,
    document: Option<documents::Show>,
    search: Option<search::Show>,
    export: Option<String>,
    doc_values: Option<DocValuesOp>,
    number: Option<DocValuesNumber>,
}

/// What the doc values' details ask of the session.
#[derive(Clone, Copy, Debug, PartialEq, Eq)]
enum DocValuesOp {
    Count,
    Compare,
    Cancel,
}

impl Asked {
    fn take(&mut self, column: TermsColumn, pane: Pane) {
        if let Some(row) = pane.table.select {
            self.select = Some((column, row));
        }
        if let Some(row) = pane.table.load {
            self.scroll.push((column, row));
        }
        if let Some(sort) = pane.table.sort {
            self.sort.push((column, sort));
        }
        if pane.table.stop_sorting {
            self.stop.push(column);
        }
        if pane.table.activate.is_some() {
            self.activate = Some(column);
        }
        self.walk_back |= pane.walk_back;
        if pane.document.is_some() {
            self.document = pane.document;
        }
        if pane.encoding.is_some() {
            self.encoding = pane.encoding;
        }
        if pane.only.is_some() {
            self.only = pane.only;
        }
        if pane.search.is_some() {
            self.search = pane.search;
        }
        if pane.export.is_some() {
            self.export = pane.export;
        }
        if pane.doc_values.is_some() {
            self.doc_values = pane.doc_values;
        }
        if pane.number.is_some() {
            self.number = pane.number;
        }
    }
}

/// What a pane asks for.
#[derive(Default)]
struct Pane {
    table: TableResponse,
    walk_back: bool,
    document: Option<documents::Show>,
    search: Option<search::Show>,
    encoding: Option<(String, PointEncoding)>,
    only: Option<(i64, bool)>,
    export: Option<String>,
    doc_values: Option<DocValuesOp>,
    number: Option<DocValuesNumber>,
}

impl From<TableResponse> for Pane {
    fn from(table: TableResponse) -> Self {
        Self {
            table,
            ..Self::default()
        }
    }
}

/// What the panes share.
struct PaneCtx<'a> {
    features: &'a [Feature],
    height: f32,
    points: &'a ValueTexts,
    /// Why the field's terms can't be exported now.
    export_blocked: Option<&'a str>,
}

/// The terms' list column of each of their table's columns, which leia sorts by (ADR 0170).
const TERM_COLUMNS: [Option<ListColumn>; 3] = [
    Some(ListColumn::Term),
    Some(ListColumn::DocFreq),
    Some(ListColumn::TotalTermFreq),
];
/// The postings', with the filter's mark first; without a filter, from the second.
const POSTING_COLUMNS: [Option<ListColumn>; 4] =
    [None, Some(ListColumn::Doc), Some(ListColumn::Freq), None];
/// The BKD tree's cells'.
const CELL_COLUMNS: [Option<ListColumn>; 2] = [Some(ListColumn::Cell), Some(ListColumn::Points)];
/// A leaf's points'.
const POINT_COLUMNS: [Option<ListColumn>; 3] =
    [Some(ListColumn::Doc), Some(ListColumn::Value), None];
/// The HNSW graphs' rows'.
const GRAPH_COLUMNS: [Option<ListColumn>; 2] = [Some(ListColumn::Node), None];
/// A sorted field's values'.
const VALUE_COLUMNS: [Option<ListColumn>; 2] =
    [Some(ListColumn::Value), Some(ListColumn::Segments)];

/// The list columns of the table that `column` shows for the selected field; none where its rows
/// come whole and the table sorts them.
fn list_columns(view: &TermsView, column: TermsColumn) -> &'static [Option<ListColumn>] {
    match (column, selected_row(view).map(|r| r.kind)) {
        (TermsColumn::Terms, Some(TermsRowKind::Terms)) => &TERM_COLUMNS,
        (TermsColumn::Terms, Some(TermsRowKind::Points)) => &CELL_COLUMNS,
        (TermsColumn::Terms, Some(TermsRowKind::Graph)) => &GRAPH_COLUMNS,
        (TermsColumn::Terms, Some(TermsRowKind::DocValues)) => &VALUE_COLUMNS,
        (TermsColumn::Postings, Some(TermsRowKind::Terms)) => {
            &POSTING_COLUMNS[usize::from(view.filter.is_none())..]
        }
        (TermsColumn::Postings, Some(TermsRowKind::Points)) => &POINT_COLUMNS,
        _ => &[],
    }
}

/// A view's window of a list, as the table takes it.
fn window<R>(
    list: i64,
    offset: i32,
    rows: &[R],
    size: i32,
    selected: i32,
    more: bool,
) -> Windowed<'_, R> {
    Windowed::new(
        list,
        usize::try_from(offset).unwrap_or(0),
        rows,
        usize::try_from(size).unwrap_or(0).max(rows.len()),
    )
    .selection(usize::try_from(selected).ok())
    .more(more)
}

/// The list the seek line seeks in, and where it starts: the terms', or a sorted field's values.
fn sought(view: &TermsView) -> (Option<i64>, Option<&BytesValue>) {
    if let Some(values) = view.doc_values.as_ref().and_then(|d| d.values.as_ref()) {
        return (Some(values.list), values.from.as_ref());
    }
    match &view.terms {
        Some(terms) => (Some(terms.list), terms.from.as_ref()),
        None => (None, None),
    }
}

/// The selected field's row.
fn selected_row(view: &TermsView) -> Option<&TermsFieldRow> {
    view.rows.get(usize::try_from(view.selected_row?).ok()?)
}

fn kind_glyph(kind: TermsRowKind) -> &'static str {
    match kind {
        TermsRowKind::Terms => icons::LIST,
        TermsRowKind::Points => icons::LIST_TREE,
        TermsRowKind::Graph => icons::WAYPOINTS,
        TermsRowKind::DocValues => icons::DATABASE,
    }
}

/// What a field's row holds, in the fields' list: its postings, points, vectors or doc values.
fn holds(tr: &crate::i18n::Tr, row: &TermsFieldRow) -> String {
    match row.kind {
        TermsRowKind::Terms => format::postings(tr, row.field.index_options),
        TermsRowKind::Points => format::points(&row.field).unwrap_or_else(|| NONE.into()),
        TermsRowKind::Graph => format::vector(&row.field).unwrap_or_else(|| NONE.into()),
        TermsRowKind::DocValues => format::doc_values(tr, row.field.doc_values_type),
    }
}

// --- The fields ---------------------------------------------------------------------------------

/// The fields with their head and the filter line above them, in the bands of the panes beside.
fn fields_column(ui: &mut Ui, view: &TermsView, ctx: &PaneCtx<'_>, filter: &mut String) -> Pane {
    let tr = &crate::words::tr(ui.ctx());
    let shown = filtered_fields(&view.rows, filter);
    // A field with terms and doc values has a row of each, and counts once.
    let fields = field_count(&view.rows);
    let sub = if filter.trim().is_empty() {
        crate::format::counted(tr, "common-count-fields", fields)
    } else {
        tr.t_args(
            "gui-terms-of",
            &[
                Arg::number(
                    "shown",
                    field_count(shown.iter().map(|i| &view.rows[*i])) as i64,
                ),
                Arg::text(
                    "count",
                    crate::format::counted(tr, "common-count-fields", fields),
                ),
            ],
        )
    };
    let ((), mut pane, ()) = pane(
        ui,
        ctx,
        |ui| {
            pane_head(ui, &tr.t("common-column-fields"), &sub);
            let example = tr.t("gui-terms-filter-fields");
            let field = TextField::new("terms-field-filter", filter)
                .hint(&example)
                .lead(icons::LIST_FILTER)
                .show(ui);
            if field.has_focus()
                && ui.input_mut(|i| {
                    i.consume_key(Modifiers::NONE, Key::Escape)
                        || i.consume_key(Modifiers::NONE, Key::ArrowDown)
                })
            {
                ui.memory_mut(|m| m.request_focus(table_id(TermsColumn::Fields)));
            }
        },
        |ui, height| {
            if shown.is_empty() {
                ui.add_space(24.0);
                states::empty_state(
                    ui,
                    icons::LIST_FILTER,
                    &tr.t("gui-terms-no-match-title"),
                    &tr.t("gui-terms-no-match-body"),
                    &[],
                );
                return Pane::default();
            }
            fields_table(ui, view, &shown, height)
        },
        |_| {},
    );
    // The table counts the fields it shows; the session, all of them.
    pane.table.select = pane.table.select.and_then(|i| shown.get(i).copied());
    pane.table.activate = pane.table.activate.and_then(|i| shown.get(i).copied());
    pane
}

/// The rows whose field's name has `filter`, in any case, by their index; all of them without one.
fn filtered_fields(rows: &[TermsFieldRow], filter: &str) -> Vec<usize> {
    let filter = filter.trim().to_lowercase();
    rows.iter()
        .enumerate()
        .filter(|(_, row)| filter.is_empty() || row.field.name.to_lowercase().contains(&filter))
        .map(|(i, _)| i)
        .collect()
}

/// The fields `shown`, by their index in the view's rows.
fn fields_table(ui: &mut Ui, view: &TermsView, shown: &[usize], height: f32) -> Pane {
    let tr = &crate::words::tr(ui.ctx());
    let rows: Vec<&TermsFieldRow> = shown.iter().map(|i| &view.rows[*i]).collect();
    let selected = view
        .selected_row
        .and_then(|r| usize::try_from(r).ok())
        .and_then(|r| shown.iter().position(|i| *i == r));
    // In the session's order, unless the title sorts them by name.
    let mut window = WholeRows::new(&rows, |row: &&TermsFieldRow, _| {
        SortKey::text(row.field.name.as_str())
    })
    .list(view.session)
    .selection(selected);
    let field_title = tr.t("common-column-field");
    let columns = [
        Column::left(&field_title, Width::Fill(1.0)),
        Column::right("", Width::Fixed(70.0)),
    ];
    Table::new("terms-fields", &columns)
        .height(Height::Fixed(height))
        .collect_copyable(
            ui,
            &mut window,
            |ui, row: &&TermsFieldRow, column, _| {
                if column == 0 {
                    theme::icon(ui, kind_glyph(row.kind), 13.0, c().faint_fg);
                    theme::truncated(ui, &row.field.name, 13.0, c().fg, false);
                } else {
                    theme::label(ui, holds(tr, row), 12.0, c().muted_fg, false);
                }
            },
            |row: &&TermsFieldRow| vec![row.field.name.clone(), holds(tr, row)],
        )
        .into()
}

/// The field as a select, where the width has no room for the list of fields.
fn field_select(ui: &mut Ui, view: &TermsView) -> Option<usize> {
    let tr = &crate::words::tr(ui.ctx());
    let names: Vec<String> = view
        .rows
        .iter()
        .map(|row| match row.kind {
            TermsRowKind::Terms => row.field.name.clone(),
            _ => format!("{} · {}", row.field.name, holds(tr, row)),
        })
        .collect();
    let options: Vec<&str> = names.iter().map(String::as_str).collect();
    let shown = view
        .selected_row
        .and_then(|r| usize::try_from(r).ok())
        .and_then(|i| names.get(i))
        .map_or("", String::as_str);
    theme::row(ui, 36.0, |ui| {
        ui.spacing_mut().item_spacing.x = 10.0;
        theme::label(ui, tr.t("common-column-field"), 13.0, c().muted_fg, false);
        let chosen = select(ui, "terms-field", 260.0, shown, &options);
        if let Some(row) = selected_row(view) {
            theme::badge(ui, &holds(tr, row), Tone::Neutral);
        }
        chosen
    })
}

// --- The middle and the details ------------------------------------------------------------------

fn middle(ui: &mut Ui, view: &TermsView, ctx: &PaneCtx<'_>, seek: &mut String) -> Pane {
    ui.spacing_mut().item_spacing.y = 10.0;
    let tr = &crate::words::tr(ui.ctx());
    let Some(row) = selected_row(view) else {
        states::empty_state(
            ui,
            icons::LIST,
            &tr.t("gui-overview-no-field-title"),
            &tr.t("gui-terms-no-field-body"),
            &[],
        );
        return Pane::default();
    };
    match row.kind {
        TermsRowKind::Terms => terms_pane(ui, view, row, ctx, seek),
        TermsRowKind::Points => point_tree_pane(ui, view, row, ctx),
        TermsRowKind::Graph => graph_pane(ui, view, row, ctx),
        TermsRowKind::DocValues => doc_values_pane(ui, view, row, ctx, seek),
    }
}

fn details(ui: &mut Ui, view: &TermsView, ctx: &PaneCtx<'_>) -> Pane {
    ui.spacing_mut().item_spacing.y = 10.0;
    match selected_row(view).map(|r| r.kind) {
        Some(TermsRowKind::Terms) => postings_pane(ui, view, ctx),
        Some(TermsRowKind::Points) => leaf_pane(ui, view, ctx),
        Some(TermsRowKind::Graph) => node_pane(ui, view, ctx),
        Some(TermsRowKind::DocValues) => doc_values_details(ui, view, ctx),
        None => Pane::default(),
    }
}

/// A pane's title and the line below it, with an action at the right; answers the action's.
fn pane_head_with<R>(ui: &mut Ui, title: &str, sub: &str, action: impl FnOnce(&mut Ui) -> R) -> R {
    ui.horizontal_top(|ui| {
        ui.with_layout(Layout::right_to_left(Align::Min), |ui| {
            let answer = action(ui);
            ui.with_layout(Layout::top_down(Align::Min), |ui| {
                pane_head(ui, title, sub);
            });
            answer
        })
        .inner
    })
    .inner
}

/// A pane's title and the line below it.
fn pane_head(ui: &mut Ui, title: &str, sub: &str) {
    ui.vertical(|ui| {
        ui.spacing_mut().item_spacing.y = 2.0;
        theme::truncated(ui, title, 16.0, c().fg, true);
        theme::truncated(ui, sub, 12.0, c().muted_fg, false);
    });
}

fn caption(ui: &mut Ui, text: impl Into<String>) {
    theme::truncated(ui, text, 12.0, c().faint_fg, false);
}

/// A list on its way: placeholder rows where it will be.
fn on_its_way(ui: &mut Ui, salt: &str, columns: &[Column<'_>], height: f32) -> Pane {
    let mut window = Windowed::<()>::placeholders(8);
    Table::new(salt, columns)
        .height(Height::Fixed(height))
        .static_rows()
        .collect(ui, &mut window, |_, _: &(), _, _| {})
        .into()
}

/// What stands in a pane before its list: a placeholder while it comes, why it failed, or what
/// to do to see it.
fn before_list(
    ui: &mut Ui,
    view: &TermsView,
    salt: &str,
    columns: &[Column<'_>],
    height: f32,
    empty: (&str, &str, &str),
) -> Pane {
    if view.loading || view.waiting {
        return on_its_way(ui, salt, columns, height);
    }
    let (glyph, title, body) = empty;
    ui.add_space(24.0);
    states::empty_state(ui, glyph, title, body, &[]);
    Pane::default()
}

// --- Terms and postings (TE-1 to TE-4) ------------------------------------------------------------

/// The bands of every pane, the fields' included, so that their tables have one top and one
/// bottom: the head's, a pane's title and the line below it, then a control line (the seek line,
/// the filter's, the point format, the walk); the foot's, the button that opens the selection's
/// document, then the caption.
const HEAD_BAND: f32 = 38.0 + 10.0 + 36.0 + bands::GAP;
const FOOT_BAND: f32 = bands::GAP + 32.0 + 10.0 + 18.0;

/// A pane in the panes' bands, `ctx.height` high: `body` gets the table's height.
fn pane<H, B, F>(
    ui: &mut Ui,
    ctx: &PaneCtx<'_>,
    head: impl FnOnce(&mut Ui) -> H,
    body: impl FnOnce(&mut Ui, f32) -> B,
    foot: impl FnOnce(&mut Ui) -> F,
) -> (H, B, F) {
    bands::bands(
        ui,
        ctx.height,
        HEAD_BAND,
        Foot::Fixed(FOOT_BAND),
        |ui| {
            ui.spacing_mut().item_spacing.y = 10.0;
            head(ui)
        },
        |ui, height| {
            ui.spacing_mut().item_spacing.y = 10.0;
            body(ui, height)
        },
        |ui| {
            ui.spacing_mut().item_spacing.y = 10.0;
            foot(ui)
        },
    )
}

fn terms_pane(
    ui: &mut Ui,
    view: &TermsView,
    row: &TermsFieldRow,
    ctx: &PaneCtx<'_>,
    seek: &mut String,
) -> Pane {
    let tr = &crate::words::tr(ui.ctx());
    let mut sub = format::postings(tr, row.field.index_options);
    if let Some(terms) = &row.field.terms {
        sub.push_str(" · ");
        sub.push_str(&format::counted(tr, "gui-count-documents", terms.doc_count));
    }
    let (export, mut pane, ()) = pane(
        ui,
        ctx,
        |ui| {
            let export = match &view.export_field {
                Some(field) => pane_head_with(ui, &row.field.name, &sub, |ui| {
                    crate::screens::export::opener(
                        ui,
                        &tr.t("gui-action-export-dialog"),
                        ctx.export_blocked,
                    )
                })
                .then(|| field.clone()),
                None => {
                    pane_head(ui, &row.field.name, &sub);
                    None
                }
            };
            if view.can_seek {
                seek_line(ui, seek, "gui-terms-seek");
            }
            export
        },
        |ui, height| terms_list(ui, view, height),
        |ui| {
            if let Some(terms) = view.terms.as_ref().filter(|t| listed(t)) {
                caption(ui, terms_caption(tr, terms));
            }
        },
    );
    pane.export = export;
    pane
}

/// The seek line, with the words of `hint`: Ctrl+F goes to it, Esc back to the list.
fn seek_line(ui: &mut Ui, seek: &mut String, hint: &str) {
    let example = crate::words::tr(ui.ctx()).t(hint);
    let field = TextField::new("terms-seek", seek)
        .hint(&example)
        .lead(icons::SEARCH)
        .show(ui);
    leia_widgets::keys::cap(&field, "F");
    if ui.input_mut(|i| i.consume_key(Modifiers::CTRL, Key::F)) {
        field.request_focus();
    }
    if field.has_focus() && ui.input_mut(|i| i.consume_key(Modifiers::NONE, Key::Escape)) {
        ui.memory_mut(|m| m.request_focus(table_id(TermsColumn::Terms)));
    }
}

/// Whether the terms show as a table: they came, without an error, and there are some.
fn listed(terms: &TermsTermList) -> bool {
    terms.error.is_none() && !(terms.entries.is_empty() && terms.size == 0)
}

/// The terms, `height` high, or what stands in their place.
fn terms_list(ui: &mut Ui, view: &TermsView, height: f32) -> Pane {
    let tr = &crate::words::tr(ui.ctx());
    let titles = [
        tr.t("common-column-term"),
        tr.t("common-column-docs"),
        tr.t("common-column-freq"),
    ];
    let columns = [
        Column::left(&titles[0], Width::Fill(1.0)),
        Column::right(&titles[1], Width::Fixed(64.0)),
        Column::right(&titles[2], Width::Fixed(68.0)),
    ];
    let Some(terms) = &view.terms else {
        return before_list(
            ui,
            view,
            "terms-middle",
            &columns,
            height,
            (
                icons::LIST,
                &tr.t("gui-overview-no-terms"),
                &tr.t("gui-terms-come-once-selected"),
            ),
        );
    };
    if let Some(error) = &terms.error {
        alert(
            ui,
            Kind::Error,
            &tr.t("gui-terms-read-failed"),
            &words::text(tr, error),
            &[],
        );
        return Pane::default();
    }
    if !listed(terms) {
        let body = match &terms.from {
            Some(from) => tr.t_args(
                "gui-terms-none-from",
                &[
                    Arg::text("field", &terms.field),
                    Arg::text("term", &from.value),
                ],
            ),
            None => tr.t_args("gui-overview-no-live", &[Arg::text("field", &terms.field)]),
        };
        ui.add_space(24.0);
        states::empty_state(ui, icons::INBOX, &tr.t("gui-overview-no-terms"), &body, &[]);
        return Pane::default();
    }
    let refused = list_sort::refusal(tr, terms.sort.as_ref());
    let mut window = list_sort::windowed(
        terms_window(terms),
        terms.sort.as_ref(),
        &TERM_COLUMNS,
        refused.as_deref(),
    );
    Table::new("terms-middle", &columns)
        .height(Height::Fixed(height))
        .collect_copyable(
            ui,
            &mut window,
            |ui, entry: &TermEntry, column, _| match column {
                0 => {
                    let color = if entry.binary { c().muted_fg } else { c().fg };
                    theme::truncated(ui, &entry.term, 13.0, color, false);
                }
                1 => {
                    theme::label(ui, num(tr, entry.doc_freq), 13.0, c().muted_fg, false);
                }
                _ => {
                    theme::label(
                        ui,
                        freq_text(tr, entry.total_term_freq),
                        13.0,
                        c().muted_fg,
                        false,
                    );
                }
            },
            |entry: &TermEntry| {
                vec![
                    entry.term.clone(),
                    entry.doc_freq.to_string(),
                    if entry.total_term_freq < 0 {
                        String::new()
                    } else {
                        entry.total_term_freq.to_string()
                    },
                ]
            },
        )
        .into()
}

fn terms_window(terms: &TermsTermList) -> Windowed<'_, TermEntry> {
    window(
        terms.list,
        terms.offset,
        &terms.entries,
        terms.size,
        terms.selected,
        terms.more,
    )
}

/// A term's occurrences; a field without freqs has none (-1).
fn freq_text(tr: &crate::i18n::Tr, freq: i64) -> String {
    if freq < 0 { NONE.into() } else { num(tr, freq) }
}

fn terms_caption(tr: &crate::i18n::Tr, terms: &TermsTermList) -> String {
    let count = if terms.more {
        tr.t_args(
            "gui-terms-loaded-more",
            &[Arg::number("count", i64::from(terms.size))],
        )
    } else {
        format::counted(tr, "common-count-terms", terms.size)
    };
    match &terms.from {
        Some(from) if !from.binary => tr.t_args(
            "gui-terms-from",
            &[Arg::text("count", &count), Arg::text("term", &from.value)],
        ),
        Some(_) => tr.t_args("gui-terms-from-sought", &[Arg::text("count", &count)]),
        None => count,
    }
}

fn postings_pane(ui: &mut Ui, view: &TermsView, ctx: &PaneCtx<'_>) -> Pane {
    let tr = &crate::words::tr(ui.ctx());
    let filtered = view.filter.is_some();
    let (document_title, freq_title) = (tr.t("common-column-document"), tr.t("common-column-freq"));
    let all_columns = [
        Column::left("", Width::Fixed(26.0)),
        Column::left(&document_title, Width::Fill(1.0)),
        Column::right(&freq_title, Width::Fixed(60.0)),
        Column::right("", Width::Fixed(84.0)),
    ];
    // Without a filter, no column for its mark.
    let columns: &[Column<'_>] = &all_columns[usize::from(!filtered)..];
    let postings = view.postings.as_ref();
    let listed = postings.is_some_and(|p| p.error.is_none());
    let (only, table, (document, search)) = pane(
        ui,
        ctx,
        |ui| {
            let Some(postings) = postings else {
                pane_head(
                    ui,
                    &tr.t("common-column-postings"),
                    &tr.t("gui-terms-postings-body"),
                );
                return None;
            };
            pane_head(ui, &postings.term.value, &postings_sub(tr, postings));
            let filter = view.filter?;
            let mut only = None;
            theme::row(ui, 26.0, |ui| {
                ui.spacing_mut().item_spacing.x = 8.0;
                theme::icon(ui, icons::LIST_FILTER, 13.0, c().fg);
                theme::label(ui, tr.t("gui-terms-documents-filter"), 12.0, c().fg, true);
                ui.with_layout(Layout::right_to_left(Align::Center), |ui| {
                    let switch = theme::switch(ui, view.only_filtered).on_hover_text(
                        tr.t_args("gui-terms-only-tip", &[Arg::key("key", "Ctrl+Shift+F")]),
                    );
                    if switch.clicked() {
                        only = Some((filter, !view.only_filtered));
                    }
                    theme::label(ui, tr.t("gui-terms-only"), 12.0, c().muted_fg, false);
                });
            });
            only
        },
        |ui, height| {
            let Some(postings) = postings else {
                return before_list(
                    ui,
                    view,
                    "terms-details",
                    columns,
                    height,
                    (
                        icons::FILE_TEXT,
                        &tr.t("gui-terms-no-term"),
                        &tr.t("gui-terms-no-term-body"),
                    ),
                );
            };
            if let Some(error) = &postings.error {
                alert(
                    ui,
                    Kind::Error,
                    &tr.t("gui-terms-postings-failed"),
                    &words::text(tr, error),
                    &[],
                );
                return Pane::default();
            }
            postings_table(ui, postings, columns, filtered, height).into()
        },
        |ui| {
            let Some(postings) = postings.filter(|_| listed) else {
                return (None, None);
            };
            let can_search = ctx.features.contains(&Feature::TermSearch);
            let asked = open_document_or_search(ui, view, true, can_search);
            caption(ui, postings_caption(tr, postings, view.stepping));
            asked
        },
    );
    Pane {
        only,
        document,
        search,
        ..table
    }
}

/// The postings, with their marks of the documents' filter where one is set.
fn postings_table(
    ui: &mut Ui,
    postings: &TermsPostingList,
    columns: &[Column<'_>],
    filtered: bool,
    height: f32,
) -> TableResponse {
    let tr = &crate::words::tr(ui.ctx());
    let refused = list_sort::refusal(tr, postings.sort.as_ref());
    let mut window = list_sort::windowed(
        window(
            postings.list,
            postings.offset,
            &postings.postings,
            postings.size,
            postings.selected,
            postings.more,
        ),
        postings.sort.as_ref(),
        &POSTING_COLUMNS[usize::from(!filtered)..],
        refused.as_deref(),
    );
    let shift = usize::from(filtered);
    Table::new("terms-details", columns)
        .height(Height::Fixed(height))
        .collect_copyable(
            ui,
            &mut window,
            |ui, posting: &Posting, column, _| {
                if filtered && column == 0 {
                    if posting.in_filter == Some(true) {
                        theme::icon(ui, icons::CHECK, 13.0, c().green);
                    }
                    return;
                }
                match column - shift {
                    0 => {
                        let color = if posting.deleted {
                            c().faint_fg
                        } else {
                            c().fg
                        };
                        theme::label(ui, num(tr, posting.doc_id), 13.0, color, false);
                    }
                    1 => {
                        let freq = posting.freq.map_or_else(|| NONE.into(), |n| num(tr, n));
                        theme::label(ui, freq, 13.0, c().muted_fg, false);
                    }
                    _ => {
                        if posting.deleted {
                            theme::badge(ui, &tr.t("common-deleted"), Tone::Warning);
                        }
                    }
                }
            },
            |posting: &Posting| {
                let mut cells = vec![
                    posting.doc_id.to_string(),
                    posting.freq.map_or_else(String::new, |f| f.to_string()),
                    deleted_text(tr, posting.deleted),
                ];
                if filtered {
                    let mark = if posting.in_filter == Some(true) {
                        tr.t("gui-terms-in-filter")
                    } else {
                        String::new()
                    };
                    cells.insert(0, mark);
                }
                cells
            },
        )
}

fn postings_sub(tr: &crate::i18n::Tr, postings: &TermsPostingList) -> String {
    let docs = format::counted(tr, "gui-count-documents", postings.doc_freq);
    format!("{} · {docs}", postings.field)
}

fn postings_caption(tr: &crate::i18n::Tr, postings: &TermsPostingList, stepping: bool) -> String {
    let at = usize::try_from(postings.selected - postings.offset)
        .ok()
        .and_then(|i| postings.postings.get(i))
        .map(|p| {
            tr.t_args(
                "gui-terms-document-at",
                &[Arg::number("doc", i64::from(p.doc_id))],
            )
        })
        .map(|document| format!("{document} · "))
        .unwrap_or_default();
    let key = if postings.more || stepping {
        "gui-terms-of-loaded-more"
    } else {
        "gui-terms-of"
    };
    let loaded = tr.t_args(
        key,
        &[
            Arg::number("shown", i64::from(postings.size)),
            Arg::number("count", i64::from(postings.doc_freq)),
        ],
    );
    format!("{at}{loaded}")
}

// --- The BKD tree (TE-6) ------------------------------------------------------------------------------

fn point_tree_pane(ui: &mut Ui, view: &TermsView, row: &TermsFieldRow, ctx: &PaneCtx<'_>) -> Pane {
    let tr = &crate::words::tr(ui.ctx());
    let field = &row.field.name;
    let tree = view.point_tree.as_ref();
    let (cell_title, points_title) = (tr.t("gui-terms-column-cell"), tr.t("common-column-points"));
    let columns = [
        Column::left(&cell_title, Width::Fill(1.0)),
        Column::right(&points_title, Width::Fixed(64.0)),
    ];
    let sub = tree
        .and_then(|t| t.tree.as_ref())
        .map(|t| {
            tr.t_args(
                "gui-terms-tree-sub",
                &[
                    Arg::text("dimensions", t.dimensions.to_string()),
                    Arg::text("bytes", t.bytes_per_dimension.to_string()),
                    Arg::text("points", format::counted(tr, "common-count-points", t.size)),
                    Arg::text(
                        "docs",
                        format::counted(tr, "gui-count-documents-in", t.doc_count),
                    ),
                    Arg::text(
                        "segments",
                        format::counted(tr, "common-count-segments", t.segments.len()),
                    ),
                ],
            )
        })
        .unwrap_or_else(|| holds(tr, row));
    let sample = tree.and_then(|t| t.rows.first()).map(|r| &r.min);
    let listed = tree.is_some_and(|t| t.error.is_none());
    let (encoding, table, ()) = pane(
        ui,
        ctx,
        |ui| {
            pane_head(ui, field, &sub);
            let mut encoding = None;
            if let Some(sample) = sample
                && let Some(formatted) = ctx.points.formatted(field, sample)
            {
                theme::row(ui, 36.0, |ui| {
                    ui.spacing_mut().item_spacing.x = 8.0;
                    theme::label(ui, tr.t("gui-terms-shown-as"), 12.0, c().muted_fg, false);
                    let names: Vec<String> = formatted
                        .encodings
                        .iter()
                        .map(|e| format::point_title(tr, *e))
                        .collect();
                    let names: Vec<&str> = names.iter().map(String::as_str).collect();
                    if let Some(i) = select(
                        ui,
                        "terms-point-format",
                        120.0,
                        &format::point_title(tr, formatted.encoding),
                        &names,
                    ) {
                        encoding = Some((field.clone(), formatted.encodings[i]));
                    }
                });
            }
            encoding
        },
        |ui, height| {
            let Some(tree) = tree else {
                return before_list(
                    ui,
                    view,
                    "terms-middle",
                    &columns,
                    height,
                    (
                        icons::LIST_TREE,
                        &tr.t("gui-terms-no-tree"),
                        &tr.t("gui-terms-cells-come"),
                    ),
                );
            };
            if let Some(error) = &tree.error {
                alert(
                    ui,
                    Kind::Error,
                    &tr.t("gui-terms-tree-failed"),
                    &words::text(tr, error),
                    &[],
                );
                return Pane::default();
            }
            tree_table(ui, tree, field, &columns, ctx, height).into()
        },
        |ui| {
            if listed {
                caption(
                    ui,
                    tr.t_args("gui-terms-tree-hint", &[Arg::key("key", "Enter")]),
                );
            }
        },
    );
    Pane { encoding, ..table }
}

/// The tree's cells, each with its range and its points.
fn tree_table(
    ui: &mut Ui,
    tree: &TermsPointTree,
    field: &str,
    columns: &[Column<'_>],
    ctx: &PaneCtx<'_>,
    height: f32,
) -> TableResponse {
    let tr = &crate::words::tr(ui.ctx());
    let refused = list_sort::refusal(tr, tree.sort.as_ref());
    let mut window = list_sort::windowed(
        tree_window(tree),
        tree.sort.as_ref(),
        &CELL_COLUMNS,
        refused.as_deref(),
    );
    Table::new("terms-middle", columns)
        .height(Height::Fixed(height))
        .collect_copyable(
            ui,
            &mut window,
            |ui, cell: &PointTreeRow, column, _| {
                if column == 0 {
                    ui.add_space(16.0 * cell.path.len() as f32);
                    theme::icon(ui, cell_glyph(cell), 13.0, c().muted_fg);
                    if let Some(name) = &cell.name {
                        theme::label(ui, name, 13.0, c().fg, true);
                    }
                    let range = format!(
                        "{} … {}",
                        ctx.points.text(field, &cell.min),
                        ctx.points.text(field, &cell.max)
                    );
                    theme::truncated(ui, range, 13.0, c().fg, false);
                } else if cell.loading {
                    theme::spinner(ui, 12.0);
                } else if let Some(error) = &cell.error {
                    theme::label(ui, tr.t("common-failed"), 12.0, c().red, false)
                        .on_hover_text(words::text(tr, error));
                } else {
                    theme::label(ui, num(tr, cell.size), 13.0, c().muted_fg, false);
                }
            },
            |cell: &PointTreeRow| {
                let range = format!(
                    "{} … {}",
                    ctx.points.text(field, &cell.min),
                    ctx.points.text(field, &cell.max)
                );
                let label = cell
                    .name
                    .as_ref()
                    .map_or(range.clone(), |n| format!("{n} {range}"));
                vec![label, cell.size.to_string()]
            },
        )
}

fn tree_window(tree: &TermsPointTree) -> Windowed<'_, PointTreeRow> {
    window(
        tree.list,
        tree.offset,
        &tree.rows,
        tree.size,
        tree.selected,
        false,
    )
}

/// A cell's mark: open, closed, or a leaf.
fn cell_glyph(cell: &PointTreeRow) -> &'static str {
    if cell.leaf == Some(true) {
        icons::CIRCLE_DOT
    } else if cell.expanded {
        icons::CHEVRON_DOWN
    } else {
        icons::CHEVRON_RIGHT
    }
}

fn leaf_pane(ui: &mut Ui, view: &TermsView, ctx: &PaneCtx<'_>) -> Pane {
    let tr = &crate::words::tr(ui.ctx());
    let Some(tree) = &view.point_tree else {
        return Pane::default();
    };
    let field = &tree.field;
    let document_title = tr.t("common-column-document");
    let columns = [
        Column::left(&document_title, Width::Fill(1.0)),
        Column::right(field, Width::Fixed(130.0)),
        Column::right("", Width::Fixed(84.0)),
    ];
    let Some(leaf) = &tree.leaf else {
        pane_head(
            ui,
            &tr.t("common-column-points"),
            &tr.t("gui-terms-leaf-body"),
        );
        ui.add_space(24.0);
        states::empty_state(
            ui,
            icons::CIRCLE_DOT,
            &tr.t("gui-terms-no-leaf"),
            &tr.t_args("gui-terms-no-leaf-body", &[Arg::key("key", "Enter")]),
            &[],
        );
        return Pane::default();
    };
    let segment = tree
        .tree
        .as_ref()
        .and_then(|t| t.segments.iter().find(|s| s.segment == leaf.segment))
        .and_then(|s| s.name.clone())
        .unwrap_or_else(|| {
            tr.t_args(
                "gui-terms-segment",
                &[Arg::text("segment", leaf.segment.to_string())],
            )
        });
    let path: Vec<String> = leaf.path.iter().map(i32::to_string).collect();
    let ((), table, document) = pane(
        ui,
        ctx,
        |ui| {
            pane_head(
                ui,
                &tr.t_args("gui-terms-leaf-of", &[Arg::text("segment", &segment)]),
                &tr.t_args(
                    "gui-terms-leaf-sub",
                    &[
                        Arg::text(
                            "points",
                            format::counted(tr, "common-count-points", leaf.cell_size),
                        ),
                        Arg::text("cell", path.join(" › ")),
                    ],
                ),
            );
        },
        |ui, height| {
            let refused = list_sort::refusal(tr, leaf.sort.as_ref());
            let mut window = list_sort::windowed(
                window(
                    leaf.list,
                    leaf.offset,
                    &leaf.points,
                    leaf.size,
                    leaf.selected,
                    false,
                ),
                leaf.sort.as_ref(),
                &POINT_COLUMNS,
                refused.as_deref(),
            );
            Table::new("terms-details", &columns)
                .height(Height::Fixed(height))
                .collect_copyable(
                    ui,
                    &mut window,
                    |ui, point: &LeafPoint, column, _| match column {
                        0 => {
                            let color = if point.deleted { c().faint_fg } else { c().fg };
                            theme::label(ui, num(tr, point.doc_id), 13.0, color, false);
                        }
                        1 => {
                            theme::truncated(
                                ui,
                                ctx.points.text(field, &point.value),
                                13.0,
                                c().muted_fg,
                                false,
                            );
                        }
                        _ => {
                            if point.deleted {
                                theme::badge(ui, &tr.t("common-deleted"), Tone::Warning);
                            }
                        }
                    },
                    |point: &LeafPoint| {
                        vec![
                            point.doc_id.to_string(),
                            ctx.points.text(field, &point.value),
                            deleted_text(tr, point.deleted),
                        ]
                    },
                )
        },
        |ui| {
            let mut text = tr.t_args(
                "gui-terms-points-of",
                &[
                    Arg::number("shown", i64::from(leaf.size)),
                    Arg::number("count", leaf.cell_size),
                ],
            );
            if leaf.points_cut {
                text.push_str(" · ");
                text.push_str(&tr.t("gui-terms-cut-short"));
            }
            let document = open_document(ui, view, false);
            caption(ui, text);
            document
        },
    );
    Pane {
        document,
        ..table.into()
    }
}

// --- The HNSW graphs (TE-7) ------------------------------------------------------------------------

fn graph_pane(ui: &mut Ui, view: &TermsView, row: &TermsFieldRow, ctx: &PaneCtx<'_>) -> Pane {
    let tr = &crate::words::tr(ui.ctx());
    let graph = view.graph.as_ref();
    let graph_title = tr.t("gui-terms-column-graph");
    let columns = [
        Column::left(&graph_title, Width::Fill(1.0)),
        Column::right("", Width::Fixed(90.0)),
    ];
    let sub = graph
        .and_then(|g| g.graph.as_ref())
        .map(|g| {
            tr.t_args(
                "gui-terms-graph-sub",
                &[
                    Arg::number("dimensions", i64::from(g.dimension)),
                    Arg::text("encoding", encoding_word(g.encoding)),
                    Arg::key("similarity", similarity_key(g.similarity)),
                ],
            )
        })
        .unwrap_or_else(|| holds(tr, row));
    let listed =
        ctx.features.contains(&Feature::KnnGraph) && graph.is_some_and(|g| g.error.is_none());
    let ((), table, ()) = pane(
        ui,
        ctx,
        |ui| pane_head(ui, &row.field.name, &sub),
        |ui, height| {
            if !ctx.features.contains(&Feature::KnnGraph) {
                states::reason_card(
                    ui,
                    icons::BAN,
                    &tr.t("gui-terms-no-graphs"),
                    &tr.t("gui-terms-no-graphs-runtime"),
                    &[],
                );
                return Pane::default();
            }
            let Some(graph) = graph else {
                return before_list(
                    ui,
                    view,
                    "terms-middle",
                    &columns,
                    height,
                    (
                        icons::WAYPOINTS,
                        &tr.t("gui-terms-no-graphs"),
                        &tr.t("gui-terms-graphs-come"),
                    ),
                );
            };
            if let Some(error) = &graph.error {
                alert(
                    ui,
                    Kind::Error,
                    &tr.t("gui-terms-graphs-failed"),
                    &words::text(tr, error),
                    &[],
                );
                return Pane::default();
            }
            graph_table(ui, graph, &columns, height).into()
        },
        |ui| {
            if listed {
                caption(
                    ui,
                    tr.t_args("gui-terms-graph-hint", &[Arg::key("key", "Enter")]),
                );
            }
        },
    );
    table
}

/// The graphs as a tree: the segments, their entries and levels, and the levels' nodes.
fn graph_table(
    ui: &mut Ui,
    graph: &TermsKnnGraph,
    columns: &[Column<'_>],
    height: f32,
) -> TableResponse {
    let tr = &crate::words::tr(ui.ctx());
    let refused = list_sort::refusal(tr, graph.sort.as_ref());
    let mut window = list_sort::windowed(
        graph_window(graph),
        graph.sort.as_ref(),
        &GRAPH_COLUMNS,
        refused.as_deref(),
    );
    Table::new("terms-middle", columns)
        .height(Height::Fixed(height))
        .collect_copyable(
            ui,
            &mut window,
            |ui, item: &KnnGraphRow, column, _| {
                let (depth, glyph, label, strong, right) = graph_row(tr, graph, item);
                if column == 0 {
                    ui.add_space(16.0 * depth as f32);
                    theme::icon(ui, glyph, 13.0, c().muted_fg);
                    let color = if item.node.as_ref().is_some_and(|n| n.deleted) {
                        c().faint_fg
                    } else {
                        c().fg
                    };
                    theme::truncated(ui, label, 13.0, color, strong);
                } else if item.loading {
                    theme::spinner(ui, 12.0);
                } else if let Some(error) = &item.error {
                    theme::label(ui, tr.t("common-failed"), 12.0, c().red, false)
                        .on_hover_text(words::text(tr, error));
                } else {
                    theme::label(ui, right, 12.0, c().muted_fg, false);
                }
            },
            |item: &KnnGraphRow| {
                let (_, _, label, _, right) = graph_row(tr, graph, item);
                vec![label, right]
            },
        )
}

fn graph_window(graph: &TermsKnnGraph) -> Windowed<'_, KnnGraphRow> {
    window(
        graph.list,
        graph.offset,
        &graph.rows,
        graph.size,
        graph.selected,
        false,
    )
}

/// A graph's row as the tree shows it: its depth, mark, label, whether strong, and what is right
/// of it.
fn graph_row(
    tr: &crate::i18n::Tr,
    graph: &TermsKnnGraph,
    row: &KnnGraphRow,
) -> (usize, &'static str, String, bool, String) {
    let chevron = if row.expanded {
        icons::CHEVRON_DOWN
    } else {
        icons::CHEVRON_RIGHT
    };
    let node = |n: &crate::protocol::KnnGraphNode| {
        tr.t_args(
            "gui-terms-node-doc",
            &[
                Arg::text("ord", n.ord.to_string()),
                Arg::number("doc", i64::from(n.doc_id)),
            ],
        )
    };
    match row.kind {
        KnnGraphRowKind::Segment => {
            let name = row
                .info
                .as_ref()
                .and_then(|i| i.name.clone())
                .or_else(|| segment_name(graph, row.segment))
                .unwrap_or_else(|| {
                    tr.t_args(
                        "gui-terms-segment",
                        &[Arg::text("segment", row.segment.to_string())],
                    )
                });
            let vectors = row
                .info
                .as_ref()
                .map(|i| vectors_text(tr, i.vectors))
                .unwrap_or_default();
            let glyph = if row.info.as_ref().is_some_and(|i| i.shape.is_none()) {
                icons::BAN
            } else {
                chevron
            };
            (0, glyph, name, true, vectors)
        }
        KnnGraphRowKind::Entry => {
            let label = row.node.as_ref().map_or_else(
                || tr.t("common-terms-entry"),
                |n| tr.t_args("gui-terms-entry-node", &[Arg::text("node", node(n))]),
            );
            let top = row
                .node
                .as_ref()
                .map(|n| top_text(tr, n.top_level))
                .unwrap_or_default();
            (1, icons::CIRCLE_DOT, label, false, top)
        }
        KnnGraphRowKind::Level => {
            let level = row.level.unwrap_or(0);
            let nodes = format::counted(tr, "common-count-nodes", row.total);
            let label = tr.t_args("gui-terms-level", &[Arg::text("level", level.to_string())]);
            (1, chevron, label, false, nodes)
        }
        KnnGraphRowKind::Node => {
            let label = row.node.as_ref().map(node).unwrap_or_default();
            let top = row
                .node
                .as_ref()
                .map(|n| top_text(tr, n.top_level))
                .unwrap_or_default();
            (2, icons::CIRCLE_DOT, label, false, top)
        }
        KnnGraphRowKind::More => (
            2,
            icons::ELLIPSIS,
            tr.t_args(
                "gui-terms-more",
                &[Arg::number("count", i64::from(row.total - row.fetched))],
            ),
            false,
            tr.t_args(
                "gui-terms-of",
                &[
                    Arg::number("shown", i64::from(row.fetched)),
                    Arg::number("count", i64::from(row.total)),
                ],
            ),
        ),
    }
}

fn top_text(tr: &crate::i18n::Tr, level: i32) -> String {
    tr.t_args(
        "common-terms-top-level",
        &[Arg::text("level", level.to_string())],
    )
}

/// Lucene's names of the encodings.
fn encoding_word(encoding: VectorEncoding) -> &'static str {
    match encoding {
        VectorEncoding::Float32 => "float32", // not words: Lucene's name
        VectorEncoding::Byte => "byte",       // not words: Lucene's name
    }
}

/// The key of a similarity's name, which the TUI shows too.
fn similarity_key(similarity: VectorSimilarity) -> &'static str {
    match similarity {
        VectorSimilarity::Euclidean => "common-vector-similarity-euclidean",
        VectorSimilarity::DotProduct => "common-vector-similarity-dot-product",
        VectorSimilarity::Cosine => "common-vector-similarity-cosine",
        VectorSimilarity::MaximumInnerProduct => "common-vector-similarity-maximum-inner-product",
    }
}

fn vectors_text(tr: &crate::i18n::Tr, vectors: i32) -> String {
    format::counted(tr, "common-count-vectors", vectors)
}

fn segment_name(graph: &TermsKnnGraph, segment: i32) -> Option<String> {
    graph
        .graph
        .as_ref()?
        .segments
        .iter()
        .find(|s| s.segment == segment)?
        .name
        .clone()
}

/// A neighbour, with the level it is a neighbour on.
struct Neighbour<'a> {
    level: i32,
    neighbour: &'a KnnGraphNeighbour,
}

/// The neighbours of every level, top level first, as the session counts them.
fn neighbours(shown: &crate::protocol::GetKnnGraphNodeResult) -> Vec<Neighbour<'_>> {
    shown
        .levels
        .iter()
        .flat_map(|l| {
            l.neighbours.iter().map(move |neighbour| Neighbour {
                level: l.level,
                neighbour,
            })
        })
        .collect()
}

fn node_pane(ui: &mut Ui, view: &TermsView, ctx: &PaneCtx<'_>) -> Pane {
    let tr = &crate::words::tr(ui.ctx());
    let Some(graph) = &view.graph else {
        return Pane::default();
    };
    if let Some(error) = &graph.node_error {
        pane_head(
            ui,
            &tr.t("common-terms-neighbours"),
            &tr.t("gui-terms-neighbours-body"),
        );
        alert(
            ui,
            Kind::Error,
            &tr.t("gui-terms-node-failed"),
            &words::text(tr, error),
            &[],
        );
        return Pane::default();
    }
    let Some(shown) = &graph.shown else {
        pane_head(
            ui,
            &tr.t("common-terms-neighbours"),
            &tr.t("gui-terms-neighbours-body"),
        );
        ui.add_space(24.0);
        states::empty_state(
            ui,
            icons::WAYPOINTS,
            &tr.t("gui-terms-no-node"),
            &tr.t_args("gui-terms-no-node-body", &[Arg::key("key", "Enter")]),
            &[],
        );
        return Pane::default();
    };
    let segment = segment_name(graph, shown.segment).unwrap_or_else(|| {
        tr.t_args(
            "gui-terms-segment",
            &[Arg::text("segment", shown.segment.to_string())],
        )
    });
    let levels = match shown.levels.len() {
        1 => tr.t_args(
            "gui-terms-on-level",
            &[Arg::text("level", shown.levels[0].level.to_string())],
        ),
        n => tr.t_args("gui-terms-on-levels", &[Arg::number("count", n as i64)]),
    };
    let deleted = if shown.node.deleted {
        format!(" · {}", tr.t("common-deleted"))
    } else {
        String::new()
    };
    let title = tr.t_args(
        "gui-terms-node-title",
        &[
            Arg::text("ord", shown.node.ord.to_string()),
            Arg::number("doc", i64::from(shown.node.doc_id)),
        ],
    );
    let titles = [
        tr.t("common-column-level"),
        tr.t("common-column-ord"),
        tr.t("common-column-document"),
        tr.t("common-column-top"),
        tr.t("common-column-score"),
    ];
    let columns = [
        Column::left(&titles[0], Width::Fixed(36.0)),
        Column::left(&titles[1], Width::Fixed(52.0)),
        Column::left(&titles[2], Width::Fill(1.0)),
        Column::right(&titles[3], Width::Fixed(40.0)),
        Column::right(&titles[4], Width::Fixed(64.0)),
        Column::spacer(Width::Fixed(80.0)),
    ];
    let rows = neighbours(shown);
    let (walk_back, table, document) = pane(
        ui,
        ctx,
        |ui| {
            pane_head(ui, &title, &format!("{segment} · {levels}{deleted}"));
            theme::row(ui, 36.0, |ui| {
                ui.spacing_mut().item_spacing.x = 6.0;
                let back = ui
                    .add_enabled_ui(graph.walk.len() > 1, |ui| {
                        theme::small_button(ui, &tr.t("gui-action-back"), Variant::Ghost)
                    })
                    .inner
                    .on_hover_text(
                        tr.t_args("gui-terms-walk-back", &[Arg::key("key", "Backspace")]),
                    )
                    .on_disabled_hover_text(tr.t("gui-terms-walk-first"));
                theme::label(ui, tr.t("gui-terms-walk"), 12.0, c().muted_fg, false);
                let walk = walk_shown(&graph.walk);
                for (i, ord) in walk.iter().enumerate() {
                    if i > 0 {
                        theme::icon(ui, icons::CHEVRON_RIGHT, 12.0, c().faint_fg);
                    }
                    let last = i + 1 == walk.len();
                    let color = if last { c().fg } else { c().muted_fg };
                    theme::label(ui, ord, 13.0, color, last);
                }
                back.clicked()
            })
        },
        |ui, height| {
            // Level by level, as the session counts them, unless a title sorts them.
            let mut window = WholeRows::new(&rows, |n: &Neighbour<'_>, column| {
                let node = &n.neighbour.node;
                match column {
                    0 => SortKey::int(n.level),
                    1 => SortKey::int(node.ord),
                    2 => SortKey::int(node.doc_id),
                    3 => SortKey::int(node.top_level),
                    _ => SortKey::float(score_f64(&n.neighbour.score)),
                }
            })
            .list(graph.shown_list)
            .selection(usize::try_from(graph.neighbour).ok());
            neighbours_table(ui, &mut window, &columns, height)
        },
        |ui| {
            let document = open_document(ui, view, false);
            caption(
                ui,
                tr.t_args("gui-terms-walk-hint", &[Arg::key("key", "Enter")]),
            );
            document
        },
    );
    Pane {
        walk_back,
        document,
        ..table.into()
    }
}

/// A node's neighbours, level by level, with their scores.
fn neighbours_table(
    ui: &mut Ui,
    window: &mut WholeRows<'_, Neighbour<'_>>,
    columns: &[Column<'_>],
    height: f32,
) -> TableResponse {
    let tr = &crate::words::tr(ui.ctx());
    Table::new("terms-details", columns)
        .height(Height::Fixed(height))
        .collect_copyable(
            ui,
            window,
            |ui, n: &Neighbour<'_>, column, _| {
                let node = &n.neighbour.node;
                let color = if node.deleted { c().faint_fg } else { c().fg };
                match column {
                    0 => {
                        theme::label(ui, format!("L{}", n.level), 12.0, c().muted_fg, false);
                    }
                    1 => {
                        theme::label(ui, node.ord.to_string(), 13.0, color, false);
                    }
                    2 => {
                        theme::label(ui, num(tr, node.doc_id), 13.0, color, false);
                    }
                    3 => {
                        theme::label(
                            ui,
                            format!("L{}", node.top_level),
                            12.0,
                            c().muted_fg,
                            false,
                        );
                    }
                    4 => {
                        theme::label(
                            ui,
                            score_text(&n.neighbour.score),
                            13.0,
                            c().muted_fg,
                            false,
                        );
                    }
                    _ => {
                        if node.deleted {
                            theme::badge(ui, &tr.t("common-deleted"), Tone::Warning);
                        }
                    }
                }
            },
            |n: &Neighbour<'_>| {
                let node = &n.neighbour.node;
                vec![
                    format!("L{}", n.level),
                    node.ord.to_string(),
                    node.doc_id.to_string(),
                    format!("L{}", node.top_level),
                    score_text(&n.neighbour.score),
                    deleted_text(tr, node.deleted),
                ]
            },
        )
}

/// The walk's nodes, the last few where it is long.
fn walk_shown(walk: &[i32]) -> Vec<String> {
    const SHOWN: usize = 6;
    let mut out: Vec<String> = walk
        .iter()
        .skip(walk.len().saturating_sub(SHOWN))
        .map(i32::to_string)
        .collect();
    if walk.len() > SHOWN {
        out.insert(0, "…".into());
    }
    out
}

/// A copied row's word for a deleted document.
fn deleted_text(tr: &crate::i18n::Tr, deleted: bool) -> String {
    if deleted {
        tr.t("common-deleted")
    } else {
        String::new()
    }
}

/// A score as a number to sort by; NaN sorts last.
fn score_f64(score: &crate::protocol::Float32) -> f64 {
    match score {
        crate::protocol::Float32::Float(f) => f64::from(*f),
        crate::protocol::Float32::String(crate::protocol::Float32String::Infinity) => f64::INFINITY,
        crate::protocol::Float32::String(crate::protocol::Float32String::XInfinity) => {
            f64::NEG_INFINITY
        }
        crate::protocol::Float32::String(crate::protocol::Float32String::NaN) => f64::NAN,
    }
}

fn score_text(score: &crate::protocol::Float32) -> String {
    match score {
        crate::protocol::Float32::Float(f) => format!("{f:.4}"),
        other => other.to_string(),
    }
}

// --- Point values, through leia's formatValues ---------------------------------------------------

/// The points a tree's view shows: its range, its cells' bounds and the leaf's points.
fn shown_points(tree: &TermsPointTree) -> Vec<&PointValue> {
    let mut out = Vec::new();
    if let Some(t) = &tree.tree {
        out.extend(t.min.iter());
        out.extend(t.max.iter());
    }
    for row in &tree.rows {
        out.push(&row.min);
        out.push(&row.max);
    }
    if let Some(leaf) = &tree.leaf {
        out.extend(leaf.points.iter().map(|p| &p.value));
    }
    out
}

// --- Doc values (TE-8 to TE-10) --------------------------------------------------------------------

/// Whether a doc values type holds numbers, which read as the number chosen.
fn holds_numbers(kind: DocValuesType) -> bool {
    matches!(kind, DocValuesType::Numeric | DocValuesType::SortedNumeric)
}

/// Whether a doc values type holds several values per document.
fn holds_several(kind: DocValuesType) -> bool {
    matches!(
        kind,
        DocValuesType::SortedSet | DocValuesType::SortedNumeric
    )
}

/// The search of a doc value, as the search screen takes it (SE-6 from TE-8).
fn doc_value_search(search: &TermsDocValueSearch) -> search::Show {
    search::Show::DocValues {
        field: search.field.clone(),
        number: search.number,
        hex: search.hex,
        values: search.values.clone(),
    }
}

/// A sorted field's values with their segments (TE-8), or what the row lists instead: the
/// numbers' format of a numeric field, and that its values come with the count.
fn doc_values_pane(
    ui: &mut Ui,
    view: &TermsView,
    row: &TermsFieldRow,
    ctx: &PaneCtx<'_>,
    seek: &mut String,
) -> Pane {
    let tr = &crate::words::tr(ui.ctx());
    let docs = view.doc_values.as_ref();
    let kind = row.field.doc_values_type;
    let sorted = docs.is_some_and(|d| d.can_compare);
    let (value_title, segments_title) =
        (tr.t("common-column-value"), tr.t("common-column-segments"));
    let columns = [
        Column::left(&value_title, Width::Fill(1.0)),
        Column::right(&segments_title, Width::Fixed(84.0)),
    ];
    let can_search = ctx.features.contains(&Feature::DocValuesSearch);
    let (number, table, search) = pane(
        ui,
        ctx,
        |ui| {
            pane_head(
                ui,
                &row.field.name,
                &tr.t_args(
                    "gui-terms-dv-sub",
                    &[Arg::text("type", format::doc_values(tr, kind))],
                ),
            );
            if sorted {
                seek_line(ui, seek, "gui-terms-dv-seek");
                return None;
            }
            let docs = docs.filter(|_| holds_numbers(kind))?;
            number_line(ui, docs.number)
        },
        |ui, height| {
            let Some(docs) = docs else {
                return before_list(
                    ui,
                    view,
                    "terms-middle",
                    &columns,
                    height,
                    (
                        icons::DATABASE,
                        &tr.t("gui-terms-dv-no-values"),
                        &tr.t("gui-terms-dv-come-once-selected"),
                    ),
                );
            };
            if !docs.can_compare {
                ui.add_space(24.0);
                states::empty_state(
                    ui,
                    icons::DATABASE,
                    &tr.t("gui-terms-dv-unlisted-title"),
                    &tr.t("gui-terms-dv-unlisted-body"),
                    &[],
                );
                return Pane::default();
            }
            values_list(ui, view, docs, &columns, height)
        },
        |ui| {
            let values = docs
                .and_then(|d| d.values.as_ref())
                .filter(|v| values_listed(v))?;
            let mut searched = None;
            if let Some(search) = docs.and_then(|d| d.search.as_ref()) {
                theme::row(ui, 32.0, |ui| {
                    ui.spacing_mut().item_spacing.x = 10.0;
                    let value = search.values.first().map_or("", String::as_str);
                    if can_search {
                        let button =
                            theme::small_button(ui, &Nav::Search.title(tr), Variant::Outline)
                                .on_hover_text(tr.t_args(
                                    "gui-terms-dv-search-tip",
                                    &[
                                        Arg::text("value", value),
                                        Arg::text("field", &search.field),
                                        Arg::key("key", "Enter"),
                                    ],
                                ));
                        if button.clicked() {
                            searched = Some(doc_value_search(search));
                        }
                    }
                    theme::truncated(ui, value, 12.0, c().muted_fg, false);
                });
            }
            caption(ui, values_caption(tr, values));
            searched
        },
    );
    // Enter on a value searches it, as the button below does.
    let activated = table.table.activate.is_some()
        && can_search
        && docs.and_then(|d| d.search.as_ref()).is_some();
    let search = search.or_else(|| {
        activated
            .then(|| docs.and_then(|d| d.search.as_ref()).map(doc_value_search))
            .flatten()
    });
    Pane {
        number,
        search,
        ..table
    }
}

/// The numbers' format, for a numeric field's count.
fn number_line(ui: &mut Ui, number: DocValuesNumber) -> Option<DocValuesNumber> {
    let tr = &crate::words::tr(ui.ctx());
    const NUMBERS: [DocValuesNumber; 5] = [
        DocValuesNumber::Long,
        DocValuesNumber::Double,
        DocValuesNumber::SortableDouble,
        DocValuesNumber::Float,
        DocValuesNumber::SortableFloat,
    ];
    theme::row(ui, 36.0, |ui| {
        ui.spacing_mut().item_spacing.x = 8.0;
        theme::label(ui, tr.t("gui-terms-shown-as"), 12.0, c().muted_fg, false);
        let names: Vec<String> = NUMBERS
            .iter()
            .map(|n| format::number_title(tr, *n))
            .collect();
        let names: Vec<&str> = names.iter().map(String::as_str).collect();
        select(
            ui,
            "terms-doc-values-number",
            160.0,
            &format::number_title(tr, number),
            &names,
        )
        .map(|i| NUMBERS[i])
        .filter(|chosen| *chosen != number)
    })
}

/// Whether the values show as a table: they came, without an error, and there are some.
fn values_listed(values: &TermsDocValueList) -> bool {
    values.error.is_none() && !(values.entries.is_empty() && values.size == 0)
}

/// A sorted field's values, `height` high, or what stands in their place.
fn values_list(
    ui: &mut Ui,
    view: &TermsView,
    docs: &TermsDocValues,
    columns: &[Column<'_>],
    height: f32,
) -> Pane {
    let tr = &crate::words::tr(ui.ctx());
    let Some(values) = &docs.values else {
        return before_list(
            ui,
            view,
            "terms-middle",
            columns,
            height,
            (
                icons::DATABASE,
                &tr.t("gui-terms-dv-no-values"),
                &tr.t("gui-terms-dv-come-once-selected"),
            ),
        );
    };
    if let Some(error) = &values.error {
        alert(
            ui,
            Kind::Error,
            &tr.t("gui-terms-dv-read-failed"),
            &words::text(tr, error),
            &[],
        );
        return Pane::default();
    }
    if !values_listed(values) {
        let body = match &values.from {
            Some(from) => tr.t_args(
                "gui-terms-dv-none-from",
                &[
                    Arg::text("field", &values.field),
                    Arg::text("value", &from.value),
                ],
            ),
            None => tr.t_args("gui-terms-dv-none", &[Arg::text("field", &values.field)]),
        };
        ui.add_space(24.0);
        states::empty_state(
            ui,
            icons::INBOX,
            &tr.t("gui-terms-dv-no-values"),
            &body,
            &[],
        );
        return Pane::default();
    }
    let refused = list_sort::refusal(tr, values.sort.as_ref());
    let mut window = list_sort::windowed(
        values_window(values),
        values.sort.as_ref(),
        &VALUE_COLUMNS,
        refused.as_deref(),
    );
    Table::new("terms-middle", columns)
        .height(Height::Fixed(height))
        .collect_copyable(
            ui,
            &mut window,
            |ui, entry: &DocValueEntry, column, _| {
                if column == 0 {
                    let color = if entry.value.binary {
                        c().muted_fg
                    } else {
                        c().fg
                    };
                    theme::truncated(ui, &entry.value.value, 13.0, color, false);
                } else {
                    theme::label(ui, num(tr, entry.segments), 13.0, c().muted_fg, false);
                }
            },
            |entry: &DocValueEntry| vec![entry.value.value.clone(), entry.segments.to_string()],
        )
        .into()
}

fn values_window(values: &TermsDocValueList) -> Windowed<'_, DocValueEntry> {
    window(
        values.list,
        values.offset,
        &values.entries,
        values.size,
        values.selected,
        values.more,
    )
}

fn values_caption(tr: &crate::i18n::Tr, values: &TermsDocValueList) -> String {
    let count = if values.more {
        tr.t_args(
            "gui-terms-loaded-more",
            &[Arg::number("count", i64::from(values.size))],
        )
    } else {
        format::counted(tr, "gui-terms-dv-count-values", values.size)
    };
    match &values.from {
        Some(from) if !from.binary => tr.t_args(
            "gui-terms-from",
            &[Arg::text("count", &count), Arg::text("term", &from.value)],
        ),
        Some(_) => tr.t_args("gui-terms-from-sought", &[Arg::text("count", &count)]),
        None => count,
    }
}

/// The count of the selected row's doc values (TE-9) and, for a sorted field, their comparison
/// with its terms (TE-10): each read once asked for, as a job.
fn doc_values_details(ui: &mut Ui, view: &TermsView, ctx: &PaneCtx<'_>) -> Pane {
    let tr = &crate::words::tr(ui.ctx());
    let Some(docs) = view.doc_values.as_ref() else {
        return Pane::default();
    };
    let ((), pane, ()) = pane(
        ui,
        ctx,
        |ui| {
            pane_head(
                ui,
                &tr.t("gui-terms-dv-whole"),
                &tr.t("gui-terms-dv-whole-body"),
            );
        },
        |ui, height| {
            egui::ScrollArea::vertical()
                .id_salt("terms-doc-values-details") // not words: the scroll's id
                .max_height(height)
                .auto_shrink([false, false])
                .show(ui, |ui| {
                    ui.spacing_mut().item_spacing.y = 8.0;
                    let mut asked = count_section(ui, docs);
                    if docs.can_compare {
                        theme::rule(ui);
                        asked = asked.or(compare_section(ui, docs));
                    }
                    Pane {
                        doc_values: asked,
                        ..Pane::default()
                    }
                })
                .inner
        },
        |_| {},
    );
    pane
}

/// A section's title with its button at the right, while nothing runs, which Ctrl and `key`
/// press too, outside a text field.
fn section_head(ui: &mut Ui, title: &str, button: Option<&str>, key: Key) -> bool {
    theme::row(ui, 28.0, |ui| {
        theme::label(ui, title, 13.0, c().fg, true);
        let Some(button) = button else {
            return false;
        };
        ui.with_layout(Layout::right_to_left(Align::Center), |ui| {
            let response = theme::small_button(ui, button, Variant::Outline);
            leia_widgets::keys::cap(&response, key.name());
            response.clicked()
                || (!leia_widgets::keys::typing(ui.ctx())
                    && ui.input_mut(|i| i.consume_key(Modifiers::CTRL, key)))
        })
        .inner
    })
}

/// A label and its value at the right.
fn stat_line(ui: &mut Ui, label: &str, value: &str) {
    marked_line(ui, None, label, value);
}

/// A label after the mark of its colour in a bar, if any, and its value at the right.
fn marked_line(ui: &mut Ui, mark: Option<egui::Color32>, label: &str, value: &str) {
    theme::row(ui, 18.0, |ui| {
        ui.spacing_mut().item_spacing.x = 6.0;
        if let Some(color) = mark {
            let (rect, _) = ui.allocate_exact_size(vec2(8.0, 8.0), egui::Sense::hover());
            ui.painter().rect_filled(rect, 2.0, color);
        }
        theme::truncated(ui, label, 12.0, c().muted_fg, false);
        ui.with_layout(Layout::right_to_left(Align::Center), |ui| {
            theme::label(ui, value, 12.0, c().fg, false);
        });
    });
}

/// A running job of the doc values, with Cancel; answers whether it was clicked.
fn running(ui: &mut Ui, label: String, detail: String) -> bool {
    let tr = &crate::words::tr(ui.ctx());
    let job = Job {
        label,
        fraction: None,
        detail,
        place: None,
        link: None,
        failed: false,
        done: false,
    };
    job_row(ui, &job, &[(&tr.t("gui-action-cancel"), Variant::Ghost)]).is_some()
}

fn count_section(ui: &mut Ui, docs: &TermsDocValues) -> Option<DocValuesOp> {
    let tr = &crate::words::tr(ui.ctx());
    let stats = docs.stats.as_ref();
    let runs = stats.is_some_and(|s| s.running);
    let button = (!runs).then(|| {
        tr.t(if stats.is_some() {
            "gui-overview-count-again"
        } else {
            "gui-overview-count"
        })
    });
    let mut asked = section_head(ui, &tr.t("gui-terms-dv-count"), button.as_deref(), Key::A)
        .then_some(DocValuesOp::Count);
    let Some(stats) = stats else {
        theme::paragraph(ui, tr.t("gui-terms-dv-count-body"), 12.0, c().muted_fg);
        return asked;
    };
    if runs {
        let detail = format::counted(tr, "gui-terms-dv-docs-read", stats.documents_read);
        if running(ui, tr.t("gui-terms-dv-counting"), detail) {
            asked = Some(DocValuesOp::Cancel);
        }
        return asked;
    }
    if let Some(error) = &stats.error {
        alert(
            ui,
            Kind::Error,
            &tr.t("gui-terms-dv-count-failed"),
            &words::text(tr, error),
            &[],
        );
        return asked;
    }
    if let Some(outcome) = &stats.stats {
        count_lines(ui, docs.type_, stats, outcome);
    }
    asked
}

fn count_lines(
    ui: &mut Ui,
    kind: DocValuesType,
    stats: &TermsDocValuesStats,
    outcome: &crate::protocol::DocValuesStats,
) {
    let tr = &crate::words::tr(ui.ctx());
    stat_line(
        ui,
        &tr.t("gui-terms-dv-documents"),
        &num(tr, outcome.documents),
    );
    if holds_several(kind) {
        stat_line(ui, &tr.t("gui-terms-dv-several"), &num(tr, outcome.several));
        stat_line(ui, &tr.t("gui-terms-dv-values"), &num(tr, outcome.values));
    }
    let distinct = if outcome.distinct_cut {
        tr.t_args(
            "gui-terms-dv-at-least",
            &[Arg::number("count", outcome.distinct)],
        )
    } else {
        num(tr, outcome.distinct)
    };
    stat_line(ui, &tr.t("gui-terms-dv-distinct"), &distinct);
    if let (Some(min), Some(max)) = (&stats.min, &stats.max) {
        stat_line(ui, &tr.t("gui-terms-dv-min"), min);
        stat_line(ui, &tr.t("gui-terms-dv-max"), max);
    }
    if let (Some(shortest), Some(longest)) = (outcome.shortest, outcome.longest) {
        stat_line(
            ui,
            &tr.t("gui-terms-dv-lengths"),
            &tr.t_args(
                "gui-terms-dv-length-range",
                &[
                    Arg::number("shortest", i64::from(shortest)),
                    Arg::number("longest", i64::from(longest)),
                ],
            ),
        );
    }
    let top: Vec<(String, i64, bool)> = outcome
        .top
        .iter()
        .map(|t| (t.value.value.clone(), t.documents, t.value.binary))
        .chain(
            stats
                .numbers
                .iter()
                .map(|n| (n.text.clone(), n.documents, false)),
        )
        .collect();
    if top.is_empty() {
        return;
    }
    let (value_title, docs_title) = (tr.t("gui-terms-dv-top"), tr.t("common-column-docs"));
    let columns = [
        Column::left(&value_title, Width::Fill(1.0)),
        Column::right(&docs_title, Width::Fixed(96.0)),
    ];
    Table::new("terms-doc-values-top", &columns)
        .height(Height::Auto)
        .static_rows()
        .show_copyable(
            ui,
            &mut WholeRows::new(
                &top,
                |(value, documents, _): &(String, i64, bool), column| {
                    if column == 0 {
                        SortKey::text(value.as_str())
                    } else {
                        SortKey::int(*documents)
                    }
                },
            ),
            &mut (),
            |ui, (value, documents, binary): &(String, i64, bool), column, _| {
                if column == 0 {
                    let color = if *binary { c().muted_fg } else { c().fg };
                    theme::truncated(ui, value, 13.0, color, false);
                } else {
                    theme::label(ui, num(tr, *documents), 13.0, c().muted_fg, false);
                }
            },
            |(value, documents, _): &(String, i64, bool)| {
                vec![value.clone(), documents.to_string()]
            },
        );
}

fn compare_section(ui: &mut Ui, docs: &TermsDocValues) -> Option<DocValuesOp> {
    let tr = &crate::words::tr(ui.ctx());
    let comparison = docs.comparison.as_ref();
    let runs = comparison.is_some_and(|c| c.running);
    let button = (!runs).then(|| {
        tr.t(if comparison.is_some() {
            "gui-terms-dv-compare-again"
        } else {
            "gui-terms-dv-compare"
        })
    });
    let mut asked = section_head(ui, &tr.t("gui-terms-dv-against"), button.as_deref(), Key::K)
        .then_some(DocValuesOp::Compare);
    let Some(comparison) = comparison else {
        theme::paragraph(ui, tr.t("gui-terms-dv-compare-body"), 12.0, c().muted_fg);
        return asked;
    };
    if runs {
        let detail = format::counted(tr, "gui-terms-dv-values-read", comparison.read);
        if running(ui, tr.t("gui-terms-dv-comparing"), detail) {
            asked = Some(DocValuesOp::Cancel);
        }
        return asked;
    }
    if let Some(error) = &comparison.error {
        alert(
            ui,
            Kind::Error,
            &tr.t("gui-terms-dv-compare-failed"),
            &words::text(tr, error),
            &[],
        );
        return asked;
    }
    if let Some(outcome) = &comparison.comparison {
        comparison_lines(ui, comparison, outcome);
    }
    asked
}

fn comparison_lines(
    ui: &mut Ui,
    comparison: &TermsDocValuesComparison,
    outcome: &crate::protocol::DocValuesComparison,
) {
    let tr = &crate::words::tr(ui.ctx());
    // What it means first, where the pane shows it without a scroll.
    if let Some(summary) = words::opt(tr, &comparison.summary) {
        ui.horizontal_top(|ui| {
            ui.spacing_mut().item_spacing.x = 8.0;
            theme::icon(ui, icons::INFO, 13.0, c().fg);
            theme::paragraph(ui, summary, 12.0, c().fg);
        });
    }
    shares_bar(ui, outcome);
    for (key, count, color) in shares(outcome) {
        marked_line(ui, Some(color), &tr.t(key), &num(tr, count));
    }
    for (key, values) in [
        (
            "gui-terms-dv-first-doc-values",
            &outcome.first_only_doc_values,
        ),
        ("gui-terms-dv-first-terms", &outcome.first_only_terms),
    ] {
        if values.is_empty() {
            continue;
        }
        theme::label(ui, tr.t(key), 12.0, c().muted_fg, false);
        let shown: Vec<&str> = values.iter().map(|v| v.value.as_str()).collect();
        theme::paragraph(ui, shown.join(", "), 12.0, c().fg);
    }
}

/// The values in both, only in the doc values and only in the terms: each with its words, its
/// count and its colour.
fn shares(
    outcome: &crate::protocol::DocValuesComparison,
) -> [(&'static str, i64, egui::Color32); 3] {
    [
        ("gui-terms-dv-both", outcome.both, c().green),
        (
            "gui-terms-dv-only-doc-values",
            outcome.only_doc_values,
            c().amber,
        ),
        ("gui-terms-dv-only-terms", outcome.only_terms, c().blue),
    ]
}

/// The values in both, only in the doc values and only in the terms, as shares of one bar.
fn shares_bar(ui: &mut Ui, outcome: &crate::protocol::DocValuesComparison) {
    let total = (outcome.both + outcome.only_doc_values + outcome.only_terms).max(1) as f32;
    let (rect, _) = ui.allocate_exact_size(vec2(ui.available_width(), 8.0), egui::Sense::hover());
    let painter = ui.painter_at(rect);
    let mut left = rect.left();
    for (_, count, color) in shares(outcome) {
        let width = rect.width() * count as f32 / total;
        if width > 0.0 {
            let part =
                egui::Rect::from_min_size(egui::pos2(left, rect.top()), vec2(width, rect.height()));
            painter.rect_filled(part, 0.0, color);
            left += width;
        }
    }
}

#[cfg(test)]
mod tests {
    use super::*;
    use crate::protocol::{
        DocValuesType, GetKnnGraphNodeResult, KnnGraphLevel, KnnGraphNode, TermStats,
    };

    fn field(name: &str, options: IndexOptions, dims: i32, vector: i32) -> IndexField {
        IndexField {
            name: name.into(),
            number: 0,
            index_options: options,
            has_norms: false,
            has_payloads: false,
            has_term_vectors: false,
            doc_values_type: DocValuesType::None,
            point_dimension_count: dims,
            point_num_bytes: if dims > 0 { 8 } else { 0 },
            vector_dimension: vector,
            vector_encoding: None,
            vector_similarity: None,
            terms: (options != IndexOptions::None).then_some(TermStats {
                doc_count: 499,
                sum_doc_freq: 17648,
                sum_total_term_freq: 31872,
            }),
        }
    }

    fn view(rows: Vec<TermsFieldRow>, selected: Option<i32>) -> TermsView {
        TermsView {
            session: 7,
            version: 1,
            rows,
            selected_row: selected,
            focus: TermsColumn::Fields,
            filter: None,
            only_filtered: false,
            note: None,
            loading: false,
            waiting: false,
            stepping: false,
            can_seek: true,
            terms: None,
            postings: None,
            point_tree: None,
            graph: None,
            open: crate::protocol::TermsOpen::FocusRight,
            hit: None,
            document: None,
            search: None,
            export_field: None,
            doc_values: None,
        }
    }

    fn term_list(
        entries: &[(&str, i32)],
        offset: i32,
        size: i32,
        selected: i32,
        more: bool,
    ) -> TermsTermList {
        TermsTermList {
            sort: None,
            field: "body".into(),
            from: None,
            list: 3,
            offset,
            size,
            entries: entries
                .iter()
                .map(|(term, docs)| TermEntry {
                    term: (*term).into(),
                    binary: false,
                    doc_freq: *docs,
                    total_term_freq: i64::from(*docs) * 2,
                })
                .collect(),
            more,
            error: None,
            selected,
        }
    }

    fn node(ord: i32, doc_id: i32, deleted: bool) -> KnnGraphNode {
        KnnGraphNode {
            ord,
            doc_id,
            deleted,
            top_level: 0,
        }
    }

    #[test]
    fn a_window_of_the_view_is_the_tables() {
        let terms = term_list(&[("the", 484), ("to", 276)], 120, 300, 121, true);
        let w = terms_window(&terms);
        assert_eq!(
            (w.list, w.offset, w.rows.len(), w.size, w.selected, w.more),
            (3, 120, 2, 300, Some(121), true)
        );
    }

    #[test]
    fn a_hand_off_shows_a_fields_terms_then_its_points_then_its_graphs() {
        let all = [Feature::Terms, Feature::Points, Feature::KnnGraph];
        let body = field(
            "body",
            IndexOptions::DocsAndFreqsAndPositionsAndOffsets,
            0,
            0,
        );
        let price = field("price", IndexOptions::None, 1, 0);
        let embedding = field("embedding", IndexOptions::None, 0, 8);
        let stored = field("_source", IndexOptions::None, 0, 0);
        assert_eq!(kind_of(&body, &all), Some(TermsRowKind::Terms));
        assert_eq!(kind_of(&price, &all), Some(TermsRowKind::Points));
        assert_eq!(kind_of(&embedding, &all), Some(TermsRowKind::Graph));
        assert_eq!(kind_of(&stored, &all), None);
        // A runtime without graphs has nothing to show of a vector field.
        assert_eq!(kind_of(&embedding, &[Feature::Terms]), None);
        // A field with doc values alone shows them (TE-8).
        let sort = IndexField {
            doc_values_type: DocValuesType::SortedSet,
            ..field("sort", IndexOptions::None, 0, 0)
        };
        assert_eq!(kind_of(&sort, &all), None);
        assert_eq!(
            kind_of(&sort, &[Feature::Terms, Feature::DocValues]),
            Some(TermsRowKind::DocValues)
        );
        assert_eq!(
            kind_title(&crate::words::english(), TermsRowKind::Points),
            "Point tree"
        );
    }

    #[test]
    fn a_hand_off_waits_for_the_session_then_is_sent_once() {
        let mut screen = TermsScreen::default();
        screen.show(Show {
            field: "body".into(),
            kind: TermsRowKind::Terms,
            term: Some(BytesValue {
                value: "the".into(),
                binary: false,
            }),
            node: None,
        });
        assert!(screen.busy(), "a hand-off waiting keeps the screen busy");
        let params = show_params(7, screen.pending.clone().unwrap());
        assert_eq!(params.session, 7);
        assert_eq!(params.term.unwrap().value, "the");
        screen.index_changed();
        assert!(screen.pending.is_none(), "another index drops the hand-off");
    }

    #[test]
    fn the_filter_keeps_the_fields_whose_name_has_it_by_their_index() {
        let row = |name: &str| TermsFieldRow {
            field: field(name, IndexOptions::Docs, 0, 0),
            kind: TermsRowKind::Terms,
        };
        let rows = vec![row("id"), row("title"), row("title_key"), row("body")];
        assert_eq!(filtered_fields(&rows, ""), vec![0, 1, 2, 3]);
        assert_eq!(filtered_fields(&rows, "  "), vec![0, 1, 2, 3]);
        // Any case, and the view's index, which the session selects by.
        assert_eq!(filtered_fields(&rows, "TITLE"), vec![1, 2]);
        assert_eq!(filtered_fields(&rows, "_key"), vec![2]);
        assert!(filtered_fields(&rows, "price").is_empty());
    }

    #[test]
    fn the_rows_say_what_they_hold() {
        let tr = &crate::words::english();
        let body = TermsFieldRow {
            field: field(
                "body",
                IndexOptions::DocsAndFreqsAndPositionsAndOffsets,
                0,
                0,
            ),
            kind: TermsRowKind::Terms,
        };
        let price = TermsFieldRow {
            field: field("price", IndexOptions::None, 1, 0),
            kind: TermsRowKind::Points,
        };
        assert_eq!(holds(tr, &body), "offsets");
        assert_eq!(holds(tr, &price), "1d × 8 B");
        assert_eq!(
            fields_caption(&crate::words::english(), 22),
            "22 fields with postings, points, vectors or doc values"
        );
        let v = view(vec![body, price], Some(1));
        assert_eq!(selected_row(&v).map(|r| r.kind), Some(TermsRowKind::Points));
    }

    #[test]
    fn the_terms_caption_says_where_they_start_and_whether_more_come() {
        let tr = &crate::words::english();
        let mut terms = term_list(&[("the", 484)], 0, 22, 0, false);
        terms.from = Some(BytesValue {
            value: "the".into(),
            binary: false,
        });
        assert_eq!(terms_caption(tr, &terms), "22 terms around “the”");
        terms.more = true;
        terms.size = 100;
        assert_eq!(
            terms_caption(tr, &terms),
            "100 loaded, more below around “the”"
        );
        assert_eq!(freq_text(tr, -1), NONE);
        assert_eq!(freq_text(tr, 4697), "4,697");
    }

    #[test]
    fn the_postings_caption_names_the_selected_document() {
        let tr = &crate::words::english();
        let postings = TermsPostingList {
            sort: None,
            field: "body".into(),
            term: BytesValue {
                value: "the".into(),
                binary: false,
            },
            filter: None,
            doc_freq: 484,
            list: 4,
            offset: 0,
            size: 100,
            postings: vec![Posting {
                doc_id: 1,
                deleted: false,
                freq: Some(15),
                in_filter: None,
                positions: Vec::new(),
            }],
            more: true,
            error: None,
            selected: 0,
        };
        assert_eq!(
            postings_caption(tr, &postings, false),
            "Document 1 · 100 of 484 loaded, more below"
        );
        assert_eq!(postings_sub(tr, &postings), "body · 484 documents");
    }

    #[test]
    fn a_cell_is_open_closed_or_a_leaf() {
        let mut cell = PointTreeRow {
            segment: 0,
            path: vec![0, 0],
            name: None,
            min: PointValue {
                dimensions: vec!["00".into()],
            },
            max: PointValue {
                dimensions: vec!["ff".into()],
            },
            size: 64,
            leaf: Some(false),
            expanded: false,
            loading: false,
            error: None,
        };
        assert_eq!(cell_glyph(&cell), icons::CHEVRON_RIGHT);
        cell.expanded = true;
        assert_eq!(cell_glyph(&cell), icons::CHEVRON_DOWN);
        cell.leaf = Some(true);
        assert_eq!(cell_glyph(&cell), icons::CIRCLE_DOT);
    }

    #[test]
    fn the_graph_rows_nest_segments_levels_and_nodes() {
        let tr = &crate::words::english();
        let graph = TermsKnnGraph {
            sort: None,
            field: "embedding".into(),
            graph: None,
            error: None,
            list: 1,
            offset: 0,
            size: 0,
            rows: Vec::new(),
            selected: 0,
            shown: None,
            shown_list: 2,
            neighbour: 0,
            walk: Vec::new(),
            node_error: None,
        };
        let row = |kind, level: Option<i32>, node: Option<KnnGraphNode>| KnnGraphRow {
            kind,
            segment: 0,
            info: None,
            expanded: true,
            level,
            total: 14,
            fetched: 10,
            node,
            loading: false,
            error: None,
        };
        let (depth, glyph, label, strong, _) =
            graph_row(tr, &graph, &row(KnnGraphRowKind::Segment, None, None));
        assert_eq!(
            (depth, glyph, label.as_str(), strong),
            (0, icons::CHEVRON_DOWN, "segment 0", true)
        );
        let (depth, _, label, _, right) =
            graph_row(tr, &graph, &row(KnnGraphRowKind::Level, Some(1), None));
        assert_eq!(
            (depth, label.as_str(), right.as_str()),
            (1, "Level 1", "14 nodes")
        );
        let (depth, glyph, label, ..) = graph_row(
            tr,
            &graph,
            &row(KnnGraphRowKind::Node, Some(1), Some(node(4, 5, false))),
        );
        assert_eq!(
            (depth, glyph, label.as_str()),
            (2, icons::CIRCLE_DOT, "4 → doc 5")
        );
        let (_, glyph, label, _, right) =
            graph_row(tr, &graph, &row(KnnGraphRowKind::More, Some(0), None));
        assert_eq!(
            (glyph, label.as_str(), right.as_str()),
            (icons::ELLIPSIS, "4 more", "10 of 14")
        );
    }

    #[test]
    fn the_neighbours_are_every_levels_top_level_first() {
        let neighbour = |ord| KnnGraphNeighbour {
            node: node(ord, ord + 1, ord == 36),
            score: crate::protocol::Float32::Float(0.9),
        };
        let shown = GetKnnGraphNodeResult {
            segment: 0,
            node: node(4, 5, false),
            levels: vec![
                KnnGraphLevel {
                    level: 1,
                    neighbours: vec![neighbour(54), neighbour(63)],
                },
                KnnGraphLevel {
                    level: 0,
                    neighbours: vec![neighbour(36)],
                },
            ],
        };
        let all = neighbours(&shown);
        let flat: Vec<(i32, i32)> = all
            .iter()
            .map(|n| (n.level, n.neighbour.node.ord))
            .collect();
        assert_eq!(flat, vec![(1, 54), (1, 63), (0, 36)]);
        assert_eq!(score_text(&all[0].neighbour.score), "0.9000");
    }

    #[test]
    fn a_long_walk_shows_its_last_nodes() {
        assert_eq!(walk_shown(&[4, 6]), vec!["4", "6"]);
        let long: Vec<i32> = (1..=8).collect();
        assert_eq!(walk_shown(&long), vec!["…", "3", "4", "5", "6", "7", "8"]);
    }

    #[test]
    fn the_keyboard_and_the_session_agree_on_the_focused_column() {
        let mut sync = FocusSync::default();
        // The first view: the keyboard goes where the session's focus is.
        assert_eq!(
            sync.after(TermsColumn::Fields, None),
            FocusStep::Follow(TermsColumn::Fields)
        );
        assert_eq!(
            sync.after(TermsColumn::Fields, Some(TermsColumn::Fields)),
            FocusStep::Nothing
        );
        // Tab to the terms: the session is told once, until its view says so.
        assert_eq!(
            sync.after(TermsColumn::Fields, Some(TermsColumn::Terms)),
            FocusStep::Tell(TermsColumn::Terms)
        );
        assert_eq!(
            sync.after(TermsColumn::Fields, Some(TermsColumn::Terms)),
            FocusStep::Nothing
        );
        assert_eq!(
            sync.after(TermsColumn::Terms, Some(TermsColumn::Terms)),
            FocusStep::Nothing
        );
        // A hand-off moves the session's focus to the postings: the keyboard follows.
        assert_eq!(
            sync.after(TermsColumn::Postings, Some(TermsColumn::Terms)),
            FocusStep::Follow(TermsColumn::Postings)
        );
        assert_eq!(
            sync.after(TermsColumn::Postings, Some(TermsColumn::Postings)),
            FocusStep::Nothing
        );
    }

    fn doc_values_row(name: &str, kind: DocValuesType) -> TermsFieldRow {
        TermsFieldRow {
            field: IndexField {
                doc_values_type: kind,
                ..field(name, IndexOptions::Docs, 0, 0)
            },
            kind: TermsRowKind::DocValues,
        }
    }

    fn value_list(from: Option<&str>, size: i32, more: bool) -> TermsDocValueList {
        TermsDocValueList {
            sort: None,
            field: "brand".into(),
            from: from.map(|f| BytesValue {
                value: f.into(),
                binary: false,
            }),
            list: 9,
            offset: 0,
            size,
            entries: vec![DocValueEntry {
                value: BytesValue {
                    value: "Acme".into(),
                    binary: false,
                },
                segments: 2,
            }],
            more,
            error: None,
            selected: 0,
        }
    }

    fn doc_values(values: Option<TermsDocValueList>) -> TermsDocValues {
        TermsDocValues {
            field: "brand".into(),
            type_: DocValuesType::Sorted,
            values,
            number: DocValuesNumber::Long,
            stats: None,
            comparison: None,
            can_compare: true,
            search: None,
        }
    }

    #[test]
    fn a_doc_values_row_says_its_type_and_counts_with_its_fields_terms_as_one_field() {
        let tr = &crate::words::english();
        let terms = TermsFieldRow {
            field: field("brand", IndexOptions::Docs, 0, 0),
            kind: TermsRowKind::Terms,
        };
        let values = doc_values_row("brand", DocValuesType::SortedSet);
        assert_eq!(holds(tr, &values), "sorted set");
        assert_eq!(kind_glyph(values.kind), icons::DATABASE);
        assert_eq!(kind_title(tr, TermsRowKind::DocValues), "Doc values");
        assert_eq!(field_count(&[terms, values]), 1);
        assert!(holds_numbers(DocValuesType::SortedNumeric));
        assert!(!holds_numbers(DocValuesType::Sorted));
        assert!(holds_several(DocValuesType::SortedSet));
        assert!(!holds_several(DocValuesType::Numeric));
    }

    #[test]
    fn the_seek_line_follows_the_values_of_a_doc_values_row() {
        let mut v = view(
            vec![doc_values_row("brand", DocValuesType::Sorted)],
            Some(0),
        );
        v.terms = Some(term_list(&[("acme", 1)], 0, 1, 0, false));
        assert_eq!(sought(&v).0, Some(3));
        v.doc_values = Some(doc_values(Some(value_list(Some("B"), 1, false))));
        let (list, from) = sought(&v);
        assert_eq!(list, Some(9));
        assert_eq!(from.map(|f| f.value.as_str()), Some("B"));
    }

    #[test]
    fn the_values_caption_says_where_they_start_and_whether_more_come() {
        let tr = &crate::words::english();
        assert_eq!(values_caption(tr, &value_list(None, 1, false)), "1 value");
        assert_eq!(
            values_caption(tr, &value_list(None, 100, true)),
            "100 loaded, more below"
        );
        assert_eq!(
            values_caption(tr, &value_list(Some("B"), 2, false)),
            "2 values around “B”"
        );
        let more = value_list(None, 100, true);
        let w = values_window(&more);
        assert_eq!(
            (w.list, w.size, w.selected, w.more),
            (9, 100, Some(0), true)
        );
    }

    #[test]
    fn a_doc_value_searches_its_documents_as_the_search_screen_takes_it() {
        let search = TermsDocValueSearch {
            field: "brand".into(),
            number: DocValuesNumber::Long,
            hex: false,
            values: vec!["Acme".into()],
        };
        match doc_value_search(&search) {
            search::Show::DocValues {
                field,
                number,
                hex,
                values,
            } => {
                assert_eq!(field, "brand");
                assert_eq!(number, DocValuesNumber::Long);
                assert!(!hex);
                assert_eq!(values, vec!["Acme".to_string()]);
            }
            other => panic!("not a doc values search: {other:?}"),
        }
    }
}
