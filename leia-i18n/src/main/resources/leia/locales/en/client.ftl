### The words that the client puts into the views, as messages (ADR 0155 §6).
###
### How they are written:
### - A key is client-<area>-<what>, and a variable kebab-case.
### - A number that is data, such as a document id, a segment's ordinal or an error code's number,
###   comes as text and shows as it is; a count is a number, shown in the language's groups.
### - A part with arguments of its own is a message of its own, referenced as { client-x }, which
###   gets the caller's arguments: so the variables of a message and those it references differ.
### - A select's variants each start on a line of their own. A variant's leading blanks are
###   dropped, so one that starts with a blank writes it as { " " }, and an empty one is { "" }.
### - No key of a frontend appears here, such as Esc: the frontend adds its own.

## Text that isn't leia's, such as the server's, Lucene's or the OS's, shown as it is.
client-verbatim = { $text }

## A failed call: an expected failure is the server's text, then its code; $headline is the
## code's headline below, for a frontend that shows it above the text ($detail).
client-failure =
    { $failure ->
        [expected] { $detail } ({ $code } { $number })
        [internal] Internal error: { $cause }
       *[unknown] Unknown failure
    }

## The headline of each error code.
client-error-invalid-params = The request is invalid
client-error-internal-error = leia failed internally
client-error-index-not-found = There is nothing at this path
client-error-not-an-index = This is not an index
client-error-unsupported-index-format = leia can't read this index's format
client-error-corrupt-index = The index is corrupt
client-error-no-index-open = No index is open
client-error-index-not-readable = The index can't be read
client-error-field-not-found = The index has no such field
client-error-job-not-found = The job is gone
client-error-doc-not-found = The index has no such document
client-error-term-not-found = There is no such term
client-error-value-not-found = The document has no such value
client-error-commit-not-found = There is no such commit
client-error-invalid-query = The query can't be run
client-error-invalid-analyzer = The analyzer can't be built
client-error-missing-codec = A codec of this index isn't loaded
client-error-no-reader = The index was opened without a reader
client-error-output-not-writable = The file can't be written
client-error-invalid-jar = The jars can't be added
client-error-filter-not-found = The filter is gone
client-error-not-supported = The runtime of this index can't do that
client-error-missing-runtime = No runtime reads this index
client-error-cannot-install = The runtimes can't be installed
client-error-session-not-found = The screen's session is gone

## A path typed that isn't one; $reason is the JDK's.
client-path-invalid = Not a path: { $reason }

## The copy of an index (ADR 0134), in the converter's window and by --convert.
client-convert-starting = Starting the copy…
client-convert-no-target = No runtime that writes is loaded and new enough for this index
client-convert-stopped = Stopped: nothing of the copy is left.
client-convert-written-before-stop = The copy was written before it could be stopped: it is in { $path }.
client-convert-reopened = The index was reopened, which stopped the copy: nothing of it is left.
client-convert-plan-summary =
    { $documents ->
        [one] { $documents } document
       *[other] { $documents } documents
    } in { $segments ->
        [one] { $segments } segment
       *[other] { $segments } segments
    }{ $deleted ->
        [0] { "" }
        [one] ; { $deleted } deleted one dropped
       *[other] ; { $deleted } deleted ones dropped
    }
client-convert-norms-copy = copied
client-convert-norms-recompute = computed anew
## What a field loses to fit one schema: $dropped is the parts dropped, $kept the postings kept,
## each a code that the client sends.
client-convert-change-postings = { $field }: { client-convert-dropped } dropped in { $segment } (only { client-convert-kept } in { $other })
client-convert-dropped =
    { $dropped ->
        [freqs] freqs
        [freqs-positions] freqs and positions
        [freqs-positions-offsets] freqs, positions and offsets
        [freqs-positions-payloads] freqs, positions and payloads
        [freqs-positions-offsets-payloads] freqs, positions, offsets and payloads
        [positions] positions
        [positions-offsets] positions and offsets
        [positions-payloads] positions and payloads
        [positions-offsets-payloads] positions, offsets and payloads
        [offsets] offsets
       *[other] { $dropped }
    }
client-convert-kept =
    { $kept ->
        [docs] docs
        [freqs] freqs
        [positions] positions
       *[other] { $kept }
    }
client-convert-change-norms = { $field }: norms dropped in { $segment } (omitted in { $other })
## What a copy doesn't carry over; $lucene is the version of the copy's Lucene.
client-convert-warning-deleted-dropped =
    { $count ->
        [one] { $count } deleted document is dropped, so the documents after it get new numbers
       *[other] { $count } deleted documents are dropped, so the documents after them get new numbers
    }
client-convert-warning-norms-recomputed = Norms are computed anew from each field's length, as Lucene { $lucene } does; index-time boosts in the old norms are lost
client-convert-warning-trie-numerics = Numeric fields of Lucene before 6 are trie-encoded terms, and stay terms, not points
client-convert-warning-per-field-formats = Per-field formats, such as those of completion fields, become Lucene { $lucene }'s defaults
client-convert-warning-unsorted-segment = { $segment } isn't sorted by the index sort and is sorted on write
client-convert-warning-hnsw-rebuilt = { $field }: the HNSW graph is built anew, with Lucene { $lucene }'s default parameters and no quantization
## Doc values derived from a field's terms (ADR 0166). $kind is the doc values asked for and
## $encoding how the field's terms hold their values, each a code that the client sends.
client-convert-warning-doc-values-several = { $field }: a document with several terms gets the last in term order as its doc value
client-convert-warning-doc-values-unchecked = { $field }: whether a document has several terms is counted only by the copy
client-convert-warning-doc-values-fixed-schema = { $field }: Lucene { $lucene } refuses a later document with { $field } but without these doc values, so its writer must add them
client-convert-warning-doc-values-later-docs = { $field }: a document added later has no value unless its writer adds one
client-convert-doc-values-kind =
    { $kind ->
        [sorted] SORTED
        [int] NUMERIC ints
        [long] NUMERIC longs
        [float] NUMERIC floats
        [double] NUMERIC doubles
       *[other] { $kind }
    }
client-convert-term-encoding =
    { $encoding ->
        [text] text
        [trie_int] trie-encoded ints
        [trie_long] trie-encoded longs
       *[other] { $encoding }
    }
client-convert-doc-values = { $field }: { client-convert-doc-values-kind } doc values from its terms
client-convert-doc-values-into = { $field }: { client-convert-doc-values-kind } doc values from its terms, as { $into }
client-convert-doc-values-outcome =
    { $field }: { $documents ->
        [one] { $documents } document with a value
       *[other] { $documents } documents with a value
    }{ $several ->
        [0] { "" }
        [one] , { $several } with several terms
       *[other] , { $several } with several terms
    }{ $skipped ->
        [0] { "" }
        [one] , { $skipped } term not a number
       *[other] , { $skipped } terms not numbers
    }
## Where a field's schema differs across the segments (ADR 0160), worded with the converter's
## $dropped and $kept. $segments lists the first segments, $more counts the rest; with several
## indexes, each segment is named with its folder, such as a/_0, and $index is the folder.
client-schema-segments =
    { $more ->
        [0] { $segments }
       *[other] { $segments } and { $more } more
    }
client-schema-postings = { client-convert-dropped } in { client-schema-segments }, only { client-convert-kept } in { $other }
client-schema-norms = norms in { client-schema-segments }, omitted in { $other }
client-schema-doc-values = doc values { $value } in { $segment }, { $other-value } in { $other }
client-schema-points = points of { $value } in { $segment }, { $other-value } in { $other } (dimensions×bytes/indexed dimensions)
client-schema-vectors = vectors of { $value } in { $segment }, { $other-value } in { $other }
client-schema-index-sort = index sort { $value } in { $segment }, { $other-value } in { $other }
client-schema-unsorted = not sorted by the index sort: { client-schema-segments }
client-schema-two-soft-deletes = two soft-deletes fields: { $fields }
client-schema-two-soft-deletes-in = two soft-deletes fields in { $index }: { $fields }
client-schema-two-parents = two parent fields: { $fields }
client-schema-two-parents-in = two parent fields in { $index }: { $fields }
## A phase of the copy of a segment.
client-convert-error-doc-values-differ = { $field }: doc values { $value } in { $segment } but { $other-value } in { $other }
client-convert-error-points-differ = { $field }: points of { $value } in { $segment } but { $other-value } in { $other } (dimensions×bytes/indexed dimensions)
client-convert-error-vectors-differ = { $field }: vectors of { $value } in { $segment } but { $other-value } in { $other }
client-convert-error-index-sort-differs = index sort { $value } in { $segment } but { $other-value } in { $other }
client-convert-error-two-soft-deletes-fields = two soft-deletes fields: { $fields }
client-convert-error-two-parent-fields = two parent fields: { $fields }
client-convert-error-points-unsupported = { $field }: points, which Lucene { $lucene } doesn't have
client-convert-error-vectors-unsupported = { $field }: KNN vectors, which Lucene { $lucene } doesn't have
client-convert-error-soft-deletes-unsupported = { $field }: soft deletes, which Lucene { $lucene } doesn't have
client-convert-error-parent-unsupported = { $field }: a parent field of document blocks, which Lucene { $lucene } doesn't record
client-convert-error-index-sort-unsupported = an index sort, which Lucene { $lucene } doesn't have
client-convert-error-too-many-point-dimensions = { $field }: points of { $dimensions } dimensions, more than Lucene { $lucene }'s { $max }
client-convert-error-too-many-vector-dimensions = { $field }: vectors of { $dimensions } dimensions, more than Lucene { $lucene }'s { $max }
client-convert-error-doc-values-not-indexed = { $field }: no segment indexes it, so it has no terms to derive doc values from
client-convert-error-doc-values-present = { $field }: has doc values already
client-convert-error-doc-values-name-taken = { $field }: a field of the index already, so derived doc values can't go under it
client-convert-error-doc-values-twice = { $fields }: doc values derived into it twice
client-convert-error-doc-values-kind = { $field }: { client-convert-doc-values-kind } can't come from { client-convert-term-encoding } in { $segment }
client-convert-phase-norms = norms
client-convert-phase-postings = terms and postings
client-convert-phase-doc-values = doc values
client-convert-phase-points = points
client-convert-phase-vectors = vectors
client-convert-phase-stored-fields = stored fields
client-convert-phase-term-vectors = term vectors
client-convert-phase-merge = merging into one segment
client-convert-phase-commit = committing
client-convert-segment-phase = segment { $segment } of { $segments }: { $phase }
client-convert-progress =
    Copying { client-convert-segment-phase }{ $done ->
        [0] { "" }
        [one] , { $done } item
       *[other] , { $done } items
    }
client-convert-written =
    Wrote { $documents ->
        [one] { $documents } document
       *[other] { $documents } documents
    } in { $segments ->
        [one] { $segments } segment
       *[other] { $segments } segments
    } with Lucene { $lucene } to { $path }

## The export of a field's terms or of a document (ADR 0149). $doc is a document's number.
client-export-reopened = The index was reopened, which stopped the export.
client-export-failed = The export failed
client-export-stream-no-folder = leia has no cache folder to write the export to before it is fetched
client-export-stream-failed = The export can't be written before it is fetched: { $reason }
client-export-terms-running =
    Exporting { $field }: { $terms ->
        [one] { $terms } term
       *[other] { $terms } terms
    }
client-export-terms-done =
    Exported { $terms ->
        [one] { $terms } term
       *[other] { $terms } terms
    } to { $path }
client-export-document-rebuilding = Exporting doc { $doc }: { $scanned } terms and points
client-export-document-rebuilding-of = Exporting doc { $doc }: { $scanned }/{ $total } terms and points
client-export-document-writing = Exporting doc { $doc }: writing…
client-export-document-copied = Copied document { $doc } as JSON, { $size }
client-export-document-exported = Exported document { $doc } to { $path }
## Why a file can't be written; $reason is the OS's, or the message below.
client-export-file-exists = File exists: { $path }
client-export-not-absolute = The path must be absolute: { $path }
client-export-no-directory = No such directory: { $path }
client-export-cannot-resolve = Cannot resolve { $path }: { $reason }
client-export-index-directory = Not writing into the index directory { $path }: leia never changes an index
client-export-symbolic-link = Not writing through a symbolic link: { $path }
client-export-is-directory = Is a directory: { $path }
client-export-cannot-create = Cannot create { $path }: { $reason }
client-export-cannot-write = Cannot write { $path }: { $reason }
client-export-no-such-file = No such file or directory

## A folder listed or made for a path browser (ADR 0156); $reason is the OS's, or
## client-export-no-such-file.
client-paths-cannot-list = Cannot list { $path }: { $reason }
client-paths-bad-name = Not a folder's name: “{ $name }”
client-paths-no-folder = No such folder: { $path }
client-paths-index-folder = Not in the index folder { $path }: leia never changes an index
client-paths-exists = Already there: { $path }
client-paths-cannot-create = Cannot create { $path }: { $reason }

## The runtimes' install (ADR 0080, ADR 0124, ADR 0133, ADR 0148). $folder is a runtime's folder,
## such as lucene9; $error is the JDK's.
client-install-source-central =
    leia downloads these official Lucene jars from Maven Central ({ $central }), unchanged{ client-install-source-others }
client-install-source-mirror =
    leia downloads these official Lucene jars of Maven Central, unchanged, from { $mirror }{ common-mirror-origin }{ client-install-source-others }
client-install-source-others =
    { $others ->
        [0] { "" }
        [one] , or, when a download fails, from { $others } other mirror
       *[other] , or, when a download fails, from { $others } other mirrors
    }
## Why a download from a mirror failed, in a few words. $size and $expected-size are bytes, as data.
client-install-reason =
    { $reason ->
        [http] HTTP { $status }
        [no-answer] no answer within { $seconds } s
        [no-bytes] no bytes for { $seconds } s
        [failed] failed
        [connect] cannot connect
        [connect-detail] cannot connect: { $detail }
        [mismatch] doesn't match: { $size } bytes with SHA-256 { $sha256 }, expected { $expected-size } bytes with SHA-256 { $expected-sha256 }
       *[other] { $detail }
    }
client-install-download-failed =
    { $reason ->
        [mismatch] the download of { $jar } from { $uri } { client-install-reason }
       *[other] cannot download { $jar } from { $uri }: { client-install-reason }
    }
client-install-mirror-failed = { $mirror }: { client-install-reason }
client-install-stopped = { client-install-download-failed }; the download was stopped
## Each mirror's failure follows as a line of its own, client-install-mirror-failed.
client-install-all-mirrors-failed =
    cannot download { $jar } from any of { $mirrors ->
        [one] { $mirrors } mirror
       *[other] { $mirrors } mirrors
    }
client-install-cannot-create = cannot create { $path }, so runtimes/ isn't writable: { $error }
client-install-lacks-resource = leia.jar lacks { $name }; --download-runtimes works only from a complete leia.jar
client-install-cannot-read-resource = cannot read { $name } from leia.jar: { $error }
client-install-cannot-read-list = cannot read the list of { $folder }/{ $name }: { $error }
client-install-no-list = { $folder }/{ $name } in leia.jar has no { $list }
client-install-cannot-write = cannot write { $path }: { $error }
client-install-cannot-download-to = cannot download { $jar } from { $uri } to { $path }: { $error }
client-install-interrupted = interrupted while downloading { $jar } from { $uri }
client-install-cannot-remove-old = cannot remove the old jars of { $path }: { $error }
client-install-cannot-read = cannot read { $path }: { $error }
## Why a file of runtimes/ is unused (ADR 0133).
client-install-unlisted = not in the list of { $adapter }
client-install-unfinished = an unfinished download
client-install-no-such-runtime = no runtime of this leia is called { $folder }
## Why an unused file wasn't removed.
client-install-not-below =
    { $path } isn't { $kind ->
        [folder] a folder
       *[file] a file
    } of { $dir }, and isn't removed
client-install-cannot-remove = cannot remove { $path }: { $error }
client-install-cannot-remove-any = cannot remove: { $error }
client-install-not-a-file = { $path } isn't a file any longer, and isn't removed
client-install-folder-changed = { $path } doesn't hold only a runtime's jars any longer, and isn't removed

## A mirror refused (ADR 0124): why $url can't be one.
client-mirror-problem =
    { $problem ->
        [not-url] '{ $url }' is not a URL: { $reason }
        [not-absolute] '{ $url }' is not an absolute URL with a host, such as { $central }
        [http] '{ $url }' is http, which a proxy may rewrite; use https, or start leia with -D{ $property }=true
        [credentials] '{ $url }' holds credentials, which leia would print; use a mirror without
        [query] '{ $url }' has a query or a fragment, which a Maven path can't follow
       *[not-https] '{ $url }' must be https
    }
client-mirror-line = line { $line }: { client-mirror-problem }
## A mirror left out, and where it was given.
client-mirror-left-out =
    { $source ->
        [property] -Dleia.download.url: { client-mirror-problem }
        [option] --download-url: { client-mirror-problem }
        [file] { $file }, line { $line }: { client-mirror-problem }
       *[unreadable] cannot read { $file }: { $error }
    }

## The runtimes window (ADR 0148). A frontend adds the keys that help on to a hint.
client-runtimes-nothing-to-download = Nothing to download
client-runtimes-nothing-checked = Nothing checked
client-runtimes-nothing-checked-to-remove = Nothing checked
client-runtimes-nothing-to-download-or-remove = Nothing to download, and nothing checked to remove
client-runtimes-present = { $folder } is { client-runtimes-state }; there is nothing to download for it
client-runtimes-state =
    { $state ->
        [loaded] loaded
        [refused] refused
        [restart] loads on restart
       *[complete] complete
    }
client-runtimes-loaded = Loaded { $folder }
client-runtimes-loaded-version = Loaded { $folder } (Lucene { $version })
client-runtimes-restart = { $folder }: restart leia to load it, since jars are loaded already
client-runtimes-refused = Refused { $folder }: { $problem }
client-runtimes-incomplete = { $folder } is still incomplete: { $problem } is missing
client-runtimes-load-failed = Cannot load the runtimes: { client-failure }

## The check screen (ADR 0146). $seconds and $tenths make a duration, such as 2.5 s.
client-check-listing = Listing the segments…
client-check-listing-failed = Cannot list the segments: { client-failure }
client-check-idle =
    Lucene's CheckIndex reports what is broken; it writes nothing, and works without a reader. { $levels ->
        [yes] Levels: 1 checksums, 2 integrity, 3 slow.
       *[no] This Lucene has no levels.
    }
client-check-running =
    Checking… { $lines ->
        [one] { $lines } line
       *[other] { $lines } lines
    } so far.
client-check-failed = The check failed: { client-failure }
client-check-cancelled = Cancelled.
client-check-stopped-by-reopen = Stopped: the index was reopened.
client-check-indexes =
    { $indexes ->
        [one] { $indexes } index
       *[other] { $indexes } indexes
    }
client-check-ok = OK: no problems found in { client-check-indexes } (took { $seconds }.{ $tenths } s)
client-check-bad = BAD: problems in { $bad } of { client-check-indexes } (took { $seconds }.{ $tenths } s)
client-check-segments =
    { $segments ->
        [one] { $segments } segment
       *[other] { $segments } segments
    }
## A checked index in a line; $file is its commit's segments file.
client-check-unreadable = could not be checked
client-check-no-commit = no readable commit
client-check-summary-broken =
    { $file }, { $broken } of { $segments ->
        [one] { $segments } segment
       *[other] { $segments } segments
    } broken, { $lost ->
        [one] { $lost } document
       *[other] { $lost } documents
    } would be lost
client-check-summary-clean = { $file }, { client-check-segments }, no problems
client-check-summary = { $file }, { client-check-segments }
client-check-missing-segments = A commit can't be read: see the output for why.
client-check-too-new = The index was written by a newer Lucene than leia's.
client-check-counter = The commit's counter for segment names is not above every segment's name.
## $segments lists the segments' names.
client-check-not-found = Not in the latest commit: { $segments }
## What a level checks.
client-check-level-checksums = checksums
client-check-level-integrity = integrity
client-check-level-slow = slow

## The commits screen (ADR 0145): where a segment's documents are, as the menu of jumps lists it, or why nowhere.
client-commits-documents = documents of { $segment }
client-commits-no-reader = opened without a reader: no documents to show
client-commits-not-in-commit = { $segment } isn't in the opened commit
## Merge hints (CO-4): what a commit's segments suggest, measured against the defaults of Lucene's
## TieredMergePolicy. $deleted and $docs count documents, $soft the soft-deleted among the deleted,
## $percent and $allowed are percentages, $reclaim, $size and $floor sizes.
client-commits-merge-deletes = { $deleted } of { $docs } documents deleted ({ $percent }%{ $soft ->
        [0] { "" }
       *[other] , { $soft } soft-deleted
    }), more than the { $allowed }% TieredMergePolicy allows by default
client-commits-merge-deletes-reclaim = { client-commits-merge-deletes }: a merge would free about { $reclaim }
client-commits-merge-segments-deletes = { $count ->
        [one] { $count } segment more than { $allowed }% deleted, which TieredMergePolicy favours for merging
       *[other] { $count } segments more than { $allowed }% deleted, which TieredMergePolicy favours for merging
    }
client-commits-merge-too-many = { $count } segments for { $size }, where TieredMergePolicy keeps at most { $allowed } by default{ $small ->
        [0] { "" }
       *[other] ; { $small } below its floor of { $floor }
    }
client-commits-merge-segment-deletes = { $deleted } of { $docs } documents deleted ({ $percent }%{ $soft ->
        [0] { "" }
       *[other] , { $soft } soft-deleted
    }), more than { $allowed }%: TieredMergePolicy favours it for merging
## Disk usage (CO-5): a commit's or a segment's bytes grouped by what their files hold, each group's
## name and share ($percent a percentage); $count counts segments or files, $segments segments.
client-commits-disk-postings = postings
client-commits-disk-doc-values = doc values
client-commits-disk-stored-fields = stored fields
client-commits-disk-norms = norms
client-commits-disk-points = points
client-commits-disk-vectors = KNN vectors
client-commits-disk-term-vectors = term vectors
client-commits-disk-deletions = deletions
client-commits-disk-compound = compound files
client-commits-disk-other = other
client-commits-disk-share = { $percent }%
client-commits-disk-share-tiny = <1%
client-commits-disk-compound-segments = { $segments ->
        [one] { $count } of { $segments } segment in a compound file, whose parts can't be told apart
       *[other] { $count } of { $segments } segments in compound files, whose parts can't be told apart
    }
client-commits-disk-compound-segment = in a compound file, whose parts can't be told apart
client-commits-disk-unsized = { $count ->
        [one] { $count } file without a size, left out
       *[other] { $count } files without a size, left out
    }

## The open window (ADR 0150).
client-open-stats-failed = cannot read the index statistics: { client-failure }

## The documents screen (ADR 0142). $segment is a segment's name, $field a field's.
client-documents-left-segment = left segment { $segment }
client-documents-segment-gone = segment { $segment } is gone
client-documents-first-of-segment = first document of { $segment }
client-documents-last-of-segment = last document of { $segment }
client-documents-no-next-segment = no next segment
client-documents-no-previous-segment = no previous segment
client-documents-no-hnsw = HNSW graph not supported
client-documents-no-vector = no vector in { $field }
client-documents-no-terms = { $field } has no terms
## A jump from the documents screen, as the menu of jumps lists it (ADR 0120).
client-documents-jump-search = search the doc values of { $field }
client-documents-jump-analyze = analyze { $field }
client-documents-jump-commit = commit of segment { $segment }
client-documents-jump-similar = documents like this one
client-documents-jump-nearest = nearest to the vector of { $field }
client-documents-jump-explain = explain doc { $doc } for the search
client-documents-jump-terms = terms of { $field }
client-documents-jump-points = points of { $field }
client-documents-jump-graph = graph node of { $field }
## A feature that the index's runtime lacks, by its name (ADR 0044).
client-feature-search-value = Search value
client-feature-commits = Commits
client-feature-similar = Similar
client-feature-nearest = Nearest
client-feature-explain = Explain
client-feature-terms = Terms
## The filter of the documents (ADR 0032): $label is what it filters by.
client-filter-title =
    filter { $label }{ $deleted ->
        [yes] , deleted too
       *[no] { "" }
    }: { client-filter-state }{ $timed-out ->
        [0] { "" }
        [one] { " " }· { $timed-out } value timed out
       *[other] { " " }· { $timed-out } values timed out
    }{ client-filter-note }
client-filter-state =
    { $state ->
        [building] finding matches… { $percent }%
        [none] no matches
        [at] { $at } of { $matches }
        [not-a-match] not a match, { $matches } in all
        [failed] { client-failure }
        [text] { $text }
       *[count] { client-filter-matches }
    }
client-filter-matches =
    { $matches ->
        [one] { $matches } match
       *[other] { $matches } matches
    }
## Where a step through the matches found none; $range is the segment it stays in.
client-filter-note =
    { $note ->
        [next] { " " }· no next match
        [previous] { " " }· no previous match
        [next-in] { " " }· no next match in { $range }
        [previous-in] { " " }· no previous match in { $range }
       *[none] { "" }
    }
## A field rebuilt from its postings or term vector, and points (ADR 0154).
client-rebuild-starting = rebuilding…
client-rebuild-running = rebuilding… { $scanned } { client-rebuild-unit }
client-rebuild-running-of = rebuilding… { $scanned } of { $total } { client-rebuild-unit }
client-rebuild-unit =
    { $unit ->
        [points] points
        [both] terms and points
       *[terms] terms
    }
client-rebuild-done =
    { $what ->
        [terms] { client-rebuild-terms }
        [points] { client-rebuild-points }
       *[both] { client-rebuild-terms } · { client-rebuild-points }
    }
client-rebuild-terms =
    { $terms ->
        [one] { $terms } term
       *[other] { $terms } terms
    }, from { $source ->
        [term-vector] the term vector
       *[postings] the postings
    }
client-rebuild-points =
    { $points ->
        [one] { $points } point
       *[other] { $points } points
    }
client-rebuild-failed =
    cannot rebuild it: { $reason ->
        [nothing] { client-rebuild-nothing }
        [text] { $text }
       *[failure] { client-failure }
    }
client-rebuild-nothing = the server rebuilt no field

## The search line of doc values (ADR 0074): $text is what was typed.
client-query-prefix-of-numbers = A prefix is for doc values of bytes; numbers take a range.
client-query-range-end = A range ends with ] or { "}" }.
client-query-range-shape = A range is [lower TO upper], with * for no bound.
client-query-empty-values = Type a value, several values, a range, or a prefix.
client-query-prefix-alone = A prefix (ending in *) stands alone on the line.
client-query-after-quote = A closing quote is followed by a space or the end.
client-query-open-quote = A quote is not closed.
client-query-escape = In quotes, \ is followed by " or \.
client-query-not-hex = '{ $text }' is not hex: two of 0-9 and a-f per byte.
## The search line of the nearest vectors (ADR 0063).
client-query-vector-end = A vector ends with ].
client-query-doc-too-large = '{ $text }' is too large for a document id.
client-query-empty-knn = Type a document id, or a vector in brackets such as { $example }.
client-query-no-components = The vector has no components.
client-query-not-decimal = '{ $text }' is not a finite decimal number.
client-query-not-byte = '{ $text }' is not a byte: a vector of bytes takes whole numbers from -128 to 127.

## The search screen (ADR 0143).
client-search-cancelled = Cancelled.
client-search-stopped = Stopped.
client-search-total =
    { $relation ->
        [at-least] at least { $hits } hits
       *[exact] { $hits ->
            [one] { $hits } hit
           *[other] { $hits } hits
        }
    }
client-search-no-match = No match in { $field } of document { $doc }.

## Why a document doesn't match (SE-15, ADR 0162). $field is a field, $term a term, $phrase a phrase
## as Lucene writes it, $similar a field's name; $others lists up to 3 of the document's terms,
## $docs counts documents, $terms terms, $count parts of the query.
client-search-why-no-field = The index has no field { $field }.
client-search-why-no-field-case = The index has no field { $field }, but { $similar }.
client-search-why-not-indexed = { $field } isn't indexed: it has no terms to match.
client-search-why-no-positions = { $field } has no positions, which { $phrase } needs.
client-search-why-nowhere = No document has { $term } in { $field }: the index may be analyzed otherwise.
client-search-why-like-case = The document has { $others } in { $field }, not { $term }: they differ in case or accents only.
client-search-why-like-whole = The document has { $others } in { $field }, not { $term }: the field looks indexed whole.
client-search-why-like-stem = The document has { $others } in { $field }, not { $term }: the stemming may differ.
client-search-why-lacking =
    The document has no { $term } in { $field }, which { $docs ->
        [one] one other document has
       *[other] { $docs } other documents have
    }.
client-search-why-phrase-apart = The document has every term of { $phrase }, though not as the phrase.
client-search-why-field-empty = The document has no terms in { $field }.
client-search-why-unchecked = The document's terms in { $field } weren't checked: { $terms } terms to go through.
client-search-why-unchecked-field = The document's terms in { $field } weren't checked.
client-search-why-more =
    { $count ->
        [one] One more part of the query wasn't checked.
       *[other] { $count } more parts of the query weren't checked.
    }

## The search's settings as its details panel sums them up, each a part that the frontend joins
## with " · " (ADR 0143 §3).
client-parser-leading-wildcards = leading wildcards
client-parser-phrase-slop = phrase slop { $slop }
client-parser-fuzzy-edits = fuzzy max edits { $edits }
client-parser-fuzzy-prefix = fuzzy prefix { $prefix }
client-parser-no-increments = no position increments
client-parser-split-whitespace = split on whitespace
client-parser-auto-phrases = auto phrases
client-parser-dates = dates { $resolution }
client-parser-field-dates = dates { $field }:{ $resolution }
client-parser-locale = locale { $locale }
client-parser-zone = zone { $zone }
client-points-none = no one-dimensional point fields
client-points-field =
    { $field } { $type ->
        [text] text
       *[other] { $type }
    }
client-like-no-field = no field
client-like-field = field { $fields }
client-like-fields = fields { $fields }
client-like-field-count = { $count } fields
client-like-term-freq = term freq ≥ { $min }
client-like-doc-freq = doc freq ≥ { $min }
client-like-doc-freq-range = doc freq { $min } to { $max }
client-like-terms =
    { $terms ->
        [one] { $terms } term
       *[other] { $terms } terms
    }
client-like-boost = boost
client-like-words = words { $min } to { $max }
client-like-words-min = words ≥ { $min }
client-like-words-max = words ≤ { $max }
client-like-stop-words = stop words { $words }
client-like-stop-word-count = { $count } stop words
client-similarity-bm25 = BM25 k1 { $k1 }.{ $k1-hundredths } b { $b }.{ $b-hundredths }
client-similarity-classic = classic TF-IDF
client-similarity-boolean = boolean
## A sort level: $arrow is ↑ or ↓, $extra the type and selector where they aren't the default.
client-sort-score = score
client-sort-score-worst = score ↑
client-sort-doc = doc { $arrow }
client-sort-field =
    { $field }{ $extra }{ $missing ->
        [first] { " " }first
        [last] { " " }last
       *[default] { "" }
    } { $arrow }
client-hit-fields-none = none
client-hit-fields-names = { $names }
client-hit-fields-count = { $shown } of { $all }

## The analysis screen (ADR 0144).
## Why the open index can't find auto stop words.
client-analysis-unsupported =
    { $reason ->
        [no-index] needs an index opened with a reader
        [needs-reader] needs a reader
        [cannot-read-fields] cannot read the index's fields
        [lucene] not for Lucene { $major }.x
       *[this-index] not for this index
    }
client-analysis-too-long = The text is longer than { $max } characters.
## Where the text came from: $label is the frontend's, such as doc 3 · title.
client-analysis-origin =
    { $label }{ $cut ->
        [yes] { " " }· first { $max } characters
       *[no] { "" }
    }
client-analysis-stop-words =
    { $words ->
        [one] { $words } auto stop word
       *[other] { $words } auto stop words
    } in { $fields ->
        [one] { $fields } field
       *[other] { $fields } fields
    }{ $before-reopen ->
        [yes] { " " }(from before the reopen)
       *[no] { "" }
    }
client-stop-words-unsupported = Auto stop words: { client-analysis-unsupported }
client-stop-words-index-changed = Stopped: the index changed.
client-stop-words-stopped = Stopped.
## Whether the analysis's terms are in the shown field (ADR 0159): $state is all, none or some found,
## $missing of the $terms looked up are in no document; $partial is yes when only the first $max were.
client-analysis-in-index =
    { $state ->
        [all] every term in { $field }
        [none] no term in { $field }
       *[some] { $missing } of { $terms } terms not in { $field }
    }{ $partial ->
        [yes] { " " }· first { $max } terms only
       *[no] { "" }
    }

## The terms screen (ADR 0141).
client-terms-no-graph = no graph in this segment
client-terms-walk-start = the walk's first node
client-terms-in-no-document = { $term } is in no document: the terms around it

## A sorted field's doc values compared with its terms (ADR 0167).
client-terms-doc-values-same = the doc values are the terms
client-terms-doc-values-no-terms = no terms: the doc values stand alone
client-terms-doc-values-lowercased = the terms are the doc values lowercased
## $lower of the $checked values only in the doc values looked up are terms once lowercased.
client-terms-doc-values-lowercased-some = { $lower } of { $checked } values only in doc values are terms lowercased
## $lower of the $checked terms only in the terms looked up are doc values once lowercased.
client-terms-doc-values-values-lowercased-some = { $lower } of { $checked } terms only in terms are doc values lowercased
client-terms-doc-values-values-lowercased = the doc values are the terms lowercased
client-terms-doc-values-differ = the doc values differ from the terms

## The analyzer on one line, each part a message (AnalyzerSettings.parts), and the form's values

client-analyzer-standard = standard analyzer
client-analyzer-config = config { $dir }
client-analyzer-shingles = shingles { $sizes }
client-analyzer-max-tokens = at most { $count } tokens
client-analyzer-word-set = { $set ->
    [none] none
    [file] file { $file }
   *[words] { $words }
}
client-analyzer-stop-words = stop words { client-analyzer-word-set }
client-analyzer-stem-exclusions = stem exclusions { client-analyzer-word-set }
client-analyzer-stop-tags = stop tags { client-analyzer-word-set }
client-analyzer-stem-overrides = stem overrides { client-analyzer-word-set }
client-analyzer-token-length = token length { $length }
client-analyzer-user-dictionary = user dictionary { $path }
client-analyzer-mode = mode { $mode }
client-analyzer-decompound = decompound { $mode }
client-analyzer-unknown-words = unknown words { $split }
client-analyzer-unknown-words-split = split into unigrams
client-analyzer-unknown-words-whole = kept whole
client-analyzer-unigrams = { $unigrams ->
    [yes] yes
    [if-no-shingles] only if there are no shingles
   *[no] no
}
client-analyzer-locale-root = root
client-analyzer-decomposition = decomposition { $decomposition }
client-analyzer-japanese-mode-normal = normal
client-analyzer-japanese-mode-search = search
client-analyzer-japanese-mode-extended = extended
client-analyzer-decompound-mode-none = none
client-analyzer-decompound-mode-discard = discard
client-analyzer-decompound-mode-mixed = mixed
client-analyzer-completion-mode-index = index
client-analyzer-completion-mode-query = query
client-analyzer-strength-primary = primary
client-analyzer-strength-secondary = secondary
client-analyzer-strength-tertiary = tertiary
client-analyzer-strength-quaternary = quaternary
client-analyzer-strength-identical = identical
client-analyzer-decomposition-no = none
client-analyzer-decomposition-canonical = canonical
client-analyzer-decomposition-full = full
client-analysis-fields-own = { $count ->
    [one] { $count } field own
   *[other] { $count } fields own
}

## What is wrong with a value typed into the analyzer's form (AnalyzerSettings.parse*); $min and $max
## are the bounds of a whole number
client-analyzer-input-word-file = Enter the word list file's path after @.
client-analyzer-input-stem-file = Enter the dictionary file's path after @.
client-analyzer-input-stem-pair = Enter each override as word=stem.
client-analyzer-input-whole-number = Enter a whole number from { $min } to { $max }.
client-analyzer-input-shingle-size = Enter the size as min-max, such as 2-3, both at least 2.

## A list sorted whole in the client (ADR 0170).

client-sort-too-many = Too many rows to sort: more than { $count }
