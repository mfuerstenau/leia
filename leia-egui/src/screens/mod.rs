//! The screens of this prototype, and the places the sidebar leads to.

pub mod about;
pub mod analysis;
pub mod check;
pub mod commits;
pub mod convert;
pub mod documents;
pub mod export;
pub mod index;
pub mod jars;
pub mod log;
pub mod open;
pub mod overview;
pub mod patterns;
pub mod runtimes;
pub mod search;
pub mod terms;

use crate::protocol::Feature;

/// A hand-off from one place to another, with what it shows there.
#[derive(Clone, Debug)]
pub enum HandOff {
    Terms(terms::Show),
    Documents(documents::Show),
    Search(search::Show),
    Analysis(analysis::Show),
    Commits(commits::Show),
}

/// Where the sidebar leads.
#[derive(Clone, Copy, Debug, PartialEq, Eq)]
pub enum Nav {
    Open,
    Overview,
    Terms,
    Documents,
    Search,
    Commits,
    Check,
    Analysis,
    /// The Converter: a copy of the index in a newer Lucene (XC-4).
    Convert,
    Runtimes,
    Jars,
    Log,
    /// The shared patterns with data of their own, for screenshots (`--screen patterns`); not in
    /// the sidebar.
    Patterns,
}

/// What a place needs, as `docs/ui/features.md` of leia says it.
pub enum Needs {
    Nothing,
    /// A loaded runtime (S1), for the analysis.
    Runtime,
    /// An index open, with one of the features if any are named (S2, or S3 with a flag).
    Index(&'static [Feature]),
}

/// The flags of the search's modes: the search can be entered with any of them (SE-1).
pub const SEARCH: [Feature; 7] = [
    Feature::ClassicSearch,
    Feature::StandardSearch,
    Feature::TermSearch,
    Feature::MoreLikeThis,
    Feature::DocValuesSearch,
    Feature::KnnVectors,
    Feature::StoredScan,
];

impl Nav {
    pub const INDEX: [Nav; 7] = [
        Nav::Open,
        Nav::Overview,
        Nav::Terms,
        Nav::Documents,
        Nav::Search,
        Nav::Commits,
        Nav::Check,
    ];
    pub const TOOLS: [Nav; 5] = [
        Nav::Analysis,
        Nav::Convert,
        Nav::Runtimes,
        Nav::Jars,
        Nav::Log,
    ];

    /// Whether its title is a plural, for "Terms need a reader".
    pub fn plural(self) -> bool {
        matches!(self, Nav::Terms | Nav::Documents | Nav::Commits)
    }

    /// Its name, the English one, as `--screen` takes it and as the widgets' ids hold it.
    pub fn slug(self) -> &'static str {
        match self {
            Nav::Open => "open",           // not words: a slug of --screen
            Nav::Overview => "overview",   // not words: a slug of --screen
            Nav::Terms => "terms",         // not words: a slug of --screen
            Nav::Documents => "documents", // not words: a slug of --screen
            Nav::Search => "search",       // not words: a slug of --screen
            Nav::Commits => "commits",     // not words: a slug of --screen
            Nav::Check => "check",         // not words: a slug of --screen
            Nav::Analysis => "analysis",   // not words: a slug of --screen
            Nav::Convert => "converter",   // not words: a slug of --screen
            Nav::Runtimes => "runtimes",   // not words: a slug of --screen
            Nav::Jars => "jars",           // not words: a slug of --screen
            Nav::Log => "log",             // not words: a slug of --screen
            Nav::Patterns => "patterns",   // not words: a slug of --screen
        }
    }

    /// Its title, the name the TUI gives its screen or window too (`common.ftl`, leia's ADR 0155);
    /// the widgets' test screen, in no sidebar, stays English.
    pub fn title(self, tr: &crate::i18n::Tr) -> String {
        let key = match self {
            Nav::Open => "common-place-open",
            Nav::Overview => "common-place-overview",
            Nav::Terms => "common-place-terms",
            Nav::Documents => "common-place-documents",
            Nav::Search => "common-place-search",
            Nav::Commits => "common-place-commits",
            Nav::Check => "common-place-check",
            Nav::Analysis => "common-place-analysis",
            Nav::Convert => "common-place-converter",
            Nav::Runtimes => "common-place-runtimes",
            Nav::Jars => "common-place-jars",
            Nav::Log => "common-place-log",
            Nav::Patterns => return "Patterns".into(), // not words: the widgets' test screen stays English
        };
        tr.t(key)
    }

    /// The key the TUI has for it, shown as the sidebar's key cap; the Converter, whose `W` the
    /// TUI has on its overview only, takes the digit after Analysis (Ctrl+W is Analysis's own).
    pub fn key(self) -> &'static str {
        match self {
            Nav::Open => "O",
            Nav::Overview => "1",
            Nav::Terms => "2",
            Nav::Documents => "3",
            Nav::Search => "4",
            Nav::Commits => "5",
            Nav::Check => "6",
            Nav::Analysis => "7",
            Nav::Convert => "8",
            Nav::Runtimes => "D",
            Nav::Jars => "⇧X",
            Nav::Log => "L",
            Nav::Patterns => "",
        }
    }

    /// Its icon, in the sidebar's rail and before its title.
    pub fn icon(self) -> &'static str {
        use crate::icons as i;
        match self {
            Nav::Open => i::FOLDER_OPEN,
            Nav::Overview => i::LAYOUT_DASHBOARD,
            Nav::Terms => i::LIST,
            Nav::Documents => i::FILE_TEXT,
            Nav::Search => i::SEARCH,
            Nav::Commits => i::GIT_COMMIT,
            Nav::Check => i::SHIELD_CHECK,
            Nav::Analysis => i::FLASK,
            Nav::Convert => i::ARROW_RIGHT_LEFT,
            Nav::Runtimes => i::PACKAGE,
            Nav::Jars => i::PUZZLE,
            Nav::Log => i::SCROLL_TEXT,
            Nav::Patterns => i::LAYOUT_DASHBOARD,
        }
    }

    /// The key that, with Ctrl, leads here: the TUI's (`key`), with Shift where Ctrl alone is
    /// taken (Ctrl+X is Cut).
    pub fn shortcut(self) -> (egui::Modifiers, egui::Key) {
        use egui::{Key as K, Modifiers as M};
        let key = match self {
            Nav::Open => K::O,
            Nav::Overview => K::Num1,
            Nav::Terms => K::Num2,
            Nav::Documents => K::Num3,
            Nav::Search => K::Num4,
            Nav::Commits => K::Num5,
            Nav::Check => K::Num6,
            Nav::Analysis => K::Num7,
            Nav::Convert => K::Num8,
            Nav::Runtimes => K::D,
            Nav::Jars => return (M::CTRL | M::SHIFT, K::X),
            Nav::Log => K::L,
            // Not in the sidebar, so not bound: `App::shortcut` looks at its places only.
            Nav::Patterns => K::F12,
        };
        (M::CTRL, key)
    }

    pub fn needs(self) -> Needs {
        match self {
            Nav::Overview | Nav::Convert => Needs::Index(&[Feature::IndexStats]),
            Nav::Terms => Needs::Index(&[Feature::Terms]),
            Nav::Documents => Needs::Index(&[Feature::Documents]),
            Nav::Search => Needs::Index(&SEARCH),
            Nav::Commits => Needs::Index(&[Feature::Commits]),
            Nav::Check => Needs::Index(&[Feature::CheckIndex]),
            Nav::Analysis => Needs::Runtime,
            Nav::Open | Nav::Runtimes | Nav::Jars | Nav::Log | Nav::Patterns => Needs::Nothing,
        }
    }
}

/// A feature flag as words, for the badges of an opened index.
pub fn feature_name(feature: Feature) -> String {
    let name = serde_json::to_value(feature)
        .ok()
        .and_then(|v| v.as_str().map(str::to_owned))
        .unwrap_or_default();
    let mut words = name.to_lowercase().replace('_', " ");
    if let Some(first) = words.get_mut(0..1) {
        first.make_ascii_uppercase();
    }
    words.replace("Knn", "KNN")
}
