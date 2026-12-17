### Die Texte der GUI (leia-egui).

## Eine Anzahl mit ihrem Substantiv ($count)

gui-count-commits = { $count ->
    [one] { $count } Commit
   *[other] { $count } Commits
}

## Das Popup „Einstellungen“ der Titelleiste (SH-9)

gui-appearance-title = Einstellungen
gui-appearance-theme = Farbschema
gui-appearance-reduce-motion = Bewegung reduzieren
gui-appearance-zoom = Zoom
gui-appearance-smaller = Kleiner ({ $key })
gui-appearance-zoom-reset = Zurück auf 100 % ({ $key })
gui-appearance-larger = Größer ({ $key })
gui-appearance-language-not-saved = Nur für diesen Lauf: Sprache nicht speicherbar.
gui-appearance-renderer = Renderer
gui-appearance-renderer-auto = Automatisch
gui-appearance-renderer-in-use = Aktiv: { $backend } · { $adapter }
gui-appearance-renderer-next-start = Gilt ab nächstem Start.
gui-appearance-file-dialog = Dateidialog
gui-appearance-file-dialog-system = System
gui-appearance-file-dialog-leia = leias eigener
gui-appearance-file-dialog-remote = Läuft leia auf einem anderen Rechner, listet leias eigener ihn.
gui-appearance-file-dialog-none = Kein Dateidialog auf diesem Desktop: xdg-desktop-portal mit Backend, etwa xdg-desktop-portal-gtk, oder zenity installieren.
gui-theme-zinc-dark = Zink dunkel
gui-theme-zinc-light = Zink hell
gui-theme-nord = Nord
gui-theme-nord-aurora = Nord Aurora
gui-theme-acronym = Acronym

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
gui-blocked-no-index-body = Index öffnen, um Terms und Dokumente zu sehen und zu durchsuchen.
gui-blocked-no-index-tip = Braucht einen geöffneten Index
gui-blocked-no-index-action = Index öffnen
gui-blocked-no-runtime-title = Keine Runtime geladen
gui-blocked-no-runtime-body = Analyse braucht Komponenten einer geladenen Runtime; keine geladen.
gui-blocked-no-runtime-tip = Braucht eine geladene Runtime
gui-blocked-needs-reader-one = { $place } braucht einen Reader
gui-blocked-needs-reader-many = { $place } brauchen einen Reader
gui-blocked-needs-reader-works = Ohne Reader geöffnet: Commits und Prüfung gehen.
gui-blocked-needs-reader-missing-body = { $reason }. { gui-blocked-needs-reader-works }
gui-blocked-needs-reader-missing-tip = Braucht einen Reader: { $runtime } nicht geladen, daher { $name } ohne Reader geöffnet
gui-blocked-needs-reader-missing-its-runtime = seine Runtime
gui-blocked-needs-reader-chosen-body = { $name } ohne Reader geöffnet: Commits und Prüfung gehen.
gui-blocked-needs-reader-chosen-tip = Braucht einen Reader: { $name } ohne Reader geöffnet
gui-blocked-open-with-reader = Mit Reader öffnen
gui-blocked-lacks-title = Nicht mit { $lucene }
gui-blocked-lacks-body = Runtime von { $lucene } liest { $name }, ohne diese Funktion: { $what }.
gui-blocked-lacks-tip = Nicht in { $lucene }: { $what }
gui-blocked-remote-title = Nur mit leia auf diesem Rechner
gui-blocked-remote-body = { $place } schreibt auf leias Rechner, derzeit { $host }. Zum Nutzen mit leia auf diesem Rechner trennen.
gui-blocked-remote-tip = Nicht bei Verbindung mit { $host }
gui-blocked-remote-action = { gui-remote-disconnect }
gui-lucene = Lucene { $version }

## Eine Funktion der Runtime des geöffneten Index, als Badge und in „diese Funktion nicht hat“

gui-feature-index-stats = Index-Statistik
gui-feature-documents = Dokumente
gui-feature-stored-values = Stored Values
gui-feature-term-vectors = Term Vectors
gui-feature-positions = Positions
gui-feature-reconstruct = Rekonstruktion
gui-feature-knn-vectors = KNN-Vektoren
gui-feature-knn-graph = KNN-Graph
gui-feature-commits = Commits
gui-feature-classic-search = Klassische Suche
gui-feature-term-search = Term-Suche
gui-feature-scoring = Scoring
gui-feature-doc-values-search = DocValues-Suche
gui-feature-standard-search = Standardsuche
gui-feature-stored-scan = Stored-Scan
gui-feature-check-index = Index-Prüfung
gui-feature-check-levels = Prüfstufen
gui-feature-check-threads = Prüf-Threads
gui-feature-export-terms = Term-Export
gui-feature-schema-differences = Schema über Segmente

## Das Fenster, wenn leia nicht startet oder endet (die Zeilen von leias eigenem stderr bleiben englisch)

gui-failure-not-started = leia nicht gestartet
gui-failure-ended = leia beendet
gui-failure-ended-status = leia beendet: { $status }
gui-failure-intro = leia-gui zeigt Indexe über leia, gestartet mit `leia --rpc`. Ohne leia geht es nicht weiter.
gui-failure-script = Skript
gui-failure-helps = Was hilft
gui-failure-help-java = leia braucht Java 25: JAVA_HOME darauf setzen oder sein java in den PATH legen.
gui-failure-help-script = leia-gui startet das leia-Skript neben sich; --leia <Skript> nennt ein anderes.
gui-failure-help-log = leia schreibt Fehler nach leia.log in seinem Statusordner (~/.local/state/leia oder %LOCALAPPDATA%\leia).
gui-failure-quit = Beenden
gui-failure-host = Host
gui-failure-connect-remote = Mit entferntem leia verbinden…
gui-failure-back-to-local = Zurück zu lokal
gui-failure-use-local = Lokales leia nutzen
gui-failure-remote-not-started = ssh nicht gestartet
gui-failure-remote-ended = Verbindung zu { $host } beendet
gui-failure-remote-intro = leia-gui zeigte leia auf { $host }, über ssh. Ohne leia geht es nicht weiter: neu verbinden oder zurück zum lokalen leia.
gui-failure-help-remote = Was ssh sagte, steht im Log unter Verbindung, sobald leia-gui wieder ein leia zeigt.
gui-failure-remote-title = Mit entferntem leia verbinden
gui-failure-remote-start-intro = leia-gui startet leia auf einem anderen Rechner, über das ssh des Systems, und zeigt dessen Indexe.

## Die gemeinsamen Widgets: Schließen des Dialogs, die Jobs der Titelleiste, die Teilung, die
## Tabellen, das Ausgabefeld und die Pfadzeile mit ihrem Browser. $key ist der Name einer Taste,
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
gui-table-loading-more = Weitere werden geladen…
gui-table-copy-row = Zeile kopieren
gui-table-sort-by = Nach { $column } sortieren
gui-table-sorting = Sortieren: { $loaded } geladen
gui-table-sorting-of = Sortieren: { $loaded } von { $total } geladen
gui-output-nothing-yet = Noch nichts
gui-output-follow = Folgen
gui-output-follow-stop = Bei den gezeigten Zeilen bleiben
gui-output-follow-start = Ende zeigen, während Zeilen kommen
gui-output-copy-line = Zeile kopieren
gui-output-copy-loaded = Geladene Zeilen kopieren
gui-output-shown-none = noch nichts
gui-output-shown = Zeilen { $first }–{ $last } von { $count }
gui-path-browse = Durchsuchen: { $title }
gui-path-browse-system = { $title }, im Dateidialog des Systems
gui-path-browse-open = Dateidialog geöffnet

## Der Pfad-Browser (SH-10, ADR 0156): leias Rechner, über leia gelistet. $key ist der Name einer
## Taste, $filter die gelisteten Dateien, $name der Name eines Eintrags, $count eine Anzahl Einträge.

gui-browser-up = Nach oben ({ $key })
gui-browser-hidden-show = Versteckte zeigen ({ $key })
gui-browser-hidden-hide = Versteckte ausblenden ({ $key })
gui-browser-new-folder = Neuer Ordner ({ $key })
gui-browser-new-folder-hint = Ordnername
gui-browser-create = Anlegen
gui-browser-places = ORTE
gui-browser-home = Home
gui-browser-location-hint = Ordner
gui-browser-column-modified = Geändert
gui-browser-file-name = Dateiname
gui-browser-file-name-hint = Name der zu schreibenden Datei
gui-browser-choose-folder = Ordner wählen
gui-browser-choose = Wählen
gui-browser-save = Speichern
gui-browser-filter = Ordner und { $filter }
gui-browser-empty-title = Nichts zu wählen
gui-browser-empty-body = Keine Ordner, keine wählbaren Dateien.
gui-browser-empty-folder-title = Leerer Ordner
gui-browser-empty-folder-body = Keine Ordner, keine Dateien: „Ordner wählen“ nimmt diesen.
gui-browser-index = Ein Index: „Ordner wählen“ öffnet ihn.
gui-browser-cannot-list = Ordner nicht lesbar
gui-browser-truncated = Erste { $count } Einträge: Namen tippen für weitere.
gui-leia-lacks-method = Dieses leia ist älter als leia-gui { $gui }, { $method } fehlt: leia dort aktualisieren.
gui-browser-on-host = Auf { $host }
gui-browser-on-this-computer = Auf diesem Rechner
gui-browser-machine-filter = { $machine } · { $filter }
gui-browser-entry-folder = Ordner { $name } öffnen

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
gui-runtime-from-refused = Von leia abgelehnt.
gui-runtime-from-restart = Nach dem Laden der Jars installiert: lädt beim Neustart von leia.

## Über (SH-1). $key ist der Name einer Taste.

gui-about-button = Über leia ({ $key })
gui-about-title = Über leia
gui-about-tab-notices = Hinweise
gui-about-tagline = Schreibgeschützter Lucene-Index-Inspektor · Build { $commit }, { $when }
gui-about-open-link = Im Browser öffnen
gui-about-language-left-out = Ausgelassen: { $file }, { $problem }
gui-about-copy-link = Link kopieren
gui-about-copied = Kopiert
gui-about-java = Java
gui-about-renderer = Renderer
gui-about-renderer-value = { $backend } · { $adapter } · { $choice }
gui-about-remote-session = Remotedesktop-Sitzung
gui-about-runs-on = Läuft auf
gui-about-remote = { $host }, über ssh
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
gui-about-read-by-nothing = niemandem: ohne Reader geöffnet, nur Commits und Prüfung
gui-about-read-by-reader = { $by }, mit Reader
gui-about-read-by-reader-docs = { $by }, mit Reader: { $docs }
gui-about-opened-without-reader = Ohne Reader geöffnet.

## Das Badge und das Menü des geöffneten Index in der Titelleiste (OP-4, OP-5). $by ist die Version
## von Lucene oder der Server, $indexes und $docs Anzahlen, $reopen und $close Namen von Tasten.

gui-index-badge = Lucene { $version }
gui-index-badge-no-reader = Lucene { $version } · kein Reader
gui-index-tip = { $label }: Neu öffnen ({ $reopen }) und Schließen ({ $close })
gui-index-read-with-reader = { $by }, mit Reader: { $indexes }
gui-index-read-with-reader-docs = { $by }, mit Reader: { $indexes }, { $docs }
gui-index-read-without-reader = { $by }, ohne Reader: Commits und Prüfung
gui-index-why-no-reader = Neu öffnen braucht einen Reader: Index mit Reader öffnen, um neuen Commits zu folgen.
gui-index-why-no-feature = Runtime dieses Index kann ihn nicht neu öffnen.
gui-index-close-failed = Schließen fehlgeschlagen: { $error }
gui-index-reopened = Neu geöffnet: { $what }.
gui-index-reopened-docs = Neu geöffnet: { $what }, { $docs }.
gui-index-unchanged-commit = Unverändert: { $commit } ist weiter der neueste Commit.
gui-index-unchanged = Unverändert: kein Index mit neuerem Commit.
gui-index-the-commit = der Commit
gui-index-newer-commit = ein neuerer Commit

## Das Öffnen-Fenster (OP-1 bis OP-5). $path ist ein Pfad, $by die Version von Lucene oder der Server.

gui-action-clear = Leeren
gui-action-clear-all = Alle leeren
gui-open-title = Index öffnen
gui-open-subtitle = Nur lesend: leia schreibt nie in einen Index.
gui-open-the-index = Index
gui-open-closed-badge = Geschlossen
gui-open-closed = { $path }: Bildschirme und Jobs beendet.
gui-open-not-started = Öffnen-Fenster nicht gestartet
gui-open-path-example = ~/indexe/…
gui-open-hint = Ein Ordner mit einem Index oder mit Indexen darunter.
gui-open-directory-hint = Wie Lucene die Dateien liest.
gui-open-reader = Dokumente lesen
gui-open-reader-switch = Reader öffnen
gui-open-reader-hint = Ohne Reader nur Commits und Prüfung.
gui-open-recent = Zuletzt
gui-open-recent-clear-tip = Letzte Pfade vergessen
gui-open-recent-forget-tip = Pfad vergessen
gui-open-failed-title = Index nicht geöffnet
gui-open-without-reader = Ohne Reader öffnen
gui-open-opened-badge = Geöffnet
gui-open-mode-reader = mit Reader
gui-open-mode-no-reader = ohne Reader: nur Commits und Prüfung
gui-open-counts-docs = { $indexes } · { $docs }
gui-open-read-by = Gelesen von { $by }, { $mode }. { $counts }.
gui-open-skipped = Übersprungen { $path }: { $message }
gui-open-works-on-it = Was damit geht
gui-open-reopen-tip = Neuesten Commit öffnen, falls geändert
gui-open-close-tip = Index schließen, seine Jobs abbrechen
gui-open-another = Anderen Index öffnen

## Die Verben und Sätze, die mehrere Orte teilen

gui-action-read-again = Neu lesen
gui-action-try-again = Erneut versuchen
gui-action-done = Fertig
gui-error-didnt-work = Fehlgeschlagen

## Das Runtimes-Fenster (RT-1 bis RT-6). $dir ist ein Ordner, $mirror der Name eines Mirrors, $folder der einer Runtime.

gui-runtimes-intro = leia liest jede Lucene-Version mit eigener Runtime.
gui-runtimes-intro-dir = leia liest jede Lucene-Version mit eigener Runtime, heruntergeladen nach { $dir }.
gui-runtimes-not-started = Runtimes-Fenster nicht gestartet
gui-runtimes-col-runtime = Runtime
gui-runtimes-col-majors = Liest Indexe von
gui-runtimes-col-state = Zustand
gui-runtimes-col-download = Download
gui-runtimes-cancel-install = Installation abbrechen
gui-runtimes-checking = Vorhandene Jars werden geprüft…
gui-runtimes-plan-failed = Plan fehlgeschlagen.
gui-runtimes-plan-failed-title = Installation nicht planbar
gui-runtimes-loading = Runtimes werden geladen…
gui-runtimes-unused = Ungenutzte Dateien
gui-runtimes-unused-hint = Werden mit der Installation entfernt, außer abgewählt.
gui-runtimes-mirror = Herunterladen von
gui-runtimes-mirror-hint = Wird zuerst versucht; bei Fehlschlag folgen die anderen.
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
gui-runtimes-stop-install = Installation abbrechen
gui-runtimes-retry-title = Download fehlgeschlagen
gui-runtimes-retry-body = { $jar } von { $mirror } fehlgeschlagen: { $reason }. Anderen Mirror versuchen, { $folder } überspringen oder abbrechen.
gui-runtimes-reopen = Index neu öffnen, um ihn mit der neuen Runtime zu lesen.
gui-runtimes-totals-download = { $runtimes } · { $jars } · { $size } herunterzuladen
gui-runtimes-totals-remove = { $files } zu entfernen
gui-runtimes-totals-nothing = Nichts gewählt

## Die Jars (EX-1, EX-2). $folder ist der Ordner einer Runtime oder ein Pfad, $jars eine Anzahl, $key der Name einer Taste.

gui-action-list-again = Erneut auflisten
gui-jars-description = Jars mit eigenen Analysekomponenten, Codecs oder Formaten, geladen wie mit --jar beim Start. Bleiben geladen, bis leia endet.
gui-jars-filter = Jars
gui-jars-chain-missing-title = Zuerst { $folder } installieren
gui-jars-chain-missing-body = Sind Jars geladen, lädt eine danach installierte Runtime von Lucene 10 erst beim Neustart von leia.
gui-jars-chain-restart-title = { $folder } wartet auf einen Neustart
gui-jars-chain-restart-body = Nach dem Laden von Jars installiert: lädt beim Neustart von leia.
gui-jars-list-failed = Auflisten der Jars fehlgeschlagen
gui-jars-add = Jars hinzufügen
gui-jars-adding = Wird hinzugefügt…
gui-jars-add-button = Hinzufügen
gui-jars-path-example = ~/leia-jars/…
gui-jars-pick-title = Jar hinzufügen
gui-jars-hint = Jar oder Ordner mit Jars.
gui-jars-chain-title = Runtime von Lucene 10
gui-jars-chain-summary = { $jars } aus { $folder }, zuerst in der Kette
gui-jars-added = Hinzugefügt
gui-jars-added-summary = { $jars }, in der Reihenfolge des Ladens
gui-jars-none-title = Keine Jars hinzugefügt
gui-jars-none-body = Jars von hier, aus --jar oder aus dem Jars-Ordner der Konfiguration, nach denen der Runtime von Lucene 10.
gui-jars-col-jar = Jar
gui-jars-col-folder = Ordner
gui-jars-nothing-loaded = Nichts geladen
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
gui-jars-kind-doc-values-formats = DocValues-Formate
gui-jars-kind-vectors-formats = Vektor-Formate

## Das Log (SH-5). $level ist der Name einer Stufe, $size eine Größe, die Anzahlen Zahlen.

gui-log-description = Logeinträge von leia ab der gezeigten Stufe, laufend. Die gewählte Stufe gilt auch fürs Loggen; der nächste Start loggt wieder mit INFO.
gui-log-not-started = Log nicht gestartet
gui-log-records = Einträge
gui-log-empty-title = Kein Eintrag auf dieser Stufe
gui-log-empty-body = Einträge erscheinen hier, sobald leia sie schreibt. Eine ausführlichere Stufe zeigt mehr.
gui-log-logs-at = leia loggt mit { $level }
gui-log-copy-all = Alle kopieren
gui-log-copy-tip = Gezeigte Einträge, wie in leia.log
gui-log-source-leia = leia
gui-log-source-connection = Verbindung
gui-log-connection-description = Was leia-gui vom verbundenen leia sah: ssh-Befehl, Verbindungen auf- und abgebaut, Fragen von ssh (nie die Antworten), jede stderr-Zeile von ssh oder Skript. Gehört leia-gui, bleibt bis zum Beenden.
gui-log-connection-copy-tip = Gezeigte Einträge als Zeilen
gui-log-connection-empty-title = Kein Eintrag auf dieser Stufe
gui-log-connection-empty-body = Einträge erscheinen hier im Lauf der Verbindung. FINE zeigt die Debug-Zeilen von ssh, mit ausführlichem ssh.
gui-log-dropped = { $count ->
    [one] ältester Eintrag ({ $count }) verworfen
   *[other] älteste { $count } Einträge verworfen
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

## Remote-Modus (SH-11, ADR 0157): leia auf einem anderen Rechner, über das ssh des Systems. $host
## ist ein ssh-Ziel wie getippt, $seconds eine Zahl, $version eine leia-Version, $java eine
## Java-Version, $command der Befehl auf dem Host; Fragen und Zeilen von ssh bleiben englisch.

gui-remote-description = leia auf einem anderen Rechner, über das ssh des Systems: leia-gui zeigt dann dessen Indexe, Pfade und Runtimes. Ein leia zur Zeit: das lokale endet, sobald das entfernte antwortet, und startet beim Trennen neu.
gui-remote-destination = Ziel
gui-remote-destination-hint = user@host
gui-remote-destination-help = Hostname oder Alias aus ~/.ssh/config, bei Bedarf mit user@ davor, oder ssh://user@host:port für anderen Port.
gui-remote-recent = Zuletzt
gui-remote-recent-clear-tip = Letzte Hosts vergessen
gui-remote-recent-forget-tip = Host vergessen
gui-remote-command = Befehl auf dem Host
gui-remote-command-hint = leia
gui-remote-command-help = Von der Shell des Hosts ausgeführt, mit angehängtem --rpc: leia im PATH oder Pfad seines Skripts, etwa ~/leia/leia, mit Optionen wie --server.
gui-remote-key = Schlüsseldatei (optional)
gui-remote-key-hint = ~/.ssh/id_ed25519
gui-remote-key-help = Privater Schlüssel auf diesem Rechner, als -i an ssh übergeben und allein versucht. Leer: Schlüssel, Agent und ~/.ssh/config von ssh.
gui-remote-key-browse = Schlüsseldatei wählen
gui-remote-key-filter = alle Dateien
gui-remote-verbose = Ausführliches ssh (-v): Debug-Zeilen ins Log
gui-remote-connect = Verbinden
gui-remote-connecting = Verbindung zu { $host }… { $seconds } s
gui-remote-open-log = Log öffnen
gui-remote-cancelled = Verbindung zu { $host } abgebrochen.
gui-remote-problem-empty = Host angeben.
gui-remote-problem-space = Ziel ohne Leerzeichen.
gui-remote-problem-dash = Ziel darf nicht mit - beginnen.
gui-remote-problem-no-key = Datei auf diesem Rechner nicht gefunden.
gui-remote-failed = Keine Verbindung zu { $host }
gui-remote-ssh-status = ssh beendet: { $status }
gui-remote-hint-no-ssh = ssh nicht startbar. OpenSSH-Client installieren oder Programm mit --ssh oder LEIA_GUI_SSH angeben.
gui-remote-hint-host-key-changed = Schlüssel des Hosts geändert, seit ssh ihn zuletzt sah. Mit dem Admin des Hosts prüfen, dann alten Schlüssel mit { $command } entfernen und neu verbinden.
gui-remote-hint-host-key-refused = Schlüssel des Hosts nicht vertraut, daher keine Verbindung.
gui-remote-hint-denied = Kein Schlüssel und kein Passwort angenommen. Benutzernamen prüfen, Schlüsseldatei angeben, Schlüssel dem Agenten geben oder Passwörter auf dem Host erlauben.
gui-remote-hint-unresolved = Hostname unbekannt. Namen oder Alias in ~/.ssh/config prüfen.
gui-remote-hint-unreachable = Host nicht erreichbar: sshd, Port und Netz dazwischen prüfen.
gui-remote-hint-no-leia = Befehl auf dem Host nicht gefunden. Pfad des leia-Skripts dort angeben, etwa ~/leia/leia.
gui-remote-hint-other = Die letzten Zeilen von ssh und leia sagen warum. Ausführliches ssh schreibt mehr ins Log.
gui-remote-connected = Verbunden mit { $host }
gui-remote-runs = leia { $version } auf Java { $java }, gestartet als { $command }
gui-remote-since = Seit { $since }
gui-remote-version-differs-title = Andere leia-Version
gui-remote-version-differs = Der Host hat leia { $version }, leia-gui ist { $own }: Geändertes kann fehlschlagen. Auf beiden dieselbe Version installieren.
gui-remote-disconnect = Trennen
gui-remote-reconnect = Neu verbinden
gui-remote-badge = Remote · { $host }
gui-remote-badge-tip = leia läuft auf { $host }, über ssh
gui-remote-menu-connection = Verbindung…

## Fragen von ssh als Dialoge (SH-11). $host ist das ssh-Ziel; die Frage von ssh steht darunter.

gui-askpass-host-title = Diesem Host vertrauen?
gui-askpass-host-body = ssh kennt den Schlüssel von { $host } nicht. Fingerabdruck vor dem Vertrauen mit dem des Hosts vergleichen: ssh merkt ihn sich für weitere Verbindungen.
gui-askpass-trust = Vertrauen und verbinden
gui-askpass-password-title = ssh fragt nach Passwort
gui-askpass-passphrase-title = ssh fragt nach Passphrase
gui-askpass-pin-title = ssh fragt nach PIN
gui-askpass-question-title = ssh fragt
gui-askpass-secret-body = Für { $host }. Geht nur an ssh, wird nicht gespeichert.
gui-askpass-answer = Verbinden
gui-askpass-show = Zeigen
gui-askpass-hide = Verbergen
gui-askpass-confirm-title = ssh bittet um Bestätigung
gui-askpass-for-host = Für { $host }.
gui-askpass-yes = Ja
gui-askpass-no = Nein
gui-askpass-notice-title = ssh wartet

## Der Export-Dialog (XC-1 bis XC-3). $key und $tab sind Namen von Tasten, $error leias Worte zur Datei.

gui-action-export = Exportieren
gui-action-hide = Ausblenden
gui-export-running = Export läuft: Dialog in den Jobs der Titelleiste ({ $key }).
gui-export-not-started = Export nicht gestartet
gui-export-running-hint = Ausblenden: läuft in den Jobs der Titelleiste weiter. Abbrechen: bricht ihn ab.
gui-export-file-example = Datei auf diesem Rechner
gui-export-pick = Exportieren nach
gui-export-overwrite-title = Überschreiben?
gui-export-overwrite-body = { $error }. Überschreiben ersetzt sie.
gui-export-overwrite = Überschreiben
gui-export-file-hint = Pfad auf diesem Rechner, nie im Ordner eines Index.
gui-export-to = Speichern auf
gui-export-to-here = Diesem Rechner
gui-export-to-host = { $host }
gui-export-here-file-hint = Pfad auf diesem Rechner; relativ zum Home-Ordner.
gui-export-host-file-hint = Pfad auf { $host }, nie im Ordner eines Index.
gui-export-fetching = Abholen von { $host }: { $done } von { $total }
gui-export-here-done-terms =
    { $terms ->
        [one] { $terms } Term
       *[other] { $terms } Terms
    } nach { $path } auf diesem Rechner exportiert
gui-export-here-done-document = Dokument { $doc } nach { $path } auf diesem Rechner exportiert
gui-export-here-cannot-write = { $path } nicht schreibbar: { $reason }
gui-export-here-cannot-fetch = Export von { $host } nicht abholbar: { $reason }
gui-export-here-garbled = Antwort von { $host } ist nicht der Export: erneut versuchen.
gui-export-here-no-folder = Ordner fehlt auf diesem Rechner: { $path }
gui-export-here-is-folder = Ordner, keine Datei: { $path }
gui-export-here-exists = Datei existiert bereits: { $path }
gui-export-copy-json = JSON kopieren
gui-export-copy-json-tip = Dasselbe JSON in die Zwischenablage ({ $key })
gui-export-open-tip = In eine Datei ({ $key })
gui-export-terms-body = Jeder Term des Feldes in eigener Zeile, vom ersten an.
gui-export-document-body = Jeder Stored Value ganz, dazu Term Vectors, mit der Struktur des Feldes.
gui-export-done = Exportiert.
gui-export-failed = Export fehlgeschlagen.
gui-export-closed = Index geschlossen, Export abgebrochen.
gui-export-job-terms = Terms von { $field } werden exportiert
gui-export-job-document = Dokument { $doc } wird exportiert
gui-export-show = Export zeigen
gui-export-delimiter = Trennzeichen
gui-export-format = Format
gui-export-format-hint = { common-export-format-luke.title }: Term und Dokumentfrequenz. { common-export-format-full.title }: zusätzlich gesamte Termfrequenz und ob Text oder Hex.
gui-export-indexed = Indizierte Terms und Points
gui-export-rebuilds = Aus Postings und Points rekonstruiert; bei großem Index langsamer.
gui-export-no-rebuild = Runtime dieses Index kann sie nicht rekonstruieren.

## Der Konverter (XC-4). $index ist der Name des Index, $key der Name einer Taste.

gui-action-start-again = Neu starten
gui-action-stop = Abbrechen
gui-action-back = Zurück
gui-convert-index-fallback = dem geöffneten Index
gui-convert-intro = Kopie von { $index } in einem neueren Lucene, in einen neuen, leeren Ordner, geschrieben von der gewählten Runtime. Der Index selbst wird nur gelesen.
gui-convert-not-started = Konverter nicht gestartet
gui-convert-closed = Index geschlossen, Kopie abgebrochen.
gui-convert-no-writer-message = Keine Runtime kann eine Kopie dieses Index schreiben
gui-convert-no-writer-title = Keine Runtime kann eine Kopie schreiben
gui-convert-no-writer-help = { $message }. Benötigte Runtimes installieren, dann neu starten.
gui-convert-running-hint = Abbrechen ({ $key }) bricht die Kopie ab und entfernt sie. Läuft weiter, während andere Orte gezeigt werden; Schließen des Index bricht sie auch ab.
gui-convert-written = Kopie geschrieben.
gui-convert-write-another = Weitere schreiben
gui-convert-open-copy = Kopie öffnen
gui-convert-stopped = Abgebrochen, Kopie entfernt.
gui-convert-folder-example = Neuer oder leerer Ordner
gui-convert-pick = Ordner der Kopie
gui-convert-folder-hint = Neuer oder leerer Ordner, außerhalb jedes Indexordners.
gui-convert-write = Kopie schreiben
gui-convert-job = Kopie wird geschrieben
gui-convert-job-with = Kopie wird mit Lucene { $version } geschrieben
gui-convert-job-starting = Kopie wird gestartet…
gui-convert-segments-keep = Eines je Segment, in Reihenfolge
gui-convert-segments-one = Zu einem zusammengeführt
gui-convert-norms-copy = Kopiert
gui-convert-norms-recompute = Neu berechnet
gui-convert-norms-fixed = Ziel lässt keine Wahl: werden kopiert.
gui-convert-plan = Plan
gui-convert-plan-failed = Plan fehlgeschlagen
gui-convert-plan-errors = Kopie kann nicht geschrieben werden
gui-convert-summary = { $segments } · Norms { $norms }
gui-convert-summary-keep = Segmente beibehalten
gui-convert-summary-one = ein Segment
gui-convert-dv = DocValues aus Terms
gui-convert-dv-hint = Für Sortierungen alter Lucene-Versionen auf Terms: Kopie leitet DocValues einmalig daraus ab. Bei mehreren Terms je Dokument gilt der letzte in Term-Reihenfolge.
gui-convert-dv-nothing = Kein Feld ohne DocValues hat Terms zum Ableiten.
gui-convert-dv-none = Keine
gui-convert-dv-write-as = Schreiben als
gui-convert-dv-kind = { $kind ->
    [sorted] SORTED
    [int] NUMERIC, int
    [long] NUMERIC, long
    [float] NUMERIC, float
   *[double] NUMERIC, double
}
gui-convert-dv-terms = { $encoding ->
    [trie_int] Trie-Ints
    [trie_long] Trie-Longs
   *[text] Text
}{ $values ->
    [single] , einer je Dokument
    [several] , mehrere je Dokument
   *[other] { "" }
}

## Die Prüfung (CH-1 bis CH-3). $key ist der Name einer Taste.

gui-check-description = CheckIndex von Lucene meldet Schäden, schreibt nichts, geht auch ohne Reader.
gui-check-col-target = Index oder Segment
gui-check-list-again-tip = Indexe und Segmente ihrer neuesten Commits neu auflisten
gui-check-not-started = Prüfung nicht gestartet
gui-check-list-failed = Auflisten der Segmente fehlgeschlagen
gui-check-output = Ausgabe
gui-check-empty-title = Noch keine Prüfung
gui-check-empty-body = Bericht erscheint hier laufend und folgt seinem Ende, bis hochgescrollt wird.
gui-check-no-levels = CheckIndex dieses Lucene hat keine Stufen
gui-check-one-thread = CheckIndex dieses Lucene läuft in einem Thread
gui-check-clear-marks = Markierungen löschen
gui-check-mark-all = Alle markieren
gui-check-marked = Markierte prüfen
gui-check-all = Alle prüfen
gui-check-marked-tip = Markierte Indexe und Segmente prüfen ({ $enter })
gui-check-all-tip = Jeden Index prüfen ({ $enter }); { $space } markiert eine Zeile zum Einzelprüfen
gui-check-level-of = Stufe { $level }
gui-check-skipped = { $text } · beim Öffnen übersprungen
gui-check-mark-none = Markieren, um es allein zu prüfen
gui-check-mark-some = Einige Segmente markiert
gui-check-mark-all-marked = Markiert

## Die Commits (CO-1 bis CO-3). $file ist eine segments_N, $segment der Name eines Segments; Generationen,
## Versionen und Dokument-IDs sind Daten.

gui-commits-description = Commits des Index und ihre Segmente.
gui-commits-read-again-tip = Commits dieses Indexverzeichnisses neu lesen
gui-commits-not-started = Commits nicht gestartet
gui-commits-list-failed = Auflisten der Commits fehlgeschlagen
gui-commits-none-title = Keine Commits
gui-commits-none-body = Keine segments_N-Datei in diesem Indexverzeichnis.
gui-commits-index-directories = { $count ->
    [one] { $count } Indexverzeichnis
   *[other] { $count } Indexverzeichnisse
}
gui-commits-no-reader = ohne Reader
gui-commits-file-opened = { $file } geöffnet
gui-commits-opened-commit = Geöffneter Commit
gui-commits-badge-opened = geöffnet
gui-commits-no-segments-title = Keine Segmente
gui-commits-no-segments-body = Commit nicht lesbar: Grund in den Details.
gui-commits-bar-tip = { $name } · { $size } · { $deleted } von { $docs } gelöscht
gui-commits-merge-summary = { $count ->
        [one] { $count } Hinweis zum Zusammenführen
       *[other] { $count } Hinweise zum Zusammenführen
    }
gui-commits-merge-summary-tip = Was die Segmente nahelegen, in den Details des Commits
gui-commits-segments-span = { $count } · Dokumente 0–{ $last }
gui-commits-the-commit = Commit
gui-commits-cannot-read = { $file } nicht lesbar
gui-commits-docs-deleted = { $docs } · { $deleted } gelöscht
gui-commits-reader-opened = geöffneter Commit
gui-commits-reader-not-opened = nicht der geöffnete Commit: Dokumente nicht auf den anderen Bildschirmen
gui-commits-files = Dateien
gui-commits-lucene-codec-min = Lucene { $version } (Teile aus { $min }) · Codec { $codec }
gui-commits-documents-of = Dokumente von { $segment }
gui-commits-compound = Compound
gui-commits-blocks = Blöcke
gui-commits-generations = Generationen
gui-commits-generations-value = Löschungen { $deletes } · Field Infos { $field-infos } · DocValues { $doc-values }
gui-commits-overlays = Overlays
gui-commits-id = ID
gui-commits-files-size-unknown = { $count } · Größe unbekannt

## Die Übersicht (OV-1 bis OV-4). $field ist der Name eines Feldes, $term ein Term, die Anzahlen sind
## Zahlen; eine Generation und eine Version sind Daten.

gui-action-export-dialog = Exportieren…
gui-overview-count = Zählen
gui-overview-count-all = Alle zählen
gui-overview-all-counted = Jedes Feld mit Postings gezählt.
gui-overview-no-count = Runtime dieses Index zählt keine Terms.
gui-overview-scanning-stored-now = StoredFields werden gerade gescannt.
gui-overview-no-stored-scan = Runtime dieses Index scannt keine StoredFields.
gui-overview-top = Top
gui-overview-fewer = Weniger Top-Terms
gui-overview-more = Mehr Top-Terms
gui-overview-not-started = Übersicht nicht gestartet
gui-overview-scanning-stored = StoredFields werden gescannt
gui-overview-docs-of = { $done } von { $count ->
    [one] { $count } Dokument
   *[other] { $count } Dokumenten
}
gui-overview-scan-failed = Scan der StoredFields fehlgeschlagen
gui-overview-scan-failed-body = Scan fehlgeschlagen.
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
gui-overview-schema-differs = { $count ->
    [one] { $count } Feld je Segment verschieden
   *[other] { $count } Felder je Segment verschieden
}
gui-overview-schema-index = Segmente des Index verschieden
gui-overview-schema-failed = Schema über Segmente nicht prüfbar
gui-overview-schema = Schema über Segmente
gui-overview-schema-mark = Schema zwischen Segmenten verschieden
gui-overview-created-by = erzeugt von { $major }
gui-overview-oldest-segment = ältestes Segment { $version }
gui-overview-fields-with-postings = { $count ->
    [one] in { $count } Feld mit Postings
   *[other] in { $count } Feldern mit Postings
}
gui-overview-count-to-know = Mit „Alle zählen“ ermitteln
gui-overview-skipped = { $path } übersprungen
gui-overview-stored-of = StoredFields aus { $segments } Segmenten, { $cached } aus dem Cache
gui-overview-no-field-title = Kein Feld ausgewählt
gui-overview-no-field-body = Feld wählen, um es ganz und seine Top-Terms zu sehen.
gui-overview-count-terms = Terms zählen
gui-overview-no-terms = Keine Terms
gui-overview-no-postings = { $field } ohne Postings, also ohne Terms.
gui-overview-count-failed = Zählen fehlgeschlagen
gui-overview-count-again = Erneut zählen
gui-overview-count-body = Zählen der Terms von { $field } liest seine Postings und behält die { $n } häufigsten. { $key } auf dem Feld zählt auch.
gui-overview-not-counted = Noch nicht gezählt
gui-overview-queued = In der Warteschlange
gui-overview-queued-body = { $field } wird gezählt, sobald die Felder davor fertig sind.
gui-overview-counting = Wird gezählt
gui-overview-counting-body = { $count ->
    [one] Bisher { $count } Term. Wartende Felder werden nacheinander gezählt.
   *[other] Bisher { $count } Terms. Wartende Felder werden nacheinander gezählt.
}
gui-overview-export-tip = Terms von { $field } in eine Datei
gui-overview-analyze-for = Für { $field } analysieren
gui-overview-analyze-tip = Text mit dem Analyzer dieses Feldes analysieren, in der Analyse
gui-overview-not-indexed = { $field } nicht indiziert: kein Analyzer.
gui-overview-storing = Dokumente mit { $field }
gui-overview-stored-in-none = Scan der StoredFields fand { $field } in keinem Dokument.
gui-overview-no-stored-filter = Runtime dieses Index kann Dokumente nicht nach StoredField filtern.
gui-overview-storing-tip = Dokumente mit einem Stored Value darin, in den Dokumenten
gui-overview-on-terms = { $kind } von { $field } in den Terms
gui-overview-no-document = kein Dokument
gui-overview-stored-in = Stored in
gui-overview-top-of = Top { $shown } von { $count ->
    [one] { $count } Term
   *[other] { $count } Terms
}
gui-overview-count-top = Top { $n } zählen
gui-overview-search-tip = Dokumente mit „{ $term }“ in { $field }
gui-overview-no-live = Kein Live-Dokument mit einem Term in { $field }.

## Die Zeilenarten des Terms-Bildschirms, die auch der Sprung aus der Übersicht nennt

gui-terms-point-tree = Point-Baum

## Die Terms (TE-1 bis TE-7). $term ist ein Term, $field der Name eines Feldes; die ID eines Dokuments
## ist eine Zahl, die die Sprache gruppiert, eine Ordinalzahl, eine Ebene und die Nummer eines Segments sind Daten.

gui-terms-description = Terms, Points, Graphen und DocValues der Felder.
gui-terms-not-started = Terms nicht gestartet
gui-terms-fields-with = { $count ->
    [one] { $count } Feld mit Postings, Points, Vektoren oder DocValues
   *[other] { $count } Felder mit Postings, Points, Vektoren oder DocValues
}
gui-terms-no-fields-title = Kein Feld hat Postings, Points, Vektoren oder DocValues
gui-terms-no-fields-body = Index hat nur Stored Values: Dokumente und Commits zeigen, was er hält.
gui-terms-search-tip = Dokumente mit „{ $term }“ in { $field }, in der Suche
gui-terms-open-document = Dokument { $doc } öffnen
gui-terms-open-document-tip = In den Dokumenten ({ $key })
gui-terms-with-positions = mit den Positions von „{ $term }“
gui-terms-of = { $shown } von { $count }
gui-terms-of-loaded-more = { $shown } von { $count } geladen, weitere folgen
gui-terms-filter-fields = Felder filtern…
gui-terms-no-match-title = Kein Feld passt
gui-terms-no-match-body = Kein Feldname enthält den Filtertext.
gui-terms-no-field-body = Feld wählen, um seine Terms, Points, Graphen oder DocValues zu sehen.
gui-terms-seek = Term suchen…
gui-terms-come-once-selected = Terms erscheinen nach Auswahl.
gui-terms-read-failed = Lesen der Terms fehlgeschlagen
gui-terms-none-from = Kein Term von { $field } bei oder nach „{ $term }“.
gui-terms-loaded-more = { $count } geladen, weitere folgen
gui-terms-from = { $count } um „{ $term }“
gui-terms-from-sought = { $count } um gesuchten Term
gui-terms-postings-body = Dokumente des ausgewählten Terms.
gui-terms-documents-filter = Filter der Dokumente
gui-terms-only-tip = Nur Postings im Filter ({ $key })
gui-terms-only = Nur diese
gui-terms-no-term = Kein Term ausgewählt
gui-terms-no-term-body = Term wählen, um seine Dokumente zu sehen.
gui-terms-postings-failed = Lesen der Postings fehlgeschlagen
gui-terms-in-filter = im Filter
gui-terms-document-at = Dokument { $doc }
gui-terms-column-cell = Zelle
gui-terms-tree-sub = { $dimensions }d × { $bytes } B · { $points } in { $docs } · { $segments }
gui-terms-shown-as = Gezeigt als
gui-terms-no-tree = Kein Point-Baum
gui-terms-cells-come = Zellen erscheinen nach Auswahl.
gui-terms-tree-failed = Lesen des Point-Baums fehlgeschlagen
gui-terms-tree-hint = { $key } öffnet eine Zelle oder die Points eines Blatts
gui-terms-leaf-body = Points einer Blattzelle.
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
gui-terms-no-graphs-runtime = Runtime dieses Index liest keine HNSW-Graphen.
gui-terms-graphs-come = Graphen erscheinen nach Auswahl.
gui-terms-graphs-failed = Lesen der Graphen fehlgeschlagen
gui-terms-graph-hint = { $key } klappt auf oder zeigt einen Knoten
gui-terms-node-doc = { $ord } → Doc { $doc }
gui-terms-entry-node = Einstieg { $node }
gui-terms-level = Ebene { $level }
gui-terms-more = { $count } weitere
gui-terms-neighbours-body = Nachbarn eines Knotens, Ebene für Ebene.
gui-terms-node-failed = Lesen des Knotens fehlgeschlagen
gui-terms-no-node = Kein Knoten gezeigt
gui-terms-no-node-body = { $key } auf einem Knoten oder dem Einstieg eines Segments zeigt seine Nachbarn mit ihren Scores.
gui-terms-on-level = nur auf Ebene { $level }
gui-terms-on-levels = auf { $count } Ebenen
gui-terms-node-title = Knoten { $ord } · Dokument { $doc }
gui-terms-walk-back = Knoten davor auf dem Weg ({ $key })
gui-terms-walk-first = Erster Knoten des Wegs
gui-terms-walk = Weg
gui-terms-walk-hint = { $key } geht zum ausgewählten Nachbarn weiter

## Die DocValues eines Felds als Ganzes (TE-8 bis TE-10, ADR 0167). $field ist ein Feldname, $value
## ein DocValue, $type ein DocValues-Typ; die Anzahlen sind Zahlen, die die Sprache gruppiert.

gui-terms-dv-sub = DocValues · { $type }
gui-terms-dv-seek = Wert suchen…
gui-terms-dv-no-values = Keine Werte
gui-terms-dv-come-once-selected = Werte erscheinen nach Auswahl.
gui-terms-dv-unlisted-title = Werte mit der Zählung
gui-terms-dv-unlisted-body = Nur sortierte DocValues listen ihre Werte geordnet. Zählen liest alle Dokumente.
gui-terms-dv-search-tip = Dokumente mit „{ $value }“ in den DocValues von { $field }, in der Suche ({ $key })
gui-terms-dv-read-failed = Lesen der DocValues fehlgeschlagen
gui-terms-dv-none-from = Kein Wert von { $field } bei oder nach „{ $value }“.
gui-terms-dv-none = { $field } ohne DocValues in Live-Dokumenten.
gui-terms-dv-count-values = { $count ->
    [one] { $count } Wert
   *[other] { $count } Werte
}
gui-terms-dv-whole = Als Ganzes
gui-terms-dv-whole-body = Auf Wunsch gelesen, über alle Dokumente.
gui-terms-dv-count = Zählung
gui-terms-dv-count-body = Zählt Dokumente mit Wert, Werte und die häufigsten.
gui-terms-dv-counting = DocValues werden gezählt
gui-terms-dv-docs-read = { $count ->
    [one] { $count } Dokument gelesen
   *[other] { $count } Dokumente gelesen
}
gui-terms-dv-count-failed = Zählen fehlgeschlagen
gui-terms-dv-documents = Dokumente mit Wert
gui-terms-dv-several = mit mehreren
gui-terms-dv-values = Werte
gui-terms-dv-distinct = Verschiedene Werte
gui-terms-dv-at-least = mindestens { $count }
gui-terms-dv-min = Kleinster
gui-terms-dv-max = Größter
gui-terms-dv-lengths = Bytes je Wert
gui-terms-dv-length-range = { $shortest } bis { $longest }
gui-terms-dv-top = Häufigste
gui-terms-dv-against = Gegen die Terms
gui-terms-dv-compare = Vergleichen
gui-terms-dv-compare-again = Erneut vergleichen
gui-terms-dv-compare-body = Geht Werte und Terms des Felds nebeneinander durch: welche in beiden, welche nur in einem.
gui-terms-dv-comparing = Vergleich mit den Terms
gui-terms-dv-values-read = { $count ->
    [one] { $count } Wert gelesen
   *[other] { $count } Werte gelesen
}
gui-terms-dv-compare-failed = Vergleich fehlgeschlagen
gui-terms-dv-both = In beiden
gui-terms-dv-only-doc-values = Nur in DocValues
gui-terms-dv-only-terms = Nur in Terms
gui-terms-dv-first-doc-values = Erste nur in DocValues
gui-terms-dv-first-terms = Erste nur in Terms

## Die Dokumente (DO-1 bis DO-8). $doc und $norm sind Daten, die Anzahlen und $last Zahlen.

gui-action-previous = Zurück
gui-action-next = Weiter
gui-documents-description = Felder und Werte eines Dokuments.
gui-documents-not-started = Dokumente nicht gestartet
gui-documents-no-reading = Runtime dieses Index liest keine Dokumente.
gui-documents-none-shown = Kein Dokument gezeigt.
gui-documents-none-title = Keine Dokumente
gui-documents-none-body = Index ohne Dokumente: Commits zeigen, was er hält.
gui-documents-cannot-read = Dokument { $doc } nicht lesbar
gui-documents-in-segment = Segment { $segment }, { $doc } von 0–{ $last }
gui-documents-in-segment-pinned = Segment { $segment } angeheftet, { $doc } von 0–{ $last }
gui-documents-before = Dokument davor ({ $key })
gui-documents-next = Nächstes Dokument ({ $key })
gui-documents-filter-before = Filtertreffer davor ({ $key })
gui-documents-filter-next = Nächster Filtertreffer ({ $key })
gui-documents-go-to = Wechseln zu
gui-documents-go-to-tip = Dokument nach Nummer ({ $key })
gui-documents-segment-before = Segment davor ({ $key })
gui-documents-segment-next = Nächstes Segment ({ $key })
gui-documents-pin = Segment anheften: Schritte bleiben darin ({ $key })
gui-documents-unpin = Segment lösen: Schritte verlassen es wieder ({ $key })
gui-documents-matches-failed = Treffer nicht auffindbar
gui-documents-matches-in = { $count ->
    [one] Treffer in { $count } Feld
   *[other] Treffer in { $count } Feldern
}
gui-documents-no-matches = ohne Treffer zum Markieren
gui-documents-search-hit = Suchtreffer
gui-documents-hit = Dokument { $index } von { $count } mit dem Term
gui-documents-hit-other = Dokument { $index } von { $count } des Terms ist { $doc }; dies ist ein anderes
gui-documents-building = wird gebaut…
gui-documents-filter-steps = { $previous } und { $next } gehen durch seine Treffer
gui-documents-doc-values-as = DocValues als
gui-documents-hide-empty = Leere ausblenden
gui-documents-hide-empty-tip = Felder ausblenden, in denen das Dokument nichts hat ({ $key })
gui-documents-seek = Feld suchen…
gui-documents-seek-tip = Wählt das erste Feld ab dem Getippten ({ $key })
gui-documents-empty-hidden = { $fields }, die leeren ausgeblendet
gui-documents-empty-count = { $fields } · { $count } leer
gui-documents-more = { $text } (+{ $count } weitere)
gui-documents-dv = dv: { $values }
gui-documents-norm-length = { $norm } → Länge { $low }
gui-documents-norm-lengths = { $norm } → Länge { $low }–{ $high }
gui-documents-at-boost = bei Boost 1
gui-documents-no-field-body = Feld wählen, um zu sehen, was das Dokument darin hat.
gui-documents-vector-length = { $dimensions }d, Länge { $length }
gui-documents-graph-node = Graphknoten
gui-documents-search-values = Nach diesen DocValues suchen
gui-documents-like = Ähnliche Dokumente
gui-documents-explain = Für die Suche erklären
gui-documents-search-first = Erst suchen: das Dokument wird für die gezeigte Suche erklärt
gui-documents-analyze = Diesen Wert analysieren
gui-documents-commit-of = Commit des Segments { $segment }
gui-documents-nearest = Dokumente, die diesem Vektor am nächsten sind
gui-documents-cannot-find = Nicht auffindbar: { $error }
gui-documents-matches-detail = { $count } in { $values } · Offsets aus { $source }
gui-documents-first-only = nur die ersten
gui-documents-term = Term „{ $term }“
gui-documents-positions-failed = Positions nicht lesbar: { $error }
gui-documents-no-positions = Keine Positions indiziert.
gui-documents-cut = gekürzt, { $size } insgesamt
gui-documents-view-tip = Ganzer Wert als Text, Hex, JSON oder Elemente ({ $key })
gui-documents-no-view = Runtime dieses Index kann keinen Wert ganz lesen.
gui-documents-load = Laden
gui-documents-load-tip = Seine Terms mit ihren Positions ({ $key })
gui-documents-no-term-vectors = Runtime dieses Index kann keine Term Vectors lesen.
gui-documents-term-vector-failed = Term Vector nicht lesbar
gui-documents-rebuild-terms = Rekonstruiert die Terms, mit denen es indiziert wurde ({ $key })
gui-documents-rebuild-points = Rekonstruiert die Points, mit denen es indiziert wurde ({ $key })
gui-documents-rebuild-terms-points = Rekonstruiert die Terms und Points, mit denen es indiziert wurde ({ $key })
gui-documents-rebuilding = { $field } wird rekonstruiert
gui-documents-rebuild-failed = Rekonstruktion fehlgeschlagen
gui-documents-again = Erneut
gui-documents-position-order = In Positionsreihenfolge

## Die Wertansicht (DO-3). $why sagt, was falsch ist, $escapes ist die Schreibweise der Escapes selbst.

gui-viewer-doc-value = { $kind }-DocValue
gui-viewer-float32-vector = float32-Vektor
gui-viewer-byte-vector = byte-Vektor
gui-viewer-text = Text
gui-viewer-hex = Hex
gui-viewer-copied-text = Text
gui-viewer-copied-hex = Hex
gui-viewer-copied-items = Elemente
gui-viewer-items-wrong = Elemente: { $why }
gui-viewer-key-value-wrong = Schlüssel/Wert: { $why }
gui-viewer-escape-end = Nach \ am Ende fehlt ein Zeichen.
gui-viewer-escape-hex = \x braucht zwei Hexziffern von 00 bis 7f.
gui-viewer-escape-unicode = \u braucht einen Zeichencode in Hex in geschweiften Klammern, etwa \u{ "{" }1f{ "}" }.
gui-viewer-escape-unknown = unbekannter Escape \{ $char }; \\ ist ein Backslash.
gui-viewer-cut-failed = Gekürzt; ganzer Wert nicht abrufbar: { $error }
gui-viewer-cut-fetching = Bei { $at } von { $size } gekürzt; ganzer Wert wird geholt…
gui-viewer-match = Treffer { $index } von { $count }
gui-viewer-text-shows = Text zeigt sie
gui-viewer-not-copied = Nicht kopiert: ganzer Wert noch nicht da.
gui-viewer-copied = { $size } als { $as } kopiert.
gui-viewer-copied-selection = { $size } der Auswahl kopiert.
gui-viewer-detail = Dokument { $doc } · { $kind } · { $size }
gui-viewer-cut = gekürzt
gui-viewer-copy-tip = Wert kopieren, wie gezeigt ({ $key })
gui-viewer-delimiters = Trennzeichen
gui-viewer-delimiters-body = Wo der Wert in Elemente und ein Element in Schlüssel und Wert getrennt wird. Escapes: { $escapes }
gui-viewer-value-of = Wert { $index } von { $count }
gui-viewer-next = Nächster Wert ({ $key })
gui-viewer-previous = Wert davor ({ $key })
gui-viewer-detail-nothing = Dokument { $doc }
gui-viewer-nothing-title = Nichts in { $field }
gui-viewer-nothing-body = Dokument { $doc } hat keinen Wert in diesem Feld. { $before } und { $next } blättern weiter.
gui-viewer-pinned = Segment { $segment } angeheftet

## Die Analyse (AN-1 bis AN-6). $step ist der Name einer Komponente, $why leias Worte.

gui-count-tokens = { $count ->
    [one] { $count } Token
   *[other] { $count } Tokens
}
gui-analysis-description = Was ein Analyzer aus einem Text macht, Schritt für Schritt.
gui-analysis-not-started = Analyse nicht gestartet
gui-analysis-no-analysis-body = Runtime installieren, um zu analysieren: Standard-Analyzer und Komponenten kommen mit ihr.
gui-analysis-no-reason = ohne angegebenen Grund
gui-analysis-list-failed = Auflisten der Komponenten fehlgeschlagen
gui-analysis-cannot-analyze = Analyse nicht möglich
gui-analysis-empty-title = Text analysieren
gui-analysis-empty-body = Text eingeben und analysieren: jeder Schritt des Analyzers mit seinen Tokens.
gui-analysis-for = Für
gui-analysis-any-field = Beliebiges Feld
gui-analysis-no-fields = Kein Index geöffnet oder einer ohne Reader: beliebiges Feld
gui-analysis-auto-unsupported = Automatische Stoppwörter: { $why }
gui-analysis-stop-words-tip = Terms der meisten Dokumente als Stoppwörter
gui-analysis-analyzer-tip = Analyzer bearbeiten und ausprobieren
gui-analysis-components-loading = Komponenten werden noch geladen
gui-analysis-drop = Verwerfen
gui-analysis-drop-tip = Eigenen Analyzer des Feldes verwerfen: wieder Standard
gui-analysis-text-example = Text zum Analysieren, etwa The Quick Brown Foxes
gui-analysis-stale = noch nicht analysiert
gui-analysis-analyze = Analysieren
gui-analysis-analyze-tip = Text analysieren ({ $key })
gui-analysis-subtitle = { $name } · die Suche analysiert ihre Queries mit dieser Analyse
gui-analysis-subtitle-no-index = Kein Index geöffnet: beliebiges Feld, Standard-Analyzer; die Suche analysiert damit
gui-analysis-own = eigener
gui-analysis-default = Standard
gui-analysis-step-text-tip = Text nach diesem Char-Filter ({ $keys })
gui-analysis-step-tokens-tip = Tokens nach diesem Schritt ({ $keys })
gui-analysis-text-after-detail = ein Char-Filter ändert den Text vor jedem Token
gui-analysis-first-only = nur die ersten
gui-analysis-stacked = { $count } gestapelt
gui-analysis-tokens-after = Tokens nach { $step }
gui-analysis-no-tokens = Keine Tokens
gui-analysis-no-token-left = { $step } hat kein Token übrig gelassen.
gui-analysis-stacked-on = auf dem Token davor gestapelt
gui-analysis-position = Position { $position }
gui-analysis-attr-position = Position
gui-analysis-attr-increment = Inkrement
gui-analysis-attr-length = Länge
gui-analysis-attr-offsets = Offsets
gui-analysis-attr-type = Typ

## Der Dialog der automatischen Stoppwörter (AN-5)

gui-stop-words-percentage = Prozentwert von 0 bis 100 angeben.
gui-stop-words-number = Anzahl Dokumente angeben, 0 oder mehr.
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
gui-analyzer-the-token-length = Tokenlänge
gui-analyzer-the-smallest-shingle = Kleinster Shingle
gui-analyzer-the-largest-shingle = Größter Shingle
gui-analyzer-shingle-order = Kleinster Shingle darf nicht größer als der größte sein.
gui-analyzer-the-token-limit = Token-Limit
gui-analyzer-at-least = { $what }: ganze Zahl ab { $min } angeben.
gui-analyzer-from-to = { $what }: ganze Zahl von { $min } bis { $max } angeben.
gui-analyzer-try = Ausprobieren
gui-analyzer-try-tip = Damit analysieren; leia behält ihn, wenn möglich ({ $key })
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
gui-analyzer-standard-note = StandardAnalyzer von Lucene: Standard-Tokenizer, dann Kleinschreibung. Eine Voreinstellung ist ein Analyzer von Lucene, etwa EnglishAnalyzer; ein eigener Analyzer ist eine eigene Kette.
gui-analyzer-on-off = { $what } ein oder aus
gui-analyzer-a-file = eine Datei
gui-analyzer-filter = filtern
gui-analyzer-narrow = { $shown } von { $count }; tippen zum Eingrenzen
gui-analyzer-no-match = Kein Treffer; { $key } übernimmt { $typed } unverändert

## Die Suche (SE-1 bis SE-13). $example ist Query-Syntax, die keine Sprache ändert; $query, $field,
## $pattern und die Nummer eines Dokuments sind Daten.

gui-search-mode-classic = Klassisch
gui-search-mode-standard = Standard
gui-search-mode-knn = Nächste Vektoren
gui-search-mode-like = Ähnlich wie ein Dokument
gui-search-mode-like-text = Ähnlich wie ein Text
gui-search-mode-regex = Regex über Stored Values
gui-search-hint-classic = Query: { $example }
gui-search-hint-standard = Query, auch Points: { $example }
gui-search-hint-term = Term, wie er ist: nichts analysiert oder geteilt
gui-search-hint-doc-values = Wert, mehrere, Bereich oder Präfix: { $example }
gui-search-hint-knn = Dokument-ID oder Vektor in Klammern: { $example }
gui-search-hint-like = Dokument-ID
gui-search-hint-like-text = Text, zu dem ähnliche Dokumente gesucht werden
gui-search-hint-regex = Regulärer Ausdruck von Java: { $example }
gui-search-help-classic = Klassische Syntax: { $example }. Das gewählte Feld ist das Standardfeld.
gui-search-help-standard = Klassische Syntax plus Point-Felder: { $example }. Ein Point-Feld braucht den Typ seiner Werte, den der Parser setzt.
gui-search-help-term = Term des Feldes, wie er ist: nichts analysiert oder geteilt.
gui-search-help-doc-values = Wert, mehrere, Bereich oder Präfix: { $example }. Ein Dokument trifft, wenn einer seiner Werte trifft; jeder Wert des Feldes wird gelesen.
gui-search-help-knn = Die Dokumente, deren Vektoren einem Ziel am nächsten sind: Die ID eines Dokuments nimmt seinen Vektor, ein Vektor in Klammern hat die Dimension des Feldes. k ist, wie viele der Graph findet; Exakt bewertet stattdessen jedes Dokument. „Recall prüfen“ vergleicht beides.
gui-search-help-like = Dokumente wie eines: Seine Terms kommen aus dem Term Vector jedes Feldes, sonst aus seinen Stored Values, analysiert mit dem Analyzer der Analyse. Die Einstellungen wählen die Felder und die Grenzen.
gui-search-help-like-text = Dokumente wie ein Text: Jedes gewählte Feld analysiert ihn mit dem Analyzer der Analyse, und die besten Terms aller Felder bilden die Query.
gui-search-help-regex = Gesucht überall in jedem Stored Value, ob Text oder UTF-8-Binärwert: { $example }. Liest jedes Dokument; { $key } bricht den Scan ab.
gui-search-highlights-field = Terms des Feldes
gui-search-highlights-any = Terms jedes Feldes
gui-search-highlights-off = Aus
gui-search-description = Query in einem der Modi des Index, mit Treffern.
gui-search-not-started = Suche nicht gestartet
gui-search-exact = Exakt
gui-search-knn-filter = Filter in klassischer Syntax, optional: { $example }
gui-search-check-recall = Recall prüfen
gui-search-check-recall-tip = Wie viele der exakt k nächsten der Graph findet: für das Ziel der Zeile oder mit leerer Zeile für 100 Dokumente ({ $key })
gui-search-parser = Parser
gui-search-parser-filter = Wie der Filter in klassischer Syntax gelesen wird.
gui-search-parser-line = Wie die Query-Zeile gelesen wird.
gui-search-like-body = Felder, aus denen die Terms kommen, und welche zählen.
gui-search-scoring-body = Wie die Treffer bewertet werden und in welcher Reihenfolge.
gui-search-fields-scan = Zu scannende Felder
gui-search-fields-scan-body = StoredFields, in denen der Ausdruck gesucht wird.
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
gui-search-scanning = Stored Values werden gescannt
gui-search-scan-progress = { $done } von { $count } Dokumenten · { $values } Werte
gui-search-empty-title = Index durchsuchen
gui-search-failed = Suche fehlgeschlagen
gui-search-no-match = Kein Dokument trifft
gui-search-no-match-body = { $query }: { $total } in { $ms } ms.
gui-search-first = die ersten { $count }
gui-search-fetched-more = { $count } geholt, am Ende weitere
gui-search-cannot-read-more = Weitere nicht lesbar: { $error }
gui-search-all-fetched = alle geholt
gui-search-scan-empty = Stored Values scannen
gui-search-scan-failed = Scan fehlgeschlagen
gui-search-no-value = Kein Wert trifft
gui-search-no-value-body = { $pattern } in { $count ->
    [one] { $count } Dokument.
   *[other] { $count } Dokumenten.
}
gui-search-scan-done = { $values } Werte in { $docs } Dokumenten in { $ms } ms
gui-search-values-so-far = bisher { $count } Werte
gui-search-all-read = jedes Dokument gelesen
gui-search-recall-failed = Recall-Prüfung fehlgeschlagen
gui-search-nothing-missed = Nichts verfehlt
gui-search-column-target = Ziel
gui-search-recall-worst = Schlechteste zuerst; { $key } sucht die Nächsten eines Ziels
gui-search-recall-missed = Von der approximativen Suche verfehlt; { $key } öffnet eines
gui-search-hit = Treffer { $rank } von { $count } · Score { $score }
gui-search-view-matches = Treffer ansehen
gui-search-view-passage-tip = Ganzer Wert der ersten Passage, jeder Treffer markiert ({ $key })
gui-search-view-value-tip = Ganzer Wert, jeder Treffer markiert ({ $key })
gui-search-only-highlighted = Nur hervorgehobene Treffer haben Treffer zum Ansehen.
gui-search-explain-tip = Wie der Score des Treffers berechnet wird ({ $key })
gui-search-pin-tip = Erklärung anheften, um andere Treffer damit zu vergleichen ({ $key })
gui-search-unpin-tip = Erklärung lösen ({ $key })
gui-search-pinned = angeheftet
gui-search-pinned-tip = Doc der angehefteten Erklärung
gui-search-pinned-hint = Angeheftet. Anderen Treffer erklären ({ $key }), um ihn damit zu vergleichen.
gui-search-pinned-strip = Doc { $doc } angeheftet · { $key } erklärt diesen Treffer zum Vergleich
gui-search-compare-title = Verglichen mit Doc { $doc }
gui-search-compare-doc = Doc { $doc }
gui-search-compare-clause = Klausel
gui-search-compare-pinned = Angeheftet · Doc { $doc }
gui-search-compare-shown = Gezeigt · Doc { $doc }
gui-search-explain-doc = Doc erklären…
gui-search-explain-doc-tip = Score eines beliebigen Dokuments, oder warum es nicht trifft ({ $key })
gui-search-explain-doc-first = Erst suchen
gui-search-explain-doc-title = Dokument erklären
gui-search-explain-doc-body = Score eines Dokuments für die gezeigte Suche, oder warum es kein Treffer ist.
gui-search-explain-doc-range = Dokument von 0 bis { $last }
gui-search-explain-doc-head = Dokument { $doc }
## Die Links eines Hinweises, warum ein Dokument nicht trifft (ADR 0162).
gui-search-why-terms = Terms
gui-search-why-terms-tip = { $term } in { $field } bei den Terms, neben seinen Nachbarn
gui-search-why-document = Dokument
gui-search-why-document-tip = { $field } von Doc { $doc } bei den Dokumenten
gui-search-matches = trifft
gui-search-matches-not = trifft nicht
gui-search-explanation = Erklärung
gui-search-expand-all = Alle aufklappen
gui-search-collapse-all = Alle zuklappen
gui-search-explain-fold-tip = Teil zuklappen
gui-search-explain-unfold-tip = Teile zeigen, aus denen er sich berechnet
gui-search-explain-folded = { $count ->
    [one] 1 Teil
   *[other] { $count } Teile
}
gui-search-cannot-view = Treffer nicht anzeigbar: { $error }
gui-search-finding-matches = Jeder Treffer in { $field }[{ $index }] wird gesucht…
gui-search-of-document = des Dokuments { $doc }, beste zuerst
gui-search-of-text = des Textes, beste zuerst
gui-search-sort = Sortierung
gui-search-open-tip = Dokument mit den Treffern ({ $key })
gui-search-values-as-filter = Werte als Filter der Dokumente
gui-search-hits-as-filter = Treffer als Filter der Dokumente
gui-search-no-filter = Runtime dieses Index kann Dokumente nicht filtern.
gui-search-filter-deleted = Ebenso, auch die gelöschten Dokumente
gui-search-documents-like = Dokumente wie { $doc }
gui-search-no-like = Runtime dieses Index hat kein More Like This.
gui-search-documents-nearest = Dokumente, die { $doc } am nächsten sind
gui-search-match = Treffer
gui-search-read = Gelesen
gui-search-matched = Getroffen
gui-search-took = Dauer
gui-search-ms = { $ms } ms
gui-search-timed-out = Zeitüberschreitung
gui-search-too-slow = { $count ->
    [one] { $count } Wert, zu langsam zum Prüfen
   *[other] { $count } Werte, zu langsam zum Prüfen
}
gui-search-all = alle
gui-search-recall-sample = k { $k } · { $count } Ziele
gui-search-recall-line = k { $k } · das Ziel der Zeile
gui-search-recall-check = Recall-Prüfung
gui-search-targets-of = { $done } von { $count } Zielen
gui-search-recall-stopped = Abgebrochen.
gui-search-missed = { $count ->
    [0] keines der exakt nächsten verfehlt
    [one] { $count } der exakt nächsten verfehlt
   *[other] { $count } der exakt nächsten verfehlt
}
gui-search-drift = Score-Abweichung
gui-search-drift-value = { $mean } Mittel, { $most } höchstens
gui-search-recall-note = Vergleicht die approximative Suche durch den Graphen mit der exakten, die jedes Dokument bewertet.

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
gui-search-form-point-fields = Point-Felder, gelesen als Typ ihrer Werte:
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
gui-search-form-sort-note = Höchstens zwei Ebenen; ohne eine kommen die Treffer nach Score. Ein Feld sortiert nach seinen DocValues.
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

## Die Update-Prüfung beim Start (ADR 0171 von leia)

gui-update-title = Nach Updates suchen?
gui-update-question = Bei jedem Start nach neuerer leia-Version suchen? leia fragt GitHub nach dem neuesten Release und sendet nur die eigene Version. Unter Einstellungen später änderbar.
gui-update-yes = Beim Start prüfen
gui-update-no = Nicht prüfen
gui-update-appearance = Beim Start nach Updates suchen
gui-update-badge = leia { $version }
gui-update-badge-tip = leia { $version } erschienen: { $url } öffnen
gui-update-about = Updates
gui-update-about-on = Beim Start geprüft
gui-update-about-off = Nicht geprüft
gui-update-about-found = { $state } · neuer: leia { $version }, { $url }
