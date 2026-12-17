# Glossary

The terms each language uses for leia's words, so that every text says the same thing the same way
(ADR 0155 §1). German takes the formal "Sie", buttons and menu items as infinitives, and "…" for an
action that opens a dialog. Every German term is a proposal until reviewed; those marked reviewed come
from the TUI's review of 2026-12-07.

German is written as microcopy, a terse functional language (decided 2026-12-07):

- **Status and outcome:** a noun and a participle, without an article or an auxiliary: "Kopie abgebrochen",
  "Export fehlgeschlagen", "Index ohne Reader geöffnet".
- **Errors:** as short as the meaning allows: "Term nicht gefunden", "Index nicht lesbar", "Pfad nicht absolut:
  { $path }", "Lesen der Postings fehlgeschlagen".
- **Progress:** "X wird …t…" without the article ("Commits werden gelesen…"), or a bare first person where
  the TUI already has it ("Kopiere …", "suche Treffer…").
- **Buttons, menu items and tooltips:** infinitives without an article ("Index schließen", "Letzte Pfade
  vergessen"). A key's hint names the key first: "{ $key } gibt eine Query ein".
- **Labels, headings and placeholders:** noun phrases ("Index", "Query: …", not "Der Index", "Eine Query: …").
- **Explanations:** short sentences without filler ("es", "daher", "was … hat"); no "Sie" where an infinitive
  says it.
- **Grammar holds:** an article goes only at the start or after a colon, never inside a prepositional phrase,
  which is rebuilt instead ("aus Feldlängen", not "aus Länge jedes Felds").

| English | Deutsch | Note |
|---|---|---|
| terms | Terms | Lucene's domain word, kept in English also in the plural: never "Terme" (German for baths). A single "term" is "Term". Confirmed 2026-12-07. |
| live (documents) | live | "487 live, 13 gelöscht, 500 max.": never "lebend". Confirmed 2026-12-07. |
| query | Query | not "Abfrage". Reviewed. |
| index, segment, commit, posting, analyzer, tokenizer, norms, points, doc values (DocValues), term vector, reader, runtime, jar | Index (pl. Indexe), Segment, Commit, Posting, Analyzer, Tokenizer, Norms, Points, DocValues, Term Vector, Reader, Runtime, Jar | Lucene's and leia's own words, kept where German users know them. DocValues is a name, written as one word (decided 2026-12-07). |
| field, document, hit, match | Feld, Dokument, Treffer, Treffer | |
| doc, docs (short for document) | Doc, Docs | Never "Dok.". Decided 2026-12-07. |
| positions, freqs (of postings) | Positions, Freqs | Lucene's names, never "Positionen", "Häufigkeiten"; compounds such as "Positionsinkremente" stay German. Decided 2026-12-07. |
| stored (a field, a value) | StoredFields, StoredField, Stored Value(s); "stored" as a flag or predicate ("nur stored", "12 stored"), like "live" | Lucene's domain word, kept. Decided 2026-12-07. |
| saved (a setting, a file) | gespeichert | Only for this sense, never for stored fields. |
| deleted, soft-deleted | gelöscht, soft-gelöscht | Reviewed. |
| merge (segments), merge hint | zusammenführen, Hinweis zum Zusammenführen | As the converter's "Zusammenführen zu einem Segment"; Lucene's `TieredMergePolicy` keeps its name. New 2026-12-11. |
| disk usage, compound file | Speicherplatz, Compound-Datei | Lucene's compound file keeps its name. New 2026-12-11. |
| user data (of a commit) | User Data | Reviewed. |
| term frequency, document frequency | Termfrequenz, Dokumentfrequenz | Reviewed. |
| reconstruct, rebuild (a field from the index) | rekonstruieren | Reviewed. |
| approximate (search) | approximativ | Reviewed. |
| missed (by the approximate search) | verfehlt | Reviewed. |
| stem exclusions, stem overrides | Stem-Ausnahmen, Stem-Overrides | Reviewed. |
| auto stop words | automatische Stoppwörter | Reviewed. |
| items (of a delimited value) | Elemente | Reviewed. |
| cancel, stop (a job) | abbrechen | "beenden" only for the program itself. Reviewed. |
| reopen | neu öffnen | Reviewed. |
| export | exportieren (verb), Export (noun) | |
| copy (the converter's) | Kopie | |
| index sort | Index-Sortierung | Reviewed 2026-12-07. |
| soft deletes, parent field (of document blocks) | Soft Deletes, Parent-Feld (für Dokumentblöcke) | Lucene's names, kept. Reviewed 2026-12-07. |
| dimensions (of points and vectors) | Dimensionen | Reviewed 2026-12-07. |
| job | Job | |
| mirror | Mirror | |
