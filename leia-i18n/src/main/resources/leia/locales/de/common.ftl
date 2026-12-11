### Die Wörter, die die TUI und die GUI teilen.

-leia = leia

### Die Regeln stehen am Kopf von en/common.ftl.

## Was die Postings eines Felds enthalten (IndexOptions)

common-postings-docs = Docs
common-postings-docs-and-freqs = Freqs
common-postings-docs-and-freqs-and-positions = Positions
common-postings-docs-and-freqs-and-positions-and-offsets = Offsets
common-postings-docs-and-custom-freqs = eigene Freqs

## Die DocValues eines Felds (DocValuesType)

common-doc-values-numeric = numerisch
common-doc-values-binary = binär
common-doc-values-sorted = sortiert
common-doc-values-sorted-numeric = sortiert numerisch
common-doc-values-sorted-set = sortierte Menge

## Die Vektoren eines Felds (VectorEncoding, VectorSimilarity)

common-vector-encoding-float32 = Float
common-vector-encoding-byte = Byte
common-vector-similarity-euclidean = euklidisch
common-vector-similarity-dot-product = Skalarprodukt
common-vector-similarity-cosine = Kosinus
common-vector-similarity-maximum-inner-product = maximales inneres Produkt

## Was ein Feld hat, in einer Liste seiner Strukturen

common-field-not-indexed = nicht indiziert
common-field-payloads = Payloads
common-field-norms = Norms
common-field-term-vectors = Term-Vektoren
common-field-doc-values = DocValues ({ $type })
common-field-points = Punkte { $points }
common-field-vectors = Vektoren { $vector }
common-field-stored-only = nur stored

## Die Orte: die Ansichten und Fenster der TUI, die Seitenleiste der GUI

common-place-open = Öffnen
common-place-overview = Übersicht
common-place-terms = Terms
common-place-documents = Dokumente
common-place-search = Suche
common-place-commits = Commits
common-place-check = Prüfung
common-place-analysis = Analyse
common-place-converter = Konverter
common-place-runtimes = Runtimes
common-place-jars = Jars
common-place-log = Log
common-place-remote = Remote

## Ja und nein, als Wert

common-yes = ja
common-no = nein

## Ein Commit und seine Segmente

common-commits-documents = { $count ->
    [0] Keine Dokumente
    [one] Dokument { $first }
   *[other] Dokumente { $first }–{ $last }
}
common-commits-overlays = { $fields ->
    [one] { $fields } Feld
   *[other] { $fields } Felder
}, { $layers ->
    [one] { $layers } Schicht
   *[other] { $layers } Schichten
}
common-commits-timestamp = { $value } ({ $time } UTC)
common-commits-format-postings = Postings
common-commits-format-doc-values = DocValues
common-commits-format-knn-vectors = KNN-Vektoren

## Die Stufen des Logs (LogLevel), wie java.util.logging sie nennt, so wie die Zeilen von leia.log

common-log-level-severe = SEVERE
common-log-level-warning = WARNING
common-log-level-info = INFO
common-log-level-config = CONFIG
common-log-level-fine = FINE
common-log-level-finer = FINER
common-log-level-finest = FINEST

## Woher ein Mirror kam (MirrorOrigin), nach seiner URL

common-mirror-origin =
    { $origin ->
        [property] { " " }(-Dleia.download.url)
        [option] { " " }(--download-url)
        [saved] { " " }(zuletzt gewählt)
        [file] { " " }(Datei mirrors)
        [typed] { " " }(eingegeben)
       *[built-in] { "" }
    }

## Wie eine Zahl der DocValues gelesen wird (DocValuesNumber)

common-number-long = Long
    .title = Long
common-number-double = Double-Bits
    .title = Double-Bits
common-number-sortable-double = sortierbares Double
    .title = Sortierbares Double
common-number-float = Float-Bits
    .title = Float-Bits
common-number-sortable-float = sortierbares Float
    .title = Sortierbares Float

## Wie ein Punkt gelesen wird (PointEncoding)

common-point-int = Int
    .title = Int
common-point-long = Long
    .title = Long
common-point-float = Float
    .title = Float
common-point-double = Double
    .title = Double
common-point-lat-lon = Lat/Lon
    .title = Lat/Lon
common-point-inet = Inet
    .title = Inet
common-point-hex = Hex
    .title = Hex

## Wie die Installation einer Runtime endete (InstallResultKind)

common-install-result-installed = installiert
    .title = Installiert
common-install-result-failed = fehlgeschlagen
    .title = Fehlgeschlagen
common-install-result-cancelled = abgebrochen
    .title = Abgebrochen
common-install-runtime = { $folder }: { $result }
common-install-runtime-failed = { $folder }: { common-install-result-failed }: { $reason }
common-install-removed = { $files ->
    [one] { $files } Datei
   *[other] { $files } Dateien
} entfernt, { $size }

## Eine Anzahl mit ihrem Substantiv ($count)

common-count-docs = { $count ->
    [one] { $count } Dokument
   *[other] { $count } Dokumente
}
common-count-segments = { $count ->
    [one] { $count } Segment
   *[other] { $count } Segmente
}
common-count-threads = { $count ->
    [one] { $count } Thread
   *[other] { $count } Threads
}
common-count-jars = { $count ->
    [one] { $count } Jar
   *[other] { $count } Jars
}
common-count-files = { $count ->
    [one] { $count } Datei
   *[other] { $count } Dateien
}
common-count-fields = { $count ->
    [one] { $count } Feld
   *[other] { $count } Felder
}
common-count-words = { $count ->
    [one] { $count } Wort
   *[other] { $count } Wörter
}
common-count-stop-words = { $count ->
    [one] { $count } Stoppwort
   *[other] { $count } Stoppwörter
}

## Der Eintrag der Lizenz in Über (die TUI und die GUI zeigen ihn gleich)

common-about-licensed = leia steht unter der Apache License, Version 2.0: { $url }

## Der Titel des Export-Dialogs, in beiden Frontends

common-export-title = Exportieren
common-export-title-terms = Terms von { $field } exportieren
common-export-title-document = Dokument { $doc } als JSON exportieren

## Trennzeichen und Format eines Term-Exports, mitten in der Zeile; .title für sich

common-export-delimiter-tab = Tab
    .title = Tab
common-export-delimiter-comma = Komma
    .title = Komma
common-export-delimiter-space = Leerzeichen
    .title = Leerzeichen
common-export-format-full = vollständig
    .title = Vollständig
common-export-format-luke = Luke
    .title = Luke

## Die Flags eines Dokumentfelds, in Worten

common-flag-indexed = indiziert
common-flag-norm = Norm
common-flag-payloads = Payloads
common-flag-stored = stored
common-flag-term-vector = Term Vector
common-flag-doc-values = DocValues
common-flag-points = Points
common-flag-knn-vector = KNN-Vektor
common-flag-none = keine

## Woher die Offsets eines Highlights kamen (OffsetSource), mitten in der Zeile

common-offsets-postings = den Postings
common-offsets-term-vector = dem Term Vector
common-offsets-postings-and-term-vector = den Postings und dem Term Vector
common-offsets-analysis = der Analyse
common-offsets-none = nirgends: keine Terms

## Der Wert eines Dokuments in der Analyse, wie sie nennt, was sie analysiert

common-analysis-doc-value = Doc { $doc } · { $field }

## Die Worte, die beide Frontends gleich zeigen

common-column-docs = Dokumente
common-column-doc = Doc
common-column-size = Größe
common-column-deleted = Gelöscht
common-column-name = Name
common-column-file = Datei
common-column-codec = Codec
common-column-lucene = Lucene
common-column-segments = Segmente
common-column-user-data = User Data
common-column-postings = Postings
common-column-doc-values = DocValues
common-column-terms = Terms
common-column-stored = Stored
common-column-field = Feld
common-column-fields = Felder
common-column-base = Basis
common-column-generation = Gen.
common-column-index = Index
common-column-flags = Flags
common-column-norm = Norm
common-column-indexed = Indiziert
common-column-points = Points
common-column-term = Term
common-column-freq = Freq.
common-column-document = Dokument
common-column-score = Score
common-column-value = Wert
common-column-vector = Vektor
common-column-matches = Treffer
common-column-position = Pos.
common-column-offsets = Offsets
common-column-type = Typ
common-column-level = Eb.
common-column-ord = Ord
common-column-top = Top
common-column-recall = Recall
common-column-missed = Verfehlt
common-column-rank = Rang
common-column-exact-score = Exakter Score
common-column-sorted-by = Sortiert nach
common-sum-doc-freq = Σ Doc-Freq
common-sum-term-freq = Σ Term-Freq.
common-count-indexes = { $count ->
    [one] { $count } Index
   *[other] { $count } Indizes
}
common-count-runtimes = { $count ->
    [one] { $count } Runtime
   *[other] { $count } Runtimes
}
common-count-terms = { $count ->
    [one] { $count } Term
   *[other] { $count } Terms
}
common-count-points = { $count ->
    [one] { $count } Point
   *[other] { $count } Points
}
common-count-nodes = { $count ->
    [one] { $count } Knoten
   *[other] { $count } Knoten
}
common-count-vectors = { $count ->
    [one] { $count } Vektor
   *[other] { $count } Vektoren
}
common-count-values = { $count ->
    [one] { $count } Wert
   *[other] { $count } Werte
}
common-count-items = { $count ->
    [one] { $count } Element
   *[other] { $count } Elemente
}
common-count-matches = { $count ->
    [one] { $count } Treffer
   *[other] { $count } Treffer
}
common-language = Sprache
common-language-chosen = { $name } ({ $code })
common-language-chosen-by = { $name } ({ $code }, { $source })
common-language-unknown = Sprache { $code } aus { $source } unbekannt: stattdessen Englisch
# Why a language's file was left out whole (ADR 0155 §8), one per reason of leia's Fluent subset.
common-locale-problem-syntax = Syntaxfehler
common-locale-problem-function = Funktionsaufruf
common-locale-problem-term-arguments = Term mit Argumenten
common-locale-problem-term-attribute = Attribut eines Terms verwendet
common-locale-problem-selector = Select ohne Variable
common-locale-problem-no-default = Select ohne genau einen Default
common-locale-problem-number-literal = Zahlenliteral
common-locale-problem-duplicate = ID doppelt
common-locale-problem-plural-rule = Plural-Regel unlesbar
common-locale-problem-unreadable = nicht als UTF-8 lesbar
common-locale-problem-bad-code = kein Sprachcode
common-feature-top-terms = Häufigste Terms
common-feature-filter = Filter
common-feature-more-like-this = More Like This
common-feature-explain = Erklären
common-feature-highlight = Hervorheben
common-feature-stored-fields = StoredFields
common-feature-reopen = Neu öffnen
common-stop-words-title = Automatische Stoppwörter
common-about-tab = Über
common-open-title = Index öffnen
common-path = Pfad
common-reopening = Wird neu geöffnet…
common-reopen-failed = Neu öffnen fehlgeschlagen: { $error }
common-opening = Wird geöffnet…
common-directory = Directory
common-bytes-of = { $done } von { $total }
common-failed = fehlgeschlagen
common-queued = wartet
common-analyzer-char-filters = Char-Filter
common-analyzer-token-filters = Token-Filter
common-check-level = Stufe
common-check-threads = Threads
common-starting = Wird gestartet…
common-convert-failed = Kopie fehlgeschlagen.
common-convert-into = Nach
common-convert-target = Lucene { $version } ({ $runtime })
common-convert-looking = Runtimes für eine Kopie werden gesucht…
common-convert-norms = Norms
common-convert-planning = Kopie wird geplant…
common-check-listing = Segmente werden aufgelistet…
common-commits-reading = Commits werden gelesen…
common-commits-could-not-read = Nicht lesbar:
common-commits-unreadable = Nicht lesbar: { $error }
common-commits-reading-commit = Commit wird gelesen…
common-commits-generation = Generation { $generation } · Version { $version } · Lucene { $lucene }
common-reader = Reader
common-commits-lucene-codec = Lucene { $version } · Codec { $codec }
common-commits-deleted = { $count } gelöscht
common-commits-soft-deleted = { $count } soft-gelöscht
common-commits-merge-hints = Hinweise zum Zusammenführen
common-commits-disk-usage = Speicherplatz
common-unknown = unbekannt
common-commits-no-index-sort = Dokument-ID (keine Index-Sortierung)
common-commits-diagnostics = Diagnose
common-commits-attributes = Attribute
common-commits-codec-formats = Formate des Codecs
common-commits-field-formats = Formate der Felder
common-commits-format-stored-fields = StoredFields
common-commits-format-term-vectors = Term Vectors
common-commits-format-norms = Norms
common-commits-format-points = Points
common-commits-format-field-infos = Field Infos
common-commits-format-segment-info = Segment Info
common-commits-format-live-docs = Live Docs
common-commits-format-compound = Compound
common-commits-file-missing = fehlt
common-none = keine
common-hnsw-graph = HNSW-Graph
common-deleted = gelöscht
common-terms-entry = Einstieg
common-terms-top-level = oberste L{ $level }
common-terms-neighbours = Nachbarn
common-documents-of-range = von 0–{ $last }
common-documents-in-index = in { $index }
common-go-to = Wechseln zu
common-documents-enter-number = Zahl von 0 bis { $last } eingeben.
common-finding-matches = Treffer werden gesucht…
common-documents-field-has = Feld hat
common-as = als { $format }
common-view = Ansehen
common-term-vector = Term Vector
common-rebuilt = Rekonstruiert
common-rebuild = Rekonstruieren
common-viewer-delimited = Getrennt
common-viewer-items-empty = Elemente: Trennzeichen eingeben.
common-viewer-not-json = Kein JSON: { $error }.
common-viewer-marked = ({ $marked } von { $count } markiert)
common-viewer-items = Elemente
common-viewer-key-value = Schlüssel/Wert
common-analysis-no-runtime = Keine geladene Runtime kann analysieren
common-analyzer-stop-words = Stoppwörter
common-analyzer = Analyzer
common-analysis-step-text = Text
common-analysis-text-after = Text nach { $step }
common-stop-words-percent = % der Dokumente
common-analyzer-default-own = Standard des Analyzers
common-analyzer-stem-exclusions = Stem-Ausnahmen
common-analyzer-token-length = Tokenlänge
common-analyzer-stem-overrides = Stem-Overrides
common-analyzer-locale = Locale
common-analyzer-root = root
common-analyzer-strength = Stärke
common-analyzer-decomposition = Zerlegung
common-analyzer-default-search = Standard: search
common-analyzer-mode = Modus
common-analyzer-default-discard = Standard: discard
common-analyzer-unknown-words = Unbekannte Wörter
common-analyzer-default-index = Standard: index
common-analyzer-tokenizer = Tokenizer
common-analyzer-shingles = Shingles
common-analyzer-token-limit = Token-Limit
common-analyzer-user-dictionary = Benutzerwörterbuch
common-search-scoring = Similarity und Sortierung
common-search-fields-per-hit = StoredFields je Treffer
common-search-total-in = { $total } in { $ms } ms
common-search-stopped = abgebrochen
common-search-checking = wird geprüft…
common-search-perfect = Perfekt
common-search-recall-mean = { $mean } im Mittel, { $lowest } am niedrigsten
common-search-nothing-missed = Approximative Suche fand alle exakt nächsten Dokumente.
common-search-missed-doc = #{ $rank } Doc { $doc }
common-search-explaining = Wird erklärt…
common-search-explain-hit = Treffer { $rank } der Suche.
common-search-explain-no-match = Kein Treffer: passt nicht zur Abfrage.
common-search-explain-beyond = Passt, aber nicht unter den geladenen Treffern.
## Warum ein Dokument nicht trifft (SE-15, ADR 0162): die Überschrift und die Suche, solange sie läuft.
common-search-why = Warum nicht
common-search-why-looking = Ursache wird gesucht…
common-search-why-rebuilding = Terms des Dokuments werden rekonstruiert: { $scanned } von { $total }…
common-search-why-none = Keine wahrscheinliche Ursache gefunden.
common-search-offsets-from = Offsets aus { $source }
common-search-query = Query
common-search-parsed = Geparst
common-search-rewritten = Umgeschrieben
common-search-similarity = Similarity
common-search-like = Like
common-search-options = Optionen
common-search-scan = Scan
common-search-phrase-slop = Phrasen-Slop
common-search-leading-wildcard = Wildcard am Anfang
common-search-position-increments = Positionsinkremente
common-search-split-whitespace = An Leerraum teilen
common-search-like-fields = Felder, aus denen Terms kommen
common-search-min-term-freq = Min. Termfrequenz
common-search-min-doc-freq = Min. Dokumentfrequenz
common-search-max-query-terms = Max. Terms der Query
common-search-boost = Nach Score boosten
common-search-sort-by = Sortieren nach
common-search-then-by = Dann nach
