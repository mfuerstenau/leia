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
gui-appearance-language = Sprache
gui-appearance-language-not-saved = Nur für diesen Lauf: leia kann die Sprache nicht speichern.
gui-theme-zinc-dark = Zink dunkel
gui-theme-zinc-light = Zink hell
gui-theme-nord = Nord

## Die gewählte Sprache (SH-9)

gui-language-chosen = { $name } ({ $code })
gui-language-chosen-by = { $name } ({ $code }, { $source })
gui-language-source-saved = gespeicherte Sprache
gui-language-source-this-run = für diesen Lauf gewählt
gui-language-source-default = Vorgabe
gui-language-unknown = Sprache { $code } aus { $source } unbekannt: stattdessen Englisch
gui-language-unknown-left-out = Sprache { $code } aus { $source } unbekannt: stattdessen Englisch; ausgelassen: { $file }

## Die Leiste der Strg-Hinweise

gui-keys-legend = { $ctrl } + die gezeigte Taste  ·  { $ctrl } +/− Zoom  ·  F6 nächster Bereich

## Die Verben der Schaltflächen und Menüs, die viele Stellen haben

gui-action-copy = Kopieren
