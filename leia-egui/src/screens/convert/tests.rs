//! The Converter's own decisions, on views that a real leia answered on leia-lucene5's test
//! index (the JSON beside this file, the paths shortened): loading, the plan for lucene10 and for
//! lucene7, a plan on its way, a folder refused, the copy running and done, and doc values to derive
//! from terms (leia's ADR 0166).

use serde_json::Value;

use super::*;
use crate::rpc::testing::Recorder;

fn view(name: &str) -> ConvertView {
    let json = match name {
        "loading" => include_str!("loading.json"),
        "lucene5" => include_str!("lucene5.json"),
        "planning" => include_str!("lucene5-planning.json"),
        "to-7" => include_str!("lucene5-to-7.json"),
        "refused" => include_str!("refused.json"),
        "running" => include_str!("running.json"),
        "done" => include_str!("done.json"),
        "deriving" => include_str!("lucene5-deriving.json"),
        _ => panic!("no view {name}"),
    };
    serde_json::from_str(json).expect("the view reads")
}

/// A Converter whose session answered `name` as its start.
fn started(calls: &Recorder, name: &str) -> Converter {
    let mut window = Converter::default();
    window.ensure_started(calls);
    calls.answer(0, serde_json::to_value(view(name)).unwrap());
    window.poll(calls, &[]);
    calls.clear();
    window
}

#[test]
fn the_line_takes_the_folder_leia_proposes_once_it_has_one() {
    let calls = Recorder::default();
    let mut window = started(&calls, "loading");
    assert_eq!(window.folder.text, "", "no folder while it loads");
    window.session.set_view_for_test(view("lucene5"));
    window.poll(&calls, &[]);
    assert_eq!(window.folder.text, "/data/indexes/lucene5-lucene10");

    window.folder.set("/data/copies/mine");
    window.session.set_view_for_test(view("to-7"));
    window.poll(&calls, &[]);
    assert_eq!(window.folder.text, "/data/copies/mine", "as typed");
}

#[test]
fn a_target_goes_with_the_folders_line() {
    let calls = Recorder::default();
    let mut window = started(&calls, "lucene5");
    window.folder.set(" /data/copies/five ");
    window.act(&calls, &Ask::Choose("lucene7".into()));
    assert_eq!(calls.names(), ["chooseConvertTarget"]);
    let params = calls.params(0);
    assert_eq!(params["runtime"], "lucene7");
    assert_eq!(params["folder"], "/data/copies/five");
}

#[test]
fn the_options_go_whole_and_the_norms_only_where_the_target_leaves_a_choice() {
    let calls = Recorder::default();
    let mut window = started(&calls, "lucene5");
    window.act(
        &calls,
        &Ask::Options(ConvertSegments::One, ConvertNorms::Recompute),
    );
    let params = calls.params(0);
    assert_eq!(params["segments"], "ONE");
    assert_eq!(params["norms"], "RECOMPUTE");

    let calls = Recorder::default();
    let mut window = started(&calls, "planning");
    assert!(!view("planning").norms_choosable);
    window.act(
        &calls,
        &Ask::Options(ConvertSegments::One, ConvertNorms::Copy),
    );
    assert!(calls.params(0).get("norms").is_none_or(Value::is_null));
}

#[test]
fn write_copy_needs_a_startable_plan_and_a_folder() {
    let lucene5 = view("lucene5");
    assert!(can_write(&lucene5, &lucene5.folder));
    assert!(!can_write(&lucene5, "  "));
    let planning = view("planning");
    assert!(!planning.startable);
    assert!(!can_write(&planning, &planning.folder));
    assert!(!can_write(&view("loading"), "/data/x"));
    assert!(!can_write(&view("running"), "/data/x"));
}

#[test]
fn a_refused_folder_shows_while_the_line_is_that_folder() {
    let tr = &crate::words::english();
    let refused = view("refused");
    assert_eq!(
        start_error(tr, &refused, &refused.folder),
        Some("The folder isn't empty: /data/exports (OUTPUT_NOT_WRITABLE -32016)".to_owned())
    );
    assert_eq!(start_error(tr, &refused, "/data/exports/new"), None);
}

#[test]
fn a_session_starts_once_and_again_once_leia_ended_it() {
    let calls = Recorder::default();
    let mut window = started(&calls, "lucene5");
    window.ensure_started(&calls);
    assert!(
        calls.names().is_empty(),
        "the session lives on between visits"
    );

    window.session.close_for_test();
    window.ensure_started(&calls);
    assert_eq!(calls.names(), ["startConvertWindow"]);
}

#[test]
fn write_sends_the_line_and_esc_stops_a_running_copy() {
    let calls = Recorder::default();
    let mut window = started(&calls, "lucene5");
    window.folder.set("/data/copies/five");
    window.act(&calls, &Ask::Write);
    assert_eq!(calls.names(), ["writeConvertCopy"]);
    assert_eq!(calls.params(0)["folder"], "/data/copies/five");

    assert_eq!(escape(Some(&view("running")), false), Some(Ask::Stop));
    assert_eq!(
        escape(Some(&view("lucene5")), false),
        None,
        "the form leaves Esc to the others"
    );
    assert_eq!(escape(Some(&view("running")), true), None);
}

#[test]
fn another_copy_closes_the_session_and_starts_one_anew() {
    let calls = Recorder::default();
    let mut window = started(&calls, "done");
    window.act(&calls, &Ask::Again);
    assert_eq!(calls.names(), ["closeSession", "startConvertWindow"]);
    assert_eq!(window.folder.text, "", "until leia proposes a folder");
    window.act(&calls, &Ask::Stop);
    assert_eq!(
        calls.names(),
        ["closeSession", "startConvertWindow"],
        "nothing to stop before the start answers"
    );
}

#[test]
fn a_running_copy_is_a_job_that_leads_here_and_stops_from_there() {
    let tr = &crate::words::english();
    let calls = Recorder::default();
    let mut window = started(&calls, "running");
    assert_eq!(window.job(tr).and_then(|j| j.place), Some(Nav::Convert));
    window.stop(&calls);
    assert_eq!(calls.names(), ["stopConvertCopy"]);

    let calls = Recorder::default();
    let mut window = started(&calls, "done");
    assert!(window.job(tr).is_none());
    window.stop(&calls);
    assert!(calls.names().is_empty());
}

#[test]
fn stop_and_back_are_the_sessions() {
    let calls = Recorder::default();
    let mut window = started(&calls, "running");
    window.act(&calls, &Ask::Stop);
    window.act(&calls, &Ask::Back);
    assert_eq!(calls.names(), ["stopConvertCopy", "backConvertWindow"]);
}

#[test]
fn the_job_says_with_what_and_how_far() {
    let tr = &crate::words::english();
    let running = view("running");
    let job = job(tr, &running);
    assert_eq!(job.label, "Writing the copy with Lucene 10.6.0");
    assert_eq!(job.detail, "Starting the copy…");
    assert_eq!(job.fraction, None, "before its first phase");

    let progress = GetConvertResult {
        done: 1204,
        phase: Some(crate::protocol::ConvertPhase::Postings),
        result: None,
        segment: 1,
        segments: 2,
    };
    assert_eq!(fraction(&progress), Some(0.5));
}

#[test]
fn a_target_is_named_by_its_lucene_and_its_folder() {
    let tr = &crate::words::english();
    let lucene5 = view("lucene5");
    let labels: Vec<String> = lucene5
        .targets
        .iter()
        .map(|t| target_label(tr, t))
        .collect();
    assert_eq!(
        labels,
        [
            "Lucene 10.6.0 (lucene10)",
            "Lucene 9.12.3 (lucene9)",
            "Lucene 7.7.3 (lucene7)",
            "Lucene 5.5.5 (lucene5)"
        ]
    );
}

#[test]
fn done_it_says_where_the_copy_is() {
    let tr = &crate::words::english();
    let done = view("done");
    assert_eq!(done.state, ConvertWindowState::Done);
    assert_eq!(
        crate::words::opt(tr, &done.written_text).as_deref(),
        Some("Wrote 6 documents in 1 segment with Lucene 10.6.0 to /data/exports/copy5")
    );
    assert_eq!(
        done.result.as_ref().map(|r| r.path.as_str()),
        Some("/data/exports/copy5")
    );
}

#[test]
fn the_doc_values_to_derive_go_whole_each_field_in_its_place() {
    let deriving = view("deriving");
    assert_eq!(deriving.derivable.len(), 5);
    assert_eq!(deriving.doc_values.len(), 2);
    let id = |kind| ("id".to_owned(), kind, None);
    let price = (
        "price".to_owned(),
        ConvertDocValuesKind::Int,
        Some("price_dv".to_owned()),
    );

    assert_eq!(
        with_choice(
            &deriving.doc_values,
            "id",
            Some(ConvertDocValuesKind::Long),
            None
        ),
        [id(ConvertDocValuesKind::Long), price.clone()],
        "in its place"
    );
    assert_eq!(
        with_choice(&deriving.doc_values, "id", None, None),
        std::slice::from_ref(&price),
        "none drops it"
    );
    assert_eq!(
        with_choice(
            &deriving.doc_values,
            "tag",
            Some(ConvertDocValuesKind::Sorted),
            None
        ),
        [
            id(ConvertDocValuesKind::Sorted),
            price.clone(),
            ("tag".to_owned(), ConvertDocValuesKind::Sorted, None)
        ],
        "a new one last"
    );

    let calls = Recorder::default();
    let mut window = started(&calls, "deriving");
    window.act(&calls, &Ask::DocValues(vec![price]));
    assert_eq!(calls.names(), ["setConvertDocValues"]);
    assert_eq!(
        calls.params(0)["docValues"],
        serde_json::json!([{"field": "price", "kind": "INT", "into": "price_dv"}])
    );
}

#[test]
fn a_write_as_line_of_the_fields_own_name_or_none_asks_for_none() {
    assert_eq!(written_as("price", "  "), None);
    assert_eq!(written_as("price", " price "), None);
    assert_eq!(
        written_as("price", " price_dv "),
        Some("price_dv".to_owned())
    );
}

#[test]
fn a_field_offers_the_kinds_its_terms_can_be_and_says_what_they_are() {
    let tr = &crate::words::english();
    let deriving = view("deriving");
    let rows: Vec<(String, String, Vec<String>)> = deriving
        .derivable
        .iter()
        .map(|row| {
            (
                row.field.clone(),
                terms_text(tr, row),
                kinds(row.encoding)
                    .iter()
                    .map(|k| kind_text(tr, *k))
                    .collect(),
            )
        })
        .collect();
    let row = |field: &str, terms: &str, kinds: &[&str]| {
        (
            field.to_owned(),
            terms.to_owned(),
            kinds.iter().map(|k| (*k).to_owned()).collect::<Vec<_>>(),
        )
    };
    let text = [
        "SORTED",
        "NUMERIC, long",
        "NUMERIC, int",
        "NUMERIC, double",
        "NUMERIC, float",
    ];
    assert_eq!(
        rows,
        [
            row("id", "Text, one per doc", &text),
            row("body", "Text, several per doc", &text),
            row("tag", "Text, one per doc", &text),
            row("price", "Trie ints", &["NUMERIC, int", "NUMERIC, float"]),
            row("time", "Trie longs", &["NUMERIC, long", "NUMERIC, double"]),
        ]
    );
    assert_eq!(
        deriving
            .warnings
            .iter()
            .map(|w| crate::words::text(tr, w))
            .filter(|w| w.contains("price_dv"))
            .collect::<Vec<_>>(),
        ["price_dv: a document added later has no value unless its writer adds one"]
    );
}
