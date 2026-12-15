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

use egui::{Align, Id, Key, Layout, Modifiers, ScrollArea, Ui, text::LayoutJob};

use crate::{
    format::{NONE, num},
    i18n::{Arg, Tr},
    list_sort, marks,
    methods::{
        CancelSearch, CheckSearchRecall, ExplainSearchDocument, ExplainSearchHit,
        FilterSearchDocuments, MarkSearch, OpenSearchRow, OrderSearch, PinSearchExplain,
        RestoreSearch, ReverseSearchSort, ScrollSearch, SearchDocValues,
        SearchLike as SearchLikeOf, SearchNearest, SearchTerm, SelectSearchRow, SetSearchField,
        SetSearchHitFields, SetSearchLike, SetSearchMode, SetSearchOptions, SetSearchParser,
        SetSearchScoring, SetSearchStoredFields, StartSearchScreen, StepSearchHit, SubmitSearch,
        UnpinSearchExplain, ViewSearchHit,
    },
    protocol::{
        BytesValue, DocValuesNumber, Explanation, Feature, Float32, Float64, Hit, HitHighlight,
        IndexField, KnnRecallMiss, KnnRecallTarget, ListColumn, OffsetSource, OpenIndexResult,
        QueryOperator, SearchComparison, SearchDocParams, SearchDocValuesParams, SearchExplain,
        SearchFieldParams, SearchFilterParams, SearchHandOffKind, SearchHighlights, SearchHint,
        SearchHintJump, SearchHintKind, SearchHitFieldsParams, SearchHitList, SearchLike,
        SearchLikeParams, SearchList, SearchMarkParams, SearchMode, SearchModeParams,
        SearchNearestParams, SearchOptionsParams, SearchOrderParams, SearchParser,
        SearchParserParams, SearchRecall, SearchRowParams, SearchScan, SearchScoring,
        SearchScoringParams, SearchScrollParams, SearchStepParams, SearchStoredFieldsParams,
        SearchSubmitParams, SearchTermParams, SearchView, SearchWhyNot, SessionChanged,
        SessionParams, StartSearchScreenParams, StoredScanHit, StoredValue, TermsRowKind,
    },
    rpc::{Call, Client},
    session::Session,
    widgets::jobs::{Job, job_row},
    words,
};
use leia_widgets::button::{IconButton, Size, menu_item};
use leia_widgets::{
    alert::{Kind, alert},
    bar::{self, Side},
    field::{self, TextField, select},
    icons, keys,
    popover::{FormAnswer, form_row, popover_button, popover_form},
    split, states,
    table::{Column, Height, SortKey, Table, TableResponse, WholeRows, Width, Windowed},
    theme::{self, Variant, c},
};

use super::{HandOff, Nav, documents, terms};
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
    /// A document explained for the search shown (SE-10), from the documents.
    Explain { doc_id: i32 },
}

/// The modes, as the mode select names them.
fn mode_title(tr: &Tr, mode: SearchMode) -> String {
    tr.t(match mode {
        SearchMode::Classic => "gui-search-mode-classic",
        SearchMode::Standard => "gui-search-mode-standard",
        SearchMode::Term => "common-column-term",
        SearchMode::DocValues => "common-column-doc-values",
        SearchMode::Knn => "gui-search-mode-knn",
        SearchMode::Like => "gui-search-mode-like",
        SearchMode::LikeText => "gui-search-mode-like-text",
        SearchMode::Regex => "gui-search-mode-regex",
    })
}

/// What the line takes in each mode, as its hint says; the examples are Lucene's syntax, which no
/// language changes.
fn line_hint(tr: &Tr, mode: SearchMode) -> String {
    let (key, example) = match mode {
        SearchMode::Classic => (
            "gui-search-hint-classic",
            r#"fox  title:fox  +fox -dog  "quick fox"~2  qu*"#, // not words: query syntax
        ),
        SearchMode::Standard => (
            "gui-search-hint-standard",
            "price:[10 TO 20]  quantity>=5", // not words: query syntax
        ),
        SearchMode::Term => ("gui-search-hint-term", ""),
        SearchMode::DocValues => (
            "gui-search-hint-doc-values",
            "42  [10 TO 20]  kit*", // not words: query syntax
        ),
        SearchMode::Knn => ("gui-search-hint-knn", "42  [0.5, -1, 2.25]"),
        SearchMode::Like => ("gui-search-hint-like", ""),
        SearchMode::LikeText => ("gui-search-hint-like-text", ""),
        SearchMode::Regex => (
            "gui-search-hint-regex",
            r"sku\d{4}  (?i)lamp", // not words: a regular expression
        ),
    };
    tr.t_args(key, &[Arg::text("example", example)])
}

/// How a mode reads the line, before the first search.
fn mode_help(tr: &Tr, mode: SearchMode) -> String {
    let (key, example) = match mode {
        SearchMode::Classic => (
            "gui-search-help-classic",
            r#"fox  title:fox  +fox -dog  fox AND (red OR blue)  "quick fox"~2  qu*  f?x  fox~  /f[ao]x/  title:[a TO m]  fox^2"#, // not words: query syntax
        ),
        SearchMode::Standard => (
            "gui-search-help-standard",
            "price:[10 TO 20]  quantity>=5  rating:{2.5 TO *]", // not words: query syntax
        ),
        SearchMode::Term => ("gui-search-help-term", ""),
        SearchMode::DocValues => (
            "gui-search-help-doc-values",
            r#"42   -1 0 1   [10 TO 20]   {0 TO *]   "new york" boston   kit*"#, // not words: query syntax
        ),
        SearchMode::Knn => ("gui-search-help-knn", ""),
        SearchMode::Like => ("gui-search-help-like", ""),
        SearchMode::LikeText => ("gui-search-help-like-text", ""),
        SearchMode::Regex => (
            "gui-search-help-regex",
            r#"sku\d{4}   (?i)lamp   "name":\s*"[^"]*""#, // not words: a regular expression
        ),
    };
    tr.t_args(
        key,
        &[Arg::text("example", example), Arg::key("key", "Esc")],
    )
}

fn highlights_title(tr: &Tr, h: SearchHighlights) -> String {
    tr.t(match h {
        SearchHighlights::QueryFields => "gui-search-highlights-field",
        SearchHighlights::AnyField => "gui-search-highlights-any",
        SearchHighlights::Off => "gui-search-highlights-off",
    })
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

pub fn offset_source(tr: &crate::i18n::Tr, source: OffsetSource) -> String {
    tr.t(match source {
        OffsetSource::Postings => "common-offsets-postings",
        OffsetSource::TermVectors => "common-offsets-term-vector",
        OffsetSource::PostingsWithTermVectors => "common-offsets-postings-and-term-vector",
        OffsetSource::Analysis => "common-offsets-analysis",
        OffsetSource::None => "common-offsets-none",
    })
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
    /// The document id typed into Explain doc… (SE-10), and whether its field is to take the focus,
    /// as Ctrl+Y opened it: once the popup is past its sizing pass, which takes no focus.
    explain_doc: String,
    focus_explain_doc: bool,
    /// Which parts of the explanation shown are open.
    folds: Folds,
    /// Which parts of the pinned explanation are open (SE-14).
    pinned_folds: Folds,
    /// Where a hint why a document doesn't match leads, asked in this frame (SE-15).
    why_out: Option<HandOff>,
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

    /// Whether it shows a search that a document can be explained against (SE-10): one made, not
    /// the regex scan.
    pub fn can_explain(&self) -> bool {
        self.session
            .view()
            .is_some_and(|v| v.submitted.is_some() && v.mode != SearchMode::Regex)
    }

    /// Whether the first view is still to come.
    pub fn waiting(&self) -> bool {
        self.session.view().is_none() && self.session.error.is_none()
    }

    /// Whether a call is in flight or leia works for the view.
    pub fn busy(&self) -> bool {
        self.session.busy() || self.pending.is_some() || self.session.view().is_some_and(|v| v.busy)
    }

    /// Where a hint why the explained document doesn't match leads, asked once (SE-15): a term on the
    /// terms, or the document's field on the documents.
    pub fn take_why(&mut self) -> Option<HandOff> {
        self.why_out.take()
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
            Show::Explain { doc_id } => {
                client.call::<ExplainSearchDocument>(SearchDocParams { session, doc_id })
            }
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
            Ask::Order(list, by, descending) => {
                self.call::<OrderSearch>(client, |session| SearchOrderParams {
                    session,
                    list,
                    by,
                    descending,
                });
            }
            Ask::Open => self.call::<OpenSearchRow>(client, |session| SessionParams { session }),
            Ask::Explain => {
                self.call::<ExplainSearchHit>(client, |session| SessionParams { session });
            }
            Ask::Pin => self.call::<PinSearchExplain>(client, |session| SessionParams { session }),
            Ask::Unpin => {
                self.call::<UnpinSearchExplain>(client, |session| SessionParams { session });
            }
            Ask::ExplainDoc(doc_id) => {
                self.call::<ExplainSearchDocument>(client, |session| SearchDocParams {
                    session,
                    doc_id,
                });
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
            Ask::WhyTerm(field, term) => {
                self.why_out = Some(HandOff::Terms(terms::Show {
                    field,
                    kind: TermsRowKind::Terms,
                    term: Some(BytesValue {
                        value: term,
                        binary: false,
                    }),
                    node: None,
                }));
            }
            Ask::WhyField(doc_id, field) => {
                self.why_out = Some(HandOff::Documents(documents::Show::Field { doc_id, field }));
            }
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
            theme::page_header(ui, &Nav::Search.title(tr), &tr.t("gui-search-description"));
            if let Some(error) = &self.session.error {
                alert(
                    ui,
                    Kind::Error,
                    &tr.t("gui-search-not-started"),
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

        theme::page_header(ui, &Nav::Search.title(tr), &subtitle(tr, &view, opened));
        if let Some(error) = &self.session.error {
            alert(
                ui,
                Kind::Error,
                &tr.t("gui-error-didnt-work"),
                &error.text(tr),
                &[],
            );
        }
        let line = self.query_bar(ui, &view, &mut asks);
        self.options_bar(ui, &view, features, &mut asks);
        if let Some(error) = words::opt(tr, &view.line_error) {
            theme::row(ui, 18.0, |ui| {
                ui.spacing_mut().item_spacing.x = 6.0;
                theme::icon(ui, icons::ALERT_CIRCLE, 13.0, c().red);
                theme::truncated(ui, &error, 12.0, c().red, false);
            });
        }
        if let Some(job) = running_job(tr, &view)
            && job_row(ui, &job, &[(&tr.t("gui-action-cancel"), Variant::Ghost)]).is_some()
        {
            asks.push(Ask::Cancel);
        }

        let height = if theme::compact(ui) {
            STACKED_HEIGHT
        } else {
            theme::room_below(ui, MIN_HEIGHT)
        };
        let open_go_to = std::mem::take(&mut self.open_go_to);
        self.folds.sync(view.explain.as_ref());
        self.pinned_folds.sync(view.pinned.as_ref());
        let folds = Trees {
            shown: &mut self.folds,
            pinned: &mut self.pinned_folds,
        };
        let (list, details) = split::split(
            ui,
            "search", // not words: the split's id
            ui.available_width() - details_width(&view, ui.available_width()) - 49.0,
            MIN_SIDE,
            |ui| list_pane(ui, &view, height),
            |ui| details_pane(ui, &view, features, height, open_go_to, folds),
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
        let tr = &crate::words::tr(ui.ctx());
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
            let search = Nav::Search.title(tr);
            let width =
                ui.available_width() - leia_widgets::button::Button::new(&search).width(ui) - 10.0;
            let hint = line_hint(tr, view.mode);
            let response = TextField::new("search-line", &mut self.line)
                .hint(&hint)
                .lead(icons::SEARCH)
                .error(view.line_error.is_some())
                .width(width.max(120.0))
                .show(ui);
            keys::cap(&response, "F");
            if response.lost_focus() && ui.input(|i| i.key_pressed(Key::Enter)) {
                asks.push(Ask::Submit);
            }
            line = Some(response);
            if theme::button(ui, &search, Variant::Primary).clicked() {
                asks.push(Ask::Submit);
            }
        });
        if view.mode == SearchMode::Knn {
            theme::row(ui, 34.0, |ui| {
                ui.spacing_mut().item_spacing.x = 10.0;
                theme::label(ui, tr.t("common-feature-filter"), 12.0, c().muted_fg, false);
                ui.with_layout(Layout::right_to_left(Align::Center), |ui| {
                    ui.spacing_mut().item_spacing.x = 10.0;
                    let exact = theme::switch(ui, view.knn_exact);
                    keys::cap(&exact, "E");
                    if exact.clicked() {
                        let on = !view.knn_exact;
                        asks.push(Ask::Options(Box::new(move |p| p.knn_exact = on)));
                    }
                    theme::label(ui, tr.t("gui-search-exact"), 12.0, c().muted_fg, false);
                    let k = TextField::new("search-k", &mut self.k).width(64.0).show(ui);
                    if k.lost_focus() && ui.input(|i| i.key_pressed(Key::Enter)) {
                        asks.push(Ask::Submit);
                    }
                    theme::label(ui, "k", 12.0, c().muted_fg, false);
                    let example = tr.t_args(
                        "gui-search-knn-filter",
                        &[Arg::text("example", "category:kitchen")], // not words: query syntax
                    );
                    let filter = TextField::new("search-knn-filter", &mut self.knn_filter)
                        .hint(&example)
                        .show(ui);
                    if filter.lost_focus() && ui.input(|i| i.key_pressed(Key::Enter)) {
                        asks.push(Ask::Submit);
                    }
                });
            });
        }
        line.expect("the line is drawn")
    }

    /// The mode's toggles at the left, its settings' popovers at the right, on a row of their own
    /// each where they don't fit side by side.
    fn options_bar(
        &mut self,
        ui: &mut Ui,
        view: &SearchView,
        features: &[Feature],
        asks: &mut Vec<Ask>,
    ) {
        let tr = &crate::words::tr(ui.ctx());
        let open = self.open_form.take();
        bar::two_sided(ui, Id::unique("search-options"), 34.0, |ui, side, items| {
            if side == Side::Left {
                ui.spacing_mut().item_spacing.x = 10.0;
                toggles(ui, items, view, asks);
                return;
            }
            ui.spacing_mut().item_spacing.x = 8.0;
            for form in forms_of(view).into_iter().rev() {
                items.add(ui, |ui| {
                    self.popover(ui, view, form, open == Some(form), asks)
                });
            }
            if features.contains(&Feature::Explain) && view.mode != SearchMode::Regex {
                items.add(ui, |ui| self.explain_doc_popover(ui, view, asks));
            }
            if view.mode == SearchMode::Knn {
                let enabled =
                    view.running.is_none() && view.recall.as_ref().is_none_or(|r| !r.running);
                let recall = items.add(ui, |ui| {
                    ui.add_enabled_ui(enabled, |ui| {
                        theme::small_button(ui, &tr.t("gui-search-check-recall"), Variant::Outline)
                    })
                    .inner
                });
                let recall = recall.on_hover_text(
                    tr.t_args("gui-search-check-recall-tip", &[Arg::key("key", "Ctrl+K")]),
                );
                keys::cap(&recall, "K");
                if recall.clicked() {
                    asks.push(Ask::Recall);
                }
            }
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
        let regex = view.mode == SearchMode::Regex;
        let (label, key, title, description) = match form {
            Form::Parser => (
                tr.t("gui-search-parser"),
                "P",
                "gui-search-parser",
                if view.mode == SearchMode::Knn {
                    "gui-search-parser-filter"
                } else {
                    "gui-search-parser-line"
                },
            ),
            Form::Like => (
                words::join(tr, &view.settings.like_limits, " · "),
                "P",
                "common-feature-more-like-this",
                "gui-search-like-body",
            ),
            Form::Scoring => (
                scoring_label(tr, view),
                "S",
                "common-search-scoring",
                "gui-search-scoring-body",
            ),
            Form::Fields => (
                fields_label(tr, view),
                "H",
                if regex {
                    "gui-search-fields-scan"
                } else {
                    "common-search-fields-per-hit"
                },
                if regex {
                    "gui-search-fields-scan-body"
                } else {
                    "gui-search-fields-per-hit-body"
                },
            ),
        };
        let (title, description) = (tr.t(title), tr.t(description));
        let button = popover_button(ui, &label);
        keys::cap(&button, key);
        let id = egui::Popup::default_response_id(&button);
        // A click opens the form too: `popover_form` toggles the popup on it, so it must be drawn
        // in the frame of the click, not only once the popup is open (which then it never was).
        let is_open = open || button.clicked() || egui::Popup::is_id_open(ui.ctx(), id);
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
        let answer = popover_form(ui, &button, &title, &description, width, open, |ui| {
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

    /// Explain doc…: a document id, a hit or not, explained for the search shown (SE-10); enabled
    /// once a search was made. Enter in its field explains too.
    fn explain_doc_popover(&mut self, ui: &mut Ui, view: &SearchView, asks: &mut Vec<Ask>) {
        let tr = &crate::words::tr(ui.ctx());
        // Ctrl+Y, read before the popover draws, so that it opens with the focus in its field.
        let open = view.submitted.is_some()
            && self.draft.is_none()
            && !keys::typing(ui.ctx())
            && ui.input_mut(|i| i.consume_key(Modifiers::CTRL, Key::Y));
        self.focus_explain_doc |= open;
        let button = ui
            .add_enabled_ui(view.submitted.is_some(), |ui| {
                popover_button(ui, &tr.t("gui-search-explain-doc"))
            })
            .inner
            .on_hover_text(tr.t_args("gui-search-explain-doc-tip", &[Arg::key("key", "Ctrl+Y")]))
            .on_disabled_hover_text(tr.t("gui-search-explain-doc-first"));
        keys::cap(&button, "Y");
        let doc_id = parse_doc_id(&self.explain_doc, view.max_doc);
        let mut entered = false;
        let answer = popover_form(
            ui,
            &button,
            &tr.t("gui-search-explain-doc-title"),
            &tr.t("gui-search-explain-doc-body"),
            360.0,
            open,
            |ui| {
                form_row(ui, &tr.t("common-column-doc"), |ui| {
                    let typed = !self.explain_doc.is_empty();
                    let field = TextField::new("search-explain-doc", &mut self.explain_doc)
                        .width(120.0)
                        .error(typed && doc_id.is_none())
                        .show(ui);
                    // Ctrl+Y: the id is typed at once.
                    if self.focus_explain_doc && !ui.is_sizing_pass() {
                        field.request_focus();
                        self.focus_explain_doc = false;
                    }
                    entered = field.lost_focus() && ui.input(|i| i.key_pressed(Key::Enter));
                });
                if !self.explain_doc.is_empty() && doc_id.is_none() {
                    let last = (view.max_doc - 1).max(0).to_string();
                    theme::paragraph(
                        ui,
                        tr.t_args("gui-search-explain-doc-range", &[Arg::text("last", &last)]),
                        12.0,
                        c().red,
                    );
                }
            },
        );
        let apply = answer == Some(FormAnswer::Apply) || entered;
        if let (true, Some(doc_id)) = (apply, doc_id) {
            asks.push(Ask::ExplainDoc(doc_id));
            if entered {
                egui::Popup::close_id(ui.ctx(), egui::Popup::default_response_id(&button));
            }
        }
    }

    /// The screen's keys, while no field has the keyboard: Ctrl+F the line; Ctrl+M the mode; Ctrl+P
    /// the parser or More-Like-This, Ctrl+S the similarity and sort (with Shift reversed), Ctrl+H
    /// the stored fields per hit; Ctrl+J the hit's Go to; Ctrl+V a hit's value with its matches;
    /// Ctrl+X its explanation (Ctrl+Y, any document's, is the popover's own), Ctrl+Shift+P pins it; Ctrl+K the recall
    /// check, Ctrl+E exact; Ctrl+A AND or OR; Ctrl+I the regex's case; Ctrl+N the doc values'
    /// numbers or hex; Esc stops what runs.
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
        } else if pressed(shift, Key::P) {
            // Before Ctrl+P, which would take it too (SE-14).
            if features.contains(&Feature::Explain) && pin_state(view).is_some() {
                asks.push(Ask::Pin);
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

/// The regex scan's list column of each of its table's columns, which leia sorts by (ADR 0170).
const SCAN_COLUMNS: [Option<ListColumn>; 4] = [
    Some(ListColumn::Doc),
    None,
    Some(ListColumn::Field),
    Some(ListColumn::Value),
];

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
    /// Sorts a list by a column, or back to its own order (ADR 0170).
    Order(SearchList, Option<ListColumn>, bool),
    Open,
    Explain,
    /// Explains any document for the search shown (SE-10).
    ExplainDoc(i32),
    /// Pins the shown explanation for comparison, or unpins it (SE-14).
    Pin,
    Unpin,
    View,
    Recall,
    Filter(bool),
    Cancel,
    LikeDoc(i32),
    Nearest(String, i32),
    /// A hint's term on the terms (SE-15): its field and the term.
    WhyTerm(String, String),
    /// A hint's field of the explained document on the documents (SE-15).
    WhyField(i32, String),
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
    let tr = &crate::words::tr(ui.ctx());
    let names: Vec<String> = view.modes.iter().map(|m| mode_title(tr, *m)).collect();
    let titles: Vec<&str> = names.iter().map(String::as_str).collect();
    let width = if view.mode == SearchMode::Regex {
        220.0
    } else {
        170.0
    };
    let shown = mode_title(tr, view.mode);
    if let Some(i) = select(ui, "search-mode", width, &shown, &titles) {
        asks.push(Ask::Mode(view.modes[i]));
    }
    let (label, fields, field) = mode_fields(tr, view);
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
        None if view.mode == SearchMode::Regex => tr.t("gui-search-all-fields"),
        None => crate::format::counted(
            tr,
            "gui-search-fields-per-hit-count",
            view.settings.hit_fields.len(),
        ),
    }
}

/// The field select of a mode: its label, the fields to choose from and the one chosen; none for the
/// modes without one.
fn mode_fields(tr: &Tr, view: &SearchView) -> (String, Vec<String>, Option<String>) {
    let names = |fields: &[IndexField]| fields.iter().map(|f| f.name.clone()).collect();
    match view.mode {
        SearchMode::Classic | SearchMode::Standard => (
            tr.t("gui-search-default-field"),
            view.fields.clone(),
            view.field.clone(),
        ),
        SearchMode::Term => (
            tr.t("common-column-field"),
            view.fields.clone(),
            view.field.clone(),
        ),
        SearchMode::DocValues => (
            tr.t("common-column-field"),
            names(&view.doc_values_fields),
            view.doc_values_field.clone(),
        ),
        SearchMode::Knn => (
            tr.t("common-column-field"),
            names(&view.vector_fields),
            view.vector_field.clone(),
        ),
        SearchMode::Like | SearchMode::LikeText | SearchMode::Regex => {
            (String::new(), Vec::new(), None)
        }
    }
}

fn subtitle(tr: &crate::i18n::Tr, view: &SearchView, opened: &OpenIndexResult) -> String {
    let name = std::path::Path::new(&opened.path)
        .file_name()
        .map_or_else(|| opened.path.clone(), |n| n.to_string_lossy().into_owned());
    let mut sub = format!(
        "{name} · {}",
        crate::format::counted(tr, "gui-count-documents", view.max_doc)
    );
    if !view.settings.analyzer.is_empty()
        && !matches!(view.mode, SearchMode::Term | SearchMode::DocValues)
    {
        let analyzer = words::join(tr, &view.settings.analyzer, " · ");
        sub.push_str(" · ");
        sub.push_str(&tr.t_args(
            "gui-search-analyzed-with",
            &[Arg::text("analyzer", analyzer)],
        ));
    }
    sub
}

/// A mode's toggles: the operator, the count, the highlights, the regex's case and deleted
/// documents, the doc values' numbers or hex; each an item of the bar, a label with its control.
fn toggles(ui: &mut Ui, items: &mut bar::Items, view: &SearchView, asks: &mut Vec<Ask>) {
    let tr = &crate::words::tr(ui.ctx());
    let mode = view.mode;
    if has_operator(mode) {
        let active = usize::from(view.operator == QueryOperator::And);
        if let Some(i) = items.add(ui, |ui| theme::segmented(ui, &["OR", "AND"], active)) // not words: Lucene's operators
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
    let switch = |ui: &mut Ui, items: &mut bar::Items, label: &str, on: bool| -> bool {
        items.add(ui, |ui| {
            let clicked = theme::switch(ui, on).clicked();
            theme::label(ui, label, 12.0, c().muted_fg, false);
            clicked
        })
    };
    match mode {
        SearchMode::Regex => {
            if switch(
                ui,
                items,
                &tr.t("gui-search-ignore-case"),
                view.case_insensitive,
            ) {
                let on = !view.case_insensitive;
                asks.push(Ask::Options(Box::new(move |p| p.case_insensitive = on)));
            }
            if switch(
                ui,
                items,
                &tr.t("gui-search-deleted-too"),
                view.include_deleted,
            ) {
                let on = !view.include_deleted;
                asks.push(Ask::Options(Box::new(move |p| p.include_deleted = on)));
            }
            return;
        }
        SearchMode::Knn => return,
        _ => {}
    }
    if switch(ui, items, &tr.t("gui-search-exact-count"), view.exact_count) {
        let on = !view.exact_count;
        asks.push(Ask::Options(Box::new(move |p| p.exact_count = on)));
    }
    if mode == SearchMode::DocValues {
        if view.number_field {
            let names: Vec<String> = NUMBERS
                .iter()
                .map(|n| crate::format::number_title(tr, *n))
                .collect();
            let titles: Vec<&str> = names.iter().map(String::as_str).collect();
            let shown = crate::format::number_title(tr, view.number);
            if let Some(i) = items.add(ui, |ui| select(ui, "search-number", 150.0, &shown, &titles))
            {
                let number = NUMBERS[i];
                asks.push(Ask::Options(Box::new(move |p| p.number = number)));
            }
        } else if switch(ui, items, &tr.t("gui-viewer-hex"), view.hex) {
            let on = !view.hex;
            asks.push(Ask::Options(Box::new(move |p| p.hex = on)));
        }
        return;
    }
    let names: Vec<String> = HIGHLIGHTS
        .iter()
        .map(|h| highlights_title(tr, *h))
        .collect();
    let titles: Vec<&str> = names.iter().map(String::as_str).collect();
    let shown = highlights_title(tr, view.highlights);
    let chosen = items.add(ui, |ui| {
        theme::label(ui, tr.t("gui-search-highlights"), 12.0, c().muted_fg, false);
        select(ui, "search-highlights", 170.0, &shown, &titles)
    });
    if let Some(i) = chosen {
        let highlights = HIGHLIGHTS[i];
        asks.push(Ask::Options(Box::new(move |p| p.highlights = highlights)));
    }
}

/// The search or the scan that runs, with how far it is.
fn running_job(tr: &crate::i18n::Tr, view: &SearchView) -> Option<Job> {
    let max = f64::from(view.max_doc.max(1));
    let fraction = |done: i64| Some((done as f64 / max).clamp(0.0, 1.0) as f32);
    if let Some(running) = &view.running {
        let label = tr.t(if running.more {
            "gui-search-fetching"
        } else {
            "gui-search-searching"
        });
        return Some(Job {
            label,
            fraction: fraction(running.docs_searched),
            detail: crate::format::counted(tr, "gui-search-docs-searched", running.docs_searched),
            place: None,
            failed: false,
            link: None,
            done: false,
        });
    }
    let scan = view.scan.as_ref().filter(|s| s.running)?;
    Some(Job {
        label: tr.t("gui-search-scanning"),
        fraction: fraction(scan.scanned_docs),
        detail: tr.t_args(
            "gui-search-scan-progress",
            &[
                Arg::number("done", scan.scanned_docs),
                Arg::number("count", i64::from(view.max_doc)),
                Arg::number("values", scan.matched_values),
            ],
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

/// What a list's table asked for; `columns` is the list column of each of its columns, which leia
/// sorts by, none for a list whose rows come whole and the table sorts.
fn asks_of(list: SearchList, columns: &[Option<ListColumn>], response: &TableResponse) -> Vec<Ask> {
    let mut asks = Vec::new();
    let row = |r: usize| i32::try_from(r).unwrap_or(i32::MAX);
    if let Some((by, descending)) = response.sort.and_then(|s| list_sort::asked(s, columns)) {
        asks.push(Ask::Order(list, Some(by), descending));
    }
    if response.stop_sorting && !columns.is_empty() {
        asks.push(Ask::Order(list, None, false));
    }
    if let Some(r) = response.load {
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
            &tr.t("gui-search-empty-title"),
            &mode_help(tr, view.mode),
            &[],
        );
        return Vec::new();
    };
    if let Some(error) = &submitted.error {
        alert(
            ui,
            Kind::Error,
            &tr.t("gui-search-failed"),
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
        let body = tr.t_args(
            "gui-search-no-match-body",
            &[
                Arg::text("query", &list.query),
                Arg::text("total", words::text(tr, &list.total)),
                Arg::number("ms", list.took_millis),
            ],
        );
        states::empty_state(ui, icons::INBOX, &tr.t("gui-search-no-match"), &body, &[]);
        return Vec::new();
    }
    let sorted = !view.settings.sort_text.is_empty();
    let titles = [
        tr.t("common-column-doc"),
        tr.t("common-column-score"),
        tr.t("common-column-sorted-by"),
        tr.t("common-column-matches"),
    ];
    // The rank, the document, the score, a gap, then what the hit matched; sorted, its sort values
    // before the matches.
    let mut columns = vec![
        Column::right("#", Width::Fixed(44.0)),
        Column::right(&titles[0], Width::Fixed(56.0)),
        Column::right(&titles[1], Width::Fixed(72.0)),
        Column::spacer(Width::Fixed(16.0)),
    ];
    if sorted {
        columns.push(Column::left(&titles[2], Width::Fixed(120.0)));
    }
    columns.push(Column::left(&titles[3], Width::Fill(1.0)));
    let mut sorts = vec![
        Some(ListColumn::Rank),
        Some(ListColumn::Doc),
        Some(ListColumn::Score),
        None,
    ];
    if sorted {
        sorts.push(Some(ListColumn::SortValues));
    }
    sorts.push(Some(ListColumn::Matches));
    let refused = list_sort::refusal(tr, list.sort.as_ref());
    let mut window = list_sort::windowed(
        Windowed::new(
            list.list,
            usize::try_from(list.offset).unwrap_or(0),
            &list.hits,
            usize::try_from(list.size).unwrap_or(0).max(list.hits.len()),
        )
        .selection(list.selected.and_then(|s| usize::try_from(s).ok()))
        .more(list.more),
        list.sort.as_ref(),
        &sorts,
        refused.as_deref(),
    );
    let source = submitted.like_source;
    let pinned = view.pinned.as_ref().map(|p| p.doc_id);
    let offset = window.offset;
    let rank = |hit: &Hit| {
        let at = list
            .hits
            .iter()
            .position(|h| std::ptr::eq(h, hit))
            .unwrap_or(0);
        // Sorted, each hit's rank in the search; else its place.
        list.ranks
            .get(at)
            .and_then(|r| usize::try_from(*r).ok())
            .unwrap_or(offset + at + 1)
    };
    let mut response = TableResponse::default();
    Table::new("search-hits", &columns)
        .height(Height::Fixed(table_height))
        .show_copyable(
            ui,
            &mut window,
            &mut response,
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
                    3 => {
                        if pinned == Some(hit.doc_id) {
                            theme::icon(ui, icons::PIN, 11.0, c().fg)
                                .on_hover_text(tr.t("gui-search-pinned-tip"));
                        }
                    }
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
    let size = [Arg::number("count", i64::from(list.size))];
    let right = if list.capped {
        tr.t_args("gui-search-first", &size)
    } else if list.more {
        tr.t_args("gui-search-fetched-more", &size)
    } else if let Some(error) = &list.error {
        tr.t_args(
            "gui-search-cannot-read-more",
            &[Arg::text("error", words::text(tr, error))],
        )
    } else {
        tr.t("gui-search-all-fetched")
    };
    caption(
        ui,
        &tr.t_args(
            "common-search-total-in",
            &[
                Arg::text("total", words::text(tr, &list.total)),
                Arg::number("ms", list.took_millis),
            ],
        ),
        &right,
    );
    asks_of(SearchList::Hits, &sorts, &response)
}

fn float(x: &Float64) -> f64 {
    match x {
        Float64::Double(d) => *d,
        Float64::String(_) => f64::NAN,
    }
}

/// A score as a number to sort by: NaN as such, which sorts last.
fn score_f32(score: &Float32) -> f32 {
    match score {
        Float32::Float(f) => *f,
        Float32::String(crate::protocol::Float32String::Infinity) => f32::INFINITY,
        Float32::String(crate::protocol::Float32String::XInfinity) => f32::NEG_INFINITY,
        Float32::String(crate::protocol::Float32String::NaN) => f32::NAN,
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

fn scan_list(ui: &mut Ui, view: &SearchView, height: f32) -> Vec<Ask> {
    let tr = &crate::words::tr(ui.ctx());
    let Some(scan) = &view.scan else {
        ui.add_space(24.0);
        states::empty_state(
            ui,
            icons::SEARCH,
            &tr.t("gui-search-scan-empty"),
            &mode_help(tr, view.mode),
            &[],
        );
        return Vec::new();
    };
    if let Some(error) = &scan.error {
        alert(
            ui,
            Kind::Error,
            &tr.t("gui-search-scan-failed"),
            &words::text(tr, error),
            &[],
        );
    }
    if scan.hits.is_empty() && !scan.running {
        ui.add_space(24.0);
        let body = tr.t_args(
            "gui-search-no-value-body",
            &[
                Arg::text("pattern", &scan.params.pattern),
                Arg::number("count", scan.scanned_docs),
            ],
        );
        states::empty_state(ui, icons::INBOX, &tr.t("gui-search-no-value"), &body, &[]);
        return Vec::new();
    }
    let window = Windowed::new(
        scan.list,
        usize::try_from(scan.offset).unwrap_or(0),
        &scan.hits,
        usize::try_from(scan.size).unwrap_or(0).max(scan.hits.len()),
    )
    .selection(scan.selected.and_then(|s| usize::try_from(s).ok()));
    let refused = list_sort::refusal(tr, scan.sort.as_ref());
    let mut window = list_sort::windowed(
        window,
        scan.sort.as_ref(),
        &SCAN_COLUMNS,
        refused.as_deref(),
    );
    let titles = [
        tr.t("common-column-doc"),
        tr.t("common-column-field"),
        tr.t("common-column-value"),
    ];
    let columns = [
        Column::right(&titles[0], Width::Fixed(56.0)),
        Column::spacer(Width::Fixed(12.0)),
        Column::left(&titles[1], Width::Fixed(110.0)),
        Column::left(&titles[2], Width::Fill(1.0)),
    ];
    let mut response = TableResponse::default();
    Table::new("search-scan", &columns)
        .height(Height::Fixed(height - CAPTION))
        .show_copyable(
            ui,
            &mut window,
            &mut response,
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
        Some(result) => tr.t_args(
            "gui-search-scan-done",
            &[
                Arg::number("values", result.matched_values),
                Arg::number("docs", i64::from(result.matched_docs)),
                Arg::number("ms", result.took_millis),
            ],
        ),
        None => tr.t_args(
            "gui-search-values-so-far",
            &[Arg::number("count", scan.matched_values)],
        ),
    };
    let right = match &scan.result {
        Some(result) if result.hits_truncated => tr.t_args(
            "gui-search-first",
            &[Arg::number("count", i64::from(scan.size))],
        ),
        Some(_) => tr.t("gui-search-all-read"),
        None if scan.running => String::new(),
        None => tr.t("common-search-stopped"),
    };
    caption(ui, &left, &right);
    asks_of(SearchList::Scan, &SCAN_COLUMNS, &response)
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

fn recall_list(ui: &mut Ui, view: &SearchView, height: f32) -> Vec<Ask> {
    let tr = &crate::words::tr(ui.ctx());
    let Some(recall) = &view.recall else {
        return Vec::new();
    };
    if let Some(error) = &recall.error {
        alert(
            ui,
            Kind::Error,
            &tr.t("gui-search-recall-failed"),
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
                &tr.t("gui-search-nothing-missed"),
                &tr.t("common-search-nothing-missed"),
                &[],
            );
        }
        return Vec::new();
    }
    let selected = usize::try_from(recall.selected).ok();
    let mut response = TableResponse::default();
    if sampled(recall) {
        let targets = recall.result.as_ref().map_or(&[][..], |r| &r.worst[..]);
        // Worst first, as the check found them, unless a title sorts them.
        let mut rows = WholeRows::new(targets, |target: &KnnRecallTarget, column| match column {
            0 => SortKey::opt_int(target.doc_id),
            1 => SortKey::float(float(&target.recall)),
            _ => SortKey::int(target.missed.len()),
        })
        .selection(selected);
        let titles = [
            tr.t("gui-search-column-target"),
            tr.t("common-column-recall"),
            tr.t("common-column-missed"),
        ];
        let columns = [
            Column::right(&titles[0], Width::Fixed(72.0)),
            Column::right(&titles[1], Width::Fixed(72.0)),
            Column::spacer(Width::Fixed(12.0)),
            Column::left(&titles[2], Width::Fill(1.0)),
        ];
        Table::new("search-recall", &columns)
            .height(Height::Fixed(height - CAPTION))
            .show(
                ui,
                &mut rows,
                &mut response,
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
                                .map(|m| {
                                    tr.t_args(
                                        "common-search-missed-doc",
                                        &[
                                            Arg::text("rank", m.rank.to_string()),
                                            Arg::text("doc", m.doc_id.to_string()),
                                        ],
                                    )
                                })
                                .collect::<Vec<_>>()
                                .join(", ")
                        };
                        theme::truncated(ui, text, 12.0, c().muted_fg, false);
                    }
                },
            );
    } else {
        // By rank, unless a title sorts them.
        let mut rows = WholeRows::new(
            missed(recall),
            |miss: &KnnRecallMiss, column| match column {
                0 => SortKey::int(miss.rank),
                1 => SortKey::int(miss.doc_id),
                _ => SortKey::float(f64::from(score_f32(&miss.score))),
            },
        )
        .selection(selected);
        let titles = [
            tr.t("common-column-rank"),
            tr.t("common-column-doc"),
            tr.t("common-column-exact-score"),
        ];
        let columns = [
            Column::right(&titles[0], Width::Fixed(60.0)),
            Column::right(&titles[1], Width::Fixed(72.0)),
            Column::spacer(Width::Fixed(12.0)),
            Column::left(&titles[2], Width::Fill(1.0)),
        ];
        Table::new("search-recall", &columns)
            .height(Height::Fixed(height - CAPTION))
            .show(
                ui,
                &mut rows,
                &mut response,
                |ui, miss: &KnnRecallMiss, column, _| {
                    match column {
                        0 => theme::label(ui, format!("#{}", miss.rank), 12.0, c().muted_fg, false),
                        1 => theme::label(ui, num(tr, miss.doc_id), 13.0, c().fg, false),
                        2 => return,
                        _ => theme::label(ui, score_text(&miss.score), 12.0, c().muted_fg, false),
                    };
                },
            );
    }
    let key = if sampled(recall) {
        "gui-search-recall-worst"
    } else {
        "gui-search-recall-missed"
    };
    caption(ui, &tr.t_args(key, &[Arg::key("key", "Enter")]), "");
    asks_of(SearchList::Recall, &[], &response)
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

/// A document's id as Explain doc… takes it: digits, below `max_doc`.
fn parse_doc_id(text: &str, max_doc: i32) -> Option<i32> {
    let text = text.trim();
    if text.is_empty() || !text.bytes().all(|b| b.is_ascii_digit()) {
        return None;
    }
    text.parse::<i32>().ok().filter(|id| *id < max_doc)
}

/// The explanation of a document asked for by its id (SE-10), unless it is the selected hit's,
/// which the hit's details show.
fn asked_explanation(view: &SearchView) -> Option<&SearchExplain> {
    let explain = view.explain.as_ref().filter(|e| e.asked)?;
    let selected = selected_hit(view).map(|(_, hit)| hit.doc_id);
    (selected != Some(explain.doc_id)).then_some(explain)
}

/// A document asked for by its id: whether it is a hit, doesn't match or matches beyond the hits
/// fetched, then its explanation.
fn asked_details(
    ui: &mut Ui,
    view: &SearchView,
    features: &[Feature],
    explain: &SearchExplain,
    folds: Trees<'_>,
    asks: &mut Vec<Ask>,
) {
    let tr = &crate::words::tr(ui.ctx());
    let doc = explain.doc_id.to_string();
    section(
        ui,
        &tr.t_args("gui-search-explain-doc-head", &[Arg::text("doc", &doc)]),
        "",
    );
    if let Some(explanation) = &explain.explanation {
        let outcome = match explain.rank {
            Some(rank) => tr.t_args(
                "common-search-explain-hit",
                &[Arg::number("rank", i64::from(rank))],
            ),
            None if explanation.match_ => tr.t("common-search-explain-beyond"),
            None => tr.t("common-search-explain-no-match"),
        };
        theme::paragraph(ui, outcome, 13.0, c().fg);
    }
    theme::rule(ui);
    explained(ui, view, features, explain, folds, asks);
}

/// An explanation's section: whether it matches and its value, with Expand all and Collapse all
/// where it has parts, then its tree, its error or that it runs.
fn explanation_section(
    ui: &mut Ui,
    explain: &SearchExplain,
    folds: &mut Folds,
    pin: Option<bool>,
    asks: &mut Vec<Ask>,
) {
    let tr = &crate::words::tr(ui.ctx());
    let mut detail = explain
        .explanation
        .as_ref()
        .map(|e| {
            format!(
                "{} · {}",
                tr.t(if e.match_ {
                    "gui-search-matches"
                } else {
                    "gui-search-matches-not"
                }),
                e.value
            )
        })
        .unwrap_or_default();
    if pin == Some(true) {
        detail.push_str(" · ");
        detail.push_str(&tr.t("gui-search-pinned"));
    }
    let foldable = explain
        .explanation
        .as_ref()
        .filter(|e| explain.error.is_none() && !e.details.is_empty());
    let Some(explanation) = foldable else {
        theme::row(ui, Size::Compact.height(), |ui| {
            ui.spacing_mut().item_spacing.x = 8.0;
            theme::label(ui, tr.t("gui-search-explanation"), 13.0, c().fg, true);
            theme::truncated(ui, &detail, 12.0, c().muted_fg, false);
            if let Some(pinned) = pin {
                theme::trailing(ui, egui::Id::unique("search-explanation-pin"), |ui| {
                    pin_button(ui, pinned, asks);
                });
            }
        });
        return explanation_body(ui, explain, folds);
    };
    theme::row(ui, Size::Compact.height(), |ui| {
        ui.spacing_mut().item_spacing.x = 8.0;
        theme::label(ui, tr.t("gui-search-explanation"), 13.0, c().fg, true);
        theme::truncated(ui, &detail, 12.0, c().muted_fg, false);
        theme::trailing(ui, egui::Id::unique("search-explanation-folds"), |ui| {
            ui.spacing_mut().item_spacing.x = 2.0;
            if let Some(pinned) = pin {
                pin_button(ui, pinned, asks);
            }
            if IconButton::new(icons::LIST_CHEVRONS_UP_DOWN)
                .show(ui)
                .on_hover_text(tr.t("gui-search-expand-all"))
                .clicked()
            {
                folds.set_all(explanation, true);
            }
            if IconButton::new(icons::LIST_CHEVRONS_DOWN_UP)
                .show(ui)
                .on_hover_text(tr.t("gui-search-collapse-all"))
                .clicked()
            {
                folds.set_all(explanation, false);
            }
        });
    });
    explanation_body(ui, explain, folds);
}

/// An explanation's tree, its error or that it runs.
fn explanation_body(ui: &mut Ui, explain: &SearchExplain, folds: &mut Folds) {
    let tr = &crate::words::tr(ui.ctx());
    match (&explain.error, &explain.explanation) {
        (Some(error), _) => theme::paragraph(ui, words::text(tr, error), 12.0, c().red),
        (None, Some(explanation)) => explanation_tree(ui, explanation, folds),
        (None, None) => {
            theme::row(ui, 20.0, |ui| {
                theme::spinner(ui, 13.0);
                theme::label(
                    ui,
                    tr.t("common-search-explaining"),
                    12.0,
                    c().muted_fg,
                    false,
                );
            });
        }
    }
}

/// The details' width until the divider is moved: half the page while explanations are compared
/// (SE-14), for their trees to stand side by side on a wide one.
fn details_width(view: &SearchView, available: f32) -> f32 {
    if view.comparison.is_some() {
        DETAILS_W.max(available * 0.5)
    } else {
        DETAILS_W
    }
}

/// The two explanations' folds: the shown one's and the pinned one's (SE-14).
struct Trees<'a> {
    shown: &'a mut Folds,
    pinned: &'a mut Folds,
}

/// Whether the shown explanation can be pinned, `Some(false)`, or is the pinned one,
/// `Some(true)`; `None` while there is nothing to pin or unpin, as the session decides.
fn pin_state(view: &SearchView) -> Option<bool> {
    let shown = view.explain.as_ref().filter(|e| e.explanation.is_some());
    match (&view.pinned, shown) {
        (Some(pinned), Some(shown)) => Some(pinned.doc_id == shown.doc_id),
        (Some(_), None) => Some(true),
        (None, Some(_)) => Some(false),
        (None, None) => None,
    }
}

/// Pin, or Unpin where the explanation is the pinned one (Ctrl+Shift+P).
fn pin_button(ui: &mut Ui, pinned: bool, asks: &mut Vec<Ask>) {
    let tr = &crate::words::tr(ui.ctx());
    let (glyph, tip, ask) = if pinned {
        (icons::PIN_OFF, "gui-search-unpin-tip", Ask::Unpin)
    } else {
        (icons::PIN, "gui-search-pin-tip", Ask::Pin)
    };
    if IconButton::new(glyph)
        .show(ui)
        .on_hover_text(tr.t_args(tip, &[Arg::key("key", "Ctrl+Shift+P")]))
        .clicked()
    {
        asks.push(ask);
    }
}

/// The shown explanation: compared with the pinned one once both are in (SE-14), else alone,
/// with Pin or Unpin once it is in.
fn explained(
    ui: &mut Ui,
    view: &SearchView,
    features: &[Feature],
    explain: &SearchExplain,
    folds: Trees<'_>,
    asks: &mut Vec<Ask>,
) {
    if let Some(why) = &explain.why_not {
        why_not(ui, features, why, explain.doc_id, asks);
        theme::rule(ui);
    }
    match (&view.comparison, &view.pinned) {
        (Some(comparison), Some(pinned)) if comparison.shown_doc == explain.doc_id => {
            compare_section(ui, comparison, pinned, explain, folds, asks);
        }
        _ => {
            let pin = explain.explanation.as_ref().map(|_| {
                view.pinned
                    .as_ref()
                    .is_some_and(|p| p.doc_id == explain.doc_id)
            });
            if pin == Some(true) {
                theme::paragraph(
                    ui,
                    crate::words::tr(ui.ctx())
                        .t_args("gui-search-pinned-hint", &[Arg::key("key", "Ctrl+X")]),
                    12.0,
                    c().muted_fg,
                );
            }
            folds.shown.depth = None;
            explanation_section(ui, explain, folds.shown, pin, asks);
        }
    }
}

/// Why the explained document doesn't match (SE-15, ADR 0162): each hint with its link, the look
/// while it runs with Cancel, or that it found nothing; its error.
fn why_not(ui: &mut Ui, features: &[Feature], why: &SearchWhyNot, doc: i32, asks: &mut Vec<Ask>) {
    let tr = &crate::words::tr(ui.ctx());
    ui.vertical(|ui| {
        ui.spacing_mut().item_spacing.y = 8.0;
        theme::label(ui, tr.t("common-search-why"), 13.0, c().fg, true);
        for hint in &why.hints {
            why_hint(ui, tr, features, hint, doc, asks);
        }
        if why.running {
            let doing = match why.total {
                Some(total) => tr.t_args(
                    "common-search-why-rebuilding",
                    &[
                        Arg::number("scanned", why.scanned),
                        Arg::number("total", total),
                    ],
                ),
                None => tr.t("common-search-why-looking"),
            };
            theme::row(ui, Size::Small.height(), |ui| {
                ui.spacing_mut().item_spacing.x = 8.0;
                theme::spinner(ui, 13.0);
                theme::truncated(ui, &doing, 12.0, c().muted_fg, false);
                theme::trailing(ui, egui::Id::unique("search-why-cancel"), |ui| {
                    if theme::small_button(ui, &tr.t("gui-action-cancel"), Variant::Ghost).clicked()
                    {
                        asks.push(Ask::Cancel);
                    }
                });
            });
        } else if why.hints.is_empty() && why.error.is_none() {
            theme::paragraph(ui, tr.t("common-search-why-none"), 12.0, c().muted_fg);
        }
        if let Some(error) = &why.error {
            theme::paragraph(ui, words::text(tr, error), 12.0, c().red);
        }
    });
}

/// A hint: a warning's icon, or an info's for what wasn't checked, its words wrapped, and the link
/// to its term on the terms or its field on the documents, where the index has them.
fn why_hint(
    ui: &mut Ui,
    tr: &Tr,
    features: &[Feature],
    hint: &SearchHint,
    doc: i32,
    asks: &mut Vec<Ask>,
) {
    let link = match (hint.jump, &hint.field, &hint.term) {
        (SearchHintJump::Term, Some(field), Some(term)) if features.contains(&Feature::Terms) => {
            Some((
                icons::LIST,
                tr.t("gui-search-why-terms"),
                tr.t_args(
                    "gui-search-why-terms-tip",
                    &[Arg::text("term", term), Arg::text("field", field)],
                ),
                Ask::WhyTerm(field.clone(), term.clone()),
            ))
        }
        (SearchHintJump::DocumentField, Some(field), _)
            if features.contains(&Feature::Documents) =>
        {
            Some((
                icons::FILE_TEXT,
                tr.t("gui-search-why-document"),
                tr.t_args(
                    "gui-search-why-document-tip",
                    &[Arg::text("field", field), Arg::text("doc", doc.to_string())],
                ),
                Ask::WhyField(doc, field.clone()),
            ))
        }
        _ => None,
    };
    let checked = hint.kind != SearchHintKind::NotChecked;
    ui.horizontal_top(|ui| {
        ui.spacing_mut().item_spacing.x = 8.0;
        if checked {
            theme::icon(ui, icons::ALERT_TRIANGLE, 13.0, c().amber);
        } else {
            theme::icon(ui, icons::INFO, 13.0, c().muted_fg);
        }
        let room = link.as_ref().map_or(0.0, |(glyph, label, _, _)| {
            link_button(glyph, label).width(ui) + 8.0
        });
        let width = (ui.available_width() - room).max(80.0);
        ui.allocate_ui(egui::vec2(width, 0.0), |ui| {
            ui.set_width(width);
            theme::paragraph(ui, words::text(tr, &hint.message), 12.0, c().fg);
        });
        if let Some((glyph, label, tip, ask)) = link
            && link_button(glyph, &label)
                .show(ui)
                .on_hover_text(tip)
                .clicked()
        {
            asks.push(ask);
        }
    });
}

/// A hint's link: a small ghost button with its icon.
fn link_button<'a>(glyph: &'a str, label: &'a str) -> leia_widgets::button::Button<'a> {
    leia_widgets::button::Button::new(label)
        .variant(Variant::Ghost)
        .size(Size::Small)
        .lead(glyph)
}

/// A hit not explained yet while another is pinned: which one, and Unpin.
fn pinned_strip(ui: &mut Ui, pinned: &SearchExplain, asks: &mut Vec<Ask>) {
    let tr = &crate::words::tr(ui.ctx());
    theme::row(ui, Size::Compact.height(), |ui| {
        ui.spacing_mut().item_spacing.x = 8.0;
        theme::icon(ui, icons::PIN, 13.0, c().muted_fg);
        theme::truncated(
            ui,
            tr.t_args(
                "gui-search-pinned-strip",
                &[
                    Arg::text("doc", pinned.doc_id.to_string()),
                    Arg::key("key", "Ctrl+X"),
                ],
            ),
            12.0,
            c().muted_fg,
            false,
        );
        theme::trailing(ui, egui::Id::unique("search-pinned-strip"), |ui| {
            pin_button(ui, true, asks);
        });
    });
}

/// Below this width of the details, the two trees stand one above the other.
const TREES_SIDE_BY_SIDE: f32 = 560.0;

/// The shown explanation compared with the pinned one (SE-14): both scores and the difference,
/// a row per clause, a clause of one side only in amber, then both folded trees, side by side
/// where the details are wide enough.
fn compare_section(
    ui: &mut Ui,
    comparison: &SearchComparison,
    pinned: &SearchExplain,
    shown: &SearchExplain,
    folds: Trees<'_>,
    asks: &mut Vec<Ask>,
) {
    let tr = &crate::words::tr(ui.ctx());
    let pinned_doc = comparison.pinned_doc.to_string();
    let shown_doc = comparison.shown_doc.to_string();
    theme::row(ui, Size::Compact.height(), |ui| {
        ui.spacing_mut().item_spacing.x = 8.0;
        theme::label(
            ui,
            tr.t_args("gui-search-compare-title", &[Arg::text("doc", &pinned_doc)]),
            13.0,
            c().fg,
            true,
        );
        theme::trailing(ui, egui::Id::unique("search-compare-pin"), |ui| {
            pin_button(ui, true, asks);
        });
    });
    ui.horizontal(|ui| {
        ui.spacing_mut().item_spacing.x = 28.0;
        for (label, value) in [
            (
                tr.t_args("gui-search-compare-doc", &[Arg::text("doc", &pinned_doc)]),
                &comparison.pinned_score,
            ),
            (
                tr.t_args("gui-search-compare-doc", &[Arg::text("doc", &shown_doc)]),
                &comparison.shown_score,
            ),
            ("Δ".to_owned(), &comparison.difference), // not words: the difference's sign
        ] {
            ui.vertical(|ui| {
                ui.spacing_mut().item_spacing.y = 2.0;
                theme::label(ui, label, 12.0, c().muted_fg, false);
                theme::label(ui, value, 15.0, c().fg, true);
            });
        }
    });
    clause_table(ui, tr, comparison, &pinned_doc, &shown_doc);
    let tree = |ui: &mut Ui, title: String, explain: &SearchExplain, folds: &mut Folds| {
        folds.depth = Some(1);
        ui.vertical(|ui| {
            ui.spacing_mut().item_spacing.y = 5.0;
            theme::label(ui, title, 12.0, c().muted_fg, true);
            if let Some(explanation) = &explain.explanation {
                explanation_tree(ui, explanation, folds);
            }
        });
    };
    let pinned_title = tr.t_args(
        "gui-search-compare-pinned",
        &[Arg::text("doc", &pinned_doc)],
    );
    let shown_title = tr.t_args("gui-search-compare-shown", &[Arg::text("doc", &shown_doc)]);
    if ui.available_width() >= TREES_SIDE_BY_SIDE {
        let column = (ui.available_width() - 33.0) / 2.0;
        ui.horizontal_top(|ui| {
            ui.spacing_mut().item_spacing.x = 16.0;
            ui.allocate_ui_with_layout(
                egui::vec2(column, 0.0),
                Layout::top_down(Align::Min),
                |ui| tree(ui, pinned_title, pinned, folds.pinned),
            );
            ui.separator();
            ui.allocate_ui_with_layout(
                egui::vec2(column, 0.0),
                Layout::top_down(Align::Min),
                |ui| tree(ui, shown_title, shown, folds.shown),
            );
        });
    } else {
        tree(ui, pinned_title, pinned, folds.pinned);
        theme::rule(ui);
        tree(ui, shown_title, shown, folds.shown);
    }
}

/// The rows of the clauses compared: the clause, both values, a dash where one side lacks it,
/// and the difference; one-sided, as the frontend marks it.
fn clause_rows(comparison: &SearchComparison) -> Vec<[(String, bool); 4]> {
    comparison
        .clauses
        .iter()
        .map(|clause| {
            let value = |v: &Option<String>| {
                v.clone()
                    .map_or_else(|| ("–".to_owned(), true), |v| (v, false)) // not words: a dash
            };
            [
                (clause.clause.clone(), false),
                value(&clause.pinned),
                value(&clause.shown),
                (clause.difference.clone(), false),
            ]
        })
        .collect()
}

/// The clauses compared as a table, a missing value an amber dash.
fn clause_table(
    ui: &mut Ui,
    tr: &Tr,
    comparison: &SearchComparison,
    pinned_doc: &str,
    shown_doc: &str,
) {
    let titles = [
        tr.t("gui-search-compare-clause"),
        tr.t_args("gui-search-compare-doc", &[Arg::text("doc", pinned_doc)]),
        tr.t_args("gui-search-compare-doc", &[Arg::text("doc", shown_doc)]),
        "Δ".to_owned(), // not words: the difference's sign
    ];
    let columns = [
        Column::left(&titles[0], Width::Fill(1.0)),
        Column::right(&titles[1], Width::Fixed(84.0)),
        Column::right(&titles[2], Width::Fixed(84.0)),
        Column::right(&titles[3], Width::Fixed(84.0)),
    ];
    let rows = clause_rows(comparison);
    // The values are the view's words; their numbers sort as numbers.
    let mut sorted = WholeRows::new(&rows, |row: &[(String, bool); 4], column| {
        let (text, missing) = &row[column];
        match text.trim_start_matches('+').parse::<f64>() {
            _ if *missing => SortKey::None,
            Ok(n) if column > 0 => SortKey::float(n),
            _ => SortKey::text(text.as_str()),
        }
    });
    Table::new("search-compare-clauses", &columns)
        .height(Height::Auto)
        .static_rows()
        .show_copyable(
            ui,
            &mut sorted,
            &mut (),
            |ui, row: &[(String, bool); 4], column, _| {
                let (text, missing) = &row[column];
                if column == 0 {
                    theme::truncated(ui, text, 12.0, c().fg, false);
                } else if *missing {
                    theme::label(ui, text, 12.0, c().amber, true);
                } else {
                    let color = if column == 3 { c().muted_fg } else { c().fg };
                    theme::label(ui, text, 12.0, color, false);
                }
            },
            |row| row.iter().map(|(text, _)| text.clone()).collect(),
        );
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
    folds: Trees<'_>,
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
                SearchList::Hits => match asked_explanation(view) {
                    Some(explain) => asked_details(ui, view, features, explain, folds, &mut asks),
                    None => hit_details(ui, view, features, open_go_to, folds, &mut asks),
                },
            }
        });
    asks
}

fn hit_details(
    ui: &mut Ui,
    view: &SearchView,
    features: &[Feature],
    open_go_to: bool,
    folds: Trees<'_>,
    asks: &mut Vec<Ask>,
) {
    let tr = &crate::words::tr(ui.ctx());
    let Some((list, hit)) = selected_hit(view) else {
        if view.submitted.is_none() {
            section(ui, &mode_title(tr, view.mode), "");
            theme::paragraph(ui, mode_help(tr, view.mode), 12.0, c().muted_fg);
            settings_props(ui, view);
        }
        return;
    };
    let rank = list.selected.unwrap_or(0) + 1;
    let words = tr.t_args(
        "gui-search-hit",
        &[
            Arg::number("rank", i64::from(rank)),
            Arg::number("count", i64::from(list.size)),
            Arg::text("score", score_text(&hit.score)),
        ],
    );
    head(ui, view, features, hit.doc_id, &words, open_go_to, asks);
    theme::row(ui, 32.0, |ui| {
        ui.spacing_mut().item_spacing.x = 6.0;
        let can_view = features.contains(&Feature::Highlight) && !hit.highlights.is_empty();
        let viewing = ui
            .add_enabled_ui(can_view, |ui| {
                theme::small_button(ui, &tr.t("gui-search-view-matches"), Variant::Outline)
            })
            .inner
            .on_hover_text(tr.t_args("gui-search-view-passage-tip", &[Arg::key("key", "Ctrl+V")]))
            .on_disabled_hover_text(tr.t("gui-search-only-highlighted"));
        keys::cap(&viewing, "V");
        if viewing.clicked() {
            asks.push(Ask::View);
        }
        if features.contains(&Feature::Explain) {
            let explain =
                theme::small_button(ui, &tr.t("common-feature-explain"), Variant::Outline)
                    .on_hover_text(
                        tr.t_args("gui-search-explain-tip", &[Arg::key("key", "Ctrl+X")]),
                    );
            keys::cap(&explain, "X");
            if explain.clicked() {
                asks.push(Ask::Explain);
            }
        }
    });
    if let Some(explain) = view.explain.as_ref().filter(|e| e.doc_id == hit.doc_id) {
        theme::rule(ui);
        explained(ui, view, features, explain, folds, asks);
    } else if let Some(pinned) = &view.pinned {
        theme::rule(ui);
        pinned_strip(ui, pinned, asks);
    }
    if !hit.highlights.is_empty() {
        theme::rule(ui);
        section(
            ui,
            &tr.t("gui-search-highlights"),
            &highlights_title(tr, view.highlights),
        );
        for highlight in &hit.highlights {
            ui.vertical(|ui| {
                ui.spacing_mut().item_spacing.y = 4.0;
                theme::row(ui, 18.0, |ui| {
                    ui.spacing_mut().item_spacing.x = 8.0;
                    theme::label(ui, &highlight.field, 13.0, c().fg, true);
                    theme::truncated(
                        ui,
                        tr.t_args(
                            "common-search-offsets-from",
                            &[Arg::text(
                                "source",
                                offset_source(tr, highlight.offset_source),
                            )],
                        ),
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
                Some(error) => tr.t_args(
                    "gui-search-cannot-view",
                    &[Arg::text("error", words::text(tr, error))],
                ),
                None => tr.t_args(
                    "gui-search-finding-matches",
                    &[
                        Arg::text("field", &h.field),
                        Arg::text("index", h.value_index.to_string()),
                    ],
                ),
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
            &tr.t("common-column-stored"),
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
    section(ui, &tr.t("common-search-query"), "");
    prop(ui, &tr.t("common-search-parsed"), &list.query);
    prop(ui, &tr.t("common-search-rewritten"), &list.rewritten_query);
    settings_props(ui, view);
    if !list.like_terms.is_empty() {
        theme::rule(ui);
        let detail = match view.submitted.as_ref().and_then(|s| s.like_source) {
            Some(doc) => tr.t_args(
                "gui-search-of-document",
                &[Arg::text("doc", doc.to_string())],
            ),
            None => tr.t("gui-search-of-text"),
        };
        section(ui, &tr.t("common-column-terms"), &detail);
        // By score, as More Like This chose them, unless a title sorts them.
        let mut rows = WholeRows::new(
            &list.like_terms[..],
            |term: &crate::protocol::LikeTerm, column| match column {
                0 => SortKey::text(term.term.as_str()),
                1 => SortKey::text(term.field.as_str()),
                2 => SortKey::int(term.tf),
                3 => SortKey::int(term.doc_freq),
                _ => SortKey::float(f64::from(score_f32(&term.score))),
            },
        );
        let titles = [
            tr.t("common-column-term"),
            tr.t("common-column-field"),
            tr.t("common-column-score"),
        ];
        let columns = [
            Column::left(&titles[0], Width::Fill(1.0)),
            Column::left(&titles[1], Width::Fixed(70.0)),
            Column::right("tf", Width::Fixed(34.0)), // not words: Lucene's abbreviation
            Column::right("df", Width::Fixed(48.0)), // not words: Lucene's abbreviation
            Column::right(&titles[2], Width::Fixed(64.0)),
        ];
        Table::new("search-like-terms", &columns)
            .static_rows()
            .show(
                ui,
                &mut rows,
                &mut (),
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

/// The settings that differ from Lucene's defaults, as the view words them.
fn settings_props(ui: &mut Ui, view: &SearchView) {
    let tr = &crate::words::tr(ui.ctx());
    let s = &view.settings;
    if let Some(text) = words::opt(tr, &s.similarity_text) {
        prop(ui, &tr.t("common-search-similarity"), &text);
    }
    if !s.sort_text.is_empty() {
        prop(
            ui,
            &tr.t("gui-search-sort"),
            &words::join(tr, &s.sort_text, " · "),
        );
    }
    if let Some(text) = words::opt(tr, &s.hit_fields_text) {
        prop(ui, &tr.t("common-column-fields"), &text);
    }
    if !s.analyzer.is_empty() && !matches!(view.mode, SearchMode::Term | SearchMode::DocValues) {
        prop(
            ui,
            &tr.t("common-analyzer"),
            &words::join(tr, &s.analyzer, " · "),
        );
    }
    match view.mode {
        SearchMode::Like | SearchMode::LikeText => prop(
            ui,
            &tr.t("common-search-like"),
            &words::join(tr, &s.like_limits, " · "),
        ),
        SearchMode::Classic | SearchMode::Standard | SearchMode::Knn => {
            if !s.parser_changed.is_empty() {
                prop(
                    ui,
                    &tr.t("common-search-options"),
                    &words::join(tr, &s.parser_changed, " · "),
                );
            }
            if view.mode == SearchMode::Standard {
                prop(
                    ui,
                    &tr.t("common-column-points"),
                    &words::join(tr, &s.points, " · "),
                );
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
                let go = theme::small_button(ui, &tr.t("common-go-to"), Variant::Ghost);
                keys::cap(&go, "J");
                go_to_menu(ui, view, features, doc_id, &go, open_go_to, asks);
                let can_open = features.contains(&Feature::Documents);
                let open = ui
                    .add_enabled_ui(can_open, |ui| {
                        theme::small_button(ui, &tr.t("common-place-open"), Variant::Outline)
                    })
                    .inner
                    .on_hover_text(tr.t_args("gui-search-open-tip", &[Arg::key("key", "Enter")]))
                    .on_disabled_hover_text(tr.t("gui-documents-no-reading"));
                if open.clicked() {
                    asks.push(Ask::Open);
                }
                ui.with_layout(Layout::left_to_right(Align::Center), |ui| {
                    theme::truncated(
                        ui,
                        tr.t_args(
                            "gui-terms-document-at",
                            &[Arg::number("doc", i64::from(doc_id))],
                        ),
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
    let tr = &crate::words::tr(ui.ctx());
    egui::Popup::menu(button).show(|ui| {
        ui.set_min_width(280.0);
        let item = |ui: &mut Ui, label: &str, enabled: bool, why: &str| -> bool {
            ui.add_enabled_ui(enabled, |ui| menu_item(ui, label))
                .inner
                .on_disabled_hover_text(why)
                .clicked()
        };
        let what = tr.t(if view.mode == SearchMode::Regex {
            "gui-search-values-as-filter"
        } else {
            "gui-search-hits-as-filter"
        });
        let no_filter = tr.t("gui-search-no-filter");
        if item(ui, &what, filter, &no_filter) {
            asks.push(Ask::Filter(false));
        }
        if item(ui, &tr.t("gui-search-filter-deleted"), filter, &no_filter) {
            asks.push(Ask::Filter(true));
        }
        if view.mode != SearchMode::Regex {
            let doc = [Arg::text("doc", doc_id.to_string())];
            if item(
                ui,
                &tr.t_args("gui-search-documents-like", &doc),
                like,
                &tr.t("gui-search-no-like"),
            ) {
                asks.push(Ask::LikeDoc(doc_id));
            }
            if nearest
                && let Some(field) = &view.vector_field
                && item(
                    ui,
                    &tr.t_args("gui-search-documents-nearest", &doc),
                    true,
                    "",
                )
            {
                asks.push(Ask::Nearest(field.clone(), doc_id));
            }
        }
    });
}

/// Which parts of the explanation shown are open: by default those that match, so that what scores
/// shows and what doesn't stays out of the way; a part's own choice, by its path of child indexes,
/// until another explanation shows.
#[derive(Default)]
struct Folds {
    /// The explanation the choices are of, as `fingerprint` says.
    key: u64,
    open: std::collections::HashMap<Vec<usize>, bool>,
    /// Below this depth a part that matches is open until chosen otherwise; a tree of a
    /// comparison (SE-14) opens its root alone, the clauses folded.
    depth: Option<usize>,
}

impl Folds {
    /// Forgets the choices once another explanation shows: another document's, or another
    /// search's.
    fn sync(&mut self, explain: Option<&SearchExplain>) {
        let key = explain.map_or(0, fingerprint);
        if key != self.key {
            self.key = key;
            self.open.clear();
        }
    }

    fn is_open(&self, path: &[usize], node: &Explanation) -> bool {
        self.open
            .get(path)
            .copied()
            .unwrap_or(node.match_ && self.depth.is_none_or(|depth| path.len() < depth))
    }

    fn toggle(&mut self, path: &[usize], root: &Explanation) {
        let Some(node) = descendant(root, path) else {
            return;
        };
        let open = !self.is_open(path, node);
        self.open.insert(path.to_vec(), open);
    }

    /// Opens or folds every part that has parts of its own.
    fn set_all(&mut self, root: &Explanation, open: bool) {
        fn walk(folds: &mut Folds, node: &Explanation, path: &mut Vec<usize>, open: bool) {
            if node.details.is_empty() {
                return;
            }
            folds.open.insert(path.clone(), open);
            for (i, detail) in node.details.iter().enumerate() {
                path.push(i);
                walk(folds, detail, path, open);
                path.pop();
            }
        }
        self.open.clear();
        walk(self, root, &mut Vec::new(), open);
    }
}

/// An explanation told apart from another: its document, how it was asked for, and every part's
/// value and description, which another search changes.
fn fingerprint(explain: &SearchExplain) -> u64 {
    use std::hash::{Hash, Hasher};
    fn walk(node: &Explanation, hasher: &mut impl Hasher) {
        node.match_.hash(hasher);
        node.value.hash(hasher);
        node.description.hash(hasher);
        node.details.len().hash(hasher);
        for detail in &node.details {
            walk(detail, hasher);
        }
    }
    let mut hasher = std::collections::hash_map::DefaultHasher::new();
    explain.doc_id.hash(&mut hasher);
    explain.asked.hash(&mut hasher);
    if let Some(explanation) = &explain.explanation {
        walk(explanation, &mut hasher);
    }
    // 0 is no explanation.
    hasher.finish().max(1)
}

fn descendant<'a>(root: &'a Explanation, path: &[usize]) -> Option<&'a Explanation> {
    path.iter().try_fold(root, |node, &i| node.details.get(i))
}

/// A part of the explanation as a row of its tree.
struct ExplRow<'a> {
    node: &'a Explanation,
    path: Vec<usize>,
    depth: usize,
    has_children: bool,
    open: bool,
}

/// The rows the tree shows: each part whose ancestors are all open, in order.
fn explanation_rows<'a>(root: &'a Explanation, folds: &Folds) -> Vec<ExplRow<'a>> {
    fn walk<'a>(
        node: &'a Explanation,
        path: &mut Vec<usize>,
        folds: &Folds,
        rows: &mut Vec<ExplRow<'a>>,
    ) {
        let has_children = !node.details.is_empty();
        let open = has_children && folds.is_open(path, node);
        rows.push(ExplRow {
            node,
            path: path.clone(),
            depth: path.len(),
            has_children,
            open,
        });
        if open {
            for (i, detail) in node.details.iter().enumerate() {
                path.push(i);
                walk(detail, path, folds, rows);
                path.pop();
            }
        }
    }
    let mut rows = Vec::new();
    walk(root, &mut Vec::new(), folds, &mut rows);
    rows
}

/// A fold chevron's side, as high as an explanation's line.
const CHEVRON: f32 = 16.0;

/// The chevron that opens or folds a part, reached by Tab and pressed by Enter or Space too.
fn fold_chevron(ui: &mut Ui, open: bool) -> egui::Response {
    let (rect, response) =
        ui.allocate_exact_size(egui::vec2(CHEVRON, CHEVRON), egui::Sense::click());
    let color = if response.hovered() {
        c().fg
    } else {
        c().muted_fg
    };
    theme::paint_icon(
        ui.painter(),
        rect.center(),
        if open {
            icons::CHEVRON_DOWN
        } else {
            icons::CHEVRON_RIGHT
        },
        13.0,
        color,
    );
    // Inside its line, clear of the value beside it.
    theme::focus_ring_at(ui, &response, rect.shrink(1.0), 4);
    response.on_hover_cursor(egui::CursorIcon::PointingHand)
}

/// The explanation as a tree whose parts fold: a chevron before each part with parts of its own,
/// and a folded one says how many it hides.
fn explanation_tree(ui: &mut Ui, explanation: &Explanation, folds: &mut Folds) {
    let tr = &crate::words::tr(ui.ctx());
    let mut toggle = None;
    for row in explanation_rows(explanation, folds) {
        let node = row.node;
        ui.horizontal_top(|ui| {
            ui.add_space(row.depth as f32 * 14.0);
            ui.spacing_mut().item_spacing.x = 4.0;
            if row.has_children {
                let chevron = fold_chevron(ui, row.open).on_hover_text(tr.t(if row.open {
                    "gui-search-explain-fold-tip"
                } else {
                    "gui-search-explain-unfold-tip"
                }));
                if chevron.clicked() {
                    toggle = Some(row.path.clone());
                }
            } else {
                ui.add_space(CHEVRON);
            }
            ui.spacing_mut().item_spacing.x = 8.0;
            let color = if node.match_ { c().fg } else { c().faint_fg };
            theme::label(ui, &node.value, 12.0, color, true);
            // A folded part says how many it hides, wrapped with its description.
            let font = egui::FontId::proportional(12.0);
            let mut job = LayoutJob::default();
            job.append(
                &node.description,
                0.0,
                egui::TextFormat::simple(font.clone(), c().muted_fg),
            );
            if row.has_children && !row.open {
                let folded = tr.t_args(
                    "gui-search-explain-folded",
                    &[Arg::number("count", node.details.len() as i64)],
                );
                job.append(&folded, 8.0, egui::TextFormat::simple(font, c().faint_fg));
            }
            let response = ui.add(egui::Label::new(job).wrap());
            theme::copy_menu(ui, &response, node.description.clone());
        });
    }
    if let Some(path) = toggle {
        folds.toggle(&path, explanation);
    }
}

fn scan_details(ui: &mut Ui, view: &SearchView, asks: &mut Vec<Ask>) {
    let tr = &crate::words::tr(ui.ctx());
    let Some(scan) = &view.scan else {
        section(ui, &mode_title(tr, view.mode), "");
        theme::paragraph(ui, mode_help(tr, view.mode), 12.0, c().muted_fg);
        return;
    };
    if let Some(hit) = selected_scan_hit(scan) {
        let words = format!(
            "{}[{}] · {} · {}",
            hit.field,
            hit.value_index,
            tr.size(i64::from(hit.length)),
            crate::format::counted(tr, "common-count-matches", hit.match_count)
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
        let viewing = theme::small_button(ui, &tr.t("gui-search-view-matches"), Variant::Outline)
            .on_hover_text(tr.t_args("gui-search-view-value-tip", &[Arg::key("key", "Ctrl+V")]));
        keys::cap(&viewing, "V");
        if viewing.clicked() {
            asks.push(Ask::View);
        }
        theme::rule(ui);
        section(ui, &tr.t("gui-search-match"), "");
        let start = usize::try_from(hit.snippet.start).unwrap_or(0);
        let text = one_line(&hit.snippet.text);
        let ranges = marks::ranges(&hit.spans, start, text.len());
        let mut job = marks::job(&text, &ranges, 12.0, c().fg, true);
        job.wrap.max_width = ui.available_width();
        ui.add(egui::Label::new(job).wrap().selectable(false));
    }
    theme::rule(ui);
    section(ui, &tr.t("common-search-scan"), &scan.params.pattern);
    prop(
        ui,
        &tr.t("gui-search-read"),
        &crate::format::counted(tr, "gui-count-documents", scan.scanned_docs),
    );
    if let Some(result) = &scan.result {
        prop(
            ui,
            &tr.t("gui-search-matched"),
            &format!(
                "{}, {}",
                crate::format::counted(tr, "gui-count-documents", result.matched_docs),
                crate::format::counted(tr, "common-count-values", result.matched_values)
            ),
        );
        prop(
            ui,
            &tr.t("gui-search-took"),
            &tr.t_args("gui-search-ms", &[Arg::number("ms", result.took_millis)]),
        );
        if result.timed_out_values > 0 {
            prop(
                ui,
                &tr.t("gui-search-timed-out"),
                &crate::format::counted(tr, "gui-search-too-slow", result.timed_out_values),
            );
        }
    }
    prop(
        ui,
        &tr.t("common-column-fields"),
        &words::opt(tr, &view.settings.hit_fields_text).unwrap_or_else(|| tr.t("gui-search-all")),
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
    let mut args = vec![Arg::text("k", k.to_string())];
    let what = match recall.params.sample {
        Some(n) => {
            args.push(Arg::number("count", i64::from(n)));
            tr.t_args("gui-search-recall-sample", &args)
        }
        None => tr.t_args("gui-search-recall-line", &args),
    };
    section(ui, &tr.t("gui-search-recall-check"), &what);
    if recall.running {
        theme::row(ui, 20.0, |ui| {
            ui.spacing_mut().item_spacing.x = 8.0;
            theme::spinner(ui, 13.0);
            let done = match recall.params.sample {
                Some(n) => tr.t_args(
                    "gui-search-targets-of",
                    &[
                        Arg::number("done", recall.checked),
                        Arg::number("count", i64::from(n)),
                    ],
                ),
                None => tr.t("common-search-checking"),
            };
            theme::label(ui, done, 12.0, c().muted_fg, false);
        });
        return;
    }
    let Some(result) = &recall.result else {
        theme::paragraph(ui, tr.t("gui-search-recall-stopped"), 12.0, c().muted_fg);
        return;
    };
    let mean = float(&result.mean_recall);
    let min = float(&result.min_recall);
    if sampled(recall) {
        prop(
            ui,
            &tr.t("common-column-recall"),
            &tr.t_args(
                "common-search-recall-mean",
                &[
                    Arg::text("mean", format!("{mean:.3}")),
                    Arg::text("lowest", format!("{min:.2}")),
                ],
            ),
        );
        prop(
            ui,
            &tr.t("common-search-perfect"),
            &tr.t_args(
                "gui-search-targets-of",
                &[
                    Arg::number("done", i64::from(result.perfect_targets)),
                    Arg::number("count", i64::from(result.targets)),
                ],
            ),
        );
    } else {
        let words = crate::format::counted(tr, "gui-search-missed", missed(recall).len());
        prop(
            ui,
            &tr.t("common-column-recall"),
            &format!("{mean:.3} · {words}"),
        );
    }
    if let (Some(mean), Some(max)) = (&result.mean_score_drift, &result.max_score_drift) {
        prop(
            ui,
            &tr.t("gui-search-drift"),
            &tr.t_args(
                "gui-search-drift-value",
                &[
                    Arg::text("mean", format!("{:.4}", float(mean))),
                    Arg::text("most", format!("{:.4}", float(max))),
                ],
            ),
        );
    }
    theme::paragraph(ui, tr.t("gui-search-recall-note"), 12.0, c().muted_fg);
}

#[cfg(test)]
mod tests;
