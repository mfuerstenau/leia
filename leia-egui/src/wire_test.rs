//! The wire, against a real `leia --rpc`: each view of the two windows decodes into the generated
//! types, through a whole install. Ignored unless `LEIA` names leia's script:
//!
//! ```sh
//! LEIA=../leia/leia-app/build/leia/leia JAVA_HOME=… cargo test -- --ignored
//! ```
//!
//! The install goes into a new folder of its own (`-Dleia.runtimes`), from the local caches where
//! they have the jars, so it needs no network once Gradle has fetched Lucene.

use std::{
    path::PathBuf,
    time::{Duration, Instant},
};

use crate::{
    methods::{
        CheckRuntimesSection, CloseSession, GetRuntimesWindow, InstallRuntimes, OpenIndexPath,
        StartOpenWindow, StartRuntimesWindow, Version,
    },
    protocol::{
        OpenPathParams, OpenWindowState, RuntimesRowKind, RuntimesSectionParams,
        RuntimesWindowState, SessionParams, StartOpenWindowParams, StartRuntimesWindowParams,
        VersionParams,
    },
    rpc::Client,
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
