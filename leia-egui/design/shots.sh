#!/usr/bin/env bash
# Retakes the egui screenshots, design/egui-<slug>.png, beside the frames of the same slug.
#
#   design/shots.sh             every shot
#   design/shots.sh overview    only the shots whose slug starts with one of the words given
#   design/shots.sh --list      the slugs
#   design/shots.sh --lang de   the shots in a language, to look for clipped texts, into a new
#                               temporary folder or the one of --out <dir>; design/ stays as it is
#
# Every shot runs leia-gui in a home of its own, /home/ana, so that no path of this machine shows:
# a user namespace (unshare -rm) mounts a staging folder over /home, which holds leia installed as
# from the zip (~/leia: leia.jar, the scripts, runtimes/ and leia-gui), the indexes the shots open
# (~/indexes), the jars (~/leia-jars), a seeded history of recent paths and empty XDG folders; the
# JDK is mounted as ~/.jdks/temurin-25. Nothing outside the staging folder changes.
#
# Needs: ./gradlew :leia-app:leiaFolder :leia-core:demoIndex :leia-core:mergeHintsIndex
# :leia-server:analysisModules (and the test indexes of leia-core, leia-lucene3, leia-lucene5 and
# leia-lucene7, from their tests), a display (WSLg, X11 or Wayland),
# unshare with unprivileged user namespaces, and cargo; leia-gui is built here with --release.
# JAVA_HOME (else ~/.gradle/jdks/eclipse_adoptium-25-amd64-linux.2) is the Java 25 leia runs on.
# SHOTS_DIR keeps the staging folder (a new temporary one, removed afterwards, by default).
set -euo pipefail

here=$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)
egui=$(dirname "$here")
repo=$(dirname "$egui")
ana=/home/ana

# --- The shots ------------------------------------------------------------------------------------
# One line each: the slug, then leia-gui's arguments. $IX is ~/indexes, $JARS ~/leia-jars.
# Each shot starts leia afresh, with the history seeded and no settings saved.

# The arguments that press the down arrow $1 times, one a line.
downs() {
    local i
    for ((i = 0; i < $1; i++)); do
        printf '%s\n' --press arrowdown
    done
}

shots() {
    local demo=(--open "$IX/demo")
    local light=(--theme zinc-light) nord=(--theme nord) aurora=(--theme nord-aurora)
    local acronym=(--theme acronym)
    local counted=(--press ctrl+a --press ctrl+f --press ctrl+s --press ctrl+s)
    local body_2024=(--press arrowdown --press arrowdown --press arrowdown --press enter --press enter)
    local query=(--press ctrl+f --type 'title:lamp AND body:qu*' --press enter)
    local body=(--press ctrl+f --press ctrl+f --press ctrl+f --press ctrl+f --press slash
        --type "The Quick <b>brown</b> foxes jumped over the lazy dogs' kennels" --press ctrl+enter)
    # The demo's rows on the terms: category's doc values the 8th below the first, price's points the
    # 12th, its doc values the 13th, embedding's graph the 27th, city's doc values the 30th.
    local down8 down12 down13 down27 down30
    mapfile -t down8 < <(downs 8)
    mapfile -t down12 < <(downs 12)
    mapfile -t down13 < <(downs 13)
    mapfile -t down27 < <(downs 27)
    mapfile -t down30 < <(downs 30)
    # Keys on a table that has just taken the focus need a frame each: F7, which nothing takes, between them.
    local open_down=(--press f7 --press enter --press f7 --press arrowdown)
    local leaf=(--press enter "${open_down[@]}" "${open_down[@]}" "${open_down[@]}" "${open_down[@]}"
        --press f7 --press enter)
    local text_out=(--press escape --press f7)

    # Open (OP-1 to OP-5)
    shot open --screen open
    shot open-zinc-light --screen open "${light[@]}"
    shot open-nord --screen open "${nord[@]}"
    shot open-nord-aurora --screen open "${aurora[@]}"
    shot open-acronym --screen open "${acronym[@]}"
    shot open-failed --screen open --open "$HOME/Documents"
    shot open-opened --screen open "${demo[@]}" "${light[@]}"
    shot open-closed --screen open "${demo[@]}" "${light[@]}" --press ctrl+shift+w
    shot index-menu-unchanged --screen terms "${demo[@]}" "${light[@]}" --press ctrl+shift+r
    shot index-menu-no-reader --screen commits "${demo[@]}" --no-reader "${light[@]}" --press ctrl+shift+r

    # Overview (OV-1 to OV-4)
    shot overview --screen overview "${demo[@]}" "${counted[@]}"
    shot overview-start --screen overview "${demo[@]}"
    shot overview-zinc-light --screen overview "${demo[@]}" "${light[@]}" "${counted[@]}"
    shot overview-nord --screen overview "${demo[@]}" "${nord[@]}" "${counted[@]}"
    shot overview-nord-aurora --screen overview "${demo[@]}" "${aurora[@]}" "${counted[@]}"
    shot overview-acronym --screen overview "${demo[@]}" "${acronym[@]}" "${counted[@]}"
    shot overview-compact --screen overview "${demo[@]}" --size 696x1000 "${counted[@]}"
    # The schema across segments (OV-5), of leia-lucene7's lucene6schema, alone and beside lucene6
    # F6 three times: the sidebar, the title bar, then the content, whose first stop is the fields.
    local fields=(--press f6 --press f6 --press f6 --press f7)
    shot overview-schema --screen overview --open "$IX/lucene6schema" --press ctrl+a "${fields[@]}" \
        --press arrowdown --press f7 --press arrowdown
    shot overview-schema-index --screen overview --open "$IX/schema-shards" --size 1280x900 "${fields[@]}" \
        --press arrowdown

    # Terms (TE-1 to TE-7)
    shot terms --screen terms "${demo[@]}" "${body_2024[@]}"
    shot terms-zinc-light --screen terms "${demo[@]}" "${light[@]}" "${body_2024[@]}"
    shot terms-nord --screen terms "${demo[@]}" "${nord[@]}" "${body_2024[@]}"
    shot terms-compact --screen terms "${demo[@]}" --size 680x1040
    # body's terms sorted by Docs, the most first: Alt+S to Term, to Docs, Alt+Shift+S around (ADR 0170).
    shot terms-sorted --screen terms "${demo[@]}" --press arrowdown --press arrowdown --press arrowdown \
        --press enter --press f7 --press alt+s --press f7 --press alt+s --press f7 --press alt+shift+s
    shot terms-points --screen terms "${demo[@]}" "${down12[@]}" "${leaf[@]}"
    shot terms-graph --screen terms "${demo[@]}" "${down27[@]}" --press enter "${open_down[@]}" "${open_down[@]}" \
        --press f7 --press enter
    shot terms-doc-values --screen terms "${demo[@]}" "${down8[@]}" --press ctrl+a --press ctrl+k
    shot terms-doc-values-numbers --screen terms "${demo[@]}" "${down13[@]}" --press ctrl+a
    shot terms-doc-values-city --screen terms "${demo[@]}" "${down30[@]}" --press ctrl+k

    # Documents (DO-1 to DO-8)
    shot documents --screen documents "${demo[@]}" --press arrowright --press arrowdown \
        --press arrowdown --press arrowdown --press enter
    shot documents-zinc-light --screen documents "${demo[@]}" "${light[@]}" --press arrowright \
        --press arrowdown --press arrowdown --press arrowdown --press enter
    shot documents-nord --screen documents "${demo[@]}" "${nord[@]}" --press arrowright \
        --press arrowdown --press arrowdown --press arrowdown --press enter
    shot documents-nord-aurora --screen documents "${demo[@]}" "${aurora[@]}" --press arrowright \
        --press arrowdown --press arrowdown --press arrowdown --press enter
    shot documents-compact --screen documents "${demo[@]}" --size 680x1040 --press arrowright \
        --press arrowdown --press arrowdown --press arrowdown
    shot documents-hit --screen terms "${demo[@]}" "${body_2024[@]}" --press arrowdown --press tab --press enter
    shot documents-rebuild --screen documents "${demo[@]}" --press arrowright --press ctrl+p \
        --press arrowdown --press ctrl+i
    shot documents-viewer --screen documents "${demo[@]}" --press arrowright --press ctrl+f \
        --type lines --press enter --press ctrl+v
    shot documents-viewer-delimited --screen documents "${demo[@]}" --press arrowright --press ctrl+f \
        --type csv --press enter --press ctrl+v --press d
    shot documents-viewer-hex --screen documents "${demo[@]}" --press ctrl+g --type 42 --press enter \
        --press ctrl+f --type blob --press enter --press ctrl+v --press h
    shot documents-viewer-json --screen documents "${demo[@]}" --press ctrl+g --type 42 --press enter \
        --press ctrl+f --type _source --press enter --press ctrl+v --press j
    shot documents-viewer-selection --screen documents "${demo[@]}" --press ctrl+g --type 42 --press enter \
        --press ctrl+f --type blob --press enter --press ctrl+v --press h --press ctrl+a
    shot documents-viewer-browse --screen documents "${demo[@]}" --press ctrl+g --type 42 --press enter \
        --press ctrl+f --type blob --press enter --press ctrl+v --press ctrl+p --press arrowright

    # Search (SE-1 to SE-13)
    shot search --screen search "${demo[@]}" "${query[@]}"
    shot search-zinc-light --screen search "${demo[@]}" "${light[@]}" "${query[@]}"
    shot search-nord --screen search "${demo[@]}" "${nord[@]}" "${query[@]}"
    shot search-nord-aurora --screen search "${demo[@]}" "${aurora[@]}" "${query[@]}"
    shot search-acronym --screen search "${demo[@]}" "${acronym[@]}" "${query[@]}"
    shot search-compact --screen search "${demo[@]}" --size 680x1040 "${query[@]}"
    shot search-hints --screen search "${demo[@]}" --hints "${query[@]}"
    shot search-explain --screen search "${demo[@]}" "${query[@]}" --press ctrl+x
    # search-explain-doc: End only waits a frame, for the popover's field to take the focus.
    shot search-explain-doc --screen search "${demo[@]}" "${query[@]}" --press ctrl+y --press end --type 7 \
        --press enter
    # Why document 7 doesn't match (SE-15): what it holds instead, then a term in no document.
    shot search-why-not --screen search "${demo[@]}" "${query[@]}" --press ctrl+y --press end --type 7 \
        --press enter
    shot search-why-not-nowhere --screen search "${demo[@]}" --press ctrl+f --type 'title:lampshade AND body:qu*' \
        --press enter --press ctrl+y --press end --type 7 --press enter
    # A term in no document, which document 344 holds in lower case (ADR 0163): term mode, Lamp.
    shot search-why-not-case --screen search "${demo[@]}" --press ctrl+m --press ctrl+m --press ctrl+f --type Lamp \
        --press enter --press ctrl+y --press end --type 344 --press enter
    # An explanation pinned, then compared with the next hit's (SE-14); wide, the trees side by side.
    local pin=(--press ctrl+x --press ctrl+shift+p)
    shot search-explain-pinned --screen search "${demo[@]}" "${query[@]}" "${pin[@]}"
    shot search-explain-compare --screen search "${demo[@]}" --size 1600x1000 "${query[@]}" "${pin[@]}" \
        --press arrowdown --press ctrl+x
    shot search-explain-compare-compact --screen search "${demo[@]}" "${query[@]}" "${pin[@]}" \
        --press arrowdown --press ctrl+x
    shot search-parser --screen search "${demo[@]}" "${query[@]}" --press ctrl+p
    shot search-scoring --screen search "${demo[@]}" "${query[@]}" --press ctrl+s
    shot search-hit-fields --screen search "${demo[@]}" "${query[@]}" --press ctrl+h
    shot search-viewer --screen search "${demo[@]}" "${query[@]}" --press ctrl+v
    shot search-on-documents --screen search "${demo[@]}" "${query[@]}" --press enter --press arrowdown
    shot search-docvalues --screen search "${demo[@]}" --press ctrl+m --press ctrl+m --press ctrl+m \
        --press ctrl+f --type kitchen --press enter
    shot search-like --screen search "${demo[@]}" --press ctrl+m --press ctrl+m --press ctrl+m \
        --press ctrl+m --press ctrl+m --press ctrl+f --type 223 --press enter
    shot search-knn --screen search "${demo[@]}" --press ctrl+m --press ctrl+m --press ctrl+m \
        --press ctrl+m --press ctrl+f --type 42 --press enter
    shot search-recall --screen search "${demo[@]}" --press ctrl+m --press ctrl+m --press ctrl+m \
        --press ctrl+m --press ctrl+k
    shot search-regex --screen search "${demo[@]}" --press ctrl+m --press ctrl+m --press ctrl+m \
        --press ctrl+m --press ctrl+m --press ctrl+m --press ctrl+m --press ctrl+f --type 'qu\w+' --press enter
    # search-go-to: the Go to menu is a popup, which --press can't open: kept as taken by hand.

    # Analysis (AN-1 to AN-6)
    shot analysis --screen analysis "${demo[@]}" "${body[@]}"
    shot analysis-zinc-light --screen analysis "${demo[@]}" "${light[@]}" "${body[@]}"
    shot analysis-nord --screen analysis "${demo[@]}" "${nord[@]}" "${body[@]}"
    shot analysis-compact --screen analysis "${demo[@]}" --size 700x1000 "${body[@]}"
    shot analysis-hints --screen analysis "${demo[@]}" --hints "${body[@]}"
    shot analysis-no-index --screen analysis
    shot analysis-analyzer-preset --screen analysis "${demo[@]}" "${body[@]}" "${text_out[@]}" --press ctrl+e \
        --press ctrl+arrowright
    shot analysis-analyzer-custom --screen analysis "${demo[@]}" "${body[@]}" "${text_out[@]}" --press ctrl+e \
        --press ctrl+arrowright --press ctrl+arrowright
    shot analysis-stop-words --screen analysis "${demo[@]}" "${body[@]}" "${text_out[@]}" --press ctrl+w \
        --press ctrl+enter

    # Commits (CO-1 to CO-3)
    shot commits --screen commits "${demo[@]}"
    shot commits-zinc-light --screen commits "${demo[@]}" "${light[@]}"
    shot commits-nord --screen commits "${demo[@]}" "${nord[@]}"
    shot commits-hints --screen commits "${demo[@]}" --hints --press enter --press arrowdown
    shot commits-compact --screen commits "${demo[@]}" --size 736x1000 --press enter --press arrowdown
    shot commits-segment --screen commits "${demo[@]}" --press enter --press arrowdown
    shot commits-older --screen commits "${demo[@]}" --press arrowdown --press arrowdown --press arrowdown
    shot commits-no-reader --screen commits "${demo[@]}" --no-reader --press enter --press arrowdown
    shot commits-indexes --screen commits --open "$IX/test-indexes" --no-reader
    # The commits by their documents, the fewest first: Alt+S four times, to the fourth column.
    shot commits-sorted --screen commits "${demo[@]}" --press arrowdown --press f7 --press alt+s --press f7 \
        --press alt+s --press f7 --press alt+s --press f7 --press alt+s
    # The merge hints (CO-4), of leia-core's merge-hints index
    shot commits-merge-hints --screen commits --open "$IX/merge-hints"
    shot commits-merge-hint-segment --screen commits --open "$IX/merge-hints" --press enter --press arrowdown
    # The disk usage (CO-5): the demo's segments_4, and Lucene 3.x's segment _0, short enough to show it
    shot commits-disk-usage --screen commits "${demo[@]}"
    shot commits-disk-usage-segment --screen commits --open "$IX/lucene3" --size 1280x1440 --press enter

    # Check (CH-1 to CH-3)
    shot check --screen check "${demo[@]}"
    shot check-zinc-light --screen check "${demo[@]}" "${light[@]}"
    shot check-nord --screen check "${demo[@]}" "${nord[@]}"
    # The table takes the focus once nothing has it; Tab would go to the rows' boxes instead.
    local mark_1=(--press f7 --press arrowdown --press f7 --press arrowdown --press f7 --press space)
    shot check-hints --screen check "${demo[@]}" --hints "${mark_1[@]}"
    shot check-marked --screen check "${demo[@]}" "${mark_1[@]}"
    shot check-no-reader --screen check "${demo[@]}" --no-reader
    shot check-old-lucene --screen check --open "$IX/lucene3"
    shot check-done --screen check "${demo[@]}" --press f7 --press ctrl+a --press f7 --press enter
    shot check-compact --screen check "${demo[@]}" --size 736x1000 --press f7 --press enter
    shot check-bad --screen check --open "$IX/test-indexes" --no-reader --press f7 --press enter

    # Export (XC-1 to XC-3)
    shot export-terms --screen terms "${demo[@]}" --press ctrl+shift+e
    shot export-terms-zinc-light --screen terms "${demo[@]}" "${light[@]}" --press ctrl+shift+e
    shot export-terms-nord --screen terms "${demo[@]}" "${nord[@]}" --press ctrl+shift+e
    shot export-terms-done --screen terms "${demo[@]}" --press ctrl+shift+e --press ctrl+a \
        --type exports/id.txt --press enter
    shot export-terms-overwrite --screen terms "${demo[@]}" --press ctrl+shift+e --press ctrl+a \
        --type exports/id.txt --press enter
    shot export-terms-refused --screen terms "${demo[@]}" --press ctrl+shift+e --press ctrl+a \
        --type '~/indexes/demo/id.txt' --press enter
    shot export-document --screen documents "${demo[@]}" --press ctrl+shift+e
    shot export-hints --screen documents "${demo[@]}" --hints --press ctrl+shift+e
    shot export-document-copied --screen documents "${demo[@]}" --press ctrl+shift+e --press ctrl+shift+c

    # The Converter (XC-4)
    shot convert --screen converter --open "$IX/lucene5"
    shot convert-zinc-light --screen converter --open "$IX/lucene5" "${light[@]}"
    shot convert-nord --screen converter --open "$IX/lucene5" "${nord[@]}"
    shot convert-hints --screen converter --open "$IX/lucene5" --hints
    shot convert-compact --screen converter --open "$IX/lucene5" --size 736x1000
    shot convert-demo --screen converter "${demo[@]}"
    shot convert-refused --screen converter --open "$IX/lucene5" --press ctrl+a --type exports --press enter
    shot convert-done --screen converter --open "$IX/lucene5" --press enter

    # The rest of the shell (SH-1, SH-5, EX-1, EX-2)
    shot about --screen overview "${demo[@]}" "${light[@]}" --press f1
    # The update check (ADR 0171): asked on the first start; a newer release from a fake GitHub.
    shot update-ask --screen open
    shot update-found --screen overview "${demo[@]}"
    shot update-found-about --screen overview "${demo[@]}" --press f1
    shot about-notices --screen overview "${demo[@]}" "${light[@]}" --press f1 --press tab --press tab \
        --press tab --press enter
    shot log --screen log "${demo[@]}" "${light[@]}"
    shot log-hints --screen log "${demo[@]}" "${light[@]}" --hints
    shot jars --screen jars "${demo[@]}" "${light[@]}"
    shot jars-added --screen jars "${demo[@]}" "${light[@]}" --type '~/leia-jars/phonetic' --press ctrl+enter
    shot jars-error --screen jars "${demo[@]}" "${light[@]}" --type '~/leia-jars/nope' --press ctrl+enter
    shot runtimes --screen runtimes
    shot runtimes-zinc-light --screen runtimes "${light[@]}"
    shot runtimes-nord --screen runtimes "${nord[@]}"

    # Remote (SH-11): ~/bin/ssh is a fake that asks to trust the host's key, through leia-gui
    # as ssh's askpass, and then runs the command as the host would: ~/leia/leia, the "remote" leia.
    local fake=(--ssh "$HOME/bin/ssh")
    local trusted=("${fake[@]}" --remote-leia "$HOME/leia/leia" --type ana@index-host --press ctrl+enter
        --press f7 --press tab --press f7 --press enter)
    shot remote --screen remote
    shot remote-zinc-light --screen remote "${light[@]}"
    shot remote-host-key --screen remote "${fake[@]}" --type ana@index-host --press ctrl+enter
    shot remote-refused --screen remote "${fake[@]}" --type ana@index-host --press ctrl+enter \
        --press escape
    shot remote-connected --screen remote "${trusted[@]}" --press ctrl+9
    shot remote-open --screen remote "${trusted[@]}" "${light[@]}"

    # The shared patterns, with made-up data
    shot patterns-table --screen patterns --pattern table
    shot patterns-table-zinc-light --screen patterns --pattern table "${light[@]}"
    shot patterns-table-nord --screen patterns --pattern table "${nord[@]}"
    shot patterns-split --screen patterns --pattern split
    shot patterns-split-compact --screen patterns --pattern split --size 640x760
    shot patterns-jobs --screen patterns --pattern jobs
    shot patterns-errors --screen patterns --pattern errors
    shot patterns-states --screen patterns --pattern states
    shot patterns-blocked --screen patterns --pattern blocked
    shot patterns-dialog --screen patterns --pattern dialog
    shot patterns-popover --screen patterns --pattern popover
    shot patterns-output --screen patterns --pattern output
    shot patterns-browser --screen patterns --pattern browser
    shot patterns-browser-new --screen patterns --pattern browser --press ctrl+shift+n
    shot patterns-remote --screen patterns --pattern remote
    shot patterns-remote-password --screen patterns --pattern remote --press tab --press enter
}

# What a shot finds in the home besides what every shot finds.
prepare() {
    rm -rf "$HOME"/indexes/*-lucene10
    # Answered, so that no shot asks, and asks GitHub nothing, but those of the update check.
    mkdir -p "$HOME/.config/leia"
    echo no > "$HOME/.config/leia/update-check"
    opts=
    case $1 in
        update-ask) rm -f "$HOME/.config/leia/update-check" ;;
        update-found*)
            echo yes > "$HOME/.config/leia/update-check"
            opts="-Dleia.update.url=http://127.0.0.1:$(fake_github)/latest"
            ;;
        export-terms-done) rm -f "$HOME/exports/id.txt" ;;
        export-terms-overwrite) echo "id" > "$HOME/exports/id.txt" ;;
    esac
}

# --- Inside the namespace ---------------------------------------------------------------------------

# A fake GitHub on the loopback with a release newer than any leia (ADR 0171), started once; answers
# its port.
fake_github() {
    if [[ -z ${github_port:-} ]]; then
        local dir=$HOME/.fake-github
        mkdir -p "$dir"
        echo '{"tag_name":"release/v9.9.0","html_url":"https://github.com/mfuerstenau/leia/releases/tag/release/v9.9.0"}' \
            > "$dir/latest"
        github_port=$(python3 -c 'import socket; s = socket.socket(); s.bind(("127.0.0.1", 0)); print(s.getsockname()[1])')
        python3 -m http.server --bind 127.0.0.1 --directory "$dir" "$github_port" > /dev/null 2>&1 &
        sleep 0.5
    fi
    echo "$github_port"
}

shot() {
    local slug=$1
    shift
    [[ $# -gt 0 ]] || return 0
    if ((${#only[@]})); then
        local word match=
        for word in "${only[@]}"; do [[ $slug == "$word"* ]] && match=1; done
        [[ -n $match ]] || return 0
    fi
    if [[ -n ${list:-} ]]; then
        echo "$slug"
        return 0
    fi
    rm -rf "$HOME/.config/leia-egui"
    prepare "$slug"
    printf '%s\n' "${history[@]}" > "$HOME/.local/state/leia/history"
    echo "egui-$slug.png" >&2
    if ! LEIA_OPTS="$LEIA_OPTS${opts:+ $opts}" timeout 120 "$HOME/leia/leia-gui" --screenshot "$out/egui-$slug.png" "$@" \
        ${SHOT_LANG:+--lang "$SHOT_LANG"} > "$out/$slug.log" 2>&1; then
        echo "  failed, see $out/$slug.log" >&2
        failed+=("$slug")
    fi
}

inside() {
    local stage=$1
    shift
    only=("$@")
    out=$stage/out
    failed=()
    mkdir -p "$stage/home/ana/.jdks/temurin-25"
    mount --bind "$java" "$stage/home/ana/.jdks/temurin-25"
    mount --rbind "$stage/home" /home
    export HOME=$ana USER=ana LOGNAME=ana JAVA_HOME=$ana/.jdks/temurin-25
    unset XDG_CONFIG_DIRS LEIA
    # As uid 0 in the namespace, Java would take root's home from the passwd file.
    export LEIA_OPTS="-Duser.home=$ana"
    export XDG_CONFIG_HOME=$ana/.config XDG_DATA_HOME=$ana/.local/share XDG_STATE_HOME=$ana/.local/state
    export XDG_CACHE_HOME=$ana/.cache XDG_DATA_DIRS=/usr/local/share:/usr/share
    export PATH=$JAVA_HOME/bin:/usr/local/bin:/usr/bin:/bin
    cd "$HOME"
    IX=$HOME/indexes
    JARS=$HOME/leia-jars
    history=("$IX/demo" "$IX/lucene9" "$IX/lucene5" "$IX/test-indexes" "$IX/lucene3")
    mkdir -p "$HOME/.local/state/leia" "$HOME/.config" "$HOME/.cache" "$HOME/.local/share"
    shots
    if ((${#failed[@]})); then
        echo "failed: ${failed[*]}" >&2
        exit 1
    fi
}

# --- Outside: stage, enter, copy back ---------------------------------------------------------------

stage_home() {
    local home=$1/home/ana
    mkdir -p "$home/leia" "$home/indexes" "$home/leia-jars" "$1/out"
    cp -a "$repo/leia-app/build/leia/." "$home/leia/"
    cp "$egui/target/release/leia-gui" "$home/leia/"
    cp -a "$repo/leia-core/build/test-indexes/demo" "$home/indexes/demo"
    cp -a "$repo/leia-core/build/test-indexes" "$home/indexes/test-indexes"
    # The merge hints' index on its own, so that the folder of test indexes stays as its shots show it.
    rm -rf "$home/indexes/test-indexes/merge-hints"
    cp -a "$repo/leia-core/build/test-indexes/merge-hints" "$home/indexes/merge-hints"
    cp -a "$repo/leia-core/build/test-indexes/lucene9" "$home/indexes/lucene9"
    cp -a "$repo/leia-lucene5/build/test-indexes/lucene5" "$home/indexes/lucene5"
    cp -a "$repo/leia-lucene3/build/test-indexes/lucene3" "$home/indexes/lucene3"
    # Fields indexed differently from one segment to the next (OV-5), alone and as one of two indexes.
    cp -a "$repo/leia-lucene7/build/test-indexes/lucene6schema" "$home/indexes/lucene6schema"
    mkdir -p "$home/indexes/schema-shards"
    cp -a "$repo/leia-lucene7/build/test-indexes/lucene6schema" "$home/indexes/schema-shards/a"
    cp -a "$repo/leia-lucene7/build/test-indexes/lucene6" "$home/indexes/schema-shards/b"
    cp -a "$repo/leia-server/build/analysis-modules/." "$home/leia-jars/"
    # A folder with no index in it and a non-empty folder.
    mkdir -p "$home/Documents" "$home/exports"
    echo "notes" > "$home/Documents/notes.txt"
    echo "terms" > "$home/exports/body.txt"
    # A fake ssh, as OpenSSH asks through SSH_ASKPASS: the host's key to trust; refused, it says so
    # as ssh does, trusted, it runs the command as the host's shell would.
    mkdir -p "$home/bin"
    cat > "$home/bin/ssh" <<'SSH'
#!/bin/sh
echo "debug1: Connecting to index-host [10.0.0.7] port 22." >&2
echo "debug1: Connection established." >&2
answer=$("$SSH_ASKPASS" "The authenticity of host 'index-host (10.0.0.7)' can't be established.
ED25519 key fingerprint is SHA256:3dpVNkFp0hBRfSvvL5HuUUprIMsY7jZFfKVKiq0vLIM.
This key is not known by any other names.
Are you sure you want to continue connecting (yes/no/[fingerprint])? ")
[ "$answer" = yes ] || { echo "Host key verification failed." >&2; exit 255; }
echo "Warning: Permanently added 'index-host' (ED25519) to the list of known hosts." >&2
for command; do :; done
exec sh -c "$command"
SSH
    chmod +x "$home/bin/ssh"
}

if [[ ${1:-} == --inside ]]; then
    shift
    java=$1
    shift
    inside "$@"
    exit
fi

if [[ ${1:-} == --list ]]; then
    list=1
    only=()
    IX=$ana/indexes
    HOME=$ana
    shots
    exit
fi

lang=
dest=
while [[ ${1:-} == --lang || ${1:-} == --out ]]; do
    [[ -n ${2:-} ]] || { echo "$1 needs a value" >&2; exit 2; }
    if [[ $1 == --lang ]]; then lang=$2; else dest=$2; fi
    shift 2
done
if [[ -n $lang ]]; then
    # A language's shots are to look at, never the ones in design/.
    dest=${dest:-$(mktemp -d)}
    export SHOT_LANG=$lang
else
    dest=${dest:-$here}
fi
mkdir -p "$dest"
dest=$(cd "$dest" && pwd)

java=${JAVA_HOME:-$HOME/.gradle/jdks/eclipse_adoptium-25-amd64-linux.2}
[[ -x $java/bin/java ]] || { echo "no Java at $java: set JAVA_HOME to a Java 25" >&2; exit 1; }
[[ -f $repo/leia-app/build/leia/leia.jar ]] || { echo "run ./gradlew :leia-app:leiaFolder first" >&2; exit 1; }
[[ -d $repo/leia-core/build/test-indexes/demo ]] || { echo "run ./gradlew :leia-core:demoIndex first" >&2; exit 1; }
(cd "$egui" && cargo build --locked --release --quiet)

stage=${SHOTS_DIR:-$(mktemp -d)}
[[ -n ${SHOTS_DIR:-} ]] || trap 'rm -rf "$stage"' EXIT
rm -rf "$stage/home" "$stage/out"
stage_home "$stage"
status=0
unshare -rm "$here/shots.sh" --inside "$java" "$stage" "$@" || status=$?
cp "$stage"/out/egui-*.png "$dest/" 2>/dev/null || true
[[ $dest == "$here" ]] || echo "shots in $dest" >&2
exit $status
