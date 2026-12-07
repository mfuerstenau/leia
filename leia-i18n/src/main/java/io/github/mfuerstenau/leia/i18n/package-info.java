/**
 * The texts of the TUI and the GUI (ADR 0155): leia's subset of Fluent, which it parses itself, the
 * languages with their plural rules, separators and date patterns from their own {@code language.ftl},
 * the loader of the bundled languages and the user's, and the translator, {@link Tr}. The JDK alone;
 * leia-egui's {@code src/i18n/} does the same in Rust over the same files, and the fixture
 * {@code i18n-cases.json} of the tests keeps the two in step.
 */
@NullMarked
package io.github.mfuerstenau.leia.i18n;

import org.jspecify.annotations.NullMarked;
