### The texts of the TUI (leia-tui).
###
### How they are written:
### - A key is tui-<area>-<what>, and a variable kebab-case. The words that the GUI shows too are in
###   common.ftl, and leia's words about a view come in the view, from client.ftl.
### - A key's name in a text is a variable, { $key }, which the TUI fills with the key in the
###   language's names (keys.ftl): so a text never spells Ctrl or Enter itself.
### - A count is a number, shown in the language's groups; a number that is data, such as a document
###   id, comes as text.
### - A select's variants each start on a line of their own. A variant's leading blanks are
###   dropped, so one that starts with a blank writes it as { " " }, and an empty one is { "" }.
### - The footer's and the key list's words are short: the footer is one line of 80 columns where it
###   can be.

## The g menu

tui-go-title = Go to
tui-go-top = top

## The keys: the groups of the footer and the key list (ADR 0120), and what each key does. Short,
## since the footer is one line of 80 columns where it can be.

tui-keys-group-move = Move
tui-keys-group-find = Find
tui-keys-group-show = Show
tui-keys-group-sort = Sort
tui-keys-group-do = Do
tui-keys-group-go-to = Go to
tui-keys-group-app = App
tui-key-again = again
tui-key-all-postings = all postings
tui-key-all-terms = all terms
tui-key-analysis = analysis
tui-key-analyzer = analyzer
tui-key-and-or = AND/OR
tui-key-back = back
tui-key-browse = browse
tui-key-cancel = cancel
tui-key-cancel-check = cancel check
tui-key-cancel-export = cancel export
tui-key-cancel-scan = cancel scan
tui-key-case = case
tui-key-check-all = check all
tui-key-check-marked = check marked
tui-key-choose = choose
tui-key-close = close
tui-key-close-the-index = close the index
tui-key-column = column
tui-key-copy = copy
tui-key-count = count
tui-key-default-analyzer = default analyzer
tui-key-deleted = deleted
tui-key-delimited = delimited
tui-key-doc = doc
tui-key-doc-id = doc id
tui-key-docs-storing-it = docs storing it
tui-key-documents = documents
tui-key-exact = exact
tui-key-expand-neighbours-walk-on = expand / neighbours / walk on
tui-key-expand-points-open-doc = expand / points / open doc
tui-key-explain = explain
tui-key-export = export
tui-key-field = field
tui-key-filter = filter
tui-key-filter-only = filter only
tui-key-first-last = first / last
tui-key-go-to = go to
tui-key-go-to-doc = go to doc
tui-key-hex = hex
tui-key-hide-empty-fields = hide empty fields
tui-key-highlight = highlight
tui-key-hits = hits
tui-key-indexed-terms = indexed terms
tui-key-jars = jars
tui-key-json = json
tui-key-k = k
tui-key-keys = keys
tui-key-keys-and-about = keys and about
tui-key-language = language
tui-key-level = level
tui-key-list-again = list again
tui-key-log = log
tui-key-mark = mark
tui-key-mark-all = mark all
tui-key-match = match
tui-key-mode = mode
tui-key-more-like-this-settings = More Like This settings
tui-key-move = move
tui-key-nearest = nearest
tui-key-next-previous-match = next/previous match
tui-key-next-previous-panel = next / previous panel
tui-key-number = number
tui-key-number-format = number format
tui-key-open = open
tui-key-open-an-index = open an index
tui-key-open-doc = open doc
tui-key-own-url = own URL
tui-key-page = page
tui-key-parser-options = parser options
tui-key-pattern = pattern
tui-key-pin-segment = pin segment
tui-key-point-format = point format
tui-key-query = query
tui-key-quit = quit
tui-key-read-again = read again
tui-key-recall = recall
tui-key-reopen = reopen
tui-key-runtimes = runtimes
tui-key-screen = screen
tui-key-scroll = scroll
tui-key-scroll-the-output = scroll the output
tui-key-seek = seek
tui-key-seek-field = seek field
tui-key-segment = segment
tui-key-segments = segments
tui-key-show-empty-fields = show empty fields
tui-key-sort = sort
tui-key-start-end = start/end
tui-key-stop-filter = stop filter
tui-key-stop-rebuild = stop rebuild
tui-key-stop-what-runs-else-quit = stop what runs, else quit
tui-key-stop-words = stop words
tui-key-stored-fields = stored fields
tui-key-target = target
tui-key-term = term
tui-key-term-docs = term docs
tui-key-term-vector = term vector
tui-key-terms = terms
tui-key-terms-docs = term's docs
tui-key-text = text
tui-key-theme = theme
tui-key-threads = threads
tui-key-top-n = top N
tui-key-unfilter = unfilter
tui-key-unpin-segment = unpin segment
tui-key-use = use
tui-key-value = value
tui-key-values = values
tui-key-view = view
tui-key-view-value = view value
tui-key-walk-back = walk back
tui-key-write-a-copy = write a copy

## Shared by the screens

tui-list-cannot-read-more = Cannot read more: { $error }
tui-about-build = build { $commit }
tui-open-stats-failed = cannot read the index statistics: { $error }

tui-key-clear = clear
tui-key-done = done
tui-key-go = go
tui-prompt-type-to-seek = type to seek
tui-prompt-type-to-seek-field = type to seek a field
tui-prompt-type-doc-id = type a document id
tui-keys-of-start = the start screen
tui-keys-of-viewer = the value viewer

## What an index lacks, in the notice { $what }: { $reason }

tui-feature-stored-fields = Stored fields
tui-feature-docs-storing-field = Docs storing a field
tui-feature-top-terms = Top terms
tui-feature-term-docs = Term's docs
tui-feature-search-term = Search term
tui-feature-reopen = Reopen
tui-reason-needs-reader = needs a reader
tui-reason-not-for = not for { $lucene }
tui-old-lucene = Lucene { $major }.x
tui-old-lucene-this-index = this index

## How the index was opened: the tab line's marker, the reopen's notice, the overview without a reader

tui-marker-no-reader = no reader
tui-marker-no-reader-indexes = no reader, { $count ->
    [one] { $count } index
   *[other] { $count } indexes
}
tui-marker-indexes = { $count ->
    [one] { $count } index
   *[other] { $count } indexes
}
tui-marker-old-lucene = Lucene { $major }.x, read with { $runtime }
tui-marker-old-lucene-server = Lucene { $major }.x, read with { $runtime } ({ $server })
tui-reopened-indexes = { $changed } of { $count ->
    [one] { $count } index
   *[other] { $count } indexes
}
tui-reopened-export-stopped = { $reopened }; export stopped
tui-reopened-rebuilding-filter = { $reopened }; rebuilding the filter
tui-opened-title = Index
tui-opened-path = Path
tui-opened-directory = Directory
tui-directory-fs = FSDirectory.open (Lucene's choice)
tui-opened-reader = Reader
tui-opened-no-reader = none: opened without a reader, so only the commits (4) and check (7) work
tui-opened-indexes = Indexes

## The go menu's targets, the export, the analysis of a value

tui-go-term-docs = docs of the term
tui-go-search-term = search the term
tui-export-done = Exported
tui-export-failed = the export failed
tui-notice-no-runtimes-folder = leia doesn't run from leia.jar, so it has no runtimes folder
tui-analysis-doc-value = doc { $doc } · { $field }

## The start screen, without an index

tui-start-hint = No index open. Press o to open one, 6 to try an analyzer, X to add jars, or D to download runtimes.
tui-start-log = L shows the log.
tui-start-log-file = L shows the log, which is written to { $file } too.

## The notices of the tab line and the footer, until the next key

tui-notice-reopening = Reopening…
tui-notice-unchanged = Unchanged: { $file }
tui-notice-reopened = Reopened: { $text }
tui-notice-reopen-failed = Reopen failed: { $error }
tui-notice-not-supported = { $what }: { $reason }
tui-notice-export-failed = Export failed: { $error }
tui-notice-export-running = An export runs; { $key } cancels it
tui-notice-cannot-download = Cannot download runtimes: { $reason }
tui-notice-theme = Theme: { $theme }
tui-notice-themes-left-out = Theme left out: { $reason }{ $more ->
    [0] { "" }
   *[other] { " " }(+{ $more } more)
}
tui-notice-language-unknown = Language { $code } of { $source } unknown: English instead
tui-notice-language = Language: { $language }
tui-notice-stored-fields-failed = Stored fields failed: { $error }
tui-notice-not-stored = No document stores { $field }

## The language, as About names it and what chose it

tui-language-source-saved = the language saved
tui-language-source-default = the default
tui-about-language = Language
tui-about-language-default = { $name } ({ $code })
tui-about-language-chosen = { $name } ({ $code }, { $source })
tui-about-language-unknown = { $name } ({ $code }): { $unknown } of { $source } is unknown
tui-about-index = Index
tui-about-read-with = Read with
tui-about-read-with-nothing = nothing: opened without a reader
tui-about-read-with-lucene = Lucene { $major } (leia-lucene10)

## The search screen

tui-search-recall-missed = #{ $rank } doc { $doc }

# The regex scan's hits and details.
tui-search-scan-none = No stored value matches.
tui-search-scan-column-doc = Doc
tui-search-scan-column-field = Field
tui-search-scan-column-matches = Matches
tui-search-scan-column-value = Value
tui-search-scan-values = { $values ->
    [one] { $values } value
   *[other] { $values } values
}
tui-search-scan-docs = { $docs ->
    [one] { $docs } doc
   *[other] { $docs } docs
}
tui-search-scan-title-done = { tui-search-scan-values } in { tui-search-scan-docs } in { $ms } ms
tui-search-scan-title-running = { tui-search-scan-values } · scanning… { $percent }% of { tui-search-scan-docs }
tui-search-scan-title-stopped = { tui-search-scan-values } so far · stopped
tui-search-scan-title-first = first { $count } shown
tui-search-scan-title-timed-out = { $count } timed out
tui-search-scan-hit-doc = Doc { $doc }
tui-search-scan-hit-matches = { $count ->
    [one] { $count } match
   *[other] { $count } matches
}
tui-search-scan-hit-deleted = deleted
tui-search-scan-hit-keys = { $open } opens the document · { $view } views the value with its matches
tui-search-scan-pattern = Pattern
tui-search-scan-fields = Fields
tui-search-scan-deleted = Deleted
tui-search-scan-deleted-too = scanned too
tui-search-scan-scanned = Scanned
tui-search-scan-scanned-docs = { tui-search-scan-docs } in { $ms } ms
tui-search-scan-truncated = Only the first { $count } values are listed; the counts are of all of them.
tui-search-scan-timed-out = { $count ->
    [one] { $count } value took too long to match and was skipped:
   *[other] { $count } values took too long to match and were skipped:
}
tui-search-scan-timed-out-value = doc { $doc } · { $value }
tui-search-scan-timed-out-more = and { $count } more

## The log window (L). $level and $logged are a level's name, as a key; $lines how many lines the
## records shown take, of which the window shows $from to $to.

tui-log-title-level = Log: { $level } and above{ $lines ->
    [0] , no records
   *[other] , lines { $from }–{ $to } of { $lines }
}{ $dropped ->
    [0] { "" }
    [one] { " " }({ $dropped } older record dropped)
   *[other] { " " }({ $dropped } older records dropped)
}{ $logging ->
    [yes] , logging at { $logged }
   *[no] { "" }
}
tui-log-reading = Reading the log…
tui-log-empty = No records at { $level } and above yet
tui-log-nothing-to-copy = Nothing to copy.
tui-log-copied = Copied { $records ->
    [one] { $records } record
   *[other] { $records } records
}, { $size } (OSC 52){ $large ->
    [yes] ; terminals may drop copies this large
   *[no] { "" }
}.

## The runtimes window (D) and its mirror picker

tui-runtimes-own-url = Own URL…
tui-runtimes-mirror-url = Mirror URL
tui-runtimes-removed = { common-install-removed } from { $dir }
