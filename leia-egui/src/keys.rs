//! The keyboard hints: while Ctrl alone is held, key caps float over what a key reaches, and a pill
//! at the bottom says how to read them. They show after a short hold, so that Ctrl+C and the like
//! don't flash them; a key pressed before that keeps them away until Ctrl is let go.

use std::time::{Duration, Instant};

use egui::{
    Context, CornerRadius, Event, FontId, Id, LayerId, Order, Rect, Response, Stroke, StrokeKind,
    pos2, vec2,
};

use crate::theme;

const DELAY: Duration = Duration::from_millis(250);
const SHOWN: &str = "leia-hints";

#[derive(Default)]
pub struct Hints {
    since: Option<Instant>,
    spoiled: bool,
    /// Always shown (`--hints`, for screenshots).
    forced: bool,
}

impl Hints {
    pub fn new(forced: bool) -> Self {
        Hints {
            forced,
            ..Default::default()
        }
    }

    /// Decides, once a frame and before drawing, whether the hints show.
    pub fn update(&mut self, ctx: &Context) {
        // LEIA_EGUI_DEBUG_KEYS=1 prints what egui receives of the keys, to see whether the
        // platform reports a lone Ctrl at all.
        if std::env::var_os("LEIA_EGUI_DEBUG_KEYS").is_some() {
            // Read before `input`, which holds the context's lock.
            let focus = ctx.memory(|m| m.focused());
            ctx.input(|i| {
                for event in &i.events {
                    if matches!(event, Event::Key { .. } | Event::ModifiersChanged(_)) {
                        eprintln!(
                            "keys: {event:?} (modifiers now {:?}, focus {focus:?})",
                            i.modifiers
                        );
                    }
                }
            });
        }
        let (ctrl_only, pressed) = ctx.input(|i| {
            let m = i.modifiers;
            (
                m.ctrl && !m.shift && !m.alt && !m.mac_cmd,
                i.events
                    .iter()
                    .any(|e| matches!(e, Event::Key { pressed: true, key, .. } if !modifier(*key))),
            )
        });
        let shown = if ctrl_only {
            let since = *self.since.get_or_insert_with(Instant::now);
            let held = since.elapsed();
            if held < DELAY {
                self.spoiled |= pressed;
                if !self.spoiled {
                    ctx.request_repaint_after(DELAY - held);
                }
                false
            } else {
                !self.spoiled
            }
        } else {
            self.since = None;
            self.spoiled = false;
            false
        };
        ctx.data_mut(|d| d.insert_temp(Id::unique(SHOWN), shown || self.forced));
    }
}

/// A modifier key: egui reports these as key presses too, and holding Ctrl must not count as
/// pressing a key with it.
fn modifier(key: egui::Key) -> bool {
    use egui::Key as K;
    matches!(
        key,
        K::ShiftLeft
            | K::ShiftRight
            | K::ControlLeft
            | K::ControlRight
            | K::AltLeft
            | K::AltRight
            | K::SuperLeft
            | K::SuperRight
    )
}

/// Whether the hints show in this frame.
pub fn shown(ctx: &Context) -> bool {
    ctx.data(|d| d.get_temp::<bool>(Id::unique(SHOWN)))
        .unwrap_or(false)
}

fn painter(ctx: &Context) -> egui::Painter {
    ctx.layer_painter(LayerId::new(Order::Tooltip, Id::unique(SHOWN)))
}

/// A floating key cap at a widget's top-right corner, if the hints show. It never moves the
/// layout.
pub fn cap(response: &Response, key: &str) {
    cap_at(&response.ctx, response.rect, key);
}

pub fn cap_at(ctx: &Context, rect: Rect, key: &str) {
    if !shown(ctx) {
        return;
    }
    let painter = painter(ctx);
    let size = theme::kbd_size(&painter, key);
    let min = pos2(rect.right() - size.x + 6.0, rect.top() - 6.0);
    theme::paint_kbd(&painter, Rect::from_min_size(min, size), key, true);
}

/// The pill at the bottom of the window that says what the caps mean.
pub fn legend(ctx: &Context) {
    if !shown(ctx) {
        return;
    }
    let painter = painter(ctx);
    let tr = crate::words::tr(ctx);
    let ctrl_name = tr.keys("Ctrl");
    let text = tr.t_args(
        "gui-keys-legend",
        &[crate::i18n::Arg::text("ctrl", &ctrl_name)],
    );
    let galley = painter.layout_no_wrap(text, FontId::new(12.0, theme::semibold()), theme::c().fg);
    let ctrl = theme::kbd_size(&painter, &ctrl_name);
    let size = vec2(ctrl.x + 8.0 + galley.size().x + 24.0, 32.0);
    let screen = ctx.content_rect();
    let rect = Rect::from_center_size(
        pos2(screen.center().x, screen.bottom() - 24.0 - size.y / 2.0),
        size,
    );
    painter.rect(
        rect,
        CornerRadius::same(16),
        theme::c().card,
        Stroke::new(1.0, theme::c().border),
        StrokeKind::Inside,
    );
    let ctrl_rect = Rect::from_min_size(pos2(rect.left() + 12.0, rect.center().y - 9.0), ctrl);
    theme::paint_kbd(&painter, ctrl_rect, &ctrl_name, true);
    painter.galley(
        pos2(
            ctrl_rect.right() + 8.0,
            rect.center().y - galley.size().y / 2.0,
        ),
        galley,
        theme::c().fg,
    );
}

const FOCUS_VISIBLE: &str = "leia-focus-visible";
const REGIONS: &str = "leia-regions";

/// The regions F6 moves the focus between, in order.
#[derive(Clone, Copy, Debug, PartialEq, Eq)]
pub enum Region {
    Sidebar,
    TitleBar,
    Content,
}

impl Region {
    const ALL: [Region; 3] = [Region::Sidebar, Region::TitleBar, Region::Content];
}

/// The focus stops of each region: those of the last frame, and those of this one so far.
#[derive(Clone, Default)]
struct Regions {
    current: Option<Region>,
    now: Vec<(Region, Id)>,
    last: Vec<(Region, Id)>,
}

fn regions<R>(ctx: &Context, f: impl FnOnce(&mut Regions) -> R) -> R {
    ctx.data_mut(|d| f(d.get_temp_mut_or_default::<Regions>(Id::unique(REGIONS))))
}

/// The region what is drawn next belongs to.
pub fn region(ctx: &Context, region: Region) {
    regions(ctx, |r| r.current = Some(region));
}

/// Notes a focus stop, for F6 to find the first of its region.
pub fn focusable(ctx: &Context, id: Id) {
    regions(ctx, |r| {
        if let Some(region) = r.current {
            r.now.push((region, id));
        }
    });
}

/// At the start of a frame: F6 and Shift+F6 move the focus to the first stop of the next or the
/// previous region, by the stops of the last frame; and the keyboard or the pointer decides
/// whether the focus shows.
pub fn begin_frame(ctx: &Context) {
    let (keyboard, pointer, f6, back) = ctx.input(|i| {
        let keyboard = i.events.iter().any(|e| {
            matches!(
                e,
                Event::Key {
                    pressed: true,
                    key: egui::Key::Tab
                        | egui::Key::ArrowUp
                        | egui::Key::ArrowDown
                        | egui::Key::ArrowLeft
                        | egui::Key::ArrowRight
                        | egui::Key::F6,
                    ..
                }
            )
        });
        (
            keyboard,
            i.pointer.any_pressed(),
            i.key_pressed(egui::Key::F6),
            i.modifiers.shift,
        )
    });
    if keyboard || pointer {
        ctx.data_mut(|d| d.insert_temp(Id::unique(FOCUS_VISIBLE), keyboard));
    }
    // Read before `regions`, which holds the context's lock.
    let focused = ctx.memory(|m| m.focused());
    let target = regions(ctx, |r| {
        r.last = std::mem::take(&mut r.now);
        r.current = None;
        if !f6 {
            return None;
        }
        let at = focused
            .and_then(|id| r.last.iter().find(|(_, i)| *i == id))
            .map_or(Region::Content, |(region, _)| *region);
        let index = Region::ALL.iter().position(|x| *x == at).unwrap_or(0);
        let n = Region::ALL.len();
        (1..=n)
            .map(|step| {
                let i = if back {
                    (index + n * 2 - step) % n
                } else {
                    (index + step) % n
                };
                Region::ALL[i]
            })
            .find_map(|region| r.last.iter().find(|(x, _)| *x == region).map(|(_, id)| *id))
    });
    if let Some(id) = target {
        ctx.memory_mut(|m| m.request_focus(id));
    }
}

/// Consumes a press of `key` with exactly the Shift and Alt of `modifiers`: egui's `consume_key`
/// takes Ctrl+Shift+D for Ctrl+D, which would leave a screen's Ctrl+Shift+D to a place's Ctrl+D.
pub fn consume_exact(ctx: &Context, modifiers: egui::Modifiers, key: egui::Key) -> bool {
    ctx.input_mut(|i| {
        let mut consumed = false;
        i.events.retain(|event| {
            let hit = !consumed
                && matches!(
                    event,
                    egui::Event::Key { key: k, pressed: true, modifiers: m, .. }
                        if *k == key
                            && m.shift == modifiers.shift
                            && m.alt == modifiers.alt
                            && m.matches_logically(modifiers)
                );
            consumed |= hit;
            !hit
        });
        consumed
    })
}

/// Whether a text field has the focus: its keys are the text's, not the screen's.
pub fn typing(ctx: &Context) -> bool {
    ctx.memory(|m| m.focused())
        .is_some_and(|id| egui::TextEdit::load_state(ctx, id).is_some())
}

/// Shows the focus as if it came from the keyboard, for a focus the app moves itself.
pub fn show_focus(ctx: &Context) {
    ctx.data_mut(|d| d.insert_temp(Id::unique(FOCUS_VISIBLE), true));
}

/// Whether the focus came from the keyboard, as `:focus-visible` has it.
pub fn focus_visible(ctx: &Context) -> bool {
    ctx.data(|d| d.get_temp::<bool>(Id::unique(FOCUS_VISIBLE)))
        .unwrap_or(false)
}

#[cfg(test)]
mod tests {
    use egui::{Event, Key, Modifiers, RawInput};

    use super::consume_exact;

    /// What `consume_exact` answers in a frame where `modifiers` + D is pressed.
    fn pressed(modifiers: Modifiers, pattern: Modifiers) -> bool {
        let ctx = egui::Context::default();
        let input = RawInput {
            events: vec![Event::Key {
                key: Key::D,
                physical_key: None,
                pressed: true,
                repeat: false,
                modifiers,
            }],
            ..RawInput::default()
        };
        let mut consumed = false;
        let mut output = ctx.run_ui(input, |ui| {
            consumed = consume_exact(ui.ctx(), pattern, Key::D)
        });
        // Nothing paints here.
        output.textures_delta.clear();
        consumed
    }

    #[test]
    fn a_shortcut_takes_only_its_own_shift() {
        let shift = Modifiers::CTRL | Modifiers::SHIFT;
        assert!(pressed(Modifiers::CTRL, Modifiers::CTRL));
        assert!(
            !pressed(shift, Modifiers::CTRL),
            "the analysis' Ctrl+Shift+D isn't the runtimes' Ctrl+D"
        );
        assert!(pressed(shift, shift));
        assert!(!pressed(Modifiers::CTRL, shift));
    }
}
