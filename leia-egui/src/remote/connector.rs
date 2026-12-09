//! A connection to a remote leia, made before the GUI switches to it (ADR 0157): ssh starts
//! beside the leia the GUI talks to, what ssh asks goes to the UI as questions, and once the
//! remote leia answers `version` the attempt is a [`Connection`], which the app switches to. A
//! failed or cancelled attempt leaves the GUI where it was.

use std::{
    ffi::OsString,
    path::PathBuf,
    sync::Arc,
    time::{Duration, Instant},
};

use super::{
    askpass::{self, Event, Prompt},
    endpoint::{Endpoint, Problem, RemoteTarget},
    log::ConnectionLog,
};
use crate::{
    methods::Version,
    protocol::{VersionParams, VersionResult},
    rpc::{Call, Client, Pending},
    widgets::path::PathField,
};

/// How long a failed attempt waits for ssh to end, for its status and last lines.
const ENDING: Duration = Duration::from_secs(2);
/// How many of ssh's last lines a failure shows.
const LINES: usize = 12;

/// What the form holds: the destination, the command on the host, the key file and `-v`, and why
/// the destination or the key can't be one, once Connect found it. The key is a path field whose
/// browser lists this machine.
pub struct Form {
    pub destination: String,
    pub command: String,
    pub key: PathField,
    pub verbose: bool,
    pub problem: Option<Problem>,
}

impl Default for Form {
    fn default() -> Self {
        Self {
            destination: String::new(),
            command: String::new(),
            key: key_field(""),
            verbose: false,
            problem: None,
        }
    }
}

/// The key's field, holding `key`.
pub fn key_field(key: &str) -> PathField {
    let mut field = PathField::new("remote-key");
    field.set(key);
    field
}

impl Form {
    pub fn target(&self) -> RemoteTarget {
        RemoteTarget::new(&self.destination, &self.command, self.verbose).with_key(&self.key.text)
    }
}

/// A remote leia that answered.
pub struct Connection {
    pub client: Client,
    pub target: RemoteTarget,
    pub version: VersionResult,
}

/// Why an attempt failed, as far as ssh's lines tell, for the hint that helps.
#[derive(Clone, Copy, Debug, PartialEq, Eq)]
pub enum Reason {
    /// ssh itself couldn't be started.
    NoSsh,
    /// The host's key differs from the one known: ssh refuses on its own.
    HostKeyChanged,
    /// The host's key wasn't trusted.
    HostKeyRefused,
    /// No key or password was accepted.
    Denied,
    /// The host's name isn't known.
    Unresolved,
    /// The host can't be reached, or refused.
    Unreachable,
    /// The command isn't on the host, or isn't leia.
    NoLeia,
    /// The user cancelled.
    Cancelled,
    /// Anything else: ssh's or leia's lines say.
    Other,
}

/// Sorts a failure by ssh's and the host's last lines and ssh's exit status.
pub fn reason(lines: &[String], status: Option<&str>) -> Reason {
    let has = |what: &str| lines.iter().any(|l| l.contains(what));
    if has("REMOTE HOST IDENTIFICATION HAS CHANGED") || has("Host key for") && has("has changed") {
        Reason::HostKeyChanged
    } else if has("Host key verification failed") {
        Reason::HostKeyRefused
    } else if has("Permission denied") || has("Too many authentication failures") {
        Reason::Denied
    } else if has("Could not resolve hostname") {
        Reason::Unresolved
    } else if has("Connection refused")
        || has("Connection timed out")
        || has("No route to host")
        || has("Network is unreachable")
        || has("Operation timed out")
    {
        Reason::Unreachable
    } else if has("command not found")
        || has("not found")
        || has("No such file or directory")
        || has("is not recognized as")
        || status.is_some_and(|s| s.contains("127"))
    {
        Reason::NoLeia
    } else {
        Reason::Other
    }
}

/// A failed attempt: to what, why, and ssh's last lines with its status.
#[derive(Clone, Debug, PartialEq, Eq)]
pub struct Failed {
    pub target: RemoteTarget,
    pub reason: Reason,
    pub lines: Vec<String>,
    pub status: Option<String>,
}

struct Attempt {
    target: RemoteTarget,
    client: Client,
    /// Dropped with the attempt, which stops the questions.
    askpass: askpass::Server,
    probe: Pending<VersionResult>,
    started: Instant,
    /// When the probe failed, and how: the attempt waits for ssh to end.
    failed: Option<(Instant, String)>,
}

/// The connection being made, the form it is made from and how the last attempt failed.
pub struct Connector {
    pub form: Form,
    attempt: Option<Attempt>,
    pub failed: Option<Failed>,
    /// ssh's questions still to answer, oldest first.
    pub prompts: Vec<Prompt>,
    log: ConnectionLog,
    ssh: PathBuf,
    /// What ssh runs to ask: leia-gui itself.
    pub askpass: OsString,
}

impl Connector {
    pub fn new(log: ConnectionLog, ssh: PathBuf) -> Self {
        Self {
            form: Form::default(),
            attempt: None,
            failed: None,
            prompts: Vec::new(),
            log,
            ssh,
            askpass: std::env::current_exe()
                .map(OsString::from)
                .unwrap_or_else(|_| "leia-gui".into()),
        }
    }

    /// The target of the attempt that runs, if one does.
    pub fn connecting(&self) -> Option<&RemoteTarget> {
        self.attempt.as_ref().map(|a| &a.target)
    }

    /// How long the attempt that runs has run.
    pub fn elapsed(&self) -> Option<Duration> {
        self.attempt.as_ref().map(|a| a.started.elapsed())
    }

    /// Starts an attempt at `target`, unless one runs; `repaint` wakes the UI.
    pub fn connect(
        &mut self,
        target: RemoteTarget,
        repaint: impl Fn() + Clone + Send + Sync + 'static,
    ) {
        if self.attempt.is_some() {
            return;
        }
        self.failed = None;
        self.prompts.clear();
        let fail = |this: &mut Self, why: String| {
            this.log
                .severe(format!("can't connect to {}: {why}", target.destination));
            this.failed = Some(Failed {
                target: target.clone(),
                reason: Reason::NoSsh,
                lines: vec![why],
                status: None,
            });
        };
        let askpass = match askpass::Server::start(self.log.clone(), Arc::new(repaint.clone())) {
            Ok(server) => server,
            Err(e) => return fail(self, format!("askpass can't listen: {e}")),
        };
        let endpoint = Endpoint::Remote(target.clone());
        let command = endpoint.command(&self.ssh, &askpass.env(self.askpass.clone()));
        self.log.info(format!(
            "connecting: {}",
            endpoint
                .to_string()
                .replacen("ssh", &self.ssh.display().to_string(), 1)
        ));
        let client = match Client::start(command, self.log.clone(), repaint) {
            Ok(client) => client,
            Err(e) => return fail(self, format!("{e:#}")),
        };
        let probe = client.call::<Version>(VersionParams {});
        self.attempt = Some(Attempt {
            target,
            client,
            askpass,
            probe,
            started: Instant::now(),
            failed: None,
        });
    }

    /// Cancels the attempt that runs: ssh ends, and the GUI stays where it was.
    pub fn cancel(&mut self) {
        let Some(attempt) = self.attempt.take() else {
            return;
        };
        attempt.client.kill();
        self.log.info(format!(
            "cancelled the connection to {}",
            attempt.target.destination
        ));
        self.failed = Some(Failed {
            target: attempt.target.clone(),
            reason: Reason::Cancelled,
            lines: Vec::new(),
            status: None,
        });
        self.prompts.clear();
        super::drop_later(attempt);
    }

    /// Answers ssh's question `id`: a text, or none for Cancel. The connection's log says what was
    /// asked and whether it was answered, never the answer.
    pub fn answer(&mut self, id: u64, answer: Option<&str>) {
        let Some(at) = self.prompts.iter().position(|p| p.id == id) else {
            return;
        };
        let prompt = self.prompts.remove(at);
        if let Some(attempt) = &self.attempt {
            attempt.askpass.answer(id, answer);
        }
        let what = match prompt.kind {
            askpass::Kind::HostKey => "to trust the host's key",
            askpass::Kind::Secret => "for a password or passphrase",
            askpass::Kind::Confirm => "to confirm",
            askpass::Kind::Notice => "to act",
            askpass::Kind::Other => "a question",
        };
        let how = match (prompt.kind, answer) {
            (askpass::Kind::HostKey, Some(askpass::YES)) => "trusted",
            (askpass::Kind::HostKey, _) => "not trusted",
            (_, Some(_)) => "answered",
            (_, None) => "cancelled",
        };
        self.log.info(format!("ssh asked {what}: {how}"));
    }

    /// Whether an attempt runs, or questions wait: the UI keeps polling.
    pub fn busy(&self) -> bool {
        self.attempt.is_some()
    }

    /// Takes ssh's questions and the probe's answer: the connection once the remote leia answered.
    pub fn poll(&mut self) -> Option<Connection> {
        let attempt = self.attempt.as_mut()?;
        for event in attempt.askpass.events() {
            match event {
                Event::Asked(prompt) => {
                    let what = match prompt.kind {
                        askpass::Kind::HostKey => "ssh asks to trust the host's key",
                        askpass::Kind::Secret => "ssh asks for a password or passphrase",
                        askpass::Kind::Confirm => "ssh asks to confirm",
                        askpass::Kind::Notice => "ssh asks to act",
                        askpass::Kind::Other => "ssh asks a question",
                    };
                    self.log.info(what);
                    self.prompts.push(prompt);
                }
                Event::Gone(id) => self.prompts.retain(|p| p.id != id),
            }
        }
        if attempt.failed.is_none()
            && let Some(answer) = attempt.probe.poll()
        {
            match answer {
                Ok(version) => {
                    let attempt = self.attempt.take()?;
                    self.prompts.clear();
                    self.log.info(format!(
                        "connected to {}: {} {} on Java {}",
                        attempt.target.destination,
                        version.name,
                        version.version,
                        version.java.version
                    ));
                    if let Some(warning) = version_warning(&version.version) {
                        self.log.warning(warning);
                    }
                    let Attempt {
                        client,
                        target,
                        askpass,
                        ..
                    } = attempt;
                    drop(askpass);
                    return Some(Connection {
                        client,
                        target,
                        version,
                    });
                }
                Err(e) => attempt.failed = Some((Instant::now(), e.message)),
            }
        }
        let (since, _) = attempt.failed.as_ref()?;
        let ended = attempt.client.ended();
        if ended.is_none() && since.elapsed() < ENDING {
            return None;
        }
        let attempt = self.attempt.take()?;
        self.prompts.clear();
        let (lines, status) = match ended {
            Some(ended) => (ended.stderr, Some(ended.status)),
            None => (Vec::new(), None),
        };
        let mut lines: Vec<String> = lines
            .into_iter()
            .filter(|l| !super::log::is_debug(l))
            .collect();
        if lines.is_empty()
            && let Some((_, message)) = &attempt.failed
        {
            lines.push(message.clone());
        }
        let skip = lines.len().saturating_sub(LINES);
        let lines = lines.split_off(skip);
        let reason = reason(&lines, status.as_deref());
        self.log.severe(format!(
            "the connection to {} failed{}",
            attempt.target.destination,
            status
                .as_deref()
                .map(|s| format!(": ssh {s}"))
                .unwrap_or_default()
        ));
        self.failed = Some(Failed {
            target: attempt.target.clone(),
            reason,
            lines,
            status,
        });
        super::drop_later(attempt);
        None
    }
}

/// The warning for a remote leia whose version isn't leia-gui's: the protocol may differ.
pub fn version_warning(version: &str) -> Option<String> {
    let own = env!("CARGO_PKG_VERSION");
    (version != own).then(|| format!("the remote leia is {version}, leia-gui {own}"))
}

#[cfg(test)]
mod tests {
    use super::*;

    fn lines(text: &[&str]) -> Vec<String> {
        text.iter().map(|&l| l.to_owned()).collect()
    }

    #[test]
    fn a_failure_is_sorted_by_ssh_s_lines() {
        let changed = lines(&[
            "@@@@@@@@@@@@@@@@@@@@@@@@@@@@@@@@@@@@@@@@@@@@@@@@@@@@@@@@@@@",
            "@    WARNING: REMOTE HOST IDENTIFICATION HAS CHANGED!     @",
            "Host key verification failed.",
        ]);
        assert_eq!(
            reason(&changed, Some("exit status: 255")),
            Reason::HostKeyChanged
        );
        assert_eq!(
            reason(&lines(&["Host key verification failed."]), None),
            Reason::HostKeyRefused
        );
        assert_eq!(
            reason(
                &lines(&["ana@h: Permission denied (publickey,password)."]),
                None
            ),
            Reason::Denied
        );
        assert_eq!(
            reason(
                &lines(&["ssh: Could not resolve hostname nohost: Name or service not known"]),
                None
            ),
            Reason::Unresolved
        );
        assert_eq!(
            reason(
                &lines(&["ssh: connect to host h port 22: Connection refused"]),
                None
            ),
            Reason::Unreachable
        );
        assert_eq!(
            reason(
                &lines(&["bash: line 1: leia: command not found"]),
                Some("exit status: 127")
            ),
            Reason::NoLeia
        );
        assert_eq!(
            reason(&lines(&["leia needs Java 25"]), Some("exit status: 1")),
            Reason::Other
        );
    }

    #[test]
    fn a_version_other_than_the_gui_s_is_warned_about() {
        assert_eq!(version_warning(env!("CARGO_PKG_VERSION")), None);
        assert!(version_warning("0.9.0").unwrap().contains("0.9.0"));
    }
}
