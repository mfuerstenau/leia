package io.github.mfuerstenau.leia.protocol.app.i18n;

/** Why a file of a language was left out whole (ADR 0155 §3, §8). */
public enum LocaleProblem {
    /** Not Fluent: what Fluent would read as Junk, or an escape the subset doesn't take. */
    SYNTAX,
    /** A function call. */
    FUNCTION,
    /** A term given arguments. */
    TERM_ARGUMENTS,
    /** A term's attribute as a placeable or a selector. */
    TERM_ATTRIBUTE,
    /** A select on anything but a variable. */
    SELECTOR,
    /** A select without a default variant, or with several. */
    NO_DEFAULT,
    /** A number literal in a placeable, or a variant key that isn't an integer. */
    NUMBER_LITERAL,
    /** An id twice in one file, or an attribute twice in one message. */
    DUPLICATE,
    /** A {@code language-plural-*} rule that doesn't parse, or of a category that isn't one. */
    PLURAL_RULE,
    /** A file or folder that can't be read, or isn't UTF-8. */
    UNREADABLE,
    /** A folder whose name isn't a language's code, two or three lowercase letters. */
    BAD_CODE
}
