//! What ssh asks, as the GUI's dialogs (ADR 0157): the host's key to trust, a password or a key's
//! passphrase, a confirmation. ssh runs with `SSH_ASKPASS` naming leia-gui itself and
//! `SSH_ASKPASS_REQUIRE=force`, so that it asks through it whether or not there is a terminal; each
//! question starts leia-gui as ssh's helper (`helper`), which hands the question to the GUI that
//! started ssh over a loopback connection, with a token that only that ssh's environment carries,
//! and prints the answer for ssh.
//!
//! The GUI's side is the [`Server`], one per connection attempt: it listens on `127.0.0.1`, checks
//! the token, hands each question to the UI as a [`Prompt`] and keeps the helper waiting until the
//! UI answers. A question ssh withdraws, such as "touch your security key" once it was touched, is
//! [`Event::Gone`]. No answer is ever logged or kept.

use std::{
    collections::HashMap,
    ffi::OsString,
    io::{self, BufRead, BufReader, Read, Write},
    net::{Ipv4Addr, Shutdown, TcpListener, TcpStream},
    sync::{
        Arc, Mutex,
        atomic::{AtomicBool, AtomicU64, Ordering},
        mpsc::{self, Receiver, Sender},
    },
    thread,
    time::Duration,
};

use serde::{Deserialize, Serialize};

use super::log::ConnectionLog;

/// The variable that makes leia-gui ssh's helper: `<port>:<token>` of the GUI's [`Server`].
pub const ENV: &str = "LEIA_GUI_ASKPASS";

/// What ssh takes for yes and no: the host's key trusted, a confirmation given.
pub const YES: &str = "yes";
pub const NO: &str = "no";

/// What ssh asks.
#[derive(Clone, Copy, Debug, PartialEq, Eq)]
pub enum Kind {
    /// Whether to trust a host whose key isn't known: yes or no.
    HostKey,
    /// A password, a key's passphrase or a security key's PIN.
    Secret,
    /// A yes or no that ssh asks through `SSH_ASKPASS_PROMPT=confirm`, such as the agent's.
    Confirm,
    /// Something to do that ssh needs no answer to, `SSH_ASKPASS_PROMPT=none`, such as touching a
    /// security key; ssh withdraws it when done.
    Notice,
    /// Any other question, such as a server's one-time code.
    Other,
}

/// Sorts a question of ssh's by its text and `SSH_ASKPASS_PROMPT`.
pub fn classify(text: &str, hint: Option<&str>) -> Kind {
    match hint {
        Some("confirm") => return Kind::Confirm,
        Some("none") => return Kind::Notice,
        _ => {}
    }
    let text = text.to_lowercase();
    if text.contains("authenticity of host")
        || text.contains("(yes/no")
        || text.contains("continue connecting")
    {
        Kind::HostKey
    } else if text.contains("password") || text.contains("passphrase") || text.contains("enter pin")
    {
        Kind::Secret
    } else {
        Kind::Other
    }
}

/// What a [`Kind::Secret`] question asks for, which its dialog's title names.
#[derive(Clone, Copy, Debug, PartialEq, Eq)]
pub enum Secret {
    Password,
    /// A key's passphrase.
    Passphrase,
    /// A security key's PIN.
    Pin,
}

/// Tells what a secret question of ssh's asks for, by its text: a password unless it says otherwise.
pub fn secret(text: &str) -> Secret {
    let text = text.to_lowercase();
    if text.contains("passphrase") {
        Secret::Passphrase
    } else if text.contains("enter pin") {
        Secret::Pin
    } else {
        Secret::Password
    }
}

/// A question, as the UI shows it: ssh's own text, English as ssh's messages are.
#[derive(Clone, Debug, PartialEq, Eq)]
pub struct Prompt {
    pub id: u64,
    pub kind: Kind,
    pub text: String,
}

/// What the server tells the UI.
#[derive(Clone, Debug, PartialEq, Eq)]
pub enum Event {
    Asked(Prompt),
    /// ssh no longer waits for the question's answer: it ended the helper.
    Gone(u64),
}

/// The helper's question, a line of JSON.
#[derive(Serialize, Deserialize)]
struct Request {
    token: String,
    prompt: String,
    hint: Option<String>,
}

/// The answer, a line of JSON: none for Cancel, which the helper exits 1 for.
#[derive(Serialize, Deserialize)]
struct Reply {
    answer: Option<String>,
}

type Open = Arc<Mutex<HashMap<u64, TcpStream>>>;

/// The GUI's side of the questions of one connection attempt. Dropping it stops listening and
/// cancels the questions still open.
pub struct Server {
    port: u16,
    token: String,
    events: Receiver<Event>,
    open: Open,
    stop: Arc<AtomicBool>,
}

impl Server {
    /// Listens on a free port of `127.0.0.1`, with a new token.
    pub fn start(log: ConnectionLog, repaint: Arc<dyn Fn() + Send + Sync>) -> io::Result<Self> {
        let listener = TcpListener::bind((Ipv4Addr::LOCALHOST, 0))?;
        let port = listener.local_addr()?.port();
        let token = token()?;
        let (sender, events) = mpsc::channel();
        let open: Open = Arc::default();
        let stop = Arc::new(AtomicBool::new(false));
        let accept = Accept {
            token: token.clone(),
            sender,
            open: Arc::clone(&open),
            stop: Arc::clone(&stop),
            log,
            repaint,
            next: Arc::new(AtomicU64::new(1)),
        };
        thread::Builder::new()
            .name("leia-askpass".into())
            .spawn(move || accept.run(&listener))?;
        Ok(Self {
            port,
            token,
            events,
            open,
            stop,
        })
    }

    /// The variables that make ssh ask through leia-gui: `program` is leia-gui itself.
    pub fn env(&self, program: OsString) -> Vec<(String, OsString)> {
        vec![
            ("SSH_ASKPASS".into(), program),
            ("SSH_ASKPASS_REQUIRE".into(), "force".into()),
            (ENV.into(), format!("{}:{}", self.port, self.token).into()),
        ]
    }

    /// The questions asked and withdrawn since the last call.
    pub fn events(&self) -> Vec<Event> {
        self.events.try_iter().collect()
    }

    /// Answers a question: a text, or none for Cancel. A question already withdrawn is ignored.
    pub fn answer(&self, id: u64, answer: Option<&str>) {
        let Some(mut stream) = self.open.lock().unwrap().remove(&id) else {
            return;
        };
        let reply = Reply {
            answer: answer.map(str::to_owned),
        };
        let line = serde_json::to_string(&reply).unwrap_or_default();
        let _ = writeln!(stream, "{line}").and_then(|()| stream.flush());
        let _ = stream.shutdown(Shutdown::Both);
    }
}

impl Drop for Server {
    fn drop(&mut self) {
        self.stop.store(true, Ordering::Release);
        // Wakes the accept, which sees the stop.
        let _ = TcpStream::connect((Ipv4Addr::LOCALHOST, self.port));
        for (_, stream) in self.open.lock().unwrap().drain() {
            let _ = stream.shutdown(Shutdown::Both);
        }
    }
}

/// The accept loop's share of the server.
struct Accept {
    token: String,
    sender: Sender<Event>,
    open: Open,
    stop: Arc<AtomicBool>,
    log: ConnectionLog,
    repaint: Arc<dyn Fn() + Send + Sync>,
    next: Arc<AtomicU64>,
}

impl Accept {
    fn run(self, listener: &TcpListener) {
        let this = Arc::new(self);
        for stream in listener.incoming() {
            if this.stop.load(Ordering::Acquire) {
                break;
            }
            let Ok(stream) = stream else { continue };
            let this = Arc::clone(&this);
            let _ = thread::Builder::new()
                .name("leia-askpass-ask".into())
                .spawn(move || this.serve(stream));
        }
    }

    /// One question: read, checked, handed to the UI, and watched until the helper goes.
    fn serve(&self, stream: TcpStream) {
        let Ok(reader) = stream.try_clone() else {
            return;
        };
        let _ = reader.set_read_timeout(Some(Duration::from_secs(10)));
        let mut reader = BufReader::new(reader);
        let mut line = String::new();
        if reader.read_line(&mut line).is_err() {
            return;
        }
        let request = match serde_json::from_str::<Request>(&line) {
            Ok(request) if request.token == self.token => request,
            _ => {
                self.log
                    .warning("askpass: refused a question without the attempt's token");
                return;
            }
        };
        let id = self.next.fetch_add(1, Ordering::Relaxed);
        let kind = classify(&request.prompt, request.hint.as_deref());
        self.open.lock().unwrap().insert(id, stream);
        let prompt = Prompt {
            id,
            kind,
            text: request.prompt.trim_end().to_owned(),
        };
        let _ = self.sender.send(Event::Asked(prompt));
        (self.repaint)();
        // Until the helper goes: answered, or ended by ssh.
        let _ = reader.get_mut().set_read_timeout(None);
        let _ = reader.read_to_end(&mut Vec::new());
        if self.open.lock().unwrap().remove(&id).is_some() {
            let _ = self.sender.send(Event::Gone(id));
            (self.repaint)();
        }
    }
}

/// 32 random bytes, as hex.
fn token() -> io::Result<String> {
    let mut bytes = [0u8; 32];
    getrandom::fill(&mut bytes).map_err(|e| io::Error::other(e.to_string()))?;
    Ok(bytes.iter().map(|b| format!("{b:02x}")).collect())
}

/// leia-gui as ssh's helper, if [`ENV`] says it is: asks the GUI and answers its exit code.
pub fn helper_from_env() -> Option<i32> {
    let value = std::env::var(ENV).ok()?;
    let prompt = std::env::args().nth(1).unwrap_or_default();
    let hint = std::env::var("SSH_ASKPASS_PROMPT").ok();
    let mut out = io::stdout().lock();
    Some(helper(&value, &prompt, hint.as_deref(), &mut out))
}

/// Hands `prompt` to the GUI at `value` (`<port>:<token>`) and writes its answer to `out`, a line,
/// for ssh: 0 with an answer, 1 without one (Cancel, or the GUI gone).
pub fn helper(value: &str, prompt: &str, hint: Option<&str>, out: &mut impl Write) -> i32 {
    let Some((port, token)) = value.split_once(':') else {
        return 1;
    };
    let Ok(port) = port.parse::<u16>() else {
        return 1;
    };
    let Ok(mut stream) = TcpStream::connect((Ipv4Addr::LOCALHOST, port)) else {
        return 1;
    };
    let request = Request {
        token: token.to_owned(),
        prompt: prompt.to_owned(),
        hint: hint.map(str::to_owned),
    };
    let Ok(line) = serde_json::to_string(&request) else {
        return 1;
    };
    if writeln!(stream, "{line}")
        .and_then(|()| stream.flush())
        .is_err()
    {
        return 1;
    }
    let mut reply = String::new();
    if BufReader::new(stream).read_line(&mut reply).is_err() {
        return 1;
    }
    match serde_json::from_str::<Reply>(&reply) {
        Ok(Reply {
            answer: Some(answer),
        }) => {
            if writeln!(out, "{answer}")
                .and_then(|()| out.flush())
                .is_err()
            {
                return 1;
            }
            0
        }
        _ => 1,
    }
}

#[cfg(test)]
mod tests {
    use super::*;

    const HOST_KEY: &str = "The authenticity of host 'index-host (10.0.0.7)' can't be established.\n\
        ED25519 key fingerprint is SHA256:3dpVNkFp0hBRfSvvL5HuUUprIMsY7jZFfKVKiq0vLIM.\n\
        This key is not known by any other names.\n\
        Are you sure you want to continue connecting (yes/no/[fingerprint])? ";

    #[test]
    fn tells_a_password_from_a_passphrase_and_a_pin() {
        assert_eq!(secret("ana@index-host's password: "), Secret::Password);
        assert_eq!(secret("(ana@index-host) Password: "), Secret::Password);
        assert_eq!(
            secret("Enter passphrase for key '/home/ana/.ssh/id_ed25519': "),
            Secret::Passphrase
        );
        assert_eq!(
            secret("Bad passphrase, try again for /home/ana/.ssh/id_ed25519: "),
            Secret::Passphrase
        );
        assert_eq!(
            secret("Enter PIN for ED25519-SK key /home/ana/.ssh/id_ed25519_sk: "),
            Secret::Pin
        );
    }

    #[test]
    fn sorts_openssh_s_questions() {
        assert_eq!(classify(HOST_KEY, None), Kind::HostKey);
        assert_eq!(
            classify(
                "Warning: the ECDSA host key for 'h' differs from the key for the IP address \
                 '10.0.0.7'\nAre you sure you want to continue connecting (yes/no)? ",
                None
            ),
            Kind::HostKey
        );
        assert_eq!(classify("ana@index-host's password: ", None), Kind::Secret);
        assert_eq!(classify("(ana@index-host) Password: ", None), Kind::Secret);
        assert_eq!(
            classify(
                "Enter passphrase for key '/home/ana/.ssh/id_ed25519': ",
                None
            ),
            Kind::Secret
        );
        assert_eq!(
            classify(
                "Enter PIN for ED25519-SK key /home/ana/.ssh/id_ed25519_sk: ",
                None
            ),
            Kind::Secret
        );
        assert_eq!(classify("Verification code: ", None), Kind::Other);
        assert_eq!(
            classify(
                "Allow use of key /home/ana/.ssh/id_ed25519?\nKey fingerprint SHA256:abc.",
                Some("confirm")
            ),
            Kind::Confirm
        );
        assert_eq!(
            classify(
                "Confirm user presence for key ED25519-SK SHA256:abc",
                Some("none")
            ),
            Kind::Notice
        );
    }

    fn server(log: &ConnectionLog) -> Server {
        Server::start(log.clone(), Arc::new(|| {})).expect("a server")
    }

    fn env_value(server: &Server) -> String {
        let env = server.env("leia-gui".into());
        assert_eq!(env[0], ("SSH_ASKPASS".into(), "leia-gui".into()));
        assert_eq!(env[1], ("SSH_ASKPASS_REQUIRE".into(), "force".into()));
        assert_eq!(env[2].0, ENV);
        env[2].1.to_str().unwrap().to_owned()
    }

    /// The first event, waited for.
    fn next_event(server: &Server) -> Event {
        for _ in 0..500 {
            if let Some(event) = server.events().into_iter().next() {
                return event;
            }
            thread::sleep(Duration::from_millis(10));
        }
        panic!("no event");
    }

    #[test]
    fn a_question_goes_to_the_ui_and_its_answer_to_ssh() {
        let log = ConnectionLog::default();
        let server = server(&log);
        let value = env_value(&server);
        let helper = thread::spawn(move || {
            let mut out = Vec::new();
            let code = helper(&value, "ana@index-host's password: ", None, &mut out);
            (code, String::from_utf8(out).unwrap())
        });
        let Event::Asked(prompt) = next_event(&server) else {
            panic!("not a question");
        };
        assert_eq!(prompt.kind, Kind::Secret);
        assert_eq!(prompt.text, "ana@index-host's password:");
        server.answer(prompt.id, Some("hunter2"));
        assert_eq!(helper.join().unwrap(), (0, "hunter2\n".to_owned()));
        // Nothing of the answer is logged.
        assert!(
            log.records(crate::protocol::LogLevel::Finest)
                .iter()
                .all(|r| !r.text.contains("hunter2"))
        );
    }

    #[test]
    fn cancel_makes_the_helper_exit_1() {
        let server = server(&ConnectionLog::default());
        let value = env_value(&server);
        let helper = thread::spawn(move || helper(&value, HOST_KEY, None, &mut Vec::new()));
        let Event::Asked(prompt) = next_event(&server) else {
            panic!("not a question");
        };
        assert_eq!(prompt.kind, Kind::HostKey);
        server.answer(prompt.id, None);
        assert_eq!(helper.join().unwrap(), 1);
    }

    #[test]
    fn a_wrong_token_is_refused_and_logged() {
        let log = ConnectionLog::default();
        let server = server(&log);
        let value = env_value(&server);
        let (port, _) = value.split_once(':').unwrap();
        let wrong = format!("{port}:{}", "0".repeat(64));
        let mut out = Vec::new();
        assert_eq!(helper(&wrong, "password: ", None, &mut out), 1);
        assert!(out.is_empty());
        assert!(server.events().is_empty());
        let warnings = log.records(crate::protocol::LogLevel::Warning);
        assert_eq!(warnings.len(), 1);
        assert!(warnings[0].text.contains("token"));
    }

    #[test]
    fn a_question_ssh_withdraws_is_gone() {
        let server = server(&ConnectionLog::default());
        let value = env_value(&server);
        let (port, token) = value.split_once(':').unwrap();
        // The helper as ssh ends it: its connection closes before an answer.
        let mut stream = TcpStream::connect((Ipv4Addr::LOCALHOST, port.parse().unwrap())).unwrap();
        let request = Request {
            token: token.to_owned(),
            prompt: "Confirm user presence for key ED25519-SK".into(),
            hint: Some("none".into()),
        };
        writeln!(stream, "{}", serde_json::to_string(&request).unwrap()).unwrap();
        let Event::Asked(prompt) = next_event(&server) else {
            panic!("not a question");
        };
        assert_eq!(prompt.kind, Kind::Notice);
        drop(stream);
        assert_eq!(next_event(&server), Event::Gone(prompt.id));
    }

    #[test]
    fn a_helper_without_its_gui_answers_nothing() {
        let mut out = Vec::new();
        assert_eq!(helper("nonsense", "password: ", None, &mut out), 1);
        assert_eq!(helper("1:token", "password: ", None, &mut out), 1);
        assert!(out.is_empty());
    }
}
