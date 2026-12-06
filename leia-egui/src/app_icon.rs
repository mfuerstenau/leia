//! leia's icon, for its window and so for the dialogs that it parents, such as the file picker:
//! the sidebar's mark (`shell::brand`), a rounded square with an "l", in the light theme's colours.
//! Two shapes, rasterized here with their edges smoothed, so that no image or font is needed.

/// The icon's side, in pixels.
pub const SIDE: u32 = 256;

/// The mark's square, as the light theme's primary colour, and the "l", as its foreground.
const SQUARE: [u8; 3] = [0x18, 0x18, 0x1b];
const LETTER: [u8; 3] = [0xfa, 0xfa, 0xfa];

/// The mark is 24 px with a 6 px radius in the sidebar; the "l" is Inter SemiBold's at 14 px, a
/// stem about 2 px wide and 10 px high, centred.
const MARK: f32 = 24.0;
const RADIUS: f32 = 6.0;
const STEM: (f32, f32) = (2.1, 10.4);

/// Samples per pixel along each axis, for the edges.
const SAMPLES: u32 = 4;

/// The icon, RGBA, `SIDE` pixels square.
pub fn app_icon() -> egui::IconData {
    let scale = SIDE as f32 / MARK;
    let half = SIDE as f32 / 2.0;
    let square = RoundRect {
        half: (half, half),
        radius: RADIUS * scale,
    };
    let stem = RoundRect {
        half: (STEM.0 * scale / 2.0, STEM.1 * scale / 2.0),
        radius: 0.25 * scale,
    };
    let mut rgba = Vec::with_capacity((SIDE * SIDE * 4) as usize);
    for y in 0..SIDE {
        for x in 0..SIDE {
            let (mut inside, mut letter) = (0u32, 0u32);
            for sy in 0..SAMPLES {
                for sx in 0..SAMPLES {
                    let px = x as f32 + (sx as f32 + 0.5) / SAMPLES as f32 - half;
                    let py = y as f32 + (sy as f32 + 0.5) / SAMPLES as f32 - half;
                    if square.contains(px, py) {
                        inside += 1;
                        if stem.contains(px, py) {
                            letter += 1;
                        }
                    }
                }
            }
            let all = SAMPLES * SAMPLES;
            // The letter's share of the square, mixed over the square's colour.
            let t = if inside == 0 {
                0.0
            } else {
                letter as f32 / inside as f32
            };
            for c in 0..3 {
                let mixed = f32::from(SQUARE[c]) * (1.0 - t) + f32::from(LETTER[c]) * t;
                rgba.push(mixed.round() as u8);
            }
            rgba.push((255 * inside / all) as u8);
        }
    }
    egui::IconData {
        rgba,
        width: SIDE,
        height: SIDE,
    }
}

/// A rectangle centred on the origin, `half` its half extents, its corners rounded by `radius`.
struct RoundRect {
    half: (f32, f32),
    radius: f32,
}

impl RoundRect {
    fn contains(&self, x: f32, y: f32) -> bool {
        let r = self.radius.min(self.half.0).min(self.half.1);
        let dx = (x.abs() - (self.half.0 - r)).max(0.0);
        let dy = (y.abs() - (self.half.1 - r)).max(0.0);
        x.abs() <= self.half.0 && y.abs() <= self.half.1 && dx * dx + dy * dy <= r * r
    }
}

#[cfg(test)]
mod tests {
    use super::*;

    fn pixel(icon: &egui::IconData, x: u32, y: u32) -> [u8; 4] {
        let i = ((y * icon.width + x) * 4) as usize;
        [
            icon.rgba[i],
            icon.rgba[i + 1],
            icon.rgba[i + 2],
            icon.rgba[i + 3],
        ]
    }

    #[test]
    fn the_icon_is_the_marks_square_with_its_l() {
        let icon = app_icon();
        assert_eq!((icon.width, icon.height), (SIDE, SIDE));
        assert_eq!(icon.rgba.len(), (SIDE * SIDE * 4) as usize);
        // The corners are outside the rounding; the middle is the "l"; beside it, the square.
        assert_eq!(pixel(&icon, 0, 0)[3], 0);
        assert_eq!(pixel(&icon, SIDE - 1, SIDE - 1)[3], 0);
        assert_eq!(pixel(&icon, SIDE / 2, SIDE / 2), [0xfa, 0xfa, 0xfa, 255]);
        assert_eq!(pixel(&icon, SIDE / 4, SIDE / 2), [0x18, 0x18, 0x1b, 255]);
        // An edge of the rounding is partly covered.
        let edge = (0..SIDE).map(|x| pixel(&icon, x, 4)[3]);
        assert!(edge.clone().any(|a| a > 0 && a < 255));
    }
}
