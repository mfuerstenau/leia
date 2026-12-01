package io.github.mfuerstenau.leia.protocol.app.search;

/** How the search screen reads its query line (ADR 0010, ADR 0027, ADR 0028, ADR 0033, ADR 0040). */
public enum SearchMode {
    /** Lucene's classic query syntax. */
    CLASSIC,
    /** Lucene's standard query syntax, which knows point fields. */
    STANDARD,
    /** One term of the selected field, exactly as typed. */
    TERM,
    /** Documents like the document whose id the line holds (More-Like-This). */
    LIKE,
    /** Documents like the text the line holds (More-Like-This). */
    LIKE_TEXT,
    /** A regular expression over the stored values of every document. */
    REGEX,
    /** Values of the selected field's doc values: one, several or a range. */
    DOC_VALUES,
    /** The documents whose vectors are nearest to a document's or a typed vector. */
    KNN
}
