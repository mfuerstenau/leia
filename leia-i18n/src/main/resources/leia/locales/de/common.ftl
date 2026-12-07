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
common-place-terms = Terme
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
