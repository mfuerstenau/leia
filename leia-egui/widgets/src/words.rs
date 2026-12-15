//! The words the widgets show. The library holds no language of its own: the app puts its
//! [`Words`] into each window's `egui::Context` with [`install`], and a widget asks it for a
//! [`Text`] with [`text`]. Where none was put in, as in this crate's tests, [`English`] answers.

use std::sync::Arc;

use egui::{Context, Id};

/// A text a widget shows, with what it says.
#[derive(Clone, Copy, Debug, PartialEq, Eq)]
pub enum Text<'a> {
    /// A menu item that copies what was right-clicked.
    Copy,
    /// The table's menu item that copies a row whole.
    CopyRow,
    /// The last row of a list whose next rows are on their way.
    LoadingMore,
    /// A form's button that takes what was entered.
    Apply,
    /// A form's button that drops what was entered.
    Cancel,
    /// The hover text of a dialog's close button, with the key that closes it too.
    Close { key: &'a str },
    /// The hover text of a split's divider, with the keys that move it.
    SplitDrag { keys: &'a str },
    /// The pill of the keyboard hints, with the name of the Ctrl key.
    KeysLegend { ctrl: &'a str },
    /// A key's name in the language, such as Strg for Ctrl.
    Key(&'a str),
    /// The output's switch that keeps its end in view, its label.
    OutputFollow,
    /// The switch's hover text while it doesn't follow.
    OutputFollowStart,
    /// The switch's hover text while it follows.
    OutputFollowStop,
    /// An output without a line yet.
    OutputNothingYet,
    /// The output's menu item that copies the line right-clicked.
    OutputCopyLine,
    /// The output's menu item that copies every line it has.
    OutputCopyLoaded,
    /// Which of an output's lines are in view: none.
    OutputShownNone,
    /// Which of an output's lines are in view, counted from 1.
    OutputShown {
        first: usize,
        last: usize,
        count: usize,
    },
    /// The hover text of a sortable column's title.
    SortBy { column: &'a str },
    /// A list being loaded whole to be sorted: the rows loaded and, if known, how many there are.
    Sorting { loaded: u64, total: Option<u64> },
    /// The button that stops a sort while its list loads.
    StopSorting,
}

/// The app's words for the widgets' texts, in the language chosen.
pub trait Words: Send + Sync {
    fn text(&self, text: Text<'_>) -> String;
}

/// The widgets' texts in English, for a context that holds no words of the app's.
pub struct English;

impl Words for English {
    fn text(&self, text: Text<'_>) -> String {
        match text {
            Text::Copy => "Copy".into(),
            Text::CopyRow => "Copy row".into(),
            Text::LoadingMore => "Loading more…".into(),
            Text::Apply => "Apply".into(),
            Text::Cancel => "Cancel".into(),
            Text::Close { key } => format!("Close ({key})"),
            Text::SplitDrag { keys } => format!("Drag, or {keys}, to move the split"),
            Text::KeysLegend { ctrl } => {
                format!("{ctrl} + the key shown  ·  {ctrl} +/− zoom  ·  F6 next region")
            }
            Text::Key(name) => name.into(),
            Text::OutputFollow => "Follow".into(),
            Text::OutputFollowStart => "Show the end as lines come".into(),
            Text::OutputFollowStop => "Stop at the lines shown".into(),
            Text::OutputNothingYet => "Nothing yet".into(),
            Text::OutputCopyLine => "Copy line".into(),
            Text::OutputCopyLoaded => "Copy the lines loaded".into(),
            Text::OutputShownNone => "nothing yet".into(),
            Text::OutputShown { first, last, count } => {
                format!("lines {first}–{last} of {count}")
            }
            Text::SortBy { column } => format!("Sort by {column}"),
            Text::Sorting {
                loaded,
                total: Some(total),
            } => format!("Sorting: {loaded} of {total} loaded"),
            Text::Sorting {
                loaded,
                total: None,
            } => format!("Sorting: {loaded} loaded"),
            Text::StopSorting => "Stop".into(),
        }
    }
}

/// Where a context keeps its words.
const WORDS: &str = "leia-widgets-words";

/// Puts the app's words into the context, for the widgets of this frame and the next ones.
pub fn install(ctx: &Context, words: Arc<dyn Words>) {
    ctx.data_mut(|d| d.insert_temp(Id::unique(WORDS), Installed(words)));
}

/// The context's words, English where none were put in.
pub fn words(ctx: &Context) -> Arc<dyn Words> {
    ctx.data(|d| d.get_temp::<Installed>(Id::unique(WORDS)))
        .map_or_else(|| Arc::new(English) as Arc<dyn Words>, |w| w.0)
}

/// `text` in the context's words.
pub fn text(ctx: &Context, text: Text<'_>) -> String {
    words(ctx).text(text)
}

/// The words as the context's data keeps them.
#[derive(Clone)]
struct Installed(Arc<dyn Words>);

#[cfg(test)]
mod tests {
    use super::*;

    struct Shouting;

    impl Words for Shouting {
        fn text(&self, text: Text<'_>) -> String {
            English.text(text).to_uppercase()
        }
    }

    #[test]
    fn a_context_answers_its_words_or_english() {
        let ctx = Context::default();
        assert_eq!(text(&ctx, Text::Copy), "Copy");
        install(&ctx, Arc::new(Shouting));
        assert_eq!(text(&ctx, Text::CopyRow), "COPY ROW");
    }
}
