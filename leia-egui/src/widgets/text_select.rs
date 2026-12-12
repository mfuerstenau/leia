//! A selection of text over rows of characters, as a text field's: a drag selects, Shift extends,
//! a double click takes the row and a click lets go. It is kept by row and column, so that it stays
//! where it is as its pane scrolls. The report's output (`output.rs`) and the value viewer select
//! with it, each finding the spot under the pointer in its own rows.

use egui::{Pos2, Response, Ui};

/// A place in the rows: a row and a column, in characters.
#[derive(Clone, Copy, Debug, Default, PartialEq, Eq, PartialOrd, Ord)]
pub struct Spot {
    pub line: usize,
    pub column: usize,
}

/// A selection: where it started and where it ends now, either way round.
#[derive(Clone, Copy, Debug, PartialEq, Eq)]
pub struct Selection {
    pub anchor: Spot,
    pub cursor: Spot,
}

impl Selection {
    pub fn at(spot: Spot) -> Self {
        Self {
            anchor: spot,
            cursor: spot,
        }
    }

    /// A whole row.
    pub fn line(line: usize) -> Self {
        Self {
            anchor: Spot { line, column: 0 },
            cursor: Spot {
                line,
                column: usize::MAX,
            },
        }
    }

    /// Every one of `count` rows.
    pub fn all(count: usize) -> Self {
        Self {
            anchor: Spot::default(),
            cursor: Spot {
                line: count.saturating_sub(1),
                column: usize::MAX,
            },
        }
    }

    /// Its start and its end.
    pub fn ordered(self) -> (Spot, Spot) {
        if self.anchor <= self.cursor {
            (self.anchor, self.cursor)
        } else {
            (self.cursor, self.anchor)
        }
    }

    pub fn is_empty(self) -> bool {
        self.anchor == self.cursor
    }
}

/// What the pointer did to a selection this frame.
#[derive(Clone, Copy, Debug, Default, PartialEq)]
pub struct Pointed {
    /// A drag began a selection.
    pub started: bool,
    /// Where the pointer is while it drags the selection's end, for a pane to scroll past its edge.
    pub dragged_to: Option<Pos2>,
}

/// Selects by the pointer over `pane`, which senses clicks and drags: a drag selects from where it
/// was pressed, Shift extends, a double click takes the row, a click lets go; `to_spot` is the spot
/// under a point.
pub fn select_by_pointer(
    ui: &Ui,
    pane: &Response,
    selection: &mut Option<Selection>,
    to_spot: impl Fn(Pos2) -> Spot,
) -> Pointed {
    let mut out = Pointed::default();
    let shift = ui.input(|i| i.modifiers.shift);
    if pane.drag_started()
        && let Some(origin) = ui.input(|i| i.pointer.press_origin())
    {
        let at = to_spot(origin);
        *selection = Some(match *selection {
            Some(s) if shift => Selection { cursor: at, ..s },
            _ => Selection::at(at),
        });
        out.started = true;
    }
    if pane.dragged()
        && let Some(p) = ui.input(|i| i.pointer.latest_pos())
        && let Some(selection) = selection
    {
        selection.cursor = to_spot(p);
        out.dragged_to = Some(p);
    }
    if pane.double_clicked()
        && let Some(p) = pane.interact_pointer_pos()
    {
        *selection = Some(Selection::line(to_spot(p).line));
    } else if pane.clicked()
        && let Some(p) = pane.interact_pointer_pos()
    {
        *selection = match *selection {
            Some(s) if shift => Some(Selection {
                cursor: to_spot(p),
                ..s
            }),
            _ => None,
        };
    }
    out
}

#[cfg(test)]
mod tests {
    use super::*;

    fn spot(line: usize, column: usize) -> Spot {
        Spot { line, column }
    }

    #[test]
    fn a_selection_is_ordered_whichever_way_it_was_dragged() {
        let up = Selection {
            anchor: spot(4, 2),
            cursor: spot(1, 7),
        };
        assert_eq!(up.ordered(), (spot(1, 7), spot(4, 2)));
        assert!(Selection::at(spot(3, 3)).is_empty());
        assert_eq!(
            Selection::line(2).ordered(),
            (spot(2, 0), spot(2, usize::MAX))
        );
        assert_eq!(
            Selection::all(5).ordered(),
            (spot(0, 0), spot(4, usize::MAX))
        );
    }
}
