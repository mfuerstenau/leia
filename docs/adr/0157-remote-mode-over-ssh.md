# ADR 0157 — Remote mode: leia-gui over `ssh <host> leia --rpc`

- **Status:** Accepted
- **Date:** 2026-12-09
- **Amends:** ADR 0152 (how leia-gui finds the leia it runs)
- **Builds on:** ADR 0138 (`--rpc`), ADR 0156 (leia's own path browser)
- **Amended by:** ADR 0158 (an export to this computer, through two methods; the converter only with a local leia)

## Context

leia-gui runs a local `leia --rpc` and reaches leia only over the wire (ADR 0152). Since ADR 0156 every path it shows or asks for is leia's: the browser lists leia's machine through `listDirectory` and `createDirectory`. Nothing of the GUI's machine is left in what it shows, but for the settings it keeps and a screenshot it writes.

Indexes often live on a server, under an Elasticsearch or OpenSearch whose `lib/` `--server` reads. Copying them to a desktop is slow and sometimes not allowed, and running a GUI on the server needs a display there. `--rpc` already reads stdin and writes stdout, and it exits at the end of stdin, which is what ssh carries.

## Decision

1. **The system's OpenSSH, not an SSH library.** The GUI runs `<ssh> -T -x -o ServerAliveInterval=15 -o ServerAliveCountMax=3 -o ConnectTimeout=20 [-i <key> -o IdentitiesOnly=yes] [-v] -- <destination> "<command> --rpc"`.
   - The user's `~/.ssh/config`, agent, keys, `ProxyJump` and `known_hosts` apply, as for any ssh. The GUI never overrides `StrictHostKeyChecking` or `BatchMode`.
   - The destination is ssh's: `user@host`, an alias, or `ssh://user@host:port`. It is passed after `--`, and one with a space or a leading `-` is refused.
   - A key file is optional, for a key that isn't in the agent or the config: a private key on the GUI's machine, its `~` that machine's home, which ssh gets as `-i` with `IdentitiesOnly=yes`, so that only it is tried. Its button opens leia's path browser over the GUI's own machine, not the leia's, from `~/.ssh/` while the field is empty: the browser takes any `Call`, and the GUI answers `listDirectory` itself for it, as leia's `DirectoryListing` does. One that isn't a file there is refused before ssh runs. Its passphrase, if any, is asked as any other.
   - The command is the host shell's, `leia` by default, and may name leia's options, such as `--server`.
   - ssh is `--ssh`, else `LEIA_GUI_SSH`, else `ssh` on `PATH`, else, on Windows, `%SystemRoot%\System32\OpenSSH\ssh.exe`. On Windows it runs without a console, as the script does.
2. **What ssh asks comes back to leia-gui through askpass.** ssh runs with `SSH_ASKPASS` naming leia-gui itself, `SSH_ASKPASS_REQUIRE=force` and `LEIA_GUI_ASKPASS=<port>:<token>`.
   - leia-gui started with that variable is the helper. Before anything else it connects to `127.0.0.1:<port>` and sends one JSON line: the token, ssh's question and `SSH_ASKPASS_PROMPT`. It prints the answer, or exits 1 for Cancel.
   - The GUI listens per attempt on a loopback port, with a 32-byte token from `getrandom` that only that ssh's environment carries. A question without the token is refused and logged.
   - Each question becomes a dialog, sorted by its text and `SSH_ASKPASS_PROMPT`: the host's key to trust (Trust and connect answers `yes`), a password or passphrase (a masked field), a confirmation, or a notice such as "touch your security key", shown until ssh withdraws it. Any other question, such as a one-time code, gets a field with Show.
   - ssh's question shows as ssh wrote it, English, as the OS's messages stay (ADR 0155).
   - No answer is logged, kept or saved: the field is overwritten once sent. The connection's log says what was asked and whether it was answered.
   - A changed host key makes ssh refuse on its own. The GUI says so, with ssh's own `ssh-keygen -f <file> -R <host>` where ssh's lines name it (an alias's `HostName` and `Port`, another `UserKnownHostsFile`), else `ssh-keygen -R <host>` (revised 2026-12-12).
3. **Connect before switching, one leia at a time.**
   - The attempt runs beside the local leia. It is a `version` call through ssh, and it switches only once that answers, so a failed or cancelled attempt leaves the GUI as it was.
   - The switch builds the app's per-leia state anew: its sessions, the open index, Back's places and the runtimes. It keeps the look, the sidebar and the language. The leia before is ended on a thread of its own: closing its stdin ends it, through ssh too.
   - Disconnect starts a new local leia. One that can't start shows the failure window, which can connect again.
   - A remote version other than leia-gui's is a warning in the log and on the Remote place, not a refusal.
4. **The places.**
   - Tools gets Remote (Ctrl+9), with the form: the destination with the last 8 hosts (`remote = <destination>\t<command>\t<key>` in the GUI's settings) and what it may be, a host name or an alias of `~/.ssh/config` or `ssh://user@host:port` for another port, the key file, the command on the host, Verbose ssh, Connect (Ctrl+Enter), and while connecting ssh's last lines and Cancel (Esc). While connected it shows the host, leia's version and Java, since when, Disconnect and Reconnect.
   - The title bar has the badge `Remote · <host>` with Disconnect and Connection…, and the window's title is `leia — <host>`. About says where leia runs.
   - The failure window offers a local failure "Connect to a remote leia…" and a remote one Reconnect and Back to local. `--remote <destination>` connects at start, without a local leia, `--remote-leia <command>` sets the command and `--remote-key <file>` the key.
5. **The connection's log is the GUI's.** The Log place gets a source, leia | Connection. Connection shows the GUI's own records:
   - the command line, the connections made and ended, leia's version, ssh's questions, the exit status, and every line of the script's or ssh's stderr: ssh's `debug1:` lines at FINE, the others at INFO, failures SEVERE;
   - it keeps 10 000 records, in memory, across switches, in English as leia.log is.
6. **`~` is leia's home.** Each new leia is asked `listDirectory("~")` once, and its `home` is what `~` stands for in what the GUI shows and in the path it sends `addJars`, instead of the GUI's own `HOME`. The GUI touches no other file of its machine but its settings and `--screenshot`'s.
7. **`setLanguage` saves into the connected leia's config,** as ADR 0155 has it: leia's language is leia's machine's. The language in effect is kept across a switch. The user's language files of the new leia's machine apply where they have that language.
8. **No change to leia or its protocol.**

## Consequences

- A remote index is inspected as a local one, with that machine's runtimes, jars, `--server`, history and caches. Every byte goes through ssh's encrypted channel. Nothing listens on the network but the loopback port of an attempt, while it lasts.
- ssh's askpass needs OpenSSH 8.4 or newer for `SSH_ASKPASS_REQUIRE`. Older ssh, and Windows' ssh if it ignores the variable, can't ask: key authentication with an agent works still, and the failure says what ssh said.
- leia and leia-gui of different versions may disagree on the protocol. The warning says so; the schema's types fail loudly where they do.
- The fake-ssh wire tests (`wire_test.rs`) run the helper through a stub that asks as OpenSSH does, then runs leia. `design/shots.sh` shows the dialogs with the same stub. Real ssh is checked by hand against a throw-away sshd in a container, `leia-egui/tools/sshd/` (2026-12-12: Linux's OpenSSH 9.6 and Windows' 9.5p2).

## Alternatives considered

- **An SSH library in the GUI (russh, libssh2).** Every user's config, agent, `ProxyJump`, keys and known hosts would have to be read again and kept up with, and ssh's security choices remade.
- **A tunnel and a listening leia.** leia has no network listener, by design; ssh's stdio channel needs none.
- **Two leias at once, a local and a remote.** Twice the sessions and an endpoint per call, for little: a switch takes a second, and a failed attempt costs nothing.
- **`BatchMode=yes` and keys only.** Many hosts ask for a password, a passphrase or a host key once. A GUI that can't answer them isn't usable there.
