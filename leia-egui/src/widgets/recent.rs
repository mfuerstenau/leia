//! A list of recent entries as a button with a menu: the entries, each with a trash can that
//! forgets it alone, then, below a rule, Clear all. The open window's recent paths and Remote's
//! recent hosts.

use egui::{Frame, Margin, Popup, PopupCloseBehavior, RectAlign, Stroke, Ui};

use crate::{
    theme::{self, c},
    widgets::button::{Button, IconButton, MenuItem, Side, Size},
};

/// How wide the menu is at most; an entry longer than that ends in `…`.
const MENU: f32 = 420.0;

/// An entry's trash can, square, as high as the entry.
const TRASH: f32 = Size::Compact.height();

/// The gap between an entry and its trash can.
const TRASH_GAP: f32 = 2.0;

/// What was chosen in the menu.
#[derive(Clone, Copy, Debug, PartialEq, Eq)]
pub enum Picked {
    /// The entry at this index.
    Entry(usize),
    /// The trash can of the entry at this index: forget it alone. The menu stays open.
    Forget(usize),
    /// Clear all, below the entries.
    Clear,
}

/// The width the button took when last drawn, with the gap before it, for the field beside it
/// to leave free: 0 before it was drawn once.
pub fn width(ui: &Ui, id_salt: &str) -> f32 {
    ui.ctx()
        .data(|d| d.get_temp::<f32>(id(id_salt)))
        .map_or(0.0, |w| w + GAP)
}

/// The gap between the field and the button.
pub const GAP: f32 = 8.0;

fn id(id_salt: &str) -> egui::Id {
    egui::Id::unique(("leia-recent", id_salt))
}

/// The words of the menu: the button's label, Clear all, and the tips of Clear all and of an
/// entry's trash can.
#[derive(Clone, Copy)]
pub struct Words<'a> {
    pub label: &'a str,
    pub clear: &'a str,
    pub clear_tip: &'a str,
    pub forget_tip: &'a str,
}

/// The button with its menu of `entries`, each with its trash can, and Clear all below them;
/// answers what was chosen.
pub fn recent(ui: &mut Ui, id_salt: &str, entries: &[String], words: Words<'_>) -> Option<Picked> {
    show(ui, id_salt, entries, words).0
}

/// The same, with the button's response, whose popup a test finds.
fn show(
    ui: &mut Ui,
    id_salt: &str,
    entries: &[String],
    words: Words<'_>,
) -> (Option<Picked>, egui::Response) {
    let response = Button::new(words.label)
        .size(Size::Regular)
        .lead(crate::icons::HISTORY)
        .chevron(Side::Trail)
        .show(ui);
    let width = response.rect.width();
    let known: Option<f32> = ui.ctx().data(|d| d.get_temp(id(id_salt)));
    if known.is_none_or(|known| (known - width).abs() > 0.5) {
        ui.ctx().data_mut(|d| d.insert_temp(id(id_salt), width));
        ui.ctx()
            .request_discard("the recent button changed its width"); // not words: a reason
    }
    let frame = Frame::new()
        .fill(c().card)
        .stroke(Stroke::new(1.0, c().border))
        .corner_radius(8)
        .inner_margin(Margin::same(6))
        .shadow(ui.visuals().popup_shadow);
    let mut picked = None;
    Popup::from_toggle_button_response(&response)
        .close_behavior(PopupCloseBehavior::CloseOnClickOutside)
        .align(RectAlign::BOTTOM_END)
        .gap(6.0)
        .frame(frame)
        .show(|ui| {
            let width = menu_width(ui, entries, words.clear);
            ui.set_width(width);
            ui.spacing_mut().item_spacing.y = 2.0;
            for (i, entry) in entries.iter().enumerate() {
                ui.horizontal(|ui| {
                    ui.spacing_mut().item_spacing.x = TRASH_GAP;
                    let item = ui
                        .allocate_ui_with_layout(
                            egui::vec2(width - TRASH - TRASH_GAP, Size::Compact.height()),
                            egui::Layout::top_down(egui::Align::Min),
                            |ui| MenuItem::new(entry).show(ui).on_hover_text(entry),
                        )
                        .inner;
                    if item.clicked() {
                        picked = Some(Picked::Entry(i));
                    }
                    if IconButton::new(crate::icons::TRASH)
                        .glyph_size(14.0)
                        .show(ui)
                        .on_hover_text(words.forget_tip)
                        .clicked()
                    {
                        picked = Some(Picked::Forget(i));
                    }
                });
            }
            ui.add_space(2.0);
            theme::rule(ui);
            ui.add_space(2.0);
            if MenuItem::new(words.clear)
                .show(ui)
                .on_hover_text(words.clear_tip)
                .clicked()
            {
                picked = Some(Picked::Clear);
            }
        });
    if matches!(picked, Some(Picked::Entry(_) | Picked::Clear)) {
        Popup::close_all(ui.ctx());
    }
    (picked, response)
}

/// As wide as the longest entry, between the button's width and [`MENU`].
fn menu_width(ui: &Ui, entries: &[String], clear: &str) -> f32 {
    let font = egui::FontId::proportional(13.0);
    let widest = entries
        .iter()
        .map(String::as_str)
        .chain([clear])
        .map(|text| {
            ui.fonts_mut(|f| f.layout_no_wrap(text.to_owned(), font.clone(), c().fg))
                .size()
                .x
        })
        .fold(0.0, f32::max);
    // The item's padding at both ends, and the trash can beside it.
    (widest + 16.0 + TRASH + TRASH_GAP).clamp(200.0, MENU)
}

#[cfg(test)]
mod tests {
    use egui::{Event, Modifiers, PointerButton, Pos2, RawInput, Rect, vec2};

    use super::*;
    use crate::theme::Theme;

    /// The menu driven through egui's input: each frame's events, what it picked, the button's
    /// rect and the menu's, once open.
    struct Harness {
        ctx: egui::Context,
        entries: Vec<String>,
        button: Rect,
        menu: Option<Rect>,
    }

    impl Harness {
        fn new(entries: &[&str]) -> Self {
            let ctx = egui::Context::default();
            theme::apply(&ctx, Theme::ZincDark, true);
            Self {
                ctx,
                entries: entries.iter().map(|e| (*e).to_owned()).collect(),
                button: Rect::NOTHING,
                menu: None,
            }
        }

        fn frame(&mut self, events: Vec<Event>) -> Option<Picked> {
            let input = RawInput {
                screen_rect: Some(Rect::from_min_size(Pos2::ZERO, vec2(800.0, 600.0))),
                events,
                ..RawInput::default()
            };
            let mut picked = None;
            let mut popup = None;
            let ctx = self.ctx.clone();
            let mut output = ctx.run_ui(input, |ui| {
                ui.add_space(20.0);
                ui.horizontal(|ui| {
                    ui.add_space(500.0);
                    let words = Words {
                        label: "Recent",
                        clear: "Clear all",
                        clear_tip: "Forget them",
                        forget_tip: "Forget it",
                    };
                    let (p, response) = show(ui, "t", &self.entries, words);
                    picked = p;
                    self.button = response.rect;
                    popup = Some(Popup::default_response_id(&response));
                });
            });
            output.textures_delta.clear();
            self.menu = popup
                .filter(|id| Popup::is_id_open(&self.ctx, *id))
                .and_then(|id| self.ctx.memory(|m| m.area_rect(id)));
            picked
        }

        /// Clicks at `at` over two frames, the press and the release; answers what was picked.
        fn click(&mut self, at: Pos2) -> Option<Picked> {
            let press = |pressed| Event::PointerButton {
                pos: at,
                button: PointerButton::Primary,
                pressed,
                modifiers: Modifiers::NONE,
            };
            self.frame(vec![Event::PointerMoved(at), press(true)]);
            let picked = self.frame(vec![press(false)]);
            // The popup opens or closes in the frame after the click.
            self.frame(vec![]).or(picked)
        }

        /// The menu, open.
        fn open(&mut self) -> Rect {
            self.frame(vec![]);
            self.frame(vec![]);
            assert_eq!(self.click(self.button.center()), None);
            self.menu.expect("the menu opens")
        }
    }

    /// An item's centre: the `i`th from the top, or from the bottom when negative.
    fn item(menu: Rect, i: i32) -> Pos2 {
        let half = Size::Compact.height() / 2.0;
        let step = Size::Compact.height() + 2.0;
        let y = if i >= 0 {
            menu.top() + 6.0 + half + step * i as f32
        } else {
            menu.bottom() - 6.0 - half - step * (-i - 1) as f32
        };
        egui::pos2(menu.left() + 40.0, y)
    }

    /// The trash can of the `i`th entry.
    fn trash(menu: Rect, i: i32) -> Pos2 {
        let at = item(menu, i);
        egui::pos2(menu.right() - 6.0 - TRASH / 2.0, at.y)
    }

    #[test]
    fn an_entry_chosen_is_answered_and_closes_the_menu() {
        let mut h = Harness::new(&["~/indexes/a", "~/indexes/b"]);
        let menu = h.open();
        assert!(menu.top() > h.button.bottom(), "below the button");
        assert_eq!(h.click(item(menu, 1)), Some(Picked::Entry(1)));
        assert_eq!(h.menu, None);
    }

    #[test]
    fn a_trash_can_forgets_its_entry_and_leaves_the_menu_open() {
        let mut h = Harness::new(&["db1", "db2", "db3"]);
        let menu = h.open();
        assert_eq!(h.click(trash(menu, 2)), Some(Picked::Forget(2)));
        assert!(h.menu.is_some(), "still open");
        assert_eq!(h.click(trash(menu, 0)), Some(Picked::Forget(0)));
    }

    #[test]
    fn clear_is_the_last_item_below_a_rule() {
        let mut h = Harness::new(&["db1", "db2", "db3"]);
        let menu = h.open();
        // Three entries, the rule with its space, Clear.
        let entries = 3.0 * (Size::Compact.height() + 2.0);
        let rule = 2.0 + 1.0 + 2.0 + 2.0 * 2.0;
        assert!(
            (menu.height() - 12.0 - entries - rule - Size::Compact.height()).abs() < 1.0,
            "{menu:?}"
        );
        assert_eq!(h.click(item(menu, -1)), Some(Picked::Clear));
        assert_eq!(h.menu, None);
    }

    #[test]
    fn the_field_beside_leaves_the_button_s_width_once_drawn() {
        let mut h = Harness::new(&["a"]);
        let measured = |h: &Harness| {
            let mut found = 0.0;
            let mut output = h
                .ctx
                .clone()
                .run_ui(RawInput::default(), |ui| found = width(ui, "t"));
            output.textures_delta.clear();
            found
        };
        assert_eq!(measured(&h), 0.0);
        h.frame(vec![]);
        let after = measured(&h);
        assert!((after - h.button.width() - GAP).abs() < 0.5, "{after}");
    }
}
