//! The convert window's own decisions, on views that a real leia answered on leia-lucene5's test
//! index (the JSON beside this file, the paths shortened): loading, the plan for lucene10 and for
//! lucene7, a plan on its way, a folder refused, the copy running and done.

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
        _ => panic!("no view {name}"),
    };
    serde_json::from_str(json).expect("the view reads")
}

/// A window whose session answered `name` as its start.
fn started(calls: &Recorder, name: &str) -> ConvertWindow {
    let mut window = ConvertWindow::default();
    window.start(calls);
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
    let refused = view("refused");
    assert_eq!(
        start_error(&refused, &refused.folder),
        Some("The folder isn't empty: /data/exports (OUTPUT_NOT_WRITABLE -32016)")
    );
    assert_eq!(start_error(&refused, "/data/exports/new"), None);
}

#[test]
fn write_sends_the_line_and_esc_stops_a_running_copy() {
    let calls = Recorder::default();
    let mut window = started(&calls, "lucene5");
    window.folder.set("/data/copies/five");
    window.act(&calls, &Ask::Write);
    assert_eq!(calls.names(), ["writeConvertCopy"]);
    assert_eq!(calls.params(0)["folder"], "/data/copies/five");

    assert_eq!(escape(Some(&view("running")), false), Ask::Stop);
    assert_eq!(escape(Some(&view("lucene5")), false), Ask::Close);
    assert_eq!(escape(Some(&view("running")), true), Ask::Close);
}

#[test]
fn closing_closes_the_session_which_stops_the_copy() {
    let calls = Recorder::default();
    let mut window = started(&calls, "running");
    window.act(&calls, &Ask::Close);
    assert_eq!(calls.names(), ["closeSession"]);
    assert!(!window.open);
    window.act(&calls, &Ask::Stop);
    assert_eq!(calls.names(), ["closeSession"], "nothing is left to stop");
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
    let running = view("running");
    let job = job(&running);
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
    let lucene5 = view("lucene5");
    let labels: Vec<String> = lucene5.targets.iter().map(target_label).collect();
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
    let done = view("done");
    assert_eq!(done.state, ConvertWindowState::Done);
    assert_eq!(
        done.written_text.as_deref(),
        Some("Wrote 6 documents in 1 segment with Lucene 10.6.0 to /data/exports/copy5")
    );
    assert_eq!(
        done.result.as_ref().map(|r| r.path.as_str()),
        Some("/data/exports/copy5")
    );
}
