#!/usr/bin/env bash
# A throw-away sshd in a container, for checking leia-gui's remote mode (ADR 0157, ADR 0158) over a
# real OpenSSH. See README.md beside it. Its keys, password, ssh config and known_hosts are in
# leia-egui/target/sshd/, never in the repository and never in ~/.ssh.
#
#   sshd.sh up        build the image (leia, Temurin 25, the test indexes, a big index) and start it
#   sshd.sh env       the aliases, files and commands, again
#   sshd.sh kill      kill sshd in the container, the open sessions with it (the container stops)
#   sshd.sh start     start the container again
#   sshd.sh rekey     new host keys, then a restart: a known_hosts entry no longer matches
#   sshd.sh fresh     empty known_hosts.fresh, for the unknown host's dialog again
#   sshd.sh exports   list ~/.cache/leia/exports/ of the host's user
#   sshd.sh shell     ssh into the container as ana
#   sshd.sh down      remove the container, its image, the agent's key and target/sshd/
set -euo pipefail

here=$(cd "$(dirname "$0")" && pwd)
root=$(cd "$here/../../.." && pwd)
state="$root/leia-egui/target/sshd"
port=${LEIA_SSHD_PORT:-2222}
java_home=${LEIA_SSHD_JAVA:-$HOME/.gradle/jdks/eclipse_adoptium-25-amd64-linux.2}
name="leia-sshd"

say() { printf '%s\n' "$*" >&2; }
die() { say "sshd.sh: $*"; exit 1; }
secret() { head -c 18 /dev/urandom | base64 | tr -d '/+='; }

wait_ready() {
    for _ in $(seq 1 60); do
        if ssh-keyscan -p "$port" -T 2 localhost 2>/dev/null | grep -q .; then return 0; fi
        sleep 1
    done
    die "no sshd on localhost:$port after 60 s (podman port $name: $(podman port "$name" 2>&1))"
}

trust() {
    ssh-keyscan -p "$port" localhost 2>/dev/null > "$state/known_hosts"
    : > "$state/known_hosts.fresh"
}

write_config() {
    cat > "$state/ssh_config" <<EOF
# leia-egui/tools/sshd: aliases of the throw-away sshd on localhost:$port.
Host leia-sshd
    UserKnownHostsFile $state/known_hosts
    IdentityFile $state/agent_key.pub
    IdentitiesOnly yes
Host leia-sshd-fresh
    UserKnownHostsFile $state/known_hosts.fresh
    IdentityFile $state/agent_key.pub
    IdentitiesOnly yes
Host leia-sshd-pw
    UserKnownHostsFile $state/known_hosts
    PubkeyAuthentication no
    PreferredAuthentications password
Host leia-sshd*
    HostName localhost
    Port $port
    User ana
EOF
    cat > "$state/ssh" <<EOF
#!/bin/sh
# ssh over the aliases of $state/ssh_config, for leia-gui's --ssh.
exec ssh -F "$state/ssh_config" "\$@"
EOF
    chmod 755 "$state/ssh"
}

show_env() {
    cat >&2 <<EOF
sshd on localhost:$port, user ana. Files in $state:
  ssh                 the ssh for --ssh (or LEIA_GUI_SSH), over ssh_config's aliases:
                        leia-sshd        the agent's key, a trusted host key
                        leia-sshd-fresh  the agent's key, an unknown host key (sshd.sh fresh)
                        leia-sshd-pw     a password only
  password            ana's password
  pass_key            a key that isn't in the agent, its passphrase in passphrase
Indexes on the host: /data/demo, /data/lucene9, /data/lucene8, /data/big (2 M terms in 'key').
For example:
  leia-egui/target/debug/leia-gui --ssh $state/ssh --remote leia-sshd
  leia-egui/target/debug/leia-gui --remote ssh://ana@localhost:$port --remote-key $state/pass_key
EOF
}

up() {
    command -v podman >/dev/null || die "podman isn't on PATH"
    [ -x "$java_home/bin/java" ] || die "no Java at $java_home (LEIA_SSHD_JAVA)"
    local leia="$root/leia-app/build/leia" indexes="$root/leia-core/build/test-indexes"
    [ -f "$leia/leia.jar" ] || die "no $leia/leia.jar: ./gradlew :leia-app:leiaFolder"
    [ -d "$indexes/demo" ] || die "no $indexes/demo: ./gradlew :leia-core:demoIndex"
    if podman container exists "$name"; then die "$name exists already: sshd.sh down first"; fi

    mkdir -p "$state"
    rm -rf "$state/context"
    mkdir -p "$state/context/indexes"
    if [ ! -f "$state/agent_key" ]; then
        ssh-keygen -q -t ed25519 -N '' -C leia-sshd-agent -f "$state/agent_key"
        secret > "$state/passphrase"
        ssh-keygen -q -t ed25519 -N "$(cat "$state/passphrase")" -C leia-sshd-pass -f "$state/pass_key"
        secret > "$state/password"
        chmod 600 "$state/passphrase" "$state/password"
    fi
    cat "$state/agent_key.pub" "$state/pass_key.pub" > "$state/context/authorized_keys"
    cp -al "$java_home" "$state/context/java" 2>/dev/null || cp -a "$java_home" "$state/context/java"
    cp -a "$leia" "$state/context/leia"
    for index in demo lucene9 lucene8; do
        [ -d "$indexes/$index" ] && cp -a "$indexes/$index" "$state/context/indexes/$index"
    done
    cp "$here/BigIndex.java" "$state/context/"

    say "building the image $name (the big index takes a minute)…"
    podman build -q -t "$name" --build-arg PASSWORD="$(cat "$state/password")" \
        -f "$here/Containerfile" "$state/context" >/dev/null
    rm -rf "$state/context"
    # --init: sshd isn't PID 1, so that it dies of a signal and the container with it.
    podman run -d --init --stop-timeout 2 --name "$name" -p "127.0.0.1:$port:22" "$name" >/dev/null
    wait_ready
    trust
    write_config
    ssh-add -q -t 3600 "$state/agent_key" || say "warning: ssh-add failed; leia-sshd needs the agent"
    mkdir -p "$state/shots"
    show_env
}

case "${1:-}" in
    up) up ;;
    env) show_env ;;
    kill) podman exec "$name" pkill -KILL sshd || true ;;
    start)
        # The port forwarder of the last run may hold the port for a few seconds.
        for _ in $(seq 1 10); do podman start "$name" >/dev/null 2>&1 && break; sleep 1; done
        wait_ready
        ;;
    rekey)
        # SIGHUP: sshd starts itself anew, with the new keys, and the container stays.
        podman exec "$name" sh -c 'rm -f /etc/ssh/ssh_host_* && ssh-keygen -A && pkill -HUP -f "^/usr/sbin/sshd -D"' >/dev/null
        sleep 1
        wait_ready
        say "new host keys: known_hosts still has the old ones (sshd.sh trust takes the new)"
        ;;
    trust) trust ;;
    fresh) : > "$state/known_hosts.fresh" ;;
    exports) podman exec -u ana "$name" sh -c 'ls -la ~/.cache/leia/exports/ 2>&1' ;;
    shell) exec ssh -F "$state/ssh_config" leia-sshd ;;
    down)
        if [ -f "$state/agent_key.pub" ]; then ssh-add -q -d "$state/agent_key.pub" 2>/dev/null || true; fi
        podman rm -f "$name" >/dev/null 2>&1 || true
        podman rmi "$name" >/dev/null 2>&1 || true
        rm -rf "$state"
        ;;
    *) sed -n '2,16p' "$0" | sed 's/^# \{0,1\}//' >&2; exit 2 ;;
esac
