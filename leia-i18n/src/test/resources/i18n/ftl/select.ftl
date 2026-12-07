## Select expressions (ADR 0155 §5).

emails = { $count ->
    [one] { $count } email
   *[other] { $count } emails
}
items = { $count ->
    [0] no items
    [one] one item
   *[other] { $count } items
}
exact = { $count ->
    [1] exactly one
    [one] one by its category
   *[other] { $count } of them
}
negative = { $delta ->
    [-1] one less
    [1] one more
   *[other] changed by { $delta }
}
disk = { $bytes ->
    [0] empty
    [one] one byte
   *[other] { $bytes }
}
mode = { $mode ->
    [read] Reading
    [write] Writing
    [1] Mode one
   *[other] Mode { $mode }
}
nested = { $count ->
    [one] { $kind ->
        [file] one file
       *[other] one thing
    }
   *[other] { $kind ->
        [file] { $count } files
       *[other] { $count } things
    }
}
inline-select = Before { $count ->
   *[other] middle
} after
block-variant = { $count ->
   *[other]
        block
          variant
}
started = Started { $time }
phase = Phase: { $phase }
phase-copy = copying
when-phase = { $phase ->
    [phase-copy] while copying
   *[other] otherwise
}
size = Size: { $bytes }
-tool = leia { $count }
term-without-args = { -tool }
d1 = { d2 }
d2 = { d3 }
d3 = { d4 }
d4 = { d5 }
d5 = { d6 }
d6 = { d7 }
d7 = { d8 }
d8 = { d9 }
d9 = { d10 }
d10 = { d11 }
d11 = { d12 }
d12 = end
cycle-a = { cycle-b }
cycle-b = { cycle-a }
self = x { self }
passes-args = Then { variable }
variable = got { $path }
