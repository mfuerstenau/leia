//! The check screen's own decisions, on views that a real leia answered (the JSON beside this file,
//! the paths shortened): `view.json`, the demo index checked at level 2 with segment `_1` marked,
//! clean; `bad.json`, leia-core's test indexes opened as one without a reader and checked at level
//! 1, two of them broken, its output cut to the window's first lines. What the rows are, what each
//! ask calls with which params, and the words of the outcome.

use std::{cell::RefCell, sync::mpsc::Sender};

use serde_json::Value;

use super::*;
use crate::rpc::{Answer, Method, Pending};

fn marked() -> CheckView {
    serde_json::from_str(include_str!("view.json")).expect("the view reads")
}

fn bad() -> CheckView {
    serde_json::from_str(include_str!("bad.json")).expect("the view reads")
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

fn live(view: CheckView) -> CheckScreen {
    let mut screen = CheckScreen::default();
    screen.session.set_view_for_test(view);
    screen
}

#[test]
fn the_rows_are_each_index_then_its_segments() {
    let view = marked();
    let rows = rows(&view);
    assert_eq!(rows.len(), 4);
    assert_eq!(
        rows[0],
        Row {
            index: 0,
            segment: None
        }
    );
    assert_eq!(
        rows[2],
        Row {
            index: 0,
            segment: Some(1)
        }
    );

    let rows = super::rows(&bad());
    // custom-codec has no readable commit, so no segments; the others have theirs.
    assert_eq!(rows[0].segment, None);
    assert_eq!(rows[1].segment, None, "custom-formats follows at once");
    assert_eq!(rows[2].segment, Some(0));
}

#[test]
fn a_toggle_names_the_index_by_position_and_the_segment_by_name() {
    let view = marked();
    let index = toggle_params(
        &view,
        Row {
            index: 0,
            segment: None,
        },
    );
    assert_eq!((index.index, index.segment), (0, None));
    let segment = toggle_params(
        &view,
        Row {
            index: 0,
            segment: Some(1),
        },
    );
    assert_eq!(segment.segment.as_deref(), Some("_1"));
    assert_eq!(segment.session, view.session);
}

#[test]
fn each_ask_is_its_call() {
    let client = Recorder::default();
    let mut screen = live(marked());
    screen.act(
        &client,
        Ask::Toggle(Row {
            index: 0,
            segment: Some(2),
        }),
    );
    screen.act(&client, Ask::ToggleAll);
    screen.act(&client, Ask::Level(3));
    screen.act(&client, Ask::Threads(4));
    screen.act(&client, Ask::Run);
    screen.act(&client, Ask::Cancel);
    screen.act(&client, Ask::ListAgain);
    screen.act(&client, Ask::Scroll(40, false));
    assert_eq!(
        client.names(),
        [
            "toggleCheck",
            "toggleCheckAll",
            "setCheckLevel",
            "setCheckThreads",
            "runCheck",
            "cancelCheck",
            "listCheckTargetsAgain",
            "scrollCheckOutput"
        ]
    );
    assert_eq!(client.params(0)["segment"], "_2");
    assert_eq!(client.params(2)["level"], 3);
    assert_eq!(client.params(3)["threads"], 4);
    assert_eq!(client.params(7)["top"], 40);
    assert_eq!(client.params(7)["follow"], false);
}

#[test]
fn a_run_starts_a_report_of_its_own_and_focuses_it() {
    let client = Recorder::default();
    let mut screen = live(marked());
    let before = screen.run;
    screen.act(&client, Ask::Run);
    assert_eq!(screen.run, before + 1, "the output scrolls anew");
    assert!(screen.focus_output);
}

#[test]
fn nothing_is_asked_of_a_session_leia_ended() {
    let client = Recorder::default();
    let mut screen = CheckScreen::default();
    screen.act(&client, Ask::Run);
    screen.act(&client, Ask::ListAgain);
    assert!(client.names().is_empty());
}

#[test]
fn another_index_puts_the_cursor_back() {
    let mut screen = live(marked());
    screen.cursor = 3;
    let run = screen.run;
    screen.index_changed();
    assert_eq!(screen.cursor, 0);
    assert_ne!(screen.run, run);
}

#[test]
fn an_index_that_is_the_opened_path_takes_the_folders_name() {
    let view = marked();
    assert_eq!(view.indexes[0].name, ".");
    assert_eq!(display_name(&view.indexes[0]), "demo");
    assert_eq!(display_name(&bad().indexes[1]), "custom-formats");
}

#[test]
fn mark_all_clears_once_everything_is_marked() {
    let mut view = marked();
    assert!(!all_marked(&view), "some of the demo is marked");
    view.indexes[0].mark = CheckMark::All;
    assert!(all_marked(&view));
    view.indexes.clear();
    assert!(!all_marked(&view), "nothing to mark");
}

#[test]
fn a_clean_check_has_no_problems() {
    let tr = &crate::words::english();
    let view = marked();
    assert_eq!(view.check, CheckState::Done);
    assert_eq!(view.tone, CheckTone::Ok);
    assert!(problems(tr, &view).is_empty());
}

#[test]
fn a_bad_check_words_each_problem_and_each_broken_segment() {
    let tr = &crate::words::english();
    let view = bad();
    assert_eq!(view.tone, CheckTone::Bad);
    let found = problems(tr, &view);
    assert_eq!(found.len(), 2, "{found:?}");
    assert_eq!(
        found[0],
        "custom-codec: A commit can't be read: see the output for why."
    );
    assert!(
        found[1].starts_with("custom-formats: _0 (3 docs, 4.1 KiB): An SPI class"),
        "{}",
        found[1]
    );
}

#[test]
fn the_details_say_a_commit_or_why_it_cant_be_read() {
    let tr = &crate::words::english();
    let view = bad();
    let (text, error) = detail(tr, &Target::Index(&view.indexes[0]));
    assert!(error);
    assert!(text.starts_with("segments_1 can't be read"), "{text}");
    let (text, error) = detail(tr, &Target::Index(&view.indexes[2]));
    assert!(!error);
    assert_eq!(text, "segments_4 · 3 segments");
    let (text, error) = detail(tr, &Target::Segment(&view.indexes[1].segments[0]));
    assert!(error);
    assert!(text.starts_with("An SPI class"), "{text}");
}

#[test]
fn an_index_counts_its_segments_documents() {
    let view = marked();
    assert_eq!(docs(&Target::Index(&view.indexes[0])), Some(500));
    assert_eq!(
        docs(&Target::Segment(&view.indexes[0].segments[2])),
        Some(100)
    );
    assert_eq!(docs(&Target::Index(&bad().indexes[0])), None);
}

#[test]
fn the_levels_read_as_the_select_shows_them() {
    let tr = &crate::words::english();
    let view = marked();
    let names: Vec<String> = view
        .levels
        .iter()
        .map(|l| level_text(l.level, &crate::words::text(tr, &l.name)))
        .collect();
    assert_eq!(names, ["1 · checksums", "2 · integrity", "3 · slow"]);
    assert_eq!(run_detail(tr, &view), "level 2 · integrity · 20 threads");
}

#[test]
fn the_output_tones_are_the_widgets() {
    let view = bad();
    let tones: Vec<output::Tone> = view.lines.iter().map(|l| tone(l.tone)).collect();
    assert_eq!(tones[2], output::Tone::Error);
    assert!(tones.contains(&output::Tone::Warning));
}
