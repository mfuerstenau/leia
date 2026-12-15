//! The overview (features OV-1 to OV-4 of leia's `docs/ui/features.md`): the index's statistics,
//! its fields sorted by a header, the selected field in full with its top terms once counted, and
//! the stored fields scan. All of it is the overview session's `OverviewView` (leia's ADR 0140);
//! this side keeps nothing but what egui keeps of its widgets.
//!
//! The hand-offs are here: a field's Terms (or its point tree, or its graphs), and Enter on a top
//! term, its postings; Search on a top term; the documents that store a field; and a field on the
//! analysis.

use egui::{Align, FontId, Frame, Id, Key, Layout, Margin, Modifiers, Stroke, Ui, vec2};

use crate::{
    format::{self, NONE, num},
    i18n::{Arg, Tr},
    methods::{
        CancelOverview, ScanOverviewFields, ScanOverviewStoredFields, SelectOverviewField,
        SelectOverviewTerm, SetOverviewTopN, SortOverview, StartOverview,
    },
    protocol::{
        BytesValue, Feature, IndexField, IndexOptions, Message, OpenIndexResult, OverviewRow,
        OverviewRowParams, OverviewScanParams, OverviewSort, OverviewSortParams,
        OverviewTopNParams, OverviewTopTerms, OverviewView, SessionChanged, SessionParams,
        StartOverviewParams, StoredFieldsScanState, TermScanState, TermsRowKind, TopTerm,
    },
    rpc::{Call, Client},
    screens::{
        HandOff, Nav, analysis, documents, search,
        terms::{self, Show},
    },
    session::Session,
    widgets::jobs::{self, Job},
    words,
};
use leia_widgets::{
    alert::{Kind, alert},
    bands::{self, Foot},
    button::{self, Button, Size},
    icons, keys, split,
    states::{self, Action},
    table::{
        Column, HEADER, Height, ROW, Sort, SortKey, Table, TableResponse, WholeRows, Width,
        Windowed,
    },
    theme::{self, Variant, c},
};

/// The numbers of top terms that the stepper steps through; leia allows up to 1000 (the TUI's
/// steps, leia-client's `OverviewModel`).
const TOP_N_STEPS: [i32; 7] = [10, 20, 50, 100, 200, 500, 1000];

/// The room of the mark beside a field whose schema differs (OV-5): its gap and its icon.
const MARK: f32 = 20.0;
/// Below this width, the selected field goes below the fields, and the statistics two by two.
const STACKED: f32 = 860.0;

/// The fields' table's height below the details' at most, and beside them at least.
const MIN_FIELDS: f32 = 320.0;
/// The top terms' height below the fields, and beside them at least.
const MIN_TOP_TERMS: f32 = 240.0;
/// The fields' caption's height with its gap, until it was measured.
const CAPTION: f32 = 28.0;

#[derive(Default)]
pub struct OverviewScreen {
    session: Session<OverviewView>,
    /// The terms of this field to export, asked in this frame (XC-1 from OV-2).
    export_out: Option<String>,
}

impl OverviewScreen {
    /// The field whose terms the overview asked to export, once.
    pub fn take_export(&mut self) -> Option<String> {
        self.export_out.take()
    }

    /// Starts the overview's session once it is shown, and again once leia ended it, as it does
    /// when another index opens.
    pub fn ensure_started(&mut self, client: &impl Call) {
        self.session.ensure_started(client, |c| {
            c.call::<StartOverview>(StartOverviewParams { top_n: None })
        });
    }

    /// Another index opened: a start that failed is tried again for it.
    pub fn index_changed(&mut self) {
        if self.session.view().is_none() && self.session.error.is_some() && !self.session.busy() {
            self.session.forget();
        }
    }

    /// Whether the overview's first view is still to come.
    pub fn waiting(&self) -> bool {
        self.session.view().is_none() && self.session.error.is_none()
    }

    /// Whether a call is in flight or a scan runs.
    pub fn busy(&self) -> bool {
        self.session.busy() || self.session.view().is_some_and(|v| v.busy)
    }

    /// Takes the answers and this frame's notifications.
    pub fn poll(&mut self, client: &impl Call, changes: &[SessionChanged]) {
        self.session.update(client, changes);
    }

    /// The live view, for an operation: none once leia ended the session.
    fn live(&self) -> Option<&OverviewView> {
        self.session.view().filter(|_| !self.session.closed())
    }

    fn sort(&mut self, client: &impl Call, sort: OverviewSort, descending: Option<bool>) {
        if let Some(session) = self.live().map(|v| v.session) {
            self.session
                .push(client.call::<SortOverview>(OverviewSortParams {
                    session,
                    sort,
                    descending,
                }));
        }
    }

    fn scan(&mut self, client: &impl Call, fields: Vec<String>) {
        if let Some(session) = self.live().map(|v| v.session)
            && !fields.is_empty()
        {
            self.session
                .push(client.call::<ScanOverviewFields>(OverviewScanParams { session, fields }));
        }
    }

    fn scan_stored(&mut self, client: &impl Call) {
        if let Some(session) = self.live().map(|v| v.session) {
            self.session
                .push(client.call::<ScanOverviewStoredFields>(SessionParams { session }));
        }
    }

    fn cancel(&mut self, client: &impl Call) {
        if let Some(session) = self.live().map(|v| v.session) {
            self.session
                .push(client.call::<CancelOverview>(SessionParams { session }));
        }
    }

    fn set_top_n(&mut self, client: &impl Call, top_n: i32) {
        if let Some(session) = self.live().map(|v| v.session) {
            self.session
                .push(client.call::<SetOverviewTopN>(OverviewTopNParams { session, top_n }));
        }
    }

    /// The title bar's actions: count all, the stored fields, the top N, and Cancel while a scan
    /// runs; with their keys, Ctrl+A, Ctrl+F, Ctrl+S (the sort, with Shift the other way) and Esc.
    pub fn actions(&mut self, ui: &mut Ui, client: &Client, features: &[Feature]) {
        let Some(view) = self.live().cloned() else {
            return;
        };
        let tr = &crate::words::tr(ui.ctx());
        let compact = theme::compact(ui);
        let top_terms = features.contains(&Feature::TopTerms);
        let stored = features.contains(&Feature::StoredFields);

        let to_scan = fields_to_scan(&view);
        let count = ui
            .add_enabled_ui(top_terms && !to_scan.is_empty(), |ui| {
                theme::small_button(
                    ui,
                    &tr.t(if compact {
                        "gui-overview-count"
                    } else {
                        "gui-overview-count-all"
                    }),
                    Variant::Outline,
                )
            })
            .inner;
        let count = count.on_disabled_hover_text(tr.t(if top_terms {
            "gui-overview-all-counted"
        } else {
            "gui-overview-no-count"
        }));
        keys::cap(&count, "A");
        if top_terms
            && (count.clicked() || ui.input_mut(|i| i.consume_key(Modifiers::CTRL, Key::A)))
        {
            self.scan(client, to_scan);
        }

        let scanning_stored = stored_state(&view) == Some(StoredFieldsScanState::Running);
        let scan = ui
            .add_enabled_ui(stored && !scanning_stored, |ui| {
                theme::small_button(
                    ui,
                    &tr.t(if compact {
                        "common-column-stored"
                    } else {
                        "common-feature-stored-fields"
                    }),
                    Variant::Outline,
                )
            })
            .inner;
        let scan = scan.on_disabled_hover_text(tr.t(if stored {
            "gui-overview-scanning-stored-now"
        } else {
            "gui-overview-no-stored-scan"
        }));
        keys::cap(&scan, "F");
        if stored
            && !scanning_stored
            && (scan.clicked() || ui.input_mut(|i| i.consume_key(Modifiers::CTRL, Key::F)))
        {
            self.scan_stored(client);
        }

        if !compact {
            ui.add_enabled_ui(top_terms, |ui| {
                theme::label(ui, tr.t("gui-overview-top"), 12.0, c().muted_fg, false);
                if theme::small_button(ui, "−", Variant::Outline)
                    .on_hover_text(tr.t("gui-overview-fewer"))
                    .clicked()
                {
                    self.set_top_n(client, step_top_n(view.top_n, false));
                }
                theme::label(ui, view.top_n.to_string(), 13.0, c().fg, true);
                if theme::small_button(ui, "+", Variant::Outline)
                    .on_hover_text(tr.t("gui-overview-more"))
                    .clicked()
                {
                    self.set_top_n(client, step_top_n(view.top_n, true));
                }
            });
        }

        if view.busy {
            let cancel = theme::small_button(ui, &tr.t("gui-action-cancel"), Variant::Ghost);
            if cancel.clicked() || ui.input_mut(|i| i.consume_key(Modifiers::NONE, Key::Escape)) {
                self.cancel(client);
            }
        }

        if ui.input_mut(|i| i.consume_key(Modifiers::CTRL | Modifiers::SHIFT, Key::S)) {
            self.sort(client, view.sort, Some(!view.descending));
        } else if ui.input_mut(|i| i.consume_key(Modifiers::CTRL, Key::S)) {
            self.sort(client, next_sort(view.sort), None);
        }
    }

    /// Draws the overview of `opened`; answers a hand-off to the terms, if one was asked for.
    /// `export_blocked` says why a field's terms can't be exported now.
    pub fn ui(
        &mut self,
        ui: &mut Ui,
        client: &Client,
        opened: &OpenIndexResult,
        export_blocked: Option<&str>,
    ) -> Option<HandOff> {
        let tr = &crate::words::tr(ui.ctx());
        let Some(view) = self.session.view().cloned() else {
            theme::page_header(
                ui,
                &Nav::Overview.title(tr),
                &crate::format::tilde(&opened.path),
            );
            if let Some(error) = &self.session.error {
                alert(
                    ui,
                    Kind::Error,
                    &tr.t("gui-overview-not-started"),
                    &error.message,
                    &[],
                );
            } else {
                theme::spinner(ui, 16.0);
            }
            return None;
        };
        header(ui, &view, opened);
        if let Some(error) = &self.session.error {
            alert(
                ui,
                Kind::Error,
                &tr.t("gui-error-didnt-work"),
                &error.text(tr),
                &[],
            );
        }
        statistics(ui, &view);
        schema_callout(ui, tr, &view);
        if view.stats.indexes.len() > 1 || !view.skipped.is_empty() {
            indexes(ui, &view);
        }
        self.running(ui, client, &view);

        let features = &opened.features[..];
        let top_terms = features.contains(&Feature::TopTerms);
        let ((fields, shown), details) = if ui.available_width() < STACKED {
            let fields = fields_table(ui, &view, true);
            theme::rule(ui);
            (fields, details(ui, &view, features, export_blocked, true))
        } else {
            split::split(
                ui,
                "overview", // not words: the split's id
                (ui.available_width() - 49.0 - 320.0).max(NARROW),
                300.0,
                |ui| fields_table(ui, &view, false),
                |ui| details(ui, &view, features, export_blocked, false),
            )
        };
        if let Some(row) = fields.select {
            self.select_field(client, &view, row);
        }
        if let Some(row) = fields.activate
            && top_terms
            && let Some(name) = view
                .rows
                .get(row)
                .filter(|r| r.needs_scan)
                .and_then(|r| field(&view, r))
                .map(|f| f.name.clone())
        {
            self.scan(client, vec![name]);
        }
        if let Some(asked) = fields.sort
            && let Some(sort) = shown.get(asked.column).and_then(|col| col.sort())
        {
            let (sort, descending) = sort_after_click(view.sort, view.descending, sort);
            self.sort(client, sort, descending);
        }
        match details {
            Details::Count(name) => self.scan(client, vec![name]),
            Details::Term(row) => {
                if let Some(session) = self.live().map(|v| v.session) {
                    self.session.push(
                        client.call::<SelectOverviewTerm>(OverviewRowParams { session, row }),
                    );
                }
            }
            Details::Terms(show) => return Some(HandOff::Terms(show)),
            Details::Storing(field) => {
                return Some(HandOff::Documents(documents::Show::Storing { field }));
            }
            Details::Search(show) => return Some(HandOff::Search(show)),
            Details::Analyze(field) => {
                return Some(HandOff::Analysis(analysis::Show::Field(field)));
            }
            Details::Export(field) => self.export_out = Some(field),
            Details::None => {}
        }
        None
    }

    fn select_field(&mut self, client: &impl Call, view: &OverviewView, row: usize) {
        if view.selected_row != Some(row as i32)
            && let Some(session) = self.live().map(|v| v.session)
        {
            self.session
                .push(client.call::<SelectOverviewField>(OverviewRowParams {
                    session,
                    row: row as i32,
                }));
        }
    }

    /// The scans that run, each with its Cancel where Cancel stops it: leia's cancel stops the term
    /// scan first, and the stored fields scan only while no term scan runs.
    fn running(&mut self, ui: &mut Ui, client: &impl Call, view: &OverviewView) {
        let tr = &crate::words::tr(ui.ctx());
        let mut rows: Vec<(Job, bool)> = Vec::new();
        if let Some(job) = term_job(tr, view) {
            rows.push((job, true));
        }
        if let Some(stored) = &view.stored_fields
            && stored.state == StoredFieldsScanState::Running
        {
            let scanned = stored.docs_scanned.unwrap_or(0);
            let max = i64::from(view.stats.max_doc);
            rows.push((
                Job {
                    label: tr.t("gui-overview-scanning-stored"),
                    fraction: (max > 0).then(|| scanned as f32 / max as f32),
                    detail: tr.t_args(
                        "gui-overview-docs-of",
                        &[Arg::number("done", scanned), Arg::number("count", max)],
                    ),
                    place: None,
                    link: None,
                    failed: false,
                    done: false,
                },
                !view.scanning,
            ));
        }
        if let Some(stored) = &view.stored_fields
            && stored.state == StoredFieldsScanState::Failed
            && alert(
                ui,
                Kind::Error,
                &tr.t("gui-overview-scan-failed"),
                &words::opt(tr, &stored.error)
                    .unwrap_or_else(|| tr.t("gui-overview-scan-failed-body")),
                &[(&tr.t("gui-overview-scan-again"), Variant::Outline)],
            )
            .is_some()
        {
            self.scan_stored(client);
        }
        if rows.is_empty() {
            return;
        }
        let mut cancel = false;
        Frame::new()
            .fill(c().card)
            .stroke(Stroke::new(1.0, c().border))
            .corner_radius(8)
            .inner_margin(Margin::symmetric(24, 14))
            .show(ui, |ui| {
                ui.set_width(ui.available_width());
                ui.spacing_mut().item_spacing.y = 14.0;
                for (i, (job, cancels)) in rows.iter().enumerate() {
                    if i > 0 {
                        theme::rule(ui);
                    }
                    let cancel_label = tr.t("gui-action-cancel");
                    let buttons: &[Action<'_>] = if *cancels {
                        &[(&cancel_label, Variant::Ghost)]
                    } else {
                        &[]
                    };
                    if jobs::job_row(ui, job, buttons).is_some() {
                        cancel = true;
                    }
                }
            });
        if cancel {
            self.cancel(client);
        }
    }
}

/// What the details ask of the session.
enum Details {
    None,
    /// Count the terms of this field.
    Count(String),
    /// Select this top term.
    Term(i32),
    /// Hand this over to the terms.
    Terms(Show),
    /// The documents that store this field, on the documents.
    Storing(String),
    /// Search this, on the search.
    Search(search::Show),
    /// Analyze for this field, on the analysis.
    Analyze(String),
    /// Export this field's terms.
    Export(String),
}

/// The fields table's columns.
#[derive(Clone, Copy, PartialEq, Eq, Debug)]
enum Col {
    Number,
    Name,
    Postings,
    DocValues,
    PointsVector,
    Terms,
    Share,
    Stored,
}

impl Col {
    /// The sort a click on the column's header asks for; the share sorts as the terms do.
    fn sort(self) -> Option<OverviewSort> {
        Some(match self {
            Col::Number => OverviewSort::Number,
            Col::Name => OverviewSort::Name,
            Col::Postings => OverviewSort::Postings,
            Col::DocValues => OverviewSort::DocValues,
            Col::PointsVector => OverviewSort::PointsVector,
            Col::Terms | Col::Share => OverviewSort::Terms,
            Col::Stored => OverviewSort::Stored,
        })
    }
}

/// Below this width, the table leaves out the doc values, the points and vectors, and the share.
const NARROW: f32 = 594.0;

/// The titles of the fields' columns, in the language.
fn titles(tr: &Tr) -> [String; 6] {
    [
        tr.t("common-column-name"),
        tr.t("common-column-postings"),
        tr.t("common-column-doc-values"),
        tr.t("gui-overview-points-vector"),
        tr.t("common-column-terms"),
        tr.t("common-column-stored"),
    ]
}

/// The columns of a table `width` wide.
fn columns<'a>(width: f32, titles: &'a [String; 6]) -> Vec<(Col, Column<'a>)> {
    let wide = width >= NARROW;
    let mut columns = vec![
        (Col::Number, Column::left("#", Width::Fixed(36.0))),
        (Col::Name, Column::left(&titles[0], Width::Fill(1.0))),
        (Col::Postings, Column::left(&titles[1], Width::Fixed(70.0))),
    ];
    if wide {
        columns.push((
            Col::DocValues,
            Column::left(&titles[2], Width::Fixed(102.0)),
        ));
        columns.push((
            Col::PointsVector,
            Column::left(&titles[3], Width::Fixed(92.0)),
        ));
    }
    columns.push((Col::Terms, Column::right(&titles[4], Width::Fixed(62.0))));
    if wide {
        columns.push((Col::Share, Column::right("%", Width::Fixed(48.0))));
    }
    columns.push((Col::Stored, Column::right(&titles[5], Width::Fixed(58.0))));
    columns
}

/// The column that shows `sort`.
fn sort_column(columns: &[(Col, Column<'_>)], sort: OverviewSort) -> Option<usize> {
    columns.iter().position(|(col, _)| col.sort() == Some(sort))
}

/// The field a row shows.
fn field<'a>(view: &'a OverviewView, row: &OverviewRow) -> Option<&'a IndexField> {
    usize::try_from(row.field)
        .ok()
        .and_then(|i| view.stats.fields.get(i))
}

/// A field's row as text, column by column, for its copy menu.
fn field_texts(
    tr: &crate::i18n::Tr,
    view: &OverviewView,
    row: &OverviewRow,
    columns: &[(Col, Column<'_>)],
) -> Vec<String> {
    let Some(field) = field(view, row) else {
        return Vec::new();
    };
    let postings = format::has_postings(field);
    columns
        .iter()
        .map(|(col, _)| match col {
            Col::Number => field.number.to_string(),
            Col::Name => field.name.clone(),
            Col::Postings => format::postings(tr, field.index_options),
            Col::DocValues => format::doc_values(tr, field.doc_values_type),
            Col::PointsVector => format::points_or_vector(field),
            Col::Terms => terms_cell(tr, row, postings),
            Col::Share => share_cell(row, postings, view.total_terms),
            Col::Stored => stored_cell(tr, view, row),
        })
        .collect()
}

/// The selected row and its field.
fn selected(view: &OverviewView) -> Option<(&OverviewRow, &IndexField)> {
    let row = view.rows.get(usize::try_from(view.selected_row?).ok()?)?;
    Some((row, field(view, row)?))
}

/// What a click on `clicked`'s header asks for: the same column turns its sort around, another
/// starts in its own direction, which leia knows (the largest counts first).
fn sort_after_click(
    sort: OverviewSort,
    descending: bool,
    clicked: OverviewSort,
) -> (OverviewSort, Option<bool>) {
    if clicked == sort {
        (sort, Some(!descending))
    } else {
        (clicked, None)
    }
}

/// The sort after `sort`, as Ctrl+S cycles them (the TUI's `s`).
fn next_sort(sort: OverviewSort) -> OverviewSort {
    match sort {
        OverviewSort::Number => OverviewSort::Name,
        OverviewSort::Name => OverviewSort::Terms,
        OverviewSort::Terms => OverviewSort::Stored,
        OverviewSort::Stored
        | OverviewSort::Postings
        | OverviewSort::DocValues
        | OverviewSort::PointsVector => OverviewSort::Number,
    }
}

/// The next number of top terms up or down from `top_n`, or `top_n` at either end.
fn step_top_n(top_n: i32, up: bool) -> i32 {
    if up {
        TOP_N_STEPS
            .iter()
            .copied()
            .find(|&n| n > top_n)
            .unwrap_or(top_n)
    } else {
        TOP_N_STEPS
            .iter()
            .rev()
            .copied()
            .find(|&n| n < top_n)
            .unwrap_or(top_n)
    }
}

/// The fields that need their terms counted, in field order, by name.
fn fields_to_scan(view: &OverviewView) -> Vec<String> {
    let mut rows: Vec<&OverviewRow> = view.rows.iter().filter(|r| r.needs_scan).collect();
    rows.sort_by_key(|r| r.field);
    rows.iter()
        .filter_map(|r| field(view, r))
        .map(|f| f.name.clone())
        .collect()
}

impl OverviewScreen {
    /// The stored fields the overview's scan found, once it is done: the search's hits show these,
    /// and its regex scans them (SE-4 from OV-4).
    pub fn stored_field_names(&self) -> Option<Vec<String>> {
        let view = self.session.view()?;
        let stored = view.stored_fields.as_ref()?;
        if stored.state != StoredFieldsScanState::Done {
            return None;
        }
        let mut names: Vec<String> = Vec::new();
        for field in stored.fields.as_ref().map_or(&[][..], |f| &f.fields[..]) {
            if !names.contains(&field.name) {
                names.push(field.name.clone());
            }
        }
        Some(names)
    }
}

fn stored_state(view: &OverviewView) -> Option<StoredFieldsScanState> {
    view.stored_fields.as_ref().map(|s| s.state)
}

/// The term scan that runs, with how many fields wait behind it.
fn term_job(tr: &crate::i18n::Tr, view: &OverviewView) -> Option<Job> {
    let running = view
        .rows
        .iter()
        .find(|r| r.scan == TermScanState::Running)?;
    let name =
        field(view, running).map_or_else(|| tr.t("gui-overview-a-field"), |f| f.name.clone());
    let queued = view
        .rows
        .iter()
        .filter(|r| r.scan == TermScanState::Queued)
        .count();
    let mut detail = format::counted(tr, "common-count-terms", running.terms_scanned.unwrap_or(0));
    if queued > 0 {
        detail.push_str(" · ");
        detail.push_str(&format::counted(tr, "gui-overview-queued-count", queued));
    }
    Some(Job {
        label: tr.t_args("gui-overview-counting-of", &[Arg::text("field", name)]),
        fraction: None,
        detail,
        place: None,
        link: None,
        failed: false,
        done: false,
    })
}

/// A row's Terms cell: its count, how far its scan is, or why there is none.
fn terms_cell(tr: &crate::i18n::Tr, row: &OverviewRow, postings: bool) -> String {
    if !postings {
        return NONE.into();
    }
    match row.scan {
        TermScanState::NotScanned => "?".into(),
        TermScanState::Queued => tr.t("common-queued"),
        TermScanState::Running => format!("{}…", num(tr, row.terms_scanned.unwrap_or(0))),
        TermScanState::Done => num(tr, row.unique_terms.unwrap_or(0)),
        TermScanState::Failed => tr.t("common-failed"),
    }
}

/// A row's share of all terms, as Luke shows it, once every field is counted.
fn share_cell(row: &OverviewRow, postings: bool, total: Option<i64>) -> String {
    match (postings, total) {
        (false, _) => NONE.into(),
        (true, None) => "?".into(),
        (true, Some(total)) => format::percent(row.unique_terms.unwrap_or(0), total, 2),
    }
}

/// A row's Stored cell: `?` before the scan, `…` while it runs, `—` if no document stores it.
fn stored_cell(tr: &crate::i18n::Tr, view: &OverviewView, row: &OverviewRow) -> String {
    match stored_state(view) {
        None => "?".into(),
        Some(StoredFieldsScanState::Running) => "…".into(),
        Some(StoredFieldsScanState::Failed) => tr.t("common-failed"),
        Some(StoredFieldsScanState::Done) => {
            row.stored_docs.map_or_else(|| NONE.into(), |n| num(tr, n))
        }
    }
}

/// What the details show of the selected field below its head.
#[derive(Debug)]
enum Panel<'a> {
    /// No field selected.
    Nothing,
    /// The field has no postings, so no terms.
    NoPostings,
    /// Not counted yet, or no longer enough top terms; with why the last count failed.
    Count(Option<&'a Message>),
    Queued,
    Running(i64),
    /// Its top terms; `more` once they are fewer than the top N asks for.
    Top {
        top: &'a OverviewTopTerms,
        more: bool,
    },
}

fn panel(view: &OverviewView) -> Panel<'_> {
    let Some((row, field)) = selected(view) else {
        return Panel::Nothing;
    };
    if !format::has_postings(field) {
        return Panel::NoPostings;
    }
    match row.scan {
        TermScanState::Queued => Panel::Queued,
        TermScanState::Running => Panel::Running(row.terms_scanned.unwrap_or(0)),
        TermScanState::Failed => Panel::Count(row.error.as_ref()),
        TermScanState::NotScanned => Panel::Count(None),
        TermScanState::Done => match &view.top_terms {
            Some(top) if top.field == row.field => Panel::Top {
                top,
                more: row.needs_scan,
            },
            _ => Panel::Count(None),
        },
    }
}

// --- Drawing --------------------------------------------------------------------------------------

/// The path (below the home folder as `~`), the `Directory` and the Lucene that reads it.
fn subtitle(
    tr: &Tr,
    stats: &crate::protocol::GetIndexStatsResult,
    runtime: &str,
    server: Option<&str>,
) -> String {
    let mut args = vec![
        Arg::text("path", crate::format::tilde(&stats.path)),
        Arg::text("directory", &stats.directory_impl),
        Arg::text("runtime", runtime),
    ];
    match server.filter(|s| !s.is_empty()) {
        Some(server) => {
            args.push(Arg::text("server", server));
            tr.t_args("gui-overview-subtitle-server", &args)
        }
        None => tr.t_args("gui-overview-subtitle", &args),
    }
}

fn header(ui: &mut Ui, view: &OverviewView, opened: &OpenIndexResult) {
    let stats = &view.stats;
    let tr = &crate::words::tr(ui.ctx());
    let sub = subtitle(tr, stats, &opened.lucene_runtime, opened.server.as_deref());
    theme::page_header(ui, &Nav::Overview.title(tr), &sub);
    if let [index] = stats.indexes.as_slice()
        && !index.user_data.is_empty()
    {
        let mut data: Vec<_> = index.user_data.iter().collect();
        data.sort();
        let line = data
            .iter()
            .map(|(k, v)| format!("{k} {v}"))
            .collect::<Vec<_>>()
            .join(" · ");
        ui.add_space(-16.0);
        theme::truncated(ui, line, 12.0, c().faint_fg, false);
    }
}

/// The four numbers of the index (OV-1): documents, segments, Lucene and terms.
fn statistics(ui: &mut Ui, view: &OverviewView) {
    let tr = &crate::words::tr(ui.ctx());
    let stats = &view.stats;
    let single = (stats.indexes.len() == 1).then(|| &stats.indexes[0]);
    let deleted = stats.max_doc - stats.num_docs;
    let deleted = i64::from(deleted);
    let documents = (
        tr.t("common-place-documents"),
        num(tr, stats.num_docs),
        match single {
            Some(_) => tr.t_args(
                "gui-overview-deleted-of",
                &[
                    Arg::number("deleted", deleted),
                    Arg::number("count", i64::from(stats.max_doc)),
                ],
            ),
            None => tr.t_args(
                "gui-overview-deleted-indexes",
                &[
                    Arg::number("deleted", deleted),
                    Arg::text(
                        "indexes",
                        format::counted(tr, "common-count-indexes", stats.indexes.len()),
                    ),
                ],
            ),
        },
    );
    let differ = schema_count(tr, view);
    let segments = (
        tr.t("common-column-segments"),
        num(tr, stats.segment_count),
        match single {
            Some(i) if stats.segment_count == 1 => tr.t_args(
                "gui-overview-merged",
                &[Arg::text("file", &i.segments_file)],
            ),
            Some(i) => tr.t_args(
                "gui-overview-generation",
                &[
                    Arg::text("file", &i.segments_file),
                    Arg::text("generation", i.generation.to_string()),
                ],
            ),
            None => format::counted(tr, "gui-overview-in-commits", stats.indexes.len()),
        },
    );
    // The fields that differ across the segments (OV-5) say so in place of the commit.
    let segments = match differ {
        Some(differ) => (segments.0, segments.1, differ),
        None => segments,
    };
    let differs = view.schema.as_ref().is_some_and(|s| s.fields > 0);
    let lucene_title = tr.t("common-column-lucene");
    let lucene = match stats.indexes.first() {
        Some(first) => {
            let mut sub = tr.t_args(
                "gui-overview-created-by",
                &[Arg::text("major", first.created_version_major.to_string())],
            );
            if let Some(oldest) = &first.min_segment_lucene_version
                && single.is_some()
            {
                sub.push_str(" · ");
                sub.push_str(&tr.t_args(
                    "gui-overview-oldest-segment",
                    &[Arg::text("version", oldest)],
                ));
            }
            (lucene_title, first.commit_lucene_version.clone(), sub)
        }
        None => (lucene_title, NONE.into(), String::new()),
    };
    let with_postings = stats
        .fields
        .iter()
        .filter(|f| format::has_postings(f))
        .count();
    let terms = match view.total_terms {
        Some(total) => (
            tr.t("common-column-terms"),
            num(tr, total),
            format::counted(tr, "gui-overview-fields-with-postings", with_postings),
        ),
        None => (
            tr.t("common-column-terms"),
            "?".into(),
            tr.t("gui-overview-count-to-know"),
        ),
    };
    // Only the segments' sub-line can be a warning.
    let cards = [
        (documents, false),
        (segments, differs),
        (lucene, false),
        (terms, false),
    ];
    let per_row = if ui.available_width() < STACKED { 2 } else { 4 };
    let gap = 12.0;
    let width = (ui.available_width() - gap * (per_row as f32 - 1.0)) / per_row as f32;
    ui.vertical(|ui| {
        ui.spacing_mut().item_spacing.y = gap;
        for chunk in cards.chunks(per_row) {
            ui.horizontal(|ui| {
                ui.spacing_mut().item_spacing.x = gap;
                for ((label, value, sub), warn) in chunk {
                    stat(ui, width, label, value, sub, *warn);
                }
            });
        }
    });
}

fn stat(ui: &mut Ui, width: f32, label: &str, value: &str, sub: &str, warn: bool) {
    Frame::new()
        .fill(c().card)
        .stroke(Stroke::new(1.0, c().border))
        .corner_radius(8)
        .inner_margin(Margin::symmetric(14, 12))
        .show(ui, |ui| {
            ui.set_width(width - 28.0);
            ui.vertical(|ui| {
                ui.spacing_mut().item_spacing.y = 4.0;
                theme::label(ui, label, 12.0, c().muted_fg, true);
                theme::label(ui, value, 20.0, c().fg, true);
                let color = if warn { c().amber } else { c().muted_fg };
                theme::truncated(ui, sub, 12.0, color, false);
            });
        });
}

/// How many fields differ across the segments (OV-5), once the check found some.
fn schema_count(tr: &Tr, view: &OverviewView) -> Option<String> {
    view.schema
        .as_ref()
        .filter(|schema| schema.fields > 0)
        .map(|schema| format::counted(tr, "gui-overview-schema-differs", schema.fields))
}

/// The index's own findings across its segments (OV-5), or why the check failed; nothing if
/// the segments agree.
fn schema_callout(ui: &mut Ui, tr: &Tr, view: &OverviewView) {
    let Some(schema) = &view.schema else {
        return;
    };
    if let Some(error) = &schema.error {
        alert(
            ui,
            Kind::Error,
            &tr.t("gui-overview-schema-failed"),
            &words::text(tr, error),
            &[],
        );
        return;
    }
    if schema.index.is_empty() {
        return;
    }
    Frame::new()
        .fill(c().card)
        .stroke(Stroke::new(1.0, c().amber))
        .corner_radius(8)
        .inner_margin(Margin::symmetric(14, 12))
        .show(ui, |ui| {
            ui.set_width(ui.available_width());
            ui.spacing_mut().item_spacing.y = 8.0;
            theme::label(ui, tr.t("gui-overview-schema-index"), 13.0, c().fg, true);
            findings(ui, tr, &schema.index);
        });
}

/// Findings of the schema across segments, each with a warning icon and wrapped beside it.
fn findings(ui: &mut Ui, tr: &Tr, findings: &[Message]) {
    ui.vertical(|ui| {
        ui.spacing_mut().item_spacing.y = 6.0;
        for finding in findings {
            ui.horizontal_top(|ui| {
                ui.spacing_mut().item_spacing.x = 8.0;
                theme::icon(ui, icons::ALERT_TRIANGLE, 13.0, c().amber);
                theme::paragraph(ui, words::text(tr, finding), 12.0, c().fg);
            });
        }
    });
}

/// The selected field's findings across the segments (OV-5), a block of its own before its
/// top terms; nothing if it agrees.
fn field_schema(ui: &mut Ui, tr: &Tr, row: &OverviewRow) {
    if row.schema.is_empty() {
        return;
    }
    ui.vertical(|ui| {
        ui.spacing_mut().item_spacing.y = 8.0;
        theme::label(ui, tr.t("gui-overview-schema"), 13.0, c().fg, true);
        findings(ui, tr, &row.schema);
    });
    theme::rule(ui);
}

/// The index directories opened as one, and those skipped with why.
fn indexes(ui: &mut Ui, view: &OverviewView) {
    let tr = &crate::words::tr(ui.ctx());
    let root = view.stats.path.trim_end_matches('/');
    if view.stats.indexes.len() > 1 {
        Frame::new()
            .fill(c().card)
            .stroke(Stroke::new(1.0, c().border))
            .corner_radius(8)
            .inner_margin(Margin::symmetric(16, 12))
            .show(ui, |ui| {
                ui.set_width(ui.available_width());
                ui.spacing_mut().item_spacing.y = 10.0;
                for index in &view.stats.indexes {
                    let path = index
                        .path
                        .strip_prefix(root)
                        .map(|p| p.trim_start_matches('/'))
                        .filter(|p| !p.is_empty())
                        .unwrap_or(&index.path);
                    theme::row(ui, 18.0, |ui| {
                        ui.spacing_mut().item_spacing.x = 10.0;
                        theme::icon(ui, icons::DATABASE, 13.0, c().muted_fg);
                        cell(ui, 220.0, path, 13.0, c().fg);
                        cell(
                            ui,
                            140.0,
                            &format::counted(tr, "gui-count-documents", index.num_docs),
                            12.0,
                            c().muted_fg,
                        );
                        cell(
                            ui,
                            100.0,
                            &format::counted(tr, "common-count-segments", index.segment_count),
                            12.0,
                            c().muted_fg,
                        );
                        theme::label(
                            ui,
                            tr.t_args(
                                "gui-lucene",
                                &[Arg::text("version", &index.commit_lucene_version)],
                            ),
                            12.0,
                            c().muted_fg,
                            false,
                        );
                    });
                }
            });
    }
    for skipped in &view.skipped {
        let path = skipped
            .path
            .strip_prefix(root)
            .map(|p| p.trim_start_matches('/'))
            .unwrap_or(&skipped.path);
        alert(
            ui,
            Kind::Neutral,
            &tr.t_args("gui-overview-skipped", &[Arg::text("path", path)]),
            &skipped.message,
            &[],
        );
    }
}

/// A label in a fixed width, cut short if it doesn't fit.
fn cell(ui: &mut Ui, width: f32, text: &str, size: f32, color: egui::Color32) {
    ui.allocate_ui_with_layout(
        vec2(width, 18.0),
        Layout::left_to_right(Align::Center),
        |ui| {
            ui.set_width(width);
            theme::truncated(ui, text, size, color, false);
        },
    );
}

/// The fields' table's height: beside the details, down to the page's bottom (`room`), or the
/// rows alone where they are fewer; below them, the rows alone up to a few, else a fixed height.
fn fields_height(rows: usize, stacked: bool, room: f32) -> Height {
    let whole = HEADER + 1.0 + rows as f32 * ROW;
    let most = if stacked { MIN_FIELDS } else { room };
    if whole <= most {
        Height::Auto
    } else {
        Height::Fixed(most)
    }
}

/// The fields (OV-2), sorted by a header.
/// Draws the fields; answers what the table asks for, and its columns.
fn fields_table(
    ui: &mut Ui,
    view: &OverviewView,
    stacked: bool,
) -> (leia_widgets::table::TableResponse, Vec<Col>) {
    let tr = &crate::words::tr(ui.ctx());
    ui.spacing_mut().item_spacing.y = 10.0;
    let names = titles(&crate::words::tr(ui.ctx()));
    let columns = columns(ui.available_width(), &names);
    let titles: Vec<Column<'_>> = columns.iter().map(|(_, c)| *c).collect();
    // The session sorts the fields, as the TUI's s does.
    let sorted = sort_column(&columns, view.sort).map(|column| Sort {
        column,
        descending: view.descending,
    });
    let caption = fields_caption(tr, view);
    let table = |ui: &mut Ui, height: Height| {
        let mut rows = Windowed::new(view.session, 0, &view.rows, view.rows.len())
            .selection(view.selected_row.and_then(|r| usize::try_from(r).ok()))
            .sorted(sorted, None);
        let mut answer = TableResponse::default();
        Table::new("overview-fields", &titles)
            .height(height)
            .show_copyable(
                ui,
                &mut rows,
                &mut answer,
                |ui, row, column, _| {
                    let Some(field) = field(view, row) else {
                        return;
                    };
                    let postings = format::has_postings(field);
                    let fg = c().fg;
                    let muted = c().muted_fg;
                    let faint = c().faint_fg;
                    // Cut short with "…": a language's words may be wider than the column.
                    let small = |ui: &mut Ui, s: &str| {
                        let color = if s == NONE { faint } else { muted };
                        theme::truncated(ui, s, 12.0, color, false);
                    };
                    match columns[column].0 {
                        Col::Number => {
                            theme::label(ui, field.number.to_string(), 12.0, faint, false);
                        }
                        Col::Name if row.schema.is_empty() => {
                            theme::truncated(ui, &field.name, 13.0, fg, false);
                        }
                        // Its schema differs across the segments (OV-5): the mark right after
                        // the name, which is cut short to leave it room.
                        Col::Name => {
                            let wide = ui
                                .painter()
                                .layout_no_wrap(field.name.clone(), FontId::proportional(13.0), fg)
                                .size()
                                .x;
                            let room = (ui.available_width() - MARK).max(0.0);
                            ui.allocate_ui_with_layout(
                                vec2(wide.min(room), ui.available_height()),
                                Layout::left_to_right(Align::Center),
                                |ui| theme::truncated(ui, &field.name, 13.0, fg, false),
                            );
                            theme::icon(ui, icons::ALERT_TRIANGLE, 12.0, c().amber)
                                .on_hover_text(tr.t("gui-overview-schema-mark"));
                        }
                        Col::Postings => small(ui, &format::postings(tr, field.index_options)),
                        Col::DocValues => small(ui, &format::doc_values(tr, field.doc_values_type)),
                        Col::PointsVector => small(ui, &format::points_or_vector(field)),
                        Col::Terms => {
                            let text = terms_cell(tr, row, postings);
                            if row.scan == TermScanState::Running {
                                theme::spinner(ui, 12.0);
                            }
                            let color = match row.scan {
                                TermScanState::Done if postings => fg,
                                TermScanState::Failed if postings => c().red,
                                TermScanState::Queued | TermScanState::Running => muted,
                                _ => faint,
                            };
                            let size = if row.scan == TermScanState::Done {
                                13.0
                            } else {
                                12.0
                            };
                            theme::label(ui, text, size, color, false);
                        }
                        Col::Share => {
                            let text = share_cell(row, postings, view.total_terms);
                            let color = if text == NONE || text == "?" {
                                faint
                            } else {
                                muted
                            };
                            theme::label(ui, text, 12.0, color, false);
                        }
                        Col::Stored => {
                            let text = stored_cell(tr, view, row);
                            let color = if text.starts_with(|c: char| c.is_ascii_digit()) {
                                muted
                            } else {
                                faint
                            };
                            theme::label(ui, text, 13.0, color, false);
                        }
                    }
                },
                |row| field_texts(tr, view, row, &columns),
            );
        answer
    };
    let label = |ui: &mut Ui| theme::label(ui, &caption, 12.0, c().faint_fg, false);
    // Beside the details, the table and its caption fit the page: the caption below the table as
    // high as it was last; the table takes the rest, or its rows alone where they are fewer.
    let foot = Id::unique("overview-fields-foot");
    let caption_height: f32 = ui.ctx().data(|d| d.get_temp(foot)).unwrap_or(CAPTION);
    let room = theme::room_below(ui, MIN_FIELDS);
    let answer = match fields_height(view.rows.len(), stacked, room - caption_height) {
        Height::Fixed(_) if !stacked => {
            bands::bands(
                ui,
                room,
                0.0,
                Foot::Measured(foot),
                |_| {},
                |ui, height| table(ui, Height::Fixed(height)),
                |ui| label(ui),
            )
            .1
        }
        height => {
            let answer = table(ui, height);
            label(ui);
            answer
        }
    };
    (answer, columns.iter().map(|(col, _)| *col).collect())
}

/// The fields' caption: how many, their terms once counted, and where the stored fields came from.
fn fields_caption(tr: &crate::i18n::Tr, view: &OverviewView) -> String {
    let mut caption = format::counted(tr, "common-count-fields", view.rows.len());
    if let Some(total) = view.total_terms {
        caption.push_str(" · ");
        caption.push_str(&format::counted(tr, "common-count-terms", total));
    }
    if let Some(stored) = view
        .stored_fields
        .as_ref()
        .filter(|s| s.state == StoredFieldsScanState::Done)
        .and_then(|s| s.fields.as_ref())
    {
        caption.push_str(" · ");
        caption.push_str(&tr.t_args(
            "gui-overview-stored-of",
            &[
                Arg::number("segments", i64::from(stored.segments)),
                Arg::number("cached", i64::from(stored.cached_segments)),
            ],
        ));
    }
    caption
}

/// The selected field in full, and its top terms or what stands before them (OV-3).
fn details(
    ui: &mut Ui,
    view: &OverviewView,
    features: &[Feature],
    export_blocked: Option<&str>,
    stacked: bool,
) -> Details {
    let tr = &crate::words::tr(ui.ctx());
    let top_terms = features.contains(&Feature::TopTerms);
    let terms = features.contains(&Feature::Terms);
    ui.spacing_mut().item_spacing.y = 14.0;
    let Some((row, field)) = selected(view) else {
        states::empty_state(
            ui,
            icons::LIST,
            &tr.t("gui-overview-no-field-title"),
            &tr.t("gui-overview-no-field-body"),
            &[],
        );
        return Details::None;
    };
    let (kind, export) = field_head(ui, view, row, field, features, export_blocked);
    if export {
        return Details::Export(field.name.clone());
    }
    if let Some(kind) = kind {
        return Details::Terms(Show {
            field: field.name.clone(),
            kind,
            term: None,
            node: None,
        });
    }
    theme::rule(ui);
    field_schema(ui, tr, row);
    let count_label = tr.t("gui-overview-count-terms");
    let count_button: &[Action<'_>] = if top_terms {
        &[(&count_label, Variant::Primary)]
    } else {
        &[]
    };
    let mut actions = None;
    let out = match panel(view) {
        Panel::Nothing => Details::None,
        Panel::NoPostings => {
            states::empty_state(
                ui,
                icons::BAN,
                &tr.t("gui-overview-no-terms"),
                &tr.t_args(
                    "gui-overview-no-postings",
                    &[Arg::text("field", &field.name)],
                ),
                &[],
            );
            Details::None
        }
        Panel::Count(error) => {
            let clicked = if let Some(error) = error {
                alert(
                    ui,
                    Kind::Error,
                    &tr.t("gui-overview-count-failed"),
                    &words::text(tr, error),
                    &[(&tr.t("gui-overview-count-again"), Variant::Outline)],
                )
            } else {
                let body = if top_terms {
                    tr.t_args(
                        "gui-overview-count-body",
                        &[
                            Arg::text("field", &field.name),
                            Arg::number("n", i64::from(view.top_n)),
                            Arg::key("key", "Enter"),
                        ],
                    )
                } else {
                    tr.t("gui-overview-no-count")
                };
                ui.add_space(12.0);
                states::empty_state(
                    ui,
                    icons::LIST,
                    &tr.t("gui-overview-not-counted"),
                    &body,
                    count_button,
                )
            };
            if clicked.is_some() && top_terms {
                Details::Count(field.name.clone())
            } else {
                Details::None
            }
        }
        Panel::Queued => {
            ui.add_space(12.0);
            states::empty_state(
                ui,
                icons::LIST,
                &tr.t("gui-overview-queued"),
                &tr.t_args(
                    "gui-overview-queued-body",
                    &[Arg::text("field", &field.name)],
                ),
                &[],
            );
            Details::None
        }
        Panel::Running(scanned) => {
            ui.add_space(12.0);
            states::empty_state(
                ui,
                icons::LOADER,
                &tr.t("gui-overview-counting"),
                &tr.t_args(
                    "gui-overview-counting-body",
                    &[Arg::number("count", scanned)],
                ),
                &[],
            );
            Details::None
        }
        Panel::Top { top, more } => {
            let search = features.contains(&Feature::TermSearch);
            let flags = (more && top_terms, terms, search);
            if stacked {
                top_terms_list(ui, view, field, top, flags, None)
            } else {
                // Beside the fields, down to the page's bottom, the actions below the top terms.
                let ((), out, asked) = bands::bands(
                    ui,
                    theme::room_below(ui, MIN_TOP_TERMS),
                    0.0,
                    Foot::Measured(Id::unique("overview-details-foot")),
                    |_| {},
                    |ui, height| {
                        ui.spacing_mut().item_spacing.y = 14.0;
                        top_terms_list(ui, view, field, top, flags, Some(height))
                    },
                    |ui| field_actions(ui, view, row, field, features),
                );
                actions = Some(asked);
                out
            }
        }
    };
    let (storing, analyze) =
        actions.unwrap_or_else(|| field_actions(ui, view, row, field, features));
    if storing {
        Details::Storing(field.name.clone())
    } else if analyze {
        Details::Analyze(field.name.clone())
    } else {
        out
    }
}

/// The field's actions below its top terms: the documents that store it, and its analysis. Side
/// by side while both fit, else one below the other, each with the field's name cut short where
/// it would run past the panel's edge.
fn field_actions(
    ui: &mut Ui,
    view: &OverviewView,
    row: &OverviewRow,
    field: &IndexField,
    features: &[Feature],
) -> (bool, bool) {
    let tr = &crate::words::tr(ui.ctx());
    let label = |key: &'static str| move |name: &str| tr.t_args(key, &[Arg::text("field", name)]);
    let (storing, analyze) = (
        label("gui-overview-storing"),
        label("gui-overview-analyze-for"),
    );
    let gap = 8.0;
    let width = |l: String| Button::new(&l).size(Size::Small).width(ui);
    let beside = width(storing(&field.name)) + gap + width(analyze(&field.name));
    if beside <= ui.available_width() {
        return ui
            .horizontal(|ui| {
                ui.spacing_mut().item_spacing.x = gap;
                (
                    storing_button(ui, view, row, field, features, &storing(&field.name)),
                    analyze_button(ui, field, &analyze(&field.name)),
                )
            })
            .inner;
    }
    ui.vertical(|ui| {
        ui.spacing_mut().item_spacing.y = gap;
        let max = ui.available_width();
        let fit = |ui: &Ui, label: &dyn Fn(&str) -> String| {
            button::fitted(ui, Size::Small, max, &field.name, label)
        };
        let storing = fit(ui, &storing);
        let analyze = fit(ui, &analyze);
        (
            storing_button(ui, view, row, field, features, &storing),
            analyze_button(ui, field, &analyze),
        )
    })
    .inner
}

/// Whether a field's terms can be exported: it has terms, and the runtime exports them.
fn exports_terms(field: &IndexField, features: &[Feature]) -> bool {
    field.terms.is_some() && features.contains(&Feature::ExportTerms)
}

/// The field's terms to a file (XC-1 from OV-2); disabled while another export runs.
fn export_button(ui: &mut Ui, field: &str, blocked: Option<&str>) -> bool {
    let tr = &crate::words::tr(ui.ctx());
    let button = ui
        .add_enabled_ui(blocked.is_none(), |ui| {
            theme::small_button(ui, &tr.t("gui-action-export-dialog"), Variant::Ghost)
        })
        .inner
        .on_hover_text(tr.t_args("gui-overview-export-tip", &[Arg::text("field", field)]));
    // `blocked` is the key of its words, as `ExportWindow::blocked` answers.
    let button = match blocked {
        Some(why) => {
            button.on_disabled_hover_text(tr.t_args(why, &[Arg::key("key", "Ctrl+Shift+J")]))
        }
        None => button,
    };
    button.clicked()
}

/// The field on the analysis (AN-4 from OV-2): what its analyzer makes of a text; only an indexed
/// field has one. `label` names the field, cut short if need be: the tip then names it whole.
fn analyze_button(ui: &mut Ui, field: &IndexField, label: &str) -> bool {
    let tr = &crate::words::tr(ui.ctx());
    let indexed = field.index_options != IndexOptions::None;
    let name = [Arg::text("field", &field.name)];
    let tip = whole_in_tip(
        tr.t("gui-overview-analyze-tip"),
        label,
        tr.t_args("gui-overview-analyze-for", &name),
    );
    ui.add_enabled_ui(indexed, |ui| theme::small_button(ui, label, Variant::Ghost))
        .inner
        .on_hover_text(tip)
        .on_disabled_hover_text(tr.t_args("gui-overview-not-indexed", &name))
        .clicked()
}

/// A button's tip, below its label whole where the button shows it cut short.
fn whole_in_tip(tip: String, shown: &str, whole: String) -> String {
    if shown == whole {
        tip
    } else {
        format!("{whole}\n{tip}")
    }
}

/// The documents that store the field, on the documents (DO-7 from OV-4): refused once the stored
/// fields scan found it in none.
fn storing_button(
    ui: &mut Ui,
    view: &OverviewView,
    row: &OverviewRow,
    field: &IndexField,
    features: &[Feature],
    label: &str,
) -> bool {
    let supported =
        features.contains(&Feature::StoredFields) && features.contains(&Feature::Filter);
    let none = stored_state(view) == Some(StoredFieldsScanState::Done) && row.stored_docs.is_none();
    let tr = &crate::words::tr(ui.ctx());
    let name = [Arg::text("field", &field.name)];
    let button = ui
        .add_enabled_ui(supported && !none, |ui| {
            theme::small_button(ui, label, Variant::Ghost)
        })
        .inner;
    let why = if supported {
        tr.t_args("gui-overview-stored-in-none", &name)
    } else {
        tr.t("gui-overview-no-stored-filter")
    };
    button
        .on_hover_text(whole_in_tip(
            tr.t("gui-overview-storing-tip"),
            label,
            tr.t_args("gui-overview-storing", &name),
        ))
        .on_disabled_hover_text(why)
        .clicked()
}

/// The selected field's name, what it holds and its numbers, with its hand-off to the terms;
/// answers the kind of row the hand-off asks for.
fn field_head(
    ui: &mut Ui,
    view: &OverviewView,
    row: &OverviewRow,
    field: &IndexField,
    features: &[Feature],
    export_blocked: Option<&str>,
) -> (Option<TermsRowKind>, bool) {
    let tr = &crate::words::tr(ui.ctx());
    ui.vertical(|ui| {
        ui.spacing_mut().item_spacing.y = 4.0;
        let kind = terms::kind_of(field, features);
        // Right to left: the button keeps its room, and the name takes what is left.
        let clicked = theme::row(ui, 28.0, |ui| {
            ui.with_layout(Layout::right_to_left(Align::Center), |ui| {
                let clicked = kind.filter(|kind| {
                    let title = terms::kind_title(tr, *kind);
                    theme::small_button(ui, &title, Variant::Outline)
                        .on_hover_text(tr.t_args(
                            "gui-overview-on-terms",
                            &[Arg::text("kind", &title), Arg::text("field", &field.name)],
                        ))
                        .clicked()
                });
                let export = exports_terms(field, features)
                    && export_button(ui, &field.name, export_blocked);
                ui.with_layout(Layout::left_to_right(Align::Center), |ui| {
                    theme::truncated(ui, &field.name, 16.0, c().fg, true);
                });
                (clicked, export)
            })
            .inner
        });
        theme::paragraph(ui, format::kinds(tr, field), 12.0, c().muted_fg);
        ui.add_space(6.0);
        let max_doc = i64::from(view.stats.max_doc);
        if let Some(terms) = &field.terms {
            prop(
                ui,
                &tr.t("common-place-documents"),
                &format!(
                    "{} · {} %",
                    num(tr, terms.doc_count),
                    format::percent(i64::from(terms.doc_count), max_doc, 1)
                ),
            );
            prop(
                ui,
                &tr.t("common-sum-doc-freq"),
                &num(tr, terms.sum_doc_freq),
            );
            if terms.sum_total_term_freq >= 0 {
                prop(
                    ui,
                    &tr.t("common-sum-term-freq"),
                    &num(tr, terms.sum_total_term_freq),
                );
            }
        }
        if stored_state(view) == Some(StoredFieldsScanState::Done) {
            let stored = row.stored_docs.map_or_else(
                || tr.t("gui-overview-no-document"),
                |n| format::counted(tr, "gui-count-documents", n),
            );
            prop(ui, &tr.t("gui-overview-stored-in"), &stored);
        }
        clicked
    })
    .inner
}

fn prop(ui: &mut Ui, label: &str, value: &str) {
    theme::row(ui, 16.0, |ui| {
        ui.spacing_mut().item_spacing.x = 8.0;
        cell(ui, 92.0, label, 12.0, c().muted_fg);
        theme::label(ui, value, 12.0, c().fg, false);
    });
}

fn top_terms_list(
    ui: &mut Ui,
    view: &OverviewView,
    field: &IndexField,
    top: &OverviewTopTerms,
    (more, to_terms, to_search): (bool, bool, bool),
    room: Option<f32>,
) -> Details {
    let tr = &crate::words::tr(ui.ctx());
    let mut out = Details::None;
    let selected = usize::try_from(top.selected)
        .ok()
        .and_then(|i| top.terms.get(i));
    theme::row(ui, 28.0, |ui| {
        theme::label(
            ui,
            tr.t_args(
                "gui-overview-top-of",
                &[
                    Arg::number("shown", top.terms.len() as i64),
                    Arg::number("count", top.unique_terms),
                ],
            ),
            13.0,
            c().fg,
            true,
        );
        ui.with_layout(Layout::right_to_left(Align::Center), |ui| {
            ui.spacing_mut().item_spacing.x = 6.0;
            if more
                && theme::small_button(
                    ui,
                    &tr.t_args(
                        "gui-overview-count-top",
                        &[Arg::number("n", i64::from(view.top_n))],
                    ),
                    Variant::Outline,
                )
                .clicked()
            {
                out = Details::Count(field.name.clone());
            }
            if to_search && let Some(term) = selected {
                let search = theme::small_button(ui, &Nav::Search.title(tr), Variant::Outline)
                    .on_hover_text(tr.t_args(
                        "gui-overview-search-tip",
                        &[
                            Arg::text("term", &term.term),
                            Arg::text("field", &field.name),
                        ],
                    ));
                if search.clicked() {
                    out = Details::Search(search::Show::Term {
                        field: field.name.clone(),
                        term: BytesValue {
                            value: term.term.clone(),
                            binary: term.binary,
                        },
                    });
                }
            }
        });
    });
    if top.terms.is_empty() {
        states::empty_state(
            ui,
            icons::INBOX,
            &tr.t("gui-overview-no-terms"),
            &tr.t_args("gui-overview-no-live", &[Arg::text("field", &field.name)]),
            &[],
        );
        return out;
    }
    // By rank, the order the count found them in, unless a title sorts them.
    let ranked: Vec<(usize, &TopTerm)> = top.terms.iter().enumerate().collect();
    let mut rows = WholeRows::new(
        &ranked,
        |(rank, term): &(usize, &TopTerm), column| match column {
            0 => SortKey::int(*rank),
            1 => SortKey::text(term.term.as_str()),
            2 => SortKey::int(term.doc_freq),
            _ => SortKey::int(term.total_term_freq),
        },
    )
    .list(view.session * 1000 + i64::from(top.field))
    .selection(usize::try_from(top.selected).ok());
    // Beside the fields, what the pane's `room` leaves below the head; below them, a fixed height.
    let height = match room {
        Some(_) => (ui.max_rect().bottom() - ui.cursor().top()).max(HEADER + 1.0 + 3.0 * ROW),
        None => MIN_TOP_TERMS,
    };
    let titles = [
        tr.t("common-column-term"),
        tr.t("common-column-docs"),
        tr.t("common-column-freq"),
    ];
    let columns = [
        Column::left("#", Width::Fixed(32.0)),
        Column::left(&titles[0], Width::Fill(1.0)),
        Column::right(&titles[1], Width::Fixed(64.0)),
        Column::right(&titles[2], Width::Fixed(64.0)),
    ];
    let mut answer = TableResponse::default();
    Table::new("overview-top-terms", &columns)
        .height(Height::Fixed(height))
        .show_copyable(
            ui,
            &mut rows,
            &mut answer,
            |ui, (rank, term): &(usize, &TopTerm), column, _| match column {
                0 => {
                    theme::label(ui, (rank + 1).to_string(), 12.0, c().faint_fg, false);
                }
                1 => {
                    let color = if term.binary { c().muted_fg } else { c().fg };
                    theme::truncated(ui, &term.term, 13.0, color, false);
                }
                2 => {
                    theme::label(ui, num(tr, term.doc_freq), 13.0, c().muted_fg, false);
                }
                _ => {
                    theme::label(ui, num(tr, term.total_term_freq), 13.0, c().muted_fg, false);
                }
            },
            |(rank, term): &(usize, &TopTerm)| {
                vec![
                    (rank + 1).to_string(),
                    term.term.clone(),
                    term.doc_freq.to_string(),
                    term.total_term_freq.to_string(),
                ]
            },
        );
    if let Some(row) = answer.select
        && row as i32 != top.selected
    {
        out = Details::Term(row as i32);
    }
    // Enter on a top term: its postings, on the terms.
    if to_terms && let Some(term) = answer.activate.and_then(|row| top.terms.get(row)) {
        out = Details::Terms(Show {
            field: field.name.clone(),
            kind: TermsRowKind::Terms,
            term: Some(BytesValue {
                value: term.term.clone(),
                binary: term.binary,
            }),
            node: None,
        });
    }
    out
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn the_fields_fill_the_page_beside_the_details() {
        // Many rows: down to the page's bottom.
        assert_eq!(fields_height(100, false, 600.0), Height::Fixed(600.0));
        // Few: the rows alone.
        assert_eq!(fields_height(3, false, 600.0), Height::Auto);
        // Below the details, the page scrolls: a fixed height for many.
        assert_eq!(fields_height(100, true, 600.0), Height::Fixed(MIN_FIELDS));
        assert_eq!(fields_height(3, true, 600.0), Height::Auto);
    }
    use crate::protocol::{
        DocValuesType, GetIndexStatsResult, IndexOptions, OverviewStoredFields, TermStats,
    };

    fn field(number: i32, name: &str, postings: bool) -> IndexField {
        IndexField {
            doc_values_type: DocValuesType::None,
            has_norms: false,
            has_payloads: false,
            has_term_vectors: false,
            index_options: if postings {
                IndexOptions::Docs
            } else {
                IndexOptions::None
            },
            name: name.into(),
            number,
            point_dimension_count: 0,
            point_num_bytes: 0,
            terms: postings.then_some(TermStats {
                doc_count: 10,
                sum_doc_freq: 10,
                sum_total_term_freq: 10,
            }),
            vector_dimension: 0,
            vector_encoding: None,
            vector_similarity: None,
        }
    }

    fn row(field: i32, scan: TermScanState, needs_scan: bool) -> OverviewRow {
        OverviewRow {
            error: None,
            field,
            needs_scan,
            scan,
            schema: vec![],
            stored_docs: None,
            terms_scanned: None,
            unique_terms: (scan == TermScanState::Done).then_some(7),
        }
    }

    /// Fields `a` (postings), `b` (none), `c` (postings), shown sorted by name descending.
    fn view(rows: Vec<OverviewRow>, selected: Option<i32>) -> OverviewView {
        OverviewView {
            busy: false,
            descending: true,
            rows,
            scanning: false,
            schema: None,
            selected_row: selected,
            session: 1,
            skipped: vec![],
            sort: OverviewSort::Name,
            stats: GetIndexStatsResult {
                directory_impl: "MMapDirectory".into(),
                fields: vec![
                    field(0, "a", true),
                    field(1, "b", false),
                    field(2, "c", true),
                ],
                indexes: vec![],
                max_doc: 10,
                num_docs: 10,
                path: "/i".into(),
                segment_count: 1,
            },
            stored_fields: None,
            top_n: 50,
            top_terms: None,
            total_terms: None,
            version: 1,
        }
    }

    /// The rect the field's two actions take, drawn in a panel `width` wide, and the panel's.
    fn actions(name: &str, width: f32) -> (egui::Rect, egui::Rect) {
        let ctx = egui::Context::default();
        theme::apply(&ctx, theme::Theme::ZincDark, true);
        let field = field(0, name, true);
        let view = view(vec![row(0, TermScanState::Done, false)], Some(0));
        let features = [Feature::StoredFields, Feature::Filter];
        let mut out = (egui::Rect::NOTHING, egui::Rect::NOTHING);
        let input = egui::RawInput {
            screen_rect: Some(egui::Rect::from_min_size(
                egui::Pos2::ZERO,
                vec2(800.0, 600.0),
            )),
            ..egui::RawInput::default()
        };
        let mut output = ctx.run_ui(input, |ui| {
            ui.allocate_ui(vec2(width, 600.0), |ui| {
                ui.set_max_width(width);
                field_actions(ui, &view, &view.rows[0], &field, &features);
                out = (ui.min_rect(), ui.max_rect());
            });
        });
        output.textures_delta.clear();
        out
    }

    #[test]
    fn the_field_actions_stay_inside_the_panel_whatever_the_name() {
        let long = "a_very_long_field_name_that_no_details_panel_has_room_for_at_all";
        let (used, panel) = actions(long, 300.0);
        assert!(used.right() <= panel.right(), "{used:?} past {panel:?}");
        // One below the other.
        assert!(used.height() >= 2.0 * Size::Small.height(), "{used:?}");
    }

    #[test]
    fn short_field_actions_share_a_row() {
        let (used, panel) = actions("title", 600.0);
        assert!(used.right() <= panel.right(), "{used:?} past {panel:?}");
        assert_eq!(used.height(), Size::Small.height());
    }

    #[test]
    fn the_subtitle_shows_the_path_below_home_with_a_tilde() {
        let tr = &crate::words::english();
        let home = crate::format::leia_home().expect("a home folder");
        let mut stats = view(vec![], None).stats;
        stats.path = format!("{home}/indexes/demo");
        assert_eq!(
            subtitle(tr, &stats, "10.6.0", None),
            "~/indexes/demo · MMapDirectory · read by Lucene 10.6.0"
        );
        assert_eq!(
            subtitle(tr, &stats, "9.10.0", Some("OpenSearch 2.13.0")),
            "~/indexes/demo · MMapDirectory · read by Lucene 9.10.0 of OpenSearch 2.13.0"
        );
        stats.path = "/srv/indexes/demo".into();
        assert_eq!(
            subtitle(tr, &stats, "10.6.0", Some("")),
            "/srv/indexes/demo · MMapDirectory · read by Lucene 10.6.0"
        );
    }

    #[test]
    fn a_click_on_the_sorted_header_turns_it_around() {
        assert_eq!(
            sort_after_click(OverviewSort::Terms, true, OverviewSort::Terms),
            (OverviewSort::Terms, Some(false))
        );
        // Another column starts in its own direction, which leia knows.
        assert_eq!(
            sort_after_click(OverviewSort::Terms, true, OverviewSort::Name),
            (OverviewSort::Name, None)
        );
    }

    #[test]
    fn every_header_sorts_and_maps_to_the_sorts_in_either_width() {
        for width in [NARROW, NARROW - 1.0] {
            let names = titles(&crate::words::english());
            let columns = columns(width, &names);
            for (col, column) in &columns {
                assert!(column.sortable(), "{col:?} has a title");
                assert!(col.sort().is_some(), "{col:?} sorts");
            }
            for sort in [
                OverviewSort::Number,
                OverviewSort::Name,
                OverviewSort::Postings,
                OverviewSort::Terms,
                OverviewSort::Stored,
            ] {
                let at = sort_column(&columns, sort).expect("a column per sort");
                assert_eq!(columns[at].0.sort(), Some(sort));
            }
        }
        let names = titles(&crate::words::english());
        let wide = columns(NARROW, &names);
        for sort in [OverviewSort::DocValues, OverviewSort::PointsVector] {
            assert!(
                sort_column(&wide, sort).is_some(),
                "{sort:?} on a wide pane"
            );
        }
        assert_eq!(next_sort(OverviewSort::Stored), OverviewSort::Number);
        assert_eq!(next_sort(OverviewSort::DocValues), OverviewSort::Number);
    }

    #[test]
    fn the_top_n_steps_and_stops_at_the_ends() {
        assert_eq!(step_top_n(50, true), 100);
        assert_eq!(step_top_n(50, false), 20);
        assert_eq!(step_top_n(1000, true), 1000);
        assert_eq!(step_top_n(10, false), 10);
        // A number between the steps goes to the next one.
        assert_eq!(step_top_n(30, true), 50);
        assert_eq!(step_top_n(30, false), 20);
    }

    #[test]
    fn count_all_asks_for_the_fields_that_need_it_in_field_order() {
        let v = view(
            vec![
                row(2, TermScanState::NotScanned, true),
                row(1, TermScanState::NotScanned, false),
                row(0, TermScanState::Failed, true),
            ],
            None,
        );
        assert_eq!(fields_to_scan(&v), vec!["a".to_string(), "c".to_string()]);
    }

    #[test]
    fn the_details_say_what_stands_before_the_top_terms() {
        let rows = |scan| {
            vec![
                row(0, scan, scan != TermScanState::Done),
                row(1, TermScanState::NotScanned, false),
            ]
        };
        assert!(matches!(
            panel(&view(rows(TermScanState::Done), None)),
            Panel::Nothing
        ));
        assert!(matches!(
            panel(&view(rows(TermScanState::NotScanned), Some(1))),
            Panel::NoPostings
        ));
        assert!(matches!(
            panel(&view(rows(TermScanState::NotScanned), Some(0))),
            Panel::Count(None)
        ));
        assert!(matches!(
            panel(&view(rows(TermScanState::Queued), Some(0))),
            Panel::Queued
        ));
        let mut running = rows(TermScanState::Running);
        running[0].terms_scanned = Some(1204);
        assert!(matches!(
            panel(&view(running, Some(0))),
            Panel::Running(1204)
        ));
        let mut failed = rows(TermScanState::Failed);
        failed[0].error = Some(crate::words::verbatim("read past EOF"));
        assert!(matches!(
            panel(&view(failed, Some(0))),
            Panel::Count(Some(error)) if error.fallback == "read past EOF"
        ));
        let mut done = view(rows(TermScanState::Done), Some(0));
        done.top_terms = Some(OverviewTopTerms {
            field: 0,
            selected: 0,
            terms: vec![],
            unique_terms: 7,
        });
        assert!(matches!(
            panel(&done),
            Panel::Top {
                top: OverviewTopTerms {
                    unique_terms: 7,
                    ..
                },
                more: false
            }
        ));
        // The top terms of another field, still in the view, aren't this one's.
        done.top_terms.as_mut().unwrap().field = 2;
        assert!(matches!(panel(&done), Panel::Count(None)));
    }

    #[test]
    fn the_segments_card_counts_the_fields_whose_schema_differs() {
        let tr = &crate::words::english();
        let mut v = view(vec![row(0, TermScanState::NotScanned, true)], Some(0));
        assert_eq!(schema_count(tr, &v), None);
        v.schema = Some(crate::protocol::OverviewSchema {
            error: None,
            fields: 0,
            index: vec![crate::words::verbatim("not sorted by the index sort: _1")],
        });
        assert_eq!(schema_count(tr, &v), None);
        v.schema.as_mut().unwrap().fields = 1;
        assert_eq!(
            schema_count(tr, &v).as_deref(),
            Some("1 field differs across segments")
        );
        v.schema.as_mut().unwrap().fields = 2;
        assert_eq!(
            schema_count(tr, &v).as_deref(),
            Some("2 fields differ across segments")
        );
    }

    #[test]
    fn the_cells_say_how_far_each_scan_is() {
        let tr = &crate::words::english();
        let mut v = view(vec![row(0, TermScanState::Done, false)], None);
        let r = v.rows[0].clone();
        assert_eq!(terms_cell(tr, &r, true), "7");
        assert_eq!(terms_cell(tr, &r, false), NONE);
        assert_eq!(share_cell(&r, true, None), "?");
        assert_eq!(share_cell(&r, true, Some(28)), "25.00");
        assert_eq!(stored_cell(tr, &v, &r), "?");
        v.stored_fields = Some(OverviewStoredFields {
            docs_scanned: Some(10),
            error: None,
            fields: None,
            state: StoredFieldsScanState::Done,
        });
        assert_eq!(stored_cell(tr, &v, &r), NONE);
        let mut stored = r.clone();
        stored.stored_docs = Some(1204);
        assert_eq!(stored_cell(tr, &v, &stored), "1,204");
    }

    #[test]
    fn the_running_scan_is_a_job_with_its_queue() {
        let tr = &crate::words::english();
        let mut running = row(2, TermScanState::Running, false);
        running.terms_scanned = Some(1204);
        let v = view(
            vec![
                row(0, TermScanState::Done, false),
                running,
                row(1, TermScanState::Queued, false),
            ],
            None,
        );
        let job = term_job(tr, &v).expect("a job");
        assert_eq!(job.label, "Counting the terms of c");
        assert_eq!(job.detail, "1,204 terms · 1 queued");
        assert!(term_job(tr, &view(vec![], None)).is_none());
    }
}
