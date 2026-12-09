//! Remote mode (ADR 0157): leia-gui over `ssh <host> leia --rpc`. The GUI talks to one leia at a
//! time, the local one or one on a host; it connects to a host before it switches, and goes back to
//! a new local leia on leaving. What outlives each leia is here: the connection's log, the
//! connector with its form, and the remote leia the GUI talks to, while it does.
//!
//! Its texts are the transport's, English as leia.log's are; the words for people are the screens'
//! (`screens::remote`, `failure`).

pub mod askpass;
pub mod connector;
pub mod endpoint;
pub mod local_files;
pub mod log;

use std::{path::PathBuf, time::SystemTime};

use crate::protocol::VersionResult;

use self::{connector::Connector, endpoint::RemoteTarget, log::ConnectionLog};

/// Drops `value` on a thread of its own: a [`crate::rpc::Client`] waits for its leia to end.
pub fn drop_later<T: Send + 'static>(value: T) {
    let _ = std::thread::Builder::new()
        .name("leia-drop".into())
        .spawn(move || drop(value));
}

/// The remote leia the GUI talks to.
#[derive(Clone, Debug)]
pub struct Current {
    pub target: RemoteTarget,
    pub version: VersionResult,
    pub since: SystemTime,
}

/// What the UI asks of the app, which only it can do: it holds the leia.
#[derive(Clone, Debug, PartialEq, Eq)]
pub enum Ask {
    /// Back to a local leia.
    Leave,
    /// Connect again to the host the GUI talked to last.
    Reconnect,
    /// Forget the recent hosts, here and in the settings.
    ClearRecents,
    /// Forget the recent host of this destination, here and in the settings.
    ForgetRecent(String),
}

/// What outlives each leia.
pub struct Remote {
    pub log: ConnectionLog,
    pub connector: Connector,
    /// The remote leia the GUI talks to, while it does.
    pub current: Option<Current>,
    /// The host connected to last, for Reconnect once the connection ended.
    pub last: Option<RemoteTarget>,
    /// What the UI asked in this frame.
    pub asked: Option<Ask>,
    /// The failure window shows the form to connect.
    pub form_shown: bool,
}

impl Remote {
    pub fn new(log: ConnectionLog, ssh: PathBuf) -> Self {
        Self {
            connector: Connector::new(log.clone(), ssh),
            log,
            current: None,
            last: None,
            asked: None,
            form_shown: false,
        }
    }

    /// The host the GUI talks to, while it talks to one.
    pub fn host(&self) -> Option<&str> {
        self.current.as_ref().map(|c| c.target.destination.as_str())
    }

    /// Asks the app for what only it can do.
    pub fn ask(&mut self, ask: Ask) {
        self.asked = Some(ask);
    }

    /// Connects to `target`, waking the UI through `ctx`.
    pub fn connect(&mut self, ctx: &egui::Context, target: RemoteTarget) {
        let ctx = ctx.clone();
        self.connector
            .connect(target, move || ctx.request_repaint());
    }
}
