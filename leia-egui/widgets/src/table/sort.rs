//! The order of a table's rows (leia's ADR 0169): every titled column sorts, by a key of its rows'
//! data, never by the text a cell shows, so that sizes, dates and numbers sort as what they are.

use std::{borrow::Cow, cmp::Ordering};

/// A table's sort: the column and its direction.
#[derive(Clone, Copy, Debug, PartialEq, Eq, Hash)]
pub struct Sort {
    pub column: usize,
    pub descending: bool,
}

impl Sort {
    /// By `column`, ascending.
    pub const fn by(column: usize) -> Self {
        Self {
            column,
            descending: false,
        }
    }

    /// By `column`, descending.
    pub const fn descending(column: usize) -> Self {
        Self {
            column,
            descending: true,
        }
    }

    /// What a click on `column`'s title asks for: by it, ascending, or the other way round while
    /// the list is sorted by it already.
    pub fn clicked(current: Option<Sort>, column: usize) -> Sort {
        match current {
            Some(sort) if sort.column == column => Sort {
                column,
                descending: !sort.descending,
            },
            _ => Sort::by(column),
        }
    }
}

/// What a row is sorted by in a column. Numbers compare as numbers, an integer with a float too;
/// text case-insensitively and naturally, `seg_9` before `seg_10`; bytes as unsigned bytes. A row
/// without a key comes last, whichever the direction.
#[derive(Clone, Debug, PartialEq)]
pub enum SortKey<'a> {
    Text(Cow<'a, str>),
    Int(i128),
    Float(f64),
    Bytes(Cow<'a, [u8]>),
    None,
}

impl<'a> SortKey<'a> {
    pub fn text(text: impl Into<Cow<'a, str>>) -> Self {
        SortKey::Text(text.into())
    }

    /// An integer of any width; one that doesn't fit, which no count does, has no key.
    pub fn int(n: impl TryInto<i128>) -> Self {
        n.try_into().map_or(SortKey::None, SortKey::Int)
    }

    /// A number that may be missing, such as a count not yet made.
    pub fn opt_int(n: Option<impl TryInto<i128>>) -> Self {
        n.map_or(SortKey::None, SortKey::int)
    }

    /// Text that may be missing, such as a codec not known.
    pub fn opt_text(text: Option<impl Into<Cow<'a, str>>>) -> Self {
        text.map_or(SortKey::None, SortKey::text)
    }

    pub fn float(f: f64) -> Self {
        if f.is_nan() {
            SortKey::None
        } else {
            SortKey::Float(f)
        }
    }

    pub fn bytes(bytes: impl Into<Cow<'a, [u8]>>) -> Self {
        SortKey::Bytes(bytes.into())
    }

    /// The kinds in the order they come in when a column mixes them: numbers, text, bytes.
    fn rank(&self) -> u8 {
        match self {
            SortKey::Int(_) | SortKey::Float(_) => 0,
            SortKey::Text(_) => 1,
            SortKey::Bytes(_) => 2,
            SortKey::None => 3,
        }
    }

    /// The ascending order of two keys; `None` is the greatest.
    pub fn compare(&self, other: &SortKey<'_>) -> Ordering {
        match (self, other) {
            (SortKey::Int(a), SortKey::Int(b)) => a.cmp(b),
            (SortKey::Float(a), SortKey::Float(b)) => a.total_cmp(b),
            (SortKey::Int(a), SortKey::Float(b)) => (*a as f64).total_cmp(b),
            (SortKey::Float(a), SortKey::Int(b)) => a.total_cmp(&(*b as f64)),
            (SortKey::Text(a), SortKey::Text(b)) => natural(a, b),
            (SortKey::Bytes(a), SortKey::Bytes(b)) => a.cmp(b),
            _ => self.rank().cmp(&other.rank()),
        }
    }
}

/// Text in the order people expect: case-insensitively, and a run of digits by its number, so
/// that `file2` comes before `file10`; equal so far, by the text itself, so that the order is total.
pub fn natural(a: &str, b: &str) -> Ordering {
    let (mut x, mut y) = (a.chars().peekable(), b.chars().peekable());
    loop {
        match (x.peek().copied(), y.peek().copied()) {
            (None, None) => return a.cmp(b),
            (None, Some(_)) => return Ordering::Less,
            (Some(_), None) => return Ordering::Greater,
            (Some(c), Some(d)) if c.is_ascii_digit() && d.is_ascii_digit() => {
                let run = |it: &mut std::iter::Peekable<std::str::Chars<'_>>| {
                    let mut digits = String::new();
                    while let Some(c) = it.peek().copied().filter(char::is_ascii_digit) {
                        digits.push(c);
                        it.next();
                    }
                    digits
                };
                let (m, n) = (run(&mut x), run(&mut y));
                let (m, n) = (m.trim_start_matches('0'), n.trim_start_matches('0'));
                let by_number = m.len().cmp(&n.len()).then_with(|| m.cmp(n));
                if by_number != Ordering::Equal {
                    return by_number;
                }
            }
            (Some(c), Some(d)) => {
                let by_letter = c.to_lowercase().cmp(d.to_lowercase());
                if by_letter != Ordering::Equal {
                    return by_letter;
                }
                x.next();
                y.next();
            }
        }
    }
}

/// The order of keys under `sort`: the indexes of `keys` as they are shown. Equal keys keep their
/// order, and a missing key comes last either way.
pub fn order(keys: &[SortKey<'_>], descending: bool) -> Vec<usize> {
    let mut indexes: Vec<usize> = (0..keys.len()).collect();
    indexes.sort_by(|&i, &j| compare(&keys[i], &keys[j], descending));
    indexes
}

fn compare(a: &SortKey<'_>, b: &SortKey<'_>, descending: bool) -> Ordering {
    match (a, b) {
        (SortKey::None, SortKey::None) => Ordering::Equal,
        (SortKey::None, _) => Ordering::Greater,
        (_, SortKey::None) => Ordering::Less,
        _ if descending => b.compare(a),
        _ => a.compare(b),
    }
}

/// The order of a tree's rows, given in pre-order with their depths: the children of each row
/// sorted among themselves by `keys`, each under its parent, followed by its own children.
pub fn tree_order(depths: &[usize], keys: &[SortKey<'_>], descending: bool) -> Vec<usize> {
    // Each row's children, and the roots, in their given order.
    let mut children: Vec<Vec<usize>> = vec![Vec::new(); depths.len()];
    let mut roots = Vec::new();
    let mut path: Vec<usize> = Vec::new();
    for (i, &depth) in depths.iter().enumerate() {
        path.truncate(depth);
        match path.last() {
            Some(&parent) if depth > 0 => children[parent].push(i),
            _ => roots.push(i),
        }
        path.push(i);
    }
    let sort =
        |rows: &mut Vec<usize>| rows.sort_by(|&i, &j| compare(&keys[i], &keys[j], descending));
    sort(&mut roots);
    for list in &mut children {
        sort(list);
    }
    let mut shown = Vec::with_capacity(depths.len());
    let mut stack: Vec<usize> = roots.into_iter().rev().collect();
    while let Some(row) = stack.pop() {
        shown.push(row);
        stack.extend(children[row].iter().rev());
    }
    shown
}

#[cfg(test)]
mod tests {
    use super::*;

    fn texts(words: &[&'static str]) -> Vec<SortKey<'static>> {
        words.iter().map(|w| SortKey::text(*w)).collect()
    }

    #[test]
    fn a_click_sorts_by_its_column_and_a_second_turns_it_round() {
        assert_eq!(Sort::clicked(None, 2), Sort::by(2));
        assert_eq!(Sort::clicked(Some(Sort::by(1)), 2), Sort::by(2));
        assert_eq!(Sort::clicked(Some(Sort::by(2)), 2), Sort::descending(2));
        assert_eq!(Sort::clicked(Some(Sort::descending(2)), 2), Sort::by(2));
    }

    #[test]
    fn text_sorts_naturally_and_without_case() {
        let keys = texts(&[
            "seg_10", "Seg_9", "seg_1", "alpha", "Beta", "file02", "file2",
        ]);
        let shown: Vec<_> = order(&keys, false)
            .into_iter()
            .map(|i| match &keys[i] {
                SortKey::Text(t) => t.to_string(),
                _ => unreachable!(),
            })
            .collect();
        assert_eq!(
            shown,
            [
                "alpha", "Beta", "file02", "file2", "seg_1", "Seg_9", "seg_10"
            ]
        );
    }

    #[test]
    fn numbers_sort_as_numbers_and_a_missing_key_comes_last_either_way() {
        let keys = vec![
            SortKey::int(10),
            SortKey::None,
            SortKey::float(2.5),
            SortKey::int(-3),
            SortKey::float(f64::NAN),
        ];
        assert_eq!(order(&keys, false), [3, 2, 0, 1, 4]);
        assert_eq!(order(&keys, true), [0, 2, 3, 1, 4]);
    }

    #[test]
    fn bytes_sort_unsigned_and_kinds_keep_apart() {
        let keys = vec![
            SortKey::bytes(vec![0xff]),
            SortKey::bytes(vec![0x01, 0x02]),
            SortKey::text("t"),
            SortKey::int(1),
        ];
        assert_eq!(order(&keys, false), [3, 2, 1, 0]);
    }

    #[test]
    fn equal_keys_keep_their_order() {
        let keys = vec![SortKey::int(1), SortKey::int(0), SortKey::int(1)];
        assert_eq!(order(&keys, false), [1, 0, 2]);
        assert_eq!(order(&keys, true), [0, 2, 1]);
    }

    #[test]
    fn a_trees_siblings_sort_under_their_parent() {
        // index a (3 docs) with segments _1 (2) and _0 (1), index b (9 docs) with segment _2 (9).
        let depths = [0, 1, 1, 0, 1];
        let docs = vec![
            SortKey::int(3),
            SortKey::int(2),
            SortKey::int(1),
            SortKey::int(9),
            SortKey::int(9),
        ];
        assert_eq!(tree_order(&depths, &docs, false), [0, 2, 1, 3, 4]);
        assert_eq!(tree_order(&depths, &docs, true), [3, 4, 0, 1, 2]);
    }

    #[test]
    fn a_deeper_tree_keeps_each_subtree_whole() {
        let depths = [0, 1, 2, 2, 1, 0];
        let keys = vec![
            SortKey::int(1),
            SortKey::int(5),
            SortKey::int(9),
            SortKey::int(8),
            SortKey::int(4),
            SortKey::int(0),
        ];
        assert_eq!(tree_order(&depths, &keys, false), [5, 0, 4, 1, 3, 2]);
    }
}
