//! The buttons, as shadcn/ui draws them: flat, 6 px radius, the label semibold. A size fixes the
//! height, the label's size and the padding, so that every button of a size is as high as the
//! others, whatever its label (a glyph from a fallback font, such as "…", doesn't make it higher):
//! 28 px with a 12 px label, 32 px or 36 px with a 13 px one. A field is 36 px, as a regular button.

use egui::{
    Color32, CornerRadius, FontId, Popup, Response, Sense, Stroke, StrokeKind, Ui, pos2, vec2,
};

use crate::{
    icons,
    theme::{self, Variant, c},
};

/// The room between an icon and the label.
const ICON_GAP: f32 = 6.0;
/// An icon's size beside a label.
const ICON: f32 = 14.0;

#[derive(Clone, Copy, Debug, PartialEq, Eq)]
pub enum Size {
    /// 28 px, a 12 px label: the title bar's.
    Compact,
    /// 32 px, a 13 px label: beside a list, in a toolbar.
    Small,
    /// 36 px, a 13 px label, as high as a field.
    Regular,
}

impl Size {
    pub const fn height(self) -> f32 {
        match self {
            Size::Compact => 28.0,
            Size::Small => 32.0,
            Size::Regular => 36.0,
        }
    }

    pub const fn text(self) -> f32 {
        match self {
            Size::Compact => 12.0,
            Size::Small | Size::Regular => 13.0,
        }
    }

    /// The padding at the label's left and right.
    pub const fn padding(self) -> f32 {
        match self {
            Size::Compact => 8.0,
            Size::Small => 12.0,
            Size::Regular => 16.0,
        }
    }

    fn font(self) -> FontId {
        FontId::new(self.text(), theme::semibold())
    }
}

/// A button with a label, and an icon before it if any.
#[must_use]
pub struct Button<'a> {
    label: &'a str,
    variant: Variant,
    size: Size,
    lead: Option<&'a str>,
    /// Opens a popup: a chevron before the label, pressed while the popup is open.
    popover: bool,
}

impl<'a> Button<'a> {
    pub fn new(label: &'a str) -> Self {
        Self {
            label,
            variant: Variant::Outline,
            size: Size::Regular,
            lead: None,
            popover: false,
        }
    }

    pub fn variant(mut self, variant: Variant) -> Self {
        self.variant = variant;
        self
    }

    pub fn size(mut self, size: Size) -> Self {
        self.size = size;
        self
    }

    /// An icon before the label.
    pub fn lead(mut self, glyph: &'a str) -> Self {
        self.lead = Some(glyph);
        self
    }

    /// The button of a popup, `egui::Popup::menu(&response)`'s: a chevron that turns as it opens.
    pub fn popover(mut self) -> Self {
        self.popover = true;
        self
    }

    /// The button's width: its label's, its icon's and its padding.
    pub fn width(&self, ui: &Ui) -> f32 {
        let label = ui
            .painter()
            .layout_no_wrap(self.label.to_owned(), self.size.font(), c().fg)
            .size()
            .x;
        let icon = if self.lead.is_some() || self.popover {
            ICON + ICON_GAP
        } else {
            0.0
        };
        label + icon + 2.0 * self.size.padding()
    }

    pub fn show(self, ui: &mut Ui) -> Response {
        let size = vec2(self.width(ui), self.size.height());
        let (rect, response) = ui.allocate_exact_size(size, Sense::click());
        let open =
            self.popover && Popup::is_id_open(ui.ctx(), Popup::default_response_id(&response));
        let enabled = ui.is_enabled();
        let look = Look::of(self.variant, response.hovered() && enabled, open);
        let alpha = if enabled { 1.0 } else { 0.5 };
        let painter = ui.painter();
        painter.rect(
            rect,
            CornerRadius::same(theme::RADIUS),
            look.fill.gamma_multiply(alpha),
            look.stroke
                .map_or(Stroke::NONE, |s| Stroke::new(1.0, s.gamma_multiply(alpha))),
            StrokeKind::Inside,
        );
        let fg = look.fg.gamma_multiply(alpha);
        let mut x = rect.left() + self.size.padding();
        let glyph = if self.popover {
            Some(if open {
                icons::CHEVRON_UP
            } else {
                icons::CHEVRON_DOWN
            })
        } else {
            self.lead
        };
        if let Some(glyph) = glyph {
            theme::paint_icon(
                painter,
                pos2(x + ICON / 2.0, rect.center().y),
                glyph,
                ICON,
                fg,
            );
            x += ICON + ICON_GAP;
        }
        let font = self.size.font();
        // Centred on the font's line, not the galley's, which a fallback glyph makes higher.
        let line = ui.fonts_mut(|f| f.row_height(&font));
        let galley = ui.painter().layout_no_wrap(self.label.to_owned(), font, fg);
        ui.painter().galley_with_override_text_color(
            pos2(x, rect.center().y - line / 2.0),
            galley,
            fg,
        );
        theme::focus_ring(ui, &response, theme::RADIUS);
        if enabled {
            response.on_hover_cursor(egui::CursorIcon::PointingHand)
        } else {
            response
        }
    }
}

/// A square button with an icon alone, as high as the buttons of its size.
#[must_use]
pub struct IconButton<'a> {
    glyph: &'a str,
    variant: Variant,
    size: Size,
    on: bool,
}

impl<'a> IconButton<'a> {
    pub fn new(glyph: &'a str) -> Self {
        Self {
            glyph,
            variant: Variant::Ghost,
            size: Size::Compact,
            on: false,
        }
    }

    pub fn variant(mut self, variant: Variant) -> Self {
        self.variant = variant;
        self
    }

    pub fn size(mut self, size: Size) -> Self {
        self.size = size;
        self
    }

    pub fn on(mut self, on: bool) -> Self {
        self.on = on;
        self
    }

    pub fn show(self, ui: &mut Ui) -> Response {
        let side = self.size.height();
        let (rect, response) = ui.allocate_exact_size(vec2(side, side), Sense::click());
        let enabled = ui.is_enabled();
        let hovered = response.hovered() && enabled;
        let look = Look::of(self.variant, hovered, self.on);
        ui.painter().rect(
            rect,
            CornerRadius::same(theme::RADIUS),
            look.fill,
            look.stroke.map_or(Stroke::NONE, |s| Stroke::new(1.0, s)),
            StrokeKind::Inside,
        );
        let color = if !enabled {
            c().faint_fg
        } else if self.on || hovered {
            c().fg
        } else {
            c().muted_fg
        };
        theme::paint_icon(ui.painter(), rect.center(), self.glyph, 15.0, color);
        theme::focus_ring(ui, &response, theme::RADIUS);
        if enabled {
            response.on_hover_cursor(egui::CursorIcon::PointingHand)
        } else {
            response
        }
    }
}

/// An item of a menu: its label across the menu's width, lit under the pointer.
pub fn menu_item(ui: &mut Ui, label: &str) -> Response {
    ui.add(
        egui::Button::new(theme::text(label, 13.0, c().fg, false))
            .frame(false)
            .min_size(vec2(ui.available_width(), 26.0)),
    )
}

/// How a variant looks, hovered or pressed.
struct Look {
    fill: Color32,
    fg: Color32,
    stroke: Option<Color32>,
}

impl Look {
    fn of(variant: Variant, hovered: bool, on: bool) -> Self {
        let lit = |base: Color32| {
            if on {
                c().accent
            } else if hovered {
                c().muted
            } else {
                base
            }
        };
        match variant {
            Variant::Primary => Look {
                fill: if hovered {
                    c().primary_hover
                } else {
                    c().primary
                },
                fg: c().primary_fg,
                stroke: None,
            },
            Variant::Outline => Look {
                fill: lit(Color32::TRANSPARENT),
                fg: c().fg,
                stroke: Some(c().input),
            },
            Variant::Ghost => Look {
                fill: lit(Color32::TRANSPARENT),
                fg: if hovered || on { c().fg } else { c().muted_fg },
                stroke: None,
            },
            Variant::Destructive => Look {
                fill: if hovered {
                    c().red_bg
                } else {
                    Color32::TRANSPARENT
                },
                fg: c().red,
                stroke: None,
            },
        }
    }
}

#[cfg(test)]
mod tests {
    use egui::{Pos2, RawInput, Rect};

    use super::*;
    use crate::theme::Theme;

    /// The rects of the buttons `add` draws, in order.
    fn drawn(add: impl Fn(&mut Ui) -> Vec<Response>) -> Vec<Rect> {
        let ctx = egui::Context::default();
        theme::apply(&ctx, Theme::ZincDark, true);
        let mut rects = Vec::new();
        let input = RawInput {
            screen_rect: Some(Rect::from_min_size(Pos2::ZERO, vec2(800.0, 600.0))),
            ..RawInput::default()
        };
        let mut output = ctx.run_ui(input, |ui| {
            rects = add(ui).into_iter().map(|r| r.rect).collect();
        });
        output.textures_delta.clear();
        rects
    }

    #[test]
    fn buttons_of_a_size_are_as_high_whatever_their_label() {
        for size in [Size::Compact, Size::Small, Size::Regular] {
            let rects = drawn(|ui| {
                vec![
                    Button::new("Export…").size(size).show(ui),
                    Button::new("Open document 388").size(size).show(ui),
                    Button::new("Search")
                        .size(size)
                        .variant(Variant::Ghost)
                        .show(ui),
                    Button::new("Fields").size(size).popover().show(ui),
                    Button::new("Back")
                        .size(size)
                        .lead(icons::ARROW_LEFT)
                        .show(ui),
                    IconButton::new(icons::X).size(size).show(ui),
                ]
            });
            for rect in rects {
                assert_eq!(rect.height(), size.height(), "{size:?}");
            }
        }
    }

    #[test]
    fn an_icon_takes_its_room_beside_the_label() {
        let rects = drawn(|ui| {
            vec![
                Button::new("Back").size(Size::Small).show(ui),
                Button::new("Back")
                    .size(Size::Small)
                    .lead(icons::ARROW_LEFT)
                    .show(ui),
            ]
        });
        assert_eq!(rects[1].width() - rects[0].width(), ICON + ICON_GAP);
    }
}
