//! What the user chose of the look, kept between runs: the theme, the zoom and reduced motion, as
//! `key = value` lines in `$XDG_CONFIG_HOME/leia-egui/settings` (else `~/.config/leia-egui/settings`).
//! A flag on the command line beats the file.

use std::path::PathBuf;

use crate::theme::Theme;

pub const MIN_ZOOM: f32 = 0.75;
pub const MAX_ZOOM: f32 = 2.0;

#[derive(Clone, Debug, PartialEq)]
pub struct Settings {
    pub theme: Theme,
    pub zoom: f32,
    /// Reduced motion as the user chose it; `None` follows the desktop's setting.
    pub reduced_motion: Option<bool>,
}

impl Default for Settings {
    fn default() -> Self {
        Settings {
            theme: Theme::ZincDark,
            zoom: 1.0,
            reduced_motion: None,
        }
    }
}

impl Settings {
    /// Reads the lines it knows; anything else, or a value it can't read, keeps the default.
    pub fn parse(text: &str) -> Settings {
        let mut settings = Settings::default();
        for line in text.lines() {
            let Some((key, value)) = line.split_once('=') else {
                continue;
            };
            let value = value.trim();
            match key.trim() {
                "theme" => {
                    if let Some(theme) = Theme::from_slug(value) {
                        settings.theme = theme;
                    }
                }
                "zoom" => {
                    if let Ok(zoom) = value.parse::<f32>() {
                        settings.zoom = clamp_zoom(zoom);
                    }
                }
                "reduced-motion" => settings.reduced_motion = value.parse().ok(),
                _ => {}
            }
        }
        settings
    }

    pub fn render(&self) -> String {
        let mut text = format!("theme = {}\nzoom = {}\n", self.theme.slug(), self.zoom); // not words: the file's lines
        if let Some(reduced) = self.reduced_motion {
            text.push_str(&format!("reduced-motion = {reduced}\n")); // not words: the file's line
        }
        text
    }

    pub fn load() -> Settings {
        path()
            .and_then(|p| std::fs::read_to_string(p).ok())
            .map(|text| Settings::parse(&text))
            .unwrap_or_default()
    }

    /// Writes the file; a failure is only reported, the app goes on.
    pub fn save(&self) {
        let Some(path) = path() else { return };
        let written = path
            .parent()
            .map_or(Ok(()), std::fs::create_dir_all)
            .and_then(|()| std::fs::write(&path, self.render()));
        if let Err(e) = written {
            eprintln!("can't save {}: {e}", path.display());
        }
    }

    /// Whether motion is reduced: the user's choice, else the desktop's.
    pub fn reduced(&self) -> bool {
        self.reduced_motion.unwrap_or_else(desktop_reduces_motion)
    }
}

pub fn clamp_zoom(zoom: f32) -> f32 {
    if zoom.is_finite() {
        zoom.clamp(MIN_ZOOM, MAX_ZOOM)
    } else {
        1.0
    }
}

fn path() -> Option<PathBuf> {
    let config = std::env::var_os("XDG_CONFIG_HOME")
        .filter(|v| !v.is_empty())
        .map(PathBuf::from)
        .or_else(|| std::env::var_os("HOME").map(|h| PathBuf::from(h).join(".config")))?;
    Some(config.join("leia-egui").join("settings")) // not words: a file name
}

/// GNOME's "enable-animations", where `gsettings` is there; read once.
fn desktop_reduces_motion() -> bool {
    static REDUCES: std::sync::OnceLock<bool> = std::sync::OnceLock::new();
    *REDUCES.get_or_init(|| {
        std::process::Command::new("gsettings") // not words: a command
            .args(["get", "org.gnome.desktop.interface", "enable-animations"]) // not words: its arguments
            .stderr(std::process::Stdio::null())
            .output()
            .ok()
            .filter(|o| o.status.success())
            .is_some_and(|o| String::from_utf8_lossy(&o.stdout).trim() == "false") // not words: its answer
    })
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn reads_what_it_writes() {
        let settings = Settings {
            theme: Theme::Nord,
            zoom: 1.5,
            reduced_motion: Some(true),
        };
        assert_eq!(Settings::parse(&settings.render()), settings);
    }

    #[test]
    fn keeps_the_defaults_for_what_it_cant_read() {
        let settings = Settings::parse("theme = solarized\nzoom = lots\ncolour = red\nnoise\n");
        assert_eq!(settings, Settings::default());
    }

    #[test]
    fn clamps_the_zoom() {
        assert_eq!(Settings::parse("zoom = 9").zoom, MAX_ZOOM);
        assert_eq!(Settings::parse("zoom = 0.1").zoom, MIN_ZOOM);
        assert_eq!(clamp_zoom(f32::NAN), 1.0);
    }

    #[test]
    fn the_themes_cycle() {
        let mut theme = Theme::ZincDark;
        for _ in 0..Theme::ALL.len() {
            theme = theme.next();
        }
        assert_eq!(theme, Theme::ZincDark);
        for theme in Theme::ALL {
            assert_eq!(Theme::from_slug(theme.slug()), Some(theme));
        }
    }
}
