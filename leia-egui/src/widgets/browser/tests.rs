use serde_json::{Value, json};

use super::*;
use crate::rpc::testing::Recorder;

/// A listing of `path` under the home `/home/ana`, with these entries: a name ending in `/` is
/// a folder.
fn listing(path: &str, entries: &[&str]) -> Value {
    let entries: Vec<Value> = entries
        .iter()
        .map(|name| match name.strip_suffix('/') {
            Some(folder) => {
                json!({"name": folder, "directory": true, "hidden": folder.starts_with('.')})
            }
            None => {
                json!({"name": name, "directory": false, "hidden": false, "size": 3, "modified": 0})
            }
        })
        .collect();
    let parent = std::path::Path::new(path)
        .parent()
        .map(|p| p.to_string_lossy().into_owned());
    json!({
        "path": path,
        "parent": parent,
        "entries": entries,
        "truncated": false,
        "roots": ["/"],
        "home": "/home/ana",
    })
}

fn opened(browse: Browse, from: &str, answer: Value) -> (Browser, Recorder) {
    let calls = Recorder::default();
    let mut browser = Browser::new("test");
    browser.open(&calls, browse, from);
    calls.answer(0, answer);
    browser.poll(&calls);
    (browser, calls)
}

fn row(browser: &Browser, name: &str) -> usize {
    let listing = browser.listing.as_ref().unwrap();
    browser
        .order
        .iter()
        .position(|&i| listing.entries[i].name == name)
        .unwrap()
}

#[test]
fn it_opens_at_the_path_typed_and_lists_what_it_picks() {
    let calls = Recorder::default();
    let mut browser = Browser::new("test");
    assert!(!browser.is_open());
    browser.open(&calls, Browse::Save, "~/exports/terms.txt");
    assert!(browser.is_open());
    assert_eq!(calls.names(), ["listDirectory"]);
    assert_eq!(calls.params(0)["path"], "~/exports/terms.txt");
    assert_eq!(calls.params(0)["files"], "ALL");
    assert_eq!(calls.params(0)["hidden"], false);

    let folder = |browse| {
        let calls = Recorder::default();
        Browser::new("test").open(&calls, browse, "");
        calls.params(0)
    };
    // A folder to choose lists its files too, which show what is in it (issue #4).
    assert_eq!(folder(Browse::Folder { create: true })["files"], "ALL");
    let jars = Browse::Open {
        files: PathFileKind::Jar,
        folders: true,
        filter: "gui-jars-filter",
    };
    assert_eq!(folder(jars)["files"], "JAR");
}

#[test]
fn a_file_to_write_takes_the_name_typed_once() {
    let mut answer = listing("/home/ana/exports", &["old/", "terms.txt"]);
    answer["name"] = json!("new.txt");
    let (mut browser, calls) = opened(Browse::Save, "~/exports/new.txt", answer);
    assert_eq!(browser.name, "new.txt");
    assert_eq!(browser.location.text, "~/exports");
    assert_eq!(
        browser.choice().as_deref(),
        Some("/home/ana/exports/new.txt")
    );

    // A file clicked is the name; another folder keeps it.
    browser.select(row(&browser, "terms.txt"));
    assert_eq!(browser.name, "terms.txt");
    assert!(browser.enter(&calls, row(&browser, "old")).is_none());
    let mut answer = listing("/home/ana/exports/old", &[]);
    answer["name"] = json!("other.txt");
    calls.answer(1, answer);
    browser.poll(&calls);
    assert_eq!(browser.name, "terms.txt", "only the first listing names it");
    assert_eq!(
        browser.choice().as_deref(),
        Some("/home/ana/exports/old/terms.txt")
    );

    browser.name = "  ".into();
    assert!(browser.choice().is_none(), "no name, nothing to save");
}

#[test]
fn enter_opens_a_folder_and_chooses_a_file() {
    let jars = Browse::Open {
        files: PathFileKind::Jar,
        folders: false,
        filter: "gui-jars-filter",
    };
    let (mut browser, calls) = opened(jars, "/opt", listing("/opt", &["lib/", "analysis.jar"]));
    assert!(
        browser.choice().is_none(),
        "nothing selected, no folder taken"
    );

    assert!(browser.enter(&calls, row(&browser, "lib")).is_none());
    assert_eq!(calls.names(), ["listDirectory", "listDirectory"]);
    assert_eq!(calls.params(1)["path"], "/opt/lib");
    assert_eq!(
        browser
            .enter(&calls, row(&browser, "analysis.jar"))
            .as_deref(),
        Some("/opt/analysis.jar")
    );
}

#[test]
fn a_folder_is_the_one_selected_or_the_one_shown() {
    let (mut browser, _) = opened(
        Browse::Folder { create: false },
        "/data",
        listing("/data", &["a/", "b/"]),
    );
    assert_eq!(browser.choice().as_deref(), Some("/data"));
    browser.select(row(&browser, "b"));
    assert_eq!(browser.choice().as_deref(), Some("/data/b"));
}

#[test]
fn a_folder_to_choose_shows_its_files_but_never_chooses_one() {
    let (mut browser, calls) = opened(
        Browse::Folder { create: false },
        "/data/demo",
        listing("/data/demo", &["sub/", "_0.cfs", "segments_2"]),
    );
    assert_eq!(
        browser.enter(&calls, row(&browser, "segments_2")),
        None,
        "a file only shows"
    );
    assert_eq!(calls.names(), ["listDirectory"], "nor is it listed");
    // A file selected leaves the folder shown to choose.
    assert_eq!(browser.choice().as_deref(), Some("/data/demo"));
}

#[test]
fn an_index_folder_says_choose_folder_opens_it() {
    let open = Browse::Folder { create: false };
    let (browser, _) = opened(open, "/d", listing("/d", &["_0.cfs", "segments_a1"]));
    assert!(browser.shows_index());
    let (browser, _) = opened(open, "/d", listing("/d", &["segments"]));
    assert!(browser.shows_index(), "Lucene 2's commit");
    let (browser, _) = opened(open, "/d", listing("/d", &["segments.gen", "x/"]));
    assert!(!browser.shows_index());
    let (browser, _) = opened(open, "/d", listing("/d", &["segments_/"]));
    assert!(!browser.shows_index(), "a folder is no commit");
    // A copy's folder is written into, not opened.
    let copy = Browse::Folder { create: true };
    let (browser, _) = opened(copy, "/d", listing("/d", &["segments_1"]));
    assert!(!browser.shows_index());
}

#[test]
fn a_folder_of_jars_may_be_chosen_too() {
    let jars = Browse::Open {
        files: PathFileKind::Jar,
        folders: true,
        filter: "gui-jars-filter",
    };
    let (mut browser, _) = opened(jars, "/opt", listing("/opt", &["lib/", "a.jar"]));
    assert_eq!(browser.choice().as_deref(), Some("/opt"));
    browser.select(row(&browser, "lib"));
    assert_eq!(browser.choice().as_deref(), Some("/opt/lib"));
}

#[test]
fn up_lists_the_parent_with_the_folder_left_selected() {
    let (mut browser, calls) = opened(
        Browse::Folder { create: false },
        "/data/b",
        listing("/data/b", &[]),
    );
    browser.up(&calls);
    assert_eq!(calls.params(1)["path"], "/data");
    calls.answer(1, listing("/data", &["a/", "b/", "c/"]));
    browser.poll(&calls);
    assert_eq!(browser.selected, Some(1));
    assert_eq!(browser.choice().as_deref(), Some("/data/b"));

    let (mut root, calls) = opened(Browse::Save, "/", listing("/", &["data/"]));
    root.up(&calls);
    assert_eq!(calls.names().len(), 1, "a root has nothing above");
}

#[test]
fn a_listing_asked_later_drops_the_one_before() {
    let calls = Recorder::default();
    let mut browser = Browser::new("test");
    browser.open(&calls, Browse::Folder { create: false }, "/a");
    browser.list(&calls, "/b");
    calls.answer(0, listing("/a", &["late/"]));
    browser.poll(&calls);
    assert!(browser.listing.is_none(), "the first answer is dropped");
    calls.answer(1, listing("/b", &["x/"]));
    browser.poll(&calls);
    assert_eq!(browser.listing.as_ref().unwrap().path, "/b");
}

#[test]
fn a_failed_listing_says_why_and_the_next_one_goes_on() {
    let calls = Recorder::default();
    let mut browser = Browser::new("test");
    browser.open(&calls, Browse::Folder { create: false }, "/a");
    calls.fail(0, "leia ended");
    browser.poll(&calls);
    assert_eq!(
        browser.failed.as_ref().map(|e| e.message.as_str()),
        Some("leia ended")
    );
    browser.list(&calls, "/a");
    assert!(browser.failed.is_none());
}

#[test]
fn a_leia_without_the_browser_s_methods_is_named_older() {
    let tr = &crate::words::english();
    let calls = Recorder::default();
    let mut browser = Browser::new("test");
    browser.open(&calls, Browse::Folder { create: false }, "/a");
    calls.lack(0, "listDirectory");
    browser.poll(&calls);
    let failed = browser.failed.as_ref().expect("failed").text(tr);
    assert_eq!(
        failed,
        format!(
            "This leia is older than leia-gui {} and lacks listDirectory: update leia where it runs.",
            env!("CARGO_PKG_VERSION")
        )
    );
}

#[test]
fn hidden_entries_are_asked_for_again_in_the_folder_shown() {
    let (mut browser, calls) = opened(
        Browse::Folder { create: false },
        "/data",
        listing("/data", &["a/"]),
    );
    browser.toggle_hidden(&calls);
    assert_eq!(calls.params(1)["path"], "/data");
    assert_eq!(calls.params(1)["hidden"], true);
}

#[test]
fn a_new_folder_is_created_in_the_folder_shown_and_selected() {
    let (mut browser, calls) = opened(
        Browse::Folder { create: true },
        "/data",
        listing("/data", &["a/"]),
    );
    browser.new_folder = Some(" copy ".into());
    browser.create(&calls);
    assert_eq!(calls.names()[1], "createDirectory");
    assert_eq!(calls.params(1), json!({"parent": "/data", "name": "copy"}));

    calls.answer(1, json!({"path": "/data/copy"}));
    browser.poll(&calls);
    assert!(browser.new_folder.is_none());
    assert_eq!(calls.names()[2], "listDirectory", "listed again");
    calls.answer(2, listing("/data", &["a/", "copy/"]));
    browser.poll(&calls);
    assert_eq!(browser.choice().as_deref(), Some("/data/copy"));
}

#[test]
fn a_refused_folder_keeps_its_name_and_says_why() {
    let (mut browser, calls) = opened(Browse::Save, "/data", listing("/data", &[]));
    browser.new_folder = Some("index".into());
    browser.create(&calls);
    calls.answer(
        1,
        json!({"refused": {"key": "client-paths-exists", "args": [
            {"name": "path", "kind": "TEXT", "value": "/data/index"}], "fallback": "Already there: /data/index"}}),
    );
    browser.poll(&calls);
    assert_eq!(browser.new_folder.as_deref(), Some("index"));
    assert!(
        matches!(&browser.refused, Some(Refused::Words(m)) if m.key == "client-paths-exists"),
        "{:?}",
        browser.refused
    );
    assert_eq!(calls.names().len(), 2, "nothing listed again");
}

#[test]
fn closing_forgets_the_listing() {
    let (mut browser, _) = opened(Browse::Save, "/data", listing("/data", &[]));
    browser.close();
    assert!(!browser.is_open());
    assert!(browser.listing.is_none());
}

#[test]
fn folders_come_first_then_the_column_sorted_by() {
    let entries: Vec<DirectoryEntry> = serde_json::from_value(json!([
        {"name": "b.jar", "directory": false, "hidden": false, "size": 1, "modified": 3},
        {"name": "Z", "directory": true, "hidden": false},
        {"name": "a.jar", "directory": false, "hidden": false, "size": 2, "modified": 1},
        {"name": "c", "directory": true, "hidden": false},
    ]))
    .unwrap();
    let names = |sort| -> Vec<&str> {
        order(&entries, sort)
            .iter()
            .map(|&i| entries[i].name.as_str())
            .collect()
    };
    assert_eq!(names((NAME, false)), ["c", "Z", "a.jar", "b.jar"]);
    assert_eq!(names((NAME, true)), ["Z", "c", "b.jar", "a.jar"]);
    assert_eq!(names((SIZE, true)), ["Z", "c", "a.jar", "b.jar"]);
    assert_eq!(names((MODIFIED, false)), ["c", "Z", "a.jar", "b.jar"]);
}

#[test]
fn sorting_keeps_the_entry_selected() {
    let (mut browser, _) = opened(
        Browse::Save,
        "/data",
        listing("/data", &["a.txt", "b.txt", "c.txt"]),
    );
    browser.select(row(&browser, "a.txt"));
    browser.sort_by(leia_widgets::table::Sort::descending(NAME));
    assert_eq!(browser.selected, Some(2));
    assert_eq!(browser.selected_entry().unwrap().name, "a.txt");
}

#[test]
fn paths_are_joined_with_their_own_separator() {
    assert_eq!(join("/data", "x"), "/data/x");
    assert_eq!(join("/", "x"), "/x");
    assert_eq!(join("C:\\data", "x"), "C:\\data\\x");
    assert_eq!(join("C:\\", "x"), "C:\\x");
    assert_eq!(last_component("/data/b/"), Some("b"));
    assert_eq!(last_component("C:\\data"), Some("data"));
    assert_eq!(last_component("/"), None);
    assert_eq!(last_component("C:\\"), None);
    // A UNC share's root is a root; a folder in it is a name.
    assert_eq!(last_component("\\\\srv\\share\\"), None);
    assert_eq!(last_component("\\\\srv\\share"), None);
    assert_eq!(last_component("\\\\srv\\share\\idx"), Some("idx"));
    assert_eq!(join("\\\\srv\\share\\", "idx"), "\\\\srv\\share\\idx");
}

#[test]
fn leias_home_is_shown_as_a_tilde() {
    let home = Some("/home/ana");
    assert_eq!(tilde_at("/home/ana", home), "~");
    assert_eq!(tilde_at("/home/ana/x", home), "~/x");
    assert_eq!(tilde_at("/home/anabel", home), "/home/anabel");
    assert_eq!(tilde_at("/srv", None), "/srv");
}

#[test]
fn the_crumbs_lead_from_the_home_or_the_root() {
    let roots = ["/".to_owned()];
    assert_eq!(
        crumbs("/home/ana/indexes/demo", &roots, Some("/home/ana")),
        [
            ("~".into(), "/home/ana".into()),
            ("indexes".into(), "/home/ana/indexes".into()),
            ("demo".into(), "/home/ana/indexes/demo".into()),
        ]
    );
    assert_eq!(
        crumbs("/srv/data", &roots, Some("/home/ana")),
        [
            ("/".into(), "/".into()),
            ("srv".into(), "/srv".into()),
            ("data".into(), "/srv/data".into()),
        ]
    );
    // A UNC share is a root of its own, as leia lists it with the drives.
    let unc = ["C:\\".to_owned(), "\\\\srv\\share\\".to_owned()];
    assert_eq!(
        crumbs("\\\\srv\\share\\a\\b", &unc, None),
        [
            ("\\\\srv\\share\\".into(), "\\\\srv\\share\\".into()),
            ("a".into(), "\\\\srv\\share\\a".into()),
            ("b".into(), "\\\\srv\\share\\a\\b".into()),
        ]
    );
    let drives = ["C:\\".to_owned(), "D:\\".to_owned()];
    assert_eq!(
        crumbs("D:\\idx", &drives, None),
        [
            ("D:\\".into(), "D:\\".into()),
            ("idx".into(), "D:\\idx".into())
        ]
    );
}

#[test]
fn it_draws_each_state_without_a_fault() {
    use egui::{Pos2, RawInput, Rect};
    let ctx = egui::Context::default();
    theme::apply(&ctx, leia_widgets::theme::Theme::ZincDark, true);
    let calls = Recorder::default();
    let mut browser = Browser::new("drawn");
    let frame = |browser: &mut Browser| {
        let input = RawInput {
            screen_rect: Some(Rect::from_min_size(Pos2::ZERO, egui::vec2(1000.0, 800.0))),
            ..RawInput::default()
        };
        let mut output = ctx.run_ui(input, |ui| {
            assert!(browser.show(ui.ctx(), &calls, "Export to", None).is_none());
        });
        output.textures_delta.clear();
    };
    browser.open(&calls, Browse::Save, "");
    frame(&mut browser);
    calls.answer(
        0,
        listing("/home/ana", &["indexes/", ".cache/", "terms.txt"]),
    );
    frame(&mut browser);
    assert!(browser.listing.is_some());
    browser.new_folder = Some(String::new());
    browser.refused = Some(Refused::Failed(crate::rpc::RpcError {
        message: "no".into(),
        error: None,
        missing_method: None,
    }));
    frame(&mut browser);
    browser.list(&calls, "/locked");
    let last = calls.names().len() - 1;
    let mut locked = listing("/locked", &[]);
    locked["error"] = json!({"key": "client-verbatim", "args": [
        {"name": "text", "kind": "TEXT", "value": "denied"}], "fallback": "denied"});
    calls.answer(last, locked);
    frame(&mut browser);
    browser.list(&calls, "/gone");
    calls.fail(calls.names().len() - 1, "leia ended");
    frame(&mut browser);
    assert!(browser.is_open());
    // A folder to open: an index's, with its files faded and the note, then an empty one.
    browser.open(&calls, Browse::Folder { create: false }, "/idx");
    calls.answer(
        calls.names().len() - 1,
        listing("/idx", &["_0.cfs", "segments_1"]),
    );
    frame(&mut browser);
    assert!(browser.shows_index());
    browser.list(&calls, "/empty");
    calls.answer(calls.names().len() - 1, listing("/empty", &[]));
    frame(&mut browser);
    assert!(browser.is_open());
}
