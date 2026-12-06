greeting = こんにちは
files = { $count ->
    [one] one (never, ja has no rule for it)
   *[other] { $count } 個
}
