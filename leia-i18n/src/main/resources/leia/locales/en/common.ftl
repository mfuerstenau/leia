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
