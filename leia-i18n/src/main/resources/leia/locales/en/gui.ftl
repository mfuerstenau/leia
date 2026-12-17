### The texts of the GUI (leia-egui).

### How the keys are named: gui-<area>-<what>, kebab-case; the rules of tui.ftl hold here too, but
### for the footer's width: a GUI's text has no columns to fit, and its widths come from the texts.

## A count with its noun ($count), as format::counted writes it

gui-count-commits = { $count ->
    [one] { $count } commit
   *[other] { $count } commits
}

## The title bar's Settings popup (SH-9); $key is a key, as the language names it

gui-appearance-title = Settings
gui-appearance-theme = Theme
gui-appearance-reduce-motion = Reduce motion
gui-appearance-zoom = Zoom
gui-appearance-smaller = Smaller ({ $key })
gui-appearance-zoom-reset = Back to 100 % ({ $key })
gui-appearance-larger = Larger ({ $key })
gui-appearance-language-not-saved = For this run: leia can't save the language.
gui-appearance-renderer = Renderer
gui-appearance-renderer-auto = Automatic
gui-appearance-renderer-in-use = In use: { $backend } · { $adapter }
gui-appearance-renderer-next-start = Applies from the next start.
gui-appearance-file-dialog = File dialog
gui-appearance-file-dialog-system = System
gui-appearance-file-dialog-leia = leia's own
gui-appearance-file-dialog-remote = Where leia runs on another machine, leia's own lists it.
gui-appearance-file-dialog-none = No file dialog on this desktop: install xdg-desktop-portal with a backend, such as xdg-desktop-portal-gtk, or zenity.
gui-theme-zinc-dark = Zinc dark
gui-theme-zinc-light = Zinc light
gui-theme-nord = Nord
gui-theme-nord-aurora = Nord Aurora
gui-theme-acronym = Acronym

## The language chosen (SH-9): $name is its name in itself, $code its code, $source what chose it,
## --lang, LEIA_LANG or one of the sources below; $file a file left out, as path:line: PROBLEM

gui-language-source-saved = the language saved
gui-language-source-this-run = chosen for this run
gui-language-source-default = the default
gui-language-unknown-left-out = Language { $code } of { $source } unknown: English instead; left out: { $file }

## The pill of the Ctrl hints, beside the cap of $ctrl, the language's name of Ctrl

gui-keys-legend = { $ctrl } + the key shown  ·  { $ctrl } +/− zoom  ·  F6 next region

## The verbs of the buttons and menus that many places have

gui-action-copy = Copy

## The verbs of the buttons and menus that many places have (more of them as the screens convert)

gui-action-close = Close
gui-action-cancel = Cancel
gui-action-apply = Apply
gui-action-dismiss = Dismiss
gui-action-install-runtimes = Install runtimes

## The sidebar: its sections, the footer's status and the tooltips of its toggle and Back

gui-shell-section-index = INDEX
gui-shell-section-tools = TOOLS
gui-shell-runtimes-reading = Reading the runtimes…
gui-shell-runtimes-loaded = { $count ->
    [one] { $count } runtime loaded
   *[other] { $count } runtimes loaded
}
gui-shell-runtimes-none = No runtime loaded
gui-shell-runtimes-some = { $loaded } of { $count ->
    [one] { $count } runtime loaded
   *[other] { $count } runtimes loaded
}
gui-shell-runtimes-open = Open runtimes
gui-shell-no-index = No index open
gui-shell-no-index-open = Open an index
gui-shell-no-index-hint = to browse and search it.
gui-shell-reader = Lucene { $version }, with a reader
gui-shell-no-reader = Lucene { $version }, without a reader
gui-shell-sidebar-expand = Expand sidebar
gui-shell-sidebar-collapse = Collapse sidebar
gui-shell-back = Back to { $place } ({ $key })

## The window's own buttons

gui-window-minimize = Minimize
gui-window-maximize = Maximize
gui-window-restore = Restore

## Why a place can't be used (SH-2): the page's title, its text, the sidebar's tooltip and its buttons.
## $place is the place's title, $name the index's folder, $lucene such as "Lucene 9.12.3", $what a
## feature, as gui-feature-* names it, $runtime such as runtimes/lucene9, $reason what
## leia said, $works what still works.

gui-blocked-no-index-title = No index open
gui-blocked-no-index-body = Open one to see its terms, documents and search.
gui-blocked-no-index-tip = Needs an open index
gui-blocked-no-index-action = Open an index
gui-blocked-no-runtime-title = No runtime loaded
gui-blocked-no-runtime-body = The analysis takes its components from a loaded runtime, and none is loaded.
gui-blocked-no-runtime-tip = Needs a loaded runtime
gui-blocked-needs-reader-one = { $place } needs a reader
gui-blocked-needs-reader-many = { $place } need a reader
gui-blocked-needs-reader-works = It opened without a reader: its commits and the check work.
gui-blocked-needs-reader-missing-body = { $reason }. { gui-blocked-needs-reader-works }
gui-blocked-needs-reader-missing-tip = Needs a reader: { $runtime } isn't loaded, so { $name } opened without one
gui-blocked-needs-reader-missing-its-runtime = its runtime
gui-blocked-needs-reader-chosen-body = { $name } opened without one: its commits and the check work.
gui-blocked-needs-reader-chosen-tip = Needs a reader: { $name } opened without one
gui-blocked-open-with-reader = Open with a reader
gui-blocked-lacks-title = Not with { $lucene }
gui-blocked-lacks-body = { $name } is read by the runtime of { $lucene }, which doesn't have this feature: { $what }.
gui-blocked-lacks-tip = Not in { $lucene }: { $what }
gui-blocked-remote-title = Only with a leia on this computer
gui-blocked-remote-body = The { $place } writes on the machine leia runs on, which is { $host } now. Disconnect to use it with a leia on this computer.
gui-blocked-remote-tip = Not while connected to { $host }
gui-blocked-remote-action = { gui-remote-disconnect }
gui-lucene = Lucene { $version }

## A feature of the open index's runtime, as a badge and in "doesn't have this feature"

gui-feature-index-stats = Index stats
gui-feature-documents = Documents
gui-feature-stored-values = Stored values
gui-feature-term-vectors = Term vectors
gui-feature-positions = Positions
gui-feature-reconstruct = Reconstruct
gui-feature-knn-vectors = KNN vectors
gui-feature-knn-graph = KNN graph
gui-feature-commits = Commits
gui-feature-classic-search = Classic search
gui-feature-term-search = Term search
gui-feature-scoring = Scoring
gui-feature-doc-values-search = Doc values search
gui-feature-standard-search = Standard search
gui-feature-stored-scan = Stored scan
gui-feature-check-index = Check index
gui-feature-check-levels = Check levels
gui-feature-check-threads = Check threads
gui-feature-export-terms = Export terms
gui-feature-schema-differences = Schema across segments

## The window shown when leia can't start or ends (its own stderr's lines stay English)

gui-failure-not-started = leia didn't start
gui-failure-ended = leia ended
gui-failure-ended-status = leia ended: { $status }
gui-failure-intro = leia-gui shows indexes through leia, which it starts with `leia --rpc`. Without it, it can't go on.
gui-failure-script = Script
gui-failure-helps = What helps
gui-failure-help-java = leia needs Java 25: set JAVA_HOME to it, or put its java on PATH.
gui-failure-help-script = leia-gui runs the leia script beside it; --leia <script> names another.
gui-failure-help-log = leia writes what went wrong to leia.log, in its state folder (~/.local/state/leia, or %LOCALAPPDATA%\leia).
gui-failure-quit = Quit
gui-failure-host = Host
gui-failure-connect-remote = Connect to a remote leia…
gui-failure-back-to-local = Back to local
gui-failure-use-local = Use local leia
gui-failure-remote-not-started = ssh didn't start
gui-failure-remote-ended = The connection to { $host } ended
gui-failure-remote-intro = leia-gui showed leia on { $host }, over ssh. Without it, it can't go on: connect again, or go back to the local leia.
gui-failure-help-remote = What ssh said is in the log, in its Connection source, once leia-gui shows a leia again.
gui-failure-remote-title = Connect to a remote leia
gui-failure-remote-start-intro = leia-gui runs leia on another machine, over the system's ssh, and shows that machine's indexes.

## The shared widgets: the dialog's close, the title bar's jobs, the split, the tables, the output
## pane and the path line with its browser. $key is a key's name, $keys several.

gui-dialog-close = Close ({ $key })
gui-count-jobs = { $count ->
    [one] { $count } job
   *[other] { $count } jobs
}
gui-jobs-running = { $count ->
    [one] { $count } job running
   *[other] { $count } jobs running
}
gui-jobs-ended = { $count ->
    [one] { $count } job ended
   *[other] { $count } jobs ended
}
gui-jobs-heading-running = RUNNING
gui-jobs-heading-ended = ENDED
gui-split-drag = Drag, or { $keys }, to move the split
gui-table-loading-more = Loading more…
gui-table-copy-row = Copy row
gui-table-sort-by = Sort by { $column }
gui-table-sorting = Sorting: { $loaded } loaded
gui-table-sorting-of = Sorting: { $loaded } of { $total } loaded
gui-output-nothing-yet = Nothing yet
gui-output-follow = Follow
gui-output-follow-stop = Stop at the lines shown
gui-output-follow-start = Show the end as lines come
gui-output-copy-line = Copy line
gui-output-copy-loaded = Copy loaded lines
gui-output-shown-none = nothing yet
gui-output-shown = lines { $first }–{ $last } of { $count }
gui-path-browse = Browse: { $title }
gui-path-browse-system = { $title }, in the system's file dialog
gui-path-browse-open = The file dialog is open

## The path browser (SH-10, ADR 0156): leia's machine, listed through leia. $key is a key's name,
## $filter the files it lists, $name an entry's name, $count a number of entries.

gui-browser-up = Up ({ $key })
gui-browser-hidden-show = Show hidden entries ({ $key })
gui-browser-hidden-hide = Hide hidden entries ({ $key })
gui-browser-new-folder = New folder ({ $key })
gui-browser-new-folder-hint = Folder name
gui-browser-create = Create
gui-browser-places = PLACES
gui-browser-home = Home
gui-browser-location-hint = Folder
gui-browser-column-modified = Modified
gui-browser-file-name = File name
gui-browser-file-name-hint = Name of the file to write
gui-browser-choose-folder = Choose folder
gui-browser-choose = Choose
gui-browser-save = Save
gui-browser-filter = Folders and { $filter }
gui-browser-empty-title = Nothing to choose
gui-browser-empty-body = No folders here, and no files to choose.
gui-browser-empty-folder-title = Empty folder
gui-browser-empty-folder-body = No folders or files here: Choose folder takes this one.
gui-browser-index = An index: Choose folder opens it.
gui-browser-cannot-list = Folder can't be listed
gui-browser-truncated = The first { $count } entries: type a name to find others.
gui-leia-lacks-method = This leia is older than leia-gui { $gui } and lacks { $method }: update leia where it runs.
gui-browser-on-host = On { $host }
gui-browser-on-this-computer = On this computer
gui-browser-machine-filter = { $machine } · { $filter }
gui-browser-entry-folder = Open the folder { $name }

## A count with its noun that the GUI shows (the shared ones are common-count-*)

gui-count-documents = { $count ->
    [one] { $count } document
   *[other] { $count } documents
}

## A runtime's state, as the badge of About and of the Runtimes place, and where it came from or why
## it isn't loaded. $jar is a file's name, $problem what leia says about a refused runtime.

gui-runtime-state-loaded = Loaded
gui-runtime-state-missing = Missing
gui-runtime-state-incomplete = Incomplete
gui-runtime-state-refused = Refused
gui-runtime-state-restart = Restart
gui-runtime-from-jars = the jars
gui-runtime-from-missing = Not installed: { common-place-runtimes } downloads it.
gui-runtime-from-incomplete = A jar is missing: { common-place-runtimes } downloads it.
gui-runtime-from-incomplete-jar = { $jar } is missing.
gui-runtime-from-refused = leia refuses it.
gui-runtime-from-restart = Installed after jars were loaded: it loads when leia starts again.

## About (SH-1). $key is a key's name.

gui-about-button = About leia ({ $key })
gui-about-title = About leia
gui-about-tab-notices = Notices
gui-about-tagline = A read-only Lucene index inspector · build { $commit }, { $when }
gui-about-open-link = Open in the browser
gui-about-language-left-out = Left out: { $file }, { $problem }
gui-about-copy-link = Copy link
gui-about-copied = Copied
gui-about-java = Java
gui-about-renderer = Renderer
gui-about-renderer-value = { $backend } · { $adapter } · { $choice }
gui-about-remote-session = Remote Desktop session
gui-about-runs-on = Runs on
gui-about-remote = { $host }, over ssh
gui-about-runtimes = Runtimes
gui-about-runtimes-runtime = Runtime
gui-about-runtimes-reads = Reads
gui-about-runtimes-state = State
gui-about-runtimes-from = From, or why not
gui-about-server = { $name } at { $home }: Lucene { $version }, reads { $majors } first
gui-about-server-default = A server
gui-about-open-index = Open index
gui-about-no-index = No index open.
gui-about-read-by = Read by
gui-about-read-by-nothing = nothing: opened without a reader, so only its commits and the check work
gui-about-read-by-reader = { $by }, with a reader
gui-about-read-by-reader-docs = { $by }, with a reader: { $docs }
gui-about-opened-without-reader = It was opened without one.

## The open index's badge and menu in the title bar (OP-4, OP-5). $by is Lucene's version or the
## server, $indexes and $docs counts, $reopen and $close keys' names.

gui-index-badge = Lucene { $version }
gui-index-badge-no-reader = Lucene { $version } · no reader
gui-index-tip = { $label }: Reopen ({ $reopen }) and Close ({ $close })
gui-index-read-with-reader = { $by }, with a reader: { $indexes }
gui-index-read-with-reader-docs = { $by }, with a reader: { $indexes }, { $docs }
gui-index-read-without-reader = { $by }, without a reader: its commits and the check
gui-index-why-no-reader = Reopen needs a reader: open the index with one to follow its new commits.
gui-index-why-no-feature = This index's runtime can't reopen it.
gui-index-close-failed = Close failed: { $error }
gui-index-reopened = Reopened: { $what }.
gui-index-reopened-docs = Reopened: { $what }, { $docs }.
gui-index-unchanged-commit = Unchanged: { $commit } is still the latest commit.
gui-index-unchanged = Unchanged: no index has a newer commit.
gui-index-the-commit = the commit
gui-index-newer-commit = a newer commit

## The open window (OP-1 to OP-5). $path is a path, $by Lucene's version or the server.

gui-action-clear = Clear
gui-action-clear-all = Clear all
gui-open-title = Open an index
gui-open-subtitle = Read-only: leia never writes to an index.
gui-open-the-index = Index
gui-open-closed-badge = Closed
gui-open-closed = { $path }: its screens and jobs ended.
gui-open-not-started = The open window didn't start
gui-open-path-example = ~/indexes/…
gui-open-hint = A folder with an index, or with indexes below it.
gui-open-directory-hint = How Lucene reads the files.
gui-open-reader = Read documents
gui-open-reader-switch = Open a reader
gui-open-reader-hint = Without one, only the commits and the check work.
gui-open-recent = Recent
gui-open-recent-clear-tip = Forget recent paths
gui-open-recent-forget-tip = Forget this path
gui-open-failed-title = The index didn't open
gui-open-without-reader = Open without a reader
gui-open-opened-badge = Opened
gui-open-mode-reader = with a reader
gui-open-mode-no-reader = without a reader: only its commits and the check
gui-open-counts-docs = { $indexes } · { $docs }
gui-open-read-by = Read by { $by }, { $mode }. { $counts }.
gui-open-skipped = Skipped { $path }: { $message }
gui-open-works-on-it = What works on it
gui-open-reopen-tip = Open the latest commit, if it changed
gui-open-close-tip = Close the index and stop its jobs
gui-open-another = Open another index

## The verbs and sentences that several places share

gui-action-read-again = Read again
gui-action-try-again = Try again
gui-action-done = Done
gui-error-didnt-work = Failed

## The runtimes window (RT-1 to RT-6). $dir is a folder, $mirror a mirror's name, $folder a runtime's.

gui-runtimes-intro = leia reads each Lucene version with a runtime of its own.
gui-runtimes-intro-dir = leia reads each Lucene version with a runtime of its own, downloaded into { $dir }.
gui-runtimes-not-started = The runtimes window didn't start
gui-runtimes-col-runtime = Runtime
gui-runtimes-col-majors = Reads indexes of
gui-runtimes-col-state = State
gui-runtimes-col-download = Download
gui-runtimes-cancel-install = Cancel install
gui-runtimes-checking = Checking the jars that are there…
gui-runtimes-plan-failed = The plan failed.
gui-runtimes-plan-failed-title = leia can't plan an install
gui-runtimes-loading = Loading the runtimes…
gui-runtimes-unused = Unused files
gui-runtimes-unused-hint = Removed with the install, unless unchecked.
gui-runtimes-mirror = Download from
gui-runtimes-mirror-hint = Tried first; the others follow if it fails.
gui-runtimes-remove-unused = Remove unused files
gui-runtimes-install = Install
gui-runtimes-install-count = { $count ->
    [one] Install { $count } runtime
   *[other] Install { $count } runtimes
}
gui-runtimes-local-copy = Local copy
gui-runtimes-uncheck-all = Uncheck all
gui-runtimes-check-all = Check all to download
gui-runtimes-cancelling = { $count ->
    [one] Cancelling { $count } runtime
   *[other] Cancelling { $count } runtimes
}
gui-runtimes-installing = { $count ->
    [one] Installing { $count } runtime
   *[other] Installing { $count } runtimes
}
gui-runtimes-jar-waiting = waiting
gui-runtimes-jar-cancelled = cancelled
gui-runtimes-retry = Retry
gui-runtimes-retry-from = Retry from { $mirror }
gui-runtimes-skip = Skip { $folder }
gui-runtimes-stop-install = Cancel install
gui-runtimes-retry-title = Download failed
gui-runtimes-retry-body = { $jar } could not be downloaded from { $mirror }: { $reason }. Retry from another mirror, skip { $folder }, or stop.
gui-runtimes-reopen = Reopen the index to read it with the new runtime.
gui-runtimes-totals-download = { $runtimes } · { $jars } · { $size } to download
gui-runtimes-totals-remove = { $files } to remove
gui-runtimes-totals-nothing = Nothing checked

## The jars (EX-1, EX-2). $folder is a runtime's folder or a path, $jars a count, $key a key's name.

gui-action-list-again = List again
gui-jars-description = Jars with analysis components, codecs or formats of their own, loaded as --jar loads them at startup. They stay loaded until leia ends.
gui-jars-filter = Jars
gui-jars-chain-missing-title = Install { $folder } first
gui-jars-chain-missing-body = Once jars are loaded, a runtime of Lucene 10 installed after them loads only when leia starts again.
gui-jars-chain-restart-title = { $folder } waits for a restart
gui-jars-chain-restart-body = It was installed after jars were loaded: it loads when leia starts again.
gui-jars-list-failed = The jars can't be listed
gui-jars-add = Add jars
gui-jars-adding = Adding…
gui-jars-add-button = Add
gui-jars-path-example = ~/leia-jars/…
gui-jars-pick-title = Add a jar
gui-jars-hint = A jar, or a folder of jars.
gui-jars-chain-title = Lucene 10's runtime
gui-jars-chain-summary = { $jars } from { $folder }, first in the chain
gui-jars-added = Added
gui-jars-added-summary = { $jars }, in the order loaded
gui-jars-none-title = No jars added
gui-jars-none-body = Jars added here, with --jar or from the jars folder of leia's config show here, after those of Lucene 10's runtime.
gui-jars-col-jar = Jar
gui-jars-col-folder = Folder
gui-jars-nothing-loaded = Nothing was loaded
gui-jars-loaded = { $count ->
    [one] Loaded { $count } jar
   *[other] Loaded { $count } jars
}
gui-jars-loaded-before = Loaded before
gui-jars-nothing-own = no analysis component, codec or format of its own
gui-jars-kind-analyzers = Analyzers
gui-jars-kind-tokenizers = Tokenizers
gui-jars-kind-codecs = Codecs
gui-jars-kind-postings-formats = Postings formats
gui-jars-kind-doc-values-formats = Doc values formats
gui-jars-kind-vectors-formats = Vectors formats

## The log (SH-5). $level is a level's name, $size a size, the counts numbers.

gui-log-description = leia's log records, from the level shown on, as they come. Choosing a level also sets the one leia logs at; the next start logs at INFO again.
gui-log-not-started = The log didn't start
gui-log-records = Records
gui-log-empty-title = No record at this level
gui-log-empty-body = Records show here as leia writes them. A more verbose level shows more.
gui-log-logs-at = leia logs at { $level }
gui-log-copy-all = Copy all
gui-log-copy-tip = The records shown, as leia.log has them
gui-log-source-leia = leia
gui-log-source-connection = Connection
gui-log-connection-description = What leia-gui saw of the leia it talks to: the ssh command, the connections made and ended, what ssh asked (never the answers), and every line of ssh's or the script's stderr. It is leia-gui's own, kept until it quits.
gui-log-connection-copy-tip = The records shown, as lines
gui-log-connection-empty-title = No record at this level
gui-log-connection-empty-body = Records show here as the connection goes. FINE shows ssh's debug lines, with Verbose ssh.
gui-log-dropped = { $count ->
    [one] the oldest { $count } record dropped
   *[other] the oldest { $count } records dropped
}
gui-log-copied-lines = { $count ->
    [one] Copied { $count } line
   *[other] Copied { $count } lines
}
gui-log-copied-of = Copied { $lines } of { $selected ->
    [one] { $selected } line
   *[other] { $selected } lines
}; Copy all copies every record
gui-log-copied-records = { $records ->
    [one] Copied { $records } record, { $size }
   *[other] Copied { $records } records, { $size }
}

## Remote mode (SH-11, ADR 0157): leia on another machine, over the system's ssh. $host is an ssh
## destination as typed, $seconds a number, $version a leia's version, $java a Java's, $command the
## command run on the host; ssh's own questions and lines stay English.

gui-remote-description = leia on another machine, over the system's ssh: leia-gui then shows that machine's indexes, paths and runtimes. One leia at a time: the local one stops once the remote one answers, and starts again on Disconnect.
gui-remote-destination = Destination
gui-remote-destination-hint = user@host
gui-remote-destination-help = A host name or an alias of ~/.ssh/config, with user@ before it where needed, or ssh://user@host:port for another port.
gui-remote-recent = Recent
gui-remote-recent-clear-tip = Forget recent hosts
gui-remote-recent-forget-tip = Forget this host
gui-remote-command = Command on the host
gui-remote-command-hint = leia
gui-remote-command-help = Run by the host's shell with --rpc appended: leia on its PATH, or the path of its script, such as ~/leia/leia, with leia's options, such as --server.
gui-remote-key = Key file (optional)
gui-remote-key-hint = ~/.ssh/id_ed25519
gui-remote-key-help = A private key on this machine, handed to ssh as -i and tried alone. Empty: ssh's own keys, its agent and ~/.ssh/config.
gui-remote-key-browse = Choose a key file
gui-remote-key-filter = all files
gui-remote-verbose = Verbose ssh (-v): its debug lines go to the log
gui-remote-connect = Connect
gui-remote-connecting = Connecting to { $host }… { $seconds } s
gui-remote-open-log = Open log
gui-remote-cancelled = Cancelled the connection to { $host }.
gui-remote-problem-empty = Name a host to connect to.
gui-remote-problem-space = A destination has no spaces.
gui-remote-problem-dash = A destination can't start with -.
gui-remote-problem-no-key = There's no such file on this machine.
gui-remote-failed = Couldn't connect to { $host }
gui-remote-ssh-status = ssh ended: { $status }
gui-remote-hint-no-ssh = ssh couldn't be started. Install OpenSSH's client, or name the program with --ssh or LEIA_GUI_SSH.
gui-remote-hint-host-key-changed = The host's key changed since ssh last saw it. Check with the host's admin that it should have, then remove the old key with { $command } and connect again.
gui-remote-hint-host-key-refused = The host's key wasn't trusted, so ssh didn't connect.
gui-remote-hint-denied = No key or password was accepted. Check the user, name your key file, add your key to the agent, or allow passwords on the host.
gui-remote-hint-unresolved = The host's name isn't known. Check it, or the alias in ~/.ssh/config.
gui-remote-hint-unreachable = The host can't be reached: check that it runs sshd, the port, and the network between.
gui-remote-hint-no-leia = The command wasn't found on the host. Name the path of leia's script there, such as ~/leia/leia.
gui-remote-hint-other = ssh's and leia's last lines say why. Verbose ssh puts more in the log.
gui-remote-connected = Connected to { $host }
gui-remote-runs = leia { $version } on Java { $java }, run as { $command }
gui-remote-since = Since { $since }
gui-remote-version-differs-title = Another version of leia
gui-remote-version-differs = The host runs leia { $version }, leia-gui is { $own }: what changed between them may not work. Install the same version on both.
gui-remote-disconnect = Disconnect
gui-remote-reconnect = Reconnect
gui-remote-badge = Remote · { $host }
gui-remote-badge-tip = leia runs on { $host }, over ssh
gui-remote-menu-connection = Connection…

## What ssh asks, as dialogs (SH-11). $host is the ssh destination; ssh's own question shows below.

gui-askpass-host-title = Trust this host?
gui-askpass-host-body = ssh doesn't know the key of { $host }. Compare its fingerprint with the host's own before trusting it: ssh keeps it for the next connections.
gui-askpass-trust = Trust and connect
gui-askpass-password-title = ssh asks for a password
gui-askpass-passphrase-title = ssh asks for a passphrase
gui-askpass-pin-title = ssh asks for a PIN
gui-askpass-question-title = ssh asks
gui-askpass-secret-body = For { $host }. It goes to ssh alone and isn't kept.
gui-askpass-answer = Connect
gui-askpass-show = Show
gui-askpass-hide = Hide
gui-askpass-confirm-title = ssh asks to confirm
gui-askpass-for-host = For { $host }.
gui-askpass-yes = Yes
gui-askpass-no = No
gui-askpass-notice-title = ssh waits

## The export dialog (XC-1 to XC-3). $key and $tab are keys' names, $error leia's words about the file.

gui-action-export = Export
gui-action-hide = Hide
gui-export-running = An export is running: its dialog is in the title bar's jobs ({ $key }).
gui-export-not-started = The export didn't start
gui-export-running-hint = Hide leaves it running in the title bar's jobs; Cancel stops it.
gui-export-file-example = A file on this machine
gui-export-pick = Export to
gui-export-overwrite-title = Overwrite it?
gui-export-overwrite-body = { $error }. Overwrite replaces it.
gui-export-overwrite = Overwrite
gui-export-file-hint = A path on this machine, never in an index's folder.
gui-export-to = Save on
gui-export-to-here = This computer
gui-export-to-host = { $host }
gui-export-here-file-hint = A path on this computer; a relative one is in your home folder.
gui-export-host-file-hint = A path on { $host }, never in an index's folder.
gui-export-fetching = Fetching { $done } of { $total } from { $host }
gui-export-here-done-terms =
    Exported { $terms ->
        [one] { $terms } term
       *[other] { $terms } terms
    } to { $path } on this computer
gui-export-here-done-document = Exported document { $doc } to { $path } on this computer
gui-export-here-cannot-write = { $path } can't be written: { $reason }
gui-export-here-cannot-fetch = The export can't be fetched from { $host }: { $reason }
gui-export-here-garbled = What { $host } handed over isn't the export: try again.
gui-export-here-no-folder = No such folder on this computer: { $path }
gui-export-here-is-folder = A folder, not a file: { $path }
gui-export-here-exists = File exists: { $path }
gui-export-copy-json = Copy JSON
gui-export-copy-json-tip = The same JSON, to the clipboard ({ $key })
gui-export-open-tip = To a file ({ $key })
gui-export-terms-body = Each term of the field on a line of its own, from the first on.
gui-export-document-body = Every stored value whole and its term vectors, with the field's structure.
gui-export-done = Exported.
gui-export-failed = The export failed.
gui-export-closed = The index was closed, which ended the export.
gui-export-job-terms = Exporting the terms of { $field }
gui-export-job-document = Exporting document { $doc }
gui-export-show = Show export
gui-export-delimiter = Delimiter
gui-export-format = Format
gui-export-format-hint = { common-export-format-luke.title }: the term and its document frequency. { common-export-format-full.title }: the total term frequency too, and whether the term is text or hex.
gui-export-indexed = Indexed terms and points
gui-export-rebuilds = Rebuilt from the postings and the points, which takes longer on a large index.
gui-export-no-rebuild = The runtime of this index can't rebuild them.

## The Converter (XC-4). $index is the index's name, $key a key's name.

gui-action-start-again = Start again
gui-action-stop = Stop
gui-action-back = Back
gui-convert-index-fallback = the open index
gui-convert-intro = A copy of { $index } in a newer Lucene, into a new, empty folder, written by the runtime chosen. The index itself is only read.
gui-convert-not-started = The Converter didn't start
gui-convert-closed = The index was closed, which ended this copy.
gui-convert-no-writer-message = No runtime can write a copy of this index
gui-convert-no-writer-title = No runtime can write a copy
gui-convert-no-writer-help = { $message }. Install the runtimes you need, then start again.
gui-convert-running-hint = Stop ({ $key }) stops the copy, and nothing of it is left. It goes on while other places are shown; closing the index stops it too.
gui-convert-written = The copy is written.
gui-convert-write-another = Write another
gui-convert-open-copy = Open copy
gui-convert-stopped = Stopped: nothing of the copy is left.
gui-convert-folder-example = A new or empty folder
gui-convert-pick = The copy's folder
gui-convert-folder-hint = A new or empty folder, outside every index folder.
gui-convert-write = Write copy
gui-convert-job = Writing the copy
gui-convert-job-with = Writing the copy with Lucene { $version }
gui-convert-job-starting = Starting the copy…
gui-convert-segments-keep = One for each, in order
gui-convert-segments-one = Merged into one
gui-convert-norms-copy = Copied
gui-convert-norms-recompute = Computed anew
gui-convert-norms-fixed = The target leaves no choice: they are copied.
gui-convert-plan = Plan
gui-convert-plan-failed = The plan failed
gui-convert-plan-errors = The copy can't be written
gui-convert-summary = { $segments } · norms { $norms }
gui-convert-summary-keep = segments kept
gui-convert-summary-one = one segment
gui-convert-dv = Doc values from terms
gui-convert-dv-hint = For the sorts that old Lucene ran on a field's terms: the copy derives its doc values from them once. Of several terms in a document, the last in term order is kept.
gui-convert-dv-nothing = No field without doc values has terms to derive them from.
gui-convert-dv-none = None
gui-convert-dv-write-as = Write as
gui-convert-dv-kind = { $kind ->
    [sorted] SORTED
    [int] NUMERIC, int
    [long] NUMERIC, long
    [float] NUMERIC, float
   *[double] NUMERIC, double
}
gui-convert-dv-terms = { $encoding ->
    [trie_int] Trie ints
    [trie_long] Trie longs
   *[text] Text
}{ $values ->
    [single] , one per doc
    [several] , several per doc
   *[other] { "" }
}

## The check (CH-1 to CH-3). $key is a key's name.

gui-check-description = Lucene's CheckIndex reports what is broken; it writes nothing, and works without a reader.
gui-check-col-target = Index or segment
gui-check-list-again-tip = List the indexes and the segments of their latest commits again
gui-check-not-started = The check didn't start
gui-check-list-failed = The segments can't be listed
gui-check-output = Output
gui-check-empty-title = No check yet
gui-check-empty-body = Its report shows here as it comes, and follows its end until you scroll up.
gui-check-no-levels = This Lucene's CheckIndex has no levels
gui-check-one-thread = This Lucene's CheckIndex runs on one thread
gui-check-clear-marks = Clear marks
gui-check-mark-all = Mark all
gui-check-marked = Check marked
gui-check-all = Check all
gui-check-marked-tip = Check the marked indexes and segments ({ $enter })
gui-check-all-tip = Check every index ({ $enter }); { $space } marks a row to check it alone
gui-check-level-of = level { $level }
gui-check-skipped = { $text } · skipped when opened
gui-check-mark-none = Mark to check it alone
gui-check-mark-some = Some of its segments are marked
gui-check-mark-all-marked = Marked

## The commits (CO-1 to CO-3). $file is a segments_N, $segment a segment's name; generations,
## versions and document ids are data.

gui-commits-description = The commits of the index and their segments.
gui-commits-read-again-tip = Read the commits of this index directory again
gui-commits-not-started = The commits didn't start
gui-commits-list-failed = The commits can't be listed
gui-commits-none-title = No commits
gui-commits-none-body = This index directory has no segments_N file.
gui-commits-index-directories = { $count ->
    [one] { $count } index directory
   *[other] { $count } index directories
}
gui-commits-no-reader = without a reader
gui-commits-file-opened = { $file } opened
gui-commits-opened-commit = The opened commit
gui-commits-badge-opened = opened
gui-commits-no-segments-title = No segments
gui-commits-no-segments-body = This commit can't be read: the details say why.
gui-commits-bar-tip = { $name } · { $size } · { $deleted } of { $docs } deleted
gui-commits-merge-summary = { $count ->
        [one] { $count } merge hint
       *[other] { $count } merge hints
    }
gui-commits-merge-summary-tip = What the segments suggest, in the commit's details
gui-commits-segments-span = { $count } · documents 0–{ $last }
gui-commits-the-commit = Commit
gui-commits-cannot-read = { $file } can't be read
gui-commits-docs-deleted = { $docs } · { $deleted } deleted
gui-commits-reader-opened = the opened commit
gui-commits-reader-not-opened = not the opened commit: its documents aren't on the other screens
gui-commits-files = Files
gui-commits-lucene-codec-min = Lucene { $version } (parts from { $min }) · codec { $codec }
gui-commits-documents-of = Documents of { $segment }
gui-commits-compound = Compound
gui-commits-blocks = Blocks
gui-commits-generations = Generations
gui-commits-generations-value = deletes { $deletes } · field infos { $field-infos } · doc values { $doc-values }
gui-commits-overlays = Overlays
gui-commits-id = Id
gui-commits-files-size-unknown = { $count } · size unknown

## The overview (OV-1 to OV-4). $field is a field's name, $term a term, the counts numbers; a
## generation and a version are data.

gui-action-export-dialog = Export…
gui-overview-count = Count
gui-overview-count-all = Count all
gui-overview-all-counted = Every field with postings is counted.
gui-overview-no-count = This index's runtime doesn't count terms.
gui-overview-scanning-stored-now = The stored fields are being scanned.
gui-overview-no-stored-scan = This index's runtime doesn't scan stored fields.
gui-overview-top = Top
gui-overview-fewer = Fewer top terms
gui-overview-more = More top terms
gui-overview-not-started = The overview didn't start
gui-overview-scanning-stored = Scanning the stored fields
gui-overview-docs-of = { $done } of { $count ->
    [one] { $count } document
   *[other] { $count } documents
}
gui-overview-scan-failed = Scanning the stored fields failed
gui-overview-scan-failed-body = The scan failed.
gui-overview-scan-again = Scan again
gui-overview-points-vector = Points, vector
gui-overview-a-field = a field
gui-overview-queued-count = { $count } queued
gui-overview-counting-of = Counting the terms of { $field }
gui-overview-subtitle = { $path } · { $directory } · read by Lucene { $runtime }
gui-overview-subtitle-server = { $path } · { $directory } · read by Lucene { $runtime } of { $server }
gui-overview-deleted-of = { $deleted } deleted · { $count } in all
gui-overview-deleted-indexes = { $deleted } deleted · { $indexes }
gui-overview-merged = fully merged · { $file }
gui-overview-generation = { $file } · generation { $generation }
gui-overview-in-commits = { $count ->
    [one] in { $count } commit
   *[other] in { $count } commits
}
gui-overview-schema-differs = { $count ->
    [one] { $count } field differs across segments
   *[other] { $count } fields differ across segments
}
gui-overview-schema-index = The index's segments differ
gui-overview-schema-failed = The schema across segments couldn't be checked
gui-overview-schema = Schema across segments
gui-overview-schema-mark = Its schema differs across segments
gui-overview-created-by = created by { $major }
gui-overview-oldest-segment = oldest segment { $version }
gui-overview-fields-with-postings = { $count ->
    [one] in { $count } field with postings
   *[other] in { $count } fields with postings
}
gui-overview-count-to-know = Count all to know
gui-overview-skipped = { $path } was skipped
gui-overview-stored-of = stored fields of { $segments } segments, { $cached } from the cache
gui-overview-no-field-title = No field selected
gui-overview-no-field-body = Select a field to see it in full and its top terms.
gui-overview-count-terms = Count terms
gui-overview-no-terms = No terms
gui-overview-no-postings = { $field } has no postings, so it has no terms.
gui-overview-count-failed = Counting failed
gui-overview-count-again = Count again
gui-overview-count-body = Counting the terms of { $field } reads its postings and keeps the { $n } most frequent. { $key } on the field counts it too.
gui-overview-not-counted = Not counted yet
gui-overview-queued = Queued
gui-overview-queued-body = { $field } is counted once the fields before it are.
gui-overview-counting = Counting
gui-overview-counting-body = { $count ->
    [one] { $count } term so far. The fields queued behind it are counted one at a time.
   *[other] { $count } terms so far. The fields queued behind it are counted one at a time.
}
gui-overview-export-tip = The terms of { $field } to a file
gui-overview-analyze-for = Analyze for { $field }
gui-overview-analyze-tip = A text analyzed with this field's analyzer, on the analysis
gui-overview-not-indexed = { $field } isn't indexed: it has no analyzer.
gui-overview-storing = Documents storing { $field }
gui-overview-stored-in-none = The stored fields scan found { $field } in no document.
gui-overview-no-stored-filter = This index's runtime can't filter the documents by a stored field.
gui-overview-storing-tip = The documents with a value stored in it, on the documents
gui-overview-on-terms = { $kind } of { $field } on the terms
gui-overview-no-document = no document
gui-overview-stored-in = Stored in
gui-overview-top-of = Top { $shown } of { $count ->
    [one] { $count } term
   *[other] { $count } terms
}
gui-overview-count-top = Count top { $n }
gui-overview-search-tip = The documents with “{ $term }” in { $field }
gui-overview-no-live = No live document has a term in { $field }.

## The terms screen's kinds of row, which the overview's hand-off names too

gui-terms-point-tree = Point tree

## The terms (TE-1 to TE-7). $term is a term, $field a field's name; a document's id is a number the
## language groups, an ordinal, a level and a segment's number are data.

gui-terms-description = The terms, points, graphs and doc values of the fields.
gui-terms-not-started = The terms didn't start
gui-terms-fields-with = { $count ->
    [one] { $count } field with postings, points, vectors or doc values
   *[other] { $count } fields with postings, points, vectors or doc values
}
gui-terms-no-fields-title = No field has postings, points, vectors or doc values
gui-terms-no-fields-body = This index stores values only: its documents and commits show what it holds.
gui-terms-search-tip = The documents with “{ $term }” in { $field }, on the search
gui-terms-open-document = Open document { $doc }
gui-terms-open-document-tip = On the documents ({ $key })
gui-terms-with-positions = with the positions of “{ $term }”
gui-terms-of = { $shown } of { $count }
gui-terms-of-loaded-more = { $shown } of { $count } loaded, more below
gui-terms-filter-fields = Filter fields…
gui-terms-no-match-title = No field matches
gui-terms-no-match-body = No field's name has what the filter says.
gui-terms-no-field-body = Select a field to see its terms, points, graphs or doc values.
gui-terms-seek = Seek a term…
gui-terms-come-once-selected = Its terms come once it is selected.
gui-terms-read-failed = Reading the terms failed
gui-terms-none-from = No term of { $field } sorts at or after “{ $term }”.
gui-terms-loaded-more = { $count } loaded, more below
gui-terms-from = { $count } around “{ $term }”
gui-terms-from-sought = { $count } around the term sought
gui-terms-postings-body = The documents of the selected term.
gui-terms-documents-filter = The documents' filter
gui-terms-only-tip = Only the postings the filter matches ({ $key })
gui-terms-only = Only these
gui-terms-no-term = No term selected
gui-terms-no-term-body = Select a term to see its documents.
gui-terms-postings-failed = Reading the postings failed
gui-terms-in-filter = in the filter
gui-terms-document-at = Document { $doc }
gui-terms-column-cell = Cell
gui-terms-tree-sub = { $dimensions }d × { $bytes } B · { $points } in { $docs } · { $segments }
gui-terms-shown-as = Shown as
gui-terms-no-tree = No point tree
gui-terms-cells-come = Its cells come once it is selected.
gui-terms-tree-failed = Reading the point tree failed
gui-terms-tree-hint = { $key } opens a cell, or a leaf's points
gui-terms-leaf-body = The points of a leaf cell.
gui-terms-no-leaf = No leaf open
gui-terms-no-leaf-body = { $key } on a leaf cell shows its points, with their documents.
gui-terms-segment = segment { $segment }
gui-terms-leaf-of = Leaf of { $segment }
gui-terms-leaf-sub = { $points } · cell { $cell }
gui-terms-points-of = { $shown } of { $count ->
    [one] { $count } point
   *[other] { $count } points
}
gui-terms-cut-short = cut short
gui-terms-column-graph = Graph
gui-terms-graph-sub = { $dimensions } dimensions · { $encoding } · { $similarity }
gui-terms-no-graphs = No graphs
gui-terms-no-graphs-runtime = This index's runtime doesn't read HNSW graphs.
gui-terms-graphs-come = Its graphs come once it is selected.
gui-terms-graphs-failed = Reading the graphs failed
gui-terms-graph-hint = { $key } expands a segment or level, or shows a node
gui-terms-node-doc = { $ord } → doc { $doc }
gui-terms-entry-node = entry { $node }
gui-terms-level = Level { $level }
gui-terms-more = { $count } more
gui-terms-neighbours-body = A node's neighbours, level by level.
gui-terms-node-failed = Reading the node failed
gui-terms-no-node = No node shown
gui-terms-no-node-body = { $key } on a node, or on a segment's entry, shows its neighbours with their scores.
gui-terms-on-level = on level { $level } only
gui-terms-on-levels = on { $count } levels
gui-terms-node-title = Node { $ord } · document { $doc }
gui-terms-walk-back = Previous node on the walk ({ $key })
gui-terms-walk-first = The walk's first node
gui-terms-walk = Walk
gui-terms-walk-hint = { $key } walks on to the selected neighbour

## A field's doc values as a whole (TE-8 to TE-10, ADR 0167). $field is a field's name, $value a
## doc value, $type a doc values type; the counts are numbers the language groups.

gui-terms-dv-sub = Doc values · { $type }
gui-terms-dv-seek = Seek a value…
gui-terms-dv-no-values = No values
gui-terms-dv-come-once-selected = Its values come once it is selected.
gui-terms-dv-unlisted-title = Values with the count
gui-terms-dv-unlisted-body = Only sorted doc values list their values in order. Count reads every document's.
gui-terms-dv-search-tip = The documents with “{ $value }” in { $field }'s doc values, on the search ({ $key })
gui-terms-dv-read-failed = Reading the doc values failed
gui-terms-dv-none-from = No value of { $field } sorts at or after “{ $value }”.
gui-terms-dv-none = { $field } has no doc values in a live document.
gui-terms-dv-count-values = { $count ->
    [one] { $count } value
   *[other] { $count } values
}
gui-terms-dv-whole = As a whole
gui-terms-dv-whole-body = Read once asked for, over every document.
gui-terms-dv-count = Count
gui-terms-dv-count-body = Counts the documents with a value, the values and the most frequent ones.
gui-terms-dv-counting = Counting the doc values
gui-terms-dv-docs-read = { $count ->
    [one] { $count } document read
   *[other] { $count } documents read
}
gui-terms-dv-count-failed = Counting failed
gui-terms-dv-documents = Documents with a value
gui-terms-dv-several = with several
gui-terms-dv-values = Values
gui-terms-dv-distinct = Distinct values
gui-terms-dv-at-least = at least { $count }
gui-terms-dv-min = Smallest
gui-terms-dv-max = Largest
gui-terms-dv-lengths = Bytes per value
gui-terms-dv-length-range = { $shortest } to { $longest }
gui-terms-dv-top = Most frequent
gui-terms-dv-against = Against the terms
gui-terms-dv-compare = Compare
gui-terms-dv-compare-again = Compare again
gui-terms-dv-compare-body = Walks the values and the field's terms side by side: which are in both, which in one only.
gui-terms-dv-comparing = Comparing with the terms
gui-terms-dv-values-read = { $count ->
    [one] { $count } value read
   *[other] { $count } values read
}
gui-terms-dv-compare-failed = Comparing failed
gui-terms-dv-both = In both
gui-terms-dv-only-doc-values = Only in the doc values
gui-terms-dv-only-terms = Only in the terms
gui-terms-dv-first-doc-values = First only in the doc values
gui-terms-dv-first-terms = First only in the terms

## The documents (DO-1 to DO-8). $doc and $norm as data, the counts and $last numbers.

gui-action-previous = Previous
gui-action-next = Next
gui-documents-description = A document's fields and values.
gui-documents-not-started = The documents didn't start
gui-documents-no-reading = This index's runtime doesn't read documents.
gui-documents-none-shown = No document is shown.
gui-documents-none-title = No documents
gui-documents-none-body = This index has no documents: its commits show what it holds.
gui-documents-cannot-read = Document { $doc } can't be read
gui-documents-in-segment = segment { $segment }, { $doc } of 0–{ $last }
gui-documents-in-segment-pinned = segment { $segment } pinned, { $doc } of 0–{ $last }
gui-documents-before = Previous document ({ $key })
gui-documents-next = Next document ({ $key })
gui-documents-filter-before = Previous filter match ({ $key })
gui-documents-filter-next = Next filter match ({ $key })
gui-documents-go-to = Go to
gui-documents-go-to-tip = A document by its number ({ $key })
gui-documents-segment-before = Previous segment ({ $key })
gui-documents-segment-next = Next segment ({ $key })
gui-documents-pin = Pin the segment: the steps stay in it ({ $key })
gui-documents-unpin = Unpin the segment: the steps leave it again ({ $key })
gui-documents-matches-failed = can't find the matches
gui-documents-matches-in = { $count ->
    [one] matches in { $count } field
   *[other] matches in { $count } fields
}
gui-documents-no-matches = without matches to mark
gui-documents-search-hit = Search hit
gui-documents-hit = document { $index } of { $count } with the term
gui-documents-hit-other = the term's document { $index } of { $count } is { $doc }; this is another
gui-documents-building = building…
gui-documents-filter-steps = { $previous } and { $next } step through its matches
gui-documents-doc-values-as = Doc values as
gui-documents-hide-empty = Hide empty
gui-documents-hide-empty-tip = Hide the fields the document has nothing in ({ $key })
gui-documents-seek = Seek a field…
gui-documents-seek-tip = Selects the first field from what is typed on ({ $key })
gui-documents-empty-hidden = { $fields }, the empty hidden
gui-documents-empty-count = { $fields } · { $count } empty
gui-documents-more = { $text } (+{ $count } more)
gui-documents-dv = dv: { $values }
gui-documents-norm-length = { $norm } → length { $low }
gui-documents-norm-lengths = { $norm } → length { $low }–{ $high }
gui-documents-at-boost = at boost 1
gui-documents-no-field-body = Select a field to see what the document has in it.
gui-documents-vector-length = { $dimensions }d, length { $length }
gui-documents-graph-node = Graph node
gui-documents-search-values = Search these doc values
gui-documents-like = Documents like this one
gui-documents-explain = Explain for the search
gui-documents-search-first = Search first: the document is explained for the search shown
gui-documents-analyze = Analyze this value
gui-documents-commit-of = Commit of segment { $segment }
gui-documents-nearest = Documents nearest to this vector
gui-documents-cannot-find = Can't find them: { $error }
gui-documents-matches-detail = { $count } in { $values } · offsets from { $source }
gui-documents-first-only = the first ones only
gui-documents-term = Term “{ $term }”
gui-documents-positions-failed = Can't read the positions: { $error }
gui-documents-no-positions = No positions indexed.
gui-documents-cut = cut, { $size } in all
gui-documents-view-tip = The value whole, as text, hex, JSON or items ({ $key })
gui-documents-no-view = This index's runtime can't read a value whole.
gui-documents-load = Load
gui-documents-load-tip = Its terms, with their positions ({ $key })
gui-documents-no-term-vectors = This index's runtime can't read term vectors.
gui-documents-term-vector-failed = Can't read the term vector
gui-documents-rebuild-terms = Rebuilds the terms it was indexed with ({ $key })
gui-documents-rebuild-points = Rebuilds the points it was indexed with ({ $key })
gui-documents-rebuild-terms-points = Rebuilds the terms and points it was indexed with ({ $key })
gui-documents-rebuilding = Rebuilding { $field }
gui-documents-rebuild-failed = The rebuild failed
gui-documents-again = Again
gui-documents-position-order = In position order

## The value viewer (DO-3). $why is what is wrong, $escapes the escapes' own spelling.

gui-viewer-doc-value = { $kind } doc value
gui-viewer-float32-vector = float32 vector
gui-viewer-byte-vector = byte vector
gui-viewer-text = Text
gui-viewer-hex = Hex
gui-viewer-copied-text = text
gui-viewer-copied-hex = hex
gui-viewer-copied-items = items
gui-viewer-items-wrong = Items: { $why }
gui-viewer-key-value-wrong = Key/value: { $why }
gui-viewer-escape-end = a \ at the end needs a character after it.
gui-viewer-escape-hex = \x takes two hex digits from 00 to 7f.
gui-viewer-escape-unicode = \u takes a character code in hex in braces, such as \u{ "{" }1f{ "}" }.
gui-viewer-escape-unknown = unknown escape \{ $char }; \\ is a backslash.
gui-viewer-cut-failed = Cut; can't fetch it whole: { $error }
gui-viewer-cut-fetching = Cut at { $at } of { $size }; fetching it whole…
gui-viewer-match = Match { $index } of { $count }
gui-viewer-text-shows = Text shows them
gui-viewer-not-copied = Not copied: the whole value isn't in.
gui-viewer-copied = Copied { $size } as { $as }.
gui-viewer-copied-selection = Copied { $size } of the selection.
gui-viewer-detail = document { $doc } · { $kind } · { $size }
gui-viewer-cut = cut
gui-viewer-copy-tip = Copy the value as it is shown ({ $key })
gui-viewer-delimiters = Delimiters
gui-viewer-delimiters-body = Where the value splits into items, and an item into its key and value. Escapes: { $escapes }
gui-viewer-value-of = value { $index } of { $count }
gui-viewer-next = Next value ({ $key })
gui-viewer-previous = Previous value ({ $key })
gui-viewer-detail-nothing = document { $doc }
gui-viewer-nothing-title = Nothing in { $field }
gui-viewer-nothing-body = Document { $doc } has no value in this field. { $before } and { $next } step on through the documents.
gui-viewer-pinned = segment { $segment } pinned

## The analysis (AN-1 to AN-6). $step is a component's name, $why leia's words.

gui-count-tokens = { $count ->
    [one] { $count } token
   *[other] { $count } tokens
}
gui-analysis-description = What an analyzer makes of a text, step by step.
gui-analysis-not-started = The analysis didn't start
gui-analysis-no-analysis-body = Install a runtime to analyze: the standard analyzer and the components come with it.
gui-analysis-no-reason = for no reason given
gui-analysis-list-failed = Can't list the components
gui-analysis-cannot-analyze = Can't analyze
gui-analysis-empty-title = Analyze a text
gui-analysis-empty-body = Type a text and Analyze: each step of the analyzer, with the tokens it made.
gui-analysis-for = For
gui-analysis-any-field = Any field
gui-analysis-no-fields = No index open, or one without a reader: any field
gui-analysis-auto-unsupported = Auto stop words: { $why }
gui-analysis-stop-words-tip = The terms of most documents, as stop words
gui-analysis-analyzer-tip = Edit the analyzer and try it
gui-analysis-components-loading = The components are still loading
gui-analysis-drop = Drop
gui-analysis-drop-tip = Drop the field's own analyzer: it has the default one again
gui-analysis-text-example = A text to analyze, such as The Quick Brown Foxes
gui-analysis-stale = not analyzed yet
gui-analysis-analyze = Analyze
gui-analysis-analyze-tip = Analyze text ({ $key })
gui-analysis-subtitle = { $name } · the search analyzes its queries with this analysis
gui-analysis-subtitle-no-index = No index open: any field, the default analyzer; the search will analyze with it
gui-analysis-own = its own
gui-analysis-default = the default
gui-analysis-step-text-tip = The text after this char filter ({ $keys })
gui-analysis-step-tokens-tip = The tokens after this step ({ $keys })
gui-analysis-text-after-detail = a char filter changes the text, before any token
gui-analysis-first-only = the first only
gui-analysis-stacked = { $count } stacked
gui-analysis-tokens-after = Tokens after { $step }
gui-analysis-no-tokens = No tokens
gui-analysis-no-token-left = { $step } left no token of the text.
gui-analysis-stacked-on = stacked on the token before it
gui-analysis-position = position { $position }
gui-analysis-attr-position = position
gui-analysis-attr-increment = increment
gui-analysis-attr-length = length
gui-analysis-attr-offsets = offsets
gui-analysis-attr-type = type

## The auto stop words dialog (AN-5)

gui-stop-words-percentage = Enter a percentage from 0 to 100.
gui-stop-words-number = Enter a number of documents, 0 or more.
gui-stop-words-finding = Finding the stop words
gui-stop-words-scanned = { $count ->
    [one] { $count } term scanned
   *[other] { $count } terms scanned
}
gui-stop-words-find = Find
gui-stop-words-body = Terms in more documents than the threshold, as Lucene's QueryAutoStopWordAnalyzer finds them; the analysis leaves them out.
gui-stop-words-more-than = More than
gui-stop-words-documents = documents
gui-stop-words-none-chosen = none chosen: every indexed field
gui-stop-words-none = None
gui-stop-words-all = All
gui-stop-words-found = Found
gui-stop-words-found-summary = { $words } in { $fields } · more than { $max } documents
gui-stop-words-clear-tip = Analyze without them

## The analyzer's dialog (AN-2, AN-3). $target is a field's name or the default analyzer, $name a
## component, $what a number's meaning; $min and $max are data.

gui-analyzer-add-char-filter = + Char filter
gui-analyzer-add-token-filter = + Token filter
gui-analyzer-the-default = the default analyzer
gui-analyzer-the-token-length = Token length
gui-analyzer-the-smallest-shingle = Smallest shingle
gui-analyzer-the-largest-shingle = Largest shingle
gui-analyzer-shingle-order = The smallest shingle can't be larger than the largest.
gui-analyzer-the-token-limit = Token limit
gui-analyzer-at-least = { $what }: enter a whole number of at least { $min }.
gui-analyzer-from-to = { $what }: enter a whole number from { $min } to { $max }.
gui-analyzer-try = Try
gui-analyzer-try-tip = Analyze with it; leia keeps it if it can ({ $key })
gui-analyzer-trying = Trying…
gui-analyzer-for = For { $target }; the search analyzes its queries with it too.
gui-analyzer-standard = Standard
gui-analyzer-preset = Preset
gui-analyzer-custom = Custom
gui-analyzer-words-required = words, - or @file; this one needs some
gui-analyzer-words-note = words, - for none, or @file
gui-analyzer-kept = kept as they are
gui-analyzer-longest = the longest token
gui-analyzer-default-255 = default: 255
gui-analyzer-overrides-note = word=stem, - or @file
gui-analyzer-lacks-token-length = token length
gui-analyzer-lacks-stem-override = stem override
gui-analyzer-lacks-japanese = Japanese
gui-analyzer-lacks-korean = Korean
gui-analyzer-lacks-collation = collation
gui-analyzer-takes-no = { $name } takes no { $what }.
gui-analyzer-or = { $first } or { $last }
gui-analyzer-locale-note = a BCP 47 tag, such as de-u-co-phonebk
gui-analyzer-collators-own = the collator's own
gui-analyzer-compounds = Compounds
gui-analyzer-as-unigrams = as unigrams
gui-analyzer-completion = Completion
gui-analyzer-before-tokenizer = before the tokenizer
gui-analyzer-exactly-one = exactly one
gui-analyzer-in-order = in order
gui-analyzer-config-folder = Config folder
gui-analyzer-config-folder-note = for files the parameters name
gui-analyzer-config-folder-none = none: resources from the classpath
gui-analyzer-remove = Remove { $name }
gui-analyzer-param-name = name
gui-analyzer-param-value = value
gui-analyzer-add-param = + Parameter
gui-analyzer-later = Later in the chain
gui-analyzer-earlier = Earlier in the chain
gui-analyzer-off = off
gui-analyzer-shingle-summary = { $min }–{ $max } · unigrams { $unigrams }
gui-analyzer-tokens-per-shingle = tokens per shingle
gui-analyzer-to = to
gui-analyzer-separator = Separator
gui-analyzer-unigrams = Unigrams
gui-analyzer-always = always
gui-analyzer-never = never
gui-analyzer-without-shingles = without shingles
gui-analyzer-filler = Filler
gui-analyzer-filler-note = for a removed token
gui-analyzer-tokens = tokens
gui-analyzer-at-most = At most
gui-analyzer-consume-all = Consume all
gui-analyzer-consume-all-note = read the rest of the stream
gui-analyzer-standard-note = Lucene's StandardAnalyzer: the standard tokenizer, then lowercase. A preset is one of Lucene's analyzers, such as EnglishAnalyzer; a custom analyzer is a chain of your own.
gui-analyzer-on-off = { $what } on or off
gui-analyzer-a-file = a file
gui-analyzer-filter = filter
gui-analyzer-narrow = { $shown } of { $count }; type to narrow them
gui-analyzer-no-match = No match; { $key } takes { $typed } as it is

## The search (SE-1 to SE-13). $example is query syntax, which no language changes; $query, $field,
## $pattern and a document's number as data.

gui-search-mode-classic = Classic
gui-search-mode-standard = Standard
gui-search-mode-knn = Nearest vectors
gui-search-mode-like = More like document
gui-search-mode-like-text = More like text
gui-search-mode-regex = Regex over stored values
gui-search-hint-classic = A query: { $example }
gui-search-hint-standard = A query, points too: { $example }
gui-search-hint-term = One term, as it is: nothing is analyzed or split
gui-search-hint-doc-values = A value, several, a range or a prefix: { $example }
gui-search-hint-knn = A document id, or a vector in brackets: { $example }
gui-search-hint-like = A document id
gui-search-hint-like-text = A text to find documents like
gui-search-hint-regex = A Java regular expression: { $example }
gui-search-help-classic = Classic syntax: { $example }. The field chosen is the default one.
gui-search-help-standard = The classic syntax, plus the point fields: { $example }. A point field needs the type of its values, which the parser sets.
gui-search-help-term = One term of the field, as it is: nothing is analyzed or split.
gui-search-help-doc-values = One value, several, a range or a prefix: { $example }. A document matches if any of its values does; every value of the field is read.
gui-search-help-knn = The documents whose vectors are nearest to a target: a document's id takes its vector, a vector in brackets has the field's dimension. k is how many the graph finds; Exact scores every document instead. Check recall compares the two.
gui-search-help-like = Documents like one: its terms come from each field's term vector, or else its stored text, analyzed with the analysis screen's analyzer. The settings choose the fields and the limits.
gui-search-help-like-text = Documents like a text: each chosen field analyzes it with the analysis screen's analyzer, and the best terms of all fields make the query.
gui-search-help-regex = Found anywhere in each stored text value, and in each binary value that is UTF-8: { $example }. Every document is read; { $key } stops the scan.
gui-search-highlights-field = The field's terms
gui-search-highlights-any = Any field's terms
gui-search-highlights-off = Off
gui-search-description = A query in one of the index's modes, and its hits.
gui-search-not-started = The search didn't start
gui-search-exact = Exact
gui-search-knn-filter = A filter in classic syntax, optional: { $example }
gui-search-check-recall = Check recall
gui-search-check-recall-tip = How many of the exact k nearest the graph finds: for the line's target, or with a blank line for 100 documents ({ $key })
gui-search-parser = Parser
gui-search-parser-filter = How the filter is read, in classic syntax.
gui-search-parser-line = How the query line is read.
gui-search-like-body = The fields the terms come from, and which of them count.
gui-search-scoring-body = How the hits are scored, and in what order.
gui-search-fields-scan = Fields to scan
gui-search-fields-scan-body = The stored fields the regex is looked for in.
gui-search-fields-per-hit-body = What a hit shows when nothing of it is highlighted.
gui-search-all-fields = All fields
gui-search-fields-per-hit-count = { $count ->
    [one] { $count } field per hit
   *[other] { $count } fields per hit
}
gui-search-default-field = Default field
gui-search-analyzed-with = analyzed with { $analyzer }
gui-search-ignore-case = Ignore case
gui-search-deleted-too = Deleted too
gui-search-exact-count = Exact count
gui-search-highlights = Highlights
gui-search-fetching = Fetching more hits
gui-search-searching = Searching
gui-search-docs-searched = { $count ->
    [one] { $count } document searched
   *[other] { $count } documents searched
}
gui-search-scanning = Scanning the stored values
gui-search-scan-progress = { $done } of { $count } documents · { $values } values
gui-search-empty-title = Search the index
gui-search-failed = The search failed
gui-search-no-match = No document matches
gui-search-no-match-body = { $query }: { $total } in { $ms } ms.
gui-search-first = the first { $count }
gui-search-fetched-more = { $count } fetched, more at the end
gui-search-cannot-read-more = can't read more: { $error }
gui-search-all-fetched = all fetched
gui-search-scan-empty = Scan the stored values
gui-search-scan-failed = The scan failed
gui-search-no-value = No value matches
gui-search-no-value-body = { $pattern } in { $count ->
    [one] { $count } document.
   *[other] { $count } documents.
}
gui-search-scan-done = { $values } values in { $docs } documents in { $ms } ms
gui-search-values-so-far = { $count } values so far
gui-search-all-read = every document read
gui-search-recall-failed = The recall check failed
gui-search-nothing-missed = Nothing missed
gui-search-column-target = Target
gui-search-recall-worst = Worst first; { $key } searches a target's nearest
gui-search-recall-missed = Missed by the approximate search; { $key } opens one
gui-search-hit = hit { $rank } of { $count } · score { $score }
gui-search-view-matches = View matches
gui-search-view-passage-tip = The value of the first passage whole, with every match marked ({ $key })
gui-search-view-value-tip = The value whole, with every match marked ({ $key })
gui-search-only-highlighted = Only a highlighted hit has matches to view.
gui-search-explain-tip = How the hit's score is computed ({ $key })
gui-search-pin-tip = Pin this explanation to compare another hit's with it ({ $key })
gui-search-unpin-tip = Unpin the explanation ({ $key })
gui-search-pinned = pinned
gui-search-pinned-tip = The pinned explanation's document
gui-search-pinned-hint = Pinned. Explain another hit ({ $key }) to compare it with this one.
gui-search-pinned-strip = Doc { $doc } pinned · { $key } explains this hit to compare
gui-search-compare-title = Compared with Doc { $doc }
gui-search-compare-doc = Doc { $doc }
gui-search-compare-clause = Clause
gui-search-compare-pinned = Pinned · Doc { $doc }
gui-search-compare-shown = Shown · Doc { $doc }
gui-search-explain-doc = Explain doc…
gui-search-explain-doc-tip = How any document scores for the search, or why it doesn't match ({ $key })
gui-search-explain-doc-first = Search first
gui-search-explain-doc-title = Explain a document
gui-search-explain-doc-body = A document's score for the search shown, or why it isn't a hit.
gui-search-explain-doc-range = A document from 0 to { $last }
gui-search-explain-doc-head = Document { $doc }
## The links of a hint why a document doesn't match (ADR 0162).
gui-search-why-terms = Terms
gui-search-why-terms-tip = { $term } in { $field } on the terms, beside its neighbours
gui-search-why-document = Document
gui-search-why-document-tip = { $field } of doc { $doc } on the documents
gui-search-matches = matches
gui-search-matches-not = no match
gui-search-explanation = Explanation
gui-search-expand-all = Expand all
gui-search-collapse-all = Collapse all
gui-search-explain-fold-tip = Fold this part
gui-search-explain-unfold-tip = Show the parts it is computed from
gui-search-explain-folded = { $count ->
    [one] 1 part
   *[other] { $count } parts
}
gui-search-cannot-view = Can't view the matches: { $error }
gui-search-finding-matches = Finding every match in { $field }[{ $index }]…
gui-search-of-document = of document { $doc }, best first
gui-search-of-text = of the text, best first
gui-search-sort = Sort
gui-search-open-tip = The document, with the hit's matches ({ $key })
gui-search-values-as-filter = The values as the documents' filter
gui-search-hits-as-filter = The hits as the documents' filter
gui-search-no-filter = This index's runtime can't filter the documents.
gui-search-filter-deleted = The same, the deleted documents too
gui-search-documents-like = Documents like { $doc }
gui-search-no-like = This index's runtime has no More-Like-This.
gui-search-documents-nearest = Documents nearest to { $doc }
gui-search-match = Match
gui-search-read = Read
gui-search-matched = Matched
gui-search-took = Took
gui-search-ms = { $ms } ms
gui-search-timed-out = Timed out
gui-search-too-slow = { $count ->
    [one] { $count } value, too slow to match
   *[other] { $count } values, too slow to match
}
gui-search-all = all
gui-search-recall-sample = k { $k } · { $count } targets
gui-search-recall-line = k { $k } · the line's target
gui-search-recall-check = Recall check
gui-search-targets-of = { $done } of { $count } targets
gui-search-recall-stopped = Stopped.
gui-search-missed = { $count ->
    [0] none of the exact nearest missed
    [one] { $count } of the exact nearest missed
   *[other] { $count } of the exact nearest missed
}
gui-search-drift = Score drift
gui-search-drift-value = { $mean } mean, { $most } most
gui-search-recall-note = It compares the approximate search, through the graph, with the exact one, which scores every document.

## The search's settings (SE-2 to SE-4, SE-7)

gui-search-column-missing = Missing
gui-search-form-year = Year
gui-search-form-month = Month
gui-search-form-day = Day
gui-search-form-hour = Hour
gui-search-form-minute = Minute
gui-search-form-second = Second
gui-search-form-millisecond = Millisecond
gui-search-form-fuzzy-edits = Fuzzy edits
gui-search-form-fuzzy-prefix = Fuzzy prefix
gui-search-form-phrases = Phrases from terms
gui-search-form-date-resolution = Date resolution
gui-search-form-locale-zone = Locale, time zone
gui-search-form-remove = Remove
gui-search-form-fields-own = A field's own
gui-search-form-add-field = Add a field
gui-search-form-point-fields = The point fields, read as the type of their values:
gui-search-form-point-bytes = { $field } · { $bytes } bytes
gui-search-form-guessed = Guessed
gui-search-form-max-doc-freq = Max doc freq (0: none)
gui-search-form-word-length = Word length (0: any)
gui-search-form-min = Min
gui-search-form-max = Max
gui-search-form-middle-min = Middle min
gui-search-form-middle-max = Middle max
gui-search-form-missing-default = Lucene's
gui-search-form-first = First
gui-search-form-last = Last
gui-search-form-add-level = Add a level
gui-search-form-sort-note = Two levels at most; without one, the hits come by score. A field sorts by its doc values.
gui-search-form-reversed = Reversed
gui-search-form-read-as = Read as

## The counts after "in", which German writes in another case

gui-count-fields-in = { $count ->
    [one] { $count } field
   *[other] { $count } fields
}
gui-count-documents-in = { $count ->
    [one] { $count } document
   *[other] { $count } documents
}
gui-count-values-in = { $count ->
    [one] { $count } value
   *[other] { $count } values
}

## The update check at start (leia's ADR 0171)

gui-update-title = Check for updates?
gui-update-question = Look for a newer leia at each start? leia asks GitHub for its latest release and sends only its version. Settings switches this later.
gui-update-yes = Check at start
gui-update-no = Don't check
gui-update-appearance = Check for updates at start
gui-update-badge = leia { $version }
gui-update-badge-tip = leia { $version } is out: open { $url }
gui-update-about = Updates
gui-update-about-on = Checked at start
gui-update-about-off = Not checked
gui-update-about-found = { $state } · newer: leia { $version }, { $url }
