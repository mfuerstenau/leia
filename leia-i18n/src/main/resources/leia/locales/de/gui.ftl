### Die Texte der GUI (leia-egui).

## Eine Anzahl mit ihrem Substantiv ($count)

gui-count-commits = { $count ->
    [one] { $count } Commit
   *[other] { $count } Commits
}

## Das Popup „Darstellung“ der Titelleiste (SH-9)

gui-appearance-title = Darstellung
gui-appearance-theme = Farbschema
gui-appearance-reduce-motion = Bewegung reduzieren
gui-appearance-zoom = Zoom
gui-appearance-smaller = Kleiner ({ $key })
gui-appearance-zoom-reset = Zurück auf 100 % ({ $key })
gui-appearance-larger = Größer ({ $key })
gui-appearance-language-not-saved = Nur für diesen Lauf: leia kann die Sprache nicht speichern.
gui-theme-zinc-dark = Zink dunkel
gui-theme-zinc-light = Zink hell
gui-theme-nord = Nord

## Die gewählte Sprache (SH-9)

gui-language-source-saved = gespeicherte Sprache
gui-language-source-this-run = für diesen Lauf gewählt
gui-language-source-default = Vorgabe
gui-language-unknown-left-out = Sprache { $code } aus { $source } unbekannt: stattdessen Englisch; ausgelassen: { $file }

## Die Leiste der Strg-Hinweise

gui-keys-legend = { $ctrl } + die gezeigte Taste  ·  { $ctrl } +/− Zoom  ·  F6 nächster Bereich

## Die Verben der Schaltflächen und Menüs, die viele Stellen haben

gui-action-copy = Kopieren

## Die Verben der Schaltflächen und Menüs, die viele Orte haben (mehr davon, wenn die Bildschirme umgestellt sind)

gui-action-close = Schließen
gui-action-cancel = Abbrechen
gui-action-apply = Übernehmen
gui-action-dismiss = Ausblenden
gui-action-install-runtimes = Runtimes installieren

## Die Seitenleiste: ihre Abschnitte, der Status am Fuß und die Tooltips von Umschalter und Zurück

gui-shell-section-index = INDEX
gui-shell-section-tools = WERKZEUGE
gui-shell-runtimes-reading = Runtimes werden gelesen…
gui-shell-runtimes-loaded = { $count ->
    [one] { $count } Runtime geladen
   *[other] { $count } Runtimes geladen
}
gui-shell-runtimes-none = Keine Runtime geladen
gui-shell-runtimes-some = { $loaded } von { $count ->
    [one] { $count } Runtime geladen
   *[other] { $count } Runtimes geladen
}
gui-shell-runtimes-open = Runtimes öffnen
gui-shell-no-index = Kein Index geöffnet
gui-shell-no-index-open = Index öffnen,
gui-shell-no-index-hint = um ihn zu durchsuchen.
gui-shell-reader = Lucene { $version }, mit Reader
gui-shell-no-reader = Lucene { $version }, ohne Reader
gui-shell-sidebar-expand = Seitenleiste einblenden
gui-shell-sidebar-collapse = Seitenleiste ausblenden
gui-shell-back = Zurück zu { $place } ({ $key })

## Die eigenen Schaltflächen des Fensters

gui-window-minimize = Minimieren
gui-window-maximize = Maximieren
gui-window-restore = Wiederherstellen

## Warum ein Ort nicht benutzbar ist (SH-2): Titel und Text der Seite, der Tooltip der Seitenleiste
## und ihre Schaltflächen. $place ist der Titel des Ortes, $name der Ordner des Index, $lucene etwa
## „Lucene 9.12.3“, $what eine Funktion, wie gui-feature-* sie nennt, $runtime
## etwa runtimes/lucene9, $reason was leia sagte.

gui-blocked-no-index-title = Kein Index geöffnet
gui-blocked-no-index-body = Öffnen Sie einen, um seine Terms und Dokumente zu sehen und in ihm zu suchen.
gui-blocked-no-index-tip = Braucht einen geöffneten Index
gui-blocked-no-index-action = Index öffnen
gui-blocked-no-runtime-title = Keine Runtime geladen
gui-blocked-no-runtime-body = Die Analyse nimmt ihre Komponenten aus einer geladenen Runtime, und keine ist geladen.
gui-blocked-no-runtime-tip = Braucht eine geladene Runtime
gui-blocked-needs-reader-one = { $place } braucht einen Reader
gui-blocked-needs-reader-many = { $place } brauchen einen Reader
gui-blocked-needs-reader-works = Er wurde ohne Reader geöffnet: Commits und Prüfung gehen.
gui-blocked-needs-reader-missing-body = { $reason }. { gui-blocked-needs-reader-works }
gui-blocked-needs-reader-missing-tip = Braucht einen Reader: { $runtime } ist nicht geladen, daher wurde { $name } ohne Reader geöffnet
gui-blocked-needs-reader-missing-its-runtime = seine Runtime
gui-blocked-needs-reader-chosen-body = { $name } wurde ohne Reader geöffnet: Commits und Prüfung gehen.
gui-blocked-needs-reader-chosen-tip = Braucht einen Reader: { $name } wurde ohne Reader geöffnet
gui-blocked-open-with-reader = Mit Reader öffnen
gui-blocked-lacks-title = Nicht mit { $lucene }
gui-blocked-lacks-body = { $name } wird von der Runtime von { $lucene } gelesen, die diese Funktion nicht hat: { $what }.
gui-blocked-lacks-tip = Nicht in { $lucene }: { $what }
gui-lucene = Lucene { $version }

## Eine Funktion der Runtime des geöffneten Index, als Badge und in „diese Funktion nicht hat“

gui-feature-index-stats = Index-Statistik
gui-feature-documents = Dokumente
gui-feature-stored-values = Stored Values
gui-feature-term-vectors = Term Vectors
gui-feature-positions = Positionen
gui-feature-reconstruct = Rekonstruktion
gui-feature-knn-vectors = KNN-Vektoren
gui-feature-knn-graph = KNN-Graph
gui-feature-commits = Commits
gui-feature-classic-search = Klassische Suche
gui-feature-term-search = Term-Suche
gui-feature-scoring = Scoring
gui-feature-doc-values-search = Doc-Values-Suche
gui-feature-standard-search = Standardsuche
gui-feature-stored-scan = Stored-Scan
gui-feature-check-index = Index-Prüfung
gui-feature-check-levels = Prüfstufen
gui-feature-check-threads = Prüf-Threads
gui-feature-export-terms = Term-Export

## Das Fenster, wenn leia nicht startet oder endet (die Zeilen von leias eigenem stderr bleiben englisch)

gui-failure-not-started = leia ist nicht gestartet
gui-failure-ended = leia ist beendet
gui-failure-ended-status = leia ist beendet: { $status }
gui-failure-intro = leia-gui zeigt Indexe über leia, das es mit `leia --rpc` startet. Ohne leia kann es nicht weitermachen.
gui-failure-script = Skript
gui-failure-helps = Was hilft
gui-failure-help-java = leia braucht Java 25: Setzen Sie JAVA_HOME darauf oder legen Sie sein java in den PATH.
gui-failure-help-script = leia-gui startet das leia-Skript neben sich; mit --leia <Skript> nennen Sie ein anderes.
gui-failure-help-log = leia schreibt, was schiefging, in leia.log, in seinen Statusordner (~/.local/state/leia oder %LOCALAPPDATA%\leia).
gui-failure-quit = Beenden

## Die gemeinsamen Widgets: Schließen des Dialogs, die Jobs der Titelleiste, die Teilung, die
## Tabellen, das Ausgabefeld und die Pfadzeile mit dem Systemdialog. $key ist der Name einer Taste,
## $keys mehrerer.

gui-dialog-close = Schließen ({ $key })
gui-count-jobs = { $count ->
    [one] { $count } Job
   *[other] { $count } Jobs
}
gui-jobs-running = { $count ->
    [one] { $count } Job läuft
   *[other] { $count } Jobs laufen
}
gui-jobs-ended = { $count ->
    [one] { $count } Job beendet
   *[other] { $count } Jobs beendet
}
gui-jobs-heading-running = LAUFEND
gui-jobs-heading-ended = BEENDET
gui-split-drag = Ziehen oder { $keys }, um die Teilung zu verschieben
gui-table-loading-more = Lade weitere…
gui-table-copy-row = Zeile kopieren
gui-output-nothing-yet = Noch nichts
gui-output-follow = Folgen
gui-output-follow-stop = Bei den gezeigten Zeilen bleiben
gui-output-follow-start = Das Ende zeigen, während Zeilen kommen
gui-output-copy-line = Zeile kopieren
gui-output-copy-loaded = Geladene Zeilen kopieren
gui-output-shown-none = noch nichts
gui-output-shown = Zeilen { $first }–{ $last } von { $count }
gui-path-system-dialog = { $title }, im Systemdialog
gui-path-dialog-open = Der Dialog ist offen
gui-path-folder = Ein Ordner
gui-path-file = Eine Datei
gui-picker-no-dialog = Kein Dateidialog auf diesem Desktop: Installieren Sie xdg-desktop-portal (mit einem Backend wie xdg-desktop-portal-gtk) oder zenity

## Eine Anzahl mit ihrem Substantiv, die die GUI zeigt (die gemeinsamen sind common-count-*)

gui-count-documents = { $count ->
    [one] { $count } Dokument
   *[other] { $count } Dokumente
}

## Der Zustand einer Runtime, als Badge in Über und im Ort Runtimes, und woher sie kam oder warum sie
## nicht geladen ist. $jar ist ein Dateiname, $problem was leia über eine abgelehnte Runtime sagt.

gui-runtime-state-loaded = Geladen
gui-runtime-state-missing = Fehlt
gui-runtime-state-incomplete = Unvollständig
gui-runtime-state-refused = Abgelehnt
gui-runtime-state-restart = Neustart
gui-runtime-from-jars = die Jars
gui-runtime-from-missing = Nicht installiert: { common-place-runtimes } lädt sie herunter.
gui-runtime-from-incomplete = Ein Jar fehlt: { common-place-runtimes } lädt es herunter.
gui-runtime-from-incomplete-jar = { $jar } fehlt.
gui-runtime-from-refused = leia lehnt sie ab.
gui-runtime-from-restart = Nach dem Laden der Jars installiert: Sie wird geladen, wenn leia neu startet.

## Über (SH-1). $key ist der Name einer Taste.

gui-about-button = Über leia ({ $key })
gui-about-title = Über leia
gui-about-tab-notices = Hinweise
gui-about-tagline = Ein schreibgeschützter Lucene-Index-Inspektor · Build { $commit }, { $when }
gui-about-open-link = Im Browser öffnen
gui-about-copy-link = Link kopieren
gui-about-copied = Kopiert
gui-about-java = Java
gui-about-runtimes = Runtimes
gui-about-runtimes-runtime = Runtime
gui-about-runtimes-reads = Liest
gui-about-runtimes-state = Zustand
gui-about-runtimes-from = Woher, oder warum nicht
gui-about-server = { $name } in { $home }: Lucene { $version }, liest zuerst { $majors }
gui-about-server-default = Ein Server
gui-about-open-index = Geöffneter Index
gui-about-no-index = Kein Index geöffnet.
gui-about-read-by = Gelesen von
gui-about-read-by-nothing = niemandem: ohne Reader geöffnet, daher gehen nur Commits und Prüfung
gui-about-read-by-reader = { $by }, mit Reader
gui-about-read-by-reader-docs = { $by }, mit Reader: { $docs }
gui-about-opened-without-reader = Er wurde ohne Reader geöffnet.

## Das Badge und das Menü des geöffneten Index in der Titelleiste (OP-4, OP-5). $by ist die Version
## von Lucene oder der Server, $indexes und $docs Anzahlen, $reopen und $close Namen von Tasten.

gui-index-badge = Lucene { $version }
gui-index-badge-no-reader = Lucene { $version } · kein Reader
gui-index-tip = { $label }: Neu öffnen ({ $reopen }) und Schließen ({ $close })
gui-index-read-with-reader = { $by }, mit Reader: { $indexes }
gui-index-read-with-reader-docs = { $by }, mit Reader: { $indexes }, { $docs }
gui-index-read-without-reader = { $by }, ohne Reader: seine Commits und die Prüfung
gui-index-why-no-reader = Neu öffnen braucht einen Reader: Öffnen Sie den Index mit einem, um seinen neuen Commits zu folgen.
gui-index-why-no-feature = Die Runtime dieses Index kann ihn nicht neu öffnen.
gui-index-close-failed = Schließen fehlgeschlagen: { $error }
gui-index-reopened = Neu geöffnet: { $what }.
gui-index-reopened-docs = Neu geöffnet: { $what }, { $docs }.
gui-index-unchanged-commit = Unverändert: { $commit } ist weiter der neueste Commit.
gui-index-unchanged = Unverändert: Kein Index hat einen neueren Commit.
gui-index-the-commit = der Commit
gui-index-newer-commit = ein neuerer Commit

## Das Öffnen-Fenster (OP-1 bis OP-5). $path ist ein Pfad, $by die Version von Lucene oder der Server.

gui-action-clear = Leeren
gui-open-title = Index öffnen
gui-open-subtitle = Nur lesend: leia schreibt nie in einen Index.
gui-open-the-index = Der Index
gui-open-closed-badge = Geschlossen
gui-open-closed = { $path }: Seine Bildschirme und Jobs sind beendet.
gui-open-not-started = Das Öffnen-Fenster ist nicht gestartet
gui-open-path-example = ~/indexe/…
gui-open-hint = Ein Ordner mit einem Index oder mit Indexen darunter.
gui-open-directory-hint = Wie Lucene die Dateien liest.
gui-open-reader = Dokumente lesen
gui-open-reader-switch = Einen Reader öffnen
gui-open-reader-hint = Ohne einen gehen nur die Commits und die Prüfung.
gui-open-recent = Zuletzt
gui-open-recent-clear-tip = Die letzten Pfade vergessen
gui-open-recent-tip = Klicken zum Auswählen, Doppelklick zum Öffnen
gui-open-failed-title = Der Index wurde nicht geöffnet
gui-open-without-reader = Ohne Reader öffnen
gui-open-opened-badge = Geöffnet
gui-open-mode-reader = mit Reader
gui-open-mode-no-reader = ohne Reader: nur seine Commits und die Prüfung
gui-open-counts-docs = { $indexes } · { $docs }
gui-open-read-by = Gelesen von { $by }, { $mode }. { $counts }.
gui-open-skipped = Übersprungen { $path }: { $message }
gui-open-works-on-it = Was damit geht
gui-open-reopen-tip = Den neuesten Commit öffnen, falls er sich geändert hat
gui-open-close-tip = Den Index schließen und seine Jobs beenden
gui-open-another = Anderen Index öffnen

## Die Verben und Sätze, die mehrere Orte teilen

gui-action-read-again = Neu lesen
gui-action-try-again = Erneut versuchen
gui-action-done = Fertig
gui-error-didnt-work = Das hat nicht geklappt

## Das Runtimes-Fenster (RT-1 bis RT-6). $dir ist ein Ordner, $mirror der Name eines Mirrors, $folder der einer Runtime.

gui-runtimes-intro = leia liest jede Lucene-Version mit einer eigenen Runtime.
gui-runtimes-intro-dir = leia liest jede Lucene-Version mit einer eigenen Runtime, heruntergeladen nach { $dir }.
gui-runtimes-not-started = Das Runtimes-Fenster ist nicht gestartet
gui-runtimes-col-runtime = Runtime
gui-runtimes-col-majors = Liest Indexe von
gui-runtimes-col-state = Zustand
gui-runtimes-col-download = Download
gui-runtimes-cancel-install = Installation abbrechen
gui-runtimes-checking = Die vorhandenen Jars werden geprüft…
gui-runtimes-plan-failed = Der Plan ist fehlgeschlagen.
gui-runtimes-plan-failed-title = leia kann keine Installation planen
gui-runtimes-loading = Die Runtimes werden geladen…
gui-runtimes-unused = Ungenutzte Dateien
gui-runtimes-unused-hint = Werden mit der Installation entfernt, außer sie sind abgewählt.
gui-runtimes-mirror = Herunterladen von
gui-runtimes-mirror-hint = Wird zuerst versucht; die anderen folgen, wenn er fehlschlägt.
gui-runtimes-remove-unused = Ungenutzte Dateien entfernen
gui-runtimes-install = Installieren
gui-runtimes-install-count = { $count ->
    [one] { $count } Runtime installieren
   *[other] { $count } Runtimes installieren
}
gui-runtimes-local-copy = Lokale Kopie
gui-runtimes-uncheck-all = Alle abwählen
gui-runtimes-check-all = Alle zum Herunterladen wählen
gui-runtimes-cancelling = { $count ->
    [one] { $count } Runtime wird abgebrochen
   *[other] { $count } Runtimes werden abgebrochen
}
gui-runtimes-installing = { $count ->
    [one] { $count } Runtime wird installiert
   *[other] { $count } Runtimes werden installiert
}
gui-runtimes-jar-waiting = wartet
gui-runtimes-jar-cancelled = abgebrochen
gui-runtimes-retry = Erneut versuchen
gui-runtimes-retry-from = Erneut von { $mirror }
gui-runtimes-skip = { $folder } überspringen
gui-runtimes-stop-install = Installation beenden
gui-runtimes-retry-title = Download fehlgeschlagen
gui-runtimes-retry-body = { $jar } konnte nicht von { $mirror } heruntergeladen werden: { $reason }. Versuchen Sie es von einem anderen Mirror erneut, überspringen Sie { $folder } oder brechen Sie ab.
gui-runtimes-reopen = Öffnen Sie den Index neu, um ihn mit der neuen Runtime zu lesen.
gui-runtimes-totals-download = { $runtimes } · { $jars } · { $size } herunterzuladen
gui-runtimes-totals-remove = { $files } zu entfernen
gui-runtimes-totals-nothing = Nichts gewählt

## Die Jars (EX-1, EX-2). $folder ist der Ordner einer Runtime oder ein Pfad, $jars eine Anzahl, $key der Name einer Taste.

gui-action-list-again = Erneut auflisten
gui-jars-description = Jars mit eigenen Analysekomponenten, Codecs oder Formaten, geladen, wie --jar sie beim Start lädt. Sie bleiben geladen, bis leia endet.
gui-jars-filter = Jars
gui-jars-chain-missing-title = Installieren Sie zuerst { $folder }
gui-jars-chain-missing-body = Sobald Jars geladen sind, lädt eine danach installierte Runtime von Lucene 10 erst, wenn leia neu startet.
gui-jars-chain-restart-title = { $folder } wartet auf einen Neustart
gui-jars-chain-restart-body = Sie wurde installiert, nachdem Jars geladen waren: Sie lädt, wenn leia neu startet.
gui-jars-list-failed = Die Jars lassen sich nicht auflisten
gui-jars-add = Jars hinzufügen
gui-jars-adding = Füge hinzu…
gui-jars-add-button = Hinzufügen
gui-jars-path-example = ~/leia-jars/…
gui-jars-pick-title = Ein Jar hinzufügen
gui-jars-hint = Ein Jar oder ein Ordner mit Jars; { $key } vervollständigt.
gui-jars-chain-title = Die Runtime von Lucene 10
gui-jars-chain-summary = { $jars } aus { $folder }, zuerst in der Kette
gui-jars-added = Hinzugefügt
gui-jars-added-summary = { $jars }, in der Reihenfolge des Ladens
gui-jars-none-title = Keine Jars hinzugefügt
gui-jars-none-body = Jars, die hier mit --jar oder aus dem Jars-Ordner von leias Konfiguration hinzukommen, erscheinen hier, nach denen der Runtime von Lucene 10.
gui-jars-col-jar = Jar
gui-jars-col-folder = Ordner
gui-jars-nothing-loaded = Nichts wurde geladen
gui-jars-loaded = { $count ->
    [one] { $count } Jar geladen
   *[other] { $count } Jars geladen
}
gui-jars-loaded-before = Zuvor geladen
gui-jars-nothing-own = keine eigene Analysekomponente, kein eigener Codec und kein eigenes Format
gui-jars-kind-analyzers = Analyzer
gui-jars-kind-tokenizers = Tokenizer
gui-jars-kind-codecs = Codecs
gui-jars-kind-postings-formats = Postings-Formate
gui-jars-kind-doc-values-formats = Doc-Values-Formate
gui-jars-kind-vectors-formats = Vektor-Formate

## Das Log (SH-5). $level ist der Name einer Stufe, $size eine Größe, die Anzahlen Zahlen.

gui-log-description = leias Logeinträge ab der gezeigten Stufe, wie sie kommen. Wer eine Stufe wählt, stellt auch die ein, mit der leia loggt; der nächste Start loggt wieder mit INFO.
gui-log-not-started = Das Log ist nicht gestartet
gui-log-records = Einträge
gui-log-empty-title = Kein Eintrag auf dieser Stufe
gui-log-empty-body = Einträge erscheinen hier, wie leia sie schreibt. Eine ausführlichere Stufe zeigt mehr.
gui-log-logs-at = leia loggt mit { $level }
gui-log-copy-all = Alle kopieren
gui-log-copy-tip = Die gezeigten Einträge, wie leia.log sie hat
gui-log-dropped = { $count ->
    [one] der älteste Eintrag ({ $count }) wurde verworfen
   *[other] die ältesten { $count } Einträge wurden verworfen
}
gui-log-copied-lines = { $count ->
    [one] { $count } Zeile kopiert
   *[other] { $count } Zeilen kopiert
}
gui-log-copied-of = { $lines } von { $selected ->
    [one] { $selected } Zeile
   *[other] { $selected } Zeilen
} kopiert; Alle kopieren kopiert jeden Eintrag
gui-log-copied-records = { $records ->
    [one] { $records } Eintrag kopiert, { $size }
   *[other] { $records } Einträge kopiert, { $size }
}

## Der Export-Dialog (XC-1 bis XC-3). $key und $tab sind Namen von Tasten, $error leias Worte zur Datei.

gui-action-export = Exportieren
gui-action-hide = Ausblenden
gui-export-running = Ein Export läuft: sein Dialog ist in den Jobs der Titelleiste ({ $key }).
gui-export-not-started = Der Export ist nicht gestartet
gui-export-running-hint = Ausblenden lässt ihn in den Jobs der Titelleiste weiterlaufen; Abbrechen bricht ihn ab.
gui-export-file-example = Eine Datei auf diesem Rechner
gui-export-pick = Exportieren nach
gui-export-overwrite-title = Überschreiben?
gui-export-overwrite-body = { $error }. Überschreiben ersetzt sie.
gui-export-overwrite = Überschreiben
gui-export-file-hint = Ein Pfad auf diesem Rechner; { $key } vervollständigt ihn. Nie im Ordner eines Index.
gui-export-copy-json = JSON kopieren
gui-export-copy-json-tip = Dasselbe JSON in die Zwischenablage ({ $key })
gui-export-open-tip = In eine Datei, wobei { $tab } ihren Pfad vervollständigt ({ $key })
gui-export-terms-body = Jeder Term des Feldes in einer eigenen Zeile, vom ersten an.
gui-export-document-body = Jeder gespeicherte Wert ganz und seine Term Vectors, mit der Struktur des Feldes.
gui-export-done = Exportiert.
gui-export-failed = Der Export ist fehlgeschlagen.
gui-export-closed = Der Index wurde geschlossen, was den Export abgebrochen hat.
gui-export-job-terms = Terms von { $field } werden exportiert
gui-export-job-document = Dokument { $doc } wird exportiert
gui-export-show = Den Export zeigen
gui-export-delimiter = Trennzeichen
gui-export-format = Format
gui-export-format-hint = { common-export-format-luke.title }: der Term und seine Dokumentfrequenz. { common-export-format-full.title }: auch die gesamte Termfrequenz und ob der Term Text oder Hex ist.
gui-export-indexed = Indizierte Terms und Points
gui-export-rebuilds = Aus den Postings und den Points rekonstruiert, was bei einem großen Index länger dauert.
gui-export-no-rebuild = Die Runtime dieses Index kann sie nicht rekonstruieren.

## Der Konverter (XC-4). $index ist der Name des Index, $key der Name einer Taste.

gui-action-start-again = Neu starten
gui-action-stop = Abbrechen
gui-action-back = Zurück
gui-convert-index-fallback = der geöffnete Index
gui-convert-intro = Eine Kopie von { $index } in einem neueren Lucene, in einen neuen, leeren Ordner, geschrieben von der gewählten Runtime. Der Index selbst wird nur gelesen.
gui-convert-not-started = Der Konverter ist nicht gestartet
gui-convert-closed = Der Index wurde geschlossen, was diese Kopie abgebrochen hat.
gui-convert-no-writer-message = Keine Runtime kann eine Kopie dieses Index schreiben
gui-convert-no-writer-title = Keine Runtime kann eine Kopie schreiben
gui-convert-no-writer-help = { $message }. Installieren Sie die Runtimes, die Sie brauchen, und starten Sie dann neu.
gui-convert-running-hint = Abbrechen ({ $key }) bricht die Kopie ab, und nichts von ihr bleibt übrig. Sie läuft weiter, während andere Orte gezeigt werden; das Schließen des Index bricht sie auch ab.
gui-convert-written = Die Kopie ist geschrieben.
gui-convert-write-another = Weitere schreiben
gui-convert-open-copy = Kopie öffnen
gui-convert-stopped = Beendet: Nichts von der Kopie bleibt übrig.
gui-convert-folder-example = Ein neuer oder leerer Ordner
gui-convert-pick = Der Ordner der Kopie
gui-convert-folder-hint = Ein neuer oder leerer Ordner, außerhalb jedes Indexordners; { $key } vervollständigt ihn.
gui-convert-write = Kopie schreiben
gui-convert-job = Kopie wird geschrieben
gui-convert-job-with = Kopie wird mit Lucene { $version } geschrieben
gui-convert-job-starting = Kopie wird gestartet…
gui-convert-segments-keep = Eines je Segment, in Reihenfolge
gui-convert-segments-one = Zu einem zusammengeführt
gui-convert-norms-copy = Kopiert
gui-convert-norms-recompute = Neu berechnet
gui-convert-norms-fixed = Das Ziel lässt keine Wahl: Sie werden kopiert.
gui-convert-plan = Plan
gui-convert-plan-failed = Der Plan ist fehlgeschlagen
gui-convert-plan-errors = Die Kopie kann nicht geschrieben werden
gui-convert-summary = { $segments } · Norms { $norms }
gui-convert-summary-keep = Segmente beibehalten
gui-convert-summary-one = ein Segment

## Die Prüfung (CH-1 bis CH-3). $key ist der Name einer Taste.

gui-check-description = Lucenes CheckIndex meldet, was kaputt ist; es schreibt nichts und geht auch ohne Reader.
gui-check-col-target = Index oder Segment
gui-check-list-again-tip = Die Indexe und die Segmente ihrer neuesten Commits erneut auflisten
gui-check-not-started = Die Prüfung ist nicht gestartet
gui-check-list-failed = Die Segmente lassen sich nicht auflisten
gui-check-output = Ausgabe
gui-check-empty-title = Noch keine Prüfung
gui-check-empty-body = Ihr Bericht erscheint hier, während er kommt, und folgt seinem Ende, bis Sie hochscrollen.
gui-check-no-levels = Das CheckIndex dieses Lucene hat keine Stufen
gui-check-one-thread = Das CheckIndex dieses Lucene läuft in einem Thread
gui-check-clear-marks = Markierungen löschen
gui-check-mark-all = Alle markieren
gui-check-marked = Markierte prüfen
gui-check-all = Alle prüfen
gui-check-marked-tip = Die markierten Indexe und Segmente prüfen ({ $enter })
gui-check-all-tip = Jeden Index prüfen ({ $enter }); { $space } markiert eine Zeile, um sie allein zu prüfen
gui-check-level-of = Stufe { $level }
gui-check-skipped = { $text } · beim Öffnen übersprungen
gui-check-mark-none = Markieren, um es allein zu prüfen
gui-check-mark-some = Einige seiner Segmente sind markiert
gui-check-mark-all-marked = Markiert

## Die Commits (CO-1 bis CO-3). $file ist eine segments_N, $segment der Name eines Segments; Generationen,
## Versionen und Dokument-Ids sind Daten.

gui-commits-description = Die Commits des Index und ihre Segmente.
gui-commits-read-again-tip = Die Commits dieses Indexverzeichnisses neu lesen
gui-commits-not-started = Die Commits sind nicht gestartet
gui-commits-list-failed = Die Commits lassen sich nicht auflisten
gui-commits-none-title = Keine Commits
gui-commits-none-body = Dieses Indexverzeichnis hat keine segments_N-Datei.
gui-commits-index-directories = { $count ->
    [one] { $count } Indexverzeichnis
   *[other] { $count } Indexverzeichnisse
}
gui-commits-no-reader = ohne Reader
gui-commits-file-opened = { $file } geöffnet
gui-commits-opened-commit = Der geöffnete Commit
gui-commits-badge-opened = geöffnet
gui-commits-no-segments-title = Keine Segmente
gui-commits-no-segments-body = Dieser Commit kann nicht gelesen werden: Die Details sagen, warum.
gui-commits-segments-span = { $count } · Dokumente 0–{ $last }
gui-commits-the-commit = Der Commit
gui-commits-cannot-read = { $file } kann nicht gelesen werden
gui-commits-docs-deleted = { $docs } · { $deleted } gelöscht
gui-commits-reader-opened = der geöffnete Commit
gui-commits-reader-not-opened = nicht der geöffnete Commit: Seine Dokumente sind nicht auf den anderen Bildschirmen
gui-commits-files = Dateien
gui-commits-lucene-codec-min = Lucene { $version } (Teile aus { $min }) · Codec { $codec }
gui-commits-documents-of = Dokumente von { $segment }
gui-commits-compound = Compound
gui-commits-blocks = Blöcke
gui-commits-generations = Generationen
gui-commits-generations-value = Löschungen { $deletes } · Field Infos { $field-infos } · Doc Values { $doc-values }
gui-commits-overlays = Overlays
gui-commits-id = Id
gui-commits-files-size-unknown = { $count } · Größe unbekannt

## Die Übersicht (OV-1 bis OV-4). $field ist der Name eines Feldes, $term ein Term, die Anzahlen sind
## Zahlen; eine Generation und eine Version sind Daten.

gui-action-export-dialog = Exportieren…
gui-overview-count = Zählen
gui-overview-count-all = Alle zählen
gui-overview-all-counted = Jedes Feld mit Postings ist gezählt.
gui-overview-no-count = Die Runtime dieses Index zählt keine Terms.
gui-overview-scanning-stored-now = Die Stored Fields werden gerade gescannt.
gui-overview-no-stored-scan = Die Runtime dieses Index scannt keine Stored Fields.
gui-overview-top = Top
gui-overview-fewer = Weniger Top-Terms
gui-overview-more = Mehr Top-Terms
gui-overview-not-started = Die Übersicht ist nicht gestartet
gui-overview-scanning-stored = Stored Fields werden gescannt
gui-overview-docs-of = { $done } von { $count ->
    [one] { $count } Dokument
   *[other] { $count } Dokumenten
}
gui-overview-scan-failed = Das Scannen der Stored Fields ist fehlgeschlagen
gui-overview-scan-failed-body = Der Scan ist fehlgeschlagen.
gui-overview-scan-again = Erneut scannen
gui-overview-points-vector = Points, Vektor
gui-overview-a-field = einem Feld
gui-overview-queued-count = { $count } warten
gui-overview-counting-of = Terms von { $field } werden gezählt
gui-overview-subtitle = { $path } · { $directory } · gelesen von Lucene { $runtime }
gui-overview-subtitle-server = { $path } · { $directory } · gelesen von Lucene { $runtime } von { $server }
gui-overview-deleted-of = { $deleted } gelöscht · { $count } insgesamt
gui-overview-deleted-indexes = { $deleted } gelöscht · { $indexes }
gui-overview-merged = vollständig zusammengeführt · { $file }
gui-overview-generation = { $file } · Generation { $generation }
gui-overview-in-commits = { $count ->
    [one] in { $count } Commit
   *[other] in { $count } Commits
}
gui-overview-created-by = erzeugt von { $major }
gui-overview-oldest-segment = ältestes Segment { $version }
gui-overview-fields-with-postings = { $count ->
    [one] in { $count } Feld mit Postings
   *[other] in { $count } Feldern mit Postings
}
gui-overview-count-to-know = Mit „Alle zählen“ ermitteln
gui-overview-skipped = { $path } wurde übersprungen
gui-overview-stored-of = Stored Fields aus { $segments } Segmenten, { $cached } aus dem Cache
gui-overview-no-field-title = Kein Feld ausgewählt
gui-overview-no-field-body = Wählen Sie ein Feld, um es ganz und seine Top-Terms zu sehen.
gui-overview-count-terms = Terms zählen
gui-overview-no-terms = Keine Terms
gui-overview-no-postings = { $field } hat keine Postings, also keine Terms.
gui-overview-count-failed = Das Zählen ist fehlgeschlagen
gui-overview-count-again = Erneut zählen
gui-overview-count-body = Das Zählen der Terms von { $field } liest seine Postings und behält die { $n } häufigsten. { $key } auf dem Feld zählt es auch.
gui-overview-not-counted = Noch nicht gezählt
gui-overview-queued = In der Warteschlange
gui-overview-queued-body = { $field } wird gezählt, sobald die Felder davor gezählt sind.
gui-overview-counting = Wird gezählt
gui-overview-counting-body = { $count ->
    [one] Bisher { $count } Term. Die dahinter wartenden Felder werden eines nach dem anderen gezählt.
   *[other] Bisher { $count } Terms. Die dahinter wartenden Felder werden eines nach dem anderen gezählt.
}
gui-overview-export-tip = Die Terms von { $field } in eine Datei
gui-overview-analyze-for = Für { $field } analysieren
gui-overview-analyze-tip = Ein Text, analysiert mit dem Analyzer dieses Feldes, in der Analyse
gui-overview-not-indexed = { $field } ist nicht indiziert: Es hat keinen Analyzer.
gui-overview-storing = Dokumente mit { $field }
gui-overview-stored-in-none = Der Scan der Stored Fields hat { $field } in keinem Dokument gefunden.
gui-overview-no-stored-filter = Die Runtime dieses Index kann die Dokumente nicht nach einem Stored Field filtern.
gui-overview-storing-tip = Die Dokumente mit einem darin gespeicherten Wert, in den Dokumenten
gui-overview-on-terms = { $kind } von { $field } in den Terms
gui-overview-no-document = kein Dokument
gui-overview-stored-in = Gespeichert in
gui-overview-top-of = Top { $shown } von { $count ->
    [one] { $count } Term
   *[other] { $count } Terms
}
gui-overview-count-top = Top { $n } zählen
gui-overview-search-tip = Die Dokumente mit „{ $term }“ in { $field }
gui-overview-no-live = Kein Live-Dokument hat einen Term in { $field }.

## Die Zeilenarten des Terms-Bildschirms, die auch der Sprung aus der Übersicht nennt

gui-terms-point-tree = Point-Baum

## Die Terms (TE-1 bis TE-7). $term ist ein Term, $field der Name eines Feldes; die Id eines Dokuments
## ist eine Zahl, die die Sprache gruppiert, eine Ordinalzahl, eine Ebene und die Nummer eines Segments sind Daten.

gui-terms-description = Die Terms, Points und Graphen der Felder.
gui-terms-not-started = Die Terms sind nicht gestartet
gui-terms-fields-with = { $count ->
    [one] { $count } Feld mit Postings, Points oder Vektoren
   *[other] { $count } Felder mit Postings, Points oder Vektoren
}
gui-terms-no-fields-title = Kein Feld hat Postings, Points oder Vektoren
gui-terms-no-fields-body = Dieser Index speichert nur Werte: Seine Dokumente und Commits zeigen, was er hält.
gui-terms-search-tip = Die Dokumente mit „{ $term }“ in { $field }, in der Suche
gui-terms-open-document = Dokument { $doc } öffnen
gui-terms-open-document-tip = In den Dokumenten ({ $key })
gui-terms-with-positions = mit den Positionen von „{ $term }“
gui-terms-of = { $shown } von { $count }
gui-terms-of-loaded-more = { $shown } von { $count } geladen, weitere folgen
gui-terms-filter-fields = Felder filtern…
gui-terms-no-match-title = Kein Feld passt
gui-terms-no-match-body = Der Name keines Feldes enthält, was der Filter sagt.
gui-terms-no-field-body = Wählen Sie ein Feld, um seine Terms, Points oder Graphen zu sehen.
gui-terms-seek = Term suchen…
gui-terms-come-once-selected = Seine Terms kommen, sobald es ausgewählt ist.
gui-terms-read-failed = Das Lesen der Terms ist fehlgeschlagen
gui-terms-none-from = Kein Term von { $field } steht bei oder nach „{ $term }“.
gui-terms-loaded-more = { $count } geladen, weitere folgen
gui-terms-from = { $count } ab „{ $term }“
gui-terms-from-sought = { $count } ab dem gesuchten Term
gui-terms-postings-body = Die Dokumente des ausgewählten Terms.
gui-terms-documents-filter = Der Filter der Dokumente
gui-terms-only-tip = Nur die Postings, die der Filter trifft ({ $key })
gui-terms-only = Nur diese
gui-terms-no-term = Kein Term ausgewählt
gui-terms-no-term-body = Wählen Sie einen Term, um seine Dokumente zu sehen.
gui-terms-postings-failed = Das Lesen der Postings ist fehlgeschlagen
gui-terms-in-filter = im Filter
gui-terms-document-at = Dokument { $doc }
gui-terms-column-cell = Zelle
gui-terms-tree-sub = { $dimensions }d × { $bytes } B · { $points } in { $docs } · { $segments }
gui-terms-shown-as = Gezeigt als
gui-terms-no-tree = Kein Point-Baum
gui-terms-cells-come = Seine Zellen kommen, sobald es ausgewählt ist.
gui-terms-tree-failed = Das Lesen des Point-Baums ist fehlgeschlagen
gui-terms-tree-hint = { $key } öffnet eine Zelle oder die Points eines Blatts
gui-terms-leaf-body = Die Points einer Blattzelle.
gui-terms-no-leaf = Kein Blatt geöffnet
gui-terms-no-leaf-body = { $key } auf einer Blattzelle zeigt ihre Points mit ihren Dokumenten.
gui-terms-segment = Segment { $segment }
gui-terms-leaf-of = Blatt von { $segment }
gui-terms-leaf-sub = { $points } · Zelle { $cell }
gui-terms-points-of = { $shown } von { $count ->
    [one] { $count } Point
   *[other] { $count } Points
}
gui-terms-cut-short = abgeschnitten
gui-terms-column-graph = Graph
gui-terms-graph-sub = { $dimensions } Dimensionen · { $encoding } · { $similarity }
gui-terms-no-graphs = Keine Graphen
gui-terms-no-graphs-runtime = Die Runtime dieses Index liest keine HNSW-Graphen.
gui-terms-graphs-come = Seine Graphen kommen, sobald es ausgewählt ist.
gui-terms-graphs-failed = Das Lesen der Graphen ist fehlgeschlagen
gui-terms-graph-hint = { $key } klappt auf oder zeigt einen Knoten
gui-terms-node-doc = { $ord } → Dok. { $doc }
gui-terms-entry-node = Einstieg { $node }
gui-terms-level = Ebene { $level }
gui-terms-more = { $count } weitere
gui-terms-neighbours-body = Die Nachbarn eines Knotens, Ebene für Ebene.
gui-terms-node-failed = Das Lesen des Knotens ist fehlgeschlagen
gui-terms-no-node = Kein Knoten gezeigt
gui-terms-no-node-body = { $key } auf einem Knoten oder dem Einstieg eines Segments zeigt seine Nachbarn mit ihren Scores.
gui-terms-on-level = nur auf Ebene { $level }
gui-terms-on-levels = auf { $count } Ebenen
gui-terms-node-title = Knoten { $ord } · Dokument { $doc }
gui-terms-walk-back = Der Knoten davor auf dem Weg ({ $key })
gui-terms-walk-first = Der erste Knoten des Wegs
gui-terms-walk = Weg
gui-terms-walk-hint = { $key } geht zum ausgewählten Nachbarn weiter

## Die Dokumente (DO-1 bis DO-8). $doc und $norm sind Daten, die Anzahlen und $last Zahlen.

gui-action-previous = Zurück
gui-action-next = Weiter
gui-documents-description = Die Felder und Werte eines Dokuments.
gui-documents-not-started = Die Dokumente sind nicht gestartet
gui-documents-no-reading = Die Runtime dieses Index liest keine Dokumente.
gui-documents-none-shown = Kein Dokument wird gezeigt.
gui-documents-none-title = Keine Dokumente
gui-documents-none-body = Dieser Index hat keine Dokumente: Seine Commits zeigen, was er hält.
gui-documents-cannot-read = Dokument { $doc } kann nicht gelesen werden
gui-documents-in-segment = Segment { $segment }, { $doc } von 0–{ $last }
gui-documents-in-segment-pinned = Segment { $segment } angeheftet, { $doc } von 0–{ $last }
gui-documents-before = Das Dokument davor ({ $key })
gui-documents-next = Das nächste Dokument ({ $key })
gui-documents-filter-before = Der Filtertreffer davor ({ $key })
gui-documents-filter-next = Der nächste Filtertreffer ({ $key })
gui-documents-go-to = Gehe zu
gui-documents-go-to-tip = Ein Dokument nach seiner Nummer ({ $key })
gui-documents-segment-before = Das Segment davor ({ $key })
gui-documents-segment-next = Das nächste Segment ({ $key })
gui-documents-pin = Segment anheften: Die Schritte bleiben darin ({ $key })
gui-documents-unpin = Segment lösen: Die Schritte verlassen es wieder ({ $key })
gui-documents-matches-failed = Treffer nicht auffindbar
gui-documents-matches-in = { $count ->
    [one] Treffer in { $count } Feld
   *[other] Treffer in { $count } Feldern
}
gui-documents-no-matches = ohne Treffer zum Markieren
gui-documents-search-hit = Ein Suchtreffer
gui-documents-hit = Dokument { $index } von { $count } mit dem Term
gui-documents-hit-other = Das Dokument { $index } von { $count } des Terms ist { $doc }; dies ist ein anderes
gui-documents-building = wird gebaut…
gui-documents-filter-steps = { $previous } und { $next } gehen durch seine Treffer
gui-documents-doc-values-as = Doc Values als
gui-documents-hide-empty = Leere ausblenden
gui-documents-hide-empty-tip = Die Felder ausblenden, in denen das Dokument nichts hat ({ $key })
gui-documents-seek = Feld suchen…
gui-documents-seek-tip = Wählt das erste Feld ab dem Getippten ({ $key })
gui-documents-empty-hidden = { $fields }, die leeren ausgeblendet
gui-documents-empty-count = { $fields } · { $count } leer
gui-documents-more = { $text } (+{ $count } weitere)
gui-documents-dv = dv: { $values }
gui-documents-norm-length = { $norm } → Länge { $low }
gui-documents-norm-lengths = { $norm } → Länge { $low }–{ $high }
gui-documents-at-boost = bei Boost 1
gui-documents-no-field-body = Wählen Sie ein Feld, um zu sehen, was das Dokument darin hat.
gui-documents-vector-length = { $dimensions }d, Länge { $length }
gui-documents-graph-node = Graphknoten
gui-documents-search-values = Nach diesen Doc Values suchen
gui-documents-like = Ähnliche Dokumente
gui-documents-analyze = Diesen Wert analysieren
gui-documents-commit-of = Commit des Segments { $segment }
gui-documents-nearest = Dokumente, die diesem Vektor am nächsten sind
gui-documents-cannot-find = Nicht auffindbar: { $error }
gui-documents-matches-detail = { $count } in { $values } · Offsets aus { $source }
gui-documents-first-only = nur die ersten
gui-documents-term = Term „{ $term }“
gui-documents-positions-failed = Die Positionen lassen sich nicht lesen: { $error }
gui-documents-no-positions = Keine Positionen indiziert.
gui-documents-cut = gekürzt, { $size } insgesamt
gui-documents-view-tip = Den ganzen Wert als Text, Hex, JSON oder Elemente ({ $key })
gui-documents-no-view = Die Runtime dieses Index kann keinen Wert ganz lesen.
gui-documents-load = Laden
gui-documents-load-tip = Seine Terms mit ihren Positionen ({ $key })
gui-documents-no-term-vectors = Die Runtime dieses Index kann keine Term Vectors lesen.
gui-documents-term-vector-failed = Der Term Vector lässt sich nicht lesen
gui-documents-rebuild-terms = Rekonstruiert die Terms, mit denen es indiziert wurde ({ $key })
gui-documents-rebuild-points = Rekonstruiert die Points, mit denen es indiziert wurde ({ $key })
gui-documents-rebuild-terms-points = Rekonstruiert die Terms und Points, mit denen es indiziert wurde ({ $key })
gui-documents-rebuilding = { $field } wird rekonstruiert
gui-documents-rebuild-failed = Die Rekonstruktion ist fehlgeschlagen
gui-documents-again = Erneut
gui-documents-position-order = In Positionsreihenfolge

## Die Wertansicht (DO-3). $why sagt, was falsch ist, $escapes ist die Schreibweise der Escapes selbst.

gui-viewer-doc-value = { $kind }-Doc-Value
gui-viewer-float32-vector = float32-Vektor
gui-viewer-byte-vector = byte-Vektor
gui-viewer-text = Text
gui-viewer-hex = Hex
gui-viewer-copied-text = Text
gui-viewer-copied-hex = Hex
gui-viewer-copied-items = Elemente
gui-viewer-items-wrong = Elemente: { $why }
gui-viewer-key-value-wrong = Schlüssel/Wert: { $why }
gui-viewer-escape-end = Nach einem \ am Ende fehlt ein Zeichen.
gui-viewer-escape-hex = \x braucht zwei Hexziffern von 00 bis 7f.
gui-viewer-escape-unicode = \u braucht einen Zeichencode in Hex in geschweiften Klammern, etwa \u{ "{" }1f{ "}" }.
gui-viewer-escape-unknown = unbekannter Escape \{ $char }; \\ ist ein Backslash.
gui-viewer-cut-failed = Gekürzt; der ganze Wert lässt sich nicht holen: { $error }
gui-viewer-cut-fetching = Bei { $at } von { $size } gekürzt; der ganze Wert wird geholt…
gui-viewer-match = Treffer { $index } von { $count }
gui-viewer-text-shows = Text zeigt sie
gui-viewer-not-copied = Nicht kopiert: Der ganze Wert ist noch nicht da.
gui-viewer-copied = { $size } als { $as } kopiert.
gui-viewer-detail = Dokument { $doc } · { $kind } · { $size }
gui-viewer-cut = gekürzt
gui-viewer-copy-tip = Den Wert so kopieren, wie er gezeigt wird ({ $key })
gui-viewer-delimiters = Trennzeichen
gui-viewer-delimiters-body = Wo der Wert in Elemente und ein Element in Schlüssel und Wert getrennt wird. Escapes: { $escapes }
gui-viewer-value-of = Wert { $index } von { $count }
gui-viewer-next = Der nächste Wert ({ $key })
gui-viewer-previous = Der Wert davor ({ $key })

## Die Analyse (AN-1 bis AN-6). $step ist der Name einer Komponente, $why leias Worte.

gui-count-tokens = { $count ->
    [one] { $count } Token
   *[other] { $count } Tokens
}
gui-analysis-description = Was ein Analyzer aus einem Text macht, Schritt für Schritt.
gui-analysis-not-started = Die Analyse ist nicht gestartet
gui-analysis-no-analysis-body = Installieren Sie eine Runtime, um zu analysieren: Der Standard-Analyzer und die Komponenten kommen mit ihr.
gui-analysis-no-reason = ohne angegebenen Grund
gui-analysis-list-failed = Die Komponenten lassen sich nicht auflisten
gui-analysis-cannot-analyze = Analyse nicht möglich
gui-analysis-empty-title = Einen Text analysieren
gui-analysis-empty-body = Geben Sie einen Text ein und analysieren Sie ihn: jeder Schritt des Analyzers mit den Tokens, die er erzeugt hat.
gui-analysis-for = Für
gui-analysis-any-field = Beliebiges Feld
gui-analysis-no-fields = Kein Index geöffnet oder einer ohne Reader: beliebiges Feld
gui-analysis-auto-unsupported = Automatische Stoppwörter: { $why }
gui-analysis-stop-words-tip = Die Terms der meisten Dokumente als Stoppwörter
gui-analysis-analyzer-tip = Den Analyzer bearbeiten und ausprobieren
gui-analysis-components-loading = Die Komponenten werden noch geladen
gui-analysis-drop = Verwerfen
gui-analysis-drop-tip = Den eigenen Analyzer des Feldes verwerfen: Es hat wieder den Standard
gui-analysis-text-example = Ein Text zum Analysieren, etwa The Quick Brown Foxes
gui-analysis-stale = noch nicht analysiert
gui-analysis-analyze = Analysieren
gui-analysis-analyze-tip = Den Text analysieren ({ $key })
gui-analysis-subtitle = { $name } · die Suche analysiert ihre Queries mit dieser Analyse
gui-analysis-subtitle-no-index = Kein Index geöffnet: beliebiges Feld, der Standard-Analyzer; die Suche wird damit analysieren
gui-analysis-own = eigener
gui-analysis-default = Standard
gui-analysis-step-text-tip = Der Text nach diesem Char-Filter ({ $keys })
gui-analysis-step-tokens-tip = Die Tokens nach diesem Schritt ({ $keys })
gui-analysis-text-after-detail = ein Char-Filter ändert den Text vor jedem Token
gui-analysis-first-only = nur die ersten
gui-analysis-stacked = { $count } gestapelt
gui-analysis-tokens-after = Tokens nach { $step }
gui-analysis-no-tokens = Keine Tokens
gui-analysis-no-token-left = { $step } hat vom Text kein Token übrig gelassen.
gui-analysis-stacked-on = auf dem Token davor gestapelt
gui-analysis-position = Position { $position }
gui-analysis-attr-position = Position
gui-analysis-attr-increment = Inkrement
gui-analysis-attr-length = Länge
gui-analysis-attr-offsets = Offsets
gui-analysis-attr-type = Typ

## Der Dialog der automatischen Stoppwörter (AN-5)

gui-stop-words-percentage = Geben Sie einen Prozentwert von 0 bis 100 an.
gui-stop-words-number = Geben Sie eine Zahl von Dokumenten an, 0 oder mehr.
gui-stop-words-finding = Stoppwörter werden gesucht
gui-stop-words-scanned = { $count ->
    [one] { $count } Term gescannt
   *[other] { $count } Terms gescannt
}
gui-stop-words-find = Suchen
gui-stop-words-body = Terms in mehr Dokumenten als der Schwellenwert, wie Lucenes QueryAutoStopWordAnalyzer sie findet; die Analyse lässt sie weg.
gui-stop-words-more-than = Mehr als
gui-stop-words-documents = Dokumente
gui-stop-words-none-chosen = keines gewählt: jedes indizierte Feld
gui-stop-words-none = Keine
gui-stop-words-all = Alle
gui-stop-words-found = Gefunden
gui-stop-words-found-summary = { $words } in { $fields } · mehr als { $max } Dokumente
gui-stop-words-clear-tip = Ohne sie analysieren

## Der Dialog des Analyzers (AN-2, AN-3). $target ist ein Feldname oder der Standard-Analyzer, $name eine
## Komponente, $what die Bedeutung einer Zahl; $min und $max sind Daten.

gui-analyzer-add-char-filter = + Char-Filter
gui-analyzer-add-token-filter = + Token-Filter
gui-analyzer-the-default = den Standard-Analyzer
gui-analyzer-the-token-length = Die Tokenlänge
gui-analyzer-the-smallest-shingle = Der kleinste Shingle
gui-analyzer-the-largest-shingle = Der größte Shingle
gui-analyzer-shingle-order = Der kleinste Shingle darf nicht größer als der größte sein.
gui-analyzer-the-token-limit = Das Token-Limit
gui-analyzer-at-least = { $what }: Geben Sie eine ganze Zahl von mindestens { $min } an.
gui-analyzer-from-to = { $what }: Geben Sie eine ganze Zahl von { $min } bis { $max } an.
gui-analyzer-try = Ausprobieren
gui-analyzer-try-tip = Damit analysieren; leia behält ihn, wenn es geht ({ $key })
gui-analyzer-trying = Wird ausprobiert…
gui-analyzer-for = Für { $target }; die Suche analysiert ihre Queries auch damit.
gui-analyzer-standard = Standard
gui-analyzer-preset = Voreinstellung
gui-analyzer-custom = Eigener
gui-analyzer-words-required = Wörter, - oder @Datei; dieser braucht welche
gui-analyzer-words-note = Wörter, - für keine oder @Datei
gui-analyzer-kept = bleiben, wie sie sind
gui-analyzer-longest = das längste Token
gui-analyzer-default-255 = Standard: 255
gui-analyzer-overrides-note = Wort=Stamm, - oder @Datei
gui-analyzer-lacks-token-length = Tokenlänge
gui-analyzer-lacks-stem-override = Stem-Override
gui-analyzer-lacks-japanese = Japanisch-Einstellung
gui-analyzer-lacks-korean = Koreanisch-Einstellung
gui-analyzer-lacks-collation = Collation
gui-analyzer-takes-no = { $name } nimmt keine { $what }.
gui-analyzer-or = { $first } oder { $last }
gui-analyzer-locale-note = ein BCP-47-Tag, etwa de-u-co-phonebk
gui-analyzer-collators-own = die des Collators
gui-analyzer-compounds = Komposita
gui-analyzer-as-unigrams = als Unigramme
gui-analyzer-completion = Vervollständigung
gui-analyzer-before-tokenizer = vor dem Tokenizer
gui-analyzer-exactly-one = genau einer
gui-analyzer-in-order = in Reihenfolge
gui-analyzer-config-folder = Konfigurationsordner
gui-analyzer-config-folder-note = für Dateien, die die Parameter nennen
gui-analyzer-config-folder-none = keiner: Ressourcen aus dem Klassenpfad
gui-analyzer-remove = { $name } entfernen
gui-analyzer-param-name = Name
gui-analyzer-param-value = Wert
gui-analyzer-add-param = + Parameter
gui-analyzer-later = Später in der Kette
gui-analyzer-earlier = Früher in der Kette
gui-analyzer-off = aus
gui-analyzer-shingle-summary = { $min }–{ $max } · Unigramme { $unigrams }
gui-analyzer-tokens-per-shingle = Tokens je Shingle
gui-analyzer-to = bis
gui-analyzer-separator = Trenner
gui-analyzer-unigrams = Unigramme
gui-analyzer-always = immer
gui-analyzer-never = nie
gui-analyzer-without-shingles = ohne Shingles
gui-analyzer-filler = Füller
gui-analyzer-filler-note = für ein entferntes Token
gui-analyzer-tokens = Tokens
gui-analyzer-at-most = Höchstens
gui-analyzer-consume-all = Alles lesen
gui-analyzer-consume-all-note = den Rest des Streams lesen
gui-analyzer-standard-note = Lucenes StandardAnalyzer: der Standard-Tokenizer, dann Kleinschreibung. Eine Voreinstellung ist einer von Lucenes Analyzern, etwa EnglishAnalyzer; ein eigener Analyzer ist eine eigene Kette.
gui-analyzer-on-off = { $what } ein oder aus
gui-analyzer-a-file = eine Datei
gui-analyzer-filter = filtern
gui-analyzer-narrow = { $shown } von { $count }; tippen Sie, um einzugrenzen
gui-analyzer-no-match = Kein Treffer; { $key } übernimmt { $typed } unverändert

## Die Suche (SE-1 bis SE-13). $example ist Query-Syntax, die keine Sprache ändert; $query, $field,
## $pattern und die Nummer eines Dokuments sind Daten.

gui-search-mode-classic = Klassisch
gui-search-mode-standard = Standard
gui-search-mode-knn = Nächste Vektoren
gui-search-mode-like = Ähnlich wie ein Dokument
gui-search-mode-like-text = Ähnlich wie ein Text
gui-search-mode-regex = Regex über gespeicherte Werte
gui-search-hint-classic = Eine Query: { $example }
gui-search-hint-standard = Eine Query, auch Points: { $example }
gui-search-hint-term = Ein Term, wie er ist: Nichts wird analysiert oder geteilt
gui-search-hint-doc-values = Ein Wert, mehrere, ein Bereich oder ein Präfix: { $example }
gui-search-hint-knn = Eine Dokument-Id oder ein Vektor in Klammern: { $example }
gui-search-hint-like = Eine Dokument-Id
gui-search-hint-like-text = Ein Text, zu dem ähnliche Dokumente gesucht werden
gui-search-hint-regex = Ein regulärer Ausdruck von Java: { $example }
gui-search-help-classic = Klassische Syntax: { $example }. Das gewählte Feld ist das Standardfeld.
gui-search-help-standard = Die klassische Syntax und dazu die Point-Felder: { $example }. Ein Point-Feld braucht den Typ seiner Werte, den der Parser setzt.
gui-search-help-term = Ein Term des Feldes, wie er ist: Nichts wird analysiert oder geteilt.
gui-search-help-doc-values = Ein Wert, mehrere, ein Bereich oder ein Präfix: { $example }. Ein Dokument trifft, wenn einer seiner Werte trifft; jeder Wert des Feldes wird gelesen.
gui-search-help-knn = Die Dokumente, deren Vektoren einem Ziel am nächsten sind: Die Id eines Dokuments nimmt seinen Vektor, ein Vektor in Klammern hat die Dimension des Feldes. k ist, wie viele der Graph findet; Exakt bewertet stattdessen jedes Dokument. „Recall prüfen“ vergleicht beides.
gui-search-help-like = Dokumente wie eines: Seine Terms kommen aus dem Term Vector jedes Feldes, sonst aus seinem gespeicherten Text, analysiert mit dem Analyzer der Analyse. Die Einstellungen wählen die Felder und die Grenzen.
gui-search-help-like-text = Dokumente wie ein Text: Jedes gewählte Feld analysiert ihn mit dem Analyzer der Analyse, und die besten Terms aller Felder bilden die Query.
gui-search-help-regex = Überall in jedem gespeicherten Textwert gesucht und in jedem Binärwert, der UTF-8 ist: { $example }. Jedes Dokument wird gelesen; { $key } bricht den Scan ab.
gui-search-highlights-field = Die Terms des Feldes
gui-search-highlights-any = Die Terms jedes Feldes
gui-search-highlights-off = Aus
gui-search-description = Eine Query in einem der Modi des Index und ihre Treffer.
gui-search-not-started = Die Suche ist nicht gestartet
gui-search-exact = Exakt
gui-search-knn-filter = Ein Filter in klassischer Syntax, optional: { $example }
gui-search-check-recall = Recall prüfen
gui-search-check-recall-tip = Wie viele der exakt k nächsten der Graph findet: für das Ziel der Zeile oder mit leerer Zeile für 100 Dokumente ({ $key })
gui-search-parser = Parser
gui-search-parser-filter = Wie der Filter in klassischer Syntax gelesen wird.
gui-search-parser-line = Wie die Query-Zeile gelesen wird.
gui-search-like-body = Die Felder, aus denen die Terms kommen, und welche davon zählen.
gui-search-scoring-body = Wie die Treffer bewertet werden und in welcher Reihenfolge.
gui-search-fields-scan = Zu scannende Felder
gui-search-fields-scan-body = Die Stored Fields, in denen der Ausdruck gesucht wird.
gui-search-fields-per-hit-body = Was ein Treffer zeigt, wenn nichts an ihm hervorgehoben ist.
gui-search-all-fields = Alle Felder
gui-search-fields-per-hit-count = { $count ->
    [one] { $count } Feld je Treffer
   *[other] { $count } Felder je Treffer
}
gui-search-default-field = Standardfeld
gui-search-analyzed-with = analysiert mit { $analyzer }
gui-search-ignore-case = Groß/klein ignorieren
gui-search-deleted-too = Auch gelöschte
gui-search-exact-count = Exakt zählen
gui-search-highlights = Hervorhebungen
gui-search-fetching = Weitere Treffer werden geholt
gui-search-searching = Suche läuft
gui-search-docs-searched = { $count ->
    [one] { $count } Dokument durchsucht
   *[other] { $count } Dokumente durchsucht
}
gui-search-scanning = Gespeicherte Werte werden gescannt
gui-search-scan-progress = { $done } von { $count } Dokumenten · { $values } Werte
gui-search-empty-title = Den Index durchsuchen
gui-search-failed = Die Suche ist fehlgeschlagen
gui-search-no-match = Kein Dokument trifft
gui-search-no-match-body = { $query }: { $total } in { $ms } ms.
gui-search-first = die ersten { $count }
gui-search-fetched-more = { $count } geholt, am Ende weitere
gui-search-cannot-read-more = Weitere nicht lesbar: { $error }
gui-search-all-fetched = alle geholt
gui-search-scan-empty = Die gespeicherten Werte scannen
gui-search-scan-failed = Der Scan ist fehlgeschlagen
gui-search-no-value = Kein Wert trifft
gui-search-no-value-body = { $pattern } in { $count ->
    [one] { $count } Dokument.
   *[other] { $count } Dokumenten.
}
gui-search-scan-done = { $values } Werte in { $docs } Dokumenten in { $ms } ms
gui-search-values-so-far = bisher { $count } Werte
gui-search-all-read = jedes Dokument gelesen
gui-search-recall-failed = Die Recall-Prüfung ist fehlgeschlagen
gui-search-nothing-missed = Nichts verfehlt
gui-search-column-target = Ziel
gui-search-recall-worst = Schlechteste zuerst; { $key } sucht die Nächsten eines Ziels
gui-search-recall-missed = Von der approximativen Suche verfehlt; { $key } öffnet eines
gui-search-hit = Treffer { $rank } von { $count } · Score { $score }
gui-search-view-matches = Treffer ansehen
gui-search-view-passage-tip = Den ganzen Wert der ersten Passage mit jedem markierten Treffer ({ $key })
gui-search-view-value-tip = Den ganzen Wert mit jedem markierten Treffer ({ $key })
gui-search-only-highlighted = Nur ein hervorgehobener Treffer hat Treffer zum Ansehen.
gui-search-explain-tip = Wie der Score des Treffers berechnet wird ({ $key })
gui-search-matches = trifft
gui-search-matches-not = trifft nicht
gui-search-explanation = Erklärung
gui-search-cannot-view = Die Treffer lassen sich nicht ansehen: { $error }
gui-search-finding-matches = Jeder Treffer in { $field }[{ $index }] wird gesucht…
gui-search-of-document = des Dokuments { $doc }, beste zuerst
gui-search-of-text = des Textes, beste zuerst
gui-search-sort = Sortierung
gui-search-open-tip = Das Dokument mit den Treffern ({ $key })
gui-search-values-as-filter = Die Werte als Filter der Dokumente
gui-search-hits-as-filter = Die Treffer als Filter der Dokumente
gui-search-no-filter = Die Runtime dieses Index kann die Dokumente nicht filtern.
gui-search-filter-deleted = Ebenso, auch die gelöschten Dokumente
gui-search-documents-like = Dokumente wie { $doc }
gui-search-no-like = Die Runtime dieses Index hat kein More Like This.
gui-search-documents-nearest = Dokumente, die { $doc } am nächsten sind
gui-search-match = Treffer
gui-search-read = Gelesen
gui-search-matched = Getroffen
gui-search-took = Dauer
gui-search-ms = { $ms } ms
gui-search-timed-out = Abgebrochen
gui-search-too-slow = { $count ->
    [one] { $count } Wert, zu langsam zum Prüfen
   *[other] { $count } Werte, zu langsam zum Prüfen
}
gui-search-all = alle
gui-search-recall-sample = k { $k } · { $count } Ziele
gui-search-recall-line = k { $k } · das Ziel der Zeile
gui-search-recall-check = Recall-Prüfung
gui-search-targets-of = { $done } von { $count } Zielen
gui-search-recall-stopped = Beendet.
gui-search-missed = { $count ->
    [0] keines der exakt nächsten verfehlt
    [one] { $count } der exakt nächsten verfehlt
   *[other] { $count } der exakt nächsten verfehlt
}
gui-search-drift = Score-Abweichung
gui-search-drift-value = { $mean } Mittel, { $most } höchstens
gui-search-recall-note = Sie vergleicht die approximative Suche durch den Graphen mit der exakten, die jedes Dokument bewertet.

## Die Einstellungen der Suche (SE-2 bis SE-4, SE-7)

gui-search-column-missing = Fehlend
gui-search-form-year = Jahr
gui-search-form-month = Monat
gui-search-form-day = Tag
gui-search-form-hour = Stunde
gui-search-form-minute = Minute
gui-search-form-second = Sekunde
gui-search-form-millisecond = Millisekunde
gui-search-form-fuzzy-edits = Fuzzy-Änderungen
gui-search-form-fuzzy-prefix = Fuzzy-Präfix
gui-search-form-phrases = Phrasen aus Terms
gui-search-form-date-resolution = Datumsauflösung
gui-search-form-locale-zone = Locale, Zeitzone
gui-search-form-remove = Entfernen
gui-search-form-fields-own = Eigene eines Feldes
gui-search-form-add-field = Feld hinzufügen
gui-search-form-point-fields = Die Point-Felder, gelesen als der Typ ihrer Werte:
gui-search-form-point-bytes = { $field } · { $bytes } Bytes
gui-search-form-guessed = Geraten
gui-search-form-max-doc-freq = Max. Dokumentfrequenz (0: keine)
gui-search-form-word-length = Wortlänge (0: beliebig)
gui-search-form-min = Min.
gui-search-form-max = Max.
gui-search-form-middle-min = Mitte min.
gui-search-form-middle-max = Mitte max.
gui-search-form-missing-default = Wie Lucene
gui-search-form-first = Zuerst
gui-search-form-last = Zuletzt
gui-search-form-add-level = Ebene hinzufügen
gui-search-form-sort-note = Höchstens zwei Ebenen; ohne eine kommen die Treffer nach Score. Ein Feld sortiert nach seinen Doc Values.
gui-search-form-reversed = Umgekehrt
gui-search-form-read-as = Gelesen als

## Die Anzahlen nach „in“, im Dativ

gui-count-fields-in = { $count ->
    [one] { $count } Feld
   *[other] { $count } Feldern
}
gui-count-documents-in = { $count ->
    [one] { $count } Dokument
   *[other] { $count } Dokumenten
}
gui-count-values-in = { $count ->
    [one] { $count } Wert
   *[other] { $count } Werten
}
