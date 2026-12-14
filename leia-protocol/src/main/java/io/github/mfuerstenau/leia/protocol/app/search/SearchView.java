package io.github.mfuerstenau.leia.protocol.app.search;

import io.github.mfuerstenau.leia.protocol.app.documents.DocumentsMatchQuery;
import io.github.mfuerstenau.leia.protocol.app.i18n.Message;
import io.github.mfuerstenau.leia.protocol.app.session.SessionView;
import io.github.mfuerstenau.leia.protocol.index.IndexField;
import io.github.mfuerstenau.leia.protocol.search.DocValuesNumber;
import io.github.mfuerstenau.leia.protocol.search.QueryOperator;
import java.util.List;
import java.util.Optional;
import java.util.OptionalInt;

/**
 * What the search screen shows (ADR 0010, ADR 0027, ADR 0042, ADR 0086, ADR 0140, ADR 0143): the
 * result of {@code startSearchScreen}, {@code getSearchScreen} and each of the search screen's
 * operations. The hits and the regex scan's hits come as windows around their selections (ADR 0141).
 *
 * @param session the search screen's session
 * @param version the version of this view, which goes up exactly when what it shows changes
 * @param maxDoc the documents of the index, deleted ones included
 * @param modes the modes the index has the features for, in the order a frontend cycles them
 * @param mode how the query line is read
 * @param scores whether the similarity and the sort apply (ADR 0064)
 * @param fields the fields with postings, in field number order
 * @param field the default field of a parsed query and the KNN filter, or the field of a term query
 * @param docValuesFields the fields with doc values, in field number order (ADR 0033)
 * @param docValuesField the field of the doc values mode
 * @param numberField whether {@code docValuesField} holds numbers, which {@code number} reads
 * @param vectorFields the fields with KNN vectors, in field number order (ADR 0040)
 * @param vectorField the field of the KNN mode
 * @param line the query line
 * @param binary whether the line holds a binary term in hex, as the overview's top terms bring it
 * @param knnFilter the KNN mode's filter, in classic syntax; blank for none
 * @param k how many nearest documents an approximate KNN query finds
 * @param knnExact whether a KNN query scores every document with a vector instead
 * @param lineError why the doc values or KNN line could not be read, until the next search
 * @param operator the default operator of a parsed query
 * @param exactCount whether the hits are counted exactly, rather than up to 1000
 * @param highlights which fields of the hits the matches are highlighted in
 * @param caseInsensitive whether the regex scan ignores case
 * @param includeDeleted whether the regex scan reads deleted documents too
 * @param number how the doc values mode reads numbers
 * @param hex whether the doc values mode reads bytes as hex
 * @param settings the settings, their choices and their summaries
 * @param running the page of hits being fetched
 * @param submitted the search shown and what came of it
 * @param explain the explanation for the search shown, of the selected hit or of a document asked
 *     for (SE-10)
 * @param highlighting the search for every match in the value to view
 * @param scan the regex scan, in the regex mode
 * @param recall the recall check, in the KNN mode, until the next search
 * @param busy whether a search, explanation, look for why a document doesn't match (ADR 0162),
 *     highlight, scan or check runs, which {@code cancelSearch} stops
 * @param document the document of the selection, which {@code g d} shows
 * @param matches the query whose matches a document of the hits shows
 * @param handOff what the screen handed to the documents screen last
 * @param pinned the explanation pinned for comparison (ADR 0161), until another search
 * @param comparison the pinned explanation compared with the one shown, once both are in and of
 *     different documents
 */
public record SearchView(
        long session,
        long version,
        int maxDoc,
        List<SearchMode> modes,
        SearchMode mode,
        boolean scores,
        List<String> fields,
        Optional<String> field,
        List<IndexField> docValuesFields,
        Optional<String> docValuesField,
        boolean numberField,
        List<IndexField> vectorFields,
        Optional<String> vectorField,
        String line,
        boolean binary,
        String knnFilter,
        int k,
        boolean knnExact,
        Optional<Message> lineError,
        QueryOperator operator,
        boolean exactCount,
        SearchHighlights highlights,
        boolean caseInsensitive,
        boolean includeDeleted,
        DocValuesNumber number,
        boolean hex,
        SearchSettings settings,
        Optional<SearchRunning> running,
        Optional<SearchSubmitted> submitted,
        Optional<SearchExplain> explain,
        Optional<SearchHighlighting> highlighting,
        Optional<SearchScan> scan,
        Optional<SearchRecall> recall,
        boolean busy,
        OptionalInt document,
        Optional<DocumentsMatchQuery> matches,
        Optional<SearchHandOff> handOff,
        Optional<SearchExplain> pinned,
        Optional<SearchComparison> comparison)
        implements SessionView {}
