//! A document and its fields (features DO-1 to DO-8 of leia's `docs/ui/features.md`): the fields
//! of the document shown, sortable and with the empty ones hidden or not; the selected field's
//! details, its stored values, doc values in the format chosen, its vector, its term vector and the
//! rebuild of what it was indexed with; the steps from document to document, through the segments
//! with the pin and through the filter; a posting from the terms with where its term occurs and the
//! walk through the term's documents; and the viewer of a value whole. All of it is the documents
//! session's `DocumentsView` (leia's ADR 0140, ADR 0142, ADR 0154), its lists whole.
//!
//! The jumps to the terms, the search and the analysis are wired; the commit's comes with its
//! screen, as the frames draw it.

mod viewer;

use egui::{Align, Key, Layout, Modifiers, ScrollArea, Ui, vec2};

use crate::{
    format::{self, NONE, num},
    i18n::Arg,
    marks,
    methods::{
        ArrangeDocuments, CancelDocuments, ClearDocumentsFilter, FilterDocuments, MarkDocuments,
        OpenDocumentsRow, PinDocumentsSegment, RebuildDocumentsField, RestoreDocuments,
        SeekDocumentsField, SelectDocumentsRow, ShowDocument, ShowDocumentsHit, ShowDocumentsPoint,
        ShowDocumentsSearchHit, ShowDocumentsSegment, StartDocumentsScreen, StepDocument,
        StepDocumentsSegment, ViewDocumentsMatches,
    },
    protocol::{
        DocValuesNumber, DocumentField, DocumentsArrangeParams, DocumentsDocParams,
        DocumentsFilterParams, DocumentsHitParams, DocumentsJump, DocumentsJumpKind,
        DocumentsMarkParams, DocumentsMatchQuery, DocumentsNormLength, DocumentsPinParams,
        DocumentsPointParams, DocumentsRebuild, DocumentsRebuildState, DocumentsRow,
        DocumentsRowParams, DocumentsSearchHitParams, DocumentsSeekParams, DocumentsSegmentParams,
        DocumentsSort, DocumentsStepParams, DocumentsView, DocumentsViewMatchesParams,
        DocumentsWalk, Feature, FieldMatches, IndexField, IndexOptions, KnnVector, MatchSpan,
        OpenIndexResult, PointValue, SessionChanged, SessionParams, StartDocumentsParams,
        StartFilterParams, TermPosition, TermVectorTerm, TermsHit, TermsRowKind, VectorEncoding,
    },
    rpc::{Call, Client},
    session::Session,
    values::ValueTexts,
    widgets::jobs::{Job, job_row},
    words,
};
use leia_widgets::button::{IconButton, Size, menu_item};
use leia_widgets::{
    alert::{Kind, alert},
    bands::{self, Foot},
    field::{self, TextField, select},
    icons, keys, split, states,
    table::{Column, Height, Sort, SortKey, Table, TableResponse, WholeRows, Width, Windowed},
    theme::{self, Tone, Variant, c},
};

use super::{Nav, analysis, commits, search, terms};
use viewer::{Browse, Delimiters, Viewer, ViewerStep};

/// The details' width until the divider is moved, and the least of either side.
const DETAILS_W: f32 = 350.0;
const MIN_SIDE: f32 = 280.0;
/// The fields' height at least.
const MIN_HEIGHT: f32 = 360.0;
/// Below the compact width, the fields' height.
const STACKED_HEIGHT: f32 = 300.0;
/// Below this width, the fields' controls go below the seek line.
const NARROW_FOOTER: f32 = 560.0;

/// How many characters of a stored value the details show before the viewer.
const DETAIL_CHARS: usize = 300;
/// The value column's text at most.
const SUMMARY_CHARS: usize = 120;

/// A hand-off to the documents.
#[derive(Clone, Debug)]
pub enum Show {
    /// A posting of the terms: its document, where its term occurs, and the walk.
    Hit(TermsHit),
    /// A point's or a vector's document, from the terms.
    Point { field: String, doc_id: i32 },
    /// The documents that store a field, from the overview (DO-7 from OV-4).
    Storing { field: String },
    /// A search's hit, with its matches marked and the walk through the hits (DO-8 from SE-1).
    SearchHit {
        doc_id: i32,
        matches: Option<Box<DocumentsMatchQuery>>,
    },
    /// A hit's value whole, with every match in it, in the viewer (DO-2 from SE-11).
    Matches {
        doc_id: i32,
        matches: Option<Box<DocumentsMatchQuery>>,
        field: String,
        index: i32,
        spans: Vec<MatchSpan>,
        match_count: i32,
    },
    /// A search's hits as the filter the steps go through (DO-7 from SE-13).
    Filter {
        label: String,
        filter: Box<StartFilterParams>,
        start_doc: i32,
    },
    /// A segment's first document, the segment pinned, from the commits (DO-6 from CO-2).
    Segment { index: i32, segment: String },
    /// A document's field, from a hint why it doesn't match the search (DO-1 from SE-15).
    Field { doc_id: i32, field: String },
}

/// What the documents ask of the other screens.
#[derive(Clone, Debug)]
pub enum Out {
    /// A field's terms, points or graph node, on the terms.
    Terms(terms::Show),
    /// A search: of the field's doc values, the documents like this one, or the nearest to its
    /// vector.
    Search(search::Show),
    /// The next or previous posting of the hit's term, or hit of the search: the terms or the
    /// search step it, and hand it back.
    Walk { forward: bool },
    /// The selected field's value, analyzed for its field.
    Analysis(analysis::Show),
    /// The document's segment, in the opened commit, on the commits (CO-3).
    Commit(commits::Show),
}

/// The doc values' number formats, in the order Ctrl+N goes through them.
const NUMBERS: [DocValuesNumber; 5] = [
    DocValuesNumber::Long,
    DocValuesNumber::Double,
    DocValuesNumber::SortableDouble,
    DocValuesNumber::Float,
    DocValuesNumber::SortableFloat,
];

#[derive(Default)]
pub struct DocumentsScreen {
    session: Session<DocumentsView>,
    /// A hand-off, sent once the session is live.
    pending: Option<Show>,
    /// The field seek as typed.
    seek: String,
    /// The Go to line as typed, and why it can't go there.
    go_to: String,
    go_to_error: Option<String>,
    /// The document the Go to line last showed.
    go_to_shown: Option<i32>,
    values: ValueTexts,
    viewer: Option<Viewer>,
    /// Whether the viewer shows the next document from its last value: it stepped back into it.
    viewer_at_last: bool,
    /// The delimiters last applied in the viewer, for the next one.
    delimiters: Delimiters,
    /// The serial of the value the view last asked to open, and the documents shown count.
    opened_serial: i64,
    shown: i64,
    /// Whether the search shows a search to explain the document against (SE-10), as the root
    /// says each frame.
    search_ready: bool,
}

impl DocumentsScreen {
    /// Starts the documents' session once they are shown, and again once leia ended it, as it does
    /// when another index opens.
    pub fn ensure_started(&mut self, client: &impl Call) {
        self.session.ensure_started(client, |c| {
            c.call::<StartDocumentsScreen>(StartDocumentsParams { doc_id: None })
        });
    }

    /// Another index opened: a start that failed is tried again for it; the viewer and a hand-off
    /// were the last one's.
    pub fn index_changed(&mut self) {
        if self.session.view().is_none() && self.session.error.is_some() && !self.session.busy() {
            self.session.forget();
        }
        self.values = ValueTexts::default();
        self.pending = None;
        self.viewer = None;
        self.go_to_shown = None;
    }

    /// Whether the first view is still to come.
    pub fn waiting(&self) -> bool {
        self.session.view().is_none() && self.session.error.is_none()
    }

    /// Whether the search shows a search that Explain for the search can explain the document
    /// against; without one, the jump says to search first.
    pub fn set_search_ready(&mut self, ready: bool) {
        self.search_ready = ready;
    }

    /// Whether a call is in flight or leia works for the view.
    pub fn busy(&self) -> bool {
        self.session.busy()
            || self.pending.is_some()
            || self.values.busy()
            || self.viewer.as_ref().is_some_and(Viewer::busy)
            || self.session.view().is_some_and(|v| {
                v.loading
                    || v.rebuilding
                    || v.filter.as_ref().is_some_and(|f| f.building)
                    || v.matches.as_ref().is_some_and(|m| m.finding)
            })
    }

    /// Takes the answers and this frame's notifications, and sends a hand-off once it can.
    pub fn poll(&mut self, client: &impl Call, changes: &[SessionChanged]) {
        self.session.update(client, changes);
        self.values.poll();
        if let Some(viewer) = &mut self.viewer {
            viewer.poll();
        }
        if let Some(session) = self.live().map(|v| v.session)
            && let Some(show) = self.pending.take()
        {
            match show {
                Show::Hit(hit) => self
                    .session
                    .push(client.call::<ShowDocumentsHit>(DocumentsHitParams { session, hit })),
                Show::Point { field, doc_id } => {
                    self.session
                        .push(client.call::<ShowDocumentsPoint>(DocumentsPointParams {
                            session,
                            field,
                            doc_id,
                        }))
                }
                Show::Storing { field } => self
                    .session
                    .push(client.call::<FilterDocuments>(storing_params(session, field))),
                Show::SearchHit { doc_id, matches } => self.session.push(
                    client.call::<ShowDocumentsSearchHit>(DocumentsSearchHitParams {
                        session,
                        doc_id,
                        matches: matches.map(|m| *m),
                    }),
                ),
                Show::Matches {
                    doc_id,
                    matches,
                    field,
                    index,
                    spans,
                    match_count,
                } => self.session.push(client.call::<ViewDocumentsMatches>(
                    DocumentsViewMatchesParams {
                        session,
                        doc_id,
                        matches: matches.map(|m| *m),
                        field,
                        index,
                        spans,
                        match_count,
                    },
                )),
                Show::Filter {
                    label,
                    filter,
                    start_doc,
                } => self
                    .session
                    .push(client.call::<FilterDocuments>(DocumentsFilterParams {
                        session,
                        label,
                        filter: *filter,
                        start_doc,
                    })),
                Show::Segment { index, segment } => {
                    self.session
                        .push(client.call::<ShowDocumentsSegment>(DocumentsSegmentParams {
                            session,
                            index,
                            segment,
                        }))
                }
                Show::Field { doc_id, field } => {
                    // leia answers in order: the document, then its field selected.
                    self.session
                        .push(client.call::<ShowDocument>(DocumentsDocParams { session, doc_id }));
                    self.session
                        .push(client.call::<SeekDocumentsField>(DocumentsSeekParams {
                            session,
                            text: field,
                        }));
                }
            }
        }
    }

    /// Shows what another screen handed over.
    pub fn show(&mut self, show: Show) {
        self.pending = Some(show);
    }

    /// The walk's next posting, which the terms stepped to: shown at once, without a hand-off.
    pub fn walked(&mut self, client: &impl Call, hit: TermsHit) {
        if let Some(session) = self.live().map(|v| v.session) {
            self.session
                .push(client.call::<ShowDocumentsHit>(DocumentsHitParams { session, hit }));
        }
    }

    /// What the steps of Ctrl+[ and Ctrl+] walk through: a term's documents or a search's hits.
    pub fn walk(&self) -> Option<DocumentsWalk> {
        self.live().and_then(|v| v.walk)
    }

    /// The id of the documents' filter on the server, once it is built, for the terms (ADR 0032).
    pub fn filter_id(&self) -> Option<i64> {
        self.session
            .view()
            .filter(|_| !self.session.closed())
            .and_then(|v| v.filter.as_ref())
            .and_then(|f| f.id)
    }

    /// Keeps where the view is under `mark`, before a hand-off leaves it (MK-1); whether it could.
    pub fn mark(&mut self, client: &impl Call, mark: i64) -> bool {
        let Some(session) = self.live().map(|v| v.session) else {
            return false;
        };
        self.session
            .push(client.call::<MarkDocuments>(DocumentsMarkParams { session, mark }));
        true
    }

    /// Brings the view back to where `mark` kept it.
    pub fn restore(&mut self, client: &impl Call, mark: i64) {
        if let Some(session) = self.live().map(|v| v.session) {
            self.session
                .push(client.call::<RestoreDocuments>(DocumentsMarkParams { session, mark }));
        }
    }

    /// The title bar's Export… of the document shown (XC-2, XC-3), Ctrl+Shift+E; disabled with
    /// `export_blocked` (another export running). Answers the document to export, once asked.
    pub fn actions(
        &self,
        ui: &mut Ui,
        features: &[Feature],
        export_blocked: Option<&str>,
    ) -> Option<i32> {
        let view = self.live()?;
        let tr = &crate::words::tr(ui.ctx());
        // The key of the words that say why not.
        let why_not = if !features.contains(&Feature::Documents) {
            Some("gui-documents-no-reading")
        } else if !view.loaded {
            Some("gui-documents-none-shown")
        } else {
            export_blocked
        };
        crate::screens::export::opener(ui, &tr.t("gui-action-export-dialog"), why_not)
            .then_some(view.doc_id)
    }

    /// The live view, for an operation: none once leia ended the session.
    fn live(&self) -> Option<&DocumentsView> {
        self.session.view().filter(|_| !self.session.closed())
    }

    fn call<M: crate::rpc::Method<Result = DocumentsView>>(
        &mut self,
        client: &impl Call,
        params: impl FnOnce(i64) -> M::Params,
    ) {
        if let Some(session) = self.live().map(|v| v.session) {
            self.session.push(client.call::<M>(params(session)));
        }
    }

    fn act(&mut self, tr: &crate::i18n::Tr, client: &impl Call, view: &DocumentsView, ask: Ask) {
        match ask {
            Ask::Show(doc_id) => {
                self.call::<ShowDocument>(client, |session| DocumentsDocParams { session, doc_id });
            }
            Ask::Step(forward) => {
                self.call::<StepDocument>(client, |session| DocumentsStepParams {
                    session,
                    forward,
                });
            }
            Ask::StepSegment(forward) => {
                self.call::<StepDocumentsSegment>(client, |session| DocumentsStepParams {
                    session,
                    forward,
                });
            }
            Ask::Pin(pinned) => {
                self.call::<PinDocumentsSegment>(client, |session| DocumentsPinParams {
                    session,
                    pinned,
                });
            }
            Ask::Select(row) => {
                self.call::<SelectDocumentsRow>(client, |session| DocumentsRowParams {
                    session,
                    row: row as i32,
                });
            }
            Ask::Seek(text) => {
                self.call::<SeekDocumentsField>(client, |session| DocumentsSeekParams {
                    session,
                    text,
                });
            }
            Ask::Arrange {
                sort,
                descending,
                hide_empty,
                numbers,
            } => {
                self.call::<ArrangeDocuments>(client, |session| DocumentsArrangeParams {
                    session,
                    sort,
                    descending,
                    hide_empty,
                    numbers,
                });
            }
            Ask::OpenRow => {
                self.call::<OpenDocumentsRow>(client, |session| SessionParams { session });
            }
            Ask::Rebuild => {
                self.call::<RebuildDocumentsField>(client, |session| SessionParams { session });
            }
            Ask::Cancel => {
                self.call::<CancelDocuments>(client, |session| SessionParams { session });
            }
            Ask::ClearFilter => {
                self.call::<ClearDocumentsFilter>(client, |session| SessionParams { session });
            }
            Ask::View(index) => {
                if let Some(row) = view.selected_row.and_then(|r| usize::try_from(r).ok()) {
                    self.open_viewer_on(tr, view, row, index);
                }
            }
            Ask::ViewRow(row) => self.open_viewer_on(tr, view, row, 0),
        }
    }

    /// Opens the viewer on the values of the field in row `row`, from the one at `index` on.
    fn open_viewer_on(
        &mut self,
        tr: &crate::i18n::Tr,
        view: &DocumentsView,
        row: usize,
        index: usize,
    ) {
        let Some(row) = view.rows.get(row) else {
            return;
        };
        let values = self.values_of(tr, view, &row.field);
        if values.is_empty() {
            return;
        }
        let mut viewer = Viewer::new(
            view.doc_id,
            row.field.name.clone(),
            values,
            index,
            self.delimiters.clone(),
        );
        // A search hit's matches in the field: marked, the value asked for shown.
        let found = found_in(view, &row.field.name);
        viewer = viewer.marked_as(found);
        if let Some(found) = found {
            let at = i32::try_from(index).unwrap_or(0);
            let mut values: Vec<_> = found.values.iter().collect();
            // The one asked for last, so that the viewer stays on it.
            values.sort_by_key(|v| v.value_index == at);
            for value in values {
                let spans = value
                    .spans
                    .iter()
                    .filter_map(|s| {
                        Some(usize::try_from(s.start).ok()?..usize::try_from(s.end).ok()?)
                    })
                    .collect();
                let count = usize::try_from(value.match_count).unwrap_or(0);
                viewer = viewer.with_matches(value.value_index, spans, count);
            }
        }
        self.viewer = Some(viewer);
    }

    /// A field's values as the viewer shows them, the doc values' numbers in the view's format.
    fn values_of(
        &self,
        tr: &crate::i18n::Tr,
        view: &DocumentsView,
        field: &crate::protocol::DocumentField,
    ) -> Vec<viewer::Value> {
        viewer::values_of(tr, field, |n| self.values.number(n, view.numbers))
    }

    /// A new document shown shows the viewer's field in it (ADR 0142 §6), and matches that come
    /// later are marked; a value the view asks to open opens it, once. Answers the selection of the
    /// viewer's field, which a document that hid it left.
    fn follow(&mut self, tr: &crate::i18n::Tr, view: &DocumentsView) -> Option<Ask> {
        let mut ask = None;
        let another = view.shown != self.shown;
        self.shown = view.shown;
        if let Some(field) = self.viewer.as_ref().map(|v| v.field().to_owned()) {
            let found = found_in(view, &field);
            if another {
                let row = view.rows.iter().position(|r| r.field.name == field);
                let values =
                    row.map_or_else(Vec::new, |r| self.values_of(tr, view, &view.rows[r].field));
                let at_last = std::mem::take(&mut self.viewer_at_last);
                if let Some(viewer) = &mut self.viewer {
                    viewer.follow(view.doc_id, values, at_last, found);
                }
                // The selection follows the viewer's field, so that its matches come and closing
                // ends on it; but a term hit's field is selected on purpose.
                if let Some(row) = row
                    && view.selected_row != i32::try_from(row).ok()
                    && !view.hit_shown
                {
                    ask = Some(Ask::Select(row));
                }
            } else if let Some(viewer) = &mut self.viewer {
                viewer.highlight(found);
            }
            if let Some(viewer) = &mut self.viewer {
                viewer.browse(browse(tr, view));
            }
        }
        if self.go_to_shown != Some(view.doc_id) {
            self.go_to_shown = Some(view.doc_id);
            self.go_to = view.doc_id.to_string();
            self.go_to_error = None;
        }
        if let Some(open) = &view.value_to_open
            && open.serial != self.opened_serial
        {
            self.opened_serial = open.serial;
            if let Some(row) = view.rows.iter().find(|r| r.field.name == open.field) {
                let values = self.values_of(tr, view, &row.field);
                if !values.is_empty() {
                    let found = found_in(view, &open.field);
                    let spans = open
                        .spans
                        .iter()
                        .filter_map(|s| {
                            Some(usize::try_from(s.start).ok()?..usize::try_from(s.end).ok()?)
                        })
                        .collect();
                    let viewer = Viewer::new(
                        open.doc_id,
                        open.field.clone(),
                        values,
                        0,
                        self.delimiters.clone(),
                    )
                    .with_matches(
                        open.index,
                        spans,
                        usize::try_from(open.match_count).unwrap_or(0),
                    )
                    .marked_as(found);
                    self.viewer = Some(viewer);
                    if let Some(viewer) = &mut self.viewer {
                        viewer.browse(browse(tr, view));
                    }
                }
            }
        }
        ask
    }

    /// Draws the documents of `opened`; answers what it asks of the other screens.
    pub fn ui(&mut self, ui: &mut Ui, client: &Client, opened: &OpenIndexResult) -> Option<Out> {
        let tr = &crate::words::tr(ui.ctx());
        let Some(view) = self.session.view().cloned() else {
            theme::page_header(
                ui,
                &Nav::Documents.title(tr),
                &tr.t("gui-documents-description"),
            );
            if let Some(error) = &self.session.error {
                alert(
                    ui,
                    Kind::Error,
                    &tr.t("gui-documents-not-started"),
                    &error.message,
                    &[],
                );
            } else {
                theme::spinner(ui, 16.0);
            }
            return None;
        };
        let mut view = view;
        if !self.search_ready {
            search_first(&mut view.jumps);
        }
        let select = self.follow(tr, &view);
        self.ask_values(client, &view);
        let features = &opened.features;
        let mut asks: Vec<Ask> = select.into_iter().collect();
        let mut out = None;
        // The documents' Go to line is under the viewer: Ctrl+G goes to the viewer's.
        if let Some(viewer) = &mut self.viewer
            && ui.input_mut(|i| i.consume_key(Modifiers::CTRL, Key::G))
        {
            viewer.focus_go_to();
        }

        header(ui, &view, &mut self.go_to, &mut self.go_to_error, &mut asks);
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
        if let Some(walk) = hit_strip(ui, &view) {
            out = Some(Out::Walk { forward: walk });
        }
        if filter_strip(ui, &view) {
            asks.push(Ask::ClearFilter);
        }
        if view.max_doc == 0 {
            ui.add_space(40.0);
            states::empty_state(
                ui,
                icons::INBOX,
                &tr.t("gui-documents-none-title"),
                &tr.t("gui-documents-none-body"),
                &[],
            );
            return None;
        }
        if let Some(error) = &view.error {
            alert(
                ui,
                Kind::Error,
                &tr.t_args(
                    "gui-documents-cannot-read",
                    &[Arg::text("doc", view.doc_id.to_string())],
                ),
                &words::text(tr, error),
                &[],
            );
        }

        let height = if theme::compact(ui) {
            STACKED_HEIGHT
        } else {
            theme::room_below(ui, MIN_HEIGHT)
        };
        let mut seek = self.seek.clone();
        let values = &self.values;
        let (fields, details) = split::split(
            ui,
            "documents", // not words: the split's id
            ui.available_width() - DETAILS_W - 49.0,
            MIN_SIDE,
            |ui| fields_pane(ui, &view, features, values, height, &mut seek),
            |ui| details(ui, &view, features, values, height),
        );
        if seek != self.seek {
            self.seek = seek.clone();
            asks.push(Ask::Seek(seek));
        }
        asks.extend(fields);
        match details {
            Some(DetailsAsk::Ask(ask)) => asks.push(ask),
            Some(DetailsAsk::Jump(jump)) => out = jump_out(tr, &jump),
            None => {}
        }
        if self.viewer.is_none() && ui.memory(|m| m.focused()).is_none() {
            ui.memory_mut(|m| m.request_focus(table_id()));
        }
        if self.viewer.is_none() && !keys::typing(ui.ctx()) {
            keys_of(ui, &view, features, &mut asks, &mut out);
        }
        for ask in asks {
            self.act(tr, client, &view, ask);
        }
        if let Some(viewer) = &mut self.viewer {
            let answer = viewer.show_modal(ui.ctx(), client);
            if let Some(delimiters) = answer.delimiters {
                self.delimiters = delimiters;
            }
            if answer.close {
                self.viewer = None;
            } else if let Some(step) = answer.step {
                match viewer_ask(&view, step) {
                    Some(Ok(ask)) => {
                        self.viewer_at_last = step == ViewerStep::Document(false);
                        self.act(tr, client, &view, ask);
                    }
                    Some(Err(walk)) => out = Some(walk),
                    None => {}
                }
            }
        }
        out
    }

    /// Asks leia for the texts of the doc values' numbers and rebuilt points shown.
    fn ask_values(&mut self, client: &impl Call, view: &DocumentsView) {
        let mut numbers = Vec::new();
        for row in &view.rows {
            if let Some(dv) = &row.field.doc_values {
                numbers.extend(dv.numbers.iter().map(|n| (*n, view.numbers)));
            }
        }
        let mut points: Vec<(&str, &PointValue)> = Vec::new();
        if let Some(rebuild) = &view.rebuild
            && let Some(result) = &rebuild.result
        {
            points.extend(result.points.iter().map(|p| (rebuild.field.as_str(), p)));
        }
        self.values.ask(client, &points, &numbers);
    }
}

#[cfg(test)]
impl DocumentsScreen {
    /// For the wire tests: takes `view` as a frame does, with the viewer opened on its selected
    /// field first if `open`; answers the selection it asks for and what the viewer shows.
    pub(crate) fn viewing(
        &mut self,
        tr: &crate::i18n::Tr,
        view: &DocumentsView,
        open: bool,
    ) -> (Option<i32>, Option<(i32, usize, usize)>) {
        let ask = self.follow(tr, view);
        if open && let Some(row) = view.selected_row.and_then(|r| usize::try_from(r).ok()) {
            self.open_viewer_on(tr, view, row, 0);
        }
        let select = match ask {
            Some(Ask::Select(row)) => i32::try_from(row).ok(),
            _ => None,
        };
        (select, self.viewer.as_ref().map(Viewer::shows))
    }
}

/// What the viewer's step asks of the session, or of the screen that walks; none where the view has
/// nothing to step through.
fn viewer_ask(view: &DocumentsView, step: ViewerStep) -> Option<Result<Ask, Out>> {
    Some(match step {
        ViewerStep::Document(forward) => Ok(Ask::Step(forward)),
        ViewerStep::Walk(forward) => {
            view.walk?;
            Err(Out::Walk { forward })
        }
        ViewerStep::Segment(forward) => Ok(Ask::StepSegment(forward)),
        ViewerStep::Pin(pinned) => {
            if view.segments.is_empty() {
                return None;
            }
            Ok(Ask::Pin(pinned))
        }
        ViewerStep::Show(doc_id) => Ok(Ask::Show(doc_id)),
    })
}

/// The search hit's matches in `field`, if it is the selected one.
fn found_in<'a>(view: &'a DocumentsView, field: &str) -> Option<&'a FieldMatches> {
    view.matches
        .as_ref()
        .and_then(|m| m.selected.as_ref())
        .filter(|m| m.field == field)
}

/// How the viewer steps through the documents, as the view says: what it is in, and its walk.
fn browse(tr: &crate::i18n::Tr, view: &DocumentsView) -> Browse {
    let mut place: Vec<String> = Vec::new();
    if view.deleted {
        place.push(tr.t("common-deleted"));
    }
    if let Some(segment) = view
        .pinned
        .and_then(|s| view.segments.get(usize::try_from(s).ok()?))
    {
        place.push(tr.t_args("gui-viewer-pinned", &[Arg::text("segment", &segment.name)]));
    }
    if let Some(note) = words::opt(tr, &view.note) {
        place.push(note);
    }
    if let Some(filter) = &view.filter {
        place.push(words::text(tr, &filter.title));
    }
    Browse {
        place: place.join(" · "),
        walk: view.walk.is_some(),
        segments: !view.segments.is_empty(),
        pinned: view.pinned.is_some(),
        filtered: view.filter.is_some(),
        max_doc: view.max_doc,
    }
}

/// What the screen's parts ask of the session.
#[derive(Clone, Debug, PartialEq)]
enum Ask {
    Show(i32),
    Step(bool),
    StepSegment(bool),
    Pin(bool),
    Select(usize),
    Seek(String),
    Arrange {
        sort: DocumentsSort,
        descending: bool,
        hide_empty: bool,
        numbers: DocValuesNumber,
    },
    OpenRow,
    Rebuild,
    Cancel,
    ClearFilter,
    /// The viewer, from the selected field's value with this index on.
    View(usize),
    /// The viewer on this row's values, which a double click asks while the row's selection may
    /// still be on its way.
    ViewRow(usize),
}

enum DetailsAsk {
    Ask(Ask),
    Jump(Box<DocumentsJump>),
}

/// The params of the documents that store `field`, the deleted ones not (leia's ADR 0114).
fn storing_params(session: i64, field: String) -> DocumentsFilterParams {
    DocumentsFilterParams {
        session,
        label: format!("stored:{field}"), // not words: the filter's label, a query's form
        filter: StartFilterParams {
            include_deleted: false,
            pattern: None,
            query: None,
            stored_field: Some(field),
        },
        start_doc: 0,
    }
}

/// Where a jump of the view leads: the terms, a search, the analysis or the commits.
fn jump_out(tr: &crate::i18n::Tr, jump: &DocumentsJump) -> Option<Out> {
    jump.does.as_ref()?;
    let search = match jump.kind {
        DocumentsJumpKind::Terms => return jump_to_terms(jump),
        DocumentsJumpKind::Analysis => {
            let field = jump.field.clone()?;
            return Some(Out::Analysis(analysis::Show::Value {
                label: tr.t_args(
                    "common-analysis-doc-value",
                    &[
                        Arg::text("doc", jump.doc_id?.to_string()),
                        Arg::text("field", &field),
                    ],
                ),
                value: jump.text.clone()?,
                field: Some(field),
            }));
        }
        DocumentsJumpKind::Search => search::Show::DocValues {
            field: jump.field.clone()?,
            number: jump.number.unwrap_or(DocValuesNumber::Long),
            hex: jump.hex,
            values: jump.values.clone(),
        },
        DocumentsJumpKind::Similar => search::Show::Like {
            doc_id: jump.doc_id?,
        },
        DocumentsJumpKind::Nearest => search::Show::Nearest {
            field: jump.field.clone()?,
            doc_id: jump.doc_id?,
        },
        DocumentsJumpKind::Explain => search::Show::Explain {
            doc_id: jump.doc_id?,
        },
        DocumentsJumpKind::Commit => {
            return Some(Out::Commit(commits::Show::Segment {
                index: jump.index?,
                segment: jump.segment.clone()?,
            }));
        }
    };
    Some(Out::Search(search))
}

/// The jumps with Explain for the search refused, saying to search first: while the search shows
/// no search to explain against (SE-10), which the documents' session can't know.
fn search_first(jumps: &mut [DocumentsJump]) {
    for jump in jumps {
        if jump.kind == DocumentsJumpKind::Explain && jump.does.is_some() {
            jump.does = None;
            jump.note = Some(crate::protocol::Message {
                key: "gui-documents-search-first".into(),
                args: Vec::new(),
                fallback: "Search first".into(), // not words: the fallback of a key of gui.ftl
            });
        }
    }
}

/// Where the terms jump of the view leads on the terms.
fn jump_to_terms(jump: &DocumentsJump) -> Option<Out> {
    if jump.kind != DocumentsJumpKind::Terms || jump.does.is_none() {
        return None;
    }
    let kind = jump.row.unwrap_or(TermsRowKind::Terms);
    Some(Out::Terms(terms::Show {
        field: jump.field.clone()?,
        kind,
        term: jump.term.clone(),
        node: if kind == TermsRowKind::Graph {
            jump.doc_id
        } else {
            None
        },
    }))
}

/// The arrange params with one thing changed.
fn arrange(view: &DocumentsView) -> Ask {
    Ask::Arrange {
        sort: view.sort,
        descending: view.descending,
        hide_empty: view.hide_empty,
        numbers: view.numbers,
    }
}

fn next_number(n: DocValuesNumber) -> DocValuesNumber {
    let at = NUMBERS.iter().position(|x| *x == n).unwrap_or(0);
    NUMBERS[(at + 1) % NUMBERS.len()]
}

/// The screen's keys, while no field has the keyboard: ←/→ step (through the filter's matches
/// while one is set); Ctrl+[ and Ctrl+] walk the hit's term; Ctrl+, and Ctrl+. the segments, Ctrl+P
/// pins one; Ctrl+V views the selected field's values; Ctrl+I rebuilds it; Ctrl+Shift+B clears the
/// filter; Ctrl+N the number format; Ctrl+E hides the empty fields; Ctrl+S sorts, with Shift the
/// other way; Esc cancels.
fn keys_of(
    ui: &Ui,
    view: &DocumentsView,
    features: &[Feature],
    asks: &mut Vec<Ask>,
    out: &mut Option<Out>,
) {
    let pressed = |modifiers, key| ui.input_mut(|i| i.consume_key(modifiers, key));
    if pressed(Modifiers::NONE, Key::ArrowLeft) {
        asks.push(Ask::Step(false));
    } else if pressed(Modifiers::NONE, Key::ArrowRight) {
        asks.push(Ask::Step(true));
    } else if pressed(Modifiers::CTRL, Key::OpenBracket) {
        if view.walk.is_some() {
            *out = Some(Out::Walk { forward: false });
        }
    } else if pressed(Modifiers::CTRL, Key::CloseBracket) {
        if view.walk.is_some() {
            *out = Some(Out::Walk { forward: true });
        }
    } else if pressed(Modifiers::CTRL, Key::Comma) {
        asks.push(Ask::StepSegment(false));
    } else if pressed(Modifiers::CTRL, Key::Period) {
        asks.push(Ask::StepSegment(true));
    } else if pressed(Modifiers::CTRL, Key::P) {
        if !view.segments.is_empty() {
            asks.push(Ask::Pin(view.pinned.is_none()));
        }
    } else if pressed(Modifiers::CTRL, Key::V) {
        if features.contains(&Feature::StoredValues) && selected_has_values(view) {
            asks.push(Ask::View(0));
        }
    } else if pressed(Modifiers::CTRL, Key::I) {
        if rebuild_offered(view, features) {
            asks.push(Ask::Rebuild);
        }
    } else if pressed(Modifiers::CTRL | Modifiers::SHIFT, Key::B) {
        if view.filter.is_some() {
            asks.push(Ask::ClearFilter);
        }
    } else if pressed(Modifiers::CTRL, Key::N) {
        if let Ask::Arrange {
            sort,
            descending,
            hide_empty,
            ..
        } = arrange(view)
        {
            asks.push(Ask::Arrange {
                sort,
                descending,
                hide_empty,
                numbers: next_number(view.numbers),
            });
        }
    } else if pressed(Modifiers::CTRL, Key::E) {
        asks.push(Ask::Arrange {
            sort: view.sort,
            descending: view.descending,
            hide_empty: !view.hide_empty,
            numbers: view.numbers,
        });
    } else if pressed(Modifiers::CTRL | Modifiers::SHIFT, Key::S) {
        asks.push(Ask::Arrange {
            sort: view.sort,
            descending: !view.descending,
            hide_empty: view.hide_empty,
            numbers: view.numbers,
        });
    } else if pressed(Modifiers::CTRL, Key::S) {
        // The TUI's s: # and the field's name; from a title's sort, back to #.
        let sort = match view.sort {
            DocumentsSort::Number => DocumentsSort::Name,
            _ => DocumentsSort::Number,
        };
        asks.push(Ask::Arrange {
            sort,
            descending: false,
            hide_empty: view.hide_empty,
            numbers: view.numbers,
        });
    } else if (view.rebuilding || view.filter.as_ref().is_some_and(|f| f.building))
        && pressed(Modifiers::NONE, Key::Escape)
    {
        asks.push(Ask::Cancel);
    }
}

// --- The header and the strips -------------------------------------------------------------------

/// A small square outline button with an icon, filled while `on`.
fn outline_icon(ui: &mut Ui, glyph: &str, on: bool, enabled: bool) -> egui::Response {
    ui.add_enabled_ui(enabled, |ui| {
        IconButton::new(glyph)
            .variant(Variant::Outline)
            .size(Size::Small)
            .on(on)
            .show(ui)
    })
    .inner
}

/// Where the document is: `of 0–499 · segment _0, 1 of 0–199`, pinned or not, in which index.
fn position(tr: &crate::i18n::Tr, view: &DocumentsView) -> String {
    let mut out = tr.t_args(
        "common-documents-of-range",
        &[Arg::number("last", i64::from(view.max_doc - 1))],
    );
    if let Some(segment) = view
        .segment
        .and_then(|s| view.segments.get(usize::try_from(s).ok()?))
    {
        let key = if view.pinned == view.segment {
            "gui-documents-in-segment-pinned"
        } else {
            "gui-documents-in-segment"
        };
        out.push_str(" · ");
        out.push_str(&tr.t_args(
            key,
            &[
                Arg::text("segment", &segment.name),
                Arg::number("doc", i64::from(view.doc_id - segment.doc_base)),
                Arg::number("last", i64::from(segment.max_doc - 1)),
            ],
        ));
    }
    if let Some(index) = &view.index {
        out.push_str(" · ");
        out.push_str(&tr.t_args("common-documents-in-index", &[Arg::text("index", index)]));
    }
    out
}

/// The document, where it is, and the steps: previous and next, Go to, the segments and the pin.
fn header(
    ui: &mut Ui,
    view: &DocumentsView,
    go_to: &mut String,
    go_to_error: &mut Option<String>,
    asks: &mut Vec<Ask>,
) {
    let tr = &crate::words::tr(ui.ctx());
    let compact = theme::compact(ui);
    let segments = !view.segments.is_empty();
    let mut items = vec![Step::Previous, Step::Next, Step::Gap, Step::GoTo];
    if segments {
        items.extend([
            Step::Gap,
            Step::SegmentBefore,
            Step::Segment,
            Step::SegmentAfter,
            Step::Pin,
        ]);
    }
    let mut steps = |ui: &mut Ui, rtl: bool| {
        ui.spacing_mut().item_spacing.x = 6.0;
        let order: Vec<Step> = if rtl {
            items.iter().rev().copied().collect()
        } else {
            items.clone()
        };
        for item in order {
            step_item(ui, item, view, (go_to, go_to_error), asks, compact, rtl);
        }
    };
    let title = |ui: &mut Ui| {
        ui.vertical(|ui| {
            ui.spacing_mut().item_spacing.y = 6.0;
            theme::row(ui, 26.0, |ui| {
                ui.spacing_mut().item_spacing.x = 10.0;
                theme::label(
                    ui,
                    tr.t_args(
                        "gui-terms-document-at",
                        &[Arg::number("doc", i64::from(view.doc_id))],
                    ),
                    20.0,
                    c().fg,
                    true,
                );
                if view.deleted {
                    theme::badge(ui, &tr.t("common-deleted"), Tone::Warning);
                }
                if view.loading {
                    theme::spinner(ui, 14.0);
                }
            });
            theme::truncated(ui, position(tr, view), 13.0, c().muted_fg, false);
        });
    };
    if compact {
        title(ui);
        theme::row(ui, 32.0, |ui| steps(ui, false));
    } else {
        ui.horizontal_top(|ui| {
            title(ui);
            ui.allocate_ui_with_layout(
                vec2(ui.available_width(), 32.0),
                Layout::right_to_left(Align::Center),
                |ui| steps(ui, true),
            );
        });
    }
}

/// A part of the header's steps.
#[derive(Clone, Copy, Debug, PartialEq, Eq)]
enum Step {
    Previous,
    Next,
    Gap,
    GoTo,
    SegmentBefore,
    Segment,
    SegmentAfter,
    Pin,
}

fn step_item(
    ui: &mut Ui,
    item: Step,
    view: &DocumentsView,
    (go_to, go_to_error): (&mut String, &mut Option<String>),
    asks: &mut Vec<Ask>,
    compact: bool,
    rtl: bool,
) {
    let tr = &crate::words::tr(ui.ctx());
    let any = view.max_doc > 0;
    let filtered = view.filter.is_some();
    let key = |combination: &str| [Arg::key("key", combination)];
    match item {
        Step::Previous => {
            let hint = tr.t_args(
                if filtered {
                    "gui-documents-filter-before"
                } else {
                    "gui-documents-before"
                },
                &key("←"),
            );
            if outline_icon(ui, icons::CHEVRON_LEFT, false, any)
                .on_hover_text(hint)
                .clicked()
            {
                asks.push(Ask::Step(false));
            }
        }
        Step::Next => {
            let hint = tr.t_args(
                if filtered {
                    "gui-documents-filter-next"
                } else {
                    "gui-documents-next"
                },
                &key("→"),
            );
            if outline_icon(ui, icons::CHEVRON_RIGHT, false, any)
                .on_hover_text(hint)
                .clicked()
            {
                asks.push(Ask::Step(true));
            }
        }
        Step::Gap => ui.add_space(8.0),
        Step::GoTo => {
            // Its label before its line, whichever way the steps are drawn.
            if rtl {
                go_to_line(ui, view, go_to, go_to_error, asks);
            }
            if !compact {
                theme::label(ui, tr.t("gui-documents-go-to"), 12.0, c().muted_fg, false);
            }
            if !rtl {
                go_to_line(ui, view, go_to, go_to_error, asks);
            }
        }
        Step::SegmentBefore => {
            if outline_icon(ui, icons::CHEVRONS_LEFT, false, true)
                .on_hover_text(tr.t_args("gui-documents-segment-before", &key("Ctrl+,")))
                .clicked()
            {
                asks.push(Ask::StepSegment(false));
            }
        }
        Step::Segment => {
            let name = view
                .segment
                .and_then(|s| view.segments.get(usize::try_from(s).ok()?))
                .map_or(NONE, |s| s.name.as_str());
            theme::label(ui, name, 13.0, c().fg, true);
        }
        Step::SegmentAfter => {
            if outline_icon(ui, icons::CHEVRONS_RIGHT, false, true)
                .on_hover_text(tr.t_args("gui-documents-segment-next", &key("Ctrl+.")))
                .clicked()
            {
                asks.push(Ask::StepSegment(true));
            }
        }
        Step::Pin => {
            let pinned = view.pinned.is_some();
            let pin = outline_icon(ui, icons::PIN, pinned, true).on_hover_text(tr.t_args(
                if pinned {
                    "gui-documents-unpin"
                } else {
                    "gui-documents-pin"
                },
                &key("Ctrl+P"),
            ));
            keys::cap(&pin, "P");
            if pin.clicked() {
                asks.push(Ask::Pin(!pinned));
            }
        }
    }
}

/// The Go to line: Enter shows the document typed, or says which numbers there are.
fn go_to_line(
    ui: &mut Ui,
    view: &DocumentsView,
    go_to: &mut String,
    go_to_error: &mut Option<String>,
    asks: &mut Vec<Ask>,
) {
    let tr = &crate::words::tr(ui.ctx());
    let line = TextField::new("documents-go-to", go_to)
        .size(Size::Small)
        .width(78.0)
        .error(go_to_error.is_some())
        .show(ui);
    let line = match go_to_error.as_deref() {
        Some(error) => line.on_hover_text(error),
        None => {
            line.on_hover_text(tr.t_args("gui-documents-go-to-tip", &[Arg::key("key", "Ctrl+G")]))
        }
    };
    keys::cap(&line, "G");
    if ui.input_mut(|i| i.consume_key(Modifiers::CTRL, Key::G)) {
        line.request_focus();
    }
    if line.lost_focus() && ui.input(|i| i.key_pressed(Key::Enter)) {
        match go_to_ask(tr, go_to, view.max_doc) {
            Ok(ask) => {
                *go_to_error = None;
                asks.push(ask);
            }
            Err(why) => *go_to_error = Some(why),
        }
    }
}

/// What the Go to line asks for, or why not.
fn go_to_ask(tr: &crate::i18n::Tr, typed: &str, max_doc: i32) -> Result<Ask, String> {
    match typed.trim().parse::<i32>() {
        Ok(doc) if (0..max_doc).contains(&doc) => Ok(Ask::Show(doc)),
        _ => Err(tr.t_args(
            "common-documents-enter-number",
            &[Arg::number("last", i64::from(max_doc - 1))],
        )),
    }
}

/// A line under the header: its glyph, what it is, a detail, and its actions; answers the action
/// clicked.
fn strip(ui: &mut Ui, glyph: &str, label: &str, detail: &str, actions: &[&str]) -> Option<usize> {
    egui::Frame::new()
        .fill(c().muted)
        .stroke(egui::Stroke::new(1.0, c().border))
        .corner_radius(8)
        .inner_margin(egui::Margin {
            left: 12,
            right: 8,
            top: 6,
            bottom: 6,
        })
        .show(ui, |ui| {
            ui.set_width(ui.available_width());
            theme::row(ui, 32.0, |ui| {
                ui.spacing_mut().item_spacing.x = 8.0;
                theme::icon(ui, glyph, 14.0, c().fg);
                theme::label(ui, label, 13.0, c().fg, true);
                theme::truncated(ui, detail, 13.0, c().muted_fg, false);
                ui.with_layout(Layout::right_to_left(Align::Center), |ui| {
                    ui.spacing_mut().item_spacing.x = 8.0;
                    let mut clicked = None;
                    for (i, action) in actions.iter().enumerate().rev() {
                        if theme::small_button(ui, action, Variant::Outline).clicked() {
                            clicked = Some(i);
                        }
                    }
                    clicked
                })
                .inner
            })
        })
        .inner
}

/// The posting the document came with: its term, where it is among the term's documents, and the
/// walk to the next or previous; or the search hit, with the fields its matches are in. Answers
/// the walk asked for.
fn hit_strip(ui: &mut Ui, view: &DocumentsView) -> Option<bool> {
    let tr = &crate::words::tr(ui.ctx());
    if view.walk == Some(DocumentsWalk::SearchHits) {
        let detail = match &view.matches {
            Some(m) if m.error.is_some() => tr.t("gui-documents-matches-failed"),
            Some(m) if m.finding => tr.t("common-finding-matches"),
            Some(m) => format::counted(tr, "gui-documents-matches-in", m.fields),
            None => tr.t("gui-documents-no-matches"),
        };
        return strip(
            ui,
            icons::SEARCH,
            &tr.t("gui-documents-search-hit"),
            &detail,
            &[&tr.t("gui-action-previous"), &tr.t("gui-action-next")],
        )
        .map(|i| i == 1);
    }
    let hit = view.hit.as_ref()?;
    let label = format!("{}:{}", hit.field, texts(&hit.term.value, hit.term.binary));
    let mut args = vec![
        Arg::number("index", i64::from(hit.index + 1)),
        Arg::number("count", i64::from(hit.doc_freq)),
    ];
    let detail = if view.hit_shown {
        tr.t_args("gui-documents-hit", &args)
    } else {
        args.push(Arg::number("doc", i64::from(hit.doc_id)));
        tr.t_args("gui-documents-hit-other", &args)
    };
    let walk = view.walk == Some(DocumentsWalk::TermDocs);
    let (previous, next) = (tr.t("gui-action-previous"), tr.t("gui-action-next"));
    let both = [previous.as_str(), next.as_str()];
    let actions: &[&str] = if walk { &both } else { &[] };
    strip(ui, icons::LIST, &label, &detail, actions).map(|i| i == 1)
}

/// The filter the steps go through: its title, while it is built, and Clear; answers Clear.
fn filter_strip(ui: &mut Ui, view: &DocumentsView) -> bool {
    let tr = &crate::words::tr(ui.ctx());
    let Some(filter) = &view.filter else {
        return false;
    };
    let detail = if filter.building {
        tr.t("gui-documents-building")
    } else if filter.error {
        tr.t("common-failed")
    } else {
        tr.t_args(
            "gui-documents-filter-steps",
            &[Arg::key("previous", "←"), Arg::key("next", "→")],
        )
    };
    strip(
        ui,
        icons::LIST_FILTER,
        &words::text(tr, &filter.title),
        &detail,
        &[&tr.t("gui-action-clear")],
    )
    .is_some()
}

/// A text of the wire, binary as hex with `0x`.
fn texts(value: &str, binary: bool) -> String {
    if binary {
        format!("0x{value}")
    } else {
        value.to_owned()
    }
}

// --- The fields (DO-1) -------------------------------------------------------------------------------

/// The columns of the fields table, the spacer before the value without a sort.
const SORTS: [Option<DocumentsSort>; 6] = [
    Some(DocumentsSort::Number),
    Some(DocumentsSort::Name),
    Some(DocumentsSort::Flags),
    Some(DocumentsSort::Norm),
    None,
    Some(DocumentsSort::Value),
];

fn sort_column(sort: DocumentsSort) -> usize {
    SORTS.iter().position(|s| *s == Some(sort)).unwrap_or(0)
}

fn selected_row(view: &DocumentsView) -> Option<&DocumentsRow> {
    view.rows.get(usize::try_from(view.selected_row?).ok()?)
}

/// The table's id, the focus stop of the fields.
fn table_id() -> egui::Id {
    Table::new("documents-fields", &[]).id()
}

/// The fields of the document and, below them, the field seek, hide empty and the number format;
/// answers what they ask.
fn fields_pane(
    ui: &mut Ui,
    view: &DocumentsView,
    features: &[Feature],
    values: &ValueTexts,
    height: f32,
    seek: &mut String,
) -> Vec<Ask> {
    ui.spacing_mut().item_spacing.y = 10.0;
    let narrow = ui.available_width() < NARROW_FOOTER;
    let ((), response, mut asks) = bands::bands(
        ui,
        height,
        0.0,
        Foot::Measured(egui::Id::unique("documents-fields-foot")),
        |_| {},
        |ui, height| fields_table(ui, view, values, height),
        |ui| {
            ui.spacing_mut().item_spacing.y = 10.0;
            fields_footer(ui, view, seek, narrow)
        },
    );
    if let Some(row) = response.select {
        asks.push(Ask::Select(row));
    }
    if let Some(row) = response.activate {
        asks.push(activate_ask(view, features, row, response.double));
    }
    if let Some(asked) = response.sort
        && let Some(sort) = SORTS.get(asked.column).copied().flatten()
    {
        asks.push(Ask::Arrange {
            sort,
            descending: asked.descending,
            hide_empty: view.hide_empty,
            numbers: view.numbers,
        });
    }
    asks
}

/// The document's fields, `height` high.
fn fields_table(
    ui: &mut Ui,
    view: &DocumentsView,
    values: &ValueTexts,
    height: f32,
) -> TableResponse {
    // The session sorts the fields, as the TUI's s does.
    let mut rows = Windowed::new(view.session, 0, &view.rows, view.rows.len())
        .selection(view.selected_row.and_then(|r| usize::try_from(r).ok()))
        .sorted(
            Some(Sort {
                column: sort_column(view.sort),
                descending: view.descending,
            }),
            None,
        );
    let mut answer = TableResponse::default();
    let tr = &crate::words::tr(ui.ctx());
    let titles = [
        tr.t("common-column-field"),
        tr.t("common-column-flags"),
        tr.t("common-column-norm"),
        tr.t("common-column-value"),
    ];
    let columns = [
        Column::left("#", Width::Fixed(40.0)),
        Column::left(&titles[0], Width::Fixed(124.0)),
        Column::left(&titles[1], Width::Fixed(78.0)),
        Column::right(&titles[2], Width::Fixed(44.0)),
        Column::spacer(Width::Fixed(12.0)),
        Column::left(&titles[3], Width::Fill(1.0)),
    ];
    Table::new("documents-fields", &columns)
        .height(Height::Fixed(height))
        .horizontal_arrows()
        .show_copyable(
            ui,
            &mut rows,
            &mut answer,
            |ui, row: &DocumentsRow, column, _| {
                let dim = row.empty;
                match column {
                    0 => {
                        let n = row
                            .indexed
                            .as_ref()
                            .map_or_else(|| NONE.into(), |f| f.number.to_string());
                        theme::label(ui, n, 12.0, c().faint_fg, false);
                    }
                    1 => {
                        let color = if row.matched {
                            c().amber
                        } else if dim {
                            c().faint_fg
                        } else {
                            c().fg
                        };
                        theme::truncated(ui, &row.field.name, 13.0, color, false);
                    }
                    2 => {
                        ui.label(
                            egui::RichText::new(&row.flags)
                                .monospace()
                                .size(12.0)
                                .color(if dim { c().faint_fg } else { c().muted_fg }),
                        );
                    }
                    3 => {
                        let norm = row
                            .field
                            .norm
                            .map_or_else(|| NONE.into(), |n| n.to_string());
                        theme::label(ui, norm, 12.0, c().muted_fg, false);
                    }
                    4 => {}
                    _ => {
                        let summary = summary(tr, &row.field, |n| values.number(n, view.numbers));
                        theme::truncated(ui, summary, 12.0, c().muted_fg, false);
                    }
                }
            },
            |row: &DocumentsRow| {
                vec![
                    row.indexed
                        .as_ref()
                        .map_or_else(String::new, |f| f.number.to_string()),
                    row.field.name.clone(),
                    row.flags.clone(),
                    row.field.norm.map_or_else(String::new, |n| n.to_string()),
                    String::new(),
                    summary(tr, &row.field, |n| values.number(n, view.numbers)),
                ]
            },
        );
    answer
}

/// Below the fields: the field seek, hide empty and the number format, a row or two, and the
/// caption.
fn fields_footer(ui: &mut Ui, view: &DocumentsView, seek: &mut String, narrow: bool) -> Vec<Ask> {
    let tr = &crate::words::tr(ui.ctx());
    let mut asks = Vec::new();
    let controls = |ui: &mut Ui, asks: &mut Vec<Ask>| {
        ui.with_layout(Layout::right_to_left(Align::Center), |ui| {
            ui.spacing_mut().item_spacing.x = 8.0;
            let shown = format::number_title(tr, view.numbers);
            let titles: Vec<String> = NUMBERS
                .iter()
                .map(|n| format::number_title(tr, *n))
                .collect();
            let titles: Vec<&str> = titles.iter().map(String::as_str).collect();
            if let Some(chosen) = select(ui, "documents-numbers", 136.0, &shown, &titles) {
                asks.push(Ask::Arrange {
                    sort: view.sort,
                    descending: view.descending,
                    hide_empty: view.hide_empty,
                    numbers: NUMBERS[chosen],
                });
            }
            theme::label(
                ui,
                tr.t("gui-documents-doc-values-as"),
                12.0,
                c().muted_fg,
                false,
            );
            ui.add_space(8.0);
            if theme::switch(ui, view.hide_empty)
                .on_hover_text(
                    tr.t_args("gui-documents-hide-empty-tip", &[Arg::key("key", "Ctrl+E")]),
                )
                .clicked()
            {
                asks.push(Ask::Arrange {
                    sort: view.sort,
                    descending: view.descending,
                    hide_empty: !view.hide_empty,
                    numbers: view.numbers,
                });
            }
            theme::label(
                ui,
                tr.t("gui-documents-hide-empty"),
                12.0,
                c().muted_fg,
                false,
            );
        });
    };
    theme::row(ui, field::HEIGHT, |ui| {
        ui.spacing_mut().item_spacing.x = 8.0;
        let line = TextField::new("documents-seek", seek)
            .lead(icons::SEARCH)
            .hint(&tr.t("gui-documents-seek"))
            .error(view.seek.as_ref().is_some_and(|s| s.row.is_none()))
            .width(180.0)
            .show(ui)
            .on_hover_text(tr.t_args("gui-documents-seek-tip", &[Arg::key("key", "Ctrl+F")]));
        keys::cap(&line, "F");
        if ui.input_mut(|i| i.consume_key(Modifiers::CTRL, Key::F)) {
            line.request_focus();
        }
        if line.lost_focus() && ui.input(|i| i.key_pressed(Key::Enter)) {
            ui.memory_mut(|m| m.request_focus(table_id()));
        }
        if !narrow {
            controls(ui, &mut asks);
        }
    });
    if narrow {
        theme::row(ui, 32.0, |ui| controls(ui, &mut asks));
    }
    let empty = view.rows.iter().filter(|r| r.empty).count();
    theme::truncated(
        ui,
        fields_caption(tr, view.fields, empty, view.hide_empty),
        12.0,
        c().faint_fg,
        false,
    );
    asks
}

fn fields_caption(tr: &crate::i18n::Tr, fields: i32, empty_shown: usize, hidden: bool) -> String {
    let fields = format::counted(tr, "common-count-fields", fields);
    if hidden {
        tr.t_args("gui-documents-empty-hidden", &[Arg::text("fields", fields)])
    } else if empty_shown > 0 {
        tr.t_args(
            "gui-documents-empty-count",
            &[
                Arg::text("fields", fields),
                Arg::number("count", empty_shown as i64),
            ],
        )
    } else {
        fields
    }
}

/// The value column: the first stored value, else the doc values, else the vector.
fn summary(tr: &crate::i18n::Tr, field: &DocumentField, number: impl Fn(i64) -> String) -> String {
    if let Some(first) = field.stored.first() {
        let text = viewer::escape_control(&first_chars(
            &texts(&first.value, first.binary),
            SUMMARY_CHARS,
        ));
        return match field.stored.len() {
            1 => text,
            n => tr.t_args(
                "gui-documents-more",
                &[
                    Arg::text("text", text),
                    Arg::number("count", (n - 1) as i64),
                ],
            ),
        };
    }
    if let Some(dv) = &field.doc_values {
        let all: Vec<String> = dv
            .numbers
            .iter()
            .map(|n| number(*n))
            .chain(dv.values.iter().map(|v| texts(&v.value, v.binary)))
            .collect();
        return tr.t_args(
            "gui-documents-dv",
            &[Arg::text(
                "values",
                viewer::escape_control(&first_chars(&all.join(", "), SUMMARY_CHARS)),
            )],
        );
    }
    field
        .vector
        .as_ref()
        .map_or_else(String::new, vector_summary)
}

/// A vector's first components and its dimension: `[0.734, -0.211, …] 8d`.
fn vector_summary(vector: &KnnVector) -> String {
    let parts = vector_texts(vector);
    let mut out = String::from("[");
    for (i, part) in parts.iter().enumerate() {
        let next = if i == 0 {
            part.clone()
        } else {
            format!(", {part}")
        };
        if out.len() + next.len() > 48 {
            out.push_str(", …");
            break;
        }
        out.push_str(&next);
    }
    format!("{out}] {}d", parts.len())
}

fn vector_texts(vector: &KnnVector) -> Vec<String> {
    match vector.encoding {
        VectorEncoding::Float32 => vector.floats.iter().map(ToString::to_string).collect(),
        VectorEncoding::Byte => vector.bytes.iter().map(ToString::to_string).collect(),
    }
}

/// A vector's euclidean length; a field compared by dot product holds vectors of length 1.
fn vector_length(vector: &KnnVector) -> f64 {
    let floats = vector
        .floats
        .iter()
        .map(|f| f64::from(f.to_string().parse::<f32>().unwrap_or(f32::NAN)));
    let bytes = vector.bytes.iter().map(|b| f64::from(*b));
    floats.chain(bytes).map(|x| x * x).sum::<f64>().sqrt()
}

/// The first `n` characters of `s`, and … if there were more.
pub fn first_chars(s: &str, n: usize) -> String {
    match s.char_indices().nth(n) {
        Some((at, _)) => format!("{}…", &s[..at]),
        None => s.to_owned(),
    }
}

// --- The selected field (DO-1 to DO-5) --------------------------------------------------------------

/// The letters of the flags, and the key of what each stands for.
const FLAG_WORDS: [(char, &str); 8] = [
    ('I', "common-flag-indexed"),
    ('N', "common-flag-norm"),
    ('P', "common-flag-payloads"),
    ('S', "common-flag-stored"),
    ('V', "common-flag-term-vector"),
    ('D', "common-flag-doc-values"),
    ('T', "common-flag-points"),
    ('K', "common-flag-knn-vector"),
];

/// The flags in words: `IN-S----` is `indexed, norm, stored`.
fn flag_words(tr: &crate::i18n::Tr, flags: &str) -> String {
    let words: Vec<String> = flags
        .chars()
        .zip(FLAG_WORDS)
        .filter(|(c, (letter, _))| c == letter)
        .map(|(_, (_, key))| tr.t(key))
        .collect();
    if words.is_empty() {
        tr.t("common-flag-none")
    } else {
        words.join(", ")
    }
}

/// The norm, and the field lengths it stands for, as the view says (leia's ADR 0154).
fn norm_text(tr: &crate::i18n::Tr, norm: i64, length: Option<&DocumentsNormLength>) -> String {
    let Some(length) = length else {
        return norm.to_string();
    };
    let mut args = vec![
        Arg::text("norm", norm.to_string()),
        Arg::number("low", length.low),
    ];
    let mut text = if length.low == length.high {
        tr.t_args("gui-documents-norm-length", &args)
    } else {
        args.push(Arg::number("high", length.high));
        tr.t_args("gui-documents-norm-lengths", &args)
    };
    if length.at_boost {
        text.push(' ');
        text.push_str(&tr.t("gui-documents-at-boost"));
    }
    text
}

/// `3`, `3 [9–12]`, `[9–12]`, or with a payload `3 [9–12] ⟨0a0b⟩`.
fn position_text(p: &TermPosition) -> String {
    let mut parts = Vec::new();
    if let Some(at) = p.position {
        parts.push(at.to_string());
    }
    if let (Some(start), Some(end)) = (p.start_offset, p.end_offset) {
        parts.push(format!("[{start}–{end}]"));
    }
    if let Some(payload) = &p.payload {
        parts.push(format!("⟨{payload}⟩"));
    }
    parts.join(" ")
}

/// How the field is indexed, and what else it has.
fn schema_props(tr: &crate::i18n::Tr, field: &IndexField) -> Vec<(String, String)> {
    let mut indexed = vec![if field.index_options == IndexOptions::None {
        tr.t("common-field-not-indexed")
    } else {
        format::postings(tr, field.index_options).to_owned()
    }];
    if field.has_payloads {
        indexed.push(tr.t("common-field-payloads"));
    }
    let mut other: Vec<String> = Vec::new();
    if field.has_norms {
        other.push(tr.t("common-field-norms"));
    }
    if field.has_term_vectors {
        other.push(tr.t("common-field-term-vectors"));
    }
    if field.doc_values_type != crate::protocol::DocValuesType::None {
        other.push(tr.t_args(
            "common-field-doc-values",
            &[Arg::text(
                "type",
                format::doc_values(tr, field.doc_values_type),
            )],
        ));
    }
    if field.point_dimension_count > 0 {
        other.push(tr.t_args(
            "common-field-points",
            &[Arg::text(
                "points",
                format!("{}×{}B", field.point_dimension_count, field.point_num_bytes),
            )],
        ));
    }
    if let Some(vector) = format::vector(field) {
        other.push(tr.t_args("common-field-vectors", &[Arg::text("vector", vector)]));
    }
    let mut props = vec![(tr.t("common-column-indexed"), indexed.join(", "))];
    if !other.is_empty() {
        props.push((tr.t("common-documents-field-has"), other.join(", ")));
    }
    props
}

/// Whether the selected field has values for the viewer.
fn selected_has_values(view: &DocumentsView) -> bool {
    selected_row(view).is_some_and(has_values)
}

/// Whether a row's field has values for the viewer.
fn has_values(row: &DocumentsRow) -> bool {
    !row.field.stored.is_empty() || row.field.doc_values.is_some() || row.field.vector.is_some()
}

/// What a row activated asks: a double click views its values, if it has some that can be read;
/// Enter, and a double click on a row without them, loads its term vector, as the TUI's Enter does.
fn activate_ask(view: &DocumentsView, features: &[Feature], row: usize, double: bool) -> Ask {
    let viewable = view.rows.get(row).is_some_and(has_values);
    if double && viewable && features.contains(&Feature::StoredValues) {
        Ask::ViewRow(row)
    } else {
        Ask::OpenRow
    }
}

/// Whether the selected field can be rebuilt: the feature, and postings or points to rebuild from.
fn rebuild_offered(view: &DocumentsView, features: &[Feature]) -> bool {
    features.contains(&Feature::Reconstruct)
        && selected_row(view)
            .and_then(|r| r.indexed.as_ref())
            .is_some_and(|f| f.index_options != IndexOptions::None || f.point_dimension_count > 0)
}

fn prop(ui: &mut Ui, label: &str, value: &str) {
    theme::row(ui, 16.0, |ui| {
        ui.spacing_mut().item_spacing.x = 8.0;
        label_cell(ui, label);
        theme::truncated(ui, value, 12.0, c().fg, false);
    });
}

/// A property's label, in a column of its own.
fn label_cell(ui: &mut Ui, label: &str) {
    ui.allocate_ui_with_layout(
        vec2(92.0, 16.0),
        Layout::left_to_right(Align::Center),
        |ui| {
            ui.set_width(92.0);
            theme::label(ui, label, 12.0, c().muted_fg, false);
        },
    );
}

fn section(ui: &mut Ui, title: &str, detail: &str) {
    theme::row(ui, 20.0, |ui| {
        ui.spacing_mut().item_spacing.x = 8.0;
        theme::label(ui, title, 13.0, c().fg, true);
        theme::truncated(ui, detail, 12.0, c().muted_fg, false);
    });
}

/// The selected field in full; answers what its buttons ask.
fn details(
    ui: &mut Ui,
    view: &DocumentsView,
    features: &[Feature],
    values: &ValueTexts,
    height: f32,
) -> Option<DetailsAsk> {
    let tr = &crate::words::tr(ui.ctx());
    let Some(row) = selected_row(view) else {
        ui.add_space(24.0);
        states::empty_state(
            ui,
            icons::FILE_TEXT,
            &tr.t("gui-overview-no-field-title"),
            &tr.t("gui-documents-no-field-body"),
            &[],
        );
        return None;
    };
    let mut ask = None;
    let output = ScrollArea::vertical()
        .id_salt(("documents-details", view.shown))
        .max_height(height)
        .auto_shrink([false, true])
        .show(ui, |ui| {
            ui.spacing_mut().item_spacing.y = 12.0;
            if let Some(a) = field_head(ui, view, row) {
                ask = Some(a);
            }
            let hit = view
                .hit
                .as_ref()
                .filter(|h| view.hit_shown && h.field == row.field.name);
            if let Some(hit) = hit {
                theme::rule(ui);
                hit_section(ui, view, hit);
            }
            matches_section(ui, view, &row.field.name);
            theme::rule(ui);
            let found = view
                .matches
                .as_ref()
                .and_then(|m| m.selected.as_ref())
                .filter(|m| m.field == row.field.name);
            if let Some(a) = stored_section(ui, tr, &row.field, features, found) {
                ask = Some(a);
            }
            if let Some(dv) = &row.field.doc_values {
                theme::rule(ui);
                let mut detail = format::doc_values(tr, dv.type_).to_owned();
                if !dv.numbers.is_empty() {
                    detail.push_str(", ");
                    detail.push_str(&tr.t_args(
                        "common-as",
                        &[Arg::text("format", format::number(tr, view.numbers))],
                    ));
                }
                section(ui, &tr.t("common-column-doc-values"), &detail);
                for n in &dv.numbers {
                    mono(ui, &values.number(*n, view.numbers));
                }
                for v in &dv.values {
                    mono(ui, &texts(&v.value, v.binary));
                }
            }
            if let Some(vector) = &row.field.vector {
                theme::rule(ui);
                section(
                    ui,
                    &tr.t("common-column-vector"),
                    &tr.t_args(
                        "gui-documents-vector-length",
                        &[
                            Arg::text("dimensions", vector_texts(vector).len().to_string()),
                            Arg::text("length", format!("{:.6}", vector_length(vector))),
                        ],
                    ),
                );
                for line in vector_texts(vector).chunks(4) {
                    mono(ui, &line.join("  "));
                }
            }
            if row.field.has_term_vector {
                theme::rule(ui);
                if let Some(a) = term_vector_section(ui, view, &row.field.name, features) {
                    ask = Some(a);
                }
            }
            if rebuild_offered(view, features) {
                theme::rule(ui);
                if let Some(a) = rebuild_section(ui, view, row, values) {
                    ask = Some(a);
                }
            }
        });
    let scrolls = output.content_size.y > output.inner_rect.height() + 0.5;
    leia_widgets::table::keep_the_wheel(ui, output.inner_rect, scrolls, false);
    ask
}

fn mono(ui: &mut Ui, text: &str) {
    let response = ui.add(
        egui::Label::new(
            egui::RichText::new(text)
                .monospace()
                .size(12.0)
                .color(c().fg),
        )
        .wrap(),
    );
    theme::copy_menu(ui, &response, text.to_owned());
}

/// The field's name, its flags in words and how it is indexed; its jump to the terms.
fn field_head(ui: &mut Ui, view: &DocumentsView, row: &DocumentsRow) -> Option<DetailsAsk> {
    let tr = &crate::words::tr(ui.ctx());
    let mut ask = None;
    ui.vertical(|ui| {
        ui.spacing_mut().item_spacing.y = 4.0;
        theme::row(ui, 28.0, |ui| {
            ui.with_layout(Layout::right_to_left(Align::Center), |ui| {
                if let Some(jump) = go_to_menu(ui, view) {
                    ask = Some(DetailsAsk::Jump(Box::new(jump)));
                }
                let jump = view
                    .jumps
                    .iter()
                    .find(|j| j.kind == DocumentsJumpKind::Terms);
                if let Some(jump) = jump {
                    let title = tr.t(match jump.row {
                        Some(TermsRowKind::Points) => "common-column-points",
                        Some(TermsRowKind::Graph) => "gui-documents-graph-node",
                        _ => "common-column-terms",
                    });
                    let enabled = jump.does.is_some();
                    let button = ui
                        .add_enabled_ui(enabled, |ui| {
                            theme::small_button(ui, &title, Variant::Outline)
                        })
                        .inner;
                    let why = jump
                        .unsupported
                        .as_ref()
                        .or(jump.note.as_ref())
                        .map(|m| words::text(tr, m))
                        .unwrap_or_default();
                    let button = match words::opt(tr, &jump.does) {
                        Some(does) => button.on_hover_text(capitalized(&does)),
                        None => button.on_disabled_hover_text(why),
                    };
                    if button.clicked() {
                        ask = Some(DetailsAsk::Jump(Box::new(jump.clone())));
                    }
                }
                ui.with_layout(Layout::left_to_right(Align::Center), |ui| {
                    theme::truncated(ui, &row.field.name, 16.0, c().fg, true);
                });
            });
        });
        theme::paragraph(ui, flag_words(tr, &row.flags), 12.0, c().muted_fg);
        ui.add_space(6.0);
        theme::row(ui, 16.0, |ui| {
            ui.spacing_mut().item_spacing.x = 8.0;
            label_cell(ui, &tr.t("common-column-flags"));
            ui.label(
                egui::RichText::new(&row.flags)
                    .monospace()
                    .size(12.0)
                    .color(c().fg),
            );
        });
        if let Some(indexed) = &row.indexed {
            for (label, value) in schema_props(tr, indexed) {
                prop(ui, &label, &value);
            }
        }
        let norm = row.field.norm.map_or_else(
            || NONE.to_owned(),
            |n| norm_text(tr, n, row.norm_length.as_ref()),
        );
        prop(ui, &tr.t("common-column-norm"), &norm);
    });
    ask
}

fn capitalized(s: &str) -> String {
    let mut chars = s.chars();
    chars.next().map_or_else(String::new, |first| {
        first.to_uppercase().collect::<String>() + chars.as_str()
    })
}

/// The jumps that search, analyze or show the commit: the field's doc values, the documents like
/// this one, the nearest to its vector, the document explained for the search, the field's value
/// analyzed, the document's segment in the opened commit; each says what it does, or why it can't. Answers the one chosen.
fn go_to_menu(ui: &mut Ui, view: &DocumentsView) -> Option<DocumentsJump> {
    let tr = &crate::words::tr(ui.ctx());
    let jumps: Vec<&DocumentsJump> = view
        .jumps
        .iter()
        .filter(|j| {
            matches!(
                j.kind,
                DocumentsJumpKind::Search
                    | DocumentsJumpKind::Similar
                    | DocumentsJumpKind::Nearest
                    | DocumentsJumpKind::Analysis
                    | DocumentsJumpKind::Commit
                    | DocumentsJumpKind::Explain
            )
        })
        .collect();
    if jumps.is_empty() {
        return None;
    }
    let button = theme::small_button(ui, &tr.t("common-go-to"), Variant::Ghost);
    keys::cap(&button, "J");
    if ui.input_mut(|i| i.consume_key(Modifiers::CTRL, Key::J)) && !keys::typing(ui.ctx()) {
        egui::Popup::open_id(ui.ctx(), egui::Popup::default_response_id(&button));
    }
    let mut chosen = None;
    egui::Popup::menu(&button).show(|ui| {
        ui.set_min_width(300.0);
        for jump in jumps {
            let title = match jump.kind {
                DocumentsJumpKind::Search => tr.t("gui-documents-search-values"),
                DocumentsJumpKind::Similar => tr.t("gui-documents-like"),
                DocumentsJumpKind::Explain => tr.t("gui-documents-explain"),
                DocumentsJumpKind::Analysis => tr.t("gui-documents-analyze"),
                DocumentsJumpKind::Commit => tr.t_args(
                    "gui-documents-commit-of",
                    &[Arg::text("segment", jump.segment.as_deref().unwrap_or(""))],
                ),
                _ => tr.t("gui-documents-nearest"),
            };
            let why = jump
                .unsupported
                .as_ref()
                .or(jump.note.as_ref())
                .map(|m| words::text(tr, m))
                .unwrap_or_default();
            let item = ui
                .add_enabled_ui(jump.does.is_some(), |ui| menu_item(ui, &title))
                .inner;
            let item = match &jump.does {
                Some(does) => item.on_hover_text(capitalized(&words::text(tr, does))),
                None => item.on_disabled_hover_text(why),
            };
            if item.clicked() {
                chosen = Some(jump.clone());
            }
        }
    });
    chosen
}

/// The search hit's matches in the selected field: how many, in how many values, and where their
/// offsets came from; or why they couldn't be found.
fn matches_section(ui: &mut Ui, view: &DocumentsView, field: &str) {
    let tr = &crate::words::tr(ui.ctx());
    let Some(matches) = &view.matches else {
        return;
    };
    if let Some(error) = &matches.error {
        theme::rule(ui);
        section(ui, &tr.t("common-column-matches"), "");
        let error = words::text(tr, error);
        theme::paragraph(
            ui,
            tr.t_args("gui-documents-cannot-find", &[Arg::text("error", error)]),
            12.0,
            c().red,
        );
        return;
    }
    let Some(found) = matches.selected.as_ref().filter(|m| m.field == field) else {
        return;
    };
    let count: i64 = found.values.iter().map(|v| i64::from(v.match_count)).sum();
    let values = found.values.len();
    let mut detail = tr.t_args(
        "gui-documents-matches-detail",
        &[
            Arg::number("count", count),
            Arg::text("values", format::counted(tr, "gui-count-values-in", values)),
            Arg::text("source", search::offset_source(tr, found.offset_source)),
        ],
    );
    if found.truncated {
        detail.push_str(" · ");
        detail.push_str(&tr.t("gui-documents-first-only"));
    }
    theme::rule(ui);
    section(ui, &tr.t("common-column-matches"), &detail);
}

/// The posting's term in the field: how often, its place among the term's documents, and where.
fn hit_section(ui: &mut Ui, view: &DocumentsView, hit: &TermsHit) {
    let tr = &crate::words::tr(ui.ctx());
    let mut detail = String::new();
    if let Some(freq) = hit.freq {
        detail.push_str(&format!("×{freq} · "));
    }
    detail.push_str(&tr.t_args(
        "gui-terms-of",
        &[
            Arg::number("shown", i64::from(hit.index + 1)),
            Arg::number("count", i64::from(hit.doc_freq)),
        ],
    ));
    section(
        ui,
        &tr.t_args(
            "gui-documents-term",
            &[Arg::text("term", texts(&hit.term.value, hit.term.binary))],
        ),
        &detail,
    );
    match &view.positions {
        Some(p) if p.error.is_some() => theme::paragraph(
            ui,
            tr.t_args(
                "gui-documents-positions-failed",
                &[Arg::text(
                    "error",
                    words::opt(tr, &p.error).unwrap_or_default(),
                )],
            ),
            12.0,
            c().red,
        ),
        Some(p) if p.positions.is_empty() => {
            theme::paragraph(ui, tr.t("gui-documents-no-positions"), 12.0, c().muted_fg);
        }
        Some(p) => {
            let text: Vec<String> = p.positions.iter().map(position_text).collect();
            theme::paragraph(ui, text.join(", "), 12.0, c().fg);
        }
        None => theme::spinner(ui, 13.0),
    }
}

/// The stored values: their beginnings, each with View; answers the viewer asked for.
fn stored_section(
    ui: &mut Ui,
    tr: &crate::i18n::Tr,
    field: &DocumentField,
    features: &[Feature],
    found: Option<&FieldMatches>,
) -> Option<DetailsAsk> {
    if field.stored.is_empty() {
        section(ui, &tr.t("common-column-stored"), NONE);
        return None;
    }
    let mut ask = None;
    let kinds: Vec<&str> = field
        .stored
        .iter()
        .map(|v| viewer::stored_type(v.type_))
        .collect();
    let count = format::counted(tr, "common-count-values", field.stored.len());
    let detail = match field.stored.len() {
        1 => format!("{count} · {}", kinds[0]),
        _ => count,
    };
    section(ui, &tr.t("common-column-stored"), &detail);
    let can_view = features.contains(&Feature::StoredValues);
    for (i, value) in field.stored.iter().enumerate() {
        theme::card(ui, |ui| {
            ui.spacing_mut().item_spacing.y = 8.0;
            let text = texts(&value.value, value.binary);
            let shown = first_chars(&text, DETAIL_CHARS);
            let lines: Vec<&str> = shown.lines().take(5).collect();
            let joined = lines.join("\n");
            // A search hit's matches, marked where the beginning shows them as they are.
            let spans = found
                .and_then(|f| {
                    f.values
                        .iter()
                        .find(|v| usize::try_from(v.value_index).ok() == Some(i))
                })
                .filter(|_| !value.binary && text.starts_with(joined.trim_end_matches('…')));
            let response = match spans {
                Some(v) => {
                    let ranges = marks::ranges(&v.spans, 0, joined.len());
                    let mut job = marks::job(&joined, &ranges, 12.0, c().fg, true);
                    job.wrap.max_width = ui.available_width();
                    ui.add(egui::Label::new(job).wrap())
                }
                None => ui.add(egui::Label::new(theme::text(joined, 12.0, c().fg, false)).wrap()),
            };
            theme::copy_menu(ui, &response, text.clone());
            theme::row(ui, 28.0, |ui| {
                let note = match value.full_length {
                    Some(full) => tr.t_args("gui-documents-cut", &[Arg::size("size", full)]),
                    None if field.stored.len() > 1 => viewer::stored_type(value.type_).into(),
                    None => String::new(),
                };
                theme::label(ui, note, 12.0, c().faint_fg, false);
                ui.with_layout(Layout::right_to_left(Align::Center), |ui| {
                    let view = ui
                        .add_enabled_ui(can_view, |ui| {
                            theme::small_button(ui, &tr.t("common-view"), Variant::Outline)
                        })
                        .inner
                        .on_hover_text(
                            tr.t_args("gui-documents-view-tip", &[Arg::key("key", "Ctrl+V")]),
                        )
                        .on_disabled_hover_text(tr.t("gui-documents-no-view"));
                    if i == 0 {
                        keys::cap(&view, "V");
                    }
                    if view.clicked() {
                        ask = Some(DetailsAsk::Ask(Ask::View(i)));
                    }
                });
            });
        });
    }
    ask
}

/// The term vector: Load, or its terms with their frequencies and positions.
fn term_vector_section(
    ui: &mut Ui,
    view: &DocumentsView,
    field: &str,
    features: &[Feature],
) -> Option<DetailsAsk> {
    let tr = &crate::words::tr(ui.ctx());
    let vector = view.term_vector.as_ref().filter(|t| t.field == field);
    match vector {
        None => {
            let supported = features.contains(&Feature::TermVectors);
            let clicked = theme::row(ui, 28.0, |ui| {
                theme::label(ui, tr.t("common-term-vector"), 13.0, c().fg, true);
                ui.with_layout(Layout::right_to_left(Align::Center), |ui| {
                    ui.add_enabled_ui(supported, |ui| {
                        theme::small_button(ui, &tr.t("gui-documents-load"), Variant::Outline)
                    })
                    .inner
                    .on_hover_text(tr.t_args("gui-documents-load-tip", &[Arg::key("key", "Enter")]))
                    .on_disabled_hover_text(tr.t("gui-documents-no-term-vectors"))
                    .clicked()
                })
                .inner
            });
            clicked.then_some(DetailsAsk::Ask(Ask::OpenRow))
        }
        Some(tv) if tv.error.is_some() => {
            section(ui, &tr.t("common-term-vector"), "");
            alert(
                ui,
                Kind::Error,
                &tr.t("gui-documents-term-vector-failed"),
                &words::opt(tr, &tv.error).unwrap_or_default(),
                &[],
            );
            None
        }
        Some(tv) => {
            let detail = format::counted(tr, "common-count-terms", tv.terms.len());
            section(ui, &tr.t("common-term-vector"), &detail);
            term_table(ui, "documents-term-vector", &tv.terms, true);
            None
        }
    }
}

/// Terms with their frequencies and where they occur; a static table, its rows whole.
fn term_table(ui: &mut Ui, salt: &str, terms: &[TermVectorTerm], freqs: bool) {
    // By term, the order the index has them in, unless a title sorts them.
    let mut rows = WholeRows::new(terms, |term: &TermVectorTerm, column| match column {
        0 => SortKey::text(texts(&term.term, term.binary)),
        1 => SortKey::int(term.freq),
        _ => SortKey::opt_int(term.positions.first().and_then(|p| p.position)),
    });
    let tr = &crate::words::tr(ui.ctx());
    let titles = [
        tr.t("common-column-term"),
        tr.t("common-column-freq"),
        tr.t("gui-feature-positions"),
    ];
    let columns = [
        Column::left(&titles[0], Width::Fixed(110.0)),
        Column::right(&titles[1], Width::Fixed(44.0)),
        Column::spacer(Width::Fixed(12.0)),
        Column::left(&titles[2], Width::Fill(1.0)),
    ];
    Table::new(salt, &columns)
        .row_height(26.0)
        .height(Height::Fixed(
            (36.0 + 1.0 + 26.0 * terms.len() as f32).min(280.0),
        ))
        .static_rows()
        .show_copyable(
            ui,
            &mut rows,
            &mut (),
            |ui, term: &TermVectorTerm, column, _| match column {
                0 => {
                    theme::truncated(ui, texts(&term.term, term.binary), 12.0, c().fg, false);
                }
                1 => {
                    if freqs {
                        theme::label(ui, format!("×{}", term.freq), 12.0, c().muted_fg, false);
                    }
                }
                2 => {}
                _ => {
                    let where_: Vec<String> = term.positions.iter().map(position_text).collect();
                    theme::truncated(ui, where_.join(", "), 12.0, c().muted_fg, false);
                }
            },
            |term: &TermVectorTerm| {
                vec![
                    texts(&term.term, term.binary),
                    term.freq.to_string(),
                    String::new(),
                    term.positions
                        .iter()
                        .map(position_text)
                        .collect::<Vec<_>>()
                        .join(", "),
                ]
            },
        );
}

/// The rebuild: offered, running as a job, its terms and points once done, or why it failed.
fn rebuild_section(
    ui: &mut Ui,
    view: &DocumentsView,
    row: &DocumentsRow,
    values: &ValueTexts,
) -> Option<DetailsAsk> {
    let tr = &crate::words::tr(ui.ctx());
    let field = row.indexed.as_ref()?;
    let terms = field.index_options != IndexOptions::None;
    let points = field.point_dimension_count > 0;
    let what = match (terms, points) {
        (true, true) => "gui-documents-rebuild-terms-points",
        (false, true) => "gui-documents-rebuild-points",
        _ => "gui-documents-rebuild-terms",
    };
    let rebuild: Option<&DocumentsRebuild> =
        view.rebuild.as_ref().filter(|r| r.field == row.field.name);
    let Some(rebuild) = rebuild else {
        let clicked = theme::row(ui, 28.0, |ui| {
            theme::label(ui, tr.t("common-rebuilt"), 13.0, c().fg, true);
            ui.with_layout(Layout::right_to_left(Align::Center), |ui| {
                let button = theme::small_button(ui, &tr.t("common-rebuild"), Variant::Outline)
                    .on_hover_text(tr.t_args(what, &[Arg::key("key", "Ctrl+I")]));
                keys::cap(&button, "I");
                button.clicked()
            })
            .inner
        });
        return clicked.then_some(DetailsAsk::Ask(Ask::Rebuild));
    };
    match rebuild.state {
        DocumentsRebuildState::Starting | DocumentsRebuildState::Running => {
            let fraction = rebuild
                .total
                .filter(|t| *t > 0)
                .map(|t| rebuild.scanned as f32 / t as f32);
            let job = Job {
                label: tr.t_args(
                    "gui-documents-rebuilding",
                    &[Arg::text("field", &rebuild.field)],
                ),
                fraction,
                detail: words::text(tr, &rebuild.summary),
                place: None,
                failed: false,
                link: None,
                done: false,
            };
            (job_row(ui, &job, &[(&tr.t("gui-action-cancel"), Variant::Ghost)]) == Some(0))
                .then_some(DetailsAsk::Ask(Ask::Cancel))
        }
        DocumentsRebuildState::Failed => {
            section(ui, &tr.t("common-rebuilt"), "");
            let again = alert(
                ui,
                Kind::Error,
                &tr.t("gui-documents-rebuild-failed"),
                &words::opt(tr, &rebuild.error)
                    .unwrap_or_else(|| words::text(tr, &rebuild.summary)),
                &[(&tr.t("gui-documents-again"), Variant::Outline)],
            );
            again.map(|_| DetailsAsk::Ask(Ask::Rebuild))
        }
        DocumentsRebuildState::Done => {
            let again = theme::row(ui, 28.0, |ui| {
                ui.spacing_mut().item_spacing.x = 8.0;
                theme::label(ui, tr.t("common-rebuilt"), 13.0, c().fg, true);
                theme::truncated(
                    ui,
                    words::text(tr, &rebuild.summary),
                    12.0,
                    c().muted_fg,
                    false,
                );
                ui.with_layout(Layout::right_to_left(Align::Center), |ui| {
                    theme::small_button(ui, &tr.t("gui-documents-again"), Variant::Ghost).clicked()
                })
                .inner
            });
            if let Some(tokens) = &rebuild.tokens {
                theme::card(ui, |ui| {
                    ui.spacing_mut().item_spacing.y = 6.0;
                    theme::label(
                        ui,
                        tr.t("gui-documents-position-order"),
                        12.0,
                        c().muted_fg,
                        false,
                    );
                    mono(ui, tokens);
                });
            }
            if let Some(result) = &rebuild.result {
                if terms && !result.terms.is_empty() {
                    term_table(ui, "documents-rebuilt", &result.terms, rebuild.freqs);
                }
                if points && !result.points.is_empty() {
                    if terms {
                        section(
                            ui,
                            &tr.t("common-column-points"),
                            &num(tr, result.points.len()),
                        );
                    }
                    for point in &result.points {
                        mono(ui, &values.text(&rebuild.field, point));
                    }
                }
            }
            again.then_some(DetailsAsk::Ask(Ask::Rebuild))
        }
    }
}

#[cfg(test)]
mod tests {
    use super::*;
    use crate::protocol::{
        BytesValue, DocValues, DocValuesType, DocumentsSegment, Float32, StoredType, StoredValue,
    };

    fn field(name: &str) -> DocumentField {
        DocumentField {
            doc_values: None,
            has_term_vector: false,
            name: name.into(),
            norm: None,
            stored: Vec::new(),
            vector: None,
        }
    }

    fn hit() -> TermsHit {
        TermsHit {
            doc_freq: 484,
            doc_id: 1,
            field: "body".into(),
            freq: Some(15),
            index: 0,
            term: BytesValue {
                binary: false,
                value: "the".into(),
            },
        }
    }

    #[test]
    fn the_flags_say_their_words() {
        let tr = &crate::words::english();
        assert_eq!(flag_words(tr, "IN-S----"), "indexed, norm, stored");
        assert_eq!(flag_words(tr, "---S-DT-"), "stored, doc values, points");
        assert_eq!(flag_words(tr, "--------"), "none");
    }

    #[test]
    fn a_norm_says_the_lengths_it_stands_for() {
        let tr = &crate::words::english();
        let exact = DocumentsNormLength {
            at_boost: false,
            high: 5,
            low: 5,
        };
        assert_eq!(norm_text(tr, 5, Some(&exact)), "5 → length 5");
        let range = DocumentsNormLength {
            at_boost: true,
            high: 7,
            low: 6,
        };
        assert_eq!(
            norm_text(tr, 118, Some(&range)),
            "118 → length 6–7 at boost 1"
        );
        assert_eq!(norm_text(tr, 1000, None), "1000");
    }

    #[test]
    fn a_position_has_its_offsets_and_payload() {
        let p = TermPosition {
            end_offset: Some(27),
            payload: Some("0a0b".into()),
            position: Some(3),
            start_offset: Some(24),
        };
        assert_eq!(position_text(&p), "3 [24–27] ⟨0a0b⟩");
        let only = TermPosition {
            end_offset: None,
            payload: None,
            position: Some(7),
            start_offset: None,
        };
        assert_eq!(position_text(&only), "7");
    }

    #[test]
    fn the_value_column_has_the_first_stored_value_else_the_doc_values_else_the_vector() {
        let mut tags = field("tags");
        tags.stored = vec![
            StoredValue {
                binary: false,
                full_chars: None,
                full_length: None,
                type_: StoredType::String,
                value: "limited".into(),
            },
            StoredValue {
                binary: false,
                full_chars: None,
                full_length: None,
                type_: StoredType::String,
                value: "eco".into(),
            },
        ];
        let tr = &crate::words::english();
        assert_eq!(summary(tr, &tags, |n| n.to_string()), "limited (+1 more)");
        let mut scores = field("scores");
        scores.doc_values = Some(DocValues {
            numbers: vec![-89, -80],
            type_: DocValuesType::SortedNumeric,
            values: vec![BytesValue {
                binary: true,
                value: "ff".into(),
            }],
        });
        assert_eq!(
            summary(tr, &scores, |n| format!("{n}!")),
            "dv: -89!, -80!, 0xff"
        );
        let mut embedding = field("embedding");
        embedding.vector = Some(KnnVector {
            bytes: Vec::new(),
            encoding: VectorEncoding::Float32,
            floats: vec![Float32::Float(2.5), Float32::Float(-0.25)],
        });
        assert_eq!(
            summary(tr, &embedding, |n| n.to_string()),
            "[2.5, -0.25] 2d"
        );
        let mut lines = field("lines");
        lines.stored = vec![StoredValue {
            binary: false,
            full_chars: None,
            full_length: None,
            type_: StoredType::String,
            value: "a\nb".into(),
        }];
        assert_eq!(summary(tr, &lines, |n| n.to_string()), "a\\nb");
    }

    #[test]
    fn the_terms_jump_leads_to_the_field_its_kind_and_a_graphs_node() {
        let jump = |row, doc_id| DocumentsJump {
            doc_id,
            does: Some(crate::words::verbatim("x")),
            field: Some("embedding".into()),
            hex: false,
            index: None,
            kind: DocumentsJumpKind::Terms,
            note: None,
            number: None,
            row,
            segment: None,
            term: None,
            text: None,
            unsupported: None,
            values: Vec::new(),
        };
        let Some(Out::Terms(show)) = jump_to_terms(&jump(Some(TermsRowKind::Graph), Some(1)))
        else {
            panic!("no jump");
        };
        assert_eq!(show.kind, TermsRowKind::Graph);
        assert_eq!(show.node, Some(1));
        let Some(Out::Terms(show)) = jump_to_terms(&jump(Some(TermsRowKind::Points), Some(1)))
        else {
            panic!("no jump");
        };
        assert_eq!(show.node, None);
        let mut refused = jump(None, None);
        refused.does = None;
        assert!(jump_to_terms(&refused).is_none());
    }

    fn explain_jump(does: bool) -> DocumentsJump {
        DocumentsJump {
            doc_id: Some(7),
            does: does.then(|| crate::words::verbatim("explain doc 7 for the search")),
            field: None,
            hex: false,
            index: None,
            kind: DocumentsJumpKind::Explain,
            note: None,
            number: None,
            row: None,
            segment: None,
            term: None,
            text: None,
            unsupported: None,
            values: Vec::new(),
        }
    }

    #[test]
    fn the_explain_jump_explains_the_document_on_the_search() {
        let tr = crate::words::english();
        let Some(Out::Search(search::Show::Explain { doc_id })) =
            jump_out(&tr, &explain_jump(true))
        else {
            panic!("no jump");
        };
        assert_eq!(doc_id, 7);
        assert!(jump_out(&tr, &explain_jump(false)).is_none());
    }

    #[test]
    fn without_a_search_the_explain_jump_says_to_search_first() {
        let tr = crate::words::english();
        let mut jumps = vec![explain_jump(true), explain_jump(false)];
        jumps[1].kind = DocumentsJumpKind::Similar;
        jumps[1].does = Some(crate::words::verbatim("documents like this one"));

        search_first(&mut jumps);

        assert!(jumps[0].does.is_none());
        let note = crate::words::opt(&tr, &jumps[0].note).unwrap();
        assert!(note.starts_with("Search first"), "{note}");
        assert!(jumps[1].does.is_some(), "the other jumps stay");
    }

    #[test]
    fn the_storing_filter_asks_for_the_field_without_the_deleted() {
        let params = storing_params(7, "note".into());
        assert_eq!(params.label, "stored:note");
        assert_eq!(params.filter.stored_field.as_deref(), Some("note"));
        assert!(!params.filter.include_deleted);
        assert_eq!(params.start_doc, 0);
    }

    #[test]
    fn a_hand_off_waits_for_the_session_and_another_index_drops_it() {
        let mut screen = DocumentsScreen::default();
        screen.show(Show::Hit(hit()));
        assert!(screen.pending.is_some());
        assert!(screen.busy());
        screen.index_changed();
        assert!(screen.pending.is_none());
    }

    #[test]
    fn the_number_formats_go_round() {
        let mut n = DocValuesNumber::Long;
        for _ in 0..NUMBERS.len() {
            n = next_number(n);
        }
        assert_eq!(n, DocValuesNumber::Long);
        assert_eq!(next_number(DocValuesNumber::Long), DocValuesNumber::Double);
    }

    #[test]
    fn go_to_shows_a_document_in_range_or_says_which_there_are() {
        let tr = &crate::words::english();
        assert_eq!(go_to_ask(tr, " 42 ", 500), Ok(Ask::Show(42)));
        assert_eq!(
            go_to_ask(tr, "500", 500),
            Err("Enter a number from 0 to 499.".into())
        );
        assert_eq!(
            go_to_ask(tr, "x", 1000),
            Err("Enter a number from 0 to 999.".into())
        );
    }

    #[test]
    fn the_fields_caption_counts_the_empty_ones() {
        let tr = &crate::words::english();
        assert_eq!(fields_caption(tr, 36, 5, false), "36 fields · 5 empty");
        assert_eq!(
            fields_caption(tr, 36, 0, true),
            "36 fields, the empty hidden"
        );
        assert_eq!(fields_caption(tr, 1, 0, false), "1 field");
    }
    /// A view of document `doc_id`, the `shown`th, with the stored `fields`, each `(name, values)`.
    fn view(doc_id: i32, shown: i64, fields: &[(&str, &[&str])]) -> DocumentsView {
        let rows: Vec<serde_json::Value> = fields
            .iter()
            .map(|(name, values)| {
                let stored: Vec<_> = values
                    .iter()
                    .map(|v| serde_json::json!({"binary": false, "type": "STRING", "value": v}))
                    .collect();
                serde_json::json!({
                    "empty": values.is_empty(),
                    "field": {"hasTermVector": false, "name": name, "stored": stored},
                    "flags": "---S----",
                    "matched": false,
                })
            })
            .collect();
        serde_json::from_value(serde_json::json!({
            "createdVersionMajor": 10, "deleted": false, "descending": false, "docId": doc_id,
            "fields": rows.len(), "hideEmpty": false, "hitShown": false, "jumps": [],
            "loaded": true, "loading": false, "maxDoc": 5, "numbers": "LONG", "rebuilding": false,
            "rows": rows, "segments": [], "selectedRow": 0, "session": 1, "shown": shown,
            "sort": "NUMBER", "version": shown,
        }))
        .expect("a documents view")
    }

    fn segment(name: &str, doc_base: i32, max_doc: i32) -> DocumentsSegment {
        DocumentsSegment {
            doc_base,
            index: 0,
            max_doc,
            name: name.into(),
            num_docs: max_doc,
        }
    }

    #[test]
    fn the_viewer_follows_its_field_into_another_document() {
        let tr = &crate::words::english();
        let mut screen = DocumentsScreen::default();
        let first = view(0, 1, &[("body", &["a", "b"])]);
        screen.follow(tr, &first);
        screen.open_viewer_on(tr, &first, 0, 1);
        assert_eq!(screen.viewer.as_ref().map(Viewer::shows), Some((0, 1, 2)));

        assert_eq!(
            screen.follow(tr, &view(1, 2, &[("body", &["c", "d", "e"])])),
            None
        );
        assert_eq!(screen.viewer.as_ref().map(Viewer::shows), Some((1, 0, 3)));
        // Back into a document: on its last value.
        screen.viewer_at_last = true;
        screen.follow(tr, &view(0, 3, &[("body", &["a", "b"])]));
        assert_eq!(screen.viewer.as_ref().map(Viewer::shows), Some((0, 1, 2)));
        // A document without the field keeps the viewer open, on nothing.
        screen.follow(tr, &view(2, 4, &[("id", &["doc-2"])]));
        assert_eq!(screen.viewer.as_ref().map(Viewer::shows), Some((2, 0, 0)));
    }

    #[test]
    fn the_viewer_selects_its_field_where_the_selection_left_it() {
        let tr = &crate::words::english();
        let mut screen = DocumentsScreen::default();
        let mut first = view(0, 1, &[("id", &["doc-0"]), ("body", &["a"])]);
        first.selected_row = Some(1);
        screen.follow(tr, &first);
        screen.open_viewer_on(tr, &first, 1, 0);

        let next = view(1, 2, &[("id", &["doc-1"]), ("body", &["b"])]);
        assert_eq!(screen.follow(tr, &next), Some(Ask::Select(1)));
        // A term hit's field is selected on purpose.
        let mut hit = view(2, 3, &[("id", &["doc-2"]), ("body", &["c"])]);
        hit.hit_shown = true;
        assert_eq!(screen.follow(tr, &hit), None);
    }

    #[test]
    fn the_viewers_steps_are_the_documents_screens() {
        let mut shown = view(0, 1, &[("body", &["a"])]);
        let ask = |view: &DocumentsView, step| match viewer_ask(view, step) {
            Some(Ok(ask)) => Some(Some(ask)),
            Some(Err(Out::Walk { forward: true })) => Some(None),
            _ => None,
        };
        assert_eq!(
            ask(&shown, ViewerStep::Document(false)),
            Some(Some(Ask::Step(false)))
        );
        assert_eq!(ask(&shown, ViewerStep::Show(3)), Some(Some(Ask::Show(3))));
        assert_eq!(ask(&shown, ViewerStep::Walk(true)), None);
        assert_eq!(ask(&shown, ViewerStep::Pin(true)), None);
        shown.walk = Some(DocumentsWalk::TermDocs);
        shown.segments = vec![segment("_0", 0, 3), segment("_1", 3, 2)];
        assert_eq!(ask(&shown, ViewerStep::Walk(true)), Some(None));
        assert_eq!(
            ask(&shown, ViewerStep::Pin(true)),
            Some(Some(Ask::Pin(true)))
        );
        assert_eq!(
            ask(&shown, ViewerStep::Segment(true)),
            Some(Some(Ask::StepSegment(true)))
        );
    }

    #[test]
    fn the_viewer_says_where_the_steps_go() {
        let tr = &crate::words::english();
        let mut shown = view(1, 1, &[("body", &["a"])]);
        assert_eq!(browse(tr, &shown).place, "");
        shown.deleted = true;
        shown.segments = vec![segment("_0", 0, 3)];
        shown.pinned = Some(0);
        let browse = browse(tr, &shown);
        assert_eq!(browse.place, "deleted · segment _0 pinned");
        assert!(browse.segments && browse.pinned && !browse.walk);
    }
    #[test]
    fn a_double_click_views_a_fields_values_and_enter_loads_its_term_vector() {
        let shown = view(0, 1, &[("id", &["doc-0"]), ("note", &[])]);
        let all = [Feature::StoredValues];
        assert_eq!(activate_ask(&shown, &all, 0, true), Ask::ViewRow(0));
        assert_eq!(activate_ask(&shown, &all, 0, false), Ask::OpenRow);
        // Nothing to view, or no reading of stored values: the term vector, as before.
        assert_eq!(activate_ask(&shown, &all, 1, true), Ask::OpenRow);
        assert_eq!(activate_ask(&shown, &[], 0, true), Ask::OpenRow);
    }

    #[test]
    fn a_double_click_views_its_row_while_another_is_still_selected() {
        let tr = &crate::words::english();
        let mut screen = DocumentsScreen::default();
        let shown = view(0, 1, &[("id", &["doc-0"]), ("body", &["a", "b"])]);
        screen.follow(tr, &shown);
        screen.open_viewer_on(tr, &shown, 1, 0);
        assert_eq!(screen.viewer.as_ref().map(Viewer::field), Some("body"));
        assert_eq!(screen.viewer.as_ref().map(Viewer::shows), Some((0, 0, 2)));
    }
}
