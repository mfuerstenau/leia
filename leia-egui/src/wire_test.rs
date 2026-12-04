//! The wire, against a real `leia --rpc`: each view of the two windows decodes into the generated
//! types, through a whole install, and the index screens' sessions end with their index and start
//! again. Ignored unless `LEIA` names leia's script:
//!
//! ```sh
//! LEIA=../leia/leia-app/build/leia/leia JAVA_HOME=… cargo test -- --ignored
//! ```
//!
//! The install goes into a new folder of its own (`-Dleia.runtimes`), from the local caches where
//! they have the jars, so it needs no network once Gradle has fetched Lucene. The sessions open
//! the Lucene 9 test index that `./gradlew build` writes, or the index `LEIA_INDEX` names.

use std::{
    path::PathBuf,
    time::{Duration, Instant},
};

use crate::{
    methods::{
        CheckRuntimesSection, CloseSession, GetRuntimesWindow, InstallRuntimes, OpenIndexPath,
        ScanOverviewFields, ScanOverviewStoredFields, SelectOverviewField, SortOverview,
        StartCommitsScreen, StartOpenWindow, StartOverview, StartRuntimesWindow, Version,
    },
    protocol::{
        CommitsView, ErrorCode, OpenMode, OpenPathParams, OpenView, OpenWindowState,
        OverviewRowParams, OverviewScanParams, OverviewSort, OverviewSortParams, OverviewView,
        RuntimesRowKind, RuntimesSectionParams, RuntimesWindowState, SessionParams,
        StartCommitsParams, StartOpenWindowParams, StartOverviewParams, StartRuntimesWindowParams,
        StoredFieldsScanState, VersionParams,
    },
    rpc::{Call, Client},
    session::Session,
};

const WAIT: Duration = Duration::from_secs(60);

fn leia() -> PathBuf {
    PathBuf::from(std::env::var("LEIA").expect("LEIA names leia's script"))
}

#[test]
#[ignore = "needs LEIA, a built leia"]
fn the_open_window_answers_views_that_decode() {
    let client = Client::spawn(&leia(), || {}).unwrap();
    let version = client.call::<Version>(VersionParams {}).wait(WAIT).unwrap();
    assert!(!version.version.is_empty());

    let view = client
        .call::<StartOpenWindow>(StartOpenWindowParams {
            mode: None,
            path: None,
        })
        .wait(WAIT)
        .unwrap();
    assert_eq!(view.state, OpenWindowState::Form);
    let view = client
        .call::<OpenIndexPath>(OpenPathParams {
            session: view.session,
            path: "/nonexistent-leia-egui".into(),
        })
        .wait(WAIT)
        .unwrap();
    let view = until(&client, view.session, view, |v| {
        v.state != OpenWindowState::Opening
    });
    assert!(
        view.error.is_some(),
        "a path without an index fails in the view"
    );
    client
        .call::<CloseSession>(SessionParams {
            session: view.session,
        })
        .wait(WAIT)
        .unwrap();
}

#[test]
#[ignore = "needs LEIA, a built leia, and Lucene's jars in a local cache or the network"]
fn an_install_goes_through_every_state_of_the_runtimes_window() {
    let folder = std::env::temp_dir().join(format!("leia-egui-runtimes-{}", std::process::id()));
    std::fs::create_dir_all(&folder).unwrap();
    let options = format!("-Dleia.runtimes={}", folder.display());
    let client = Client::spawn_with(&leia(), &[("LEIA_OPTS", &options)], || {}).unwrap();

    let view = client
        .call::<StartRuntimesWindow>(StartRuntimesWindowParams {})
        .wait(WAIT)
        .unwrap();
    let session = view.session;
    let view = poll_runtimes(&client, session, |v| {
        v.state != RuntimesWindowState::Planning
    });
    assert_eq!(
        view.state,
        RuntimesWindowState::Choose,
        "{:?}",
        view.plan_error
    );
    let lucene3 = view
        .rows
        .iter()
        .position(|r| r.kind == RuntimesRowKind::Offered && r.folder == "lucene3")
        .unwrap();
    // Check the section, then leave only lucene3, the smallest, checked.
    client
        .call::<CheckRuntimesSection>(RuntimesSectionParams {
            session,
            row: lucene3 as i32,
            checked: false,
        })
        .wait(WAIT)
        .unwrap();
    let view = client
        .call::<crate::methods::ToggleRuntimesRow>(crate::protocol::RuntimesRowParams {
            session,
            row: lucene3 as i32,
        })
        .wait(WAIT)
        .unwrap();
    assert_eq!(view.checked.runtimes, 1);

    client
        .call::<InstallRuntimes>(SessionParams { session })
        .wait(WAIT)
        .unwrap();
    let view = poll_runtimes(&client, session, |v| v.state == RuntimesWindowState::Done);
    let outcome = view.outcome.expect("an outcome");
    assert!(outcome.runtimes.iter().all(|r| r.folder == "lucene3"));
    assert!(folder.join("lucene3").is_dir());
    drop(client);
    let _ = std::fs::remove_dir_all(&folder);
}

/// The index the sessions open: `LEIA_INDEX`, else the Lucene 9 test index of this repository.
fn index() -> String {
    let path = std::env::var_os("LEIA_INDEX").map_or_else(
        || {
            PathBuf::from(concat!(
                env!("CARGO_MANIFEST_DIR"),
                "/../leia-core/build/test-indexes/lucene9"
            ))
        },
        PathBuf::from,
    );
    let path = path
        .canonicalize()
        .unwrap_or_else(|e| panic!("{}: {e}; ./gradlew build writes it", path.display()));
    path.to_string_lossy().into_owned()
}

#[test]
#[ignore = "needs LEIA, a built leia with its runtimes, and a Lucene 9 index"]
fn index_sessions_close_with_their_index_and_start_again() {
    let client = Client::spawn(&leia(), || {}).unwrap();
    let mut s = Screens::new(index());

    s.open_index(&client, OpenMode::Reader);
    s.start_screens(&client);
    s.settle(&client, |s| {
        s.overview.id().is_some() && s.commits.id().is_some()
    });
    let first = (s.overview.id().unwrap(), s.commits.id().unwrap());

    // Another open ends every index screen's session, with a last `closed`.
    s.open_index(&client, OpenMode::Reader);
    s.settle(&client, |s| s.overview.closed() && s.commits.closed());
    s.start_screens(&client);
    s.settle(&client, |s| {
        s.overview.id().is_some() && s.commits.id().is_some()
    });
    let again = (s.overview.id().unwrap(), s.commits.id().unwrap());
    assert!(
        again.0 > first.0 && again.1 > first.1,
        "{first:?} {again:?}"
    );

    // Without a reader, the overview can't start, and the commits can.
    s.open_index(&client, OpenMode::DirectoryOnly);
    s.settle(&client, |s| s.overview.closed() && s.commits.closed());
    s.start_screens(&client);
    s.settle(&client, |s| !s.overview.busy() && !s.commits.busy());
    assert_eq!(
        s.overview.error.as_ref().and_then(|e| e.error),
        Some(ErrorCode::NoReader)
    );
    assert!(s.commits.id().is_some_and(|id| id > again.1));
    s.commits.close(&client);
}

#[test]
#[ignore = "needs LEIA, a built leia with its runtimes, and a Lucene 9 index"]
fn the_overview_counts_a_field_sorts_and_scans_the_stored_fields() {
    let client = Client::spawn(&leia(), || {}).unwrap();
    let mut s = Screens::new(index());
    s.open_index(&client, OpenMode::Reader);
    s.start_screens(&client);
    s.settle(&client, |s| s.overview.id().is_some());
    let view = s.overview.view().unwrap().clone();
    let session = view.session;
    let (row, name) = view
        .rows
        .iter()
        .enumerate()
        .find_map(|(i, r)| {
            let field = &view.stats.fields[r.field as usize];
            crate::format::has_postings(field).then(|| (i, field.name.clone()))
        })
        .expect("a field with postings");

    // Select it and count its terms: the top terms come once its scan is done.
    s.overview
        .push(client.call::<SelectOverviewField>(OverviewRowParams {
            session,
            row: row as i32,
        }));
    s.overview
        .push(client.call::<ScanOverviewFields>(OverviewScanParams {
            session,
            fields: vec![name.clone()],
        }));
    s.settle(&client, |s| {
        s.overview
            .view()
            .is_some_and(|v| v.top_terms.is_some() && !v.busy)
    });
    let view = s.overview.view().unwrap();
    let top = view.top_terms.as_ref().unwrap();
    assert_eq!(view.stats.fields[top.field as usize].name, name);
    assert!(!top.terms.is_empty() && top.unique_terms > 0);

    // Terms start descending; the same header again turns them around.
    s.overview
        .push(client.call::<SortOverview>(OverviewSortParams {
            session,
            sort: OverviewSort::Terms,
            descending: None,
        }));
    s.settle(&client, |s| {
        s.overview
            .view()
            .is_some_and(|v| v.sort == OverviewSort::Terms && !s.overview.busy())
    });
    assert!(s.overview.view().unwrap().descending);

    s.overview
        .push(client.call::<ScanOverviewStoredFields>(SessionParams { session }));
    s.settle(&client, |s| {
        s.overview.view().is_some_and(|v| {
            v.stored_fields
                .as_ref()
                .is_some_and(|f| f.state == StoredFieldsScanState::Done)
        })
    });
    let view = s.overview.view().unwrap();
    assert!(view.rows.iter().any(|r| r.stored_docs.is_some()));
    s.overview.close(&client);
}

/// The sessions of the test, which take every frame's notifications together, as the app's do.
struct Screens {
    path: String,
    open: Session<OpenView>,
    overview: Session<OverviewView>,
    commits: Session<CommitsView>,
}

impl Screens {
    fn new(path: String) -> Self {
        Self {
            path,
            open: Session::default(),
            overview: Session::default(),
            commits: Session::default(),
        }
    }

    /// Takes the answers and notifications, a frame at a time, until `done` holds.
    fn settle(&mut self, client: &Client, done: impl Fn(&Self) -> bool) {
        let deadline = Instant::now() + WAIT;
        loop {
            let changes = client.notifications();
            self.open.update(client, &changes);
            self.overview.update(client, &changes);
            self.commits.update(client, &changes);
            if let Some(error) = &self.open.error {
                panic!("{error}");
            }
            if done(self) {
                return;
            }
            assert!(
                Instant::now() < deadline,
                "the sessions didn't settle: open {:?}, overview {:?} closed {}, commits {:?} \
                 closed {}",
                self.open.view().map(|v| v.state),
                self.overview.id(),
                self.overview.closed(),
                self.commits.id(),
                self.commits.closed()
            );
            std::thread::sleep(Duration::from_millis(20));
        }
    }

    /// Opens the index through a new open window, as the GUI does.
    fn open_index(&mut self, client: &Client, mode: OpenMode) {
        let start = client.call::<StartOpenWindow>(StartOpenWindowParams {
            mode: Some(mode),
            path: Some(self.path.clone()),
        });
        self.open.start(client, start);
        self.settle(client, |s| s.open.id().is_some());
        let session = self.open.id().unwrap();
        self.open.push(client.call::<OpenIndexPath>(OpenPathParams {
            session,
            path: self.path.clone(),
        }));
        // The open's answer says Opening; the view of its end comes through `sessionChanged`.
        self.settle(client, |s| {
            s.open.view().is_some_and(|v| {
                !matches!(v.state, OpenWindowState::Opening | OpenWindowState::Form)
            })
        });
        let view = self.open.view().unwrap();
        assert_eq!(view.state, OpenWindowState::Opened, "{:?}", view.error);
    }

    fn start_screens(&mut self, client: &Client) {
        self.overview.ensure_started(client, |c| {
            c.call::<StartOverview>(StartOverviewParams { top_n: None })
        });
        self.commits.ensure_started(client, |c| {
            c.call::<StartCommitsScreen>(StartCommitsParams {})
        });
    }
}

fn until(
    client: &Client,
    session: i64,
    mut view: crate::protocol::OpenView,
    done: impl Fn(&crate::protocol::OpenView) -> bool,
) -> crate::protocol::OpenView {
    let deadline = Instant::now() + WAIT;
    while !done(&view) {
        assert!(Instant::now() < deadline, "the open window didn't settle");
        std::thread::sleep(Duration::from_millis(50));
        view = client
            .call::<crate::methods::GetOpenWindow>(SessionParams { session })
            .wait(WAIT)
            .unwrap();
    }
    view
}

fn poll_runtimes(
    client: &Client,
    session: i64,
    done: impl Fn(&crate::protocol::RuntimesView) -> bool,
) -> crate::protocol::RuntimesView {
    let deadline = Instant::now() + Duration::from_secs(300);
    loop {
        let view = client
            .call::<GetRuntimesWindow>(SessionParams { session })
            .wait(WAIT)
            .unwrap();
        if done(&view) {
            return view;
        }
        assert!(
            Instant::now() < deadline,
            "the runtimes window stayed {:?}",
            view.state
        );
        std::thread::sleep(Duration::from_millis(100));
    }
}
