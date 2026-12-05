//! The screens of this prototype, and the places the sidebar leads to.

pub mod analysis;
pub mod check;
pub mod commits;
pub mod convert;
pub mod documents;
pub mod export;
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

/// Where the sidebar leads. The log is still to be built; it shows what it will need.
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
    Runtimes,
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
    pub const TOOLS: [Nav; 3] = [Nav::Analysis, Nav::Runtimes, Nav::Log];

    /// Whether its title is a plural, for "Terms need a reader".
    pub fn plural(self) -> bool {
        matches!(self, Nav::Terms | Nav::Documents | Nav::Commits)
    }

    pub fn title(self) -> &'static str {
        match self {
            Nav::Open => "Open",
            Nav::Overview => "Overview",
            Nav::Terms => "Terms",
            Nav::Documents => "Documents",
            Nav::Search => "Search",
            Nav::Commits => "Commits",
            Nav::Check => "Check",
            Nav::Analysis => "Analysis",
            Nav::Runtimes => "Runtimes",
            Nav::Log => "Log",
            Nav::Patterns => "Patterns",
        }
    }

    /// The key the TUI has for it, shown as the sidebar's key cap.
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
            Nav::Runtimes => "D",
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
            Nav::Runtimes => i::PACKAGE,
            Nav::Log => i::SCROLL_TEXT,
            Nav::Patterns => i::LAYOUT_DASHBOARD,
        }
    }

    /// The key that, with Ctrl, leads here: the TUI's (`key`).
    pub fn shortcut(self) -> egui::Key {
        use egui::Key as K;
        match self {
            Nav::Open => K::O,
            Nav::Overview => K::Num1,
            Nav::Terms => K::Num2,
            Nav::Documents => K::Num3,
            Nav::Search => K::Num4,
            Nav::Commits => K::Num5,
            Nav::Check => K::Num6,
            Nav::Analysis => K::Num7,
            Nav::Runtimes => K::D,
            Nav::Log => K::L,
            // Not in the sidebar, so not bound: `App::shortcut` looks at its places only.
            Nav::Patterns => K::F12,
        }
    }

    pub fn needs(self) -> Needs {
        match self {
            Nav::Overview => Needs::Index(&[Feature::IndexStats]),
            Nav::Terms => Needs::Index(&[Feature::Terms]),
            Nav::Documents => Needs::Index(&[Feature::Documents]),
            Nav::Search => Needs::Index(&SEARCH),
            Nav::Commits => Needs::Index(&[Feature::Commits]),
            Nav::Check => Needs::Index(&[Feature::CheckIndex]),
            Nav::Analysis => Needs::Runtime,
            Nav::Open | Nav::Runtimes | Nav::Log | Nav::Patterns => Needs::Nothing,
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
