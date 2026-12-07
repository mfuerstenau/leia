## Multiline values, by Fluent's rule (ADR 0155 §3).

multi-block =
    First line
    second line
multi-inline = Starts inline
    continues here
multi-indent =
    Base
        indented more
    back
multi-inline-indent = first
      second
    third
multi-blank-inner =
    Paragraph one

    Paragraph two
multi-blank-edges =


    Middle


multi-escape-start =
    { "[" }not a variant
    { "*" }not a default
    { "." }not an attribute
multi-placeable-indent =
            { "placeable" }
    text
multi-text-and-placeable =
    hi { "there" } you
      indented
multi-attribute = Value
    .attr =
        Attribute line one
        line two
multi-after-blank-attribute = Value

    .attr = attribute after a blank line
