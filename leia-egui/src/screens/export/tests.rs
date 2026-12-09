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
    window.start(calls, export, None);
    calls.answer(0, json(name));
    window.poll(calls, &[]);
    calls.clear();
    window
}

#[test]
fn the_start_names_the_field_or_the_document_and_the_line_takes_the_views_file() {
    let calls = Recorder::default();
    let mut window = ExportWindow::default();
    window.start(&calls, &Export::Terms("body".into()), None);
    assert_eq!(calls.names(), ["startExportWindow"]);
    assert_eq!(calls.params(0)["field"], "body");
    assert!(calls.params(0).get("docId").is_none_or(Value::is_null));
    calls.answer(0, json("terms-form"));
    window.poll(&calls, &[]);
    assert_eq!(window.file.text, "terms_body_20261205T174546Z.out");

    let calls = Recorder::default();
    let mut window = ExportWindow::default();
    window.start(&calls, &Export::Document(0), None);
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
    let calls = Recorder::default();
    let window = started(&calls, &Export::Document(0), "document-running");
    for (name, closed) in [
        ("document-running", false),
        ("terms-form", false),
        ("terms-done", true),
    ] {
        assert_eq!(
            window.phase_now(tr, &view(name), closed),
            phase(tr, &view(name), closed),
            "without a fetch, leia's phase"
        );
    }
    assert_eq!(close_or_hide(true), Ask::Hide);
    assert_eq!(close_or_hide(false), Ask::Close);
}

/// A folder of this machine's own for a test, gone with it.
struct Here(std::path::PathBuf);

impl Here {
    fn new(name: &str) -> Self {
        let root = std::env::temp_dir().join(format!("leia-export-{name}-{}", std::process::id()));
        let _ = std::fs::remove_dir_all(&root);
        std::fs::create_dir_all(&root).unwrap();
        Here(root)
    }

    fn file(&self, name: &str) -> String {
        self.0.join(name).to_string_lossy().into_owned()
    }
}

impl Drop for Here {
    fn drop(&mut self) {
        let _ = std::fs::remove_dir_all(&self.0);
    }
}

/// A window of a remote leia on `db1` whose session answered `name` as its start.
fn started_remote(calls: &Recorder, name: &str) -> ExportWindow {
    let mut window = ExportWindow::default();
    window.start(calls, &Export::Terms("body".into()), Some("db1"));
    calls.answer(0, json(name));
    window.poll(calls, &[]);
    calls.clear();
    window
}

/// The terms' export streamed and done, with `size` bytes to fetch.
fn streamed(size: i64) -> Value {
    let mut done = json("terms-done");
    done["writtenPath"] = Value::Null;
    done["doneText"] = Value::Null;
    done["streamedSize"] = size.into();
    done
}

#[test]
fn a_local_leia_has_no_choice_and_writes_on_its_machine() {
    let calls = Recorder::default();
    let mut window = started(&calls, &Export::Terms("body".into()), "terms-form");
    assert_eq!(window.target, Target::Host);
    assert!(window.host.is_none());
    window.act(&calls, &Ask::Write);
    assert_eq!(calls.names(), ["writeExport"]);
}

#[test]
fn in_remote_mode_the_file_goes_here_first_and_leia_streams_it() {
    let tr = &crate::words::english();
    let folder = Here::new("stream");
    let calls = Recorder::default();
    let mut window = started_remote(&calls, "terms-form");
    assert_eq!(window.target, Target::Here);
    assert_eq!(window.here.text, "terms_body_20261205T174546Z.out");

    let file = folder.file("body.txt");
    window.here.set(file.clone());
    window.act(&calls, &Ask::Write);
    assert_eq!(calls.names(), ["streamExport"]);
    assert!(
        window.blocked().is_none(),
        "not yet running: leia answers first"
    );

    calls.answer(0, streamed(15));
    window.poll(&calls, &[]);
    assert_eq!(calls.names(), ["streamExport", "readExport"]);
    assert!(window.blocked().is_some(), "the fetch runs");
    let running = window.session.view().cloned().unwrap();
    assert_eq!(window.phase_now(tr, &running, false), Phase::Running);
    window.act(&calls, &Ask::Hide);
    let job = window.job(tr).expect("in the jobs");
    assert_eq!(job.detail, "Fetching 0 B of 15 B from db1");
    assert_eq!(job.fraction, Some(0.0));

    calls.answer(
        1,
        serde_json::json!({ "data": "YWxwaGEJMQpiZXRhCTIK", "size": 15, "end": true }),
    );
    window.poll(&calls, &[]);
    assert_eq!(
        std::fs::read_to_string(&file).unwrap(),
        "alpha\t1\nbeta\t2\n"
    );
    let job = window.job(tr).expect("done, in the jobs until seen");
    assert!(job.done);
    assert_eq!(
        job.detail,
        format!("Exported 2,161 terms to {file} on this computer")
    );
    assert!(window.blocked().is_none());

    window.dismiss(&calls);
    assert_eq!(calls.names().last(), Some(&"closeSession"));
}

#[test]
fn a_file_here_that_exists_is_asked_about_once_and_a_bad_one_refused() {
    let tr = &crate::words::english();
    let folder = Here::new("exists");
    let file = folder.file("body.txt");
    std::fs::write(&file, "old").unwrap();
    let calls = Recorder::default();
    let mut window = started_remote(&calls, "terms-form");

    window.here.set(file.clone());
    window.act(&calls, &Ask::Write);
    assert!(calls.names().is_empty());
    let (words, question) = window.here_error(tr).expect("asked");
    assert!(question);
    assert!(words.contains(&file), "{words}");
    window.act(&calls, &Ask::Write);
    assert_eq!(
        calls.names(),
        ["streamExport"],
        "the same file again overwrites it"
    );

    calls.clear();
    let mut window = started_remote(&calls, "terms-form");
    window.here.set(folder.file("none/body.txt"));
    window.act(&calls, &Ask::Write);
    assert!(calls.names().is_empty());
    assert!(matches!(window.here_error(tr), Some((_, false))));
    window.here.set(folder.file("other.txt"));
    assert!(window.here_error(tr).is_none(), "another line drops it");
}

#[test]
fn leia_refusing_the_stream_shows_under_the_line() {
    let tr = &crate::words::english();
    let folder = Here::new("refused");
    let calls = Recorder::default();
    let mut window = started_remote(&calls, "terms-form");
    window.here.set(folder.file("body.txt"));
    window.act(&calls, &Ask::Write);

    let mut refused = json("terms-form");
    refused["version"] = 2.into();
    refused["error"] = serde_json::json!({
        "key": "client-export-stream-no-folder",
        "args": [],
        "fallback": "leia has no cache folder to write the export to before it is fetched"
    });
    calls.answer(0, refused);
    window.poll(&calls, &[]);
    let (words, question) = window.here_error(tr).expect("leia's words");
    assert!(!question);
    assert_eq!(
        words,
        "leia has no cache folder to write the export to before it is fetched"
    );
    assert!(window.stream_to.is_none());
}

#[test]
fn the_host_writes_as_a_local_leia_does() {
    let calls = Recorder::default();
    let mut window = started_remote(&calls, "terms-form");
    window.act(&calls, &Ask::Target(Target::Host));
    window.act(&calls, &Ask::Write);
    assert_eq!(calls.names(), ["writeExport"]);
    assert_eq!(calls.params(0)["file"], "terms_body_20261205T174546Z.out");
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
