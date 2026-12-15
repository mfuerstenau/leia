//! A path typed on the machine leia runs on: the open window's path, the export's file, the
//! convert window's folder, the jars to add and the browser's location line.
//!
//! A field that says what it picks has a button at its right that opens leia's own path browser
//! (`widgets::browser`, SH-10 of leia's `docs/ui/features.md`, ADR 0156) from the path typed, which
//! lists that machine; the path chosen replaces the line, without submitting it. Where the field
//! lists this computer, the button opens the system's file dialog instead (`widgets::picker`,
//! leia's ADR 0168), unless the settings choose leia's own or the desktop has none.

use egui::{Id, Key, Modifiers, Response, TextEdit, Ui};

use crate::i18n::Arg;
use crate::rpc::Call;
use leia_widgets::{
    icons,
    theme::{self, Variant, c},
};

use super::{
    browser::{Browse, Browser},
    picker::{self, Answer, Picker},
};
use leia_widgets::{
    button::{IconButton, Size},
    field,
};

/// The room between the line and its browser's button.
const PICK_GAP: f32 = 8.0;

pub struct PathField {
    id: Id,
    salt: String,
    /// The line as typed.
    pub text: String,
    /// The line takes the focus when it is next drawn.
    focus: bool,
    /// The cursor goes to the line's end when it is next drawn: the browser chose the line.
    to_end: bool,
    /// The browser of the button, once it was opened.
    browser: Option<Box<Browser>>,
    /// The system's dialog of the button, while it is open.
    picker: Picker,
}

/// What the line was asked in a frame.
#[derive(Default, Debug)]
pub struct PathAsked {
    /// The line was edited.
    pub changed: bool,
    /// Enter on the line.
    pub submitted: bool,
    /// ↑ or ↓ on the line, where `arrows` takes them.
    pub up: bool,
    pub down: bool,
    /// The line has the focus.
    pub focused: bool,
    /// The browser chose the path that is now the line.
    pub picked: bool,
}

/// How the line looks and which keys it takes.
#[derive(Clone, Copy, Default)]
pub struct PathLook<'a> {
    pub hint: &'a str,
    /// An icon before the text.
    pub lead: Option<&'a str>,
    /// Outlined red: its value was refused.
    pub error: bool,
    /// ↑ and ↓ are the caller's, such as the open window's history.
    pub arrows: bool,
    /// What the button at the right picks in the browser, and the browser's title; no button
    /// without.
    pub pick: Option<(Browse, &'a str)>,
    /// Where the browser starts while the line is empty, such as `~/.ssh/` for a key; else the
    /// home.
    pub empty_from: Option<&'a str>,
    /// Which machine the browser lists, in words, where that isn't plain: in remote mode, the
    /// host's or this computer (leia's ADR 0158).
    pub machine: Option<&'a str>,
    /// The browser lists this computer, the GUI's own: the button may open the system's dialog
    /// (leia's ADR 0168).
    pub here: bool,
}

/// What a browser over leia's machine says in remote mode: on `host` (leia's ADR 0158); nothing
/// while leia runs here, where it is plain.
pub fn on_host(tr: &crate::i18n::Tr, host: Option<&str>) -> Option<String> {
    host.map(|host| tr.t_args("gui-browser-on-host", &[Arg::text("host", host)]))
}

impl PathField {
    pub fn new(id_salt: &str) -> Self {
        Self {
            id: Id::unique(("leia-path", id_salt)),
            salt: id_salt.to_owned(),
            text: String::new(),
            focus: false,
            to_end: false,
            browser: None,
            picker: Picker::default(),
        }
    }

    /// Gives the line the focus when it is next drawn, as a dialog opens.
    pub fn focus(&mut self) {
        self.focus = true;
    }

    /// Replaces the line, as a view's path does.
    pub fn set(&mut self, text: impl Into<String>) {
        self.text = text.into();
    }

    /// Draws the line.
    pub fn show(&mut self, ui: &mut Ui, client: &impl Call, look: PathLook<'_>) -> PathAsked {
        let mut asked = PathAsked {
            focused: ui.memory(|m| m.has_focus(self.id)),
            ..PathAsked::default()
        };
        let mut chosen = None;
        match self.picker.poll() {
            Some(Answer::Chosen(path)) => chosen = Some(path),
            // Nothing showed the system's dialog: leia's browser opens in its place.
            Some(Answer::Failed) => {
                if let Some((browse, _)) = look.pick {
                    self.browse_from(client, browse, look.empty_from);
                }
            }
            Some(Answer::Cancelled) | None => {}
        }
        if let (Some(browser), Some((_, title))) = (self.browser.as_mut(), look.pick)
            && browser.is_open()
        {
            chosen = chosen.or(browser.show(ui.ctx(), client, title, look.machine));
        }
        if let Some(path) = chosen {
            self.set(path);
            self.focus = true;
            self.to_end = true;
            asked.picked = true;
            asked.changed = true;
        }
        if asked.focused {
            let (up, down) = ui.input_mut(|i| {
                (
                    look.arrows && i.consume_key(Modifiers::NONE, Key::ArrowUp),
                    look.arrows && i.consume_key(Modifiers::NONE, Key::ArrowDown),
                )
            });
            asked.up = up;
            asked.down = down;
        }
        let stroke = match (look.error, asked.focused) {
            (true, _) => c().red,
            (false, true) => c().muted_fg,
            (false, false) => c().input,
        };
        let button = if look.pick.is_some() {
            Size::Regular.height() + PICK_GAP
        } else {
            0.0
        };
        let width = ui.available_width() - button;
        let row = ui.horizontal(|ui| {
            ui.spacing_mut().item_spacing.x = PICK_GAP;
            let shown = field::frame(ui, width, field::HEIGHT, stroke, |ui| {
                if let Some(glyph) = look.lead {
                    theme::icon(ui, glyph, 14.0, c().muted_fg);
                }
                let width = ui.available_width();
                let edit = TextEdit::singleline(&mut self.text)
                    .id(self.id)
                    .frame(egui::Frame::NONE)
                    .margin(egui::Margin::ZERO)
                    .font(egui::FontId::proportional(13.0))
                    .hint_text(theme::text(look.hint, 13.0, c().faint_fg, false))
                    .desired_width(width)
                    .min_size(egui::vec2(0.0, ui.available_height()))
                    .align(egui::Align2::LEFT_CENTER);
                ui.add(edit)
            });
            if let Some((browse, title)) = look.pick {
                self.browse_button(ui, client, browse, title, look);
            }
            shown
        });
        let shown = row.inner;
        let response: Response = shown.inner;
        if std::mem::take(&mut self.focus) {
            response.request_focus();
        }
        if std::mem::take(&mut self.to_end)
            && let Some(mut state) = TextEdit::load_state(ui.ctx(), self.id)
        {
            let end = egui::text::CCursor::new(self.text.chars().count());
            state
                .cursor
                .set_char_range(Some(egui::text::CCursorRange::one(end)));
            state.store(ui.ctx(), self.id);
        }
        if response.changed() {
            asked.changed = true;
        }
        asked.submitted = response.lost_focus() && ui.input(|i| i.key_pressed(Key::Enter));
        theme::focus_ring_at(ui, &response, shown.response.rect, theme::RADIUS);
        asked
    }

    /// Opens the browser for `browse` from the line's path, as the button at its right does; it
    /// shows while the line is drawn with a `pick`, whose title it takes.
    pub fn browse(&mut self, client: &impl Call, browse: Browse) {
        self.browse_from(client, browse, None);
    }

    /// The same, from `empty_from` while the line is empty.
    fn browse_from(&mut self, client: &impl Call, browse: Browse, empty_from: Option<&str>) {
        let salt = format!("{}-browser", self.salt); // not words: an id
        let from = match empty_from {
            Some(from) if self.text.trim().is_empty() => from,
            _ => &self.text,
        };
        self.browser
            .get_or_insert_with(|| Box::new(Browser::new(&salt)))
            .open(client, browse, from);
    }

    /// The button that opens the browser, or the system's dialog where the line lists this
    /// computer and the settings choose it, from the line's path.
    fn browse_button(
        &mut self,
        ui: &mut Ui,
        client: &impl Call,
        browse: Browse,
        title: &str,
        look: PathLook<'_>,
    ) {
        let tr = &crate::words::tr(ui.ctx());
        let system = look.here && picker::system(ui.ctx());
        let tip = if system {
            "gui-path-browse-system"
        } else {
            "gui-path-browse"
        };
        let open = self.picker.open();
        let button = ui
            .add_enabled_ui(!open, |ui| {
                IconButton::new(icons::FOLDER_OPEN)
                    .variant(Variant::Outline)
                    .size(Size::Regular)
                    .show(ui)
            })
            .inner
            .on_hover_text(tr.t_args(tip, &[Arg::text("title", title)]))
            .on_disabled_hover_text(tr.t("gui-path-browse-open"));
        if !button.clicked() {
            return;
        }
        if system {
            let filter = match browse {
                Browse::Open { filter, .. } => tr.t(filter),
                _ => String::new(),
            };
            let from = match look.empty_from {
                Some(from) if self.text.trim().is_empty() => from,
                _ => &self.text,
            };
            self.picker.start(ui.ctx(), browse, title, &filter, from);
        } else {
            self.browse_from(client, browse, look.empty_from);
        }
    }
}

#[cfg(test)]
mod tests {
    use super::*;
    use crate::{protocol::PathFileKind, rpc::testing::Recorder};

    /// The rect the field takes in a column 400 wide, with its browser's button or without.
    fn drawn(pick: Option<(Browse, &str)>) -> egui::Rect {
        use egui::{Align, Layout, Pos2, RawInput, Rect, vec2};
        let ctx = egui::Context::default();
        theme::apply(&ctx, leia_widgets::theme::Theme::ZincDark, true);
        let calls = Recorder::default();
        let mut field = PathField::new("drawn");
        let mut rect = Rect::NOTHING;
        let input = RawInput {
            screen_rect: Some(Rect::from_min_size(Pos2::ZERO, vec2(800.0, 600.0))),
            ..RawInput::default()
        };
        let mut output = ctx.run_ui(input, |ui| {
            rect = ui
                .allocate_ui_with_layout(vec2(400.0, 100.0), Layout::top_down(Align::Min), |ui| {
                    let look = PathLook {
                        hint: "~/indexes/…",
                        pick,
                        ..PathLook::default()
                    };
                    field.show(ui, &calls, look);
                    ui.min_rect()
                })
                .inner;
        });
        output.textures_delta.clear();
        rect
    }

    #[test]
    fn the_browser_starts_where_the_look_says_while_the_line_is_empty() {
        let calls = Recorder::default();
        let mut field = PathField::new("key");
        let browse = Browse::Open {
            files: PathFileKind::All,
            folders: false,
            filter: "gui-remote-key-filter",
        };
        field.browse_from(&calls, browse, Some("~/.ssh/"));
        field.set("~/keys/index");
        field.browse_from(&calls, browse, Some("~/.ssh/"));
        field.set("");
        field.browse(&calls, browse);
        let paths: Vec<_> = (0..3).map(|i| calls.params(i)["path"].clone()).collect();
        assert_eq!(paths, ["~/.ssh/", "~/keys/index", ""]);
    }

    #[test]
    fn a_field_with_its_browsers_button_is_as_wide_as_its_column_and_as_high() {
        for pick in [
            None,
            Some((Browse::Folder { create: false }, "Open an index")),
        ] {
            let rect = drawn(pick);
            assert_eq!(rect.width(), 400.0, "{pick:?}");
            assert_eq!(rect.height(), field::HEIGHT, "{pick:?}");
        }
    }
}
