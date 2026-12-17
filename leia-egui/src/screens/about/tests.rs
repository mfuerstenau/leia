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

/// The dialog on a screen of a size, drawn headless.
struct Drawn {
    ctx: egui::Context,
    size: egui::Vec2,
    about: AboutWindow,
    runtimes: Vec<RuntimeFolder>,
    opened: Option<OpenIndexResult>,
    language: Language,
}

impl Drawn {
    fn new(width: f32, height: f32) -> Self {
        let ctx = egui::Context::default();
        theme::apply(&ctx, theme::Theme::ZincDark, true);
        let mut about = AboutWindow::default();
        about.show(Tab::About);
        Self {
            ctx,
            size: egui::vec2(width, height),
            about,
            runtimes: runtimes(),
            opened: None,
            language: Language::english(),
        }
    }

    /// Draws a tab until it has settled, and answers the last frame's shapes.
    fn tab(&mut self, tab: Tab) -> Vec<egui::epaint::ClippedShape> {
        self.about.tab = tab;
        let mut shapes = Vec::new();
        for _ in 0..30 {
            let input = egui::RawInput {
                screen_rect: Some(egui::Rect::from_min_size(egui::Pos2::ZERO, self.size)),
                ..egui::RawInput::default()
            };
            let facts = Facts {
                runtimes: &self.runtimes,
                servers: &[],
                opened: self.opened.as_ref(),
                missing_runtime: None,
                language: &self.language,
                remote: None,
                update: (None, None),
            };
            let mut output = self.ctx.run_ui(input, |ui| {
                self.about.ui(ui.ctx(), &facts);
            });
            output.textures_delta.clear();
            shapes = output.shapes;
        }
        shapes
    }

    fn dialog(&self) -> egui::Rect {
        let id = egui::Id::unique(("leia-window", "about"));
        self.ctx.memory(|m| m.area_rect(id)).unwrap()
    }
}

#[test]
fn the_dialog_keeps_its_size_across_its_tabs() {
    for (width, height) in [(1280.0, 800.0), (560.0, 420.0)] {
        let mut drawn = Drawn::new(width, height);
        drawn.tab(Tab::About);
        let opened = drawn.dialog();
        assert!(opened.height() <= height, "{opened:?} on {height}");
        drawn.tab(Tab::Notices);
        assert_eq!(drawn.dialog(), opened, "on Notices, {width}×{height}");
        drawn.tab(Tab::About);
        assert_eq!(drawn.dialog(), opened, "back on About, {width}×{height}");
    }
}

#[test]
fn the_notices_fill_their_box() {
    let mut drawn = Drawn::new(1280.0, 800.0);
    drawn.tab(Tab::About);
    let first = notice_lines().next().unwrap();
    let all: std::collections::HashSet<&str> = notice_lines().collect();
    let shapes = drawn.tab(Tab::Notices);
    // The box clips its lines: the clip rect of the first line is what shows of the list.
    let mut visible = None;
    let mut lowest = 0.0_f32;
    for clipped in &shapes {
        let egui::Shape::Text(text) = &clipped.shape else {
            continue;
        };
        if text.galley.text() == first {
            visible = Some(clipped.clip_rect);
        }
        if all.contains(text.galley.text()) {
            lowest = lowest.max(text.pos.y + text.galley.size().y);
        }
    }
    let visible = visible.expect("the first line is drawn");
    assert!(visible.height() > 200.0, "{visible:?}");
    assert!(
        lowest >= visible.bottom() - NOTICE_LINE,
        "the lines end at {lowest}, the box at {}",
        visible.bottom()
    );
}

#[test]
fn the_notices_are_set_left() {
    let mut drawn = Drawn::new(1280.0, 800.0);
    let all: std::collections::HashSet<&str> = notice_lines().filter(|l| !l.is_empty()).collect();
    let lefts: std::collections::BTreeSet<i32> = drawn
        .tab(Tab::Notices)
        .iter()
        .filter_map(|clipped| match &clipped.shape {
            egui::Shape::Text(text) if all.contains(text.galley.text()) => {
                Some((text.pos.x + text.galley.rect.left()).round() as i32)
            }
            _ => None,
        })
        .collect();
    assert_eq!(lefts.len(), 1, "the lines start at {lefts:?}");
}

#[test]
fn about_shows_an_open_index_whole_without_scrolling() {
    let mut drawn = Drawn::new(1280.0, 800.0);
    drawn.about.answered = Some(version());
    drawn.opened = Some(opened("READER"));
    let last = read_by(&crate::words::english(), drawn.opened.as_ref().unwrap());
    let shapes = drawn.tab(Tab::About);
    let line = shapes.iter().find_map(|clipped| match &clipped.shape {
        egui::Shape::Text(text) if text.galley.text() == last => {
            Some((text.pos.y + text.galley.size().y, clipped.clip_rect))
        }
        _ => None,
    });
    let (bottom, clip) = line.expect("what reads the index is drawn");
    assert!(bottom <= clip.bottom(), "{bottom} below {clip:?}");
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
