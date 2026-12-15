//! A list that leia sorts whole in the client (ADR 0170), as a table shows it: the view's sort as
//! the table's, where the sort stands as its sorting row, and a header clicked as the column the
//! session sorts by.

use leia_widgets::table::{Sort, Sorting, Windowed};

use crate::{
    i18n::Tr,
    protocol::{ListColumn, ListSort},
    words,
};

/// What the table shows of a list's `sort`: `columns` is the list's column of each of the table's
/// columns, none for those that leia doesn't sort by. A sort that was refused shows no arrow.
pub fn shown(sort: Option<&ListSort>, columns: &[Option<ListColumn>]) -> Option<Sort> {
    let sort = sort?;
    if sort.sorting.as_ref().is_some_and(|s| s.refused.is_some()) {
        return None;
    }
    let column = columns.iter().position(|c| *c == Some(sort.column))?;
    Some(Sort {
        column,
        descending: sort.descending,
    })
}

/// Why the list can't be sorted, in words; the table's [`sorting`] borrows them.
pub fn refusal(tr: &Tr, sort: Option<&ListSort>) -> Option<String> {
    let refused = sort?.sorting.as_ref()?.refused.as_ref()?;
    Some(words::text(tr, refused))
}

/// Where the sort stands while leia loads the list whole, or `refused`, the words of [`refusal`].
pub fn sorting<'a>(sort: Option<&ListSort>, refused: Option<&'a str>) -> Option<Sorting<'a>> {
    if let Some(refused) = refused {
        return Some(Sorting::Refused(refused));
    }
    let sorting = sort?.sorting.as_ref()?;
    Some(Sorting::Loading {
        loaded: u64::try_from(sorting.loaded).unwrap_or(0),
        total: sorting.total.and_then(|t| u64::try_from(t).ok()),
    })
}

/// `window` with the view's `sort` shown and where it stands, `refused` the words of [`refusal`].
pub fn windowed<'a, R>(
    window: Windowed<'a, R>,
    sort: Option<&ListSort>,
    columns: &[Option<ListColumn>],
    refused: Option<&'a str>,
) -> Windowed<'a, R> {
    window.sorted(shown(sort, columns), sorting(sort, refused))
}

/// The list's column that the table's `asked` sorts by; none for a column leia doesn't sort by.
pub fn asked(asked: Sort, columns: &[Option<ListColumn>]) -> Option<(ListColumn, bool)> {
    let column = (*columns.get(asked.column)?)?;
    Some((column, asked.descending))
}

#[cfg(test)]
mod tests {
    use super::*;
    use crate::protocol::ListSorting;

    const COLUMNS: [Option<ListColumn>; 3] =
        [Some(ListColumn::Term), None, Some(ListColumn::DocFreq)];

    fn sort(sorting: Option<ListSorting>) -> ListSort {
        ListSort {
            column: ListColumn::DocFreq,
            descending: true,
            sorting,
        }
    }

    #[test]
    fn the_views_sort_is_the_tables_column_and_a_header_its_lists() {
        assert_eq!(
            shown(Some(&sort(None)), &COLUMNS),
            Some(Sort {
                column: 2,
                descending: true
            })
        );
        assert_eq!(shown(None, &COLUMNS), None);
        assert_eq!(
            asked(
                Sort {
                    column: 0,
                    descending: false
                },
                &COLUMNS
            ),
            Some((ListColumn::Term, false))
        );
        assert_eq!(
            asked(
                Sort {
                    column: 1,
                    descending: false
                },
                &COLUMNS
            ),
            None
        );
    }

    #[test]
    fn a_list_loading_shows_how_far_and_a_refused_one_why_without_an_arrow() {
        let loading = sort(Some(ListSorting {
            loaded: 1600,
            total: Some(5000),
            refused: None,
        }));
        assert_eq!(
            sorting(Some(&loading), None),
            Some(Sorting::Loading {
                loaded: 1600,
                total: Some(5000)
            })
        );
        assert_eq!(sorting(Some(&sort(None)), None), None);
        let refused = sort(Some(ListSorting {
            loaded: 0,
            total: None,
            refused: Some(crate::protocol::Message {
                key: "client-sort-too-many".into(),
                args: vec![],
                fallback: "Too many rows to sort".into(),
            }),
        }));
        assert_eq!(shown(Some(&refused), &COLUMNS), None);
        assert_eq!(
            sorting(Some(&refused), Some("why")),
            Some(Sorting::Refused("why"))
        );
    }
}
