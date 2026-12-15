//! The search screen's own decisions, on views that a real leia answered on the demo index (the
//! JSON beside this file, cut short): what a hand-off is on the documents, what a mode offers, what
//! a table asks, how a hit's matches read.

use super::*;
use crate::protocol::{MatchSpan, SearchHandOff, SortValue, StartFilterParams};

fn start() -> SearchView {
    serde_json::from_str(include_str!("start.json")).expect("the start view reads")
}

fn classic() -> SearchView {
    serde_json::from_str(include_str!("classic.json")).expect("the classic view reads")
}

fn hand_off(kind: SearchHandOffKind, serial: i64) -> SearchHandOff {
    SearchHandOff {
        serial,
        kind,
        doc_id: 223,
        matches: None,
        field: Some("title".into()),
        index: Some(0),
        spans: vec![MatchSpan { start: 4, end: 8 }],
        match_count: Some(1),
        filter: Some(StartFilterParams {
            include_deleted: false,
            pattern: None,
            query: None,
            stored_field: None,
        }),
        label: Some("title:lamp".into()),
    }
}

#[test]
fn each_hand_off_is_its_own_on_the_documents() {
    let Some(documents::Show::SearchHit { doc_id, .. }) =
        hand_off_show(hand_off(SearchHandOffKind::Document, 1))
    else {
        panic!("a document hand-off shows the hit");
    };
    assert_eq!(doc_id, 223);
    let Some(documents::Show::Matches {
        field, match_count, ..
    }) = hand_off_show(hand_off(SearchHandOffKind::View, 2))
    else {
        panic!("a view hand-off opens the value");
    };
    assert_eq!((field.as_str(), match_count), ("title", 1));
    let Some(documents::Show::Filter {
        label, start_doc, ..
    }) = hand_off_show(hand_off(SearchHandOffKind::Filter, 3))
    else {
        panic!("a filter hand-off filters the documents");
    };
    assert_eq!((label.as_str(), start_doc), ("title:lamp", 223));
}

#[test]
fn a_hand_off_is_taken_once_per_serial() {
    let mut screen = SearchScreen::default();
    let mut view = classic();
    view.hand_off = Some(hand_off(SearchHandOffKind::Document, 5));
    screen.session.set_view_for_test(view.clone());
    assert!(screen.take_hand_off().is_some());
    assert!(screen.take_hand_off().is_none());
    view.hand_off = Some(hand_off(SearchHandOffKind::Document, 4));
    screen.session.set_view_for_test(view.clone());
    assert!(screen.take_hand_off().is_none(), "an older one stays taken");
    view.hand_off = Some(hand_off(SearchHandOffKind::Document, 6));
    screen.session.set_view_for_test(view);
    assert!(screen.take_hand_off().is_some());
}

#[test]
fn the_options_are_the_views_toggles() {
    let mut view = start();
    view.exact_count = true;
    view.operator = QueryOperator::And;
    let p = options(&view);
    assert!(p.exact_count);
    assert_eq!(p.operator, QueryOperator::And);
    assert_eq!(p.session, view.session);
}

#[test]
fn each_mode_has_its_settings() {
    let mut view = start();
    let forms = |view: &SearchView| forms_of(view);
    assert_eq!(
        forms(&view),
        vec![Form::Parser, Form::Scoring, Form::Fields]
    );
    view.mode = SearchMode::Like;
    assert_eq!(forms(&view), vec![Form::Like, Form::Scoring, Form::Fields]);
    view.mode = SearchMode::Regex;
    assert_eq!(forms(&view), vec![Form::Fields]);
    view.mode = SearchMode::Term;
    view.scores = false;
    assert_eq!(forms(&view), vec![Form::Fields]);
}

#[test]
fn each_mode_chooses_its_kind_of_field() {
    let mut view = start();
    assert_eq!(
        mode_fields(&crate::words::english(), &view).2.as_deref(),
        Some("title")
    );
    view.mode = SearchMode::DocValues;
    let (_, fields, field) = mode_fields(&crate::words::english(), &view);
    assert_eq!(field.as_deref(), Some("category"));
    assert!(fields.contains(&"price".to_owned()));
    view.mode = SearchMode::Knn;
    assert_eq!(
        mode_fields(&crate::words::english(), &view).2.as_deref(),
        Some("embedding")
    );
    view.mode = SearchMode::Regex;
    assert_eq!(mode_fields(&crate::words::english(), &view).2, None);
}

#[test]
fn a_header_on_a_list_leia_sorts_asks_it_and_stop_its_own_order() {
    let columns = [Some(ListColumn::Doc), None];
    let header = TableResponse {
        sort: Some(leia_widgets::table::Sort::descending(0)),
        ..TableResponse::default()
    };
    let asks = asks_of(SearchList::Hits, &columns, &header);
    assert!(matches!(
        asks[0],
        Ask::Order(SearchList::Hits, Some(ListColumn::Doc), true)
    ));
    let gap = TableResponse {
        sort: Some(leia_widgets::table::Sort::descending(1)),
        ..TableResponse::default()
    };
    assert!(asks_of(SearchList::Hits, &columns, &gap).is_empty());
    let stop = TableResponse {
        stop_sorting: true,
        ..TableResponse::default()
    };
    let asks = asks_of(SearchList::Scan, &columns, &stop);
    assert!(matches!(asks[0], Ask::Order(SearchList::Scan, None, false)));
    assert!(asks_of(SearchList::Recall, &[], &header).is_empty());
}

#[test]
fn a_scroll_and_a_select_and_enter_ask_in_that_order() {
    let response = TableResponse {
        load: Some(140),
        select: Some(3),
        activate: Some(3),
        ..TableResponse::default()
    };
    let asks = asks_of(SearchList::Hits, &[], &response);
    assert!(matches!(asks[0], Ask::Scroll(SearchList::Hits, 140)));
    assert!(matches!(asks[1], Ask::Select(SearchList::Hits, 3)));
    assert!(matches!(asks[2], Ask::Open));
    let enter = TableResponse {
        activate: Some(7),
        ..TableResponse::default()
    };
    let asks = asks_of(SearchList::Scan, &[], &enter);
    assert!(matches!(asks[0], Ask::Select(SearchList::Scan, 7)));
    assert!(matches!(asks[1], Ask::Open));
}

#[test]
fn a_hits_matches_are_its_first_passages_with_their_fields() {
    let view = classic();
    let hit = &view.submitted.as_ref().unwrap().hits.as_ref().unwrap().hits[0];
    let job = matches_job(hit, false);
    assert!(
        job.text
            .starts_with("title: Red lamp  body: …The quick notebook")
    );
    let marked: Vec<&str> = job
        .sections
        .iter()
        .filter(|s| s.format.background != egui::Color32::TRANSPARENT)
        .map(|s| marks::text_of(&job, s))
        .collect();
    assert_eq!(marked, vec!["lamp", "quick"]);
}

#[test]
fn a_hit_without_highlights_shows_its_stored_fields() {
    let view = classic();
    let mut hit = view.submitted.unwrap().hits.unwrap().hits[0].clone();
    hit.highlights.clear();
    assert_eq!(
        matches_job(&hit, true).text,
        "◆ id: doc-0223  title: Red lamp"
    );
}

#[test]
fn sort_values_read_as_numbers_terms_or_missing() {
    let mut hit = classic().submitted.unwrap().hits.unwrap().hits[0].clone();
    hit.sort_values = vec![
        SortValue {
            number: Some("495.49".into()),
            term: None,
        },
        SortValue {
            number: None,
            term: Some(BytesValue {
                binary: true,
                value: "ff00".into(),
            }),
        },
        SortValue {
            number: None,
            term: None,
        },
    ];
    assert_eq!(sort_text(&hit), "495.49 · 0xff00 · –");
}

#[test]
fn a_score_that_isnt_a_number_is_a_dash() {
    assert_eq!(score_text(&Float32::Float(2.851_427_6)), "2.8514");
    assert_eq!(score_text(&Float32::Float(f32::NAN)), NONE);
}

#[test]
fn ctrl_m_goes_through_the_indexs_modes_only() {
    let mut view = start();
    view.modes = vec![SearchMode::Classic, SearchMode::Term];
    view.mode = SearchMode::Term;
    let at = view.modes.iter().position(|m| *m == view.mode).unwrap();
    assert_eq!(view.modes[(at + 1) % view.modes.len()], SearchMode::Classic);
}

#[test]
fn explain_doc_takes_digits_below_max_doc() {
    assert_eq!(parse_doc_id("42", 500), Some(42));
    assert_eq!(parse_doc_id(" 0 ", 500), Some(0));
    assert_eq!(parse_doc_id("500", 500), None);
    assert_eq!(parse_doc_id("-1", 500), None);
    assert_eq!(parse_doc_id("4x2", 500), None);
    assert_eq!(parse_doc_id("", 500), None);
    assert_eq!(parse_doc_id("99999999999", 500), None);
}

fn explained(doc_id: i32, asked: bool) -> SearchExplain {
    SearchExplain {
        doc_id,
        asked,
        rank: None,
        explanation: None,
        error: None,
        why_not: None,
    }
}

#[test]
fn an_asked_explanation_shows_in_place_of_the_hit_unless_it_is_the_hits() {
    let mut view = classic();
    view.explain = Some(explained(400, true));
    assert_eq!(asked_explanation(&view).map(|e| e.doc_id), Some(400));

    // The selected hit (223) asked for by its id: the hit's details show it.
    view.explain = Some(explained(223, true));
    assert!(asked_explanation(&view).is_none());

    // The selected hit's own explanation.
    view.explain = Some(explained(223, false));
    assert!(asked_explanation(&view).is_none());
}

/// The search's settings popover driven through egui's input: the button's rect, and whether
/// its form is open.
struct PopoverHarness {
    ctx: egui::Context,
    screen: SearchScreen,
    view: SearchView,
    button: egui::Rect,
}

impl PopoverHarness {
    fn new() -> Self {
        let ctx = egui::Context::default();
        theme::apply(&ctx, leia_widgets::theme::Theme::ZincDark, true);
        Self {
            ctx,
            screen: SearchScreen::default(),
            view: classic(),
            button: egui::Rect::NOTHING,
        }
    }

    fn frame(&mut self, events: Vec<egui::Event>) {
        let input = egui::RawInput {
            screen_rect: Some(egui::Rect::from_min_size(
                egui::Pos2::ZERO,
                egui::vec2(1000.0, 700.0),
            )),
            events,
            ..egui::RawInput::default()
        };
        let ctx = self.ctx.clone();
        let mut button = egui::Rect::NOTHING;
        let mut output = ctx.run_ui(input, |ui| {
            ui.horizontal(|ui| {
                let mut asks = Vec::new();
                let before = ui.cursor().left();
                self.screen
                    .popover(ui, &self.view, Form::Parser, false, &mut asks);
                button = egui::Rect::from_min_max(
                    egui::pos2(before, ui.min_rect().top()),
                    egui::pos2(ui.cursor().left(), ui.min_rect().bottom()),
                );
            });
        });
        output.textures_delta.clear();
        self.button = button;
    }

    /// Clicks the button: the press and the release, then a frame for the popup to open.
    fn click(&mut self) {
        let at = self.button.center();
        let press = |pressed| egui::Event::PointerButton {
            pos: at,
            button: egui::PointerButton::Primary,
            pressed,
            modifiers: Modifiers::NONE,
        };
        self.frame(vec![egui::Event::PointerMoved(at), press(true)]);
        self.frame(vec![press(false)]);
        self.frame(vec![]);
    }

    fn open(&self) -> bool {
        self.screen
            .draft
            .as_ref()
            .is_some_and(|d| d.form() == Form::Parser)
    }
}

#[test]
fn a_click_opens_a_settings_popover_and_another_closes_it() {
    let mut h = PopoverHarness::new();
    h.frame(vec![]);
    h.frame(vec![]);
    assert!(!h.open());

    h.click();
    assert!(h.open(), "a click opens the parser's form");

    h.click();
    assert!(!h.open(), "a second click closes it");
}

fn node(match_: bool, value: &str, details: Vec<Explanation>) -> Explanation {
    Explanation {
        description: format!("part {value}"),
        details,
        match_,
        value: value.into(),
    }
}

/// A sum that matches, with a clause that matches (two leaves) and one that doesn't (a leaf below).
fn tree() -> Explanation {
    node(
        true,
        "2.5",
        vec![
            node(
                true,
                "2.5",
                vec![node(true, "1.0", vec![]), node(true, "2.5", vec![])],
            ),
            node(false, "0.0", vec![node(false, "0", vec![])]),
        ],
    )
}

fn explain(doc_id: i32, explanation: Explanation) -> SearchExplain {
    SearchExplain {
        doc_id,
        asked: false,
        rank: Some(1),
        explanation: Some(explanation),
        error: None,
        why_not: None,
    }
}

fn paths(rows: &[ExplRow]) -> Vec<Vec<usize>> {
    rows.iter().map(|r| r.path.clone()).collect()
}

#[test]
fn the_parts_that_match_are_open_and_the_others_folded() {
    let tree = tree();
    let rows = explanation_rows(&tree, &Folds::default());
    assert_eq!(
        paths(&rows),
        vec![
            Vec::<usize>::new(),
            vec![0],
            vec![0, 0],
            vec![0, 1],
            vec![1]
        ]
    );
    assert_eq!(
        rows.iter().map(|r| r.depth).collect::<Vec<_>>(),
        vec![0, 1, 2, 2, 1]
    );
    assert!(rows[0].open && rows[1].open);
    let folded = &rows[4];
    assert!(folded.has_children && !folded.open);
    assert_eq!(folded.node.value, "0.0");
}

#[test]
fn a_leaf_has_nothing_to_fold() {
    let tree = tree();
    let rows = explanation_rows(&tree, &Folds::default());
    assert!(!rows[2].has_children && !rows[3].has_children);
    let leaf = node(false, "0", vec![]);
    let rows = explanation_rows(&leaf, &Folds::default());
    assert_eq!(rows.len(), 1);
    assert!(!rows[0].has_children);
}

#[test]
fn a_toggle_opens_or_folds_one_part() {
    let tree = tree();
    let mut folds = Folds::default();
    folds.toggle(&[1], &tree);
    assert_eq!(
        paths(&explanation_rows(&tree, &folds)),
        vec![
            Vec::<usize>::new(),
            vec![0],
            vec![0, 0],
            vec![0, 1],
            vec![1],
            vec![1, 0]
        ]
    );
    folds.toggle(&[0], &tree);
    assert_eq!(
        paths(&explanation_rows(&tree, &folds)),
        vec![Vec::<usize>::new(), vec![0], vec![1], vec![1, 0]]
    );
    folds.toggle(&[], &tree);
    assert_eq!(
        paths(&explanation_rows(&tree, &folds)),
        vec![Vec::<usize>::new()]
    );
}

#[test]
fn expand_all_and_collapse_all() {
    let tree = tree();
    let mut folds = Folds::default();
    folds.set_all(&tree, true);
    assert_eq!(explanation_rows(&tree, &folds).len(), 6);
    folds.set_all(&tree, false);
    let rows = explanation_rows(&tree, &folds);
    assert_eq!(paths(&rows), vec![Vec::<usize>::new()]);
    assert!(!rows[0].open);
}

#[test]
fn another_explanation_starts_folded_anew_and_the_same_keeps_its_folds() {
    let tree = tree();
    let mut folds = Folds::default();
    folds.sync(Some(&explain(7, tree.clone())));
    folds.set_all(&tree, true);
    // The same explanation, fetched again with a newer view.
    folds.sync(Some(&explain(7, tree.clone())));
    assert_eq!(explanation_rows(&tree, &folds).len(), 6);
    // Another document's.
    folds.sync(Some(&explain(8, tree.clone())));
    assert_eq!(explanation_rows(&tree, &folds).len(), 5);
    // Another search's, for the same document.
    folds.set_all(&tree, true);
    let other = node(true, "3.0", tree.details.clone());
    folds.sync(Some(&explain(8, other.clone())));
    assert_eq!(explanation_rows(&other, &folds).len(), 5);
}

fn comparison() -> SearchComparison {
    SearchComparison {
        pinned_doc: 223,
        shown_doc: 12,
        pinned_score: "2.8514276".into(),
        shown_score: "0.0".into(),
        difference: "+2.8514276".into(),
        clauses: vec![
            crate::protocol::SearchClauseComparison {
                clause: "title:lamp".into(),
                pinned: Some("1.8514276".into()),
                shown: None,
                difference: "+1.8514276".into(),
            },
            crate::protocol::SearchClauseComparison {
                clause: "body:qu*".into(),
                pinned: Some("1.0".into()),
                shown: Some("1.0".into()),
                difference: "0".into(),
            },
        ],
    }
}

#[test]
fn a_clause_on_one_side_only_has_a_dash_marked_on_the_other() {
    let rows = clause_rows(&comparison());
    assert_eq!(
        rows[0],
        [
            ("title:lamp".to_owned(), false),
            ("1.8514276".to_owned(), false),
            ("–".to_owned(), true),
            ("+1.8514276".to_owned(), false)
        ]
    );
    assert!(rows[1].iter().all(|(_, missing)| !missing));
    assert_eq!(rows[1][3].0, "0");
}

#[test]
fn pin_pins_an_explanation_in_and_unpins_the_pinned_one() {
    let mut view = classic();
    view.explain = None;
    view.pinned = None;
    assert_eq!(pin_state(&view), None);
    let mut running = explain(223, tree());
    running.explanation = None;
    view.explain = Some(running);
    assert_eq!(pin_state(&view), None);
    view.explain = Some(explain(223, tree()));
    assert_eq!(pin_state(&view), Some(false));
    view.pinned = Some(explain(223, tree()));
    assert_eq!(pin_state(&view), Some(true));
    view.explain = Some(explain(344, tree()));
    assert_eq!(pin_state(&view), Some(false));
    view.explain = None;
    assert_eq!(pin_state(&view), Some(true));
}

#[test]
fn a_compared_tree_opens_its_root_alone() {
    let tree = tree();
    let folds = Folds {
        depth: Some(1),
        ..Folds::default()
    };
    let rows = explanation_rows(&tree, &folds);
    assert_eq!(paths(&rows), vec![Vec::<usize>::new(), vec![0], vec![1]]);
    assert!(rows[0].open && !rows[1].open && rows[1].has_children);
}
