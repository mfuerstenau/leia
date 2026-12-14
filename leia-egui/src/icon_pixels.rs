//! leia's mark as pixels: a rounded square with an "l", in the light theme's colours, as the
//! sidebar draws it (`shell::brand`). Two shapes, rasterized with their edges smoothed, so that no
//! image or font is needed. The standard library alone: `build.rs` draws the exe's icon with it too.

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

/// The mark, RGBA, `side` pixels square, row by row.
pub fn rgba(side: u32) -> Vec<u8> {
    let scale = side as f32 / MARK;
    let half = side as f32 / 2.0;
    let square = RoundRect {
        half: (half, half),
        radius: RADIUS * scale,
    };
    let stem = RoundRect {
        half: (STEM.0 * scale / 2.0, STEM.1 * scale / 2.0),
        radius: 0.25 * scale,
    };
    let mut rgba = Vec::with_capacity((side * side * 4) as usize);
    for y in 0..side {
        for x in 0..side {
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
    rgba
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

    fn pixel(rgba: &[u8], side: u32, x: u32, y: u32) -> [u8; 4] {
        let i = ((y * side + x) * 4) as usize;
        [rgba[i], rgba[i + 1], rgba[i + 2], rgba[i + 3]]
    }

    #[test]
    fn a_small_mark_keeps_its_corners_and_its_l() {
        let side = 16;
        let rgba = rgba(side);
        assert_eq!(rgba.len(), (side * side * 4) as usize);
        assert_eq!(pixel(&rgba, side, 0, 0)[3], 0);
        assert_eq!(pixel(&rgba, side, side - 1, side - 1)[3], 0);
        // The "l" is lighter than the square beside it.
        let middle = pixel(&rgba, side, side / 2, side / 2);
        let beside = pixel(&rgba, side, side / 4, side / 2);
        assert!(middle[0] > beside[0], "{middle:?} beside {beside:?}");
        assert_eq!(beside, [0x18, 0x18, 0x1b, 255]);
    }
}
