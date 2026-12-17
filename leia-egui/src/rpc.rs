//! The client of `leia --rpc` (leia's ADR 0138): newline-delimited JSON-RPC 2.0 on the child's
//! stdin and stdout. A call answers a [`Pending`] that the UI polls each frame; the reader thread
//! hands each answer to its call by `id`, and each notification to [`Client::notifications`], and
//! asks for a repaint on both.

use std::{
    collections::{HashMap, VecDeque},
    fmt,
    io::{BufRead, BufReader, Write},
    marker::PhantomData,
    path::Path,
    process::{Child, ChildStdin, Command, Stdio},
    sync::{
        Arc, Mutex,
        atomic::{AtomicI64, Ordering},
        mpsc::{self, Receiver, Sender, TryRecvError},
    },
    thread,
    time::{Duration, Instant},
};

use anyhow::Context;
use serde::{Serialize, de::DeserializeOwned};
use serde_json::{Value, json};

use crate::{
    protocol::{ErrorCode, SessionChanged, UpdateFound, UpdateInfo},
    remote::log::ConnectionLog,
};

/// A method of leia's, with its params and result records (generated into `methods.rs`).
pub trait Method {
    const NAME: &'static str;
    type Params: Serialize;
    type Result: DeserializeOwned;
}

/// What calls leia's methods: the [`Client`], or a fake in the tests.
pub trait Call {
    /// Calls a method; its answer comes through the [`Pending`].
    fn call<M: Method>(&self, params: M::Params) -> Pending<M::Result>;
}

/// A failed call: leia's error, with its `ErrorCode` where it is an expected failure, or the
/// transport's.
#[derive(Clone, Debug)]
pub struct RpcError {
    pub message: String,
    pub error: Option<ErrorCode>,
    /// The method leia doesn't know, as JSON-RPC's `-32601` names it: a leia older than leia-gui,
    /// such as one on a host that wasn't updated.
    pub missing_method: Option<String>,
}

/// JSON-RPC's code of a method that isn't there.
const METHOD_NOT_FOUND: i64 = -32601;

impl RpcError {
    fn transport(message: impl Into<String>) -> Self {
        Self {
            message: message.into(),
            error: None,
            missing_method: None,
        }
    }

    fn from_json(value: &Value) -> Self {
        let message = value["message"]
            .as_str()
            .unwrap_or("leia failed without a message")
            .to_owned();
        // leia names the method after the colon: "Method not found: listDirectory".
        let missing_method = (value["code"].as_i64() == Some(METHOD_NOT_FOUND)).then(|| {
            message
                .rsplit_once(": ")
                .map_or(message.as_str(), |(_, name)| name)
                .to_owned()
        });
        Self {
            message,
            error: serde_json::from_value(value["data"]["error"].clone()).ok(),
            missing_method,
        }
    }

    /// The failure as text: a method this leia lacks in words, else leia's message.
    pub fn text(&self, tr: &crate::i18n::Tr) -> String {
        match &self.missing_method {
            Some(method) => tr.t_args(
                "gui-leia-lacks-method",
                &[
                    crate::i18n::Arg::text("method", method),
                    crate::i18n::Arg::text("gui", env!("CARGO_PKG_VERSION")),
                ],
            ),
            None => self.to_string(),
        }
    }
}

impl fmt::Display for RpcError {
    fn fmt(&self, f: &mut fmt::Formatter<'_>) -> fmt::Result {
        match self.error {
            Some(code) => write!(f, "{} ({code:?})", self.message),
            None => f.write_str(&self.message),
        }
    }
}

pub type Answer = Result<Value, RpcError>;

/// A call in flight: [`Pending::poll`] answers its result once it is in, once.
pub struct Pending<R> {
    answer: Receiver<Answer>,
    result: PhantomData<fn() -> R>,
}

impl<R: DeserializeOwned> Pending<R> {
    fn failed(error: RpcError) -> Self {
        Self::ready(Err(error))
    }

    /// A call answered already, as a fake without leia answers it (the patterns' screen).
    pub fn ready(answer: Answer) -> Self {
        let (sender, answer_rx) = mpsc::channel();
        let _ = sender.send(answer);
        Self {
            answer: answer_rx,
            result: PhantomData,
        }
    }

    /// The result, once it is in; `None` while the call runs.
    pub fn poll(&self) -> Option<Result<R, RpcError>> {
        match self.answer.try_recv() {
            Ok(answer) => Some(decode(answer)),
            Err(TryRecvError::Empty) => None,
            Err(TryRecvError::Disconnected) => Some(Err(RpcError::transport("leia exited"))),
        }
    }

    /// A call answered by `work` on a thread of its own, without leia, such as a listing of the
    /// GUI's own machine; `done` follows the answer, to repaint.
    pub fn on_thread(
        work: impl FnOnce() -> Answer + Send + 'static,
        done: impl FnOnce() + Send + 'static,
    ) -> Self {
        let (sender, answer) = mpsc::channel();
        let spawned = thread::Builder::new()
            .name("leia-local".into())
            .spawn(move || {
                let _ = sender.send(work());
                done();
            });
        match spawned {
            Ok(_) => Self {
                answer,
                result: PhantomData,
            },
            Err(e) => Self::failed(RpcError::transport(format!("no thread: {e}"))),
        }
    }

    /// A call whose answer the test sends through the sender.
    #[cfg(test)]
    pub fn channel() -> (Sender<Answer>, Self) {
        let (sender, answer) = mpsc::channel();
        (
            sender,
            Self {
                answer,
                result: PhantomData,
            },
        )
    }

    /// Waits for the result, for the tests.
    #[cfg(test)]
    pub fn wait(self, timeout: Duration) -> Result<R, RpcError> {
        match self.answer.recv_timeout(timeout) {
            Ok(answer) => decode(answer),
            Err(_) => Err(RpcError::transport("leia didn't answer in time")),
        }
    }
}

fn decode<R: DeserializeOwned>(answer: Answer) -> Result<R, RpcError> {
    let value = answer?;
    serde_json::from_value(value)
        .map_err(|e| RpcError::transport(format!("an answer that doesn't read: {e}")))
}

type Waiting = Arc<Mutex<HashMap<i64, Sender<Answer>>>>;

/// A running `leia --rpc`. Dropping it closes leia's stdin, at which leia cancels its jobs and
/// exits.
pub struct Client {
    child: Mutex<Child>,
    stdin: Mutex<Option<ChildStdin>>,
    last_id: AtomicI64,
    waiting: Waiting,
    notifications: Receiver<SessionChanged>,
    /// The releases that `updateFound` brought (leia's ADR 0171).
    updates: Receiver<UpdateInfo>,
    /// The last lines leia wrote on stderr, such as the script's reason for not starting.
    stderr: Arc<Mutex<VecDeque<String>>>,
}

/// How many of leia's last stderr lines the client keeps.
const STDERR_LINES: usize = 40;

impl Client {
    /// Starts `leia --rpc` through leia's script, which finds the JVM (`JAVA_HOME`, else `java`),
    /// without the update check (leia's ADR 0171), whatever the developer chose.
    #[cfg(test)]
    pub fn spawn(leia: &Path, repaint: impl Fn() + Send + 'static) -> anyhow::Result<Self> {
        Self::spawn_with(leia, &[("LEIA_OPTS", "-Dleia.update.url=")], repaint)
    }

    /// Starts `leia --rpc` with variables of its own, such as `LEIA_OPTS`.
    #[cfg(test)]
    pub fn spawn_with(
        leia: &Path,
        env: &[(&str, &str)],
        repaint: impl Fn() + Send + 'static,
    ) -> anyhow::Result<Self> {
        let endpoint = crate::remote::endpoint::Endpoint::Local {
            script: leia.to_owned(),
        };
        let env: Vec<_> = env
            .iter()
            .map(|(k, v)| ((*k).to_owned(), std::ffi::OsString::from(v)))
            .collect();
        let command = endpoint.command(Path::new("ssh"), &env);
        Self::start(command, ConnectionLog::default(), repaint)
    }

    /// Starts `command`, which runs `leia --rpc` (`Endpoint::command`): every line of its stderr
    /// goes to `log`, and to the GUI's own stderr.
    pub fn start(
        mut command: Command,
        log: ConnectionLog,
        repaint: impl Fn() + Send + 'static,
    ) -> anyhow::Result<Self> {
        command
            .stdin(Stdio::piped())
            .stdout(Stdio::piped())
            .stderr(Stdio::piped());
        let program = command.get_program().to_owned();
        let mut child = command
            .spawn()
            .with_context(|| format!("can't start {}", Path::new(&program).display()))?;
        let stdout = child.stdout.take().context("leia's stdout")?;
        let stderr_pipe = child.stderr.take().context("leia's stderr")?;
        let stderr: Arc<Mutex<VecDeque<String>>> = Arc::default();
        let kept = Arc::clone(&stderr);
        // Kept for the window that says why leia ended, and passed on to our stderr.
        thread::Builder::new()
            .name("leia-rpc-err".into())
            .spawn(move || {
                for line in BufReader::new(stderr_pipe).lines().map_while(Result::ok) {
                    eprintln!("{line}");
                    log.stderr(&line);
                    let mut kept = kept.lock().unwrap();
                    if kept.len() == STDERR_LINES {
                        kept.pop_front();
                    }
                    kept.push_back(line);
                }
            })?;
        let waiting: Waiting = Arc::default();
        let (notify, notifications) = mpsc::channel();
        let (found, updates) = mpsc::channel();
        let reader_waiting = Arc::clone(&waiting);
        thread::Builder::new()
            .name("leia-rpc-in".into())
            .spawn(move || {
                read(
                    BufReader::new(stdout),
                    &reader_waiting,
                    &Notify {
                        changed: notify,
                        found,
                    },
                    &repaint,
                );
            })?;
        Ok(Self {
            stdin: Mutex::new(child.stdin.take()),
            child: Mutex::new(child),
            stderr,
            last_id: AtomicI64::new(0),
            waiting,
            notifications,
            updates,
        })
    }

    /// The `sessionChanged` notifications that came in since the last call.
    pub fn notifications(&self) -> Vec<SessionChanged> {
        self.notifications.try_iter().collect()
    }

    /// The releases that `updateFound` brought since the last call (leia's ADR 0171).
    pub fn updates_found(&self) -> Vec<UpdateInfo> {
        self.updates.try_iter().collect()
    }
}

/// Where the reader hands leia's notifications.
struct Notify {
    changed: Sender<SessionChanged>,
    found: Sender<UpdateInfo>,
}

impl Call for Client {
    /// Calls a method; its answer comes through the [`Pending`].
    fn call<M: Method>(&self, params: M::Params) -> Pending<M::Result> {
        let id = self.last_id.fetch_add(1, Ordering::Relaxed) + 1;
        let request = json!({ "jsonrpc": "2.0", "id": id, "method": M::NAME, "params": params });
        let (sender, answer) = mpsc::channel();
        self.waiting.lock().unwrap().insert(id, sender);
        let mut stdin = self.stdin.lock().unwrap();
        let written = match stdin.as_mut() {
            Some(stdin) => writeln!(stdin, "{request}").and_then(|()| stdin.flush()),
            None => Err(std::io::Error::other("closed")),
        };
        if let Err(e) = written {
            self.waiting.lock().unwrap().remove(&id);
            return Pending::failed(RpcError::transport(format!("can't write to leia: {e}")));
        }
        Pending {
            answer,
            result: PhantomData,
        }
    }
}

impl Client {
    /// Ends the child at once, such as ssh while it connects: Cancel.
    pub fn kill(&self) {
        self.stdin.lock().unwrap().take();
        let _ = self.child.lock().unwrap().kill();
    }

    /// How leia ended, if it did: its exit status and its last lines on stderr.
    pub fn ended(&self) -> Option<Ended> {
        let status = self.child.lock().unwrap().try_wait().ok().flatten()?;
        Some(Ended {
            status: status.to_string(),
            stderr: self.stderr.lock().unwrap().iter().cloned().collect(),
        })
    }
}

/// leia's end, for the window that says why the GUI can't go on.
#[derive(Clone, Debug)]
pub struct Ended {
    pub status: String,
    pub stderr: Vec<String>,
}

impl Drop for Client {
    fn drop(&mut self) {
        self.stdin.lock().unwrap().take();
        let child = self.child.get_mut().unwrap();
        let deadline = Instant::now() + Duration::from_secs(5);
        while Instant::now() < deadline {
            if let Ok(Some(_)) = child.try_wait() {
                return;
            }
            thread::sleep(Duration::from_millis(20));
        }
        let _ = child.kill();
    }
}

fn read(stdout: impl BufRead, waiting: &Waiting, notify: &Notify, repaint: &dyn Fn()) {
    for line in stdout.lines() {
        let Ok(line) = line else { break };
        let Ok(message) = serde_json::from_str::<Value>(&line) else {
            continue;
        };
        if let Some(id) = message["id"].as_i64() {
            if let Some(sender) = waiting.lock().unwrap().remove(&id) {
                let answer = match message.get("error") {
                    Some(error) => Err(RpcError::from_json(error)),
                    None => Ok(message["result"].clone()),
                };
                let _ = sender.send(answer);
            }
        } else if message["method"] == "sessionChanged"
            && let Ok(changed) = serde_json::from_value(message["params"].clone())
        {
            let _ = notify.changed.send(changed);
        } else if message["method"] == "updateFound"
            && let Ok(found) = serde_json::from_value::<UpdateFound>(message["params"].clone())
        {
            let _ = notify.found.send(found.update);
        }
        repaint();
    }
    // leia ended: the calls still waiting fail as their senders drop.
    waiting.lock().unwrap().clear();
    repaint();
}

/// What the screens' and widgets' tests call through: a [`Call`] that records each call, for the
/// test to answer or not.
#[cfg(test)]
pub mod testing {
    use std::{cell::RefCell, sync::mpsc::Sender};

    use serde_json::Value;

    use super::{Answer, Call, METHOD_NOT_FOUND, Method, Pending, RpcError};

    /// Records each call with its params; none is answered until the test answers it.
    #[derive(Default)]
    pub struct Recorder {
        calls: RefCell<Vec<(&'static str, Value, Sender<Answer>)>>,
    }

    impl Call for Recorder {
        fn call<M: Method>(&self, params: M::Params) -> Pending<M::Result> {
            let (sender, pending) = Pending::channel();
            let params = serde_json::to_value(params).expect("the params write");
            self.calls.borrow_mut().push((M::NAME, params, sender));
            pending
        }
    }

    impl Recorder {
        /// The methods called, in order.
        pub fn names(&self) -> Vec<&'static str> {
            self.calls.borrow().iter().map(|(name, ..)| *name).collect()
        }

        /// The params of the call at `i`.
        pub fn params(&self, i: usize) -> Value {
            self.calls.borrow()[i].1.clone()
        }

        /// Answers the call at `i` with `result`.
        pub fn answer(&self, i: usize, result: Value) {
            let _ = self.calls.borrow()[i].2.send(Ok(result));
        }

        /// Answers the call at `i` with a failure.
        pub fn fail(&self, i: usize, message: &str) {
            let _ = self.calls.borrow()[i].2.send(Err(RpcError {
                message: message.to_owned(),
                error: None,
                missing_method: None,
            }));
        }

        /// Answers the call at `i` as a leia that lacks `method` does: JSON-RPC's `-32601`.
        pub fn lack(&self, i: usize, method: &str) {
            let _ = self.calls.borrow()[i]
                .2
                .send(Err(RpcError::from_json(&serde_json::json!({
                    "code": METHOD_NOT_FOUND,
                    "message": format!("Method not found: {method}"),
                }))));
        }

        pub fn clear(&self) {
            self.calls.borrow_mut().clear();
        }
    }
}
