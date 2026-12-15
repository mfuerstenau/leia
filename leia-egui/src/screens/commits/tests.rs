//! The commits screen's own decisions, on a view that a real leia answered on the demo index (the
//! JSON beside this file, its files cut short: segment `_1` of `segments_4`, the opened commit,
//! selected): what its hand-offs and asks call, where its jump leads, what its marks keep, and the
//! TUI's words for a commit and a segment.

use std::{cell::RefCell, sync::mpsc::Sender};

use serde_json::Value;

use super::*;
use crate::protocol::{DiskGroup, DiskShare};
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

fn segments() -> Vec<Segment> {
    segment_1().commit.expect("the commit is read").segments
}

fn sum(widths: &[f32]) -> f32 {
    widths.iter().sum()
}

#[test]
fn each_segment_is_as_wide_as_its_size_with_the_least_width_at_least() {
    let segments = segments();
    let widths = bar_widths(&segments, 300.0, 4.0).expect("the segments have sizes");
    assert_eq!(widths.len(), 3);
    assert!((sum(&widths) - 300.0).abs() < 0.01);
    assert!(widths.iter().all(|w| *w >= 4.0));
    // _0 is the largest of the demo's, _2 the smallest.
    assert!(widths[0] > widths[1] && widths[1] > widths[2]);
}

#[test]
fn a_segment_without_a_size_is_the_narrowest() {
    let mut segments = segments();
    segments[1].size_in_bytes = None;
    let widths = bar_widths(&segments, 300.0, 4.0).expect("two have sizes");
    assert_eq!(widths[1], 4.0);
    assert!((sum(&widths) - 300.0).abs() < 0.01);
}

#[test]
fn without_a_size_there_is_no_bar() {
    let mut segments = segments();
    for s in &mut segments {
        s.size_in_bytes = None;
    }
    assert!(bar_widths(&segments, 300.0, 4.0).is_none());
    assert!(bar_widths(&[], 300.0, 4.0).is_none());
}

#[test]
fn more_segments_than_room_go_by_size_alone() {
    let segments = segments();
    let widths = bar_widths(&segments, 6.0, 4.0).expect("the segments have sizes");
    assert!((sum(&widths) - 6.0).abs() < 0.01);
    assert!(widths[2] < 4.0);
}

#[test]
fn the_deleted_share_shows_while_there_is_one() {
    let mut s = segments().remove(0);
    s.max_doc = 200;
    s.del_count = 50;
    assert_eq!(deleted_width(&s, 100.0), 25.0);
    s.del_count = 1;
    assert_eq!(deleted_width(&s, 100.0), 2.0);
    assert_eq!(deleted_width(&s, 1.0), 1.0);
    s.del_count = 0;
    assert_eq!(deleted_width(&s, 100.0), 0.0);
}

#[test]
fn the_pointer_finds_its_segment_across_the_gaps() {
    let widths = [10.0, 20.0, 5.0];
    assert_eq!(segment_at(&widths, 2.0, 0.0), Some(0));
    assert_eq!(segment_at(&widths, 2.0, 11.0), Some(0));
    assert_eq!(segment_at(&widths, 2.0, 12.0), Some(1));
    assert_eq!(segment_at(&widths, 2.0, 33.0), Some(1));
    assert_eq!(segment_at(&widths, 2.0, 34.0), Some(2));
    assert_eq!(segment_at(&widths, 2.0, 40.0), None);
}

/// Draws the count of `hints` (CO-4) with `events`: the room it took, and whether it was clicked.
fn summary_frame(
    ctx: &egui::Context,
    hints: &[Message],
    events: Vec<egui::Event>,
) -> (egui::Rect, bool) {
    let input = egui::RawInput {
        screen_rect: Some(egui::Rect::from_min_size(
            egui::Pos2::ZERO,
            vec2(600.0, 200.0),
        )),
        events,
        ..egui::RawInput::default()
    };
    let tr = crate::words::english();
    let mut out = (egui::Rect::NOTHING, false);
    let mut output = ctx.run_ui(input, |ui| {
        let clicked = hints_summary(ui, &tr, hints);
        out = (ui.min_rect(), clicked);
    });
    output.textures_delta.clear();
    out
}

#[test]
fn the_merge_hints_count_shows_only_with_hints_and_a_click_answers() {
    let ctx = egui::Context::default();
    leia_widgets::theme::apply(&ctx, leia_widgets::theme::Theme::ZincDark, true);
    let (none, clicked) = summary_frame(&ctx, &[], vec![]);
    assert_eq!(none.height(), 0.0, "no room without hints");
    assert!(!clicked);

    let hints = [
        crate::words::verbatim("a hint"),
        crate::words::verbatim("another"),
    ];
    let (rect, clicked) = summary_frame(&ctx, &hints, vec![]);
    assert_eq!(rect.height(), SUMMARY_H);
    assert!(!clicked);
    let at = egui::pos2(rect.left() + 6.0, rect.center().y);
    let press = |pressed| egui::Event::PointerButton {
        pos: at,
        button: egui::PointerButton::Primary,
        pressed,
        modifiers: Modifiers::NONE,
    };
    summary_frame(
        &ctx,
        &hints,
        vec![egui::Event::PointerMoved(at), press(true)],
    );
    let (_, clicked) = summary_frame(&ctx, &hints, vec![press(false)]);
    assert!(clicked, "a click on the count shows the commit's details");
}

#[test]
fn the_merge_hints_are_the_views() {
    let mut view = segment_1();
    assert!(view.merge_hints.is_empty() && view.segment_merge_hints.is_empty());
    view.merge_hints = vec![crate::words::verbatim("12 segments for 40.0 KiB")];
    let tr = crate::words::english();
    assert_eq!(
        tr.t_args("gui-commits-merge-summary", &[Arg::number("count", 1)]),
        "1 merge hint"
    );
    assert_eq!(
        crate::words::text(&tr, &view.merge_hints[0]),
        "12 segments for 40.0 KiB"
    );
}

/// The demo's `_2` as leia words its disk usage (CO-5): two groups and a note.
fn disk() -> DiskUsage {
    let share = |group, name: &str, bytes, files, percent: &str| DiskShare {
        group,
        name: crate::words::verbatim(name),
        bytes,
        files,
        share: crate::words::verbatim(percent),
    };
    DiskUsage {
        bytes: 120_000,
        files: 5,
        groups: vec![
            share(DiskGroup::StoredFields, "stored fields", 81_000, 3, "68%"),
            share(DiskGroup::Postings, "postings", 39_000, 2, "33%"),
        ],
        notes: vec![crate::words::verbatim("1 file without a size, left out")],
    }
}

#[test]
fn the_disk_usage_drops_its_bar_before_its_numbers() {
    let (name, bar, size, share) = disk_columns(400.0);
    assert!((SHARE_BAR_MIN..=160.0).contains(&bar));
    assert!(name + bar + size + share + 3.0 * FILE_GAP <= 400.0);
    let (name, bar, size, share) = disk_columns(240.0);
    assert_eq!(bar, 0.0, "no room for a bar");
    assert!(name + size + share + 2.0 * FILE_GAP <= 240.0);
}

#[test]
fn a_share_has_a_sliver_at_least_and_never_more_than_its_bar() {
    assert_eq!(share_width(0, 1000, 100.0), 0.0);
    assert_eq!(share_width(1, 1_000_000, 100.0), 2.0);
    assert_eq!(share_width(500, 1000, 100.0), 50.0);
    assert_eq!(share_width(1000, 1000, 100.0), 100.0);
    assert_eq!(share_width(5, 0, 100.0), 0.0);
}

#[test]
fn the_disk_usage_shows_its_size_and_files_with_its_words() {
    let tr = crate::words::english();
    let usage = disk();
    assert_eq!(disk_detail(&tr, &usage), "117.2 KiB · 5 files");
    assert_eq!(tr.t("common-commits-disk-usage"), "Disk usage");
    let ctx = egui::Context::default();
    leia_widgets::theme::apply(&ctx, leia_widgets::theme::Theme::ZincDark, true);
    for width in [400.0, 200.0] {
        let input = egui::RawInput {
            screen_rect: Some(egui::Rect::from_min_size(
                egui::Pos2::ZERO,
                vec2(width, 400.0),
            )),
            ..egui::RawInput::default()
        };
        let mut height = 0.0;
        let mut output = ctx.run_ui(input, |ui| {
            disk_usage(ui, &tr, &usage);
            height = ui.min_rect().height();
        });
        output.textures_delta.clear();
        // The heading, two groups and the note.
        assert!(height >= 20.0 + 2.0 * 18.0 + 12.0, "{width}: {height}");
    }
}
