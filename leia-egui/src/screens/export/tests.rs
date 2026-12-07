//! The export window's own decisions, on views that a real leia answered on the demo index (the
//! JSON beside this file, the paths shortened): the terms of body to a file, with the question
//! when the file exists and the refusal of one in the index's folder; document 0 to a file, and
//! document 3 to the clipboard.

use serde_json::Value;

use super::*;
use crate::rpc::testing::Recorder;

fn view(name: &str) -> ExportView {
    let json = match name {
        "terms-form" => include_str!("terms-form.json"),
        "terms-overwrite" => include_str!("terms-overwrite.json"),
        "terms-refused" => include_str!("terms-refused.json"),
        "terms-started" => include_str!("terms-started.json"),
        "terms-done" => include_str!("terms-done.json"),
        "document-form" => include_str!("document-form.json"),
        "document-running" => include_str!("document-running.json"),
        "document-copied" => include_str!("document-copied.json"),
        _ => panic!("no view {name}"),
    };
    serde_json::from_str(json).expect("the view reads")
}

fn json(name: &str) -> Value {
    serde_json::to_value(view(name)).unwrap()
}

/// A window whose session answered `name` as its start.
fn started(calls: &Recorder, export: &Export, name: &str) -> ExportWindow {
    let mut window = ExportWindow::default();
    window.start(calls, export);
    calls.answer(0, json(name));
    window.poll(calls, &[]);
    calls.clear();
    window
}

#[test]
fn the_start_names_the_field_or_the_document_and_the_line_takes_the_views_file() {
    let calls = Recorder::default();
    let mut window = ExportWindow::default();
    window.start(&calls, &Export::Terms("body".into()));
    assert_eq!(calls.names(), ["startExportWindow"]);
    assert_eq!(calls.params(0)["field"], "body");
    assert!(calls.params(0).get("docId").is_none_or(Value::is_null));
    calls.answer(0, json("terms-form"));
    window.poll(&calls, &[]);
    assert_eq!(window.file.text, "terms_body_20261205T174546Z.out");

    let calls = Recorder::default();
    let mut window = ExportWindow::default();
    window.start(&calls, &Export::Document(0));
    assert_eq!(calls.params(0)["docId"], 0);
}

#[test]
fn the_title_says_what_is_exported() {
    let tr = &crate::words::english();
    assert_eq!(
        heading(tr, &view("terms-form")).0,
        "Export the terms of body"
    );
    assert_eq!(
        heading(tr, &view("document-form")).0,
        "Export document 0 as JSON"
    );
}

#[test]
fn the_error_about_the_file_shows_while_the_line_is_that_file() {
    let tr = &crate::words::english();
    let refused = view("terms-refused");
    let (error, question) = line_error(tr, &refused, &refused.file).expect("it shows");
    assert!(error.starts_with("Not writing into the index directory"));
    assert!(!question);
    assert_eq!(line_error(tr, &refused, "elsewhere.txt"), None);
    assert_eq!(primary_label(tr, &refused, &refused.file), "Export");
}

#[test]
fn a_file_that_exists_asks_and_the_same_file_again_overwrites_it() {
    let tr = &crate::words::english();
    let overwrite = view("terms-overwrite");
    let (error, question) = line_error(tr, &overwrite, &overwrite.file).expect("it asks");
    assert_eq!(error, "File exists: /data/exports/body.txt");
    assert!(question);
    assert_eq!(primary_label(tr, &overwrite, &overwrite.file), "Overwrite");
    assert_eq!(primary_label(tr, &overwrite, "other.txt"), "Export");

    let calls = Recorder::default();
    let mut window = started(&calls, &Export::Terms("body".into()), "terms-overwrite");
    window.act(&calls, &Ask::Write);
    assert_eq!(calls.names(), ["writeExport"]);
    assert_eq!(calls.params(0)["file"], "/data/exports/body.txt");
}

#[test]
fn the_options_go_whole_each_time() {
    let calls = Recorder::default();
    let mut window = started(&calls, &Export::Terms("body".into()), "terms-form");
    window.act(
        &calls,
        &terms_ask(TermDelimiter::Comma, TermExportFormat::Luke),
    );
    assert_eq!(calls.names(), ["setExportOptions"]);
    let params = calls.params(0);
    assert_eq!(params["delimiter"], "COMMA");
    assert_eq!(params["format"], "LUKE");
    assert!(params.get("indexedTerms").is_none_or(Value::is_null));
}

#[test]
fn the_phases_follow_the_state_and_an_ended_session() {
    let tr = &crate::words::english();
    assert_eq!(phase(tr, &view("terms-form"), false), Phase::Form);
    assert_eq!(phase(tr, &view("terms-started"), false), Phase::Form);
    assert_eq!(phase(tr, &view("document-running"), false), Phase::Running);
    assert_eq!(
        phase(tr, &view("terms-done"), true),
        Phase::Ended {
            ok: true,
            line: "Exported 2,161 terms to exports/body.txt".into()
        }
    );
    assert!(matches!(
        phase(tr, &view("document-running"), true),
        Phase::Ended { ok: false, .. }
    ));
}

#[test]
fn esc_hides_a_running_export_and_closes_anything_else() {
    let tr = &crate::words::english();
    assert_eq!(
        close_or_hide(tr, Some(&view("document-running")), false),
        Ask::Hide
    );
    assert_eq!(
        close_or_hide(tr, Some(&view("terms-form")), false),
        Ask::Close
    );
    assert_eq!(
        close_or_hide(tr, Some(&view("terms-done")), true),
        Ask::Close
    );
    assert_eq!(close_or_hide(tr, None, false), Ask::Close);
}

#[test]
fn hidden_it_runs_on_in_the_jobs_and_blocks_another_export() {
    let tr = &crate::words::english();
    let calls = Recorder::default();
    let mut window = started(&calls, &Export::Document(0), "document-running");
    assert!(window.job(tr).is_none(), "its dialog shows it");
    assert!(window.blocked().is_some());

    window.act(&calls, &Ask::Hide);
    assert!(calls.names().is_empty(), "hiding asks leia nothing");
    let job = window.job(tr).expect("in the jobs");
    assert_eq!(job.label, "Exporting document 0");
    assert_eq!(job.detail, "Exporting doc 0: 0 terms and points");
    assert_eq!(job.link.as_deref(), Some("Show the export"));
    assert!(!job.done && !job.failed);

    window.show_dialog();
    assert!(window.job(tr).is_none());
}

#[test]
fn cancel_closes_the_session_which_cancels_the_export() {
    let tr = &crate::words::english();
    let calls = Recorder::default();
    let mut window = started(&calls, &Export::Document(0), "document-running");
    window.act(&calls, &Ask::Hide);
    window.dismiss(&calls);
    assert_eq!(calls.names(), ["closeSession"]);
    assert!(window.job(tr).is_none());
    assert!(window.blocked().is_none());
}

#[test]
fn an_export_that_ended_hidden_stays_as_done_until_dismissed() {
    let tr = &crate::words::english();
    let calls = Recorder::default();
    let mut window = started(&calls, &Export::Terms("body".into()), "terms-form");
    window.act(&calls, &Ask::Hide);
    window.session.set_view_for_test(view("terms-done"));
    let job = window.job(tr).expect("still in the jobs");
    assert!(job.done);
    assert_eq!(job.detail, "Exported 2,161 terms to exports/body.txt");
    assert!(window.blocked().is_none(), "another export may start");
}

#[test]
fn the_documents_json_goes_to_the_clipboard_once() {
    let calls = Recorder::default();
    let mut window = started(&calls, &Export::Document(3), "document-form");
    window.act(&calls, &Ask::Copy);
    assert_eq!(calls.names(), ["copyExport"]);
    calls.answer(0, json("document-copied"));
    window.poll(&calls, &[]);
    let copy = window.take_clipboard().expect("the JSON");
    assert!(copy.starts_with("{\n  \"format\": \"leia-document\""));
    window.poll(&calls, &[]);
    assert_eq!(window.take_clipboard(), None, "once");
}

#[test]
fn a_rebuild_shows_how_far_it_is() {
    let mut running = view("document-running");
    assert_eq!(fraction(&running), None, "no total yet");
    running.total = Some(3723);
    running.scanned = 1838;
    let f = fraction(&running).unwrap();
    assert!((f - 0.4937).abs() < 0.001);
    assert_eq!(fraction(&view("terms-started")), None);
}
