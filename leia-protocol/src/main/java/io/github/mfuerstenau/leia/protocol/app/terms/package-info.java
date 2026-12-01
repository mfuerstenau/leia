/**
 * The records of the terms screen's session (ADR 0007, ADR 0041, ADR 0085, ADR 0140, ADR 0141): its
 * view, with the fields, the selected field's terms and the selected term's postings, a point field's
 * BKD tree or a vector field's HNSW graphs, each long list as a window around its selection, and the
 * params of its operations.
 */
@NullMarked
package io.github.mfuerstenau.leia.protocol.app.terms;

import org.jspecify.annotations.NullMarked;
