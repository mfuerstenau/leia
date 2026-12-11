// Lucene 7.7.3 for indexes that Lucene 10 can't read (ADR 0048), in a class loader of its own (ADR
// 0073). The adapter jar, its list and its check come from the convention.
plugins {
    id("leia.lucene-runtime-conventions")
}

dependencies {
    implementation(libs.lucene7.core)
    // The codecs of 6.x.
    implementation(libs.lucene7.backward.codecs)
    implementation(libs.lucene7.queryparser)
    // The language analyzers for the query parser.
    implementation(libs.lucene7.analyzers.common)
    // The Completion50 postings format of the completion fields of Elasticsearch 5 and 6.
    implementation(libs.lucene7.suggest)
}

luceneRuntime {
    // The test indexes, for this module's tests, leia-server's tests through LeiaBackend and leia-tui's
    // Pilot tests: two commits, a plain and a compound segment, a deletion, offsets, payloads, doc
    // values of every type and points in one and two dimensions; 6.x adds trie-encoded numeric terms
    // and an index sort, 7.x soft deletes. lucene6completion has a completion field, whose postings
    // format is in lucene-suggest. lucene6schema indexes two fields differently from one segment to
    // the next, which Lucene 9 and later refuse (OV-5, ADR 0160).
    testIndex(
        "lucene6",
        "io.github.mfuerstenau.leia.lucene7.Lucene6IndexWriter",
        libs.lucene6.core,
        libs.lucene6.analyzers.common,
    )
    testIndex(
        "lucene7",
        "io.github.mfuerstenau.leia.lucene7.Lucene7IndexWriter",
        libs.lucene7.core,
        libs.lucene7.analyzers.common,
    )
    testIndex(
        "lucene6completion",
        "io.github.mfuerstenau.leia.lucene7.Lucene6CompletionIndexWriter",
        libs.lucene6.core,
        libs.lucene6.suggest,
    )
    testIndex(
        "lucene6schema",
        "io.github.mfuerstenau.leia.lucene7.Lucene6SchemaIndexWriter",
        libs.lucene6.core,
        libs.lucene6.analyzers.common,
    )
}
