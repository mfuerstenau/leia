### The texts of the GUI (leia-egui).

### How the keys are named: gui-<area>-<what>, kebab-case; the rules of tui.ftl hold here too, but
### for the footer's width: a GUI's text has no columns to fit, and its widths come from the texts.

## A count with its noun ($count), as format::counted writes it

gui-count-commits = { $count ->
    [one] { $count } commit
   *[other] { $count } commits
}

## The title bar's Appearance popup (SH-9); $key is a key, as the language names it

gui-appearance-title = Appearance
gui-appearance-theme = Theme
gui-appearance-reduce-motion = Reduce motion
gui-appearance-zoom = Zoom
gui-appearance-smaller = Smaller ({ $key })
gui-appearance-zoom-reset = Back to 100 % ({ $key })
gui-appearance-larger = Larger ({ $key })
gui-appearance-language = Language
gui-appearance-language-not-saved = For this run: leia can't save the language.
gui-theme-zinc-dark = Zinc dark
gui-theme-zinc-light = Zinc light
gui-theme-nord = Nord

## The language chosen (SH-9): $name is its name in itself, $code its code, $source what chose it,
## --lang, LEIA_LANG or one of the sources below; $file a file left out, as path:line: PROBLEM

gui-language-chosen = { $name } ({ $code })
gui-language-chosen-by = { $name } ({ $code }, { $source })
gui-language-source-saved = the language saved
gui-language-source-this-run = chosen for this run
gui-language-source-default = the default
gui-language-unknown = Language { $code } of { $source } unknown: English instead
gui-language-unknown-left-out = Language { $code } of { $source } unknown: English instead; left out: { $file }

## The pill of the Ctrl hints, beside the cap of $ctrl, the language's name of Ctrl

gui-keys-legend = { $ctrl } + the key shown  ·  { $ctrl } +/− zoom  ·  F6 next region

## The verbs of the buttons and menus that many places have

gui-action-copy = Copy
