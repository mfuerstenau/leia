//! How the pointer's clicks are told apart, as the desktop tells them (issue #4): egui counts two
//! clicks as a double click within 0.3 s, where Windows takes 0.5 s and GNOME 0.4 s by default, so
//! that a double click at the desktop's pace, such as on a folder of the path browser, was two
//! single clicks.

use std::sync::OnceLock;

/// The time between a double click's clicks off Windows and GNOME, in seconds: Windows' default.
const DEFAULT: f64 = 0.5;
/// The shortest and the longest time taken from the desktop, in seconds.
const SHORTEST: f64 = 0.2;
const LONGEST: f64 = 1.0;

/// Takes the desktop's double click time, once, as the app starts.
pub fn apply(ctx: &egui::Context) {
    apply_double_click(ctx, double_click_delay());
}

/// Takes `seconds` as the longest time between a double click's clicks.
pub fn apply_double_click(ctx: &egui::Context, seconds: f64) {
    ctx.options_mut(|o| o.input_options.max_double_click_delay = seconds);
}

/// The desktop's double click time, in seconds, within reason; read once.
pub fn double_click_delay() -> f64 {
    static DELAY: OnceLock<f64> = OnceLock::new();
    *DELAY.get_or_init(|| clamp(desktop_millis().map_or(DEFAULT, |ms| ms as f64 / 1000.0)))
}

fn clamp(seconds: f64) -> f64 {
    seconds.clamp(SHORTEST, LONGEST)
}

/// Windows' double click time, in milliseconds.
#[cfg(windows)]
fn desktop_millis() -> Option<u32> {
    #[link(name = "user32")]
    #[rustfmt::skip]
    unsafe extern "system" { // not words: the ABI
        fn GetDoubleClickTime() -> u32;
    }
    // SAFETY: GetDoubleClickTime takes nothing and reads a setting.
    Some(unsafe { GetDoubleClickTime() }).filter(|&ms| ms > 0)
}

/// GNOME's double click time, in milliseconds, where `gsettings` is there.
#[cfg(not(windows))]
fn desktop_millis() -> Option<u32> {
    let output = std::process::Command::new("gsettings") // not words: a command
        .args(["get", "org.gnome.desktop.peripherals.mouse", "double-click"]) // not words: its arguments
        .stderr(std::process::Stdio::null())
        .output()
        .ok()
        .filter(|o| o.status.success())?;
    gsettings_millis(&String::from_utf8_lossy(&output.stdout))
}

/// The milliseconds of `gsettings get`'s answer, such as `400` or `int32 400`.
#[cfg_attr(windows, allow(dead_code))]
fn gsettings_millis(answer: &str) -> Option<u32> {
    answer
        .split_whitespace()
        .last()?
        .parse()
        .ok()
        .filter(|&ms| ms > 0)
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn gsettings_answers_its_milliseconds_with_or_without_their_type() {
        assert_eq!(gsettings_millis("400\n"), Some(400));
        assert_eq!(gsettings_millis("int32 450\n"), Some(450));
        assert_eq!(gsettings_millis("0"), None);
        assert_eq!(gsettings_millis(""), None);
        assert_eq!(gsettings_millis("No such key"), None);
    }

    #[test]
    fn the_desktops_time_is_taken_within_reason() {
        assert_eq!(clamp(0.05), SHORTEST);
        assert_eq!(clamp(0.4), 0.4);
        assert_eq!(clamp(5.0), LONGEST);
        let delay = double_click_delay();
        assert!((SHORTEST..=LONGEST).contains(&delay));
    }

    #[test]
    fn applying_sets_eguis_input_option() {
        let ctx = egui::Context::default();
        apply_double_click(&ctx, 0.45);
        assert_eq!(
            ctx.options(|o| o.input_options.max_double_click_delay),
            0.45
        );
    }
}
