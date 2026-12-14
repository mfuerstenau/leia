//! leia's icon, for its window: the sidebar's mark, which `icon_pixels` draws. The exe's icon on
//! Windows is the same drawing, which `build.rs` links in.

use crate::icon_pixels;

/// The icon's side, in pixels.
pub const SIDE: u32 = 256;

/// The icon, RGBA, `SIDE` pixels square.
pub fn app_icon() -> egui::IconData {
    egui::IconData {
        rgba: icon_pixels::rgba(SIDE),
        width: SIDE,
        height: SIDE,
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
