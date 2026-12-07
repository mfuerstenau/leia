//! The log over views that `leia --rpc` answered: at INFO as it started, then at FINE with
//! `copyLog`'s copy, and the view after it, which has none.

use serde_json::json;

use super::*;
use crate::{protocol::LogView, rpc::testing::Recorder};

fn view(json: &str) -> LogView {
    serde_json::from_str(json).expect("the view decodes")
}

fn info() -> LogView {
    view(include_str!("info.json"))
}

fn copy() -> LogView {
    view(include_str!("copy.json"))
}

fn fine() -> LogView {
    view(include_str!("fine.json"))
}

#[test]
fn a_records_level_gives_its_lines_tone() {
    let view = info();
    let tones: Vec<Tone> = view.lines.iter().map(|l| tone(l.level)).collect();
    assert_eq!(tones[0], Tone::Plain);
    assert_eq!(tones[1], Tone::Warning, "the vector module's warning");
    assert_eq!(tone(LogLevel::Severe), Tone::Error);
    assert_eq!(tone(LogLevel::Fine), Tone::Plain);
}

#[test]
fn the_levels_run_from_severe_to_finest_as_the_views_name_them() {
    let tr = &crate::words::english();
    assert_eq!(level_name(tr, info().level), "INFO");
    assert_eq!(level_name(tr, fine().level), "FINE");
    let names: Vec<String> = LEVELS.iter().map(|(_, key)| tr.t(key)).collect();
    assert_eq!(
        names,
        [
            "SEVERE", "WARNING", "INFO", "CONFIG", "FINE", "FINER", "FINEST"
        ]
    );
}

#[test]
fn only_a_buffer_that_let_records_go_says_so() {
    let tr = &crate::words::english();
    assert_eq!(dropped_line(tr, &info()), None);
    let mut view = info();
    view.dropped = 2318;
    assert_eq!(
        dropped_line(tr, &view).as_deref(),
        Some("the oldest 2,318 records dropped")
    );
    view.dropped = 1;
    assert_eq!(
        dropped_line(tr, &view).as_deref(),
        Some("the oldest 1 record dropped")
    );
}

#[test]
fn a_copy_is_taken_once_and_says_what_it_copied() {
    let tr = &crate::words::english();
    let mut screen = LogScreen::default();
    screen.session.set_view_for_test(copy());
    let text = screen.take_copy(tr).expect("the copy");
    assert!(text.starts_with("19:30:56.014 INFO    [io.github.mfuerstenau.leia.app.Main]"));
    assert_eq!(screen.take_copy(tr), None, "the same view copies once");
    let message = screen.message.clone().expect("a message");
    assert!(message.starts_with("Copied 26 records, "), "{message}");

    screen.session.set_view_for_test(fine());
    assert_eq!(screen.take_copy(tr), None, "the view after has no copy");
}

#[test]
fn the_screen_asks_its_session_with_its_id() {
    let client = Recorder::default();
    let mut screen = LogScreen::default();
    screen.ensure_started(&client);
    assert_eq!(client.names(), ["startLogWindow"]);
    assert_eq!(client.params(0), json!({ "window": WINDOW }));
    screen.session.set_view_for_test(info());
    client.clear();

    screen.act(&client, Ask::Level(LogLevel::Fine));
    screen.act(&client, Ask::Scroll(4, false));
    screen.act(&client, Ask::Copy);
    assert_eq!(client.names(), ["setLogLevel", "scrollLog", "copyLog"]);
    assert_eq!(client.params(0), json!({ "session": 1, "level": "FINE" }));
    assert_eq!(
        client.params(1),
        json!({ "session": 1, "top": 4, "follow": false })
    );
    assert_eq!(client.params(2), json!({ "session": 1 }));

    client.clear();
    screen.close(&client);
    assert_eq!(client.names(), ["closeSession"]);
}

#[test]
fn a_copy_of_nothing_is_worded_too() {
    let tr = &crate::words::english();
    assert_eq!(copied(tr, 0, 0), "Copied 0 records, 0 B");
    assert_eq!(copied(tr, 1, 10), "Copied 1 record, 10 B");
}

#[test]
fn a_selection_copied_says_whether_it_had_every_line() {
    let tr = &crate::words::english();
    assert_eq!(selection_copied(tr, 1, 1), "Copied 1 line");
    assert_eq!(selection_copied(tr, 12, 12), "Copied 12 lines");
    assert_eq!(
        selection_copied(tr, 401, 1200),
        format!(
            "Copied 401 of {} lines; Copy all copies every record",
            crate::format::num(tr, 1200)
        )
    );
}
