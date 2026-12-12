//! Where the leia that the GUI talks to runs: the local script, or a host that the system's OpenSSH
//! reaches (ADR 0157). Either way it is `leia --rpc` on a child's stdin and stdout: ssh passes them
//! on, and closing ssh's stdin ends the remote leia as closing the script's ends a local one.
//!
//! ssh runs with the user's own configuration, agent, keys, `ProxyJump` and `known_hosts`; the GUI
//! adds only what keeps a dead connection from hanging, and never overrides how ssh checks a host
//! or whether it may ask. What it asks comes to the GUI through `SSH_ASKPASS` (`remote::askpass`).

use std::{
    ffi::OsString,
    fmt,
    path::{Path, PathBuf},
    process::Command,
};

/// The command run on the host when none is named: the leia on its `PATH`.
pub const DEFAULT_COMMAND: &str = "leia";

/// A leia on another machine, reached over ssh.
#[derive(Clone, Debug, PartialEq, Eq)]
pub struct RemoteTarget {
    /// What ssh connects to: `user@host`, an alias of `~/.ssh/config`, or `ssh://user@host:port`.
    pub destination: String,
    /// The command that runs leia there, `leia` by default; ` --rpc` is appended. It may name
    /// options of leia's own, such as `--server` or `--jar`, and is run by the host's shell.
    pub command: String,
    /// ssh's `-v`: its debug lines go to the connection's log.
    pub verbose: bool,
    /// The private key, a file on this machine, for ssh's `-i` with only it tried; empty for ssh's
    /// own keys, agent and `~/.ssh/config`. A leading `~` is this machine's home.
    pub key: String,
}

impl RemoteTarget {
    pub fn new(destination: &str, command: &str, verbose: bool) -> Self {
        let command = command.trim();
        Self {
            destination: destination.trim().to_owned(),
            command: if command.is_empty() {
                DEFAULT_COMMAND.to_owned()
            } else {
                command.to_owned()
            },
            verbose,
            key: String::new(),
        }
    }

    /// The same, with the key file that ssh is to use, if not empty.
    pub fn with_key(mut self, key: &str) -> Self {
        self.key = key.trim().to_owned();
        self
    }

    /// Why the destination can't be one, if it can't: empty, or with a space, which no host,
    /// alias or user has, or starting with `-`, which ssh would take for an option; or why the key
    /// can't be used: it isn't a file on this machine.
    pub fn problem(&self) -> Option<Problem> {
        if self.destination.is_empty() {
            Some(Problem::Empty)
        } else if self.destination.chars().any(char::is_whitespace) {
            Some(Problem::Space)
        } else if self.destination.starts_with('-') {
            Some(Problem::Dash)
        } else if self
            .key_path()
            .is_some_and(|key| !Path::new(&key).is_file())
        {
            Some(Problem::NoKey)
        } else {
            None
        }
    }

    /// The key file, its `~` this machine's home, or none.
    pub fn key_path(&self) -> Option<String> {
        key_path_in(&self.key, crate::format::own_home().as_deref())
    }

    /// The host, as the title bar and the windows name it: the destination without `ssh://`.
    pub fn host(&self) -> &str {
        self.destination
            .strip_prefix("ssh://")
            .unwrap_or(&self.destination)
    }

    /// The host for `ssh-keygen -R`: without the user, the scheme and the port.
    pub fn known_host(&self) -> String {
        let host = self.host();
        let host = host.rsplit_once('@').map_or(host, |(_, h)| h);
        let host = host.trim_end_matches('/');
        let (name, port) = match host.strip_prefix('[') {
            // ssh://[::1]:2222
            Some(rest) => {
                let (name, after) = rest.split_once(']').unwrap_or((rest, ""));
                (name, after.strip_prefix(':'))
            }
            None => match host.rsplit_once(':') {
                Some((name, port)) if !name.contains(':') && port.parse::<u16>().is_ok() => {
                    (name, Some(port))
                }
                _ => (host, None),
            },
        };
        match port {
            // known_hosts writes a port other than 22 as [host]:port.
            Some(port) if port != "22" => format!("[{name}]:{port}"),
            _ => name.to_owned(),
        }
    }

    /// The command that removes the host's old key from known_hosts: the one ssh's lines name,
    /// with the file and the name only ssh knows for an alias, else `ssh-keygen -R` with the host
    /// as known_hosts writes it.
    pub fn keygen_command(&self, lines: &[String]) -> String {
        lines
            .iter()
            .map(|l| l.trim())
            .find(|l| l.starts_with("ssh-keygen ") && l.contains(" -R "))
            .map_or_else(
                || format!("ssh-keygen -R {}", self.known_host()),
                str::to_owned,
            )
    }

    /// ssh's arguments, before the program: what keeps a dead connection from hanging, `-v`, and
    /// the destination after `--`, so that nothing in it is taken for an option.
    pub fn ssh_args(&self) -> Vec<String> {
        let mut args: Vec<String> = [
            "-T",
            "-x",
            "-o",
            "ServerAliveInterval=15",
            "-o",
            "ServerAliveCountMax=3",
            "-o",
            "ConnectTimeout=20",
        ]
        .map(String::from)
        .to_vec();
        if let Some(key) = self.key_path() {
            args.extend(["-i".into(), key, "-o".into(), "IdentitiesOnly=yes".into()]);
        }
        if self.verbose {
            args.push("-v".into());
        }
        args.push("--".into());
        args.push(self.destination.clone());
        args.push(format!("{} --rpc", self.command));
        args
    }
}

/// A key file as ssh gets it: its `~` the home given, or none if empty.
fn key_path_in(key: &str, home: Option<&str>) -> Option<String> {
    let key = key.trim();
    (!key.is_empty()).then(|| crate::format::expand_tilde_in(key, home))
}

/// Why a destination can't be one, or the key can't be used.
#[derive(Clone, Copy, Debug, PartialEq, Eq)]
pub enum Problem {
    Empty,
    Space,
    Dash,
    /// The key file isn't a file on this machine.
    NoKey,
}

impl Problem {
    /// Whether it is the key's, which the key's field shows, else the destination's.
    pub fn is_key(self) -> bool {
        self == Problem::NoKey
    }
}

/// Where leia runs.
#[derive(Clone, Debug, PartialEq, Eq)]
pub enum Endpoint {
    /// leia's script on this machine.
    Local { script: PathBuf },
    /// leia on a host, over ssh.
    Remote(RemoteTarget),
}

impl Endpoint {
    pub fn remote(&self) -> Option<&RemoteTarget> {
        match self {
            Endpoint::Local { .. } => None,
            Endpoint::Remote(target) => Some(target),
        }
    }

    /// The command that starts `leia --rpc`: the script, or ssh with the program `ssh` names, and
    /// the variables `env`, such as askpass's. No console window on Windows, for the script's java
    /// or for ssh, which so has no terminal to ask on.
    pub fn command(&self, ssh: &Path, env: &[(String, OsString)]) -> Command {
        let mut command = match self {
            Endpoint::Local { script } => {
                let mut command = Command::new(script);
                command.arg("--rpc");
                command
            }
            Endpoint::Remote(target) => {
                let mut command = Command::new(ssh);
                command.args(target.ssh_args());
                command
            }
        };
        command.envs(env.iter().map(|(k, v)| (k, v)));
        #[cfg(windows)]
        {
            use std::os::windows::process::CommandExt;
            const CREATE_NO_WINDOW: u32 = 0x0800_0000;
            command.creation_flags(CREATE_NO_WINDOW);
        }
        command
    }
}

impl fmt::Display for Endpoint {
    /// The command line, for the connection's log: the script, or ssh's.
    fn fmt(&self, f: &mut fmt::Formatter<'_>) -> fmt::Result {
        match self {
            Endpoint::Local { script } => write!(f, "{} --rpc", script.display()),
            Endpoint::Remote(target) => {
                f.write_str("ssh")?;
                for arg in target.ssh_args() {
                    if arg.contains(char::is_whitespace) {
                        write!(f, " '{arg}'")?;
                    } else {
                        write!(f, " {arg}")?;
                    }
                }
                Ok(())
            }
        }
    }
}

/// The ssh program: `--ssh`, else `LEIA_GUI_SSH`, else `ssh` on `PATH`, else, on Windows, the
/// OpenSSH that Windows ships.
pub fn ssh_program(flag: Option<&Path>) -> PathBuf {
    if let Some(flag) = flag {
        return flag.to_owned();
    }
    if let Some(env) = std::env::var_os("LEIA_GUI_SSH").filter(|v| !v.is_empty()) {
        return PathBuf::from(env);
    }
    let name = if cfg!(windows) { "ssh.exe" } else { "ssh" };
    let on_path = std::env::var_os("PATH").and_then(|path| {
        std::env::split_paths(&path)
            .map(|dir| dir.join(name))
            .find(|p| p.is_file())
    });
    if let Some(found) = on_path {
        return found;
    }
    if cfg!(windows)
        && let Some(root) = std::env::var_os("SystemRoot")
    {
        let shipped = PathBuf::from(root).join(r"System32\OpenSSH\ssh.exe");
        if shipped.is_file() {
            return shipped;
        }
    }
    PathBuf::from(name)
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn ssh_gets_the_keepalives_the_destination_after_dashes_and_the_command_with_rpc() {
        let target = RemoteTarget::new(" ana@index-host ", "", false);
        assert_eq!(target.command, "leia");
        assert_eq!(
            target.ssh_args(),
            [
                "-T",
                "-x",
                "-o",
                "ServerAliveInterval=15",
                "-o",
                "ServerAliveCountMax=3",
                "-o",
                "ConnectTimeout=20",
                "--",
                "ana@index-host",
                "leia --rpc"
            ]
        );
    }

    #[test]
    fn verbose_adds_v_and_the_command_keeps_its_options() {
        let target = RemoteTarget::new(
            "ssh://ana@index-host:2222",
            "~/leia/leia --server /opt/es",
            true,
        );
        let args = target.ssh_args();
        assert_eq!(
            args[args.len() - 4..],
            [
                "-v",
                "--",
                "ssh://ana@index-host:2222",
                "~/leia/leia --server /opt/es --rpc"
            ]
        );
        assert_eq!(
            Endpoint::Remote(target).to_string(),
            "ssh -T -x -o ServerAliveInterval=15 -o ServerAliveCountMax=3 -o ConnectTimeout=20 \
             -v -- ssh://ana@index-host:2222 '~/leia/leia --server /opt/es --rpc'"
        );
    }

    #[test]
    fn the_command_runs_ssh_or_the_script_with_the_variables() {
        let target = RemoteTarget::new("index-host", "leia", false);
        let env = [("LEIA_GUI_ASKPASS".to_owned(), OsString::from("1:t"))];
        let command = Endpoint::Remote(target).command(Path::new("/usr/bin/ssh"), &env);
        assert_eq!(command.get_program(), "/usr/bin/ssh");
        assert_eq!(command.get_args().last().unwrap(), "leia --rpc");
        let envs: Vec<_> = command.get_envs().collect();
        assert_eq!(
            envs,
            [(
                std::ffi::OsStr::new("LEIA_GUI_ASKPASS"),
                Some(std::ffi::OsStr::new("1:t"))
            )]
        );
        let local = Endpoint::Local {
            script: "/opt/leia/leia".into(),
        };
        let command = local.command(Path::new("ssh"), &[]);
        assert_eq!(command.get_program(), "/opt/leia/leia");
        assert_eq!(command.get_args().collect::<Vec<_>>(), ["--rpc"]);
    }

    #[test]
    fn a_destination_must_be_one_word_that_is_no_option() {
        let problem = |d: &str| RemoteTarget::new(d, "", false).problem();
        assert_eq!(problem("  "), Some(Problem::Empty));
        assert_eq!(problem("ana@index host"), Some(Problem::Space));
        assert_eq!(problem("-oProxyCommand=x"), Some(Problem::Dash));
        assert_eq!(problem("ana@index-host"), None);
        assert_eq!(problem("ssh://ana@index-host:2222"), None);
    }

    #[test]
    fn a_key_is_passed_as_the_only_identity_with_this_machine_s_home_for_tilde() {
        let target = RemoteTarget::new("index-host", "leia", true).with_key(" /keys/index ");
        let args = target.ssh_args();
        assert_eq!(
            args[8..],
            [
                "-i",
                "/keys/index",
                "-o",
                "IdentitiesOnly=yes",
                "-v",
                "--",
                "index-host",
                "leia --rpc"
            ]
        );
        assert_eq!(
            key_path_in("~/.ssh/index", Some("/home/ana")).as_deref(),
            Some("/home/ana/.ssh/index")
        );
        assert_eq!(key_path_in("  ", Some("/home/ana")), None);
        let plain = RemoteTarget::new("index-host", "leia", false).with_key("");
        assert!(!plain.ssh_args().contains(&"-i".to_owned()));
    }

    #[test]
    fn a_key_must_be_a_file_on_this_machine() {
        let dir = std::env::temp_dir().join(format!("leia-key-{}", std::process::id()));
        std::fs::create_dir_all(&dir).unwrap();
        let key = dir.join("id_ed25519");
        std::fs::write(&key, "key").unwrap();
        let problem = |k: &str| {
            RemoteTarget::new("index-host", "", false)
                .with_key(k)
                .problem()
        };
        assert_eq!(problem(&key.to_string_lossy()), None);
        assert_eq!(problem(""), None);
        assert_eq!(
            problem(&dir.join("missing").to_string_lossy()),
            Some(Problem::NoKey)
        );
        assert_eq!(problem(&dir.to_string_lossy()), Some(Problem::NoKey));
        assert!(Problem::NoKey.is_key() && !Problem::Dash.is_key());
        std::fs::remove_dir_all(&dir).unwrap();
    }

    #[test]
    fn the_known_host_is_as_known_hosts_writes_it() {
        let host = |d: &str| RemoteTarget::new(d, "", false).known_host();
        assert_eq!(host("ana@index-host"), "index-host");
        assert_eq!(host("index-host"), "index-host");
        assert_eq!(host("ssh://ana@index-host:2222"), "[index-host]:2222");
        assert_eq!(host("ssh://ana@index-host"), "index-host");
        assert_eq!(host("ssh://[::1]:2222"), "[::1]:2222");
        assert_eq!(host("ssh://ana@index-host:22"), "index-host");
        assert_eq!(
            RemoteTarget::new("ssh://ana@h:22", "", false).host(),
            "ana@h:22"
        );
    }

    #[test]
    fn the_keygen_command_is_ssh_s_own_where_it_says_one() {
        // An alias whose HostName and Port are in ~/.ssh/config, its own UserKnownHostsFile:
        // only ssh knows the file and the name known_hosts has, and it says them.
        let alias = RemoteTarget::new("leia-sshd", "", false);
        let lines: Vec<String> = [
            "Offending ED25519 key in /home/ana/.ssh/hosts:3",
            "  remove with:",
            "  ssh-keygen -f '/home/ana/.ssh/hosts' -R '[localhost]:2222'",
            "Host key for [localhost]:2222 has changed and you have requested strict checking.",
            "Host key verification failed.",
        ]
        .map(String::from)
        .to_vec();
        assert_eq!(
            alias.keygen_command(&lines),
            "ssh-keygen -f '/home/ana/.ssh/hosts' -R '[localhost]:2222'"
        );
        // Without it, as known_hosts writes the destination.
        assert_eq!(alias.keygen_command(&[]), "ssh-keygen -R leia-sshd");
        assert_eq!(
            RemoteTarget::new("ssh://ana@index-host:2222", "", false).keygen_command(&[]),
            "ssh-keygen -R [index-host]:2222"
        );
    }

    #[test]
    fn the_ssh_program_is_the_flag_first() {
        assert_eq!(
            ssh_program(Some(Path::new("/opt/ssh"))),
            PathBuf::from("/opt/ssh")
        );
    }
}
