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
client-error-invalid-params = Die Anfrage ist ungültig
client-error-internal-error = Interner Fehler in leia
client-error-index-not-found = Unter diesem Pfad ist nichts
client-error-not-an-index = Das ist kein Index
client-error-unsupported-index-format = leia kann das Format dieses Index nicht lesen
client-error-corrupt-index = Der Index ist beschädigt
client-error-no-index-open = Es ist kein Index geöffnet
client-error-index-not-readable = Der Index kann nicht gelesen werden
client-error-field-not-found = Der Index hat kein solches Feld
client-error-job-not-found = Den Auftrag gibt es nicht mehr
client-error-doc-not-found = Der Index hat kein solches Dokument
client-error-term-not-found = Diesen Term gibt es nicht
client-error-value-not-found = Das Dokument hat keinen solchen Wert
client-error-commit-not-found = Diesen Commit gibt es nicht
client-error-invalid-query = Die Abfrage kann nicht ausgeführt werden
client-error-invalid-analyzer = Der Analyzer kann nicht erstellt werden
client-error-missing-codec = Ein Codec dieses Index ist nicht geladen
client-error-no-reader = Der Index wurde ohne Reader geöffnet
client-error-output-not-writable = Die Datei kann nicht geschrieben werden
client-error-invalid-jar = Die JARs können nicht hinzugefügt werden
client-error-filter-not-found = Den Filter gibt es nicht mehr
client-error-not-supported = Die Runtime dieses Index kann das nicht
client-error-missing-runtime = Keine Runtime liest diesen Index
client-error-cannot-install = Die Runtimes können nicht installiert werden
client-error-session-not-found = Die Sitzung des Bildschirms gibt es nicht mehr

## Ein eingegebener Pfad, der keiner ist; $reason ist der Text des JDK.
client-path-invalid = Kein Pfad: { $reason }

## Die Kopie eines Index (ADR 0134), im Fenster des Konverters und mit --convert.
client-convert-starting = Die Kopie beginnt…
client-convert-no-target = Keine geladene Runtime schreibt Indexe und ist neu genug für diesen Index
client-convert-stopped = Angehalten: Von der Kopie ist nichts übrig.
client-convert-written-before-stop = Die Kopie war geschrieben, bevor sie angehalten werden konnte: Sie liegt in { $path }.
client-convert-reopened = Der Index wurde neu geöffnet, was die Kopie angehalten hat: Von ihr ist nichts übrig.
client-convert-plan-summary =
    { $documents ->
        [one] { $documents } Dokument
       *[other] { $documents } Dokumente
    } in { $segments ->
        [one] { $segments } Segment
       *[other] { $segments } Segmente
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
        [freqs-positions] Freqs und Positionen
        [freqs-positions-offsets] Freqs, Positionen und Offsets
        [freqs-positions-payloads] Freqs, Positionen und Payloads
        [freqs-positions-offsets-payloads] Freqs, Positionen, Offsets und Payloads
        [positions] Positionen
        [positions-offsets] Positionen und Offsets
        [positions-payloads] Positionen und Payloads
        [positions-offsets-payloads] Positionen, Offsets und Payloads
        [offsets] Offsets
       *[other] { $dropped }
    }
client-convert-kept =
    { $kept ->
        [docs] Docs
        [freqs] Freqs
        [positions] Positionen
       *[other] { $kept }
    }
client-convert-change-norms = { $field }: Norms entfallen in { $segment } (ausgelassen in { $other })
## Was eine Kopie nicht übernimmt; $lucene ist die Version des Lucene der Kopie.
client-convert-warning-deleted-dropped =
    { $count ->
        [one] { $count } gelöschtes Dokument entfällt, daher erhalten die Dokumente danach neue Nummern
       *[other] { $count } gelöschte Dokumente entfallen, daher erhalten die Dokumente danach neue Nummern
    }
client-convert-warning-norms-recomputed = Norms werden aus der Länge jedes Felds neu berechnet, wie Lucene { $lucene } es tut; Boosts zur Indexzeit in den alten Norms gehen verloren
client-convert-warning-trie-numerics = Numerische Felder von Lucene vor 6 sind Trie-codierte Terms und bleiben Terms, keine Points
client-convert-warning-per-field-formats = Formate pro Feld, etwa die von Completion-Feldern, werden zu den Standards von Lucene { $lucene }
client-convert-warning-unsorted-segment = { $segment } ist nicht nach der Indexsortierung sortiert und wird beim Schreiben sortiert
client-convert-warning-hnsw-rebuilt = { $field }: Der HNSW-Graph wird neu aufgebaut, mit den Standardparametern von Lucene { $lucene } und ohne Quantisierung
## Eine Phase der Kopie eines Segments.
client-convert-error-doc-values-differ = { $field }: Doc Values { $value } in { $segment }, aber { $other-value } in { $other }
client-convert-error-points-differ = { $field }: Points mit { $value } in { $segment }, aber { $other-value } in { $other } (Dimensionen×Bytes/indizierte Dimensionen)
client-convert-error-vectors-differ = { $field }: Vektoren mit { $value } in { $segment }, aber { $other-value } in { $other }
client-convert-error-index-sort-differs = Index-Sortierung { $value } in { $segment }, aber { $other-value } in { $other }
client-convert-error-two-soft-deletes-fields = zwei Felder für Soft Deletes: { $fields }
client-convert-error-two-parent-fields = zwei Parent-Felder: { $fields }
client-convert-error-points-unsupported = { $field }: Points, die Lucene { $lucene } nicht kennt
client-convert-error-vectors-unsupported = { $field }: KNN-Vektoren, die Lucene { $lucene } nicht kennt
client-convert-error-soft-deletes-unsupported = { $field }: Soft Deletes, die Lucene { $lucene } nicht kennt
client-convert-error-parent-unsupported = { $field }: ein Parent-Feld von Dokumentblöcken, das Lucene { $lucene } nicht festhält
client-convert-error-index-sort-unsupported = eine Index-Sortierung, die Lucene { $lucene } nicht kennt
client-convert-error-too-many-point-dimensions = { $field }: Points mit { $dimensions } Dimensionen, mehr als die { $max } von Lucene { $lucene }
client-convert-error-too-many-vector-dimensions = { $field }: Vektoren mit { $dimensions } Dimensionen, mehr als die { $max } von Lucene { $lucene }
client-convert-phase-norms = Norms
client-convert-phase-postings = Terms und Postings
client-convert-phase-doc-values = Doc Values
client-convert-phase-points = Points
client-convert-phase-vectors = Vektoren
client-convert-phase-stored-fields = Stored Fields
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
       *[other] { $segments } Segmente
    } mit Lucene { $lucene } nach { $path } geschrieben

## Der Export der Terms eines Felds oder eines Dokuments (ADR 0149). $doc ist die Nummer eines Dokuments.
client-export-reopened = Der Index wurde neu geöffnet, was den Export angehalten hat.
client-export-failed = Der Export ist fehlgeschlagen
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
client-export-file-exists = Die Datei gibt es schon: { $path }
client-export-not-absolute = Der Pfad muss absolut sein: { $path }
client-export-no-directory = Dieses Verzeichnis gibt es nicht: { $path }
client-export-cannot-resolve = { $path } kann nicht aufgelöst werden: { $reason }
client-export-index-directory = Schreibt nicht in das Indexverzeichnis { $path }: leia ändert nie einen Index
client-export-symbolic-link = Schreibt nicht über einen symbolischen Link: { $path }
client-export-is-directory = Das ist ein Verzeichnis: { $path }
client-export-cannot-create = { $path } kann nicht angelegt werden: { $reason }
client-export-cannot-write = { $path } kann nicht geschrieben werden: { $reason }
client-export-no-such-file = Diese Datei oder dieses Verzeichnis gibt es nicht

## Die Installation der Runtimes (ADR 0080, ADR 0124, ADR 0133, ADR 0148). $folder ist der Ordner
## einer Runtime, etwa lucene9; $error ist der Text des JDK.
client-install-source-central =
    leia lädt diese offiziellen Lucene-Jars unverändert von Maven Central ({ $central }){ client-install-source-others }
client-install-source-mirror =
    leia lädt diese offiziellen Lucene-Jars von Maven Central unverändert von { $mirror }{ common-mirror-origin }{ client-install-source-others }
client-install-source-others =
    { $others ->
        [0] { "" }
        [one] , oder, wenn ein Download fehlschlägt, von { $others } anderen Mirror
       *[other] , oder, wenn ein Download fehlschlägt, von { $others } anderen Mirrors
    }
## Warum ein Download von einem Mirror fehlschlug, in wenigen Worten. $size und $expected-size sind Bytes, als Daten.
client-install-reason =
    { $reason ->
        [http] HTTP { $status }
        [no-answer] keine Antwort innerhalb von { $seconds } s
        [no-bytes] keine Bytes seit { $seconds } s
        [failed] fehlgeschlagen
        [connect] keine Verbindung
        [connect-detail] keine Verbindung: { $detail }
        [mismatch] stimmt nicht überein: { $size } Bytes mit SHA-256 { $sha256 }, erwartet { $expected-size } Bytes mit SHA-256 { $expected-sha256 }
       *[other] { $detail }
    }
client-install-download-failed =
    { $reason ->
        [mismatch] der Download von { $jar } von { $uri } { client-install-reason }
       *[other] { $jar } kann nicht von { $uri } heruntergeladen werden: { client-install-reason }
    }
client-install-mirror-failed = { $mirror }: { client-install-reason }
client-install-stopped = { client-install-download-failed }; der Download wurde angehalten
## Jeder Fehlschlag eines Mirrors folgt als eigene Zeile, client-install-mirror-failed.
client-install-all-mirrors-failed =
    { $jar } kann von keinem der { $mirrors ->
        [one] { $mirrors } Mirror
       *[other] { $mirrors } Mirrors
    } heruntergeladen werden
client-install-cannot-create = { $path } kann nicht angelegt werden, also ist runtimes/ nicht beschreibbar: { $error }
client-install-lacks-resource = leia.jar fehlt { $name }; --download-runtimes geht nur aus einer vollständigen leia.jar
client-install-cannot-read-resource = { $name } kann nicht aus leia.jar gelesen werden: { $error }
client-install-cannot-read-list = Die Liste von { $folder }/{ $name } kann nicht gelesen werden: { $error }
client-install-no-list = { $folder }/{ $name } in leia.jar hat kein { $list }
client-install-cannot-write = { $path } kann nicht geschrieben werden: { $error }
client-install-cannot-download-to = { $jar } kann nicht von { $uri } nach { $path } heruntergeladen werden: { $error }
client-install-interrupted = unterbrochen beim Download von { $jar } von { $uri }
client-install-cannot-remove-old = Die alten Jars von { $path } können nicht entfernt werden: { $error }
client-install-cannot-read = { $path } kann nicht gelesen werden: { $error }
## Warum eine Datei in runtimes/ ungenutzt ist (ADR 0133).
client-install-unlisted = nicht in der Liste von { $adapter }
client-install-unfinished = ein unvollständiger Download
client-install-no-such-runtime = keine Runtime dieses leia heißt { $folder }
## Warum eine ungenutzte Datei nicht entfernt wurde.
client-install-not-below =
    { $path } ist { $kind ->
        [folder] kein Ordner
       *[file] keine Datei
    } von { $dir } und wird nicht entfernt
client-install-cannot-remove = { $path } kann nicht entfernt werden: { $error }
client-install-cannot-remove-any = kann nicht entfernen: { $error }
client-install-not-a-file = { $path } ist keine Datei mehr und wird nicht entfernt
client-install-folder-changed = { $path } enthält nicht mehr nur die Jars einer Runtime und wird nicht entfernt

## Ein abgelehnter Mirror (ADR 0124): warum $url keiner sein kann.
client-mirror-problem =
    { $problem ->
        [not-url] '{ $url }' ist keine URL: { $reason }
        [not-absolute] '{ $url }' ist keine absolute URL mit Host, wie etwa { $central }
        [http] '{ $url }' ist http, was ein Proxy umschreiben kann; nehmen Sie https, oder starten Sie leia mit -D{ $property }=true
        [credentials] '{ $url }' enthält Zugangsdaten, die leia ausgeben würde; nehmen Sie einen Mirror ohne
        [query] '{ $url }' hat eine Query oder ein Fragment, dem ein Maven-Pfad nicht folgen kann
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
client-runtimes-nothing-to-download-or-remove = Nichts herunterzuladen, und nichts zum Entfernen ausgewählt
client-runtimes-present = { $folder } ist { client-runtimes-state }; dafür gibt es nichts herunterzuladen
client-runtimes-state =
    { $state ->
        [loaded] geladen
        [refused] abgelehnt
        [restart] lädt beim Neustart
       *[complete] vollständig
    }
client-runtimes-loaded = { $folder } geladen
client-runtimes-loaded-version = { $folder } geladen (Lucene { $version })
client-runtimes-restart = { $folder }: starten Sie leia neu, um es zu laden, da schon Jars geladen sind
client-runtimes-refused = { $folder } abgelehnt: { $problem }
client-runtimes-incomplete = { $folder } ist noch unvollständig: { $problem } fehlt
client-runtimes-load-failed = Die Runtimes können nicht geladen werden: { client-failure }

## Der Bildschirm der Prüfung (ADR 0146). $seconds und $tenths ergeben eine Dauer, etwa 2,5 s.
client-check-listing = Liste die Segmente auf…
client-check-listing-failed = Die Segmente können nicht aufgelistet werden: { client-failure }
client-check-idle =
    Lucenes CheckIndex meldet, was kaputt ist; es schreibt nichts und geht ohne Reader. { $levels ->
        [yes] Stufen: 1 Prüfsummen, 2 Integrität, 3 langsam.
       *[no] Dieses Lucene hat keine Stufen.
    }
client-check-running =
    Prüfe… { $lines ->
        [one] { $lines } Zeile
       *[other] { $lines } Zeilen
    } bisher.
client-check-failed = Die Prüfung ist fehlgeschlagen: { client-failure }
client-check-cancelled = Abgebrochen.
client-check-stopped-by-reopen = Angehalten: der Index wurde neu geöffnet.
client-check-indexes =
    { $indexes ->
        [one] { $indexes } Index
       *[other] { $indexes } Indizes
    }
client-check-ok = OK: keine Probleme in { client-check-indexes } gefunden (dauerte { $seconds },{ $tenths } s)
client-check-bad = BAD: Probleme in { $bad } von { client-check-indexes } (dauerte { $seconds },{ $tenths } s)
client-check-segments =
    { $segments ->
        [one] { $segments } Segment
       *[other] { $segments } Segmente
    }
## Ein geprüfter Index in einer Zeile; $file ist die Segmentdatei seines Commits.
client-check-unreadable = konnte nicht geprüft werden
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
client-check-missing-segments = Ein Commit kann nicht gelesen werden: warum, steht in der Ausgabe.
client-check-too-new = Der Index wurde von einem neueren Lucene als dem von leia geschrieben.
client-check-counter = Der Zähler des Commits für Segmentnamen liegt nicht über jedem Segmentnamen.
## $segments nennt die Namen der Segmente.
client-check-not-found = Nicht im neuesten Commit: { $segments }
## Was eine Stufe prüft.
client-check-level-checksums = Prüfsummen
client-check-level-integrity = Integrität
client-check-level-slow = langsam

## Der Bildschirm der Commits (ADR 0145): wo die Dokumente eines Segments sind, wie das Menü der Sprünge es nennt, oder warum nirgends.
client-commits-documents = Dokumente von { $segment }
client-commits-no-reader = ohne Reader geöffnet: keine Dokumente zu zeigen
client-commits-not-in-commit = { $segment } ist nicht im geöffneten Commit

## Das Fenster zum Öffnen (ADR 0150).
client-open-stats-failed = die Statistiken des Index können nicht gelesen werden: { client-failure }

## Der Bildschirm der Dokumente (ADR 0142). $segment ist der Name eines Segments, $field der eines Felds.
client-documents-left-segment = Segment { $segment } verlassen
client-documents-segment-gone = Segment { $segment } gibt es nicht mehr
client-documents-first-of-segment = erstes Dokument von { $segment }
client-documents-last-of-segment = letztes Dokument von { $segment }
client-documents-no-next-segment = kein nächstes Segment
client-documents-no-previous-segment = kein vorheriges Segment
client-documents-no-hnsw = HNSW-Graph nicht unterstützt
client-documents-no-vector = kein Vektor in { $field }
client-documents-no-terms = { $field } hat keine Terms
## Ein Sprung vom Bildschirm der Dokumente, wie das Menü der Sprünge ihn nennt (ADR 0120).
client-documents-jump-search = die Doc Values von { $field } suchen
client-documents-jump-analyze = { $field } analysieren
client-documents-jump-commit = Commit von Segment { $segment }
client-documents-jump-similar = Dokumente wie dieses
client-documents-jump-nearest = am nächsten am Vektor von { $field }
client-documents-jump-terms = Terms von { $field }
client-documents-jump-points = Points von { $field }
client-documents-jump-graph = Graphknoten von { $field }
## Eine Funktion, die der Runtime des Index fehlt, mit ihrem Namen (ADR 0044).
client-feature-search-value = Wert suchen
client-feature-commits = Commits
client-feature-similar = Ähnliche
client-feature-nearest = Nächste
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
    kann es nicht wiederherstellen: { $reason ->
        [nothing] { client-rebuild-nothing }
        [text] { $text }
       *[failure] { client-failure }
    }
client-rebuild-nothing = der Server hat kein Feld wiederhergestellt

## Die Suchzeile der Doc Values (ADR 0074): $text ist das Eingegebene.
client-query-prefix-of-numbers = Ein Präfix ist für Doc Values aus Bytes; Zahlen nehmen einen Bereich.
client-query-range-end = Ein Bereich endet mit ] oder { "}" }.
client-query-range-shape = Ein Bereich ist [unten TO oben], mit * für keine Grenze.
client-query-empty-values = Geben Sie einen Wert, mehrere Werte, einen Bereich oder ein Präfix ein.
client-query-prefix-alone = Ein Präfix (endet auf *) steht allein in der Zeile.
client-query-after-quote = Auf ein schließendes Anführungszeichen folgt ein Leerzeichen oder das Ende.
client-query-open-quote = Ein Anführungszeichen ist nicht geschlossen.
client-query-escape = In Anführungszeichen folgt auf \ ein " oder \.
client-query-not-hex = '{ $text }' ist kein Hex: zwei aus 0-9 und a-f je Byte.
## Die Suchzeile der nächsten Vektoren (ADR 0063).
client-query-vector-end = Ein Vektor endet mit ].
client-query-doc-too-large = '{ $text }' ist zu groß für eine Dokument-ID.
client-query-empty-knn = Geben Sie eine Dokument-ID ein oder einen Vektor in Klammern wie { $example }.
client-query-no-components = Der Vektor hat keine Komponenten.
client-query-not-decimal = '{ $text }' ist keine endliche Dezimalzahl.
client-query-not-byte = '{ $text }' ist kein Byte: ein Vektor aus Bytes nimmt ganze Zahlen von -128 bis 127.

## Der Bildschirm der Suche (ADR 0143).
client-search-cancelled = Abgebrochen.
client-search-stopped = Angehalten.
client-search-total =
    { $relation ->
        [at-least] mindestens { $hits } Treffer
       *[exact] { $hits ->
            [one] { $hits } Treffer
           *[other] { $hits } Treffer
        }
    }
client-search-no-match = Kein Treffer in { $field } von Dokument { $doc }.

## Die Einstellungen der Suche, wie die Details sie zusammenfassen, jede ein Teil, den das Frontend
## mit " · " verbindet (ADR 0143 §3).
client-parser-leading-wildcards = führende Wildcards
client-parser-phrase-slop = Phrasen-Slop { $slop }
client-parser-fuzzy-edits = höchstens { $edits } Fuzzy-Änderungen
client-parser-fuzzy-prefix = Fuzzy-Präfix { $prefix }
client-parser-no-increments = keine Positionsschritte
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
client-analysis-too-long = Der Text ist länger als { $max } Zeichen.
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
client-stop-words-index-changed = Angehalten: der Index hat sich geändert.
client-stop-words-stopped = Angehalten.

## Der Bildschirm der Terms (ADR 0141).
client-terms-no-graph = kein Graph in diesem Segment
client-terms-walk-start = der erste Knoten des Wegs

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
client-analyzer-stem-exclusions = Stamm-Ausnahmen { client-analyzer-word-set }
client-analyzer-stop-tags = Stopp-Tags { client-analyzer-word-set }
client-analyzer-stem-overrides = Stamm-Vorgaben { client-analyzer-word-set }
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
client-analyzer-completion-mode-query = Abfrage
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
client-analyzer-input-word-file = Schreiben Sie den Pfad der Wortlisten-Datei nach @.
client-analyzer-input-stem-file = Schreiben Sie den Pfad der Wörterbuch-Datei nach @.
client-analyzer-input-stem-pair = Schreiben Sie jede Ersetzung als Wort=Stamm.
client-analyzer-input-whole-number = Schreiben Sie eine ganze Zahl von { $min } bis { $max }.
client-analyzer-input-shingle-size = Schreiben Sie die Größe als min-max, etwa 2-3, beide mindestens 2.
