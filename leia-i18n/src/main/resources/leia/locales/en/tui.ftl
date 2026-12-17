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
tui-key-about = about
tui-key-add = add
tui-key-add-filter = add filter
tui-key-add-parameter = add parameter
tui-key-again = again
tui-key-all = all
tui-key-all-no-fields = all/no fields
tui-key-all-postings = all postings
tui-key-all-terms = all terms
tui-key-analysis = analysis
tui-key-analyze = analyze
tui-key-analyzer = analyzer
tui-key-and-or = AND/OR
tui-key-apply = apply
tui-key-back = back
tui-key-browse = browse
tui-key-cancel = cancel
tui-key-cancel-check = cancel check
tui-key-cancel-export = cancel export
tui-key-cancel-scan = cancel scan
tui-key-case = case
tui-key-change = change
tui-key-check = check
tui-key-check-all = check all
tui-key-check-marked = check marked
tui-key-choose = choose
tui-key-close = close
tui-key-close-the-index = close index
tui-key-column = column
tui-key-complete = complete
tui-key-copy = copy
tui-key-copy-link = copy link
tui-key-count = count
tui-key-compare-terms = compare with terms
tui-key-default = default
tui-key-default-analyzer = default analyzer
tui-key-delete = delete
tui-key-deleted = deleted
tui-key-delimited = delimited
tui-key-delimiter = delimiter
tui-key-details = details
tui-key-doc = doc
tui-key-doc-id = doc id
tui-key-docs-storing-it = docs storing it
tui-key-documents = documents
tui-key-download = download
tui-key-download-remove = download/remove
tui-key-drop = drop
tui-key-edit = edit
tui-key-exact = exact
tui-key-expand-neighbours-walk-on = expand / neighbours / walk on
tui-key-expand-points-open-doc = expand / points / open doc
tui-key-explain = explain
tui-key-hint = hint
tui-key-explain-doc = explain doc
tui-key-pin = pin
tui-key-unpin = unpin
tui-key-export = export
tui-key-field = field
tui-key-fields-to-scan = fields to scan
tui-key-filter = filter
tui-key-filter-only = filter only
tui-key-filter-parser-options = filter's parser options
tui-key-find = find
tui-key-first-last = first / last
tui-key-format = format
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
tui-key-mirror = mirror
tui-key-mode = mode
tui-key-more-like-this = more like this
tui-key-more-like-this-settings = More Like This settings
tui-key-move = move
tui-key-name = name
tui-key-nearest = nearest
tui-key-next-previous-match = next/previous match
tui-key-next-previous-panel = next / previous panel
tui-key-none = none
tui-key-number = number
tui-key-number-format = number format
tui-key-off = off
tui-key-open = open
tui-key-open-an-index = open index
tui-key-open-doc = open doc
tui-key-open-the-copy = open copy
tui-key-other-delimiter = other delimiter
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
tui-key-recent = recent
tui-key-remove = remove
tui-key-reopen = reopen
tui-key-runtimes = runtimes
tui-key-screen = screen
tui-key-scroll = scroll
tui-key-scroll-the-output = scroll output
tui-key-search = search
tui-key-search-value = search value
tui-key-seek = seek
tui-key-seek-field = seek field
tui-key-segment = segment
tui-key-segments = segments
tui-key-select = select
tui-key-set-k-and-search = set k and search
tui-key-show-empty-fields = show empty fields
tui-key-show-hide = show/hide
tui-key-similarity-and-sort = similarity and sort
tui-key-sort = sort
tui-key-standard-preset-custom = standard/preset/custom
tui-key-start-end = start/end
tui-key-stop = stop
tui-key-stop-filter = stop filter
tui-key-stop-rebuild = stop rebuild
tui-key-stop-what-runs-else-quit = stop what runs, else quit
tui-key-stop-words = stop words
tui-key-stored-fields = stored fields
tui-key-stored-fields-per-hit = stored fields per hit
tui-key-take = take
tui-key-target = target
tui-key-term = term
tui-key-term-docs = term docs
tui-key-term-vector = term vector
tui-key-terms = terms
tui-key-terms-and-points = terms and points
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
tui-key-value-or-doc = value, doc
tui-key-view = view
tui-key-view-value = view value
tui-key-walk-back = walk back
tui-key-words = words
tui-key-write = write
tui-key-write-a-copy = write copy

## Shared by the screens

tui-list-cannot-read-more = Can't read more: { $error }
tui-about-build = build { $commit }
tui-open-stats-failed = can't read the index statistics: { $error }

tui-key-clear = clear
tui-key-done = done
tui-key-go = go
tui-prompt-type-to-seek = type to seek
tui-prompt-type-to-seek-field = type to seek a field
tui-prompt-type-doc-id = type a document id
tui-keys-of-start = the start screen
tui-keys-of-viewer = the value viewer

## What an index lacks, in the notice { $what }: { $reason }

tui-feature-docs-storing-field = Docs storing a field
tui-feature-term-docs = Term's docs
tui-feature-search-term = Search term
tui-feature-search-doc-values = Search doc values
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
tui-marker-old-lucene = Lucene { $major }.x, read with { $runtime }
tui-marker-old-lucene-server = Lucene { $major }.x, read with { $runtime } ({ $server })
tui-reopened-indexes = { $changed } of { $count ->
    [one] { $count } index
   *[other] { $count } indexes
}
tui-reopened-export-stopped = { $reopened }; export stopped
tui-reopened-rebuilding-filter = { $reopened }; rebuilding the filter
tui-directory-fs = FSDirectory.open (Lucene's choice)
tui-opened-no-reader = none: opened without a reader, so only the commits (4) and check (7) work
tui-opened-indexes = Indexes

## The go menu's targets, the export, the analysis of a value

tui-go-term-docs = docs of the term
tui-go-search-term = search the term
tui-export-done = Exported
tui-export-failed = the export failed
tui-notice-no-runtimes-folder = leia doesn't run from leia.jar, so it has no runtimes folder

## The start screen, without an index

tui-start-hint = No index open. Press o to open one, 6 to try an analyzer, X to add jars, or D to download runtimes.
tui-start-log = L shows the log.
tui-start-log-file = L shows the log, which is written to { $file } too.

## The notices of the tab line and the footer, until the next key

tui-notice-unchanged = Unchanged: { $file }
tui-notice-reopened = Reopened: { $text }
tui-notice-not-supported = { $what }: { $reason }
tui-notice-export-failed = Export failed: { $error }
tui-notice-export-running = An export runs; { $key } cancels it
tui-notice-cannot-download = Can't download runtimes: { $reason }
tui-notice-theme = Theme: { $theme }
tui-notice-themes-left-out = Theme left out: { $reason }{ $more ->
    [0] { "" }
   *[other] { " " }(+{ $more } more)
}
tui-notice-languages-left-out = Language file left out: { $file }, { $problem }{ $more ->
    [0] { "" }
   *[other] { " " }(+{ $more } more)
}
tui-notice-language = Language: { $language }
tui-notice-stored-fields-failed = Stored fields failed: { $error }
tui-notice-not-stored = No document stores { $field }

## The language, as About names it and what chose it

tui-language-source-saved = the language saved
tui-language-source-default = the default
tui-about-language-unknown = { $name } ({ $code }): { $unknown } of { $source } is unknown
tui-about-read-with = Read with
tui-about-read-with-nothing = nothing: opened without a reader
tui-about-read-with-lucene = Lucene { $major } (leia-lucene10)

## The search screen

# The regex scan's hits and details.
tui-search-scan-none = No stored value matches.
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
tui-search-scan-hit-keys = { $open } opens the document · { $view } views the value with its matches
tui-search-scan-pattern = Pattern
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

## The open prompt (o). $key and $enter are keys' names.

tui-open-on = on
tui-open-off = off
tui-open-reader = reader:
tui-open-directory = directory:
tui-open-directory-fs = FS (auto)
tui-open-without-reader = { $key } and { $enter } open it without a reader.

## What can be done about an index that can't be read, lower-case and without a full stop; $key,
## $close and $download are keys' names.

tui-hint-missing-codec = add a jar that has it with { $key }, or start leia with --jar; for an Elasticsearch or OpenSearch index, start leia with --server and its installation
tui-hint-missing-runtime = close the index ({ $close }) and press { $download } on the start screen to download it

## The export prompt (E)

tui-export-overwrite = { $error }. { $key } again overwrites it.
tui-export-terms-choice = { $delimiter-key } delimiter: { $delimiter } · { $format-key } format: { $format }
tui-export-terms-and-points = { $key } terms and points: { $state }
tui-export-terms-and-points-off = Terms and points: off
tui-export-exporting = Exporting…

## The about window (?), and the Java and the runtimes, which the start screen shows too

tui-about-tab-keys = Keys
tui-about-lines = , lines { $from }–{ $to } of { $total }
tui-about-by = by { $author }
tui-about-copied = Copied { $url } (OSC 52).
tui-about-licence = Licence
tui-about-java = Java { $version } ({ $vendor }) in { $home }
tui-about-runtimes = Runtimes: Lucene { $runtimes }
tui-about-runtimes-none = Runtimes: none
tui-about-runtime-from = { $folder } from { $path }
tui-about-server = Server: Lucene { $version } ({ $majors }), in { $home }
tui-about-server-labelled = Server: { $label }, Lucene { $version } ({ $majors }), in { $home }
tui-about-runtimes-missing = Missing { $runtimes }: { $where }
tui-about-runtime-missing = { $folder } (Lucene { $majors })
tui-about-runtimes-download = press { $key } to download them into { $dir }
tui-about-runtimes-no-folder = (not run from leia.jar)
tui-about-runtime-incomplete = Incomplete runtimes/{ $folder }: { $problem } is missing; press { $key } to download it
tui-about-runtime-refused = Refused runtimes/{ $folder }: { $problem }
tui-about-runtime-restart = runtimes/{ $folder } is installed; restart leia to load it
tui-about-runtimes-without = Without runtimes, indexes open only without a reader, and the analysis tab is off.

## A count with its noun ($count), which Words.counted writes

tui-count-presets = { $count ->
    [one] { $count } preset
   *[other] { $count } presets
}
tui-count-char-filters = { $count ->
    [one] { $count } char filter
   *[other] { $count } char filters
}
tui-count-tokenizers = { $count ->
    [one] { $count } tokenizer
   *[other] { $count } tokenizers
}
tui-count-token-filters = { $count ->
    [one] { $count } token filter
   *[other] { $count } token filters
}
tui-count-codecs = { $count ->
    [one] { $count } codec
   *[other] { $count } codecs
}
tui-count-postings-formats = { $count ->
    [one] { $count } postings format
   *[other] { $count } postings formats
}
tui-count-doc-values-formats = { $count ->
    [one] { $count } doc values format
   *[other] { $count } doc values formats
}
tui-count-knn-vectors-formats = { $count ->
    [one] { $count } KNN vectors format
   *[other] { $count } KNN vectors formats
}

## The jars popup (X)

tui-jars-add = Add:
tui-jars-loading = Loading…
tui-jars-default-folder = Default folder:
tui-jars-default-folder-none = none (no home directory)
tui-jars-default-folder-empty = (no jars in it)
tui-jars-default-folder-skipped = (left out: --no-default-jars)
tui-jars-default-folder-place = default folder
tui-jars-runtimes = Runtimes:
tui-jars-runtimes-none = none (not run from leia.jar)
tui-jars-runtimes-missing = (missing)
tui-jars-cannot-list = Can't list the jars: { $error }
tui-jars-listing = Listing the jars…
tui-jars-none = No jars loaded
tui-jars-loaded = Loaded: { $jars }
tui-jars-all-loaded-already = { $count ->
    [one] The jar is already loaded; nothing was loaded
   *[other] All { $count } jars are already loaded; nothing was loaded
}
tui-jars-added = Loaded { $jars }{ $already ->
    [0] { "" }
   *[other] { " " }({ $already } already loaded)
}
tui-jars-added-nothing-new = { $count ->
    [one] , which adds nothing new: each of its names was taken
   *[other] , which add nothing new: each of their names was taken
}

## The convert window (W). $key is a key's name.

tui-convert-title = Write a copy in a newer Lucene
tui-convert-next-target = { $key } next of { $count }
tui-convert-segments-keep = one for each, in order
tui-convert-segments-one = merged into one
tui-convert-no-targets = { $error }: { $key } on the start screen installs them
tui-convert-type-folder = Type the folder
tui-convert-stop-hint = { $key } stops it, and nothing of the copy is left
tui-convert-stopped = Stopped.
tui-convert-doc-values = Doc values
tui-convert-doc-values-count = { $count ->
    [0] none derived
    [one] { $count } field derived from terms
   *[other] { $count } fields derived from terms
}
tui-convert-dv-title = Doc values to derive from terms, for the sorts of old FieldCaches
tui-convert-dv-nothing = No field without doc values has terms to derive them from.
tui-convert-dv-name = Write as
tui-convert-dv-type-name = Type a field name, empty for its own
tui-convert-dv-terms = { $encoding ->
    [trie_int] trie ints
    [trie_long] trie longs
   *[text] text
}{ $values ->
    [single] , one per doc
    [several] , several per doc
   *[other] { "" }
}

## The check screen (7). $key is a key's name; the output's title says which of its $lines are shown.

tui-check-level = level { $level }, { $name }
tui-check-skipped = (skipped when opened)
tui-check-cancels = { $key } cancels.
tui-check-list-again = ({ $key } tries again)
tui-check-output = Output{ $lines ->
    [0] { "" }
   *[other] : lines { $from }–{ $to } of { $lines }
}

tui-count-targets = { $count ->
    [one] { $count } target
   *[other] { $count } targets
}
tui-count-exact-nearest-docs = { $count ->
    [one] { $count } exact nearest document
   *[other] { $count } exact nearest documents
}
tui-count-sampled-docs = { $count ->
    [one] { $count } sampled document
   *[other] { $count } sampled documents
}

## The search screen's forms: the stored fields per hit, the parser's options, similarity and sort,
## More Like This

tui-search-options-title-classic = Classic parser options
tui-search-options-title-standard = Standard parser options
tui-search-options-fuzzy-max-edits = Fuzzy max edits
tui-search-options-fuzzy-prefix-length = Fuzzy prefix length
tui-search-options-auto-phrases = Auto phrase queries
tui-search-options-dates = Range bounds as dates
tui-search-options-resolution = Resolution
tui-search-options-resolution-none = none: text
tui-search-options-time-zone = Time zone
tui-search-options-server-default = server default
tui-search-options-per-field = Per field, over the resolution above
tui-search-options-default = default
tui-search-options-point-types = Point types, guessed: the index doesn't say
tui-search-options-no-points = No one-dimensional point fields
tui-search-options-locale-prompt = Locale, such as en-US or de-DE (blank for the default)
tui-search-options-time-zone-prompt = Time zone, such as UTC or Europe/Berlin (blank for the default)
tui-search-scoring-classic = classic TF-IDF
tui-search-scoring-boolean = boolean
tui-search-scoring-read-as = read as
tui-search-scoring-value = value
tui-search-scoring-missing = missing
tui-search-scoring-order = order
tui-search-scoring-best-score = best score (default)
tui-search-scoring-nothing = nothing
tui-search-scoring-score = score
tui-search-scoring-doc-id = document id
tui-search-scoring-missing-first = first
tui-search-scoring-missing-last = last
tui-search-scoring-missing-default = Lucene's default
tui-search-scoring-best-first = best first
tui-search-scoring-worst-first = worst first
tui-search-scoring-ascending = ascending
tui-search-scoring-descending = descending
tui-search-scoring-no-doc-values = No field has doc values: score or document id only
tui-search-scoring-number-types = Number types, guessed: the index doesn't say
tui-search-like-max-doc-freq = Max doc freq
tui-search-like-words-left-out = Words left out, after analysis
tui-search-like-min-word-length = Min word length
tui-search-like-max-word-length = Max word length
tui-search-like-no-limit = no limit
tui-search-like-no-field = Choose at least one field
tui-search-like-terms = Terms: a document's term vector or analyzed
tui-search-like-terms-more = stored text, or the text, analyzed
tui-search-like-stop-words-prompt = Stop words, as analyzed terms: a the with

## The recall check of the KNN mode. $key is a key's name; $mean, $lowest and $most are decimals.

tui-search-recall-comparing = Comparing the approximate search with the exact one…
tui-search-recall-title = Recall · k { $k }
tui-search-recall-checking-sampled = checking… { $checked } of { $targets } targets
tui-search-recall-sampled = { $targets } · mean { $mean } · worst first
tui-search-recall-single = { $lowest } · missed by approximate
tui-search-recall-perfect = { $perfect } of { $targets }
tui-search-recall-missed-count = { $mean } · { $missed } missed
tui-search-recall-drift-label = Drift
tui-search-recall-drift = { $mean } mean, { $most } most: approximate against exact score of the documents both found
tui-search-recall-search-nearest = { $key } searches the nearest to doc { $doc }
tui-search-recall-open-doc = { $key } opens doc { $doc }
tui-search-recall-sampled-about = Each of { $sampled } is a target, left out of its own rankings; the approximate top k is compared with the exact top k.
tui-search-recall-single-about = The approximate top k of the line's target is compared with the exact top k.

# The window's lines. $key, $esc and $space are keys' names; $files, $jars and $runtimes counts
# with their nouns; $size, $done and $total sizes.
tui-runtimes-title = Download runtimes
tui-runtimes-reading = Reading runtimes/…
tui-runtimes-cannot-plan = Can't plan the download: { $error }
tui-runtimes-nothing-to-download = Every runtime is loaded or complete; there is nothing to download.
tui-runtimes-to-remove = To remove: { $files }
tui-runtimes-source = { $source }, and checks each against the SHA-256 and size that leia's build recorded.
tui-runtimes-mirror-left-out = Mirror left out: { $problem }
tui-runtimes-refreshed = Need no download, and are installed from leia.jar with them: { $runtimes }
tui-runtimes-checked = Checked: { $runtimes }, { $jars }, { $size }
tui-runtimes-checked-and-to-remove = { $checked }; to remove: { $files }
tui-runtimes-help-close = ; { $esc } closes
tui-runtimes-help-check-runtime = : { $space } checks a runtime; { $esc } closes
tui-runtimes-help-check-row = : { $space } checks a row; { $esc } closes
tui-runtimes-help-check-row-more = ; { $space } checks a row; { $esc } closes
tui-runtimes-list-and-unused = Runtimes and unused files
tui-runtimes-indexes-of = indexes of { $majors }
tui-runtimes-and = { $first } and { $last }
tui-runtimes-unused-newer = Unchecked: probably a newer leia's runtime, which it would need again.
tui-runtimes-unused-files = Files:
tui-runtimes-copied-heading = Copied from local caches, not downloaded:
tui-runtimes-jar-from = { $jar }, { $size }, from { $cache }
tui-runtimes-download-heading = To download into runtimes/{ $folder }:
tui-runtimes-kept-heading = Already there and matching:
tui-runtimes-present-loaded = Loaded{ $version }{ $from }. Its jars are open, so the download leaves runtimes/{ $folder } alone.
tui-runtimes-present-lucene = (Lucene { $version })
tui-runtimes-present-from = from { $path }
tui-runtimes-present-refused = Refused: { $problem }.
tui-runtimes-present-restart = Complete; restart leia to load it.
tui-runtimes-present-jars = Lucene jars in runtimes/{ $folder }:
tui-runtimes-present-mismatched = Not there, or doesn't match the list; the loader checks only that it is there
tui-runtimes-own-jars-heading = From leia.jar:
tui-runtimes-mirror-title = Mirror to download from
tui-runtimes-retry-title = Retry { $jar } from
tui-runtimes-retry-failed = { $jar } from { $mirror } failed: { $reason }
tui-runtimes-retry-choose = Choose a mirror to retry it from, and to go on with; { $key } stops the download.
tui-runtimes-downloading = Downloading { $jars } into { $dir }
tui-runtimes-removing = Removing { $files } from { $dir }
tui-runtimes-cancelling = Cancelling…
tui-runtimes-jar-downloaded = { $size } downloaded
tui-runtimes-jar-downloaded-from = { $size } downloaded from { $source }
tui-runtimes-jar-copied = { $size } copied from { $source }
tui-runtimes-jar-kept = { $size } kept
tui-runtimes-jar-cancelled = { $done } / { $size } cancelled
tui-runtimes-done = Done: { $dir }
tui-runtimes-loading = Loading the new runtimes…
tui-runtimes-reopen = Open the index again ({ $key }) to read it with the new runtime.

## The overview (1)

tui-overview-fields = Fields ({ $counts })
tui-overview-stored-scanning = stored fields { $scanned }/{ $docs } docs…
tui-overview-stored-done = { $count } stored
tui-overview-stored-failed = stored fields failed
tui-overview-terms-of = Terms: { $field }
tui-overview-top-terms = { $field }: { $terms }, top { $top }
tui-overview-top-again = ({ $key } top { $top })
tui-overview-no-terms = The field has no terms.
tui-overview-scanning = Scanning… { $count } terms so far.
tui-overview-queued = Queued after the running scan.
tui-overview-esc-cancels = { $key } cancels.
tui-overview-scan-failed = The scan failed: { $error }
tui-overview-enter-again = { $key } tries again.
tui-overview-enter-counts = { $key } counts the terms and finds the top { $top }.
tui-overview-a-counts-all = { $key } does so for every field.
tui-overview-no-postings = No postings: the field is not indexed.
tui-overview-commit = Commit
tui-overview-commit-file = { $file } (generation { $generation }, version { $version })
tui-overview-segments = { $count }{ $merged ->
    [yes] { " " }(fully merged)
   *[no] { "" }
}
tui-overview-documents-label = Documents
tui-overview-documents = { $live } live, { $deleted } deleted, { $max } max
tui-overview-lucene-versions = created by { $created }, commit written by { $commit }
tui-overview-lucene-oldest = oldest segment by { $oldest }
tui-overview-indexes-skipped = { $count } ({ $skipped } skipped)
tui-overview-index-docs = { $live } live, { $max } max
tui-overview-more = … and { $count } more
tui-overview-skipped = skipped:
tui-overview-more-skipped = … and { $count } more skipped
tui-overview-schema = Schema
tui-overview-schema-differs =
    { $count ->
        [one] { $count } field differs across segments
       *[other] { $count } fields differ across segments
    }
tui-overview-schema-failed = check failed: { $error }

## The commits screen (4). $key is a key's name.

tui-commits-go-documents = documents of { $segment }
tui-commits-cannot-list = Can't list the commits: { $error }
tui-commits-indexes = Indexes ({ $count })
tui-commits-title = Commits ({ $count }{ $unreadable ->
    [0] { "" }
   *[other] , { $unreadable } unreadable
}; { $opened ->
    [yes] ● opened, { $key } reads again
   *[no] { $key } reads again
})
tui-commits-none-readable = No readable commit.
tui-commits-column-segs = Segs
tui-commits-unreadable = unreadable: { $error }
tui-commits-segments-of = Segments of { $file } ({ $count })
tui-commits-no-segments = No segments.
tui-commits-could-not-read = { $file } could not be read.
tui-commits-cannot-read = Can't read the commit: { $error }
tui-commits-details = Details
tui-commits-segment = Segment { $segment }
tui-commits-opened = The opened commit.
tui-commits-not-opened = Not the opened commit: its documents are not shown on the other screens.
tui-commits-parts-from = (parts from { $version })
tui-commits-compound = Compound file { $value }
tui-commits-blocks = blocks { $value }
tui-commits-size = size { $size }
tui-commits-sorted-by = Sorted by { $sort }
tui-commits-generations = Generations: deletes { $deletes } · field infos { $field-infos } · doc values { $doc-values }
tui-commits-overlays = overlays { $overlays }
tui-commits-id = Id { $id }
tui-commits-files = Files ({ $count }, { $size })
tui-commits-files-size-unknown = size unknown

tui-count-auto-stop-words = { $count ->
    [one] { $count } auto stop word
   *[other] { $count } auto stop words
}
tui-count-other-fields = { $count ->
    [one] { $count } other field
   *[other] { $count } other fields
}

## The analysis screen (6). $key, $type, $enter and $go are keys' names.

tui-prompt-type-to-filter = type to filter
tui-analysis-analyzer-title = Analyzer · { $key } edits it
tui-analysis-cannot-list = Can't list the components: { $error }
tui-analysis-any-field = for any field · { $key } picks one
tui-analysis-own = its own · { $key } drops it
tui-analysis-default = the default one
tui-analysis-field-stop-words = { $words } of { $field }
tui-analysis-with-own = { $fields } with its own
tui-analysis-failed = Analysis failed
tui-analysis-hint = Press { $type } to type a text, then { $enter } to analyze it, or { $go } on the documents screen for a stored value.
tui-analysis-hint-steps = Each step shows what the analyzer has made of it so far, and each token every attribute.
tui-analysis-text = Text
tui-analysis-text-from = Text · { $origin }
tui-analysis-type = Press { $key } to type a text.
tui-analysis-not-analyzed = (not analyzed yet: { $key })
tui-analysis-steps = Steps
tui-analysis-tokens = Tokens
tui-analysis-tokens-after = Tokens after { $step } · { $count }
tui-analysis-first-only = first { $count } only
tui-analysis-no-token = No token.
tui-analysis-token = Token
tui-analysis-char-filter = A char filter changes the text, before any token.

## The analyzer form (e). $key is a key's name.

tui-analyzer-kind-standard = standard
tui-analyzer-kind-preset = preset
tui-analyzer-kind-custom = custom
tui-analyzer-class = Class
tui-analyzer-none-needed = none: this analyzer needs some
tui-analyzer-decompound = Decompound
tui-analyzer-stop-tags = Stop tags
tui-analyzer-default-kept-whole = default: kept whole
tui-analyzer-default-collator = default: the collator's own
tui-analyzer-wrappers = Wrappers
tui-analyzer-shingle-size = size
tui-analyzer-shingle-separator = separator
tui-analyzer-shingle-unigrams = unigrams
tui-analyzer-shingle-filler = filler
tui-analyzer-max-tokens = max tokens
tui-analyzer-consume-all = consume all
tui-analyzer-config-dir = Config dir
tui-analyzer-config-dir-none = none: resources from the classpath
tui-analyzer-char-filter = char filter
tui-analyzer-tokenizer = tokenizer
tui-analyzer-token-filter = token filter
tui-analyzer-note-standard = Lucene's StandardAnalyzer: the standard tokenizer, then lowercase.
tui-analyzer-note-standard-switch = { $key } switches to a preset analyzer, such as EnglishAnalyzer, or to a custom analyzer of your own chain.
tui-analyzer-note-preset = One of Lucene's analyzers, by class name, with its default settings.
tui-analyzer-note-word-sets = Stop words and stem exclusions, for an analyzer that takes them: words separated by spaces or commas, - for no words, or @ and a word list file (UTF-8, one word per line, # for comments).
tui-analyzer-note-stem-overrides = Stem overrides: word=stem pairs, - for none, or @ and a file of word<TAB>stem lines.
tui-analyzer-note-locale = Locale: a BCP 47 language tag; ICU's collators also read its -u- keywords, such as de-u-co-phonebk. Quaternary strength is ICU's only, full decomposition the JDK's only.
tui-analyzer-note-stop-tags = Stop tags like stop words. A user dictionary is a file in Kuromoji's or Nori's own format.
tui-analyzer-note-user-dictionary = A user dictionary is a file in Kuromoji's own format.
tui-analyzer-param-format = Enter the parameter as name=value.
tui-analyzer-filter = Filter:
tui-analyzer-typed-class-name = class name
tui-analyzer-typed-name = name
tui-analyzer-not-loaded = The components are not loaded; { $key } takes the typed { $typed }.
tui-analyzer-no-match = No match; { $key } takes the typed { $typed }.
tui-analyzer-pick-preset = Pick a preset analyzer
tui-analyzer-pick = Pick a { $what }
tui-analyzer-prompt-config-dir = Config directory (blank for none)
tui-analyzer-prompt-stop-words = Stop words: words, - for none, or @file (blank for the default)
tui-analyzer-prompt-stem-exclusions = Stem exclusions: words, or @file (blank for none)
tui-analyzer-prompt-param = Parameter: name=value (blank removes it)
tui-analyzer-prompt-token-length = Token length: 1 to 1048576 (blank for the default)
tui-analyzer-prompt-stem-overrides = Stem overrides: word=stem …, - for none, or @file (blank for the default)
tui-analyzer-prompt-user-dictionary = User dictionary file (blank for none)
tui-analyzer-prompt-stop-tags = Stop tags: tags, - for none, or @file (blank for the default)
tui-analyzer-prompt-locale = Locale: a language tag, such as de or de-AT (blank for root)
tui-analyzer-prompt-shingle-size = Shingle size: min-max, such as 2-3 (blank for 2)
tui-analyzer-prompt-separator = Token separator, as typed
tui-analyzer-prompt-filler = Filler token, as typed
tui-analyzer-prompt-max-tokens = Max tokens (blank for 10000)

## The auto stop words popup (w)

tui-stop-words-threshold = Threshold
tui-stop-words-doc-freq = document frequency
tui-stop-words-more-than-percent = More than (%)
tui-stop-words-more-than-docs = More than (documents)
tui-stop-words-fields-none = Fields: none chosen, so every indexed field
tui-stop-words-no-fields = No indexed fields: open an index with a reader.
tui-stop-words-no-words = no words
tui-stop-words-finding = Finding the stop words: { $count } terms scanned
tui-stop-words-found = Found: more than { $count } documents
tui-stop-words-about = A term in more documents than this is a stop word of its field.

tui-count-levels = { $count ->
    [one] { $count } level
   *[other] { $count } levels
}

## The terms screen (2). $key is a key's name.

tui-feature-open-doc = Open doc
tui-feature-export = Export
tui-terms-go-search = search { $field } for the term
tui-terms-go-posting-document = document of the posting
tui-terms-go-node-document = document of the node
tui-terms-only-search = { $key } searches terms only
tui-terms-only-seek = { $key } seeks terms only
tui-terms-only-export = { $key } exports terms only
tui-terms-no-fields = No field has postings, points or vectors.
tui-terms-field-points = pt { $dimensions }×{ $bytes }
tui-terms-field-graph = hnsw { $dimension }d
tui-terms-from = { $field } at { $from }
tui-terms-seeks = ({ $key } seeks)
tui-terms-cannot-read = Can't read the terms: { $error }
tui-terms-none-from = No term from there on.
tui-terms-none = The field has no terms.
tui-terms-postings-title = Postings ({ $count }){ $filter ->
    [only] { " " }· filter only
    [marked] { " " }· • filter
   *[none] { "" }
}
tui-terms-cannot-read-postings = Can't read the postings: { $error }
tui-terms-no-postings = No postings.
tui-terms-no-postings-in-filter = No postings in the filter.
tui-terms-cannot-read-points = Can't read the points: { $error }
tui-terms-in-docs = { $what } in { $docs }
tui-terms-no-points = The field has no points.
tui-terms-node-points = { $count } pts
tui-terms-cannot-read-it = can't read it: { $error }
tui-terms-leaf-hint = { $key } on a leaf (•) shows its points.
tui-terms-points-count = Points ({ $count })
tui-terms-points-cut = Points ({ $count } of { $cell })
tui-terms-no-graphs = The runtime that reads this index doesn't read HNSW graphs.
tui-terms-cannot-read-graphs = Can't read the graphs: { $error }
tui-terms-no-vectors = No segment has vectors in the field.
tui-terms-no-graph = no graph
tui-terms-more = { $key } more ({ $fetched } of { $total })
tui-terms-node = ord { $ord } · doc { $doc }{ $deleted ->
    [yes] { " " }· deleted
   *[no] { "" }
}
tui-terms-node-hint = { $key } on a node shows its neighbours.
tui-terms-cannot-read-node = Can't read the node: { $error }
tui-terms-cannot-read-node-title = can't read the node: { $error }
tui-terms-self = node
tui-terms-none-neighbours = none
## A field's doc values as a whole (ADR 0167): its row, its values, and the count and comparison beside them
tui-terms-field-doc-values = dv
tui-terms-go-search-value = search { $field } for the value
tui-terms-dv-only-sorted = { $key } works on sorted doc values only
tui-terms-dv-only-numbers = { $key } works on numbers only
tui-terms-dv-not-sorted = Only sorted doc values list their values. { $key } counts these.
tui-terms-dv-cannot-read = Can't read the doc values: { $error }
tui-terms-dv-none-from = No value from there on.
tui-terms-dv-none = The field has no doc values.
tui-terms-dv-column-segments = Segs
tui-terms-dv-title = Count · terms
## $type is the doc values type, $number how numbers read
tui-terms-dv-type = { $type } · { $number }
tui-terms-dv-count-hint = { $key } counts the doc values.
tui-terms-dv-compare-hint = { $key } compares them with the terms.
tui-terms-dv-count = Count
tui-terms-dv-counting = counting… { $read } docs read
tui-terms-dv-failed = failed: { $error }
tui-terms-dv-documents = Docs with a value
tui-terms-dv-several = with several
tui-terms-dv-values = Values
tui-terms-dv-distinct = Distinct
tui-terms-dv-min = Min
tui-terms-dv-max = Max
tui-terms-dv-lengths = Bytes
tui-terms-dv-length-range = { $shortest }–{ $longest }
tui-terms-dv-top = Most docs
tui-terms-dv-comparison = Against terms
tui-terms-dv-comparing = comparing… { $read } read
tui-terms-dv-both = In both
tui-terms-dv-only-doc-values = Doc values only
tui-terms-dv-only-terms = Terms only
tui-terms-dv-first-doc-values = dv only: { $values }
tui-terms-dv-first-terms = terms only: { $values }
tui-terms-walk = ord { $ords }

## The documents screen (3). $key, $keys, $enter and $esc are keys' names.

tui-documents-pinned-segment = segment { $segment }
tui-documents-no-documents = The index has no documents.
tui-documents-cannot-read = Can't read it: { $error }
tui-documents-hit-of = { $index } of { $count }  { $keys } steps
tui-documents-fields-shown = { $shown } of { $count }, { $key } shows all
tui-documents-seeks = { $key } seeks
tui-documents-no-match = no match
tui-documents-matches-failed = can't find the matches
tui-documents-finding-matches = finding matches…
tui-documents-matches-in = matches in { $count }
tui-documents-more = (+{ $count } more)
tui-documents-dv = dv:
tui-documents-details = Details
tui-documents-norm-length = length { $length }{ $boost ->
    [yes] { " " }at boost 1
   *[no] { "" }
}
tui-documents-matches-line = { $count } in { $values }, offsets from { $source }, { $key } views them
tui-documents-cannot-find-them = can't find them: { $error }
tui-documents-cut-at = (cut at { $size })
tui-documents-hit-doc = doc { $index } of { $count } ({ $keys })
tui-documents-cannot-read-positions = can't read the positions: { $error }
tui-documents-no-positions = no positions indexed
tui-documents-value-cut = cut at { $cut } of { $size }, { $key } views it whole
tui-documents-views-whole = { $key } views it whole
tui-documents-vector-length = length { $length }, { $nearest } finds the nearest, { $node } its graph node
tui-documents-loads-it = { $key } loads it
tui-documents-not-read = not read
tui-documents-cannot-read-it = can't read it: { $error }
tui-documents-rebuild-hint = { $key } rebuilds { $what ->
    [both] the terms and points
    [points] the points
   *[terms] the terms
} it was indexed with
tui-documents-esc-stops = { $key } stops
tui-documents-go-to = Go to document
tui-documents-go-to-hint = 0 to { $last }; { $enter } goes there, { $esc } cancels.

## The value viewer (v). $part is the delimiter that an escape is in, as a key.

tui-viewer-mode-text = text
tui-viewer-mode-hex = hex
tui-viewer-mode-json = json
tui-viewer-mode-delimited = delimited
tui-viewer-of = { $index } of { $count }
tui-viewer-rows = rows { $from }–{ $to } of { $rows }
tui-viewer-doc-value = { $type } doc value
tui-viewer-nothing = Document { $doc } has nothing in { $field }.
tui-viewer-vector = { $encoding } vector
tui-viewer-go-analyze = analyze this value
tui-viewer-not-copied = Not copied: the whole value is not in.
tui-viewer-copied = Copied { $size } as { $mode } (OSC 52){ $large ->
    [yes] ; terminals may drop copies this large
   *[no] { "" }
}.
tui-viewer-cut-failed = Cut; can't fetch it whole: { $error }
tui-viewer-cut-fetching = Cut at { $size } of { $full }; fetching it whole…
tui-viewer-match = match { $index } of { $count }
tui-viewer-matches-hidden = { $key } shows them
tui-viewer-type-delimiter = type a delimiter
tui-viewer-escapes = Escapes \t \n \xHH \u{ "{" }H…{ "}" }; no key/value: empty
tui-viewer-escape-at-end = { $part }: a \ at the end needs a character after it.
tui-viewer-escape-unknown = { $part }: unknown escape \{ $escape }; \\ is a backslash.
tui-viewer-escape-x = { $part }: \x takes two hex digits from 00 to 7f.
tui-viewer-escape-u = { $part }: \u takes a character code in hex in braces, such as \u{ "{" }1f{ "}" }.

## The search screen (5). $key and the other variables named after what their key does are keys' names.

tui-feature-other-modes = Other modes
tui-feature-browse = Browse
tui-search-digits-only = digits only
tui-search-go-document = document { $doc }
## The jumps of a hint why a document doesn't match (ADR 0162); $key is g and a letter.
tui-search-go-term = { $term } in { $field }
tui-search-go-field = { $field } of doc { $doc }
tui-search-why-go-term = { $key } shows { $term } in { $field } on the terms screen.
tui-search-why-go-field = { $key } shows { $field } of doc { $doc }.
tui-search-hits = Hits
tui-search-no-doc-values = No field has doc values, so there is nothing to search. { $key } switches the mode.
tui-search-no-vectors = No field has KNN vectors, so there is nothing to search. { $key } switches the mode.
tui-search-no-postings = No field has postings, so there is nothing to search.
tui-search-hint = Press { $key } to type a query.
tui-search-hint-like = Press { $key } to type a document id, or { $like } on the documents screen.
tui-search-hint-like-text = Press { $key } to type a text to find documents like it.
tui-search-hint-regex = Press { $key } to type a regular expression.
tui-search-hint-doc-values = Press { $key } to type a value, several values, a range, or a prefix.
tui-search-hint-knn = Press { $key } to type a document id or a [vector], or { $knn } on the documents screen.
tui-search-exact-count = exact count
tui-search-count-to-1000 = count to 1000
tui-search-title-classic = Classic query · default field { $field }
tui-search-title-standard = Standard query · default field { $field }
tui-search-title-term = Term · field { $field }
tui-search-title-like = More like this document
tui-search-title-like-text = More like this text
tui-search-title-regex = Regex over stored values · fields { $fields }
tui-search-all-fields = all
tui-search-ignore-case = ignore case
tui-search-match-case = match case
tui-search-deleted-too = deleted docs too
tui-search-title-knn = KNN
tui-search-exact = exact
tui-search-approximate = approximate
tui-search-title-doc-values = Doc values · field { $field } ({ $type })
tui-search-type-none = none
tui-search-encoding-hex = hex
tui-search-encoding-text = text
tui-search-where = where
tui-search-filter-hint = { $key } types a filter in classic syntax, default field { $field }
tui-search-cannot-read-target = Can't read the target
tui-search-cannot-read-values = Can't read the values
tui-search-failed = Search failed
tui-search-searching = searching… { $percent }%
tui-search-sorted-by = sorted by
tui-search-cannot-read-more = can't read more
tui-search-first-only = first { $count } only
tui-search-no-match = No document matches.
tui-search-explanation = Explanation of doc { $doc }
tui-search-explanation-pinned = Explanation of doc { $doc } · pinned
tui-search-explanation-compared = Explanation of doc { $doc } · pinned { $pinned }
tui-search-pinned-hint = { $key } on another hit compares it with this one.
tui-search-compare-scores = doc { $pinned }: { $pinned-score } · doc { $shown }: { $shown-score } · Δ { $difference }
tui-search-compare-clause = Clause
tui-search-compare-doc = doc { $doc }
tui-search-pinned-doc = Pinned: doc { $doc }
tui-search-shown-doc = Shown: doc { $doc }
tui-search-explain-doc = Explain doc
tui-documents-search-first = Search first
tui-search-about-regex = A Java regular expression, found anywhere in each stored text value and in each binary value that is UTF-8, for example:
tui-search-about-regex-slow = Every document is read, which is slow on a large index: { $key } stops the scan.
tui-search-about-regex-keys = { $case } ignores case · { $deleted } scans deleted documents too · { $fields } chooses the fields
tui-search-about-classic = Classic syntax, for example:
tui-search-about-standard = Standard syntax: the classic one, plus point fields, for example:
tui-search-about-standard-points = Point fields need the type of their values: { $key } sets it.
tui-search-about-term = The line is one term of the field, as it is: nothing is analyzed or split.
tui-search-about-doc-values = Doc values: one value, several values, a range, or a prefix, for example:
tui-search-about-doc-values-more = A prefix is for bytes and stands alone; * matches any value, "kit*" is a value. Numbers are read as { $number } says, as the documents screen's { $format } shows them; { $hex } reads bytes as hex. A document matches if any of its values does. Every value of the field is read, and a BINARY field is scanned: { $esc } stops it.
tui-search-about-knn = KNN: the documents whose vectors are nearest to a target, for example:
tui-search-about-knn-more = A document id takes that document's vector; a vector in brackets has the field's dimension, floats or bytes from -128 to 127. { $k } sets how many the graph search finds; { $exact } scores every document with a vector instead, exactly, best first. { $filter } filters in classic syntax; { $parser } and { $operator } set its parser options and operator. { $recall } checks how many of the exact k nearest the graph search finds: for the line's target, or with a blank line for { $sample } documents spread over the segments.
tui-search-about-like = More like this: the line is a document id. Its terms come from each field's term vector, or else from its stored text, analyzed with the analyzer of the analysis screen (6). { $key } chooses the fields and the limits.
tui-search-about-like-text = More like this: the line is a text. Each chosen field analyzes it with the analyzer of the analysis screen (6), and the best terms of all fields make the query. { $key } chooses the fields and the limits.
tui-search-like-no-terms-doc = No term of the document passed the limits ({ $key }), or its fields have neither a term vector nor stored text.
tui-search-like-no-terms-text = No term of the text passed the limits ({ $key }), or none is in the chosen fields.
tui-search-like-source = { $mark } marks document { $doc }, the source.
tui-search-explain-hint = { $key } explains the selected hit.
tui-search-like-column-score = score
tui-search-like-column-field = field
tui-search-like-column-term = term
tui-search-highlights-any-field = highlight any field's terms
tui-search-highlights-off = no highlights
tui-search-highlights-text-field = terms of the field
tui-search-highlights-text-any-field = terms of any field
tui-search-highlights-text-off = off
tui-search-highlights-of = Highlights of doc { $doc }
tui-search-cannot-view-matches = Can't view the matches: { $error }
tui-search-finding-every-match = Finding every match in { $value }…
tui-search-views-value = { $key } views { $value } with every match marked.

## The update check at start (ADR 0171)

tui-update-title = Updates
tui-update-question = Check for a newer leia at each start? leia asks GitHub for its latest release and sends only its version.
tui-update-yes = check at start
tui-update-no = don't check
tui-update-later = ask next time
tui-key-update-check = update check
tui-notice-update-check-on = Update check at start: on
tui-notice-update-check-off = Update check at start: off
tui-update-marker = ↑ leia { $version }
tui-update-found = Newer release: leia { $version }, { $url }
tui-about-update-check = Updates
tui-about-update-check-on = checked at start (U)
tui-about-update-check-off = not checked (U)
tui-about-update-check-unset = not chosen (U)
tui-about-update-check-found = { $state }; newer: leia { $version }, { $url }
