//! The search (features SE-1 to SE-13 of leia's `docs/ui/features.md`): a query line in one of the
//! modes the index has (classic and standard syntax, a term, doc values, documents like one or like
//! a text, the nearest vectors, a regex over the stored values), its toggles, and its settings as
//! popovers that edit a record and send it whole (the parser, the similarity and sort, More-Like-This
//! and the stored fields per hit); the hits as a window that scrolls apart from the selection, with
//! their matches marked; the selected hit's highlights, its explanation, the recall check and the
//! regex scan's values; and what the search hands to the documents: a hit with its matches, a value
//! with every match, or the hits as the documents' filter. All of it is the search session's
//! `SearchView` (leia's ADR 0140, ADR 0143, ADR 0153).

mod forms;

use egui::{Align, Key, Layout, Modifiers, ScrollArea, Ui, text::LayoutJob};

use crate::widgets::button::menu_item;
use crate::{
    format::{NONE, num},
    icons, keys, marks,
    methods::{
        CancelSearch, CheckSearchRecall, ExplainSearchHit, FilterSearchDocuments, MarkSearch,
        OpenSearchRow, RestoreSearch, ReverseSearchSort, ScrollSearch, SearchDocValues,
        SearchLike as SearchLikeOf, SearchNearest, SearchTerm, SelectSearchRow, SetSearchField,
        SetSearchHitFields, SetSearchLike, SetSearchMode, SetSearchOptions, SetSearchParser,
        SetSearchScoring, SetSearchStoredFields, StartSearchScreen, StepSearchHit, SubmitSearch,
        ViewSearchHit,
    },
    protocol::{
        BytesValue, DocValuesNumber, Explanation, Feature, Float32, Float64, Hit, HitHighlight,
        IndexField, KnnRecallMiss, KnnRecallTarget, OffsetSource, OpenIndexResult, QueryOperator,
        SearchDocParams, SearchDocValuesParams, SearchFieldParams, SearchFilterParams,
        SearchHandOffKind, SearchHighlights, SearchHitFieldsParams, SearchHitList, SearchLike,
        SearchLikeParams, SearchList, SearchMarkParams, SearchMode, SearchModeParams,
        SearchNearestParams, SearchOptionsParams, SearchParser, SearchParserParams, SearchRecall,
        SearchRowParams, SearchScan, SearchScoring, SearchScoringParams, SearchScrollParams,
        SearchStepParams, SearchStoredFieldsParams, SearchSubmitParams, SearchTermParams,
        SearchView, SessionChanged, SessionParams, StartSearchScreenParams, StoredScanHit,
        StoredValue,
    },
    rpc::{Call, Client},
    session::Session,
    theme::{self, Variant, c},
    widgets::{
        alert::{Kind, alert},
        field::{self, TextField, select},
        jobs::{Job, job_row},
        popover::{FormAnswer, popover_button, popover_form},
        split, states,
        table::{Column, Height, Table, TableResponse, Width, Window},
    },
    words,
};

use super::documents;
use forms::Draft;

/// How many hits the view carries around the selection, or the row scrolled to.
const WINDOW: i32 = 100;
/// The details' width until the divider is moved, and the least of either side.
const DETAILS_W: f32 = 350.0;
const MIN_SIDE: f32 = 300.0;
/// The hits' height at least, and below the compact width.
const MIN_HEIGHT: f32 = 300.0;
const STACKED_HEIGHT: f32 = 280.0;
/// Below this width, the mode and field go above the line, and the settings below the toggles.
const NARROW: f32 = 900.0;
/// The caption below a list.
const CAPTION: f32 = 28.0;
/// How many characters of a hit's fields the matches column takes, at most.
const CELL_CHARS: usize = 400;

/// A search that another screen hands over.
#[derive(Clone, Debug)]
pub enum Show {
    /// One term of a field, as it is (SE-5), from the overview's top terms or the terms.
    Term { field: String, term: BytesValue },
    /// The documents with a field's doc values (SE-6), from the documents.
    DocValues {
        field: String,
        number: DocValuesNumber,
        hex: bool,
        values: Vec<String>,
    },
    /// The documents like one (SE-7), from the documents.
    Like { doc_id: i32 },
    /// The documents nearest to one's vector (SE-8), from the documents.
    Nearest { field: String, doc_id: i32 },
}

/// The modes, as the mode select names them.
fn mode_title(mode: SearchMode) -> &'static str {
    match mode {
        SearchMode::Classic => "Classic",
        SearchMode::Standard => "Standard",
        SearchMode::Term => "Term",
        SearchMode::DocValues => "Doc values",
        SearchMode::Knn => "Nearest vectors",
        SearchMode::Like => "More like document",
        SearchMode::LikeText => "More like text",
        SearchMode::Regex => "Regex over stored values",
    }
}

/// What the line takes in each mode, as its hint says.
fn line_hint(mode: SearchMode) -> &'static str {
    match mode {
        SearchMode::Classic => "A query: fox  title:fox  +fox -dog  \"quick fox\"~2  qu*",
        SearchMode::Standard => "A query, points too: price:[10 TO 20]  quantity>=5",
        SearchMode::Term => "One term, as it is: nothing is analyzed or split",
        SearchMode::DocValues => "A value, several, a range or a prefix: 42  [10 TO 20]  kit*",
        SearchMode::Knn => "A document id, or a vector in brackets: 42  [0.5, -1, 2.25]",
        SearchMode::Like => "A document id",
        SearchMode::LikeText => "A text to find documents like",
        SearchMode::Regex => "A Java regular expression: sku\\d{4}  (?i)lamp",
    }
}

/// How a mode reads the line, before the first search.
fn mode_help(mode: SearchMode) -> &'static str {
    match mode {
        SearchMode::Classic => {
            "Classic syntax: fox  title:fox  +fox -dog  fox AND (red OR blue)  \"quick fox\"~2  qu*  \
             f?x  fox~  /f[ao]x/  title:[a TO m]  fox^2. The field chosen is the default one."
        }
        SearchMode::Standard => {
            "The classic syntax, plus the point fields: price:[10 TO 20]  quantity>=5  \
             rating:{2.5 TO *]. A point field needs the type of its values, which the parser sets."
        }
        SearchMode::Term => "One term of the field, as it is: nothing is analyzed or split.",
        SearchMode::DocValues => {
            "One value, several, a range or a prefix: 42   -1 0 1   [10 TO 20]   {0 TO *]   \
             \"new york\" boston   kit*. A document matches if any of its values does; every value \
             of the field is read."
        }
        SearchMode::Knn => {
            "The documents whose vectors are nearest to a target: a document's id takes its vector, \
             a vector in brackets has the field's dimension. k is how many the graph finds; Exact \
             scores every document instead. Check recall compares the two."
        }
        SearchMode::Like => {
            "Documents like one: its terms come from each field's term vector, or else its stored \
             text, analyzed with the analysis screen's analyzer. The settings choose the fields and \
             the limits."
        }
        SearchMode::LikeText => {
            "Documents like a text: each chosen field analyzes it with the analysis screen's \
             analyzer, and the best terms of all fields make the query."
        }
        SearchMode::Regex => {
            "Found anywhere in each stored text value, and in each binary value that is UTF-8: \
             sku\\d{4}   (?i)lamp   \"name\":\\s*\"[^\"]*\". Every document is read; Esc stops the scan."
        }
    }
}

fn highlights_title(h: SearchHighlights) -> &'static str {
    match h {
        SearchHighlights::QueryFields => "The field's terms",
        SearchHighlights::AnyField => "Any field's terms",
        SearchHighlights::Off => "Off",
    }
}

const HIGHLIGHTS: [SearchHighlights; 3] = [
    SearchHighlights::QueryFields,
    SearchHighlights::AnyField,
    SearchHighlights::Off,
];

const NUMBERS: [DocValuesNumber; 5] = [
    DocValuesNumber::Long,
    DocValuesNumber::Double,
    DocValuesNumber::SortableDouble,
    DocValuesNumber::Float,
    DocValuesNumber::SortableFloat,
];

fn number_title(n: DocValuesNumber) -> &'static str {
    match n {
        DocValuesNumber::Long => "Long",
        DocValuesNumber::Double => "Double bits",
        DocValuesNumber::SortableDouble => "Sortable double",
        DocValuesNumber::Float => "Float bits",
        DocValuesNumber::SortableFloat => "Sortable float",
    }
}

pub fn offset_source(source: OffsetSource) -> &'static str {
    match source {
        OffsetSource::Postings => "the postings",
        OffsetSource::TermVectors => "the term vector",
        OffsetSource::PostingsWithTermVectors => "the postings and the term vector",
        OffsetSource::Analysis => "analysis",
        OffsetSource::None => "nowhere: no terms",
    }
}

/// Which popover is open, or asked to open by a key.
#[derive(Clone, Copy, Debug, PartialEq, Eq)]
enum Form {
    Parser,
    Like,
    Scoring,
    Fields,
}

#[derive(Default)]
pub struct SearchScreen {
    session: Session<SearchView>,
    /// A hand-off, sent once the session is live.
    pending: Option<Show>,
    /// The stored fields the overview found, sent once the session is live and again when they change.
    stored: Option<Vec<String>>,
    stored_sent: Option<Vec<String>>,
    /// The line, the KNN filter and k as typed, and the view's line they were last taken from.
    line: String,
    knn_filter: String,
    k: String,
    line_from: Option<(i64, String, String, i32)>,
    /// The serial of the last hand-off taken.
    handed: i64,
    /// The settings' drafts while their popovers are open.
    draft: Option<Draft>,
    /// A popover a key asked to open, in the next frame.
    open_form: Option<Form>,
    /// The Go to menu, asked by Ctrl+G.
    open_go_to: bool,
}

impl SearchScreen {
    /// Starts the search's session once it is shown, and again once leia ended it, as it does when
    /// another index opens.
    pub fn ensure_started(&mut self, client: &impl Call) {
        self.session.ensure_started(client, |c| {
            c.call::<StartSearchScreen>(StartSearchScreenParams {
                window: Some(WINDOW),
            })
        });
    }

    /// Another index opened: a start that failed is tried again for it; the hand-offs and the
    /// stored fields were the last one's.
    pub fn index_changed(&mut self) {
        if self.session.view().is_none() && self.session.error.is_some() && !self.session.busy() {
            self.session.forget();
        }
        self.pending = None;
        self.stored = None;
        self.stored_sent = None;
        self.draft = None;
        self.line_from = None;
    }

    /// Whether the first view is still to come.
    pub fn waiting(&self) -> bool {
        self.session.view().is_none() && self.session.error.is_none()
    }

    /// Whether a call is in flight or leia works for the view.
    pub fn busy(&self) -> bool {
        self.session.busy() || self.pending.is_some() || self.session.view().is_some_and(|v| v.busy)
    }

    /// Takes the answers and this frame's notifications; sends a hand-off and the stored fields once
    /// it can. Answers what the search hands to the documents, once per hand-off.
    pub fn poll(
        &mut self,
        client: &impl Call,
        changes: &[SessionChanged],
    ) -> Option<documents::Show> {
        self.session.update(client, changes);
        let session = self.live().map(|v| v.session)?;
        if let Some(show) = self.pending.take() {
            self.send_show(client, session, show);
        }
        if self.stored.is_some() && self.stored != self.stored_sent {
            let stored = self.stored.clone().unwrap_or_default();
            self.stored_sent = self.stored.clone();
            self.session.push(
                client.call::<SetSearchStoredFields>(SearchStoredFieldsParams { session, stored }),
            );
        }
        self.take_hand_off()
    }

    fn send_show(&mut self, client: &impl Call, session: i64, show: Show) {
        let call = match show {
            Show::Term { field, term } => client.call::<SearchTerm>(SearchTermParams {
                session,
                field,
                term,
            }),
            Show::DocValues {
                field,
                number,
                hex,
                values,
            } => client.call::<SearchDocValues>(SearchDocValuesParams {
                session,
                field,
                number,
                hex,
                values,
            }),
            Show::Like { doc_id } => {
                client.call::<SearchLikeOf>(SearchDocParams { session, doc_id })
            }
            Show::Nearest { field, doc_id } => client.call::<SearchNearest>(SearchNearestParams {
                session,
                field,
                doc_id,
            }),
        };
        self.session.push(call);
    }

    /// The view's hand-off, if it is newer than the last one taken.
    fn take_hand_off(&mut self) -> Option<documents::Show> {
        let hand_off = self.live()?.hand_off.clone()?;
        if hand_off.serial <= self.handed {
            return None;
        }
        self.handed = hand_off.serial;
        hand_off_show(hand_off)
    }

    /// Searches what another screen handed over.
    pub fn show(&mut self, show: Show) {
        self.pending = Some(show);
    }

    /// The stored fields of the overview's scan: the hits show these, and the regex scans them.
    pub fn set_stored_fields(&mut self, stored: Vec<String>) {
        self.stored = Some(stored);
    }

    /// The documents' walk through the hits: the next or previous hit, which the search hands back.
    pub fn step_hit(&mut self, client: &impl Call, forward: bool) -> bool {
        let Some(session) = self.live().map(|v| v.session) else {
            return false;
        };
        self.session
            .push(client.call::<StepSearchHit>(SearchStepParams { session, forward }));
        true
    }

    /// Keeps where the view is under `mark`, before a hand-off leaves it (MK-1); whether it could.
    pub fn mark(&mut self, client: &impl Call, mark: i64) -> bool {
        let Some(session) = self.live().map(|v| v.session) else {
            return false;
        };
        self.session
            .push(client.call::<MarkSearch>(SearchMarkParams { session, mark }));
        true
    }

    /// Brings the view back to where `mark` kept it.
    pub fn restore(&mut self, client: &impl Call, mark: i64) {
        if let Some(session) = self.live().map(|v| v.session) {
            self.session
                .push(client.call::<RestoreSearch>(SearchMarkParams { session, mark }));
        }
    }

    /// The live view, for an operation: none once leia ended the session.
    fn live(&self) -> Option<&SearchView> {
        self.session.view().filter(|_| !self.session.closed())
    }

    fn call<M: crate::rpc::Method<Result = SearchView>>(
        &mut self,
        client: &impl Call,
        params: impl FnOnce(i64) -> M::Params,
    ) {
        if let Some(session) = self.live().map(|v| v.session) {
            self.session.push(client.call::<M>(params(session)));
        }
    }

    fn act(&mut self, client: &impl Call, view: &SearchView, ask: Ask) {
        match ask {
            Ask::Submit => {
                let (line, knn_filter) = (self.line.clone(), self.knn_filter.clone());
                let k = (view.mode == SearchMode::Knn)
                    .then(|| self.k.trim().parse::<i32>().ok())
                    .flatten();
                self.call::<SubmitSearch>(client, |session| SearchSubmitParams {
                    session,
                    line,
                    knn_filter,
                    k,
                });
            }
            Ask::Mode(mode) => {
                self.call::<SetSearchMode>(client, |session| SearchModeParams { session, mode });
            }
            Ask::Field(field) => {
                self.call::<SetSearchField>(client, |session| SearchFieldParams { session, field });
            }
            Ask::Options(change) => {
                let mut params = options(view);
                change(&mut params);
                self.call::<SetSearchOptions>(client, |session| SearchOptionsParams {
                    session,
                    ..params
                });
            }
            Ask::Parser(parser) => {
                self.call::<SetSearchParser>(client, |session| SearchParserParams {
                    session,
                    parser,
                });
            }
            Ask::Scoring(scoring) => {
                self.call::<SetSearchScoring>(client, |session| SearchScoringParams {
                    session,
                    scoring,
                });
            }
            Ask::ReverseSort => {
                self.call::<ReverseSearchSort>(client, |session| SessionParams { session });
            }
            Ask::Like(like) => {
                self.call::<SetSearchLike>(client, |session| SearchLikeParams { session, like });
            }
            Ask::HitFields(shown) => {
                self.call::<SetSearchHitFields>(client, |session| SearchHitFieldsParams {
                    session,
                    shown,
                });
            }
            Ask::Select(list, row) => {
                self.call::<SelectSearchRow>(client, |session| SearchRowParams {
                    session,
                    list,
                    row,
                });
            }
            Ask::Scroll(list, row) => {
                self.call::<ScrollSearch>(client, |session| SearchScrollParams {
                    session,
                    list,
                    row,
                });
            }
            Ask::Open => self.call::<OpenSearchRow>(client, |session| SessionParams { session }),
            Ask::Explain => {
                self.call::<ExplainSearchHit>(client, |session| SessionParams { session });
            }
            Ask::View => self.call::<ViewSearchHit>(client, |session| SessionParams { session }),
            Ask::Recall => {
                self.call::<CheckSearchRecall>(client, |session| SessionParams { session });
            }
            Ask::Filter(with_deleted) => {
                self.call::<FilterSearchDocuments>(client, |session| SearchFilterParams {
                    session,
                    with_deleted,
                });
            }
            Ask::Cancel => self.call::<CancelSearch>(client, |session| SessionParams { session }),
            Ask::LikeDoc(doc_id) => {
                self.call::<SearchLikeOf>(client, |session| SearchDocParams { session, doc_id });
            }
            Ask::Nearest(field, doc_id) => {
                self.call::<SearchNearest>(client, |session| SearchNearestParams {
                    session,
                    field,
                    doc_id,
                });
            }
        }
    }

    /// The line, the KNN filter and k follow the view when leia changed them, such as a search
    /// handed over or a mark restored; what is typed stays otherwise.
    fn follow(&mut self, view: &SearchView) {
        let from = (
            view.session,
            view.line.clone(),
            view.knn_filter.clone(),
            view.k,
        );
        if self.line_from.as_ref() != Some(&from) {
            self.line = view.line.clone();
            self.knn_filter = view.knn_filter.clone();
            self.k = view.k.to_string();
            self.line_from = Some(from);
        }
    }

    /// Draws the search of `opened`.
    pub fn ui(&mut self, ui: &mut Ui, client: &Client, opened: &OpenIndexResult) {
        let tr = &crate::words::tr(ui.ctx());
        let Some(view) = self.session.view().cloned() else {
            theme::page_header(
                ui,
                "Search",
                "A query in one of the index's modes, and its hits.",
            );
            if let Some(error) = &self.session.error {
                alert(
                    ui,
                    Kind::Error,
                    "The search didn't start",
                    &error.message,
                    &[],
                );
            } else {
                theme::spinner(ui, 16.0);
            }
            return;
        };
        self.follow(&view);
        let features = &opened.features;
        let mut asks: Vec<Ask> = Vec::new();

        theme::page_header(ui, "Search", &subtitle(tr, &view, opened));
        if let Some(error) = &self.session.error {
            alert(ui, Kind::Error, "That didn't work", &error.to_string(), &[]);
        }
        let line = self.query_bar(ui, &view, &mut asks);
        self.options_bar(ui, &view, &mut asks);
        if let Some(error) = words::opt(tr, &view.line_error) {
            theme::row(ui, 18.0, |ui| {
                ui.spacing_mut().item_spacing.x = 6.0;
                theme::icon(ui, icons::ALERT_CIRCLE, 13.0, c().red);
                theme::truncated(ui, &error, 12.0, c().red, false);
            });
        }
        if let Some(job) = running_job(tr, &view)
            && job_row(ui, &job, &[("Cancel", Variant::Ghost)]).is_some()
        {
            asks.push(Ask::Cancel);
        }

        let height = if theme::compact(ui) {
            STACKED_HEIGHT
        } else {
            theme::room_below(ui, MIN_HEIGHT)
        };
        let open_go_to = std::mem::take(&mut self.open_go_to);
        let (list, details) = split::split(
            ui,
            "search",
            ui.available_width() - DETAILS_W - 49.0,
            MIN_SIDE,
            |ui| list_pane(ui, &view, height),
            |ui| details_pane(ui, &view, features, height, open_go_to),
        );
        asks.extend(list);
        asks.extend(details);
        let typing = keys::typing(ui.ctx());
        if !typing && self.draft.is_none() {
            if ui.memory(|m| m.focused()).is_none() {
                ui.memory_mut(|m| m.request_focus(list_id(&view)));
            }
            self.keys_of(ui, &view, features, &line, &mut asks);
        }
        for ask in asks {
            self.act(client, &view, ask);
        }
    }

    /// The mode, the field and the line, with Search; Enter in the line searches. Answers the
    /// line's response, for Ctrl+F.
    fn query_bar(&mut self, ui: &mut Ui, view: &SearchView, asks: &mut Vec<Ask>) -> egui::Response {
        let compact = ui.available_width() < NARROW;
        let mut line = None;
        if compact {
            theme::row(ui, 34.0, |ui| mode_and_field(ui, view, asks));
        }
        theme::row(ui, field::HEIGHT, |ui| {
            if !compact {
                mode_and_field(ui, view, asks);
            }
            ui.spacing_mut().item_spacing.x = 10.0;
            let width = ui.available_width()
                - crate::widgets::button::Button::new("Search").width(ui)
                - 10.0;
            let response = TextField::new("search-line", &mut self.line)
                .hint(line_hint(view.mode))
                .lead(icons::SEARCH)
                .error(view.line_error.is_some())
                .width(width.max(120.0))
                .show(ui);
            keys::cap(&response, "F");
            if response.lost_focus() && ui.input(|i| i.key_pressed(Key::Enter)) {
                asks.push(Ask::Submit);
            }
            line = Some(response);
            if theme::button(ui, "Search", Variant::Primary).clicked() {
                asks.push(Ask::Submit);
            }
        });
        if view.mode == SearchMode::Knn {
            theme::row(ui, 34.0, |ui| {
                ui.spacing_mut().item_spacing.x = 10.0;
                theme::label(ui, "Filter", 12.0, c().muted_fg, false);
                ui.with_layout(Layout::right_to_left(Align::Center), |ui| {
                    ui.spacing_mut().item_spacing.x = 10.0;
                    let exact = theme::switch(ui, view.knn_exact);
                    keys::cap(&exact, "E");
                    if exact.clicked() {
                        let on = !view.knn_exact;
                        asks.push(Ask::Options(Box::new(move |p| p.knn_exact = on)));
                    }
                    theme::label(ui, "Exact", 12.0, c().muted_fg, false);
                    let k = TextField::new("search-k", &mut self.k).width(64.0).show(ui);
                    if k.lost_focus() && ui.input(|i| i.key_pressed(Key::Enter)) {
                        asks.push(Ask::Submit);
                    }
                    theme::label(ui, "k", 12.0, c().muted_fg, false);
                    let filter = TextField::new("search-knn-filter", &mut self.knn_filter)
                        .hint("A filter in classic syntax, optional: category:kitchen")
                        .show(ui);
                    if filter.lost_focus() && ui.input(|i| i.key_pressed(Key::Enter)) {
                        asks.push(Ask::Submit);
                    }
                });
            });
        }
        line.expect("the line is drawn")
    }

    /// The mode's toggles at the left, its settings' popovers at the right.
    fn options_bar(&mut self, ui: &mut Ui, view: &SearchView, asks: &mut Vec<Ask>) {
        let open = self.open_form.take();
        let narrow = ui.available_width() < NARROW;
        if narrow {
            theme::row(ui, 34.0, |ui| {
                ui.spacing_mut().item_spacing.x = 10.0;
                toggles(ui, view, asks);
            });
        }
        theme::row(ui, 34.0, |ui| {
            ui.spacing_mut().item_spacing.x = 10.0;
            if !narrow {
                toggles(ui, view, asks);
            }
            ui.with_layout(Layout::right_to_left(Align::Center), |ui| {
                ui.spacing_mut().item_spacing.x = 8.0;
                for form in forms_of(view).into_iter().rev() {
                    self.popover(ui, view, form, open == Some(form), asks);
                }
                if view.mode == SearchMode::Knn {
                    let enabled = view.running.is_none()
                        && view.recall.as_ref().is_none_or(|r| !r.running);
                    let recall = ui
                        .add_enabled_ui(enabled, |ui| {
                            theme::small_button(ui, "Check recall", Variant::Outline)
                        })
                        .inner
                        .on_hover_text(
                            "How many of the exact k nearest the graph finds: for the line's target, \
                             or with a blank line for 100 documents (Ctrl+K)",
                        );
                    keys::cap(&recall, "K");
                    if recall.clicked() {
                        asks.push(Ask::Recall);
                    }
                }
            });
        });
    }

    /// A setting's button and, while it is open, its form, which edits a draft of the view's record.
    fn popover(
        &mut self,
        ui: &mut Ui,
        view: &SearchView,
        form: Form,
        open: bool,
        asks: &mut Vec<Ask>,
    ) {
        let tr = &crate::words::tr(ui.ctx());
        let (label, key, title, description) = match form {
            Form::Parser => (
                "Parser".to_owned(),
                "P",
                "Parser",
                if view.mode == SearchMode::Knn {
                    "How the filter is read, in classic syntax."
                } else {
                    "How the query line is read."
                },
            ),
            Form::Like => (
                words::join(tr, &view.settings.like_limits, " · "),
                "P",
                "More like this",
                "The fields the terms come from, and which of them count.",
            ),
            Form::Scoring => (
                scoring_label(tr, view),
                "S",
                "Similarity and sort",
                "How the hits are scored, and in what order.",
            ),
            Form::Fields => (
                fields_label(tr, view),
                "H",
                if view.mode == SearchMode::Regex {
                    "Fields to scan"
                } else {
                    "Stored fields per hit"
                },
                if view.mode == SearchMode::Regex {
                    "The stored fields the regex is looked for in."
                } else {
                    "What a hit shows when nothing of it is highlighted."
                },
            ),
        };
        let button = popover_button(ui, &label);
        keys::cap(&button, key);
        let id = egui::Popup::default_response_id(&button);
        let is_open = open || egui::Popup::is_id_open(ui.ctx(), id);
        let mine = self.draft.as_ref().is_some_and(|d| d.form() == form);
        if is_open && !mine {
            self.draft = Some(Draft::of(form, view));
        }
        if !is_open {
            if mine {
                self.draft = None;
            }
            return;
        }
        let width = match form {
            Form::Scoring => 520.0,
            _ => 420.0,
        };
        let Some(draft) = self.draft.as_mut() else {
            return;
        };
        let answer = popover_form(ui, &button, title, description, width, open, |ui| {
            draft.rows(ui, view);
        });
        match answer {
            Some(FormAnswer::Apply) => {
                if let Some(draft) = self.draft.take() {
                    asks.push(draft.into_ask());
                }
            }
            Some(FormAnswer::Cancel) => self.draft = None,
            None => {}
        }
    }

    /// The screen's keys, while no field has the keyboard: Ctrl+F the line; Ctrl+M the mode; Ctrl+P
    /// the parser or More-Like-This, Ctrl+S the similarity and sort (with Shift reversed), Ctrl+H
    /// the stored fields per hit; Ctrl+J the hit's Go to; Ctrl+V a hit's value with its matches;
    /// Ctrl+X its explanation; Ctrl+K the recall check, Ctrl+E exact; Ctrl+A AND or OR; Ctrl+I the
    /// regex's case; Ctrl+N the doc values' numbers or hex; Esc stops what runs.
    fn keys_of(
        &mut self,
        ui: &Ui,
        view: &SearchView,
        features: &[Feature],
        line: &egui::Response,
        asks: &mut Vec<Ask>,
    ) {
        let pressed = |modifiers, key| ui.input_mut(|i| i.consume_key(modifiers, key));
        let shift = Modifiers::CTRL | Modifiers::SHIFT;
        if pressed(Modifiers::CTRL, Key::F) || pressed(Modifiers::NONE, Key::Slash) {
            line.request_focus();
        } else if pressed(Modifiers::CTRL, Key::M) {
            let at = view.modes.iter().position(|m| *m == view.mode).unwrap_or(0);
            if let Some(next) = view.modes.get((at + 1) % view.modes.len().max(1)) {
                asks.push(Ask::Mode(*next));
            }
        } else if pressed(Modifiers::CTRL, Key::P) {
            self.open_form = forms_of(view)
                .into_iter()
                .find(|f| matches!(f, Form::Parser | Form::Like));
        } else if pressed(shift, Key::S) {
            if view.scores && view.mode != SearchMode::Regex {
                asks.push(Ask::ReverseSort);
            }
        } else if pressed(Modifiers::CTRL, Key::S) {
            self.open_form = forms_of(view).into_iter().find(|f| *f == Form::Scoring);
        } else if pressed(Modifiers::CTRL, Key::H) {
            self.open_form = Some(Form::Fields);
        } else if pressed(Modifiers::CTRL, Key::J) {
            self.open_go_to = view.document.is_some();
        } else if pressed(Modifiers::CTRL, Key::V) {
            if features.contains(&Feature::Highlight) || view.mode == SearchMode::Regex {
                asks.push(Ask::View);
            }
        } else if pressed(Modifiers::CTRL, Key::X) {
            if features.contains(&Feature::Explain) && view.mode != SearchMode::Regex {
                asks.push(Ask::Explain);
            }
        } else if pressed(Modifiers::CTRL, Key::K) {
            if view.mode == SearchMode::Knn {
                asks.push(Ask::Recall);
            }
        } else if pressed(Modifiers::CTRL, Key::E) {
            if view.mode == SearchMode::Knn {
                let on = !view.knn_exact;
                asks.push(Ask::Options(Box::new(move |p| p.knn_exact = on)));
            }
        } else if pressed(Modifiers::CTRL, Key::A) {
            if has_operator(view.mode) {
                let and = view.operator == QueryOperator::Or;
                asks.push(Ask::Options(Box::new(move |p| {
                    p.operator = if and {
                        QueryOperator::And
                    } else {
                        QueryOperator::Or
                    };
                })));
            }
        } else if pressed(Modifiers::CTRL, Key::I) {
            if view.mode == SearchMode::Regex {
                let on = !view.case_insensitive;
                asks.push(Ask::Options(Box::new(move |p| p.case_insensitive = on)));
            }
        } else if pressed(Modifiers::CTRL, Key::N) {
            if view.mode == SearchMode::DocValues && view.number_field {
                let next = next_number(view.number);
                asks.push(Ask::Options(Box::new(move |p| p.number = next)));
            } else if view.mode == SearchMode::DocValues {
                let on = !view.hex;
                asks.push(Ask::Options(Box::new(move |p| p.hex = on)));
            }
        } else if pressed(Modifiers::NONE, Key::Escape) && view.busy {
            asks.push(Ask::Cancel);
        }
    }
}

/// What the screen's parts ask of the session.
enum Ask {
    Submit,
    Mode(SearchMode),
    Field(String),
    /// The toggles as they are, with one changed.
    Options(Box<dyn FnOnce(&mut SearchOptionsParams)>),
    Parser(SearchParser),
    Scoring(SearchScoring),
    ReverseSort,
    Like(SearchLike),
    HitFields(Vec<String>),
    Select(SearchList, i32),
    Scroll(SearchList, i32),
    Open,
    Explain,
    View,
    Recall,
    Filter(bool),
    Cancel,
    LikeDoc(i32),
    Nearest(String, i32),
}

/// What a hand-off of the search is on the documents.
pub fn hand_off_show(hand_off: crate::protocol::SearchHandOff) -> Option<documents::Show> {
    Some(match hand_off.kind {
        SearchHandOffKind::Document => documents::Show::SearchHit {
            doc_id: hand_off.doc_id,
            matches: hand_off.matches.map(Box::new),
        },
        SearchHandOffKind::View => documents::Show::Matches {
            doc_id: hand_off.doc_id,
            matches: hand_off.matches.map(Box::new),
            field: hand_off.field?,
            index: hand_off.index.unwrap_or(0),
            spans: hand_off.spans,
            match_count: hand_off.match_count.unwrap_or(0),
        },
        SearchHandOffKind::Filter => documents::Show::Filter {
            label: hand_off.label.unwrap_or_default(),
            filter: Box::new(hand_off.filter?),
            start_doc: hand_off.doc_id,
        },
    })
}

/// The mode select, and the field select of the modes that have one.
fn mode_and_field(ui: &mut Ui, view: &SearchView, asks: &mut Vec<Ask>) {
    ui.spacing_mut().item_spacing.x = 10.0;
    let titles: Vec<&str> = view.modes.iter().map(|m| mode_title(*m)).collect();
    let width = if view.mode == SearchMode::Regex {
        220.0
    } else {
        170.0
    };
    if let Some(i) = select(ui, "search-mode", width, mode_title(view.mode), &titles) {
        asks.push(Ask::Mode(view.modes[i]));
    }
    let (label, fields, field) = mode_fields(view);
    if let Some(field) = field {
        theme::label(ui, label, 12.0, c().muted_fg, false);
        let names: Vec<&str> = fields.iter().map(String::as_str).collect();
        if let Some(i) = select(ui, "search-field", 150.0, &field, &names) {
            asks.push(Ask::Field(fields[i].clone()));
        }
    }
}

/// The toggles as the view has them, for `setSearchOptions`, which takes them all.
fn options(view: &SearchView) -> SearchOptionsParams {
    SearchOptionsParams {
        session: view.session,
        operator: view.operator,
        exact_count: view.exact_count,
        highlights: view.highlights,
        case_insensitive: view.case_insensitive,
        include_deleted: view.include_deleted,
        knn_exact: view.knn_exact,
        number: view.number,
        hex: view.hex,
    }
}

fn next_number(n: DocValuesNumber) -> DocValuesNumber {
    let at = NUMBERS.iter().position(|x| *x == n).unwrap_or(0);
    NUMBERS[(at + 1) % NUMBERS.len()]
}

/// Whether a mode's query takes AND or OR: the classic and standard ones, and the KNN filter.
fn has_operator(mode: SearchMode) -> bool {
    matches!(
        mode,
        SearchMode::Classic | SearchMode::Standard | SearchMode::Knn
    )
}

/// The settings a mode has, in their order at the right of the toggles.
fn forms_of(view: &SearchView) -> Vec<Form> {
    let mut forms = Vec::new();
    match view.mode {
        SearchMode::Classic | SearchMode::Standard | SearchMode::Knn => forms.push(Form::Parser),
        SearchMode::Like | SearchMode::LikeText => forms.push(Form::Like),
        _ => {}
    }
    if view.scores && view.mode != SearchMode::Regex {
        forms.push(Form::Scoring);
    }
    forms.push(Form::Fields);
    forms
}

/// The scoring's button: the similarity, and the sort if there is one.
fn scoring_label(tr: &crate::i18n::Tr, view: &SearchView) -> String {
    let similarity =
        words::opt(tr, &view.settings.similarity_text).unwrap_or_else(|| "BM25".into());
    if view.settings.sort_text.is_empty() {
        similarity
    } else {
        format!(
            "{similarity} · {}",
            words::join(tr, &view.settings.sort_text, " · ")
        )
    }
}

fn fields_label(tr: &crate::i18n::Tr, view: &SearchView) -> String {
    match &view.settings.hit_fields_text {
        Some(text) => words::text(tr, text),
        None if view.mode == SearchMode::Regex => "All fields".into(),
        None => format!("{} fields per hit", view.settings.hit_fields.len()),
    }
}

/// The field select of a mode: its label, the fields to choose from and the one chosen; none for the
/// modes without one.
fn mode_fields(view: &SearchView) -> (&'static str, Vec<String>, Option<String>) {
    let names = |fields: &[IndexField]| fields.iter().map(|f| f.name.clone()).collect();
    match view.mode {
        SearchMode::Classic | SearchMode::Standard => {
            ("Default field", view.fields.clone(), view.field.clone())
        }
        SearchMode::Term => ("Field", view.fields.clone(), view.field.clone()),
        SearchMode::DocValues => (
            "Field",
            names(&view.doc_values_fields),
            view.doc_values_field.clone(),
        ),
        SearchMode::Knn => (
            "Field",
            names(&view.vector_fields),
            view.vector_field.clone(),
        ),
        SearchMode::Like | SearchMode::LikeText | SearchMode::Regex => ("", Vec::new(), None),
    }
}

fn subtitle(tr: &crate::i18n::Tr, view: &SearchView, opened: &OpenIndexResult) -> String {
    let name = std::path::Path::new(&opened.path)
        .file_name()
        .map_or_else(|| opened.path.clone(), |n| n.to_string_lossy().into_owned());
    let mut sub = format!("{name} · {} documents", num(tr, view.max_doc));
    if !view.settings.analyzer.is_empty()
        && !matches!(view.mode, SearchMode::Term | SearchMode::DocValues)
    {
        let analyzer = words::join(tr, &view.settings.analyzer, " · ");
        sub.push_str(&format!(" · analyzed with {analyzer}"));
    }
    sub
}

/// A mode's toggles: the operator, the count, the highlights, the regex's case and deleted
/// documents, the doc values' numbers or hex.
fn toggles(ui: &mut Ui, view: &SearchView, asks: &mut Vec<Ask>) {
    let mode = view.mode;
    if has_operator(mode) {
        let active = usize::from(view.operator == QueryOperator::And);
        if let Some(i) = theme::segmented(ui, &["OR", "AND"], active)
            && i != active
        {
            let operator = if i == 1 {
                QueryOperator::And
            } else {
                QueryOperator::Or
            };
            asks.push(Ask::Options(Box::new(move |p| p.operator = operator)));
        }
    }
    let switch = |ui: &mut Ui, label: &str, on: bool| -> bool {
        let clicked = theme::switch(ui, on).clicked();
        theme::label(ui, label, 12.0, c().muted_fg, false);
        clicked
    };
    match mode {
        SearchMode::Regex => {
            if switch(ui, "Ignore case", view.case_insensitive) {
                let on = !view.case_insensitive;
                asks.push(Ask::Options(Box::new(move |p| p.case_insensitive = on)));
            }
            if switch(ui, "Deleted too", view.include_deleted) {
                let on = !view.include_deleted;
                asks.push(Ask::Options(Box::new(move |p| p.include_deleted = on)));
            }
            return;
        }
        SearchMode::Knn => return,
        _ => {}
    }
    if switch(ui, "Exact count", view.exact_count) {
        let on = !view.exact_count;
        asks.push(Ask::Options(Box::new(move |p| p.exact_count = on)));
    }
    if mode == SearchMode::DocValues {
        if view.number_field {
            let titles: Vec<&str> = NUMBERS.iter().map(|n| number_title(*n)).collect();
            if let Some(i) = select(
                ui,
                "search-number",
                150.0,
                number_title(view.number),
                &titles,
            ) {
                let number = NUMBERS[i];
                asks.push(Ask::Options(Box::new(move |p| p.number = number)));
            }
        } else if switch(ui, "Hex", view.hex) {
            let on = !view.hex;
            asks.push(Ask::Options(Box::new(move |p| p.hex = on)));
        }
        return;
    }
    theme::label(ui, "Highlights", 12.0, c().muted_fg, false);
    let titles: Vec<&str> = HIGHLIGHTS.iter().map(|h| highlights_title(*h)).collect();
    if let Some(i) = select(
        ui,
        "search-highlights",
        170.0,
        highlights_title(view.highlights),
        &titles,
    ) {
        let highlights = HIGHLIGHTS[i];
        asks.push(Ask::Options(Box::new(move |p| p.highlights = highlights)));
    }
}

/// The search or the scan that runs, with how far it is.
fn running_job(tr: &crate::i18n::Tr, view: &SearchView) -> Option<Job> {
    let max = f64::from(view.max_doc.max(1));
    let fraction = |done: i64| Some((done as f64 / max).clamp(0.0, 1.0) as f32);
    if let Some(running) = &view.running {
        let label = if running.more {
            "Fetching more hits"
        } else {
            "Searching"
        };
        return Some(Job {
            label: label.into(),
            fraction: fraction(running.docs_searched),
            detail: format!("{} documents searched", num(tr, running.docs_searched)),
            place: None,
            failed: false,
            link: None,
            done: false,
        });
    }
    let scan = view.scan.as_ref().filter(|s| s.running)?;
    Some(Job {
        label: "Scanning the stored values".into(),
        fraction: fraction(scan.scanned_docs),
        detail: format!(
            "{} of {} documents · {} values",
            num(tr, scan.scanned_docs),
            num(tr, view.max_doc),
            num(tr, scan.matched_values)
        ),
        place: None,
        failed: false,
        link: None,
        done: false,
    })
}

// --- The lists --------------------------------------------------------------------------------------

/// The id of the shown list's table, which keeps the focus.
fn list_id(view: &SearchView) -> egui::Id {
    let salt = match shown_list(view) {
        SearchList::Hits => "search-hits",
        SearchList::Scan => "search-scan",
        SearchList::Recall => "search-recall",
    };
    Table::new(salt, &[]).id()
}

/// The list the screen shows: the recall check's in the KNN mode once it ran, the scan's in the
/// regex mode, else the hits.
fn shown_list(view: &SearchView) -> SearchList {
    if view.mode == SearchMode::Regex {
        SearchList::Scan
    } else if view.mode == SearchMode::Knn && view.recall.is_some() {
        SearchList::Recall
    } else {
        SearchList::Hits
    }
}

fn list_pane(ui: &mut Ui, view: &SearchView, height: f32) -> Vec<Ask> {
    match shown_list(view) {
        SearchList::Scan => scan_list(ui, view, height),
        SearchList::Recall => recall_list(ui, view, height),
        SearchList::Hits => hit_list(ui, view, height),
    }
}

fn asks_of(list: SearchList, response: &TableResponse) -> Vec<Ask> {
    let mut asks = Vec::new();
    let row = |r: usize| i32::try_from(r).unwrap_or(i32::MAX);
    if let Some(r) = response.scroll {
        asks.push(Ask::Scroll(list, row(r)));
    }
    if let Some(r) = response.select {
        asks.push(Ask::Select(list, row(r)));
    }
    if let Some(r) = response.activate {
        if response.select.is_none() {
            asks.push(Ask::Select(list, row(r)));
        }
        asks.push(Ask::Open);
    }
    asks
}

fn caption(ui: &mut Ui, left: &str, right: &str) {
    theme::row(ui, 18.0, |ui| {
        theme::truncated(ui, left, 12.0, c().faint_fg, false);
        ui.with_layout(Layout::right_to_left(Align::Center), |ui| {
            theme::truncated(ui, right, 12.0, c().faint_fg, false);
        });
    });
}

/// The rank, the document, the score, a gap, then what the hit matched; sorted, its sort values
/// before the matches.
const HIT_COLUMNS: [Column<'static>; 5] = [
    Column::right("#", Width::Fixed(44.0)),
    Column::right("Doc", Width::Fixed(56.0)),
    Column::right("Score", Width::Fixed(72.0)),
    Column::left("", Width::Fixed(12.0)),
    Column::left("Matches", Width::Fill(1.0)),
];
const SORTED_COLUMNS: [Column<'static>; 6] = [
    Column::right("#", Width::Fixed(44.0)),
    Column::right("Doc", Width::Fixed(56.0)),
    Column::right("Score", Width::Fixed(72.0)),
    Column::left("", Width::Fixed(12.0)),
    Column::left("Sorted by", Width::Fixed(120.0)),
    Column::left("Matches", Width::Fill(1.0)),
];

fn hit_list(ui: &mut Ui, view: &SearchView, height: f32) -> Vec<Ask> {
    let tr = &crate::words::tr(ui.ctx());
    let table_height = height - CAPTION;
    let Some(submitted) = &view.submitted else {
        if view.running.is_some() {
            return Vec::new();
        }
        ui.add_space(24.0);
        states::empty_state(
            ui,
            icons::SEARCH,
            "Search the index",
            mode_help(view.mode),
            &[],
        );
        return Vec::new();
    };
    if let Some(error) = &submitted.error {
        alert(
            ui,
            Kind::Error,
            "The search failed",
            &words::text(tr, error),
            &[],
        );
        return Vec::new();
    }
    let Some(list) = &submitted.hits else {
        return Vec::new();
    };
    if list.hits.is_empty() && list.size == 0 {
        ui.add_space(24.0);
        let body = format!(
            "{}: {} in {} ms.",
            list.query,
            words::text(tr, &list.total),
            list.took_millis
        );
        states::empty_state(ui, icons::INBOX, "No document matches", &body, &[]);
        return Vec::new();
    }
    let sorted = !view.settings.sort_text.is_empty();
    let columns: &[Column<'_>] = if sorted {
        &SORTED_COLUMNS
    } else {
        &HIT_COLUMNS
    };
    let window = Window {
        list: list.list,
        offset: usize::try_from(list.offset).unwrap_or(0),
        rows: &list.hits,
        size: usize::try_from(list.size).unwrap_or(0).max(list.hits.len()),
        selected: list.selected.and_then(|s| usize::try_from(s).ok()),
        more: list.more,
    };
    let source = submitted.like_source;
    let offset = window.offset;
    let rank = |hit: &Hit| {
        let at = list
            .hits
            .iter()
            .position(|h| std::ptr::eq(h, hit))
            .unwrap_or(0);
        offset + at + 1
    };
    let response = Table::new("search-hits", columns)
        .height(Height::Fixed(table_height))
        .show_copyable(
            ui,
            &window,
            |ui, hit: &Hit, column, _| {
                // The gap is column 3; without a sort, the matches follow it.
                let at = column + usize::from(!sorted && column >= 4);
                match at {
                    0 => {
                        theme::label(ui, num(tr, rank(hit)), 12.0, c().faint_fg, false);
                    }
                    1 => {
                        theme::label(ui, num(tr, hit.doc_id), 13.0, c().fg, false);
                    }
                    2 => {
                        theme::label(ui, score_text(&hit.score), 12.0, c().muted_fg, false);
                    }
                    3 => {}
                    4 => {
                        theme::truncated(ui, sort_text(hit), 12.0, c().fg, false);
                    }
                    _ => {
                        let mine = source == Some(hit.doc_id);
                        ui.add(
                            egui::Label::new(matches_job(hit, mine))
                                .truncate()
                                .selectable(false),
                        );
                    }
                }
            },
            |hit: &Hit| {
                let mut texts = vec![
                    rank(hit).to_string(),
                    hit.doc_id.to_string(),
                    score_text(&hit.score),
                    String::new(),
                ];
                if sorted {
                    texts.push(sort_text(hit));
                }
                texts.push(matches_job(hit, false).text);
                texts
            },
        );
    let right = if list.capped {
        format!("the first {}", num(tr, list.size))
    } else if list.more {
        format!("{} fetched, more at the end", num(tr, list.size))
    } else if let Some(error) = &list.error {
        format!("can't read more: {}", words::text(tr, error))
    } else {
        "all fetched".into()
    };
    caption(
        ui,
        &format!(
            "{} in {} ms",
            words::text(tr, &list.total),
            list.took_millis
        ),
        &right,
    );
    asks_of(SearchList::Hits, &response)
}

fn float(x: &Float64) -> f64 {
    match x {
        Float64::Double(d) => *d,
        Float64::String(_) => f64::NAN,
    }
}

fn score_text(score: &Float32) -> String {
    match score {
        Float32::Float(f) if f.is_finite() => format!("{f:.4}"),
        _ => NONE.into(),
    }
}

/// The values a hit was sorted by, one after the other; `–` for a missing one.
fn sort_text(hit: &Hit) -> String {
    hit.sort_values
        .iter()
        .map(|v| match (&v.number, &v.term) {
            (Some(n), _) => n.clone(),
            (None, Some(term)) => bytes_text(term),
            (None, None) => "–".into(),
        })
        .collect::<Vec<_>>()
        .join(" · ")
}

fn bytes_text(term: &BytesValue) -> String {
    if term.binary {
        format!("0x{}", term.value)
    } else {
        term.value.clone()
    }
}

fn stored_text(value: &StoredValue) -> String {
    let text = if value.binary {
        format!("0x{}", value.value)
    } else {
        value.value.clone()
    };
    if value.full_length.is_some() {
        format!("{text}…")
    } else {
        text
    }
}

/// A hit's matches: the first passage of each highlighted field, its name before it; or, without
/// highlights, its stored fields. The source of a More-Like-This search comes with `◆`.
fn matches_job(hit: &Hit, source: bool) -> LayoutJob {
    let mut job = LayoutJob::default();
    let font = egui::FontId::proportional(12.0);
    let name = egui::TextFormat::simple(font.clone(), c().faint_fg);
    if source {
        job.append("◆ ", 0.0, egui::TextFormat::simple(font.clone(), c().fg));
    }
    if hit.highlights.is_empty() {
        let mut first = true;
        for field in &hit.fields {
            let values: Vec<String> = field.values.iter().map(stored_text).collect();
            job.append(
                &format!("{}{}: ", if first { "" } else { "  " }, field.name),
                0.0,
                name.clone(),
            );
            let text = documents::first_chars(&values.join(", "), CELL_CHARS);
            job.append(
                &one_line(&text),
                0.0,
                egui::TextFormat::simple(font.clone(), c().muted_fg),
            );
            first = false;
        }
    } else {
        for (i, highlight) in hit.highlights.iter().enumerate() {
            let Some(passage) = highlight.passages.first() else {
                continue;
            };
            job.append(
                &format!("{}{}: ", if i == 0 { "" } else { "  " }, highlight.field),
                0.0,
                name.clone(),
            );
            let len = value_len(hit, highlight, passage.value_index);
            marks::append(
                &mut job,
                marks::snippet(&passage.snippet, &passage.spans, len, 12.0, c().muted_fg),
            );
        }
    }
    job.wrap = egui::text::TextWrapping::truncate_at_width(f32::INFINITY);
    job
}

/// A highlighted value's length in bytes, from the hit's stored field, for the `…` after a
/// passage; none if the hit doesn't show the field.
fn value_len(hit: &Hit, highlight: &HitHighlight, index: i32) -> Option<usize> {
    let field = hit.fields.iter().find(|f| f.name == highlight.field)?;
    let value = field.values.get(usize::try_from(index).ok()?)?;
    match value.full_length {
        Some(full) => usize::try_from(full).ok(),
        None => Some(value.value.len()),
    }
}

fn one_line(text: &str) -> String {
    text.replace(['\n', '\r', '\t'], " ")
}

const SCAN_COLUMNS: [Column<'static>; 4] = [
    Column::right("Doc", Width::Fixed(56.0)),
    Column::left("", Width::Fixed(12.0)),
    Column::left("Field", Width::Fixed(110.0)),
    Column::left("Value", Width::Fill(1.0)),
];

fn scan_list(ui: &mut Ui, view: &SearchView, height: f32) -> Vec<Ask> {
    let tr = &crate::words::tr(ui.ctx());
    let Some(scan) = &view.scan else {
        ui.add_space(24.0);
        states::empty_state(
            ui,
            icons::SEARCH,
            "Scan the stored values",
            mode_help(view.mode),
            &[],
        );
        return Vec::new();
    };
    if let Some(error) = &scan.error {
        alert(
            ui,
            Kind::Error,
            "The scan failed",
            &words::text(tr, error),
            &[],
        );
    }
    if scan.hits.is_empty() && !scan.running {
        ui.add_space(24.0);
        let body = format!(
            "{} in {} documents.",
            scan.params.pattern,
            num(tr, scan.scanned_docs)
        );
        states::empty_state(ui, icons::INBOX, "No value matches", &body, &[]);
        return Vec::new();
    }
    let window = Window {
        list: scan.list,
        offset: usize::try_from(scan.offset).unwrap_or(0),
        rows: &scan.hits,
        size: usize::try_from(scan.size).unwrap_or(0).max(scan.hits.len()),
        selected: scan.selected.and_then(|s| usize::try_from(s).ok()),
        more: false,
    };
    let response = Table::new("search-scan", &SCAN_COLUMNS)
        .height(Height::Fixed(height - CAPTION))
        .show_copyable(
            ui,
            &window,
            |ui, hit: &StoredScanHit, column, _| match column {
                0 => {
                    let color = if hit.deleted { c().red } else { c().fg };
                    theme::label(ui, num(tr, hit.doc_id), 13.0, color, false);
                }
                1 => {}
                2 => {
                    let name = if hit.value_index > 0 {
                        format!("{}[{}]", hit.field, hit.value_index)
                    } else {
                        hit.field.clone()
                    };
                    theme::truncated(ui, name, 12.0, c().muted_fg, false);
                }
                _ => {
                    let len = usize::try_from(hit.length).ok();
                    let job = marks::snippet(&hit.snippet, &hit.spans, len, 12.0, c().muted_fg);
                    ui.add(egui::Label::new(job).truncate().selectable(false));
                }
            },
            |hit: &StoredScanHit| {
                vec![
                    hit.doc_id.to_string(),
                    String::new(),
                    hit.field.clone(),
                    hit.snippet.text.clone(),
                ]
            },
        );
    let left = match &scan.result {
        Some(result) => format!(
            "{} values in {} documents in {} ms",
            num(tr, result.matched_values),
            num(tr, result.matched_docs),
            result.took_millis
        ),
        None => format!("{} values so far", num(tr, scan.matched_values)),
    };
    let right = match &scan.result {
        Some(result) if result.hits_truncated => format!("the first {}", num(tr, scan.size)),
        Some(_) => "every document read".into(),
        None if scan.running => String::new(),
        None => "stopped".into(),
    };
    caption(ui, &left, &right);
    asks_of(SearchList::Scan, &response)
}

/// A recall check of a sample: its targets, worst first; of the line's target: the documents it
/// missed.
fn sampled(recall: &SearchRecall) -> bool {
    recall.params.sample.is_some()
}

fn missed(recall: &SearchRecall) -> &[KnnRecallMiss] {
    recall
        .result
        .as_ref()
        .and_then(|r| r.worst.first())
        .map_or(&[], |t| &t.missed[..])
}

const TARGET_COLUMNS: [Column<'static>; 4] = [
    Column::right("Target", Width::Fixed(72.0)),
    Column::right("Recall", Width::Fixed(72.0)),
    Column::left("", Width::Fixed(12.0)),
    Column::left("Missed", Width::Fill(1.0)),
];
const MISS_COLUMNS: [Column<'static>; 4] = [
    Column::right("Rank", Width::Fixed(60.0)),
    Column::right("Doc", Width::Fixed(72.0)),
    Column::left("", Width::Fixed(12.0)),
    Column::left("Exact score", Width::Fill(1.0)),
];

fn recall_list(ui: &mut Ui, view: &SearchView, height: f32) -> Vec<Ask> {
    let tr = &crate::words::tr(ui.ctx());
    let Some(recall) = &view.recall else {
        return Vec::new();
    };
    if let Some(error) = &recall.error {
        alert(
            ui,
            Kind::Error,
            "The recall check failed",
            &words::text(tr, error),
            &[],
        );
        return Vec::new();
    }
    if recall.rows == 0 {
        ui.add_space(24.0);
        if recall.running {
            theme::spinner(ui, 16.0);
        } else if recall.result.is_some() {
            states::empty_state(
                ui,
                icons::CHECK,
                "Nothing missed",
                "The approximate search found every one of the exact nearest documents.",
                &[],
            );
        }
        return Vec::new();
    }
    let selected = usize::try_from(recall.selected).ok();
    let response = if sampled(recall) {
        let targets = recall.result.as_ref().map_or(&[][..], |r| &r.worst[..]);
        let window = Window {
            selected,
            ..Window::whole(targets)
        };
        Table::new("search-recall", &TARGET_COLUMNS)
            .height(Height::Fixed(height - CAPTION))
            .show(
                ui,
                &window,
                |ui, target: &KnnRecallTarget, column, _| match column {
                    0 => {
                        let doc = target.doc_id.map_or_else(|| NONE.into(), |n| num(tr, n));
                        theme::label(ui, doc, 13.0, c().fg, false);
                    }
                    2 => {}
                    1 => {
                        theme::label(
                            ui,
                            format!("{:.2}", float(&target.recall)),
                            12.0,
                            c().muted_fg,
                            false,
                        );
                    }
                    _ => {
                        let text = if target.missed.is_empty() {
                            "–".into()
                        } else {
                            target
                                .missed
                                .iter()
                                .map(|m| format!("#{} doc {}", m.rank, m.doc_id))
                                .collect::<Vec<_>>()
                                .join(", ")
                        };
                        theme::truncated(ui, text, 12.0, c().muted_fg, false);
                    }
                },
            )
    } else {
        let window = Window {
            selected,
            ..Window::whole(missed(recall))
        };
        Table::new("search-recall", &MISS_COLUMNS)
            .height(Height::Fixed(height - CAPTION))
            .show(ui, &window, |ui, miss: &KnnRecallMiss, column, _| {
                match column {
                    0 => theme::label(ui, format!("#{}", miss.rank), 12.0, c().muted_fg, false),
                    1 => theme::label(ui, num(tr, miss.doc_id), 13.0, c().fg, false),
                    2 => return,
                    _ => theme::label(ui, score_text(&miss.score), 12.0, c().muted_fg, false),
                };
            })
    };
    caption(
        ui,
        if sampled(recall) {
            "Worst first; Enter searches a target's nearest"
        } else {
            "Missed by the approximate search; Enter opens one"
        },
        "",
    );
    asks_of(SearchList::Recall, &response)
}

// --- The details ------------------------------------------------------------------------------------

fn section(ui: &mut Ui, title: &str, detail: &str) {
    theme::row(ui, 20.0, |ui| {
        ui.spacing_mut().item_spacing.x = 8.0;
        theme::label(ui, title, 13.0, c().fg, true);
        theme::truncated(ui, detail, 12.0, c().muted_fg, false);
    });
}

fn prop(ui: &mut Ui, label: &str, value: &str) {
    ui.horizontal_top(|ui| {
        ui.spacing_mut().item_spacing.x = 8.0;
        ui.allocate_ui_with_layout(
            egui::vec2(84.0, 16.0),
            Layout::left_to_right(Align::Min),
            |ui| {
                ui.set_width(84.0);
                theme::label(ui, label, 12.0, c().muted_fg, false);
            },
        );
        let response = ui.add(egui::Label::new(theme::text(value, 12.0, c().fg, false)).wrap());
        theme::copy_menu(ui, &response, value.to_owned());
    });
}

/// The selected hit's document: the hit it is, Open and the Go to menu.
fn selected_hit(view: &SearchView) -> Option<(&SearchHitList, &Hit)> {
    let list = view.submitted.as_ref()?.hits.as_ref()?;
    let at = usize::try_from(list.selected? - list.offset).ok()?;
    Some((list, list.hits.get(at)?))
}

fn details_pane(
    ui: &mut Ui,
    view: &SearchView,
    features: &[Feature],
    height: f32,
    open_go_to: bool,
) -> Vec<Ask> {
    let mut asks = Vec::new();
    ScrollArea::vertical()
        .id_salt("search-details")
        .max_height(height)
        .auto_shrink([false, true])
        .show(ui, |ui| {
            ui.spacing_mut().item_spacing.y = 12.0;
            match shown_list(view) {
                SearchList::Scan => scan_details(ui, view, &mut asks),
                SearchList::Recall => recall_details(ui, view),
                SearchList::Hits => hit_details(ui, view, features, open_go_to, &mut asks),
            }
        });
    asks
}

fn hit_details(
    ui: &mut Ui,
    view: &SearchView,
    features: &[Feature],
    open_go_to: bool,
    asks: &mut Vec<Ask>,
) {
    let tr = &crate::words::tr(ui.ctx());
    let Some((list, hit)) = selected_hit(view) else {
        if view.submitted.is_none() {
            section(ui, mode_title(view.mode), "");
            theme::paragraph(ui, mode_help(view.mode), 12.0, c().muted_fg);
            settings_props(ui, view);
        }
        return;
    };
    let rank = list.selected.unwrap_or(0) + 1;
    let words = format!(
        "hit {} of {} · score {}",
        num(tr, rank),
        num(tr, list.size),
        score_text(&hit.score)
    );
    head(ui, view, features, hit.doc_id, &words, open_go_to, asks);
    theme::row(ui, 32.0, |ui| {
        ui.spacing_mut().item_spacing.x = 6.0;
        let can_view = features.contains(&Feature::Highlight) && !hit.highlights.is_empty();
        let viewing = ui
            .add_enabled_ui(can_view, |ui| {
                theme::small_button(ui, "View matches", Variant::Outline)
            })
            .inner
            .on_hover_text("The value of the first passage whole, with every match marked (Ctrl+V)")
            .on_disabled_hover_text("Only a highlighted hit has matches to view.");
        keys::cap(&viewing, "V");
        if viewing.clicked() {
            asks.push(Ask::View);
        }
        if features.contains(&Feature::Explain) {
            let explain = theme::small_button(ui, "Explain", Variant::Outline)
                .on_hover_text("How the hit's score is computed (Ctrl+X)");
            keys::cap(&explain, "X");
            if explain.clicked() {
                asks.push(Ask::Explain);
            }
        }
    });
    if let Some(explain) = view.explain.as_ref().filter(|e| e.doc_id == hit.doc_id) {
        theme::rule(ui);
        let detail = explain
            .explanation
            .as_ref()
            .map(|e| {
                format!(
                    "{} · {}",
                    if e.match_ { "matches" } else { "no match" },
                    e.value
                )
            })
            .unwrap_or_default();
        section(ui, "Explanation", &detail);
        match (&explain.error, &explain.explanation) {
            (Some(error), _) => theme::paragraph(ui, words::text(tr, error), 12.0, c().red),
            (None, Some(explanation)) => explanation_tree(ui, explanation, 0),
            (None, None) => {
                theme::row(ui, 20.0, |ui| {
                    theme::spinner(ui, 13.0);
                    theme::label(ui, "Explaining…", 12.0, c().muted_fg, false);
                });
            }
        }
    }
    if !hit.highlights.is_empty() {
        theme::rule(ui);
        section(
            ui,
            "Highlights",
            &highlights_title(view.highlights).to_lowercase(),
        );
        for highlight in &hit.highlights {
            ui.vertical(|ui| {
                ui.spacing_mut().item_spacing.y = 4.0;
                theme::row(ui, 18.0, |ui| {
                    ui.spacing_mut().item_spacing.x = 8.0;
                    theme::label(ui, &highlight.field, 13.0, c().fg, true);
                    theme::truncated(
                        ui,
                        format!("offsets from {}", offset_source(highlight.offset_source)),
                        12.0,
                        c().muted_fg,
                        false,
                    );
                });
                for passage in &highlight.passages {
                    ui.horizontal_top(|ui| {
                        ui.spacing_mut().item_spacing.x = 8.0;
                        theme::label(
                            ui,
                            format!("[{}]", passage.value_index),
                            12.0,
                            c().faint_fg,
                            false,
                        );
                        let start = usize::try_from(passage.snippet.start).unwrap_or(0);
                        let text = one_line(&passage.snippet.text);
                        let ranges = marks::ranges(&passage.spans, start, text.len());
                        let mut job = marks::job(&text, &ranges, 12.0, c().fg, true);
                        job.wrap.max_width = ui.available_width();
                        ui.add(egui::Label::new(job).wrap().selectable(false));
                    });
                }
            });
        }
        if let Some(h) = view
            .highlighting
            .as_ref()
            .filter(|h| h.doc_id == hit.doc_id)
        {
            let text = match &h.error {
                Some(error) => format!("Can't view the matches: {}", words::text(tr, error)),
                None => format!("Finding every match in {}[{}]…", h.field, h.value_index),
            };
            let color = if h.error.is_some() {
                c().red
            } else {
                c().muted_fg
            };
            theme::paragraph(ui, text, 12.0, color);
        }
    } else if !hit.fields.is_empty() {
        theme::rule(ui);
        section(
            ui,
            "Stored",
            &words::opt(tr, &view.settings.hit_fields_text).unwrap_or_default(),
        );
        for field in &hit.fields {
            let values: Vec<String> = field.values.iter().map(stored_text).collect();
            prop(
                ui,
                &field.name,
                &documents::first_chars(&values.join(", "), 300),
            );
        }
    }
    theme::rule(ui);
    section(ui, "Query", "");
    prop(ui, "Parsed", &list.query);
    prop(ui, "Rewritten", &list.rewritten_query);
    settings_props(ui, view);
    if !list.like_terms.is_empty() {
        theme::rule(ui);
        let detail = match view.submitted.as_ref().and_then(|s| s.like_source) {
            Some(doc) => format!("of document {doc}, best first"),
            None => "of the text, best first".into(),
        };
        section(ui, "Terms", &detail);
        let window = Window::whole(&list.like_terms[..]);
        Table::new("search-like-terms", &LIKE_COLUMNS)
            .static_rows()
            .show(
                ui,
                &window,
                |ui, term: &crate::protocol::LikeTerm, column, _| {
                    match column {
                        0 => theme::truncated(ui, &term.term, 12.0, c().fg, false),
                        1 => theme::truncated(ui, &term.field, 12.0, c().muted_fg, false),
                        2 => theme::label(ui, term.tf.to_string(), 12.0, c().muted_fg, false),
                        3 => theme::label(ui, num(tr, term.doc_freq), 12.0, c().muted_fg, false),
                        _ => theme::label(ui, score_text(&term.score), 12.0, c().muted_fg, false),
                    };
                },
            );
    }
}

const LIKE_COLUMNS: [Column<'static>; 5] = [
    Column::left("Term", Width::Fill(1.0)),
    Column::left("Field", Width::Fixed(70.0)),
    Column::right("tf", Width::Fixed(34.0)),
    Column::right("df", Width::Fixed(48.0)),
    Column::right("Score", Width::Fixed(64.0)),
];

/// The settings that differ from Lucene's defaults, as the view words them.
fn settings_props(ui: &mut Ui, view: &SearchView) {
    let tr = &crate::words::tr(ui.ctx());
    let s = &view.settings;
    if let Some(text) = words::opt(tr, &s.similarity_text) {
        prop(ui, "Similarity", &text);
    }
    if !s.sort_text.is_empty() {
        prop(ui, "Sort", &words::join(tr, &s.sort_text, " · "));
    }
    if let Some(text) = words::opt(tr, &s.hit_fields_text) {
        prop(ui, "Fields", &text);
    }
    if !s.analyzer.is_empty() && !matches!(view.mode, SearchMode::Term | SearchMode::DocValues) {
        prop(ui, "Analyzer", &words::join(tr, &s.analyzer, " · "));
    }
    match view.mode {
        SearchMode::Like | SearchMode::LikeText => {
            prop(ui, "Like", &words::join(tr, &s.like_limits, " · "))
        }
        SearchMode::Classic | SearchMode::Standard | SearchMode::Knn => {
            if !s.parser_changed.is_empty() {
                prop(ui, "Options", &words::join(tr, &s.parser_changed, " · "));
            }
            if view.mode == SearchMode::Standard {
                prop(ui, "Points", &words::join(tr, &s.points, " · "));
            }
        }
        _ => {}
    }
}

/// The hit's document and what leads on from it: Open, and the Go to menu with the hits as the
/// documents' filter, the documents like it and the nearest to it.
fn head(
    ui: &mut Ui,
    view: &SearchView,
    features: &[Feature],
    doc_id: i32,
    words: &str,
    open_go_to: bool,
    asks: &mut Vec<Ask>,
) {
    let tr = &crate::words::tr(ui.ctx());
    ui.vertical(|ui| {
        ui.spacing_mut().item_spacing.y = 4.0;
        theme::row(ui, 32.0, |ui| {
            ui.with_layout(Layout::right_to_left(Align::Center), |ui| {
                ui.spacing_mut().item_spacing.x = 6.0;
                let go = theme::small_button(ui, "Go to", Variant::Ghost);
                keys::cap(&go, "J");
                go_to_menu(ui, view, features, doc_id, &go, open_go_to, asks);
                let can_open = features.contains(&Feature::Documents);
                let open = ui
                    .add_enabled_ui(can_open, |ui| {
                        theme::small_button(ui, "Open", Variant::Outline)
                    })
                    .inner
                    .on_hover_text("The document, with the hit's matches (Enter)")
                    .on_disabled_hover_text("This index's runtime can't read documents.");
                if open.clicked() {
                    asks.push(Ask::Open);
                }
                ui.with_layout(Layout::left_to_right(Align::Center), |ui| {
                    theme::truncated(
                        ui,
                        format!("Document {}", num(tr, doc_id)),
                        16.0,
                        c().fg,
                        true,
                    );
                });
            });
        });
        theme::truncated(ui, words, 12.0, c().muted_fg, false);
    });
}

fn go_to_menu(
    ui: &mut Ui,
    view: &SearchView,
    features: &[Feature],
    doc_id: i32,
    button: &egui::Response,
    open: bool,
    asks: &mut Vec<Ask>,
) {
    if open {
        egui::Popup::open_id(ui.ctx(), egui::Popup::default_response_id(button));
    }
    let filter = features.contains(&Feature::Filter);
    let like = features.contains(&Feature::MoreLikeThis);
    let nearest = view.mode == SearchMode::Knn && view.vector_field.is_some();
    egui::Popup::menu(button).show(|ui| {
        ui.set_min_width(280.0);
        let item = |ui: &mut Ui, label: &str, enabled: bool, why: &str| -> bool {
            ui.add_enabled_ui(enabled, |ui| menu_item(ui, label))
                .inner
                .on_disabled_hover_text(why)
                .clicked()
        };
        let what = if view.mode == SearchMode::Regex {
            "values"
        } else {
            "hits"
        };
        if item(
            ui,
            &format!("The {what} as the documents' filter"),
            filter,
            "This index's runtime can't filter the documents.",
        ) {
            asks.push(Ask::Filter(false));
        }
        if item(
            ui,
            "The same, the deleted documents too",
            filter,
            "This index's runtime can't filter the documents.",
        ) {
            asks.push(Ask::Filter(true));
        }
        if view.mode != SearchMode::Regex {
            if item(
                ui,
                &format!("Documents like {doc_id}"),
                like,
                "This index's runtime has no More-Like-This.",
            ) {
                asks.push(Ask::LikeDoc(doc_id));
            }
            if nearest
                && let Some(field) = &view.vector_field
                && item(ui, &format!("Documents nearest to {doc_id}"), true, "")
            {
                asks.push(Ask::Nearest(field.clone(), doc_id));
            }
        }
    });
}

fn explanation_tree(ui: &mut Ui, explanation: &Explanation, depth: usize) {
    ui.horizontal_top(|ui| {
        ui.add_space(depth as f32 * 14.0);
        ui.spacing_mut().item_spacing.x = 8.0;
        let color = if explanation.match_ {
            c().fg
        } else {
            c().faint_fg
        };
        theme::label(ui, &explanation.value, 12.0, color, true);
        let response = ui.add(
            egui::Label::new(theme::text(
                &explanation.description,
                12.0,
                c().muted_fg,
                false,
            ))
            .wrap(),
        );
        theme::copy_menu(ui, &response, explanation.description.clone());
    });
    for detail in &explanation.details {
        explanation_tree(ui, detail, depth + 1);
    }
}

fn scan_details(ui: &mut Ui, view: &SearchView, asks: &mut Vec<Ask>) {
    let tr = &crate::words::tr(ui.ctx());
    let Some(scan) = &view.scan else {
        section(ui, mode_title(view.mode), "");
        theme::paragraph(ui, mode_help(view.mode), 12.0, c().muted_fg);
        return;
    };
    if let Some(hit) = selected_scan_hit(scan) {
        let words = format!(
            "{}[{}] · {} · {}",
            hit.field,
            hit.value_index,
            documents::size(i64::from(hit.length)),
            if hit.match_count == 1 {
                "1 match".to_owned()
            } else {
                format!("{} matches", num(tr, hit.match_count))
            }
        );
        head(
            ui,
            view,
            &[Feature::Documents, Feature::Filter],
            hit.doc_id,
            &words,
            false,
            asks,
        );
        let viewing = theme::small_button(ui, "View matches", Variant::Outline)
            .on_hover_text("The value whole, with every match marked (Ctrl+V)");
        keys::cap(&viewing, "V");
        if viewing.clicked() {
            asks.push(Ask::View);
        }
        theme::rule(ui);
        section(ui, "Match", "");
        let start = usize::try_from(hit.snippet.start).unwrap_or(0);
        let text = one_line(&hit.snippet.text);
        let ranges = marks::ranges(&hit.spans, start, text.len());
        let mut job = marks::job(&text, &ranges, 12.0, c().fg, true);
        job.wrap.max_width = ui.available_width();
        ui.add(egui::Label::new(job).wrap().selectable(false));
    }
    theme::rule(ui);
    section(ui, "Scan", &scan.params.pattern);
    prop(
        ui,
        "Read",
        &format!("{} documents", num(tr, scan.scanned_docs)),
    );
    if let Some(result) = &scan.result {
        prop(
            ui,
            "Matched",
            &format!(
                "{} documents, {} values",
                num(tr, result.matched_docs),
                num(tr, result.matched_values)
            ),
        );
        prop(ui, "Took", &format!("{} ms", num(tr, result.took_millis)));
        if result.timed_out_values > 0 {
            prop(
                ui,
                "Timed out",
                &format!(
                    "{} values, too slow to match",
                    num(tr, result.timed_out_values)
                ),
            );
        }
    }
    prop(
        ui,
        "Fields",
        &words::opt(tr, &view.settings.hit_fields_text).unwrap_or_else(|| "all".into()),
    );
}

fn selected_scan_hit(scan: &SearchScan) -> Option<&StoredScanHit> {
    let at = usize::try_from(scan.selected? - scan.offset).ok()?;
    scan.hits.get(at)
}

fn recall_details(ui: &mut Ui, view: &SearchView) {
    let tr = &crate::words::tr(ui.ctx());
    let Some(recall) = &view.recall else {
        return;
    };
    let k = recall.params.query.k.unwrap_or(view.k);
    let what = match recall.params.sample {
        Some(n) => format!("k {k} · {n} targets"),
        None => format!("k {k} · the line's target"),
    };
    section(ui, "Recall check", &what);
    if recall.running {
        theme::row(ui, 20.0, |ui| {
            ui.spacing_mut().item_spacing.x = 8.0;
            theme::spinner(ui, 13.0);
            let done = match recall.params.sample {
                Some(n) => format!("{} of {} targets", num(tr, recall.checked), num(tr, n)),
                None => "checking…".into(),
            };
            theme::label(ui, done, 12.0, c().muted_fg, false);
        });
        return;
    }
    let Some(result) = &recall.result else {
        theme::paragraph(ui, "Stopped.", 12.0, c().muted_fg);
        return;
    };
    let mean = float(&result.mean_recall);
    let min = float(&result.min_recall);
    if sampled(recall) {
        prop(ui, "Recall", &format!("{mean:.3} mean, {min:.2} lowest"));
        prop(
            ui,
            "Perfect",
            &format!(
                "{} of {} targets",
                num(tr, result.perfect_targets),
                num(tr, result.targets)
            ),
        );
    } else {
        let words = match missed(recall).len() {
            0 => "none of the exact nearest missed".to_owned(),
            1 => "1 of the exact nearest missed".to_owned(),
            n => format!("{} of the exact nearest missed", num(tr, n)),
        };
        prop(ui, "Recall", &format!("{mean:.3} · {words}"));
    }
    if let (Some(mean), Some(max)) = (&result.mean_score_drift, &result.max_score_drift) {
        prop(
            ui,
            "Score drift",
            &format!("{:.4} mean, {:.4} most", float(mean), float(max)),
        );
    }
    theme::paragraph(
        ui,
        "It compares the approximate search, through the graph, with the exact one, which scores \
         every document.",
        12.0,
        c().muted_fg,
    );
}

#[cfg(test)]
mod tests;
