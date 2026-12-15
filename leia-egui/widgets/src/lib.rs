//! leia's GUI widgets (leia's ADR 0169): the look, the keys and the patterns every screen shares,
//! as `design/src/patterns.py` draws them, over egui alone. A long list as a table over a window
//! of it, a list and its details, running work, errors with their hints, the empty, loading and
//! blocked states, a modal question, a popup form, a report that follows its end and the recent
//! entries.
//!
//! The library knows nothing of leia's methods, places or languages: the app hands it its words
//! ([`words::Words`]) and draws its screens with it.

pub mod alert;
pub mod bands;
pub mod bar;
pub mod button;
pub mod details;
pub mod dialog;
pub mod field;
pub mod icons;
pub mod input;
pub mod keys;
pub mod layout;
pub mod output;
pub mod popover;
pub mod recent;
pub mod split;
pub mod states;
pub mod status;
pub mod table;
pub mod text_select;
pub mod theme;
pub mod words;
