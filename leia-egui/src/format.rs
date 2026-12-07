//! Numbers and a field's index structures in words, as the screens show them; the words are those
//! the TUI shows too, from `common.ftl` (leia's ADR 0155), with `—` where a field has none.

use crate::i18n::Arg;
use crate::protocol::{
    DocValuesNumber, DocValuesType, IndexField, IndexOptions, InstallResultKind, PointEncoding,
    VectorEncoding, VectorSimilarity,
};
use crate::words;

/// What a cell shows where a field has nothing.
pub const NONE: &str = "—";

/// A whole number with its thousands apart: `1 204 553`.
pub fn num(n: impl std::fmt::Display) -> String {
    let text = n.to_string();
    let (sign, digits) = match text.strip_prefix('-') {
        Some(digits) => ("-", digits),
        None => ("", text.as_str()),
    };
    let mut out = String::from(sign);
    for (i, d) in digits.chars().enumerate() {
        if i > 0 && (digits.len() - i).is_multiple_of(3) {
            out.push(' ');
        }
        out.push(d);
    }
    out
}

/// The user's home folder, where the environment names it.
pub fn home_dir() -> Option<String> {
    ["HOME", "USERPROFILE"]
        .iter()
        .find_map(|name| std::env::var(name).ok().filter(|h| !h.is_empty()))
}

/// A path with the home folder as `~`, for showing.
pub fn tilde(path: &str) -> String {
    match home_dir() {
        Some(home) if path.starts_with(&home) => format!("~{}", &path[home.len()..]),
        _ => path.to_owned(),
    }
}

/// A typed path with its `~` as the home folder, for a method that takes the path as it is.
pub fn expand_tilde(path: &str) -> String {
    let rest = match path.strip_prefix('~') {
        Some(rest) if rest.is_empty() || rest.starts_with(['/', '\\']) => rest,
        _ => return path.to_owned(),
    };
    match home_dir() {
        Some(home) => format!("{home}{rest}"),
        None => path.to_owned(),
    }
}

/// A count and its noun, plural but for one: `1 segment`, `3 segments`.
pub fn count(n: usize, noun: &str) -> String {
    if n == 1 {
        format!("1 {noun}")
    } else {
        format!("{} {noun}s", num(n))
    }
}

/// A size in bytes as the TUI words it: `351 B`, `526.1 KiB`, `1.0 MiB`.
pub fn size(bytes: i64) -> String {
    let kib = 1024.0;
    let b = bytes as f64;
    if bytes < 1024 {
        format!("{bytes} B")
    } else if bytes < 1024 * 1024 {
        format!("{:.1} KiB", b / kib)
    } else if bytes < 1024 * 1024 * 1024 {
        format!("{:.1} MiB", b / kib / kib)
    } else {
        format!("{:.1} GiB", b / kib / kib / kib)
    }
}

/// `part` of `whole` in percent with `decimals` places, `0` of nothing.
pub fn percent(part: i64, whole: i64, decimals: usize) -> String {
    let share = if whole > 0 {
        part as f64 / whole as f64 * 100.0
    } else {
        0.0
    };
    format!("{share:.decimals$}")
}

/// Whether a field has postings: its statistics say so, or, in an index of Lucene 3.x or before,
/// which has none, its index options (leia's ADR 0045).
pub fn has_postings(field: &IndexField) -> bool {
    field.terms.is_some() || field.index_options != IndexOptions::None
}

/// What a field's postings hold: `docs`, `freqs`, `positions`, `offsets`.
pub fn postings(options: IndexOptions) -> String {
    let key = match options {
        IndexOptions::None => return NONE.into(),
        IndexOptions::Docs => "common-postings-docs",
        IndexOptions::DocsAndFreqs => "common-postings-docs-and-freqs",
        IndexOptions::DocsAndFreqsAndPositions => "common-postings-docs-and-freqs-and-positions",
        IndexOptions::DocsAndFreqsAndPositionsAndOffsets => {
            "common-postings-docs-and-freqs-and-positions-and-offsets"
        }
        IndexOptions::DocsAndCustomFreqs => "common-postings-docs-and-custom-freqs",
    };
    words::t(key)
}

/// A field's doc values type: `sorted set`.
pub fn doc_values(kind: DocValuesType) -> String {
    let key = match kind {
        DocValuesType::None => return NONE.into(),
        DocValuesType::Numeric => "common-doc-values-numeric",
        DocValuesType::Binary => "common-doc-values-binary",
        DocValuesType::Sorted => "common-doc-values-sorted",
        DocValuesType::SortedNumeric => "common-doc-values-sorted-numeric",
        DocValuesType::SortedSet => "common-doc-values-sorted-set",
    };
    words::t(key)
}

/// How a doc values number reads: its key, whose value is `sortable double` mid-line and whose
/// `.title` is `Sortable double` in a list of them.
fn number_key(number: DocValuesNumber) -> &'static str {
    match number {
        DocValuesNumber::Long => "common-number-long",
        DocValuesNumber::Double => "common-number-double",
        DocValuesNumber::SortableDouble => "common-number-sortable-double",
        DocValuesNumber::Float => "common-number-float",
        DocValuesNumber::SortableFloat => "common-number-sortable-float",
    }
}

/// How a doc values number reads mid-line: `sortable double`.
pub fn number(number: DocValuesNumber) -> String {
    words::t(number_key(number))
}

/// How a doc values number reads in a list of them: `Sortable double`.
pub fn number_title(number: DocValuesNumber) -> String {
    words::t(match number {
        DocValuesNumber::Long => "common-number-long.title",
        DocValuesNumber::Double => "common-number-double.title",
        DocValuesNumber::SortableDouble => "common-number-sortable-double.title",
        DocValuesNumber::Float => "common-number-float.title",
        DocValuesNumber::SortableFloat => "common-number-sortable-float.title",
    })
}

/// How a point reads in a list of them: `Lat/lon`.
pub fn point_title(encoding: PointEncoding) -> String {
    words::t(match encoding {
        PointEncoding::Int => "common-point-int.title",
        PointEncoding::Long => "common-point-long.title",
        PointEncoding::Float => "common-point-float.title",
        PointEncoding::Double => "common-point-double.title",
        PointEncoding::LatLon => "common-point-lat-lon.title",
        PointEncoding::Inet => "common-point-inet.title",
        PointEncoding::Hex => "common-point-hex.title",
    })
}

/// How the install of a runtime ended, as a key: `installed` mid-line.
pub fn install_result_key(result: InstallResultKind) -> &'static str {
    match result {
        InstallResultKind::Installed => "common-install-result-installed",
        InstallResultKind::Failed => "common-install-result-failed",
        InstallResultKind::Cancelled => "common-install-result-cancelled",
    }
}

/// How the install of a runtime ended, on its own: `Installed`.
pub fn install_result_title(result: InstallResultKind) -> String {
    words::t(match result {
        InstallResultKind::Installed => "common-install-result-installed.title",
        InstallResultKind::Failed => "common-install-result-failed.title",
        InstallResultKind::Cancelled => "common-install-result-cancelled.title",
    })
}

/// A field's points: dimensions and bytes per dimension, `1d × 8 B`.
pub fn points(field: &IndexField) -> Option<String> {
    (field.point_dimension_count > 0).then(|| {
        format!(
            "{}d × {} B",
            field.point_dimension_count, field.point_num_bytes
        )
    })
}

/// A field's vectors: dimensions, encoding and similarity, `8d f32 cos` (leia's ADR 0040).
pub fn vector(field: &IndexField) -> Option<String> {
    (field.vector_dimension > 0).then(|| {
        let mut out = format!("{}d", field.vector_dimension);
        if let Some(encoding) = field.vector_encoding {
            out.push_str(match encoding {
                VectorEncoding::Float32 => " f32",
                VectorEncoding::Byte => " byte",
            });
        }
        if let Some(similarity) = field.vector_similarity {
            out.push_str(match similarity {
                VectorSimilarity::Euclidean => " euc",
                VectorSimilarity::DotProduct => " dot",
                VectorSimilarity::Cosine => " cos",
                VectorSimilarity::MaximumInnerProduct => " mip",
            });
        }
        out
    })
}

/// A field's points or vectors, for the one column that shows either.
pub fn points_or_vector(field: &IndexField) -> String {
    points(field)
        .or_else(|| vector(field))
        .unwrap_or_else(|| NONE.into())
}

/// Everything a field holds, in words: `offsets · norms · term vectors · sorted set`.
pub fn kinds(field: &IndexField) -> String {
    let mut parts: Vec<String> = Vec::new();
    if field.index_options != IndexOptions::None {
        parts.push(postings(field.index_options));
    }
    if field.has_norms {
        parts.push(words::t("common-field-norms"));
    }
    if field.has_payloads {
        parts.push(words::t("common-field-payloads"));
    }
    if field.has_term_vectors {
        parts.push(words::t("common-field-term-vectors"));
    }
    if field.doc_values_type != DocValuesType::None {
        parts.push(words::t_args(
            "common-field-doc-values",
            &[Arg::text("type", doc_values(field.doc_values_type))],
        ));
    }
    if let Some(points) = points(field) {
        parts.push(words::t_args(
            "common-field-points",
            &[Arg::text("points", &points)],
        ));
    }
    if let Some(vector) = vector(field) {
        parts.push(words::t_args(
            "common-field-vectors",
            &[Arg::text("vector", &vector)],
        ));
    }
    if parts.is_empty() {
        words::t("common-field-stored-only")
    } else {
        parts.join(" · ")
    }
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn every_format_and_result_has_its_words_and_title() {
        use DocValuesNumber as N;
        use PointEncoding as P;
        for n in [
            N::Long,
            N::Double,
            N::SortableDouble,
            N::Float,
            N::SortableFloat,
        ] {
            assert!(!number(n).is_empty() && !number_title(n).is_empty());
        }
        assert_eq!(number(N::SortableDouble), "sortable double");
        assert_eq!(number_title(N::SortableDouble), "Sortable double");
        for p in [
            P::Int,
            P::Long,
            P::Float,
            P::Double,
            P::LatLon,
            P::Inet,
            P::Hex,
        ] {
            assert!(!point_title(p).is_empty());
        }
        assert_eq!(point_title(P::LatLon), "Lat/lon");
        for r in [
            InstallResultKind::Installed,
            InstallResultKind::Failed,
            InstallResultKind::Cancelled,
        ] {
            assert!(!words::t(install_result_key(r)).is_empty());
            assert!(!install_result_title(r).is_empty());
        }
        assert_eq!(
            words::t_args(
                "common-install-runtime",
                &[
                    Arg::text("folder", "lucene9"),
                    Arg::key("result", install_result_key(InstallResultKind::Installed)),
                ],
            ),
            "lucene9: installed"
        );
        assert_eq!(
            words::t_args(
                "common-install-removed",
                &[Arg::number("files", 2048), Arg::size("size", 3 << 20)],
            ),
            "Removed 2,048 files, 3.0 MiB"
        );
    }

    fn field() -> IndexField {
        IndexField {
            doc_values_type: DocValuesType::None,
            has_norms: false,
            has_payloads: false,
            has_term_vectors: false,
            index_options: IndexOptions::None,
            name: "f".into(),
            number: 0,
            point_dimension_count: 0,
            point_num_bytes: 0,
            terms: None,
            vector_dimension: 0,
            vector_encoding: None,
            vector_similarity: None,
        }
    }

    #[test]
    fn numbers_keep_their_thousands_apart() {
        assert_eq!(num(7), "7");
        assert_eq!(num(2090), "2 090");
        assert_eq!(num(1_204_553_i64), "1 204 553");
        assert_eq!(num(-31_872), "-31 872");
    }

    #[test]
    fn a_share_has_its_decimals_and_nothing_of_nothing() {
        assert_eq!(percent(2161, 5502, 2), "39.28");
        assert_eq!(percent(499, 500, 1), "99.8");
        assert_eq!(percent(3, 0, 2), "0.00");
    }

    #[test]
    fn points_and_vectors_in_short() {
        let mut price = field();
        price.point_dimension_count = 1;
        price.point_num_bytes = 8;
        assert_eq!(points_or_vector(&price), "1d × 8 B");
        let mut embedding = field();
        embedding.vector_dimension = 8;
        embedding.vector_encoding = Some(VectorEncoding::Float32);
        embedding.vector_similarity = Some(VectorSimilarity::Cosine);
        assert_eq!(points_or_vector(&embedding), "8d f32 cos");
        assert_eq!(points_or_vector(&field()), NONE);
    }

    #[test]
    fn a_field_in_words() {
        let mut body = field();
        body.index_options = IndexOptions::DocsAndFreqsAndPositionsAndOffsets;
        body.has_norms = true;
        body.has_term_vectors = true;
        assert_eq!(kinds(&body), "offsets · norms · term vectors");
        let mut tags = field();
        tags.index_options = IndexOptions::Docs;
        tags.doc_values_type = DocValuesType::SortedSet;
        assert_eq!(kinds(&tags), "docs · sorted set doc values");
        assert_eq!(kinds(&field()), "stored only");
        assert!(!has_postings(&field()));
        assert!(has_postings(&tags));
    }
}
