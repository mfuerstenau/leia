# A throw-away sshd for remote mode

leia-gui's remote mode (ADR 0157, ADR 0158) runs the system's OpenSSH. The wire tests and
`design/shots.sh` cover it with a fake ssh (`src/wire_test.rs`). This folder checks it against a
real one: a container with OpenSSH's sshd, Temurin 25, the leia of `leia-app/build/leia`, leia-core's
test indexes and a big index, on `127.0.0.1:2222`.

Its keys, password, ssh config and known_hosts are in `leia-egui/target/sshd/`, never in the
repository and never in `~/.ssh`.

## What it needs

- podman. On Windows with WSL, that is the Podman machine, started first: `podman machine start`.
- `./gradlew :leia-app:leiaFolder :leia-core:demoIndex`.
- Temurin 25 at `~/.gradle/jdks/eclipse_adoptium-25-amd64-linux.2`, else `LEIA_SSHD_JAVA`.
- An ssh agent, for the agent's key.

## Commands

```sh
tools/sshd/sshd.sh up        # build the image, start it, add the agent's key for an hour
tools/sshd/sshd.sh env       # the aliases, files and commands, again
tools/sshd/sshd.sh kill      # kill sshd, the open sessions with it (the container stops)
tools/sshd/sshd.sh start     # start the container again
tools/sshd/sshd.sh rekey     # new host keys (SIGHUP): known_hosts no longer matches
tools/sshd/sshd.sh trust     # take the new host keys into known_hosts
tools/sshd/sshd.sh fresh     # empty known_hosts.fresh, for the unknown host's dialog again
tools/sshd/sshd.sh exports   # ~/.cache/leia/exports/ of the host's user
tools/sshd/sshd.sh shell     # ssh in as ana
tools/sshd/sshd.sh down      # remove the container, its image, the agent's key and target/sshd/
```

`target/sshd/ssh` runs ssh with `-F target/sshd/ssh_config`. Give it to leia-gui as `--ssh` or
`LEIA_GUI_SSH`, and these aliases work:

| Alias | What it checks |
|---|---|
| `leia-sshd` | the agent's key, a known host key |
| `leia-sshd-fresh` | the agent's key, an unknown host key (`sshd.sh fresh` makes it unknown again) |
| `leia-sshd-pw` | a password only (`target/sshd/password`) |

`target/sshd/pass_key` is a key that isn't in the agent. Its passphrase is in
`target/sshd/passphrase`. Pass it with the plain ssh:
`--remote ssh://ana@127.0.0.1:2222 --remote-key target/sshd/pass_key`. That writes to
`~/.ssh/known_hosts`, so back it up first, and `known_hosts.old` too, which `ssh-keygen -R`
overwrites.

The indexes on the host are `/data/demo`, `/data/lucene9`, `/data/lucene8` and `/data/big`. In
`/data/big`, the field `key` has 2,000,000 terms. Its export is 48,000,000 bytes, which is 46
parts of `readExport`, with the line `key-%08d-%08x\t1` for each `i` and `i * 0x9E3779B1` (see
`BigIndex.java`).

## The checks

Run them from `leia-egui/`, with `S=target/sshd`. These are the checks of 2026-12-12; the
outcomes are in `docs/tasklist-done.md`.

1. The agent's key: `--ssh $S/ssh --remote leia-sshd`. Then open `/data/demo`, Disconnect, tick
   Verbose ssh, Connect, and look at Log → Connection.
2. An unknown host: `leia-sshd-fresh`, Trust and connect. `$S/known_hosts.fresh` gains the
   entry. Cancel says the host's key wasn't trusted.
3. A password: `leia-sshd-pw`, then three wrong passwords for "No key or password was accepted".
4. sshd killed mid-session: `sshd.sh kill` gives the failure window, and Reconnect fails while it
   is down. After `sshd.sh start`, Reconnect works. Kill it again, then Back to local.
5. A changed host key: `sshd.sh rekey`, then `leia-sshd`. The hint is ssh's own
   `ssh-keygen -f '…/known_hosts' -R '[localhost]:2222'`. Afterwards run `sshd.sh trust`.
6. No local leia: `env -u LEIA -u JAVA_HOME PATH=/usr/bin:/bin target/release/leia-gui --ssh
   $S/ssh --remote leia-sshd`. Disconnect shows the failure window, and Connect to a remote
   leia… works from it.
7. A key file and a port: `pass_key` over `ssh://ana@127.0.0.1:2222` with the plain ssh. You get
   the host-key dialog, then the passphrase.
8. Windows: build `leia-gui.exe` (`--target x86_64-pc-windows-gnu`), copy it to a Windows folder
   and run it through interop with `--remote ssh://ana@127.0.0.1:2222`. Use `127.0.0.1` there,
   because Windows resolves `localhost` to `::1`, where nothing listens. Back up
   `%USERPROFILE%\.ssh\known_hosts` first.
9. The export to this computer: open `/data/big` and export `key`'s terms to this computer.
   - "Fetching x of y" shows in the dialog and in the title bar's jobs.
   - Cancel mid-fetch leaves no `*.leia-part`.
   - The file's SHA-256 is the generator's (see above).
   - `sshd.sh exports` is empty after Close.
   - The Converter is blocked while connected.

## Scripting leia-gui against it

`--screenshot`, `--press` and `--type` take effect only once a leia runs. `--remote` at start has
none, so a run with them goes through the Remote form over the local leia:
`--screen remote --type leia-sshd --press ctrl+enter`. Give each run an empty `XDG_CONFIG_HOME`.
Otherwise the form starts with the last host filled in, the field doesn't have the focus, and the
typed text is lost.

A dialog's first frame takes the first key pressed in it, so two Tabs reach a host-key dialog's
Trust: `--press tab --press tab --press enter`. A password dialog's field has the focus:
`--type "$(cat $S/password)" --press enter`.
