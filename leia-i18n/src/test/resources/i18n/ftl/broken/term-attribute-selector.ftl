# A term's attribute as a selector, valid Fluent but outside the subset.
-brand = leia
    .gender = feminine
a = { -brand.gender ->
    [feminine] she
   *[other] it
}
