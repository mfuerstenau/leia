//! About over `version`'s and `getRuntimes`' answers, and the runtimes' other states.

use serde_json::json;

use super::*;
use crate::protocol::GetRuntimesResult;

fn version() -> VersionResult {
    serde_json::from_str(include_str!("version.json")).unwrap()
}

fn runtimes() -> Vec<RuntimeFolder> {
    let result: GetRuntimesResult = serde_json::from_str(include_str!("runtimes.json")).unwrap();
    result.runtimes
}

fn runtime(state: &str, problem: Option<&str>) -> RuntimeFolder {
    serde_json::from_value(json!({
        "folder": "lucene5", "indexMajors": [4, 5], "state": state, "problem": problem
    }))
    .unwrap()
}

fn opened(mode: &str) -> OpenIndexResult {
    serde_json::from_value(json!({
        "path": "/data/indexes/products-2019", "mode": mode, "numDocs": 487,
        "indexes": [{ "path": "/data/indexes/products-2019" }], "skipped": [],
        "features": ["COMMITS"], "luceneRuntime": "10.6.0"
    }))
    .unwrap()
}

#[test]
fn the_build_is_its_commit_and_the_minute_it_was_made() {
    assert_eq!(
        build_line(&crate::words::english(), &version()),
        "A read-only Lucene index inspector · build fa97d049, 2026-12-05 18:24"
    );
}

#[test]
fn a_loaded_runtime_says_where_it_came_from_and_what_it_reads() {
    let tr = &crate::words::english();
    let runtimes = runtimes();
    assert_eq!(runtimes.len(), 5);
    assert_eq!(reads(&runtimes[0].index_majors), "9.x, 10.x");
    assert_eq!(
        state_badge(tr, runtimes[0].state),
        ("Loaded".to_owned(), Tone::Success)
    );
    assert_eq!(
        where_from(tr, &runtimes[0]),
        ("/opt/leia/runtimes/lucene10".to_owned(), Tone::Neutral)
    );
}

#[test]
fn a_runtime_not_loaded_says_why() {
    let tr = &crate::words::english();
    assert_eq!(
        where_from(tr, &runtime("MISSING", None)).0,
        "Not installed: Runtimes downloads it."
    );
    assert_eq!(
        where_from(
            tr,
            &runtime("INCOMPLETE", Some("lucene-backward-codecs-5.5.5.jar"))
        ),
        (
            "lucene-backward-codecs-5.5.5.jar is missing.".to_owned(),
            Tone::Warning
        )
    );
    assert_eq!(
        where_from(
            tr,
            &runtime("REFUSED", Some("leia-lucene5.jar is outdated"))
        )
        .0,
        "leia-lucene5.jar is outdated"
    );
    assert_eq!(
        state_badge(tr, RuntimeState::Restart),
        ("Restart".to_owned(), Tone::Info)
    );
}

#[test]
fn an_index_without_a_reader_says_why_as_its_open_failed() {
    let tr = &crate::words::english();
    let missing = "It was written by Lucene 8.11, which the runtime lucene9 reads, and lucene9 \
                   isn't installed: /data/indexes/products-2019";
    let index = opened("DIRECTORY_ONLY");
    assert_eq!(
        no_reader(tr, &index, Some(missing)).as_deref(),
        Some(
            "It was written by Lucene 8.11, which the runtime lucene9 reads, and lucene9 isn't \
             installed"
        )
    );
    assert_eq!(
        no_reader(tr, &index, None).as_deref(),
        Some("It was opened without one.")
    );
    assert_eq!(no_reader(tr, &opened("READER"), Some(missing)), None);
    assert_eq!(
        read_by(tr, &opened("READER")),
        "Lucene 10.6.0, with a reader: 487 documents"
    );
}

#[test]
fn the_notices_are_leias_then_the_guis() {
    let lines: Vec<&str> = notice_lines().collect();
    assert_eq!(lines[0], "leia");
    assert!(lines.contains(&"# Third-party licenses of leia-gui"));
}

#[test]
fn the_version_is_asked_once() {
    let client = crate::rpc::testing::Recorder::default();
    let mut about = AboutWindow::default();
    about.start(&client);
    about.start(&client);
    assert_eq!(client.names(), ["version"]);
    client.answer(0, serde_json::to_value(version()).unwrap());
    about.poll();
    about.start(&client);
    assert_eq!(client.names(), ["version"]);
    assert!(!about.busy());
}
