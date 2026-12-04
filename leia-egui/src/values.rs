//! The texts of points and doc values' numbers, from leia's `formatValues`, the client's decoding
//! (leia's ADR 0041, ADR 0137): asked for in batches, once per value and encoding, and kept. The
//! terms show a BKD tree's points with it, the documents a field's doc values and rebuilt points.

use std::collections::{HashMap, HashSet};

use crate::{
    methods::FormatValues,
    protocol::{
        DocValuesNumber, FormatNumber, FormatPoint, FormatValuesParams, FormatValuesResult,
        FormattedPoint, PointEncoding, PointValue,
    },
    rpc::{Call, Pending},
};

/// How many values one `formatValues` asks for at most.
const FORMAT_BATCH: usize = 400;

/// A point to format: its bytes, and the encoding chosen for its field, if one is.
#[derive(Clone, Debug, PartialEq, Eq, Hash)]
pub struct PointKey {
    pub dimensions: Vec<String>,
    pub encoding: Option<PointEncoding>,
}

/// A doc values' number to format, read as `encoding`.
#[derive(Clone, Copy, Debug, PartialEq, Eq, Hash)]
pub struct NumberKey {
    pub number: i64,
    pub encoding: DocValuesNumber,
}

/// What one call asked for, in its order.
struct Asked {
    numbers: Vec<NumberKey>,
    points: Vec<PointKey>,
}

#[derive(Default)]
pub struct ValueTexts {
    /// The encoding chosen per point field; none: leia's guess.
    chosen: HashMap<String, PointEncoding>,
    points: HashMap<PointKey, FormattedPoint>,
    numbers: HashMap<NumberKey, String>,
    call: Option<(Asked, Pending<FormatValuesResult>)>,
    /// Values leia couldn't format: not asked for again.
    failed_points: HashSet<PointKey>,
    failed_numbers: HashSet<NumberKey>,
}

impl ValueTexts {
    pub fn point_key(&self, field: &str, point: &PointValue) -> PointKey {
        PointKey {
            dimensions: point.dimensions.clone(),
            encoding: self.chosen.get(field).copied(),
        }
    }

    pub fn formatted(&self, field: &str, point: &PointValue) -> Option<&FormattedPoint> {
        self.points.get(&self.point_key(field, point))
    }

    /// A point's text; its bytes until leia's text comes.
    pub fn text(&self, field: &str, point: &PointValue) -> String {
        self.formatted(field, point)
            .map_or_else(|| point.dimensions.join(" "), |f| f.text.clone())
    }

    /// A number's text in `encoding`; as a long until leia's text comes.
    pub fn number(&self, number: i64, encoding: DocValuesNumber) -> String {
        if encoding == DocValuesNumber::Long {
            return number.to_string();
        }
        self.numbers
            .get(&NumberKey { number, encoding })
            .cloned()
            .unwrap_or_else(|| number.to_string())
    }

    pub fn choose(&mut self, field: String, encoding: PointEncoding) {
        self.chosen.insert(field, encoding);
    }

    pub fn busy(&self) -> bool {
        self.call.is_some()
    }

    pub fn poll(&mut self) {
        let Some((asked, call)) = &self.call else {
            return;
        };
        let Some(answer) = call.poll() else {
            return;
        };
        match answer {
            Ok(result) => {
                for (key, point) in asked.points.iter().cloned().zip(result.points) {
                    self.points.insert(key, point);
                }
                for (key, text) in asked.numbers.iter().copied().zip(result.numbers) {
                    self.numbers.insert(key, text);
                }
            }
            Err(_) => {
                self.failed_points.extend(asked.points.iter().cloned());
                self.failed_numbers.extend(asked.numbers.iter().copied());
            }
        }
        self.call = None;
    }

    /// Asks for the texts of the points of `field` and the numbers shown that aren't known yet.
    pub fn ask(
        &mut self,
        client: &impl Call,
        points: &[(&str, &PointValue)],
        numbers: &[(i64, DocValuesNumber)],
    ) {
        if self.call.is_some() {
            return;
        }
        let point_keys: Vec<PointKey> = points
            .iter()
            .map(|(field, p)| self.point_key(field, p))
            .collect();
        let points = missing(&point_keys, &self.points, &self.failed_points);
        let number_keys: Vec<NumberKey> = numbers
            .iter()
            .filter(|(_, encoding)| *encoding != DocValuesNumber::Long)
            .map(|&(number, encoding)| NumberKey { number, encoding })
            .collect();
        let numbers = missing(&number_keys, &self.numbers, &self.failed_numbers);
        if points.is_empty() && numbers.is_empty() {
            return;
        }
        let call = client.call::<FormatValues>(FormatValuesParams {
            numbers: numbers
                .iter()
                .map(|key| FormatNumber {
                    number: key.number,
                    encoding: key.encoding,
                })
                .collect(),
            points: points
                .iter()
                .map(|key| FormatPoint {
                    point: PointValue {
                        dimensions: key.dimensions.clone(),
                    },
                    encoding: key.encoding,
                })
                .collect(),
            infer: Vec::new(),
        });
        self.call = Some((Asked { numbers, points }, call));
    }
}

/// The keys not formatted yet, each once, at most a batch of them.
fn missing<K: Clone + Eq + std::hash::Hash, V>(
    keys: &[K],
    known: &HashMap<K, V>,
    failed: &HashSet<K>,
) -> Vec<K> {
    let mut seen = HashSet::new();
    keys.iter()
        .filter(|k| !known.contains_key(*k) && !failed.contains(*k) && seen.insert(*k))
        .take(FORMAT_BATCH)
        .cloned()
        .collect()
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn points_are_asked_for_once_each_until_known() {
        let key = |hex: &str, encoding| PointKey {
            dimensions: vec![hex.into()],
            encoding,
        };
        let keys = vec![
            key("aa", None),
            key("bb", None),
            key("aa", None),
            key("cc", None),
        ];
        let mut known = HashMap::new();
        known.insert(
            key("bb", None),
            FormattedPoint {
                text: "1".into(),
                encoding: PointEncoding::Long,
                encodings: vec![PointEncoding::Long, PointEncoding::Hex],
            },
        );
        let failed: HashSet<PointKey> = [key("cc", None)].into();
        assert_eq!(missing(&keys, &known, &failed), vec![key("aa", None)]);
        // Another encoding is another text.
        assert_eq!(
            missing(&[key("bb", Some(PointEncoding::Double))], &known, &failed),
            vec![key("bb", Some(PointEncoding::Double))]
        );
    }

    #[test]
    fn a_point_shows_its_bytes_until_its_text_comes_in_the_encoding_chosen() {
        let mut texts = ValueTexts::default();
        let point = PointValue {
            dimensions: vec!["c034828f5c28f5c3".into()],
        };
        assert_eq!(texts.text("price", &point), "c034828f5c28f5c3");
        texts.points.insert(
            PointKey {
                dimensions: point.dimensions.clone(),
                encoding: Some(PointEncoding::Double),
            },
            FormattedPoint {
                text: "20.51".into(),
                encoding: PointEncoding::Double,
                encodings: vec![PointEncoding::Long, PointEncoding::Double],
            },
        );
        assert_eq!(texts.text("price", &point), "c034828f5c28f5c3");
        texts.choose("price".into(), PointEncoding::Double);
        assert_eq!(texts.text("price", &point), "20.51");
    }

    #[test]
    fn a_number_is_a_long_until_its_text_comes() {
        let mut texts = ValueTexts::default();
        let bits = 4_644_231_034_843_976_172;
        assert_eq!(
            texts.number(bits, DocValuesNumber::Double),
            bits.to_string()
        );
        texts.numbers.insert(
            NumberKey {
                number: bits,
                encoding: DocValuesNumber::Double,
            },
            "313.97".into(),
        );
        assert_eq!(texts.number(bits, DocValuesNumber::Double), "313.97");
        // A long is its own text: never asked for.
        assert_eq!(texts.number(bits, DocValuesNumber::Long), bits.to_string());
    }
}
