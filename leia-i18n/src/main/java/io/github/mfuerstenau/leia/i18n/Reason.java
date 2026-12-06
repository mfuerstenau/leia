package io.github.mfuerstenau.leia.i18n;

/** Why a language's file is left out whole (ADR 0155 §3, §8). */
public enum Reason {
    /** Anything Fluent reads as Junk and no other reason names, and the escapes the subset doesn't take. */
    SYNTAX,
    /** A function call, such as {@code NUMBER($x)}. */
    FUNCTION,
    /** A term with arguments. */
    TERM_ARGUMENTS,
    /** A term's attribute as a placeable or a selector. */
    TERM_ATTRIBUTE,
    /** A select on anything but a variable. */
    SELECTOR,
    /** A select without a default variant, or with two. */
    NO_DEFAULT,
    /** A number in a placeable, or a variant key that isn't an integer. */
    NUMBER_LITERAL,
    /** An id twice in one file: two messages, two terms or two attributes of one message. */
    DUPLICATE,
    /** A {@code language-plural-*} that isn't a rule, or of a category CLDR doesn't have. */
    PLURAL_RULE,
    /** A file that can't be read, or isn't UTF-8. */
    UNREADABLE,
    /** A folder of {@code locales/} whose name isn't a language code of 2 or 3 lower-case letters. */
    BAD_CODE,
}
