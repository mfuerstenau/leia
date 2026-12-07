//! The commits screen's own decisions, on a view that a real leia answered on the demo index (the
//! JSON beside this file, its files cut short: segment `_1` of `segments_4`, the opened commit,
//! selected): what its hand-offs and asks call, where its jump leads, what its marks keep, and the
//! TUI's words for a commit and a segment.

use std::{cell::RefCell, sync::mpsc::Sender};

use serde_json::Value;

use super::*;
use crate::rpc::{Answer, Method, Pending};

fn segment_1() -> CommitsView {
    serde_json::from_str(include_str!("view.json")).expect("the view reads")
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

fn live() -> CommitsScreen {
    let mut screen = CommitsScreen::default();
    screen.session.set_view_for_test(segment_1());
    screen
}

#[test]
fn a_documents_segment_waits_for_the_session_then_shows_once() {
    let client = Recorder::default();
    let mut screen = CommitsScreen::default();
    screen.show(Show::Segment {
        index: 0,
        segment: "_2".into(),
    });
    screen.poll(&client, &[]);
    assert!(client.names().is_empty(), "no session yet");
    assert!(screen.busy(), "the hand-off waits");
    assert_eq!(screen.subject, Subject::Segment, "the segment's details");

    screen.session.set_view_for_test(segment_1());
    screen.poll(&client, &[]);
    screen.poll(&client, &[]);
    assert_eq!(client.names(), ["showCommitsSegment"]);
    let params = client.params(0);
    assert_eq!(params["index"], 0);
    assert_eq!(params["segment"], "_2");
}

#[test]
fn each_ask_is_its_call_and_says_what_the_details_show() {
    let client = Recorder::default();
    let mut screen = live();
    screen.act(&client, Ask::Segment(2));
    assert_eq!(screen.subject, Subject::Segment);
    screen.act(&client, Ask::Commit(3));
    assert_eq!(screen.subject, Subject::Commit);
    screen.act(&client, Ask::Segment(0));
    screen.act(&client, Ask::Index(1));
    assert_eq!(
        screen.subject,
        Subject::Commit,
        "another directory: its commit"
    );
    screen.act(&client, Ask::ReadAgain);
    assert_eq!(
        client.names(),
        [
            "selectCommitSegment",
            "selectCommit",
            "selectCommitSegment",
            "selectCommitsIndex",
            "readCommitsAgain"
        ]
    );
    assert_eq!(client.params(0)["row"], 2);
    assert_eq!(client.params(1)["row"], 3);
    assert_eq!(client.params(3)["row"], 1);
    assert_eq!(client.params(4)["session"], 1);
}

#[test]
fn nothing_is_asked_of_a_session_leia_ended() {
    let client = Recorder::default();
    let mut screen = CommitsScreen::default();
    screen.act(&client, Ask::ReadAgain);
    assert!(!screen.mark(&client, 1), "no view, no mark");
    assert!(client.names().is_empty());
}

#[test]
fn the_jump_goes_where_the_view_says_or_nowhere() {
    let view = segment_1();
    let Some(HandOff::Documents(documents::Show::Segment { index, segment })) = jump(&view) else {
        panic!("the documents of _1");
    };
    assert_eq!((index, segment.as_str()), (0, "_1"));

    let mut refused = segment_1();
    refused.documents = Some(CommitsJump {
        index: 0,
        segment: "_1".into(),
        does: None,
        note: Some(crate::words::verbatim(
            "opened without a reader: no documents to show",
        )),
    });
    assert!(jump(&refused).is_none());
    refused.documents = None;
    assert!(jump(&refused).is_none());
}

#[test]
fn a_mark_keeps_what_the_details_showed() {
    let client = Recorder::default();
    let mut screen = live();
    screen.subject = Subject::Segment;
    assert!(screen.mark(&client, 7));
    screen.subject = Subject::Commit;
    screen.restore(&client, 7);
    assert_eq!(screen.subject, Subject::Segment);
    assert!(screen.focus_segments);
    assert_eq!(client.names(), ["markCommits", "restoreCommits"]);
    assert_eq!(client.params(1)["mark"], 7);

    screen.index_changed();
    assert!(screen.marks.is_empty(), "another index drops the marks");
    assert_eq!(screen.subject, Subject::Commit);
}

#[test]
fn the_marks_are_the_last_ones() {
    let client = Recorder::default();
    let mut screen = live();
    for mark in 0..=MAX_MARKS as i64 {
        screen.mark(&client, mark);
    }
    assert_eq!(screen.marks.len(), MAX_MARKS);
    assert!(!screen.marks.contains_key(&0));
}

#[test]
fn an_unreadable_commit_is_a_row_after_the_commits() {
    let mut view = segment_1();
    assert!(selected_unreadable(&view).is_none());
    view.unreadable.push(UnreadableCommit {
        segments_file: "segments_5".into(),
        message: "Missing codec: the index needs the codec 'LeiaTest', which isn't loaded".into(),
    });
    view.commit_row = 4;
    assert_eq!(
        selected_unreadable(&view).map(|u| u.segments_file.as_str()),
        Some("segments_5")
    );
    assert_eq!(commit_rows(&view).len(), 5);
}

#[test]
fn the_words_are_the_tuis() {
    let tr = &crate::words::english();
    let view = segment_1();
    let details = view.commit.as_ref().unwrap();
    assert_eq!(
        user_data(&details.commit.user_data),
        "docs=500, source=demo product catalogue, writer=leia DemoIndexWriter"
    );
    assert_eq!(
        segments_detail(tr, &details.segments),
        "3 · documents 0–499"
    );
    assert_eq!(documents_span(tr, 200, 200), "Documents 200–399");
    assert_eq!(documents_span(tr, 7, 1), "Document 7");
    assert_eq!(documents_span(tr, 0, 0), "No documents");
    assert_eq!(size(tr, 351), "351 B");
    assert_eq!(size(tr, 537_191), "524.6 KiB");
    assert_eq!(size(tr, 1_054_525), "1.0 MiB");
    assert_eq!(overlays(tr, 0, 0), "–");
    assert_eq!(overlays(tr, 1, 2), "1 field, 2 layers");
    assert_eq!(
        crate::format::counted(tr, "gui-count-commits", 1),
        "1 commit"
    );
    assert_eq!(
        crate::format::counted(tr, "gui-count-commits", 4),
        "4 commits"
    );
    assert_eq!(
        diagnostic(tr, "timestamp", "1795999635850"),
        "1795999635850 (2026-11-30 00:47:15 UTC)"
    );
    assert_eq!(diagnostic(tr, "os", "Linux"), "Linux");
    assert_eq!(
        diagnostic(tr, "timestamp", "951782400000"),
        "951782400000 (2000-02-29 00:00:00 UTC)"
    );
}

#[test]
fn a_version_is_compared_as_the_tui_does() {
    assert!(at_least("10.6.0", 10, 6));
    assert!(!at_least("10.5.1", 10, 6));
    assert!(at_least("9.10.0", 9, 10));
    assert!(!at_least("9.9.2", 9, 10));
    assert!(!at_least("7.x", 7, 4), "an unparsed minor is 0");
    assert!(at_least("8.x", 7, 4));
    assert!(!at_least("6.6.1", 7, 4));
    assert!(
        at_least("unknown", 7, 4),
        "one that doesn't parse leaves nothing out"
    );
}

#[test]
fn the_files_and_the_field_formats_are_grouped() {
    let tr = &crate::words::english();
    let view = segment_1();
    let details = view.commit.as_ref().unwrap();
    let total: i64 = details.files.iter().filter_map(|f| f.size).sum();
    assert_eq!(
        files_detail(tr, &details.files),
        format!("{} files · {}", details.files.len(), size(tr, total))
    );
    let mut missing = details.files.clone();
    missing[0].size = None;
    assert!(files_detail(tr, &missing).ends_with("size unknown"));

    let segment = &details.segments[1];
    let kinds = field_formats(tr, &segment.field_formats);
    let names: Vec<&str> = kinds.iter().map(|(k, _)| k.as_str()).collect();
    assert_eq!(names, ["postings", "doc values", "KNN vectors"]);
    let vectors = &kinds[2].1["Lucene99HnswVectorsFormat"];
    assert_eq!(vectors, &["embedding", "fingerprint"]);
}

#[test]
fn a_file_name_gets_what_the_size_and_the_segment_leave() {
    assert_eq!(file_columns(350.0, false), (350.0 - 76.0 - 12.0, 76.0, 0.0));
    assert_eq!(
        file_columns(350.0, true),
        (350.0 - 76.0 - 56.0 - 24.0, 76.0, 56.0)
    );
    assert_eq!(file_columns(100.0, true).0, 60.0);
}
