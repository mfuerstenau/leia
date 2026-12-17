//! The analysis screen's own decisions, on a view that a real leia answered on the demo index (the
//! JSON beside this file, its components cut short): what its hand-offs and tables ask, how the
//! analyzer dialog keeps a draft whole and reads its texts, and when it closes.

use std::{cell::RefCell, sync::mpsc::Sender};

use serde_json::Value;

use super::*;
use crate::{
    protocol::{AnalysisTried, StemDictionary, WordSet},
    rpc::{Answer, Method, Pending},
};

fn analyzed() -> AnalysisView {
    serde_json::from_str(include_str!("analyzed.json")).expect("the analyzed view reads")
}

/// Records each call; none is answered.
#[derive(Default)]
struct Recorder {
    calls: RefCell<Vec<(&'static str, Value, Sender<Answer>)>>,
}

impl Call for Recorder {
    fn call<M: Method>(&self, params: M::Params) -> Pending<M::Result> {
        let (sender, pending) = Pending::channel();
        let params = serde_json::to_value(params).unwrap();
        self.calls.borrow_mut().push((M::NAME, params, sender));
        pending
    }
}

impl Recorder {
    fn names(&self) -> Vec<&'static str> {
        self.calls.borrow().iter().map(|(name, ..)| *name).collect()
    }

    fn params(&self, i: usize) -> Value {
        self.calls.borrow()[i].1.clone()
    }
}

fn live() -> AnalysisScreen {
    let mut screen = AnalysisScreen::default();
    screen.session.set_view_for_test(analyzed());
    screen
}

#[test]
fn the_hand_offs_wait_for_the_session_then_go_in_order() {
    let tr = &crate::words::english();
    let client = Recorder::default();
    let mut screen = AnalysisScreen::default();
    screen.show(Show::Field("title".into()));
    screen.show(Show::Value {
        label: "doc 3 · body".into(),
        value: "Fox budget".into(),
        field: Some("body".into()),
    });
    screen.poll(tr, &client, &[]);
    assert!(client.names().is_empty(), "no session yet");
    assert!(screen.busy(), "a hand-off waits");

    screen.session.set_view_for_test(analyzed());
    screen.poll(tr, &client, &[]);
    assert_eq!(client.names(), ["setAnalysisField", "analyzeAnalysisValue"]);
    assert_eq!(client.params(0)["field"], "title");
    let value = client.params(1);
    assert_eq!(value["label"], "doc 3 · body");
    assert_eq!(value["value"], "Fox budget");
    assert_eq!(value["field"], "body");
    screen.poll(tr, &client, &[]);
    assert_eq!(client.names().len(), 2, "each once");
}

#[test]
fn each_ask_is_its_call() {
    let client = Recorder::default();
    let mut screen = live();
    screen.text = "red fox".into();
    screen.act(&client, Ask::Submit);
    screen.act(&client, Ask::Scroll(7, 40));
    screen.act(&client, Ask::Token(3));
    screen.act(&client, Ask::Step(0));
    screen.act(&client, Ask::Field(None));
    screen.act(
        &client,
        Ask::StopWords(stop_words::Start {
            fields: vec!["body".into()],
            max_doc_freq: None,
            max_fraction: Some(0.3),
        }),
    );
    assert_eq!(
        client.names(),
        [
            "submitAnalysis",
            "scrollAnalysis",
            "selectAnalysisToken",
            "selectAnalysisStep",
            "setAnalysisField",
            "startAnalysisStopWords",
        ]
    );
    assert_eq!(client.params(0)["text"], "red fox");
    assert_eq!(
        (
            client.params(1)["list"].clone(),
            client.params(1)["row"].clone()
        ),
        (7.into(), 40.into())
    );
    assert!(client.params(4)["field"].is_null(), "any field");
    let stop = client.params(5);
    assert_eq!(stop["maxPercentDocs"], 0.3);
    assert!(stop.get("maxDocFreq").is_none());
}

#[test]
fn a_tables_scroll_and_selection_ask_their_rows() {
    let response = TableResponse {
        select: Some(4),
        load: Some(120),
        ..TableResponse::default()
    };
    let asks = asks_of(9, &[], &response);
    assert!(matches!(asks[..], [Ask::Scroll(9, 120), Ask::Token(4)]));
    let activated = TableResponse {
        activate: Some(2),
        ..TableResponse::default()
    };
    assert!(matches!(asks_of(9, &[], &activated)[..], [Ask::Token(2)]));
}

#[test]
fn the_fields_go_round_through_any_field() {
    let view = analyzed();
    assert_eq!(view.field.as_deref(), Some("body"));
    let body = view.fields.iter().position(|f| f == "body").unwrap();
    assert_eq!(
        next_field(&view, true),
        Some(view.fields.get(body + 1).cloned())
    );
    assert_eq!(
        next_field(&view, false),
        Some(Some(view.fields[body - 1].clone()))
    );
    let mut any = view.clone();
    any.field = None;
    assert_eq!(next_field(&any, false), Some(view.fields.last().cloned()));
    assert_eq!(next_field(&any, true), Some(Some(view.fields[0].clone())));
    any.fields.clear();
    assert_eq!(next_field(&any, true), None, "no index: any field only");
}

#[test]
fn a_tokens_place_and_a_steps_count_read_as_the_tui_has_them() {
    let tr = &crate::words::english();
    let view = analyzed();
    let tokens = &view.tokens.as_ref().unwrap().tokens;
    let quick = tokens.iter().find(|t| t.term == "quick").unwrap();
    assert_eq!(position(quick), "1 ·", "after a gap: the stop word removed");
    let fox = tokens.iter().find(|t| t.term == "fox").unwrap();
    assert_eq!((position(fox), offsets(fox)), ("3".into(), "23–28".into()));
    let mut long = fox.clone();
    long.position_length = 3;
    assert_eq!(position(&long), "3–5");
    assert_eq!(step_count(tr, &view.steps[0]), "text");
    assert_eq!(step_count(tr, &view.steps[7]), "13");
    let mut cut = view.steps[7].clone();
    cut.truncated = true;
    cut.tokens = 10_000;
    assert_eq!(step_count(tr, &cut), "10,000+");
}

#[test]
fn a_narrow_table_drops_the_type_then_the_offsets_but_keeps_the_term() {
    use TokenColumn::*;
    assert_eq!(
        token_columns(false, 600.0),
        [Position, Gap, Term, Offsets, Type]
    );
    assert_eq!(
        token_columns(true, 600.0),
        [Position, Gap, Term, Docs, Gap, Offsets, Type]
    );
    assert_eq!(
        token_columns(true, 400.0),
        [Position, Gap, Term, Docs, Gap, Offsets]
    );
    assert_eq!(token_columns(true, 260.0), [Position, Gap, Term, Docs, Gap]);
    assert_eq!(token_columns(false, 260.0), [Position, Gap, Term, Offsets]);
}

#[test]
fn the_terms_in_no_document_are_amber_and_a_failure_red() {
    let tr = &crate::words::english();
    let mut view = analyzed();
    assert!(in_index_note(tr, &view).is_none(), "no lookup");
    let summary = |state: &str, missing: i64| {
        serde_json::json!({
            "key": "client-analysis-in-index",
            "args": [
                {"name": "state", "kind": "TEXT", "value": state},
                {"name": "missing", "kind": "NUMBER", "value": missing.to_string()},
                {"name": "terms", "kind": "NUMBER", "value": "9"},
                {"name": "field", "kind": "TEXT", "value": "body"},
                {"name": "partial", "kind": "TEXT", "value": "no"},
                {"name": "max", "kind": "NUMBER", "value": "1000"},
            ],
            "fallback": "",
        })
    };
    let in_index = |missing: i64, summary: Value| {
        serde_json::from_value(serde_json::json!({
            "field": "body", "checking": false, "terms": 9, "missing": missing,
            "partial": false, "summary": summary,
        }))
        .unwrap()
    };
    view.in_index = Some(in_index(2, summary("some", 2)));
    assert_eq!(
        in_index_note(tr, &view),
        Some(("2 of 9 terms not in body".into(), c().amber))
    );
    view.in_index = Some(in_index(0, summary("all", 0)));
    assert_eq!(
        in_index_note(tr, &view),
        Some(("every term in body".into(), c().muted_fg))
    );
    assert_eq!(
        (docs_text(0), docs_text(12), docs_text(-1)),
        ("0".into(), "12".into(), "–".into())
    );
}

#[test]
fn the_text_is_stale_until_analyzed() {
    let view = analyzed();
    let analyzed_text = view.analyzed_text.clone().unwrap();
    assert!(!stale(&view, &analyzed_text));
    assert!(stale(&view, "something else"));
    let mut fresh = view;
    fresh.analyzed_text = None;
    assert!(!stale(&fresh, ""));
    assert!(stale(&fresh, "typed"));
}

#[test]
fn the_text_follows_leia_and_keeps_what_is_typed() {
    let mut screen = live();
    let view = analyzed();
    screen.follow(&view);
    assert_eq!(screen.text, view.line);
    screen.text = "typed".into();
    screen.follow(&view);
    assert_eq!(screen.text, "typed", "the same line: typing stays");
    let mut value = view.clone();
    value.line = "a value handed over".into();
    screen.follow(&value);
    assert_eq!(screen.text, "a value handed over");
}

#[test]
fn an_untouched_draft_goes_back_as_it_came() {
    let tr = &crate::words::english();
    let view = analyzed();
    let form = AnalyzerForm::new(&view.analyzer, view.field.as_deref());
    let tried = form.analyzer(tr).expect("the draft reads");
    assert_eq!(
        serde_json::to_value(&tried).unwrap(),
        serde_json::to_value(&view.analyzer).unwrap(),
        "every kind's draft, the stop words of none and the exclusions' file kept"
    );
    assert_eq!(
        serde_json::to_value(&tried.preset.stopwords).unwrap(),
        serde_json::json!({"words": []})
    );
}

#[test]
fn the_texts_are_parsed_into_the_draft() {
    let tr = &crate::words::english();
    let view = analyzed();
    let mut form = AnalyzerForm::new(&view.analyzer, None);
    form::set_text(&mut form, "stopwords", "the, a  an");
    form::set_text(&mut form, "stem_override", "mice=mouse geese=goose");
    form::set_shingles(&mut form);
    form::set_text(&mut form, "shingle_min", "2");
    form::set_text(&mut form, "shingle_max", "3");
    let analyzer = form.analyzer(tr).unwrap();
    assert_eq!(
        analyzer.preset.stopwords.unwrap().words.unwrap(),
        ["the", "a", "an"]
    );
    let stems = analyzer.preset.stem_override.unwrap().entries.unwrap();
    assert_eq!(stems["mice"], "mouse");
    let shingles = analyzer.shingles.unwrap();
    assert_eq!(
        (shingles.min_shingle_size, shingles.max_shingle_size),
        (2, 3)
    );
    assert!(form::draft_of(&form).shingles.is_some());

    form::set_text(&mut form, "shingle_max", "1");
    assert!(form.analyzer(tr).is_err(), "below 2");
    form::set_text(&mut form, "shingle_max", "3");
    form::set_text(&mut form, "stem_override", "mice");
    assert_eq!(
        form.analyzer(tr).unwrap_err(),
        "Enter each override as word=stem."
    );
}

#[test]
fn word_sets_and_stems_read_and_write_as_leia_has_them() {
    let tr = &crate::words::english();
    use form::{parse_number, parse_stem, parse_word_set, stem_text, word_set_text};
    assert_eq!(parse_word_set(tr, "  ").unwrap().map(|s| s.words), None);
    let none = parse_word_set(tr, "-").unwrap().unwrap();
    assert_eq!((none.words, none.file), (Some(vec![]), None));
    let file = parse_word_set(tr, "@ stop.txt").unwrap().unwrap();
    assert_eq!((file.words, file.file.as_deref()), (None, Some("stop.txt")));
    assert!(parse_word_set(tr, "@").is_err());
    let words = WordSet {
        words: Some(vec!["a".into(), "the".into()]),
        file: None,
    };
    assert_eq!(word_set_text(Some(&words)), "a, the");
    assert_eq!(word_set_text(Some(&none_set())), "-");
    assert_eq!(word_set_text(None), "");

    let dictionary = parse_stem(tr, "b=a, a=b").unwrap().unwrap();
    assert_eq!(stem_text(Some(&dictionary)), "a=b, b=a");
    let empty = StemDictionary {
        entries: Some(Default::default()),
        file: None,
    };
    assert_eq!(stem_text(Some(&empty)), "-");
    assert!(parse_stem(tr, "=x").is_err());

    assert_eq!(
        parse_number(&crate::words::english(), "", 1, 9, "n"),
        Ok(None)
    );
    assert_eq!(
        parse_number(&crate::words::english(), "4", 1, 9, "n"),
        Ok(Some(4))
    );
    assert!(parse_number(&crate::words::english(), "0", 1, 9, "n").is_err());
}

fn none_set() -> WordSet {
    WordSet {
        words: Some(Vec::new()),
        file: None,
    }
}

#[test]
fn the_dialog_closes_only_on_a_newer_try_without_an_error() {
    let view = analyzed();
    let mut form = AnalyzerForm::new(&view.analyzer, Some("body"));
    assert!(!form.tried(Some(5), None), "nothing tried yet");
    form.sent_for_test(Some(5));
    assert!(!form.tried(Some(5), None), "the try before it");
    assert!(
        !form.tried(Some(6), Some("Invalid analyzer")),
        "refused: it stays"
    );
    assert!(!form.trying());
    form.sent_for_test(Some(6));
    assert!(form.tried(Some(7), None), "taken");
}

#[test]
fn the_stop_words_threshold_is_a_fraction_or_a_count() {
    let view = analyzed();
    let mut form = StopWordsForm::new(&view);
    let start = form.start(&crate::words::english()).unwrap();
    assert_eq!((start.max_fraction, start.max_doc_freq), (Some(0.4), None));
    assert!(start.fields.is_empty(), "every indexed field");
    form.set_for_test(false, "146");
    let start = form.start(&crate::words::english()).unwrap();
    assert_eq!((start.max_fraction, start.max_doc_freq), (None, Some(146)));
    form.set_for_test(true, "120");
    assert!(form.start(&crate::words::english()).is_err());
}

#[test]
fn the_words_are_cut_after_two_hundred() {
    let words: Vec<String> = (0..201).map(|i| format!("w{i}")).collect();
    let text = stop_words::words_text(&words);
    assert!(text.ends_with("w199, …"));
    assert_eq!(stop_words::words_text(&words[..2]), "w0, w1");
}

#[test]
fn a_tried_view_reads() {
    let view = analyzed();
    assert!(matches!(
        view.tried,
        Some(AnalysisTried {
            serial: 1,
            error: None
        })
    ));
    assert!(view.own);
}
