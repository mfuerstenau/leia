### Die Wörter, die der Client als Nachrichten in die Ansichten setzt (ADR 0155 §6).
###
### Die Regeln stehen in en/client.ftl. Jeder Text hier ist ein Vorschlag, bis er geprüft ist.

## Text, der nicht von leia ist, etwa vom Server, von Lucene oder vom Betriebssystem, so wie er ist.
client-verbatim = { $text }

## Ein fehlgeschlagener Aufruf: bei einem erwarteten Fehler der Text des Servers, dann sein Code.
client-failure =
    { $failure ->
        [expected] { $detail } ({ $code } { $number })
        [internal] Interner Fehler: { $cause }
       *[unknown] Unbekannter Fehler
    }

## Die Überschrift jedes Fehlercodes.
client-error-invalid-params = Ungültige Anfrage
client-error-internal-error = Interner Fehler
client-error-index-not-found = Nichts unter diesem Pfad
client-error-not-an-index = Kein Index
client-error-unsupported-index-format = Index-Format nicht unterstützt
client-error-corrupt-index = Index beschädigt
client-error-no-index-open = Kein Index geöffnet
client-error-index-not-readable = Index nicht lesbar
client-error-field-not-found = Feld nicht gefunden
client-error-job-not-found = Job nicht mehr vorhanden
client-error-doc-not-found = Dokument nicht gefunden
client-error-term-not-found = Term nicht gefunden
client-error-value-not-found = Wert nicht gefunden
client-error-commit-not-found = Commit nicht gefunden
client-error-invalid-query = Query nicht ausführbar
client-error-invalid-analyzer = Analyzer kann nicht erstellt werden
client-error-missing-codec = Codec dieses Index nicht geladen
client-error-no-reader = Index ohne Reader geöffnet
client-error-output-not-writable = Datei nicht schreibbar
client-error-invalid-jar = JARs können nicht hinzugefügt werden
client-error-filter-not-found = Filter nicht mehr vorhanden
client-error-not-supported = Mit der Runtime dieses Index nicht möglich
client-error-missing-runtime = Keine Runtime liest diesen Index
client-error-cannot-install = Runtimes können nicht installiert werden
client-error-session-not-found = Sitzung des Bildschirms nicht mehr vorhanden

## Ein eingegebener Pfad, der keiner ist; $reason ist der Text des JDK.
client-path-invalid = Kein Pfad: { $reason }

## Die Kopie eines Index (ADR 0134), im Fenster des Konverters und mit --convert.
client-convert-starting = Kopie beginnt…
client-convert-no-target = Keine geladene Runtime kann diesen Index schreiben
client-convert-stopped = Abgebrochen, Kopie entfernt.
client-convert-written-before-stop = Kopie schon vor dem Abbrechen geschrieben: { $path }.
client-convert-reopened = Index neu geöffnet, Kopie abgebrochen und entfernt.
client-convert-plan-summary =
    { $documents ->
        [one] { $documents } Dokument
       *[other] { $documents } Dokumente
    } in { $segments ->
        [one] { $segments } Segment
       *[other] { $segments } Segmenten
    }{ $deleted ->
        [0] { "" }
        [one] ; { $deleted } gelöschtes entfällt
       *[other] ; { $deleted } gelöschte entfallen
    }
client-convert-norms-copy = kopiert
client-convert-norms-recompute = neu berechnet
## Was ein Feld verliert, damit ein Schema passt: $dropped die entfallenden Teile, $kept die
## behaltenen Postings, jeweils ein Code, den der Client schickt.
client-convert-change-postings = { $field }: { client-convert-dropped } entfallen in { $segment } (nur { client-convert-kept } in { $other })
client-convert-dropped =
    { $dropped ->
        [freqs] Freqs
        [freqs-positions] Freqs und Positions
        [freqs-positions-offsets] Freqs, Positions und Offsets
        [freqs-positions-payloads] Freqs, Positions und Payloads
        [freqs-positions-offsets-payloads] Freqs, Positions, Offsets und Payloads
        [positions] Positions
        [positions-offsets] Positions und Offsets
        [positions-payloads] Positions und Payloads
        [positions-offsets-payloads] Positions, Offsets und Payloads
        [offsets] Offsets
       *[other] { $dropped }
    }
client-convert-kept =
    { $kept ->
        [docs] Docs
        [freqs] Freqs
        [positions] Positions
       *[other] { $kept }
    }
client-convert-change-norms = { $field }: Norms entfallen in { $segment } (ausgelassen in { $other })
## Was eine Kopie nicht übernimmt; $lucene ist die Version des Lucene der Kopie.
client-convert-warning-deleted-dropped =
    { $count ->
        [one] { $count } gelöschtes Dokument entfällt, folgende Dokumente neu nummeriert
       *[other] { $count } gelöschte Dokumente entfallen, folgende Dokumente neu nummeriert
    }
client-convert-warning-norms-recomputed = Norms werden aus Feldlängen neu berechnet, wie in Lucene { $lucene }; Indexzeit-Boosts der alten Norms gehen verloren
client-convert-warning-trie-numerics = Numerische Felder vor Lucene 6 sind Trie-codierte Terms und bleiben Terms, keine Points
client-convert-warning-per-field-formats = Formate pro Feld, etwa von Completion-Feldern, werden zum Standard von Lucene { $lucene }
client-convert-warning-unsorted-segment = { $segment } nicht nach Index-Sortierung sortiert; wird beim Schreiben sortiert
client-convert-warning-hnsw-rebuilt = { $field }: HNSW-Graph wird neu aufgebaut, mit Standardparametern von Lucene { $lucene }, ohne Quantisierung
## Aus den Terms eines Felds abgeleitete DocValues (ADR 0166). $kind sind die verlangten DocValues,
## $encoding wie die Terms des Felds ihre Werte halten, je ein Code des Clients.
client-convert-warning-doc-values-several = { $field }: Dokument mit mehreren Terms erhält den letzten in Term-Reihenfolge als DocValue
client-convert-warning-doc-values-unchecked = { $field }: mehrere Terms pro Dokument erst beim Kopieren gezählt
client-convert-warning-doc-values-fixed-schema = { $field }: Lucene { $lucene } lehnt spätere Dokumente mit { $field } ohne diese DocValues ab; ihr Writer muss sie ergänzen
client-convert-warning-doc-values-later-docs = { $field }: später hinzugefügte Dokumente ohne Wert, außer ihr Writer ergänzt ihn
client-convert-doc-values-kind =
    { $kind ->
        [sorted] SORTED
        [int] NUMERIC-Ints
        [long] NUMERIC-Longs
        [float] NUMERIC-Floats
        [double] NUMERIC-Doubles
       *[other] { $kind }
    }
client-convert-term-encoding =
    { $encoding ->
        [text] Text
        [trie_int] Trie-codierten Ints
        [trie_long] Trie-codierten Longs
       *[other] { $encoding }
    }
client-convert-doc-values = { $field }: DocValues { client-convert-doc-values-kind } aus seinen Terms
client-convert-doc-values-into = { $field }: DocValues { client-convert-doc-values-kind } aus seinen Terms, als { $into }
client-convert-doc-values-outcome =
    { $field }: { $documents ->
        [one] { $documents } Dokument mit Wert
       *[other] { $documents } Dokumente mit Wert
    }{ $several ->
        [0] { "" }
       *[other] , { $several } mit mehreren Terms
    }{ $skipped ->
        [0] { "" }
        [one] , { $skipped } Term keine Zahl
       *[other] , { $skipped } Terms keine Zahlen
    }
## Wo sich das Schema eines Felds zwischen Segmenten unterscheidet (ADR 0160), mit $dropped und
## $kept des Konverters. $segments nennt die ersten Segmente, $more zählt die übrigen; bei mehreren
## Indexen trägt jedes Segment seinen Ordner, etwa a/_0, und $index ist der Ordner.
client-schema-segments =
    { $more ->
        [0] { $segments }
       *[other] { $segments } und { $more } weitere
    }
client-schema-postings = { client-convert-dropped } in { client-schema-segments }, nur { client-convert-kept } in { $other }
client-schema-norms = Norms in { client-schema-segments }, ausgelassen in { $other }
client-schema-doc-values = DocValues { $value } in { $segment }, { $other-value } in { $other }
client-schema-points = Points mit { $value } in { $segment }, { $other-value } in { $other } (Dimensionen×Bytes/indizierte Dimensionen)
client-schema-vectors = Vektoren mit { $value } in { $segment }, { $other-value } in { $other }
client-schema-index-sort = Index-Sortierung { $value } in { $segment }, { $other-value } in { $other }
client-schema-unsorted = nicht nach Index-Sortierung sortiert: { client-schema-segments }
client-schema-two-soft-deletes = zwei Soft-Deletes-Felder: { $fields }
client-schema-two-soft-deletes-in = zwei Soft-Deletes-Felder in { $index }: { $fields }
client-schema-two-parents = zwei Parent-Felder: { $fields }
client-schema-two-parents-in = zwei Parent-Felder in { $index }: { $fields }
## Eine Phase der Kopie eines Segments.
client-convert-error-doc-values-differ = { $field }: DocValues { $value } in { $segment }, aber { $other-value } in { $other }
client-convert-error-points-differ = { $field }: Points mit { $value } in { $segment }, aber { $other-value } in { $other } (Dimensionen×Bytes/indizierte Dimensionen)
client-convert-error-vectors-differ = { $field }: Vektoren mit { $value } in { $segment }, aber { $other-value } in { $other }
client-convert-error-index-sort-differs = Index-Sortierung { $value } in { $segment }, aber { $other-value } in { $other }
client-convert-error-two-soft-deletes-fields = zwei Soft-Deletes-Felder: { $fields }
client-convert-error-two-parent-fields = zwei Parent-Felder: { $fields }
client-convert-error-points-unsupported = { $field }: Points, in Lucene { $lucene } nicht unterstützt
client-convert-error-vectors-unsupported = { $field }: KNN-Vektoren, in Lucene { $lucene } nicht unterstützt
client-convert-error-soft-deletes-unsupported = { $field }: Soft Deletes, in Lucene { $lucene } nicht unterstützt
client-convert-error-parent-unsupported = { $field }: Parent-Feld für Dokumentblöcke, in Lucene { $lucene } nicht unterstützt
client-convert-error-index-sort-unsupported = Index-Sortierung, in Lucene { $lucene } nicht unterstützt
client-convert-error-too-many-point-dimensions = { $field }: Points mit { $dimensions } Dimensionen, Lucene { $lucene } erlaubt max. { $max }
client-convert-error-too-many-vector-dimensions = { $field }: Vektoren mit { $dimensions } Dimensionen, Lucene { $lucene } erlaubt max. { $max }
client-convert-error-doc-values-not-indexed = { $field }: in keinem Segment indexiert, keine Terms für DocValues
client-convert-error-doc-values-present = { $field }: hat schon DocValues
client-convert-error-doc-values-name-taken = { $field }: Feld existiert schon, nicht als Ziel abgeleiteter DocValues nutzbar
client-convert-error-doc-values-twice = { $fields }: Ziel zweier abgeleiteter DocValues
client-convert-error-doc-values-kind = { $field }: { client-convert-doc-values-kind } nicht aus { client-convert-term-encoding } in { $segment } ableitbar
client-convert-phase-norms = Norms
client-convert-phase-postings = Terms und Postings
client-convert-phase-doc-values = DocValues
client-convert-phase-points = Points
client-convert-phase-vectors = Vektoren
client-convert-phase-stored-fields = StoredFields
client-convert-phase-term-vectors = Term Vectors
client-convert-phase-merge = Zusammenführen zu einem Segment
client-convert-phase-commit = Commit
client-convert-segment-phase = Segment { $segment } von { $segments }: { $phase }
client-convert-progress =
    Kopiere { client-convert-segment-phase }{ $done ->
        [0] { "" }
        [one] , { $done } Element
       *[other] , { $done } Elemente
    }
client-convert-written =
    { $documents ->
        [one] { $documents } Dokument
       *[other] { $documents } Dokumente
    } in { $segments ->
        [one] { $segments } Segment
       *[other] { $segments } Segmenten
    } mit Lucene { $lucene } nach { $path } geschrieben

## Der Export der Terms eines Felds oder eines Dokuments (ADR 0149). $doc ist die Nummer eines Dokuments.
client-export-reopened = Index neu geöffnet, Export abgebrochen.
client-export-failed = Export fehlgeschlagen
client-export-stream-no-folder = Kein Cache-Ordner für den Export vor dem Abholen
client-export-stream-failed = Export vor dem Abholen nicht schreibbar: { $reason }
client-export-terms-running =
    Exportiere { $field }: { $terms ->
        [one] { $terms } Term
       *[other] { $terms } Terms
    }
client-export-terms-done =
    { $terms ->
        [one] { $terms } Term
       *[other] { $terms } Terms
    } nach { $path } exportiert
client-export-document-rebuilding = Exportiere Dokument { $doc }: { $scanned } Terms und Points
client-export-document-rebuilding-of = Exportiere Dokument { $doc }: { $scanned }/{ $total } Terms und Points
client-export-document-writing = Exportiere Dokument { $doc }: schreibe…
client-export-document-copied = Dokument { $doc } als JSON kopiert, { $size }
client-export-document-exported = Dokument { $doc } nach { $path } exportiert
## Warum eine Datei nicht geschrieben werden kann; $reason ist der Text des Betriebssystems oder die Nachricht unten.
client-export-file-exists = Datei existiert bereits: { $path }
client-export-not-absolute = Pfad nicht absolut: { $path }
client-export-no-directory = Verzeichnis existiert nicht: { $path }
client-export-cannot-resolve = { $path } nicht auflösbar: { $reason }
client-export-index-directory = Nicht ins Indexverzeichnis { $path }: leia ändert nie einen Index
client-export-symbolic-link = Kein Schreiben über symbolische Links: { $path }
client-export-is-directory = Ist ein Verzeichnis: { $path }
client-export-cannot-create = { $path } kann nicht angelegt werden: { $reason }
client-export-cannot-write = { $path } kann nicht geschrieben werden: { $reason }
client-export-no-such-file = Datei oder Verzeichnis existiert nicht

## Ein Ordner, den ein Pfad-Browser listet oder anlegt (ADR 0156); $reason ist die des Systems,
## oder client-export-no-such-file.
client-paths-cannot-list = { $path } nicht lesbar: { $reason }
client-paths-bad-name = Kein Ordnername: „{ $name }“
client-paths-no-folder = Ordner existiert nicht: { $path }
client-paths-index-folder = Nicht im Indexordner { $path }: leia ändert nie einen Index
client-paths-exists = Existiert bereits: { $path }
client-paths-cannot-create = { $path } nicht anlegbar: { $reason }

## Die Installation der Runtimes (ADR 0080, ADR 0124, ADR 0133, ADR 0148). $folder ist der Ordner
## einer Runtime, etwa lucene9; $error ist der Text des JDK.
client-install-source-central =
    Offizielle Lucene-Jars, unverändert von Maven Central ({ $central }){ client-install-source-others }
client-install-source-mirror =
    Offizielle Lucene-Jars von Maven Central, unverändert von { $mirror }{ common-mirror-origin }{ client-install-source-others }
client-install-source-others =
    { $others ->
        [0] { "" }
        [one] , bei Fehlschlag von { $others } anderem Mirror
       *[other] , bei Fehlschlag von { $others } anderen Mirrors
    }
## Warum ein Download von einem Mirror fehlschlug, in wenigen Worten. $size und $expected-size sind Bytes, als Daten.
client-install-reason =
    { $reason ->
        [http] HTTP { $status }
        [no-answer] keine Antwort nach { $seconds } s
        [no-bytes] keine Bytes seit { $seconds } s
        [failed] fehlgeschlagen
        [connect] keine Verbindung
        [connect-detail] keine Verbindung: { $detail }
        [mismatch] abweichend: { $size } Bytes, SHA-256 { $sha256 }; erwartet { $expected-size } Bytes, SHA-256 { $expected-sha256 }
       *[other] { $detail }
    }
client-install-download-failed =
    { $reason ->
        [mismatch] Download von { $jar } aus { $uri } { client-install-reason }
       *[other] { $jar } kann nicht von { $uri } heruntergeladen werden: { client-install-reason }
    }
client-install-mirror-failed = { $mirror }: { client-install-reason }
client-install-stopped = { client-install-download-failed }; Download abgebrochen
## Jeder Fehlschlag eines Mirrors folgt als eigene Zeile, client-install-mirror-failed.
client-install-all-mirrors-failed =
    { $jar } kann von keinem der { $mirrors ->
        [one] { $mirrors } Mirror
       *[other] { $mirrors } Mirrors
    } heruntergeladen werden
client-install-cannot-create = { $path } kann nicht angelegt werden, runtimes/ nicht beschreibbar: { $error }
client-install-lacks-resource = { $name } fehlt in leia.jar; --download-runtimes braucht eine vollständige leia.jar
client-install-cannot-read-resource = { $name } kann nicht aus leia.jar gelesen werden: { $error }
client-install-cannot-read-list = Liste { $folder }/{ $name } nicht lesbar: { $error }
client-install-no-list = { $folder }/{ $name } in leia.jar hat kein { $list }
client-install-cannot-write = { $path } kann nicht geschrieben werden: { $error }
client-install-cannot-download-to = { $jar } kann nicht von { $uri } nach { $path } heruntergeladen werden: { $error }
client-install-interrupted = Download von { $jar } aus { $uri } unterbrochen
client-install-cannot-remove-old = Alte Jars in { $path } können nicht entfernt werden: { $error }
client-install-cannot-read = { $path } nicht lesbar: { $error }
## Warum eine Datei in runtimes/ ungenutzt ist (ADR 0133).
client-install-unlisted = nicht in der Liste von { $adapter }
client-install-unfinished = unvollständiger Download
client-install-no-such-runtime = Runtime { $folder } in dieser leia-Version unbekannt
## Warum eine ungenutzte Datei nicht entfernt wurde.
client-install-not-below =
    { $path }: { $kind ->
        [folder] kein Ordner
       *[file] keine Datei
    } in { $dir }, nicht entfernt
client-install-cannot-remove = { $path } kann nicht entfernt werden: { $error }
client-install-cannot-remove-any = Entfernen nicht möglich: { $error }
client-install-not-a-file = { $path } keine Datei mehr, nicht entfernt
client-install-folder-changed = { $path } enthält nicht mehr nur Jars einer Runtime, nicht entfernt

## Ein abgelehnter Mirror (ADR 0124): warum $url keiner sein kann.
client-mirror-problem =
    { $problem ->
        [not-url] '{ $url }' ist keine URL: { $reason }
        [not-absolute] '{ $url }' ist keine absolute URL mit Host, etwa { $central }
        [http] '{ $url }' ist http, das ein Proxy umschreiben kann; https verwenden oder leia mit -D{ $property }=true starten
        [credentials] '{ $url }' enthält Zugangsdaten, die leia ausgeben würde; Mirror ohne Zugangsdaten verwenden
        [query] '{ $url }' hat eine Query oder ein Fragment; kein Maven-Pfad möglich
       *[not-https] '{ $url }' muss https sein
    }
client-mirror-line = Zeile { $line }: { client-mirror-problem }
## Ein ausgelassener Mirror, und wo er angegeben war.
client-mirror-left-out =
    { $source ->
        [property] -Dleia.download.url: { client-mirror-problem }
        [option] --download-url: { client-mirror-problem }
        [file] { $file }, Zeile { $line }: { client-mirror-problem }
       *[unreadable] { $file } kann nicht gelesen werden: { $error }
    }

## Das Fenster der Runtimes (ADR 0148). Ein Frontend ergänzt einen Hinweis um die Tasten, die helfen.
client-runtimes-nothing-to-download = Nichts herunterzuladen
client-runtimes-nothing-checked = Nichts ausgewählt
client-runtimes-nothing-checked-to-remove = Nichts ausgewählt
client-runtimes-nothing-to-download-or-remove = Nichts herunterzuladen, nichts zum Entfernen ausgewählt
client-runtimes-present = { $folder } ist { client-runtimes-state }; nichts herunterzuladen
client-runtimes-state =
    { $state ->
        [loaded] geladen
        [refused] abgelehnt
        [restart] lädt beim Neustart
       *[complete] vollständig
    }
client-runtimes-loaded = { $folder } geladen
client-runtimes-loaded-version = { $folder } geladen (Lucene { $version })
client-runtimes-restart = { $folder }: leia neu starten, um es zu laden; Jars bereits geladen
client-runtimes-refused = { $folder } abgelehnt: { $problem }
client-runtimes-incomplete = { $folder } unvollständig: { $problem } fehlt
client-runtimes-load-failed = Runtimes können nicht geladen werden: { client-failure }

## Der Bildschirm der Prüfung (ADR 0146). $seconds und $tenths ergeben eine Dauer, etwa 2,5 s.
client-check-listing = Segmente werden aufgelistet…
client-check-listing-failed = Segmente können nicht aufgelistet werden: { client-failure }
client-check-idle =
    CheckIndex von Lucene meldet Schäden, schreibt nichts, braucht keinen Reader. { $levels ->
        [yes] Stufen: 1 Prüfsummen, 2 Integrität, 3 langsam.
       *[no] Keine Stufen in diesem Lucene.
    }
client-check-running =
    Prüfung läuft… { $lines ->
        [one] { $lines } Zeile
       *[other] { $lines } Zeilen
    } bisher.
client-check-failed = Prüfung fehlgeschlagen: { client-failure }
client-check-cancelled = Abgebrochen.
client-check-stopped-by-reopen = Abgebrochen: Index neu geöffnet.
client-check-indexes =
    { $indexes ->
        [one] { $indexes } Index
       *[other] { $indexes } Indexen
    }
client-check-ok = OK: keine Probleme in { client-check-indexes } ({ $seconds },{ $tenths } s)
client-check-bad = BAD: Probleme in { $bad } von { client-check-indexes } ({ $seconds },{ $tenths } s)
client-check-segments =
    { $segments ->
        [one] { $segments } Segment
       *[other] { $segments } Segmente
    }
## Ein geprüfter Index in einer Zeile; $file ist die Segmentdatei seines Commits.
client-check-unreadable = nicht prüfbar
client-check-no-commit = kein lesbarer Commit
client-check-summary-broken =
    { $file }, { $broken } von { $segments ->
        [one] { $segments } Segment
       *[other] { $segments } Segmenten
    } kaputt, { $lost ->
        [one] { $lost } Dokument ginge
       *[other] { $lost } Dokumente gingen
    } verloren
client-check-summary-clean = { $file }, { client-check-segments }, keine Probleme
client-check-summary = { $file }, { client-check-segments }
client-check-missing-segments = Commit nicht lesbar: Grund in der Ausgabe.
client-check-too-new = Index von einem neueren Lucene geschrieben als dem von leia.
client-check-counter = Segmentzähler des Commits liegt nicht über jedem Segmentnamen.
## $segments nennt die Namen der Segmente.
client-check-not-found = Nicht im neuesten Commit: { $segments }
## Was eine Stufe prüft.
client-check-level-checksums = Prüfsummen
client-check-level-integrity = Integrität
client-check-level-slow = langsam

## Der Bildschirm der Commits (ADR 0145): wo die Dokumente eines Segments sind, wie das Menü der Sprünge es nennt, oder warum nirgends.
client-commits-documents = Dokumente von { $segment }
client-commits-no-reader = ohne Reader geöffnet: keine Dokumente zu zeigen
client-commits-not-in-commit = { $segment } nicht im geöffneten Commit
## Merge hints (CO-4): what a commit's segments suggest, measured against the defaults of Lucene's
## TieredMergePolicy. $deleted and $docs count documents, $soft the soft-deleted among the deleted,
## $percent and $allowed are percentages, $reclaim, $size and $floor sizes.
client-commits-merge-deletes = { $deleted } von { $docs } Dokumenten gelöscht ({ $percent } %{ $soft ->
        [0] { "" }
       *[other] , { $soft } soft-gelöscht
    }), mehr als die { $allowed } %, die TieredMergePolicy standardmäßig zulässt
client-commits-merge-deletes-reclaim = { client-commits-merge-deletes }: Zusammenführen gäbe etwa { $reclaim } frei
client-commits-merge-segments-deletes = { $count ->
        [one] { $count } Segment über { $allowed } % gelöscht, von TieredMergePolicy bevorzugt zusammengeführt
       *[other] { $count } Segmente über { $allowed } % gelöscht, von TieredMergePolicy bevorzugt zusammengeführt
    }
client-commits-merge-too-many = { $count } Segmente für { $size }, TieredMergePolicy behält standardmäßig höchstens { $allowed }{ $small ->
        [0] { "" }
       *[other] ; { $small } unter seiner Untergrenze von { $floor }
    }
client-commits-merge-segment-deletes = { $deleted } von { $docs } Dokumenten gelöscht ({ $percent } %{ $soft ->
        [0] { "" }
       *[other] , { $soft } soft-gelöscht
    }), über { $allowed } %: von TieredMergePolicy bevorzugt zusammengeführt
## Speicherplatz (CO-5): Bytes eines Commits oder Segments nach Inhalt der Dateien, je Gruppe Name und
## Anteil ($percent ein Prozentsatz); $count zählt Segmente oder Dateien, $segments Segmente.
client-commits-disk-postings = Postings
client-commits-disk-doc-values = DocValues
client-commits-disk-stored-fields = StoredFields
client-commits-disk-norms = Norms
client-commits-disk-points = Points
client-commits-disk-vectors = KNN-Vektoren
client-commits-disk-term-vectors = Term Vectors
client-commits-disk-deletions = Löschungen
client-commits-disk-compound = Compound-Dateien
client-commits-disk-other = Sonstiges
client-commits-disk-share = { $percent } %
client-commits-disk-share-tiny = <1 %
client-commits-disk-compound-segments = { $segments ->
        [one] { $count } von { $segments } Segment in Compound-Datei, Teile nicht unterscheidbar
       *[other] { $count } von { $segments } Segmenten in Compound-Dateien, Teile nicht unterscheidbar
    }
client-commits-disk-compound-segment = in Compound-Datei, Teile nicht unterscheidbar
client-commits-disk-unsized = { $count ->
        [one] { $count } Datei ohne Größe, nicht gezählt
       *[other] { $count } Dateien ohne Größe, nicht gezählt
    }

## Das Fenster zum Öffnen (ADR 0150).
client-open-stats-failed = Statistiken des Index nicht lesbar: { client-failure }

## Der Bildschirm der Dokumente (ADR 0142). $segment ist der Name eines Segments, $field der eines Felds.
client-documents-left-segment = Segment { $segment } verlassen
client-documents-segment-gone = Segment { $segment } nicht mehr vorhanden
client-documents-first-of-segment = erstes Dokument von { $segment }
client-documents-last-of-segment = letztes Dokument von { $segment }
client-documents-no-next-segment = kein nächstes Segment
client-documents-no-previous-segment = kein vorheriges Segment
client-documents-no-hnsw = HNSW-Graph nicht unterstützt
client-documents-no-vector = kein Vektor in { $field }
client-documents-no-terms = { $field } hat keine Terms
## Ein Sprung vom Bildschirm der Dokumente, wie das Menü der Sprünge ihn nennt (ADR 0120).
client-documents-jump-search = DocValues von { $field } suchen
client-documents-jump-analyze = { $field } analysieren
client-documents-jump-commit = Commit von Segment { $segment }
client-documents-jump-similar = Dokumente wie dieses
client-documents-jump-nearest = Nächste zum Vektor von { $field }
client-documents-jump-explain = Doc { $doc } für die Suche erklären
client-documents-jump-terms = Terms von { $field }
client-documents-jump-points = Points von { $field }
client-documents-jump-graph = Graphknoten von { $field }
## Eine Funktion, die der Runtime des Index fehlt, mit ihrem Namen (ADR 0044).
client-feature-search-value = Wert suchen
client-feature-commits = Commits
client-feature-similar = Ähnliche
client-feature-nearest = Nächste
client-feature-explain = Erklären
client-feature-terms = Terms
## Der Filter der Dokumente (ADR 0032): $label ist das, wonach er filtert.
client-filter-title =
    Filter { $label }{ $deleted ->
        [yes] , auch gelöschte
       *[no] { "" }
    }: { client-filter-state }{ $timed-out ->
        [0] { "" }
        [one] { " " }· { $timed-out } Wert mit Zeitüberschreitung
       *[other] { " " }· { $timed-out } Werte mit Zeitüberschreitung
    }{ client-filter-note }
client-filter-state =
    { $state ->
        [building] suche Treffer… { $percent } %
        [none] keine Treffer
        [at] { $at } von { $matches }
        [not-a-match] kein Treffer, { $matches } insgesamt
        [failed] { client-failure }
        [text] { $text }
       *[count] { client-filter-matches }
    }
client-filter-matches =
    { $matches ->
        [one] { $matches } Treffer
       *[other] { $matches } Treffer
    }
## Wo ein Schritt durch die Treffer keinen fand; $range ist das Segment, in dem er bleibt.
client-filter-note =
    { $note ->
        [next] { " " }· kein nächster Treffer
        [previous] { " " }· kein vorheriger Treffer
        [next-in] { " " }· kein nächster Treffer in { $range }
        [previous-in] { " " }· kein vorheriger Treffer in { $range }
       *[none] { "" }
    }
## Ein Feld, aus seinen Postings oder seinem Term Vector und Points wiederhergestellt (ADR 0154).
client-rebuild-starting = stelle wieder her…
client-rebuild-running = stelle wieder her… { $scanned } { client-rebuild-unit }
client-rebuild-running-of = stelle wieder her… { $scanned } von { $total } { client-rebuild-unit }
client-rebuild-unit =
    { $unit ->
        [points] Points
        [both] Terms und Points
       *[terms] Terms
    }
client-rebuild-done =
    { $what ->
        [terms] { client-rebuild-terms }
        [points] { client-rebuild-points }
       *[both] { client-rebuild-terms } · { client-rebuild-points }
    }
client-rebuild-terms =
    { $terms ->
        [one] { $terms } Term
       *[other] { $terms } Terms
    }, aus { $source ->
        [term-vector] dem Term Vector
       *[postings] den Postings
    }
client-rebuild-points =
    { $points ->
        [one] { $points } Point
       *[other] { $points } Points
    }
client-rebuild-failed =
    nicht wiederherstellbar: { $reason ->
        [nothing] { client-rebuild-nothing }
        [text] { $text }
       *[failure] { client-failure }
    }
client-rebuild-nothing = kein Feld vom Server wiederhergestellt

## Die Suchzeile der DocValues (ADR 0074): $text ist das Eingegebene.
client-query-prefix-of-numbers = Präfix nur für DocValues aus Bytes; Zahlen nehmen einen Bereich.
client-query-range-end = Bereich endet mit ] oder { "}" }.
client-query-range-shape = Bereich: [unten TO oben], * für offen.
client-query-empty-values = Wert, Werte, Bereich oder Präfix eingeben.
client-query-prefix-alone = Präfix (endet auf *) steht allein.
client-query-after-quote = Nach schließendem Anführungszeichen: Leerzeichen oder Ende.
client-query-open-quote = Anführungszeichen nicht geschlossen.
client-query-escape = In Anführungszeichen folgt auf \ nur " oder \.
client-query-not-hex = '{ $text }' ist kein Hex: je Byte zwei aus 0-9 und a-f.
## Die Suchzeile der nächsten Vektoren (ADR 0063).
client-query-vector-end = Vektor endet mit ].
client-query-doc-too-large = '{ $text }' zu groß für eine Dokument-ID.
client-query-empty-knn = Dokument-ID oder Vektor in Klammern eingeben, etwa { $example }.
client-query-no-components = Vektor ohne Komponenten.
client-query-not-decimal = '{ $text }' ist keine endliche Dezimalzahl.
client-query-not-byte = '{ $text }' ist kein Byte: Byte-Vektoren nehmen ganze Zahlen von -128 bis 127.

## Der Bildschirm der Suche (ADR 0143).
client-search-cancelled = Abgebrochen.
client-search-stopped = Abgebrochen.
client-search-total =
    { $relation ->
        [at-least] mindestens { $hits } Treffer
       *[exact] { $hits ->
            [one] { $hits } Treffer
           *[other] { $hits } Treffer
        }
    }
client-search-no-match = Kein Treffer in { $field } von Dokument { $doc }.

## Warum ein Dokument nicht trifft (SE-15, ADR 0162). $field ist ein Feld, $term ein Term, $phrase
## eine Phrase, wie Lucene sie schreibt, $similar ein Feldname; $others nennt bis zu 3 Terms des
## Dokuments, $docs zählt Dokumente, $terms Terms, $count Teile der Query.
client-search-why-no-field = Feld { $field } nicht im Index.
client-search-why-no-field-case = Feld { $field } nicht im Index, aber { $similar }.
client-search-why-not-indexed = { $field } nicht indexiert: keine Terms zum Treffen.
client-search-why-no-positions = { $field } ohne Positions, die { $phrase } braucht.
client-search-why-nowhere = { $term } in keinem Dokument in { $field }: Index womöglich anders analysiert.
client-search-why-like-case = Dokument hat { $others } in { $field }, nicht { $term }: nur Groß-/Kleinschreibung oder Akzente verschieden.
client-search-why-like-whole = Dokument hat { $others } in { $field }, nicht { $term }: Feld wohl ungeteilt indexiert.
client-search-why-like-stem = Dokument hat { $others } in { $field }, nicht { $term }: Stemming womöglich verschieden.
client-search-why-lacking =
    { $term } fehlt in { $field } des Dokuments; { $docs ->
        [one] ein anderes Dokument hat ihn
       *[other] { $docs } andere Dokumente haben ihn
    }.
client-search-why-phrase-apart = Dokument hat alle Terms von { $phrase }, aber nicht als Phrase.
client-search-why-field-empty = Keine Terms in { $field } des Dokuments.
client-search-why-unchecked = Terms des Dokuments in { $field } nicht geprüft: { $terms } Terms zu durchlaufen.
client-search-why-unchecked-field = Terms des Dokuments in { $field } nicht geprüft.
client-search-why-more =
    { $count ->
        [one] Ein weiterer Teil der Query nicht geprüft.
       *[other] { $count } weitere Teile der Query nicht geprüft.
    }

## Die Einstellungen der Suche, wie die Details sie zusammenfassen, jede ein Teil, den das Frontend
## mit " · " verbindet (ADR 0143 §3).
client-parser-leading-wildcards = führende Wildcards
client-parser-phrase-slop = Phrasen-Slop { $slop }
client-parser-fuzzy-edits = höchstens { $edits } Fuzzy-Änderungen
client-parser-fuzzy-prefix = Fuzzy-Präfix { $prefix }
client-parser-no-increments = keine Positionsinkremente
client-parser-split-whitespace = an Leerraum trennen
client-parser-auto-phrases = automatische Phrasen
client-parser-dates = Daten { $resolution }
client-parser-field-dates = Daten { $field }:{ $resolution }
client-parser-locale = Locale { $locale }
client-parser-zone = Zone { $zone }
client-points-none = keine eindimensionalen Point-Felder
client-points-field =
    { $field } { $type ->
        [text] Text
       *[other] { $type }
    }
client-like-no-field = kein Feld
client-like-field = Feld { $fields }
client-like-fields = Felder { $fields }
client-like-field-count = { $count } Felder
client-like-term-freq = Term-Freq ≥ { $min }
client-like-doc-freq = Doc-Freq ≥ { $min }
client-like-doc-freq-range = Doc-Freq { $min } bis { $max }
client-like-terms =
    { $terms ->
        [one] { $terms } Term
       *[other] { $terms } Terms
    }
client-like-boost = Boost
client-like-words = Wörter { $min } bis { $max }
client-like-words-min = Wörter ≥ { $min }
client-like-words-max = Wörter ≤ { $max }
client-like-stop-words = Stoppwörter { $words }
client-like-stop-word-count = { $count } Stoppwörter
client-similarity-bm25 = BM25 k1 { $k1 },{ $k1-hundredths } b { $b },{ $b-hundredths }
client-similarity-classic = klassisches TF-IDF
client-similarity-boolean = boolesch
## Eine Ebene der Sortierung: $arrow ist ↑ oder ↓, $extra der Typ und Selektor, wo sie nicht der Standard sind.
client-sort-score = Score
client-sort-score-worst = Score ↑
client-sort-doc = Dok { $arrow }
client-sort-field =
    { $field }{ $extra }{ $missing ->
        [first] { " " }zuerst
        [last] { " " }zuletzt
       *[default] { "" }
    } { $arrow }
client-hit-fields-none = keine
client-hit-fields-names = { $names }
client-hit-fields-count = { $shown } von { $all }

## Der Bildschirm der Analyse (ADR 0144).
## Warum der offene Index keine automatischen Stoppwörter finden kann.
client-analysis-unsupported =
    { $reason ->
        [no-index] braucht einen mit Reader geöffneten Index
        [needs-reader] braucht einen Reader
        [cannot-read-fields] kann die Felder des Index nicht lesen
        [lucene] nicht für Lucene { $major }.x
       *[this-index] nicht für diesen Index
    }
client-analysis-too-long = Text länger als { $max } Zeichen.
## Woher der Text kam: $label ist das des Frontends, etwa doc 3 · title.
client-analysis-origin =
    { $label }{ $cut ->
        [yes] { " " }· die ersten { $max } Zeichen
       *[no] { "" }
    }
client-analysis-stop-words =
    { $words ->
        [one] { $words } automatisches Stoppwort
       *[other] { $words } automatische Stoppwörter
    } in { $fields ->
        [one] { $fields } Feld
       *[other] { $fields } Feldern
    }{ $before-reopen ->
        [yes] { " " }(von vor dem erneuten Öffnen)
       *[no] { "" }
    }
client-stop-words-unsupported = Automatische Stoppwörter: { client-analysis-unsupported }
client-stop-words-index-changed = Abgebrochen: Index geändert.
client-stop-words-stopped = Abgebrochen.
## Ob die Terms der Analyse im gezeigten Feld sind (ADR 0159): $state ist all, none oder some gefunden,
## $missing der $terms nachgeschlagenen in keinem Dokument; $partial ist yes, wenn nur die ersten $max.
client-analysis-in-index =
    { $state ->
        [all] alle Terms in { $field }
        [none] kein Term in { $field }
       *[some] { $missing } von { $terms } Terms nicht in { $field }
    }{ $partial ->
        [yes] { " " }· nur die ersten { $max } Terms
       *[no] { "" }
    }

## Der Bildschirm der Terms (ADR 0141).
client-terms-no-graph = kein Graph in diesem Segment
client-terms-walk-start = erster Knoten des Wegs
client-terms-in-no-document = { $term } in keinem Dokument: benachbarte Terms

## Die DocValues eines sortierten Felds mit seinen Terms verglichen (ADR 0167).
client-terms-doc-values-same = DocValues = Terms
client-terms-doc-values-no-terms = keine Terms: nur DocValues
client-terms-doc-values-lowercased = Terms = DocValues kleingeschrieben
client-terms-doc-values-lowercased-some = { $lower } von { $checked } Werten nur in DocValues: kleingeschrieben Terms
client-terms-doc-values-values-lowercased-some = { $lower } von { $checked } Terms nur in Terms: kleingeschrieben DocValues
client-terms-doc-values-values-lowercased = DocValues = Terms kleingeschrieben
client-terms-doc-values-differ = DocValues weichen von Terms ab

## Der Analyzer auf einer Zeile, jeder Teil eine Nachricht, und die Werte des Formulars

client-analyzer-standard = Standard-Analyzer
client-analyzer-config = Konfiguration { $dir }
client-analyzer-shingles = Shingles { $sizes }
client-analyzer-max-tokens = höchstens { $count } Tokens
client-analyzer-word-set = { $set ->
    [none] keine
    [file] Datei { $file }
   *[words] { $words }
}
client-analyzer-stop-words = Stoppwörter { client-analyzer-word-set }
client-analyzer-stem-exclusions = Stem-Ausnahmen { client-analyzer-word-set }
client-analyzer-stop-tags = Stopp-Tags { client-analyzer-word-set }
client-analyzer-stem-overrides = Stem-Overrides { client-analyzer-word-set }
client-analyzer-token-length = Token-Länge { $length }
client-analyzer-user-dictionary = Benutzerwörterbuch { $path }
client-analyzer-mode = Modus { $mode }
client-analyzer-decompound = Zerlegung { $mode }
client-analyzer-unknown-words = unbekannte Wörter { $split }
client-analyzer-unknown-words-split = in Unigramme geteilt
client-analyzer-unknown-words-whole = ganz behalten
client-analyzer-unigrams = { $unigrams ->
    [yes] ja
    [if-no-shingles] nur ohne Shingles
   *[no] nein
}
client-analyzer-locale-root = root
client-analyzer-decomposition = Dekomposition { $decomposition }
client-analyzer-japanese-mode-normal = normal
client-analyzer-japanese-mode-search = Suche
client-analyzer-japanese-mode-extended = erweitert
client-analyzer-decompound-mode-none = keine
client-analyzer-decompound-mode-discard = verwerfen
client-analyzer-decompound-mode-mixed = gemischt
client-analyzer-completion-mode-index = Index
client-analyzer-completion-mode-query = Query
client-analyzer-strength-primary = primär
client-analyzer-strength-secondary = sekundär
client-analyzer-strength-tertiary = tertiär
client-analyzer-strength-quaternary = quartär
client-analyzer-strength-identical = identisch
client-analyzer-decomposition-no = keine
client-analyzer-decomposition-canonical = kanonisch
client-analyzer-decomposition-full = vollständig
client-analysis-fields-own = { $count ->
    [one] { $count } Feld mit eigenem
   *[other] { $count } Felder mit eigenem
}

## Was an einem Wert im Formular des Analyzers falsch ist
client-analyzer-input-word-file = Pfad der Wortlisten-Datei nach @ angeben.
client-analyzer-input-stem-file = Pfad der Wörterbuch-Datei nach @ angeben.
client-analyzer-input-stem-pair = Jede Ersetzung als Wort=Stamm angeben.
client-analyzer-input-whole-number = Ganze Zahl von { $min } bis { $max } angeben.
client-analyzer-input-shingle-size = Größe als min-max angeben, etwa 2-3, beide mindestens 2.

## Eine Liste, im Client als Ganzes sortiert (ADR 0170).

client-sort-too-many = Zu viele Zeilen zum Sortieren: mehr als { $count }
