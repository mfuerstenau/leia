//! What the user chose of the look, kept between runs: the theme, the zoom, reduced motion, the
//! renderer and the file dialog (leia's ADR 0168), as `key = value` lines in `$XDG_CONFIG_HOME/leia-egui/settings` (else
//! `~/.config/leia-egui/settings`, on Windows `%APPDATA%\leia-egui\settings`),
//! and the hosts connected to last (ADR 0157), a `remote = <destination>\t<command>\t<key>` line
//! each, the key file empty for none.
//! A flag on the command line beats the file.

use std::path::PathBuf;

use crate::{renderer, widgets::picker::FileDialog};
use leia_widgets::theme::Theme;

pub const MIN_ZOOM: f32 = 0.75;
pub const MAX_ZOOM: f32 = 2.0;
/// How many hosts connected to the settings keep.
pub const RECENT_REMOTES: usize = 8;

/// A host connected to: the destination, the command run there, and the key file, if one.
#[derive(Clone, Debug, PartialEq, Eq)]
pub struct RecentRemote {
    pub destination: String,
    pub command: String,
    pub key: String,
}

#[derive(Clone, Debug, PartialEq)]
pub struct Settings {
    pub theme: Theme,
    pub zoom: f32,
    /// Reduced motion as the user chose it; `None` follows the desktop's setting.
    pub reduced_motion: Option<bool>,
    /// The renderer preferred from the next start.
    pub renderer: renderer::Choice,
    /// The dialog a path field opens where it lists this computer.
    pub file_dialog: FileDialog,
    /// The hosts connected to, the last first.
    pub remotes: Vec<RecentRemote>,
}

impl Default for Settings {
    fn default() -> Self {
        Settings {
            theme: Theme::ZincDark,
            zoom: 1.0,
            reduced_motion: None,
            renderer: renderer::Choice::Auto,
            file_dialog: FileDialog::System,
            remotes: Vec::new(),
        }
    }
}

impl Settings {
    /// Reads the lines it knows; anything else, or a value it can't read, keeps the default.
    pub fn parse(text: &str) -> Settings {
        let mut settings = Settings::default();
        for line in text.lines() {
            let Some((key, raw)) = line.split_once('=') else {
                continue;
            };
            let value = raw.trim();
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
                "renderer" => {
                    if let Some(choice) = renderer::Choice::from_slug(value) {
                        settings.renderer = choice;
                    }
                }
                "file-dialog" => {
                    if let Some(dialog) = FileDialog::from_slug(value) {
                        settings.file_dialog = dialog;
                    }
                }
                "remote" => {
                    let (destination, rest) = raw.split_once('\t').unwrap_or((raw, ""));
                    let (command, key) = rest.split_once('\t').unwrap_or((rest, ""));
                    let destination = destination.trim();
                    if !destination.is_empty()
                        && settings.remotes.len() < RECENT_REMOTES
                        && !settings
                            .remotes
                            .iter()
                            .any(|r| r.destination == destination)
                    {
                        settings.remotes.push(RecentRemote {
                            destination: destination.to_owned(),
                            command: command.trim().to_owned(),
                            key: key.trim().to_owned(),
                        });
                    }
                }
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
        if self.renderer != renderer::Choice::Auto {
            text.push_str(&format!("renderer = {}\n", self.renderer.slug())); // not words: the file's line
        }
        if self.file_dialog != FileDialog::System {
            text.push_str(&format!("file-dialog = {}\n", self.file_dialog.slug())); // not words: the file's line
        }
        for remote in &self.remotes {
            text.push_str(&format!(
                "remote = {}\t{}\t{}\n", // not words: the file's line
                remote.destination, remote.command, remote.key
            ));
        }
        text
    }

    /// A host connected to, now the first of the recent ones.
    pub fn add_remote(&mut self, destination: &str, command: &str, key: &str) {
        self.remotes.retain(|r| r.destination != destination);
        self.remotes.insert(
            0,
            RecentRemote {
                destination: destination.to_owned(),
                command: command.to_owned(),
                key: key.to_owned(),
            },
        );
        self.remotes.truncate(RECENT_REMOTES);
    }

    /// Forgets the recent host of `destination`.
    pub fn forget_remote(&mut self, destination: &str) {
        self.remotes.retain(|r| r.destination != destination);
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

/// The zoom `steps` tenths from `zoom`, on the tenths, within the limits: the keys', the
/// buttons' and the wheel's step.
pub fn zoom_step(zoom: f32, steps: i32) -> f32 {
    clamp_zoom(((zoom + 0.1 * steps as f32) * 10.0).round() / 10.0)
}

fn path() -> Option<PathBuf> {
    let var = |name: &str| std::env::var_os(name).filter(|v| !v.is_empty());
    let config = var("XDG_CONFIG_HOME")
        .map(PathBuf::from)
        .or_else(|| var("HOME").map(|h| PathBuf::from(h).join(".config")))
        // Windows has neither, but %APPDATA%.
        .or_else(|| var("APPDATA").map(PathBuf::from))?;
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
            renderer: renderer::Choice::Gl,
            file_dialog: FileDialog::Leia,
            remotes: vec![RecentRemote {
                destination: "ana@index-host".into(),
                command: "~/leia/leia --server /opt/es".into(),
                key: "~/.ssh/index host".into(),
            }],
        };
        assert_eq!(Settings::parse(&settings.render()), settings);
    }

    #[test]
    fn forgets_one_host_and_keeps_the_others_in_their_order() {
        let mut settings = Settings::default();
        for host in ["a", "b", "c"] {
            settings.add_remote(host, "leia", "");
        }
        settings.forget_remote("b");
        settings.forget_remote("unknown");
        let destinations: Vec<_> = settings
            .remotes
            .iter()
            .map(|r| r.destination.as_str())
            .collect();
        assert_eq!(destinations, ["c", "a"]);
        assert!(!settings.render().contains("remote = b\t")); // not words: the file's line
    }

    #[test]
    fn keeps_the_last_hosts_connected_to_the_last_first() {
        let mut settings = Settings::default();
        for i in 0..10 {
            settings.add_remote(&format!("host{i}"), "leia", "");
        }
        settings.add_remote("host5", "~/leia/leia", "~/.ssh/index");
        let destinations: Vec<_> = settings
            .remotes
            .iter()
            .map(|r| r.destination.as_str())
            .collect();
        assert_eq!(
            destinations,
            [
                "host5", "host9", "host8", "host7", "host6", "host4", "host3", "host2"
            ]
        );
        assert_eq!(settings.remotes[0].command, "~/leia/leia");
        assert_eq!(settings.remotes[0].key, "~/.ssh/index");
        let read = Settings::parse(&settings.render());
        assert_eq!(read.remotes, settings.remotes);
        // A line without a command, one without a key, as before keys, and one without a
        // destination.
        let read = Settings::parse("remote = index-host\nremote = other\tleia\nremote = \t leia\n");
        assert_eq!(
            read.remotes,
            [
                RecentRemote {
                    destination: "index-host".into(),
                    command: String::new(),
                    key: String::new(),
                },
                RecentRemote {
                    destination: "other".into(),
                    command: "leia".into(),
                    key: String::new(),
                }
            ]
        );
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
    fn the_zoom_steps_by_ten_percent_within_its_limits() {
        assert_eq!(zoom_step(1.0, 1), 1.1);
        assert_eq!(zoom_step(1.0, -2), 0.8);
        assert_eq!(zoom_step(1.04, 1), 1.1, "back onto the tenths");
        assert_eq!(zoom_step(MAX_ZOOM, 1), MAX_ZOOM);
        assert_eq!(zoom_step(MIN_ZOOM, -1), MIN_ZOOM);
        assert_eq!(zoom_step(0.8, -1), MIN_ZOOM);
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
