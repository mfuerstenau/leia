//! The system's file dialog (issue #4, leia's ADR 0168), where a path field's browser would list
//! this computer: a folder, a file to read or a file to write, chosen in the desktop's own dialog
//! (rfd: the common item dialog on Windows, the xdg desktop portal on Linux, else zenity), parented
//! to leia's window, which it is modal to and whose icon (`app_icon`) it shows. It runs on a thread
//! of its own, so that leia's window draws on while it is open; its answer wakes the window.
//!
//! Where leia runs on another machine, the field lists that machine through leia's own browser
//! (`widgets::browser`, ADR 0156), and so it does where the settings choose leia's own, or where the
//! desktop has no dialog: a dialog that answers at once never showed, and leia's browser opens in
//! its place, for the rest of the run.

use std::{
    path::{Path, PathBuf},
    sync::{
        OnceLock,
        atomic::{AtomicBool, Ordering},
        mpsc,
    },
    time::{Duration, Instant},
};

use egui::{Context, Id};
use raw_window_handle::{
    DisplayHandle, HandleError, HasDisplayHandle, HasWindowHandle, RawDisplayHandle,
    RawWindowHandle, WindowHandle,
};

use crate::{format, protocol::PathFileKind};

use super::browser::Browse;

/// Which dialog a path field's button opens where it lists this computer, as the settings keep it.
#[derive(Clone, Copy, Debug, Default, PartialEq, Eq)]
pub enum FileDialog {
    /// The system's, where the desktop has one.
    #[default]
    System,
    /// leia's own browser, always.
    Leia,
}

impl FileDialog {
    pub const ALL: [FileDialog; 2] = [FileDialog::System, FileDialog::Leia];

    pub fn slug(self) -> &'static str {
        match self {
            FileDialog::System => "system", // not words: a setting's value
            FileDialog::Leia => "leia",     // not words: a setting's value
        }
    }

    pub fn from_slug(slug: &str) -> Option<FileDialog> {
        Self::ALL.into_iter().find(|d| d.slug() == slug)
    }
}

/// A dialog that answers sooner than this didn't open: nothing could show it.
const TOO_SOON: Duration = Duration::from_millis(300);

const PARENT: &str = "leia-picker-parent";
const PREFERENCE: &str = "leia-picker-preference";

/// A dialog failed to show in this run: leia's browser opens from then on.
static FAILED: AtomicBool = AtomicBool::new(false);

/// leia's window, for the dialog to be parented to.
#[derive(Clone, Copy)]
struct Parent {
    window: RawWindowHandle,
    display: RawDisplayHandle,
}

// SAFETY: the handles name leia's window, which lives as long as the app does; rfd passes them to
// the system, on whichever thread it shows its dialog from, as it does with any parent.
unsafe impl Send for Parent {}
unsafe impl Sync for Parent {}

impl HasWindowHandle for Parent {
    fn window_handle(&self) -> Result<WindowHandle<'_>, HandleError> {
        // SAFETY: the window outlives every dialog (see above).
        Ok(unsafe { WindowHandle::borrow_raw(self.window) })
    }
}

impl HasDisplayHandle for Parent {
    fn display_handle(&self) -> Result<DisplayHandle<'_>, HandleError> {
        // SAFETY: as the window's.
        Ok(unsafe { DisplayHandle::borrow_raw(self.display) })
    }
}

/// Keeps leia's window as the dialogs' parent, and the dialog the settings choose; called each
/// frame.
pub fn set_frame(ctx: &Context, frame: &eframe::Frame, preference: FileDialog) {
    if let (Ok(window), Ok(display)) = (frame.window_handle(), frame.display_handle()) {
        let parent = Parent {
            window: window.as_raw(),
            display: display.as_raw(),
        };
        ctx.data_mut(|d| d.insert_temp(Id::unique(PARENT), parent));
    }
    ctx.data_mut(|d| d.insert_temp(Id::unique(PREFERENCE), preference));
}

/// Whether a path field that lists this computer opens the system's dialog: the settings choose
/// it, and the desktop has one.
pub fn system(ctx: &Context) -> bool {
    let preference = ctx.data(|d| d.get_temp::<FileDialog>(Id::unique(PREFERENCE)));
    preference.unwrap_or_default() == FileDialog::System && available()
}

/// Whether this desktop has a dialog to show: Windows always; Linux with the portal's service or
/// zenity on the `PATH`; none once one failed to show in this run.
pub fn available() -> bool {
    static FOUND: OnceLock<bool> = OnceLock::new();
    !FAILED.load(Ordering::Relaxed)
        && *FOUND.get_or_init(|| {
            if cfg!(windows) {
                return true;
            }
            let paths: Vec<PathBuf> = std::env::var_os("PATH")
                .map(|p| std::env::split_paths(&p).collect())
                .unwrap_or_default();
            has_backend(&data_dirs(), &paths, |p| p.is_file())
        })
}

/// The folders the portal's D-Bus service may be in: the user's data folder, then the system's.
fn data_dirs() -> Vec<PathBuf> {
    let mut dirs = Vec::new();
    match std::env::var_os("XDG_DATA_HOME").filter(|d| !d.is_empty()) {
        Some(home) => dirs.push(PathBuf::from(home)),
        None => {
            if let Some(home) = std::env::var_os("HOME") {
                dirs.push(Path::new(&home).join(".local/share")); // not words: a folder
            }
        }
    }
    let system = std::env::var("XDG_DATA_DIRS")
        .ok()
        .filter(|d| !d.is_empty())
        .unwrap_or_else(|| "/usr/local/share:/usr/share".to_owned()); // not words: folders
    dirs.extend(system.split(':').map(PathBuf::from));
    dirs
}

/// Whether one of the dialogs rfd tries is there: the portal's service in a data folder, or
/// zenity in a folder of the `PATH`.
fn has_backend(data_dirs: &[PathBuf], path: &[PathBuf], exists: impl Fn(&Path) -> bool) -> bool {
    let portal = data_dirs.iter().any(|d| {
        exists(&d.join("dbus-1/services/org.freedesktop.portal.Desktop.service")) // not words: a file
    });
    portal || path.iter().any(|d| exists(&d.join("zenity"))) // not words: a program
}

/// Where a dialog starts: the folder it shows, and for a file to write, the name it proposes.
#[derive(Debug, PartialEq, Eq)]
pub struct Start {
    pub directory: Option<PathBuf>,
    pub file_name: Option<String>,
}

/// Where a dialog for `browse` starts from the path typed, `~` the home: a folder typed is shown;
/// else the folder it is in, with its name proposed for a file to write; else the home.
pub fn start_at(
    browse: Browse,
    typed: &str,
    home: Option<&str>,
    is_dir: impl Fn(&Path) -> bool,
) -> Start {
    let home_dir = home.map(PathBuf::from);
    let typed = typed.trim();
    if typed.is_empty() {
        return Start {
            directory: home_dir,
            file_name: None,
        };
    }
    let path = PathBuf::from(format::expand_tilde_in(typed, home));
    if is_dir(&path) {
        return Start {
            directory: Some(path),
            file_name: None,
        };
    }
    let parent = path
        .parent()
        .filter(|p| !p.as_os_str().is_empty() && is_dir(p))
        .map(Path::to_path_buf);
    let file_name = (browse == Browse::Save)
        .then(|| path.file_name().map(|n| n.to_string_lossy().into_owned()))
        .flatten();
    Start {
        directory: parent.or(home_dir),
        file_name,
    }
}

/// What a dialog answered.
#[derive(Debug, PartialEq, Eq)]
pub enum Answer {
    /// The path chosen, with `~` for the home.
    Chosen(String),
    /// Cancelled.
    Cancelled,
    /// Nothing showed it: leia's browser is to open in its place.
    Failed,
}

/// A field's dialog: at most one open, its answer taken once.
#[derive(Default)]
pub struct Picker {
    pending: Option<(mpsc::Receiver<Option<PathBuf>>, Instant)>,
}

impl Picker {
    /// Whether a dialog is open.
    pub fn open(&self) -> bool {
        self.pending.is_some()
    }

    /// Opens the dialog for `browse`, titled `title`, from the path typed; `filter` names the
    /// files of a file to read.
    pub fn start(&mut self, ctx: &Context, browse: Browse, title: &str, filter: &str, typed: &str) {
        if self.pending.is_some() {
            return;
        }
        let home = format::own_home();
        let start = start_at(browse, typed, home.as_deref(), Path::is_dir);
        let mut dialog = rfd::FileDialog::new().set_title(title);
        if let Some(parent) = ctx.data(|d| d.get_temp::<Parent>(Id::unique(PARENT))) {
            dialog = dialog.set_parent(&parent);
        }
        if let Some(directory) = &start.directory {
            dialog = dialog.set_directory(directory);
        }
        if let Some(name) = start.file_name {
            dialog = dialog.set_file_name(name);
        }
        if let Browse::Open {
            files: PathFileKind::Jar,
            ..
        } = browse
        {
            dialog = dialog.add_filter(filter, &["jar"]); // not words: an extension
        }
        let (tx, rx) = mpsc::channel();
        let ctx = ctx.clone();
        std::thread::Builder::new()
            .name("leia-gui-picker".into()) // not words: a thread's name
            .spawn(move || {
                let chosen = match browse {
                    Browse::Folder { .. } => dialog.pick_folder(),
                    Browse::Open { .. } => dialog.pick_file(),
                    Browse::Save => dialog.save_file(),
                };
                tx.send(chosen).ok();
                ctx.request_repaint();
            })
            .ok();
        self.pending = Some((rx, Instant::now()));
    }

    /// What the dialog answered, once; `None` while it is open, or none is.
    pub fn poll(&mut self) -> Option<Answer> {
        let (rx, since) = self.pending.as_ref()?;
        let answer = match rx.try_recv() {
            Ok(answer) => answer,
            Err(mpsc::TryRecvError::Empty) => return None,
            Err(mpsc::TryRecvError::Disconnected) => None,
        };
        let answer = answered(answer, since.elapsed(), format::own_home().as_deref());
        if answer == Answer::Failed {
            FAILED.store(true, Ordering::Relaxed);
        }
        self.pending = None;
        Some(answer)
    }
}

/// A dialog's answer after `elapsed`: a path, Cancel, or none so soon that nothing showed it.
fn answered(chosen: Option<PathBuf>, elapsed: Duration, home: Option<&str>) -> Answer {
    match chosen {
        Some(path) => Answer::Chosen(format::tilde_in(&path.to_string_lossy(), home)),
        None if elapsed < TOO_SOON => Answer::Failed,
        None => Answer::Cancelled,
    }
}

#[cfg(test)]
mod tests {
    use super::*;

    fn dirs(paths: &[&str]) -> Vec<PathBuf> {
        paths.iter().map(PathBuf::from).collect()
    }

    #[test]
    fn a_dialog_is_there_with_the_portals_service_or_zenity() {
        let data = dirs(&["/home/u/.local/share", "/usr/share"]);
        let path = dirs(&["/usr/bin", "/bin"]);
        let portal = "/usr/share/dbus-1/services/org.freedesktop.portal.Desktop.service";
        assert!(has_backend(&data, &path, |p| p == Path::new(portal)));
        assert!(has_backend(&data, &path, |p| p == Path::new("/bin/zenity")));
        assert!(!has_backend(&data, &path, |_| false));
    }

    #[test]
    fn a_dialog_starts_at_the_folder_typed_or_the_one_it_is_in() {
        let is_dir = |p: &Path| p == Path::new("/data") || p == Path::new("/data/demo");
        let at = |browse, typed| start_at(browse, typed, Some("/home/u"), is_dir);
        let folder = Browse::Folder { create: false };
        assert_eq!(
            at(folder, "/data/demo"),
            Start {
                directory: Some("/data/demo".into()),
                file_name: None
            }
        );
        // A file typed: its folder, its name proposed to write to.
        assert_eq!(
            at(Browse::Save, "/data/terms.txt"),
            Start {
                directory: Some("/data".into()),
                file_name: Some("terms.txt".into())
            }
        );
        assert_eq!(at(folder, "/data/new").directory, Some("/data".into()));
        assert_eq!(at(folder, "/data/new").file_name, None);
    }

    #[test]
    fn a_dialog_starts_at_home_without_a_folder_to_show() {
        let nowhere = |_: &Path| false;
        let home = Some("/home/u");
        let folder = Browse::Folder { create: true };
        let expected = Some(PathBuf::from("/home/u"));
        assert_eq!(start_at(folder, "  ", home, nowhere).directory, expected);
        assert_eq!(
            start_at(folder, "/gone/away", home, nowhere).directory,
            expected
        );
        let save = start_at(Browse::Save, "out.txt", home, nowhere);
        assert_eq!(save.directory, expected);
        assert_eq!(save.file_name.as_deref(), Some("out.txt"));
    }

    #[test]
    fn a_typed_tilde_is_the_home() {
        let is_home = |p: &Path| p == Path::new("/home/u");
        assert_eq!(
            start_at(Browse::Save, "~/out.txt", Some("/home/u"), is_home),
            Start {
                directory: Some("/home/u".into()),
                file_name: Some("out.txt".into())
            }
        );
    }

    #[test]
    fn a_dialog_that_answers_nothing_at_once_never_showed() {
        let home = Some("/home/u");
        let soon = Duration::from_millis(20);
        let later = Duration::from_secs(3);
        assert_eq!(answered(None, soon, home), Answer::Failed);
        assert_eq!(answered(None, later, home), Answer::Cancelled);
        assert_eq!(
            answered(Some("/home/u/idx".into()), soon, home),
            Answer::Chosen("~/idx".into())
        );
        assert_eq!(
            answered(Some("/srv/idx".into()), later, home),
            Answer::Chosen("/srv/idx".into())
        );
    }

    #[test]
    fn the_setting_reads_what_it_writes() {
        for dialog in FileDialog::ALL {
            assert_eq!(FileDialog::from_slug(dialog.slug()), Some(dialog));
        }
        assert_eq!(FileDialog::from_slug("gtk"), None);
        assert_eq!(FileDialog::default(), FileDialog::System);
    }

    #[test]
    fn without_the_settings_word_a_field_takes_the_system_where_there_is_one() {
        let ctx = Context::default();
        assert_eq!(system(&ctx), available());
        ctx.data_mut(|d| d.insert_temp(Id::unique(PREFERENCE), FileDialog::Leia));
        assert!(!system(&ctx));
    }
}
