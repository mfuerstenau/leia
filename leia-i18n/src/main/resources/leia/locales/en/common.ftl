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
