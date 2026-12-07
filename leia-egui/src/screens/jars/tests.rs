//! The jars over what `leia --rpc` answered as two of Lucene's analysis modules were added:
//! `getJars` with Lucene 10's runtime's jars first, `addJars` of two folders, and of a jar loaded
//! before.

use serde_json::json;

use super::*;
use crate::{protocol::RuntimeFolder, rpc::testing::Recorder};

fn jars() -> Vec<String> {
    let result: GetJarsResult = serde_json::from_str(include_str!("jars.json")).unwrap();
    result.jars
}

fn added() -> AddJarsResult {
    serde_json::from_str(include_str!("added.json")).unwrap()
}

fn again() -> AddJarsResult {
    serde_json::from_str(include_str!("again.json")).unwrap()
}

fn runtime(state: RuntimeState) -> RuntimeFolder {
    serde_json::from_value(json!({
        "folder": "lucene10", "indexMajors": [9, 10], "state": state,
        "path": "/opt/leia/runtimes/lucene10"
    }))
    .unwrap()
}

#[test]
fn the_runtimes_jars_lead_and_the_added_follow_with_their_place_in_the_chain() {
    let (chain, added) = split(&jars(), Some("/opt/leia/runtimes/lucene10"));
    assert_eq!(chain.len(), 13);
    assert_eq!(chain[0].name, "leia-lucene10.jar");
    assert_eq!(chain[0].number, 1);
    let names: Vec<&str> = added.iter().map(|j| j.name.as_str()).collect();
    assert_eq!(
        names,
        [
            "lucene-analysis-stempel-10.6.0.jar",
            "commons-codec-1.17.2.jar",
            "lucene-analysis-phonetic-10.6.0.jar"
        ]
    );
    assert_eq!(added[0].number, 14);
    assert_eq!(added[0].folder, "/home/ana/leia-jars/stempel");
}

#[test]
fn without_lucene_10s_runtime_every_jar_is_one_added() {
    let (chain, added) = split(&jars(), None);
    assert!(chain.is_empty());
    assert_eq!(added.len(), 16);
}

#[test]
fn an_add_says_how_many_jars_it_loaded_and_what_they_added_by_kind() {
    let tr = &crate::words::english();
    let (title, lines) = outcome(tr, &added());
    assert_eq!(title, "Loaded 3 jars");
    assert_eq!(
        lines,
        [
            (
                "Analyzers".to_owned(),
                "org.apache.lucene.analysis.pl.PolishAnalyzer".to_owned()
            ),
            (
                "Token filters".to_owned(),
                "beiderMorse, daitchMokotoffSoundex, doubleMetaphone, phonetic, stempelPolishStem"
                    .to_owned()
            ),
        ]
    );
}

#[test]
fn a_jar_loaded_before_loads_nothing_and_says_which() {
    let tr = &crate::words::english();
    let (title, lines) = outcome(tr, &again());
    assert_eq!(title, "Nothing was loaded");
    assert_eq!(
        lines,
        [(
            "Loaded before".to_owned(),
            "lucene-analysis-stempel-10.6.0.jar".to_owned()
        )]
    );
}

#[test]
fn a_jar_without_components_of_its_own_says_so() {
    let tr = &crate::words::english();
    let mut result = added();
    result.added = again().added;
    let (title, lines) = outcome(tr, &result);
    assert_eq!(title, "Loaded 3 jars");
    assert_eq!(lines[0].0, "Added");
}

#[test]
fn the_note_on_lucene_10s_runtime_shows_until_it_loads() {
    let tr = &crate::words::english();
    assert!(chain_note(tr, &[runtime(RuntimeState::Missing)]).is_some());
    assert!(chain_note(tr, &[runtime(RuntimeState::Incomplete)]).is_some());
    assert_eq!(
        chain_note(tr, &[runtime(RuntimeState::Restart)]).map(|n| n.0),
        Some("lucene10 waits for a restart".to_owned())
    );
    assert!(chain_note(tr, &[runtime(RuntimeState::Loaded)]).is_none());
    assert!(chain_note(tr, &[]).is_none());
}

#[test]
fn the_line_is_sent_with_its_home_and_a_load_lists_the_jars_again() {
    let client = Recorder::default();
    let mut screen = JarsScreen::default();
    screen.refresh(&client);
    screen.refresh(&client);
    assert_eq!(client.names(), ["getJars"], "one list at a time");
    client.answer(0, json!({ "jars": [] }));
    assert_eq!(screen.poll(&client), None);
    assert_eq!(screen.jars.as_deref(), Some(&[][..]));
    client.clear();

    screen.path.set("~/leia-jars/phonetic");
    screen.send(&client);
    assert_eq!(client.names(), ["addJars"]);
    let sent = client.params(0)["paths"][0].as_str().unwrap().to_owned();
    assert!(!sent.starts_with('~'), "{sent}");
    assert!(sent.ends_with("/leia-jars/phonetic"), "{sent}");
    client.answer(0, serde_json::to_value(added()).unwrap());
    assert_eq!(screen.poll(&client), Some(Out::Loaded));
    assert_eq!(client.names(), ["addJars", "getJars"]);
}

#[test]
fn an_add_that_loads_nothing_lists_nothing_again() {
    let client = Recorder::default();
    let mut screen = JarsScreen::default();
    screen.path.set("/x.jar");
    screen.send(&client);
    client.fail(0, "Cannot add the jars: no such jar or directory: /x.jar");
    assert_eq!(screen.poll(&client), None);
    assert_eq!(client.names(), ["addJars"]);
    assert!(screen.outcome.as_ref().is_some_and(Result::is_err));
}
