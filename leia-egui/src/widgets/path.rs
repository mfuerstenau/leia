//! A path typed on the client's machine, completed with Tab (feature SH-8 of leia's
//! `docs/ui/features.md`): the line, Tab asking leia's `completePath`, and the entries it found to
//! choose from. The open window's path, the export's file, the convert window's folder and the
//! jars to add, with the jars among the folders.
//!
//! Tab completes only a line that changed since its last completion, and otherwise moves the focus
//! on, so that the line is no trap.

use egui::{Align, Frame, Id, Key, Layout, Margin, Modifiers, Response, Stroke, TextEdit, Ui};

use crate::{
    methods::CompletePath,
    protocol::{CompletePathParams, CompletePathResult, PathCandidate, PathFileKind},
    rpc::{Call, Pending},
    theme::{self, Variant, c},
};

/// How many of the entries found show; more are found by typing on.
const SHOWN: usize = 24;

pub struct PathField {
    id: Id,
    /// The files offered besides the folders; folders alone without.
    files: Option<PathFileKind>,
    /// The line as typed.
    pub text: String,
    completion: Option<Pending<CompletePathResult>>,
    candidates: Vec<PathCandidate>,
    base: String,
    /// The line as the last completion left it.
    completed: Option<String>,
    /// The line takes the focus when it is next drawn.
    focus: bool,
    /// The cursor goes to the line's end when it is next drawn: the line was completed or chosen.
    to_end: bool,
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
}

impl PathField {
    pub fn new(id_salt: &str) -> Self {
        Self {
            id: Id::unique(("leia-path", id_salt)),
            files: None,
            text: String::new(),
            completion: None,
            candidates: Vec::new(),
            base: String::new(),
            completed: None,
            focus: false,
            to_end: false,
        }
    }

    /// Offers these files besides the folders, as the jars to add are.
    pub fn with_files(mut self, files: PathFileKind) -> Self {
        self.files = Some(files);
        self
    }

    /// Gives the line the focus when it is next drawn, as a dialog opens.
    pub fn focus(&mut self) {
        self.focus = true;
    }

    /// Replaces the line, as a view's path does; the entries found for the old one go.
    pub fn set(&mut self, text: impl Into<String>) {
        self.text = text.into();
        self.candidates.clear();
    }

    /// Takes the completion's answer, once it is in.
    pub fn poll(&mut self) {
        if let Some(completion) = &self.completion
            && let Some(answer) = completion.poll()
        {
            self.completion = None;
            if let Ok(result) = answer {
                self.take(result);
            }
        }
    }

    fn take(&mut self, result: CompletePathResult) {
        self.completed = Some(result.input.clone());
        self.text = result.input;
        self.to_end = true;
        self.base = result.base;
        self.candidates = result.candidates;
    }

    /// Whether Tab completes the line now: it isn't blank, changed since its last completion, and
    /// none is in flight.
    pub fn completes(&self) -> bool {
        !self.text.trim().is_empty()
            && self.completed.as_deref() != Some(self.text.as_str())
            && self.completion.is_none()
    }

    /// Asks leia to complete the line.
    pub fn complete(&mut self, c: &impl Call) {
        if self.completes() {
            self.completion = Some(c.call::<CompletePath>(CompletePathParams {
                files: self.files,
                input: self.text.clone(),
            }));
        }
    }

    /// The entries the last completion found.
    pub fn candidates(&self) -> &[PathCandidate] {
        &self.candidates
    }

    /// Takes the entry at `index` into the line.
    pub fn choose(&mut self, index: usize) {
        if let Some(candidate) = self.candidates.get(index) {
            self.text = format!("{}{}", self.base, candidate.text);
            self.candidates.clear();
            self.to_end = true;
        }
    }

    /// Draws the line; Tab completes it while it [completes](Self::completes).
    pub fn show(&mut self, ui: &mut Ui, client: &impl Call, look: PathLook<'_>) -> PathAsked {
        let mut asked = PathAsked {
            focused: ui.memory(|m| m.has_focus(self.id)),
            ..PathAsked::default()
        };
        let completes = self.completes();
        if asked.focused {
            let (tab, up, down) = ui.input_mut(|i| {
                (
                    completes && i.consume_key(Modifiers::NONE, Key::Tab),
                    look.arrows && i.consume_key(Modifiers::NONE, Key::ArrowUp),
                    look.arrows && i.consume_key(Modifiers::NONE, Key::ArrowDown),
                )
            });
            if tab {
                self.complete(client);
            }
            asked.up = up;
            asked.down = down;
        }
        let stroke = match (look.error, asked.focused) {
            (true, _) => c().red,
            (false, true) => c().muted_fg,
            (false, false) => c().input,
        };
        let shown = Frame::new()
            .stroke(Stroke::new(1.0, stroke))
            .corner_radius(theme::RADIUS)
            .inner_margin(Margin::symmetric(12, 8))
            .show(ui, |ui| {
                ui.horizontal(|ui| {
                    ui.spacing_mut().item_spacing.x = 8.0;
                    if let Some(glyph) = look.lead {
                        theme::icon(ui, glyph, 14.0, c().muted_fg);
                    }
                    let cap = asked.focused && completes;
                    let width = ui.available_width() - if cap { 44.0 } else { 0.0 };
                    // Holding the focus on Tab, for the next frame, only while Tab completes.
                    let edit = TextEdit::singleline(&mut self.text)
                        .id(self.id)
                        .lock_focus(completes)
                        .frame(egui::Frame::NONE)
                        .font(egui::FontId::proportional(13.0))
                        .hint_text(theme::text(look.hint, 13.0, c().faint_fg, false))
                        .desired_width(width);
                    let response = ui.add(edit);
                    if cap {
                        ui.with_layout(Layout::right_to_left(Align::Center), |ui| {
                            theme::kbd(ui, "Tab");
                        });
                    }
                    response
                })
                .inner
            });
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
            self.candidates.clear();
            asked.changed = true;
        }
        asked.submitted = response.lost_focus() && ui.input(|i| i.key_pressed(Key::Enter));
        theme::focus_ring_at(ui, &response, shown.response.rect, theme::RADIUS);
        asked
    }

    /// The entries found, as small buttons; a click takes one into the line and gives it the
    /// focus back. Answers whether one was taken.
    pub fn candidate_list(&mut self, ui: &mut Ui) -> bool {
        if self.candidates.is_empty() {
            return false;
        }
        let mut chosen = None;
        ui.horizontal_wrapped(|ui| {
            ui.spacing_mut().item_spacing = egui::vec2(6.0, 6.0);
            for (i, candidate) in self.candidates.iter().take(SHOWN).enumerate() {
                let hover = if candidate.directory {
                    "A folder"
                } else {
                    "A file"
                };
                if theme::small_button(ui, &candidate.text, Variant::Outline)
                    .on_hover_text(hover)
                    .clicked()
                {
                    chosen = Some(i);
                }
            }
        });
        let Some(i) = chosen else {
            return false;
        };
        self.choose(i);
        ui.memory_mut(|m| m.request_focus(self.id));
        true
    }
}

#[cfg(test)]
mod tests {
    use super::*;
    use crate::rpc::testing::Recorder;

    fn candidate(text: &str, directory: bool) -> PathCandidate {
        PathCandidate {
            name: text.trim_end_matches('/').to_owned(),
            directory,
            text: text.to_owned(),
        }
    }

    #[test]
    fn tab_completes_a_line_that_changed_and_takes_leias_answer() {
        let calls = Recorder::default();
        let mut field = PathField::new("test");
        assert!(!field.completes(), "a blank line has nothing to complete");
        field.set("expo");
        assert!(field.completes());

        field.complete(&calls);
        assert!(!field.completes(), "one completion at a time");
        assert_eq!(calls.names(), ["completePath"]);
        assert_eq!(calls.params(0)["input"], "expo");

        calls.answer(
            0,
            serde_json::json!({"input": "export", "base": "", "candidates": [
                {"name": "exports", "directory": true, "text": "exports/"},
                {"name": "export.sh", "directory": false, "text": "export.sh"}]}),
        );
        field.poll();
        assert_eq!(field.text, "export");
        assert_eq!(field.candidates().len(), 2);
        assert!(
            !field.completes(),
            "the line as completed moves the focus on with Tab"
        );
    }

    #[test]
    fn a_chosen_entry_is_the_base_and_its_text_and_typing_drops_the_entries() {
        let mut field = PathField::new("test");
        field.take(CompletePathResult {
            input: "/data/".into(),
            base: "/data/".into(),
            candidates: vec![candidate("indexes/", true), candidate("notes.txt", false)],
        });
        field.choose(0);
        assert_eq!(field.text, "/data/indexes/");
        assert!(field.candidates().is_empty());
        assert!(field.completes(), "the chosen entry completes on");

        field.take(CompletePathResult {
            input: "/data/".into(),
            base: "/data/".into(),
            candidates: vec![candidate("indexes/", true)],
        });
        field.set("/srv/");
        assert!(field.candidates().is_empty(), "another line, other entries");
    }

    #[test]
    fn a_failed_completion_leaves_the_line_and_completes_again() {
        let calls = Recorder::default();
        let mut field = PathField::new("test");
        field.set("~/nowhere");
        field.complete(&calls);
        calls.fail(0, "no");
        field.poll();
        assert_eq!(field.text, "~/nowhere");
        assert!(field.completes());
    }
}
