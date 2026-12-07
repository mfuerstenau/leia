### Every construct of leia's subset of Fluent (ADR 0155 §3), each once.

## Messages and terms

# A message with a value.
hello = Hello, world!
# A term, whose attribute is a note for translators that nothing references.
-brand = leia
    .gender = feminine
with-term = Welcome to { -brand }.
# A message with attributes only.
login =
    .placeholder = name@example.com
    .title = Log in
# A message with a value and an attribute.
save = Save
    .tooltip = Save { -brand }'s settings

## References

ref-message = Then: { hello }
ref-attribute = Hint: { login.title }
ref-missing = { nothere }, { login.nothere }, { -nothere }
ref-attributes-only = { login }
ref-nested-placeable = { { hello } }

## Variables

variable = Opened { $path }.
dashed-variable = { $file-name } is open.

## String literals

literal-braces = Braces: { "{" } and { "}" }
literal-escapes = Quote { "\"" }, backslash { "\\" }, e { "é" }, grin { "\U01F600" }
literal-space = One{ " " }
literal-empty = A{ "" }B
literal-whitespace = { "  padded  " }
#
##
###
