### Die Wörter, die die TUI und die GUI teilen.

-leia = leia

### Die Regeln stehen am Kopf von en/common.ftl.

## Was die Postings eines Felds enthalten (IndexOptions)

common-postings-docs = Dok.
common-postings-docs-and-freqs = Häufigkeiten
common-postings-docs-and-freqs-and-positions = Positionen
common-postings-docs-and-freqs-and-positions-and-offsets = Offsets
common-postings-docs-and-custom-freqs = eigene Häufigkeiten

## Die Doc Values eines Felds (DocValuesType)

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
common-field-doc-values = Doc Values ({ $type })
common-field-points = Punkte { $points }
common-field-vectors = Vektoren { $vector }
common-field-stored-only = nur gespeichert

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
common-commits-format-doc-values = Doc Values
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

## Wie eine Zahl der Doc Values gelesen wird (DocValuesNumber)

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
    [one] { $count } Dok.
   *[other] { $count } Dok.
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
