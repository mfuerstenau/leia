package io.github.mfuerstenau.leia.i18n;

import java.util.List;
import java.util.Map;
import org.jspecify.annotations.Nullable;

/** A parsed resource of leia's Fluent subset, and the parts of its entries. */
final class Ftl {

    private Ftl() {}

    /** A file's messages and terms, by id, in the file's order. */
    record Resource(Map<String, Message> messages, Map<String, Term> terms) {}

    /** A message: a value, attributes, or both. */
    record Message(String id, @Nullable Pattern value, Map<String, Pattern> attributes) {}

    /** A term, whose attributes are notes that nothing can reference, so they aren't kept. */
    record Term(String id, Pattern value) {}

    /** A text with its placeables, dedented as Fluent does. */
    record Pattern(List<Element> elements) {}

    /** A part of a pattern. */
    sealed interface Element permits Text, Placeable {}

    /** Text, verbatim. */
    record Text(String value) implements Element {}

    /** {@code { expression }}. */
    record Placeable(Expression expression) implements Element {}

    /** What a placeable holds. The parser takes all of Fluent's; the subset refuses some before rendering. */
    sealed interface Expression
            permits StringLiteral,
                    NumberLiteral,
                    VariableReference,
                    MessageReference,
                    TermReference,
                    FunctionReference,
                    Nested,
                    Select {}

    /** {@code "text"}, its escapes as written. */
    record StringLiteral(String raw) implements Expression {}

    /** {@code 5}, {@code -1.5}: refused but as an integer variant key. */
    record NumberLiteral(String raw) implements Expression {}

    /** {@code $name}. */
    record VariableReference(String name) implements Expression {}

    /** {@code message} or {@code message.attribute}. */
    record MessageReference(String id, @Nullable String attribute) implements Expression {}

    /** {@code -term}; with an attribute or arguments, refused. */
    record TermReference(String id, @Nullable String attribute, boolean arguments) implements Expression {}

    /** {@code FUNCTION(...)}: refused. */
    record FunctionReference(String id) implements Expression {}

    /** {@code { { expression } }}. */
    record Nested(Expression expression) implements Expression {}

    /** {@code { $selector -> [key] variant *[other] default }}. */
    record Select(Expression selector, List<Variant> variants) implements Expression {}

    /**
     * A variant of a select.
     *
     * @param key the key as written, such as {@code one} or {@code 1}
     * @param number whether the key is a number literal
     * @param fallback whether it is the default, {@code *[other]}
     */
    record Variant(String key, boolean number, Pattern value, boolean fallback) {}
}
