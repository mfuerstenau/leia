### The words that the TUI and the GUI share.

-leia = leia

### How the words are written: a key is common-<family>-<value>; a value of an enum that the views
### carry is its name in lower case with dashes, so IndexOptions.DOCS_AND_FREQS is
### common-postings-docs-and-freqs. The rules of tui.ftl hold here too.

## What a field's postings hold (IndexOptions)

common-postings-docs = docs
common-postings-docs-and-freqs = freqs
common-postings-docs-and-freqs-and-positions = positions
common-postings-docs-and-freqs-and-positions-and-offsets = offsets
common-postings-docs-and-custom-freqs = custom freqs

## A field's doc values (DocValuesType)

common-doc-values-numeric = numeric
common-doc-values-binary = binary
common-doc-values-sorted = sorted
common-doc-values-sorted-numeric = sorted numeric
common-doc-values-sorted-set = sorted set

## A field's vectors (VectorEncoding, VectorSimilarity)

common-vector-encoding-float32 = float
common-vector-encoding-byte = byte
common-vector-similarity-euclidean = euclidean
common-vector-similarity-dot-product = dot product
common-vector-similarity-cosine = cosine
common-vector-similarity-maximum-inner-product = maximum inner product

## What a field has, in a list of its structures

common-field-not-indexed = not indexed
common-field-payloads = payloads
common-field-norms = norms
common-field-term-vectors = term vectors
common-field-doc-values = { $type } doc values
common-field-points = points { $points }
common-field-vectors = vectors { $vector }
common-field-stored-only = stored only

## The places: the TUI's screens and windows, the GUI's sidebar

common-place-open = Open
common-place-overview = Overview
common-place-terms = Terms
common-place-documents = Documents
common-place-search = Search
common-place-commits = Commits
common-place-check = Check
common-place-analysis = Analysis
common-place-converter = Converter
common-place-runtimes = Runtimes
common-place-jars = Jars
common-place-log = Log
common-place-remote = Remote

## Yes and no, as a value

common-yes = yes
common-no = no

## A commit and its segments (the view's data, worded alike in both frontends)

common-commits-documents = { $count ->
    [0] No documents
    [one] Document { $first }
   *[other] Documents { $first }–{ $last }
}
common-commits-overlays = { $fields ->
    [one] { $fields } field
   *[other] { $fields } fields
}, { $layers ->
    [one] { $layers } layer
   *[other] { $layers } layers
}
common-commits-timestamp = { $value } ({ $time } UTC)
common-commits-format-postings = postings
common-commits-format-doc-values = doc values
common-commits-format-knn-vectors = KNN vectors

## The log's levels (LogLevel), as java.util.logging names them, which leia.log's lines show too

common-log-level-severe = SEVERE
common-log-level-warning = WARNING
common-log-level-info = INFO
common-log-level-config = CONFIG
common-log-level-fine = FINE
common-log-level-finer = FINER
common-log-level-finest = FINEST

## Where a mirror came from (MirrorOrigin), after its URL, with its space; leia's own list says nothing

common-mirror-origin =
    { $origin ->
        [property] { " " }(-Dleia.download.url)
        [option] { " " }(--download-url)
        [saved] { " " }(chosen last)
        [file] { " " }(mirrors file)
        [typed] { " " }(typed)
       *[built-in] { "" }
    }

## How a doc values number reads (DocValuesNumber): the value mid-line, .title in a list of them

common-number-long = long
    .title = Long
common-number-double = double bits
    .title = Double bits
common-number-sortable-double = sortable double
    .title = Sortable double
common-number-float = float bits
    .title = Float bits
common-number-sortable-float = sortable float
    .title = Sortable float

## How a point reads (PointEncoding): the value mid-line, .title in a list of them

common-point-int = int
    .title = Int
common-point-long = long
    .title = Long
common-point-float = float
    .title = Float
common-point-double = double
    .title = Double
common-point-lat-lon = lat/lon
    .title = Lat/lon
common-point-inet = inet
    .title = Inet
common-point-hex = hex
    .title = Hex

## How the install of a runtime ended (InstallResultKind): the value mid-line, .title on its own.
## $folder is the runtime's folder, such as lucene9; $result one of the results, as a key; $reason
## why it failed.

common-install-result-installed = installed
    .title = Installed
common-install-result-failed = failed
    .title = Failed
common-install-result-cancelled = cancelled
    .title = Cancelled
common-install-runtime = { $folder }: { $result }
common-install-runtime-failed = { $folder }: { common-install-result-failed }: { $reason }
common-install-removed = Removed { $files ->
    [one] { $files } file
   *[other] { $files } files
}, { $size }

## A count with its noun ($count), which a frontend writes in the language's groups

common-count-docs = { $count ->
    [one] { $count } doc
   *[other] { $count } docs
}
common-count-segments = { $count ->
    [one] { $count } segment
   *[other] { $count } segments
}
common-count-threads = { $count ->
    [one] { $count } thread
   *[other] { $count } threads
}
common-count-jars = { $count ->
    [one] { $count } jar
   *[other] { $count } jars
}
common-count-files = { $count ->
    [one] { $count } file
   *[other] { $count } files
}
common-count-fields = { $count ->
    [one] { $count } field
   *[other] { $count } fields
}
common-count-words = { $count ->
    [one] { $count } word
   *[other] { $count } words
}
common-count-stop-words = { $count ->
    [one] { $count } stop word
   *[other] { $count } stop words
}

## The licence line of About, which the TUI and the GUI show alike

common-about-licensed = leia is licensed under the Apache License, Version 2.0: { $url }

## The export dialog's title, in both frontends

common-export-title = Export
common-export-title-terms = Export the terms of { $field }
common-export-title-document = Export document { $doc } as JSON

## A term export's delimiter and format, mid-line; .title on its own

common-export-delimiter-tab = tab
    .title = Tab
common-export-delimiter-comma = comma
    .title = Comma
common-export-delimiter-space = space
    .title = Space
common-export-format-full = full
    .title = Full
common-export-format-luke = Luke
    .title = Luke

## A document field's flags, in words

common-flag-indexed = indexed
common-flag-norm = norm
common-flag-payloads = payloads
common-flag-stored = stored
common-flag-term-vector = term vector
common-flag-doc-values = doc values
common-flag-points = points
common-flag-knn-vector = KNN vector
common-flag-none = none

## Where a highlight's offsets came from (OffsetSource), mid-line

common-offsets-postings = the postings
common-offsets-term-vector = the term vector
common-offsets-postings-and-term-vector = the postings and the term vector
common-offsets-analysis = analysis
common-offsets-none = nowhere: no terms

## A document's value on the analysis, as it names what it analyzes

common-analysis-doc-value = doc { $doc } · { $field }

## The words that both frontends show alike

common-column-docs = Docs
common-column-doc = Doc
common-column-size = Size
common-column-deleted = Deleted
common-column-name = Name
common-column-file = File
common-column-codec = Codec
common-column-lucene = Lucene
common-column-segments = Segments
common-column-user-data = User data
common-column-postings = Postings
common-column-doc-values = Doc values
common-column-terms = Terms
common-column-stored = Stored
common-column-field = Field
common-column-fields = Fields
common-column-base = Base
common-column-generation = Gen
common-column-index = Index
common-column-flags = Flags
common-column-norm = Norm
common-column-indexed = Indexed
common-column-points = Points
common-column-term = Term
common-column-freq = Freq
common-column-document = Document
common-column-score = Score
common-column-value = Value
common-column-vector = Vector
common-column-matches = Matches
common-column-position = Pos
common-column-offsets = Offsets
common-column-type = Type
common-column-level = Lvl
common-column-ord = Ord
common-column-top = Top
common-column-recall = Recall
common-column-missed = Missed
common-column-rank = Rank
common-column-exact-score = Exact score
common-column-sorted-by = Sorted by
common-sum-doc-freq = Σ doc freq
common-sum-term-freq = Σ term freq
common-count-indexes = { $count ->
    [one] { $count } index
   *[other] { $count } indexes
}
common-count-runtimes = { $count ->
    [one] { $count } runtime
   *[other] { $count } runtimes
}
common-count-terms = { $count ->
    [one] { $count } term
   *[other] { $count } terms
}
common-count-points = { $count ->
    [one] { $count } point
   *[other] { $count } points
}
common-count-nodes = { $count ->
    [one] { $count } node
   *[other] { $count } nodes
}
common-count-vectors = { $count ->
    [one] { $count } vector
   *[other] { $count } vectors
}
common-count-values = { $count ->
    [one] { $count } value
   *[other] { $count } values
}
common-count-items = { $count ->
    [one] { $count } item
   *[other] { $count } items
}
common-count-matches = { $count ->
    [one] { $count } match
   *[other] { $count } matches
}
common-language = Language
common-language-chosen = { $name } ({ $code })
common-language-chosen-by = { $name } ({ $code }, { $source })
common-language-unknown = Language { $code } of { $source } unknown: English instead
# Why a language's file was left out whole (ADR 0155 §8), one per reason of leia's Fluent subset.
common-locale-problem-syntax = a syntax error
common-locale-problem-function = a function call
common-locale-problem-term-arguments = a term with arguments
common-locale-problem-term-attribute = a term's attribute in use
common-locale-problem-selector = a select on no variable
common-locale-problem-no-default = a select without one default
common-locale-problem-number-literal = a number literal
common-locale-problem-duplicate = an id twice
common-locale-problem-plural-rule = a plural rule leia can't read
common-locale-problem-unreadable = not readable as UTF-8
common-locale-problem-bad-code = no language code
common-feature-top-terms = Top terms
common-feature-filter = Filter
common-feature-more-like-this = More like this
common-feature-explain = Explain
common-feature-highlight = Highlight
common-feature-stored-fields = Stored fields
common-feature-reopen = Reopen
common-stop-words-title = Auto stop words
common-about-tab = About
common-open-title = Open index
common-path = Path
common-reopening = Reopening…
common-reopen-failed = Reopen failed: { $error }
common-opening = Opening…
common-directory = Directory
common-bytes-of = { $done } of { $total }
common-failed = failed
common-queued = queued
common-analyzer-char-filters = Char filters
common-analyzer-token-filters = Token filters
common-check-level = Level
common-check-threads = Threads
common-starting = Starting…
common-convert-failed = The copy failed.
common-convert-into = Into
common-convert-target = Lucene { $version } ({ $runtime })
common-convert-looking = Looking for the runtimes that can write a copy…
common-convert-norms = Norms
common-convert-planning = Planning the copy…
common-check-listing = Listing the segments…
common-commits-reading = Reading the commits…
common-commits-could-not-read = Could not be read:
common-commits-unreadable = Could not be read: { $error }
common-commits-reading-commit = Reading the commit…
common-commits-generation = Generation { $generation } · version { $version } · Lucene { $lucene }
common-reader = Reader
common-commits-lucene-codec = Lucene { $version } · codec { $codec }
common-commits-deleted = { $count } deleted
common-commits-soft-deleted = { $count } soft-deleted
common-commits-merge-hints = Merge hints
common-commits-disk-usage = Disk usage
common-unknown = unknown
common-commits-no-index-sort = document id (no index sort)
common-commits-diagnostics = Diagnostics
common-commits-attributes = Attributes
common-commits-codec-formats = Codec formats
common-commits-field-formats = Field formats
common-commits-format-stored-fields = stored fields
common-commits-format-term-vectors = term vectors
common-commits-format-norms = norms
common-commits-format-points = points
common-commits-format-field-infos = field infos
common-commits-format-segment-info = segment info
common-commits-format-live-docs = live docs
common-commits-format-compound = compound
common-commits-file-missing = missing
common-none = none
common-hnsw-graph = HNSW graph
common-deleted = deleted
common-terms-entry = entry
common-terms-top-level = top L{ $level }
common-terms-neighbours = Neighbours
common-documents-of-range = of 0–{ $last }
common-documents-in-index = in { $index }
common-go-to = Go to
common-documents-enter-number = Enter a number from 0 to { $last }.
common-finding-matches = finding the matches…
common-documents-field-has = Field has
common-as = as { $format }
common-view = View
common-term-vector = Term vector
common-rebuilt = Rebuilt
common-rebuild = Rebuild
common-viewer-delimited = Delimited
common-viewer-items-empty = Items: enter a delimiter.
common-viewer-not-json = Not JSON: { $error }.
common-viewer-marked = ({ $marked } of { $count } marked)
common-viewer-items = Items
common-viewer-key-value = Key/value
common-analysis-no-runtime = No loaded runtime has analysis
common-analyzer-stop-words = Stop words
common-analyzer = Analyzer
common-analysis-step-text = text
common-analysis-text-after = Text after { $step }
common-stop-words-percent = % of the documents
common-analyzer-default-own = default: the analyzer's own
common-analyzer-stem-exclusions = Stem exclusions
common-analyzer-token-length = Token length
common-analyzer-stem-overrides = Stem overrides
common-analyzer-locale = Locale
common-analyzer-root = root
common-analyzer-strength = Strength
common-analyzer-decomposition = Decomposition
common-analyzer-default-search = default: search
common-analyzer-mode = Mode
common-analyzer-default-discard = default: discard
common-analyzer-unknown-words = Unknown words
common-analyzer-default-index = default: index
common-analyzer-tokenizer = Tokenizer
common-analyzer-shingles = Shingles
common-analyzer-token-limit = Token limit
common-analyzer-user-dictionary = User dictionary
common-search-scoring = Similarity and sort
common-search-fields-per-hit = Stored fields per hit
common-search-total-in = { $total } in { $ms } ms
common-search-stopped = stopped
common-search-checking = checking…
common-search-perfect = Perfect
common-search-recall-mean = { $mean } mean, { $lowest } lowest
common-search-nothing-missed = The approximate search found every one of the exact nearest documents.
common-search-missed-doc = #{ $rank } doc { $doc }
common-search-explaining = Explaining…
common-search-explain-hit = Hit { $rank } of the search.
common-search-explain-no-match = Not a hit: it doesn't match the query.
common-search-explain-beyond = Not among the hits fetched, though it matches.
## Why a document doesn't match (SE-15, ADR 0162): the heading, and the look while it runs.
common-search-why = Why not
common-search-why-looking = Looking for why…
common-search-why-rebuilding = Rebuilding the document's terms: { $scanned } of { $total }…
common-search-why-none = No likely cause found.
common-search-offsets-from = offsets from { $source }
common-search-query = Query
common-search-parsed = Parsed
common-search-rewritten = Rewritten
common-search-similarity = Similarity
common-search-like = Like
common-search-options = Options
common-search-scan = Scan
common-search-phrase-slop = Phrase slop
common-search-leading-wildcard = Leading wildcard
common-search-position-increments = Position increments
common-search-split-whitespace = Split on whitespace
common-search-like-fields = Fields to take terms from
common-search-min-term-freq = Min term freq
common-search-min-doc-freq = Min doc freq
common-search-max-query-terms = Max query terms
common-search-boost = Boost by score
common-search-sort-by = Sort by
common-search-then-by = Then by
