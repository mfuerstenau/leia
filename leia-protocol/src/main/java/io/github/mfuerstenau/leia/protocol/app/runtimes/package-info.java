/**
 * The records of the runtimes' install through the client (ADR 0080, ADR 0124, ADR 0133, ADR 0137):
 * {@code planRuntimes}, {@code startInstall}, {@code getInstall}, {@code answerInstall} and {@code
 * useMirror}; and the runtimes window's session (ADR 0148), {@code RuntimesView} and its operations'
 * params. A runtime is named by its folder, such as {@code lucene9}.
 */
@NullMarked
package io.github.mfuerstenau.leia.protocol.app.runtimes;

import org.jspecify.annotations.NullMarked;
