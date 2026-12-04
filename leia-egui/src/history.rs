//! Going back after a hand-off: each hand-off from one place to another keeps the place it came
//! from, with the mark that keeps where its view was, if the place has marks (leia's MK-1, ADR
//! 0141); Back shows that place again and restores its mark. Navigating by the sidebar keeps the
//! stack; another index empties it, as leia drops the marks with a reopen.

use crate::screens::Nav;

/// As many as leia keeps marks of a view.
const MAX: usize = 64;

/// A place to go back to, and its mark, if the place has marks.
#[derive(Clone, Copy, Debug, PartialEq, Eq)]
pub struct Entry {
    pub place: Nav,
    pub mark: Option<i64>,
}

#[derive(Default)]
pub struct History {
    entries: Vec<Entry>,
    /// The last mark id handed out; ids are this side's (ADR 0141 §4).
    last_mark: i64,
}

impl History {
    /// A fresh mark id.
    pub fn next_mark(&mut self) -> i64 {
        self.last_mark += 1;
        self.last_mark
    }

    /// Keeps the place a hand-off leaves; the oldest goes once there are too many.
    pub fn push(&mut self, place: Nav, mark: Option<i64>) {
        if self.entries.len() == MAX {
            self.entries.remove(0);
        }
        self.entries.push(Entry { place, mark });
    }

    /// The place Back returns to, which it forgets.
    pub fn pop(&mut self) -> Option<Entry> {
        self.entries.pop()
    }

    /// The place Back returns to, for its button.
    pub fn last(&self) -> Option<&Entry> {
        self.entries.last()
    }

    /// Another index opened, or the index closed: the places and marks were of the last one.
    pub fn clear(&mut self) {
        self.entries.clear();
    }
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn back_returns_to_the_places_in_reverse_with_their_marks() {
        let mut history = History::default();
        history.push(Nav::Overview, None);
        let mark = history.next_mark();
        history.push(Nav::Terms, Some(mark));
        assert_eq!(
            history.last(),
            Some(&Entry {
                place: Nav::Terms,
                mark: Some(1)
            })
        );
        assert_eq!(history.pop().map(|e| e.mark), Some(Some(1)));
        assert_eq!(history.pop().map(|e| e.place), Some(Nav::Overview));
        assert_eq!(history.pop(), None);
    }

    #[test]
    fn the_marks_are_fresh_each_time() {
        let mut history = History::default();
        let first = history.next_mark();
        assert_ne!(first, history.next_mark());
    }

    #[test]
    fn only_the_newest_places_are_kept() {
        let mut history = History::default();
        for mark in 0..=MAX as i64 {
            history.push(Nav::Terms, Some(mark));
        }
        let mut left = 0;
        let mut oldest = None;
        while let Some(entry) = history.pop() {
            left += 1;
            oldest = entry.mark;
        }
        assert_eq!(left, MAX);
        assert_eq!(oldest, Some(1));
    }

    #[test]
    fn another_index_forgets_the_places() {
        let mut history = History::default();
        history.push(Nav::Overview, None);
        history.clear();
        assert!(history.last().is_none());
    }
}
