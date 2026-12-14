package io.github.mfuerstenau.leia.protocol.app.documents;

import io.github.mfuerstenau.leia.protocol.app.i18n.Message;
import io.github.mfuerstenau.leia.protocol.app.session.SessionView;
import io.github.mfuerstenau.leia.protocol.app.terms.TermsHit;
import io.github.mfuerstenau.leia.protocol.search.DocValuesNumber;
import java.util.List;
import java.util.Optional;
import java.util.OptionalInt;

/**
 * What the documents screen shows (ADR 0006, ADR 0031, ADR 0043, ADR 0051, ADR 0140, ADR 0142): the
 * result of {@code startDocumentsScreen}, {@code getDocumentsScreen} and each of the documents
 * screen's operations. Its lists are whole: the rows are bounded by the schema, and what belongs to
 * the selected row by the document (ADR 0141 §3).
 *
 * @param session the documents screen's session
 * @param version the version of this view, which goes up exactly when what it shows changes
 * @param maxDoc the documents of the index, deleted ones included
 * @param docId the document shown, or the one that could not be read
 * @param shown how many documents were shown so far: when it changes, a frontend drops what it showed
 *     of the one before, such as its scroll, and its value viewer shows its field in the new one
 * @param loaded whether a document is shown
 * @param deleted whether the document shown is deleted
 * @param error why {@code docId} could not be read
 * @param fields how many fields the document has, empty ones included
 * @param loading whether a fetch is under way
 * @param index the name of the index directory the document is in, with several of them (ADR 0021)
 * @param createdVersionMajor the major Lucene version that created the document's index, which says
 *     how its norms are encoded
 * @param segments the open reader's segments, in document order (ADR 0051)
 * @param segment the place among {@code segments} of the segment the document is in
 * @param pinned the place among {@code segments} of the segment that {@code stepDocument} stays in
 * @param note what the last operation said, such as that the pinned segment has no next document
 * @param filter the filter that {@code stepDocument} steps through (ADR 0031)
 * @param walk what {@code [} and {@code ]} step through, on another screen
 * @param rows the document's fields, in the order chosen
 * @param selectedRow the selected row; empty without rows
 * @param sort what the rows are sorted by
 * @param descending whether they are sorted the other way
 * @param hideEmpty whether the fields the document has nothing in are left out
 * @param numbers how the numbers of doc values are read (ADR 0033)
 * @param seek what the last {@code seekDocumentsField} found
 * @param hit the posting of the terms screen that showed the document, or one of the term before
 * @param hitShown whether the document shown is the hit's
 * @param positions where the hit's term occurs in the document, once fetched
 * @param matches the matches of the search hit shown (ADR 0043)
 * @param termVector the selected field's term vector, once fetched
 * @param rebuild the selected field's rebuild, if one was asked for (ADR 0029)
 * @param rebuilding whether a rebuild of any field is asked for or runs, which {@code
 *     cancelDocuments} stops
 * @param valueToOpen the value that {@code viewDocumentsMatches} asked to view, once its document is
 *     shown
 * @param jumps where each jump from the selection leads, or why it doesn't (ADR 0141 §5)
 */
public record DocumentsView(
        long session,
        long version,
        int maxDoc,
        int docId,
        long shown,
        boolean loaded,
        boolean deleted,
        Optional<Message> error,
        int fields,
        boolean loading,
        Optional<String> index,
        int createdVersionMajor,
        List<DocumentsSegment> segments,
        OptionalInt segment,
        OptionalInt pinned,
        Optional<Message> note,
        Optional<DocumentsFilter> filter,
        Optional<DocumentsWalk> walk,
        List<DocumentsRow> rows,
        OptionalInt selectedRow,
        DocumentsSort sort,
        boolean descending,
        boolean hideEmpty,
        DocValuesNumber numbers,
        Optional<DocumentsSeek> seek,
        Optional<TermsHit> hit,
        boolean hitShown,
        Optional<DocumentsPositions> positions,
        Optional<DocumentsMatches> matches,
        Optional<DocumentsTermVector> termVector,
        Optional<DocumentsRebuild> rebuild,
        boolean rebuilding,
        Optional<DocumentsValueOpen> valueToOpen,
        List<DocumentsJump> jumps)
        implements SessionView {}
