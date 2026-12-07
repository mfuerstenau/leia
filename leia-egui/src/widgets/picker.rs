//! The system's file dialog, for a path field's button: a folder, a file to read or a file to
//! write, chosen in the desktop's own dialog (rfd: the common item dialog on Windows, the xdg
//! desktop portal on Linux, else zenity). The dialog is parented to leia's window, which it is
//! modal to and whose icon (`app_icon`) the desktop shows for it. It runs on a thread of its own,
//! so that leia's window draws on while it is open; its answer wakes the window.
//!
//! Where a Linux desktop has neither the portal nor zenity, there is no dialog to open: the button
//! says so instead of doing nothing.

use std::{
    path::{Path, PathBuf},
    sync::{OnceLock, mpsc},
    time::{Duration, Instant},
};

use egui::{Context, Id};
use raw_window_handle::{
    DisplayHandle, HandleError, HasDisplayHandle, HasWindowHandle, RawDisplayHandle,
    RawWindowHandle, WindowHandle,
};

use crate::format;

/// What a field's dialog chooses.
#[derive(Clone, Copy, Debug, PartialEq, Eq)]
pub enum Pick {
    /// A folder, such as an index's or a copy's.
    Folder,
    /// A file to read, of these extensions, under the filter's name: the key of its words.
    File {
        name: &'static str,
        extensions: &'static [&'static str],
    },
    /// A file to write, new or not.
    Save,
}

/// Why the button can't open a dialog, on a desktop without one.
pub const NO_DIALOG: &str = "gui-picker-no-dialog";

/// A dialog that answers sooner than this didn't open: nothing could show it.
const TOO_SOON: Duration = Duration::from_millis(300);

const PARENT: &str = "leia-picker-parent";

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

/// Keeps leia's window as the dialogs' parent; called each frame with eframe's frame.
pub fn set_parent(ctx: &Context, frame: &eframe::Frame) {
    if let (Ok(window), Ok(display)) = (frame.window_handle(), frame.display_handle()) {
        let parent = Parent {
            window: window.as_raw(),
            display: display.as_raw(),
        };
        ctx.data_mut(|d| d.insert_temp(Id::unique(PARENT), parent));
    }
}

/// Whether this desktop has a dialog to show: Windows always; Linux with the portal's service or
/// zenity on the `PATH`. Looked for once.
pub fn available() -> bool {
    static AVAILABLE: OnceLock<bool> = OnceLock::new();
    *AVAILABLE.get_or_init(|| {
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
                dirs.push(Path::new(&home).join(".local/share"));
            }
        }
    }
    let system = std::env::var("XDG_DATA_DIRS")
        .ok()
        .filter(|d| !d.is_empty())
        .unwrap_or_else(|| "/usr/local/share:/usr/share".to_owned());
    dirs.extend(system.split(':').map(PathBuf::from));
    dirs
}

/// Whether one of the dialogs rfd tries is there: the portal's service in a data folder, or
/// zenity in a folder of the `PATH`.
fn has_backend(data_dirs: &[PathBuf], path: &[PathBuf], exists: impl Fn(&Path) -> bool) -> bool {
    let portal = data_dirs
        .iter()
        .any(|d| exists(&d.join("dbus-1/services/org.freedesktop.portal.Desktop.service"))); // not words: the portal's service file
    portal || path.iter().any(|d| exists(&d.join("zenity"))) // not words: the program's name
}

/// Where a dialog starts: the folder it shows, and for a file to write, the name it proposes.
#[derive(Debug, PartialEq, Eq)]
pub struct Start {
    pub directory: Option<PathBuf>,
    pub file_name: Option<String>,
}

/// Where a dialog for `pick` starts from the path typed: a folder typed is shown; else the folder
/// it is in, with its name proposed for a file to write; else the home folder.
pub fn start_at(pick: Pick, typed: &str, is_dir: impl Fn(&Path) -> bool) -> Start {
    let home = format::home_dir().map(PathBuf::from);
    let typed = typed.trim();
    if typed.is_empty() {
        return Start {
            directory: home,
            file_name: None,
        };
    }
    let path = PathBuf::from(format::expand_tilde(typed));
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
    let file_name = (pick == Pick::Save)
        .then(|| path.file_name().map(|n| n.to_string_lossy().into_owned()))
        .flatten();
    Start {
        directory: parent.or(home),
        file_name,
    }
}

/// A dialog's answer to come, the file chosen or none.
type Dialog = std::pin::Pin<Box<dyn Future<Output = Option<rfd::FileHandle>> + Send>>;

/// A field's dialog: at most one open, its answer taken once.
#[derive(Default)]
pub struct Picker {
    pending: Option<(mpsc::Receiver<Option<PathBuf>>, Instant)>,
    /// The last dialog answered at once: nothing showed it.
    failed: bool,
}

impl Picker {
    /// Whether a dialog is open.
    pub fn open(&self) -> bool {
        self.pending.is_some()
    }

    /// Whether the last dialog couldn't be shown.
    pub fn failed(&self) -> bool {
        self.failed
    }

    /// Opens the dialog for `pick`, titled `title`, from the path typed.
    pub fn start(&mut self, ctx: &Context, pick: Pick, title: &str, typed: &str) {
        if self.pending.is_some() {
            return;
        }
        let start = start_at(pick, typed, Path::is_dir);
        let mut dialog = rfd::AsyncFileDialog::new().set_title(title);
        if let Some(parent) = ctx.data(|d| d.get_temp::<Parent>(Id::unique(PARENT))) {
            dialog = dialog.set_parent(&parent);
        }
        if let Some(directory) = &start.directory {
            dialog = dialog.set_directory(directory);
        }
        if let Some(name) = start.file_name {
            dialog = dialog.set_file_name(name);
        }
        let future: Dialog = match pick {
            Pick::Folder => Box::pin(dialog.pick_folder()),
            Pick::File { name, extensions } => Box::pin(
                dialog
                    .add_filter(crate::words::tr(ctx).t(name), extensions)
                    .pick_file(),
            ),
            Pick::Save => Box::pin(dialog.save_file()),
        };
        let (tx, rx) = mpsc::channel();
        let ctx = ctx.clone();
        std::thread::Builder::new()
            .name("leia-gui-picker".into())
            .spawn(move || {
                let chosen = pollster::block_on(future).map(|f| f.path().to_path_buf());
                tx.send(chosen).ok();
                ctx.request_repaint();
            })
            .ok();
        self.pending = Some((rx, Instant::now()));
        self.failed = false;
    }

    /// The path chosen, once the dialog answered with one; none while it is open, or after Cancel.
    pub fn poll(&mut self) -> Option<PathBuf> {
        let (rx, since) = self.pending.as_ref()?;
        let answer = match rx.try_recv() {
            Ok(answer) => answer,
            Err(mpsc::TryRecvError::Empty) => return None,
            Err(mpsc::TryRecvError::Disconnected) => None,
        };
        self.failed = answer.is_none() && since.elapsed() < TOO_SOON;
        self.pending = None;
        answer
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
        let at = |pick, typed| start_at(pick, typed, is_dir);
        // A folder typed is shown, whatever is chosen.
        assert_eq!(
            at(Pick::Folder, "/data/demo"),
            Start {
                directory: Some("/data/demo".into()),
                file_name: None
            }
        );
        // A file typed: its folder, its name proposed to write to.
        assert_eq!(
            at(Pick::Save, "/data/terms.txt"),
            Start {
                directory: Some("/data".into()),
                file_name: Some("terms.txt".into())
            }
        );
        assert_eq!(
            at(Pick::Folder, "/data/new").directory,
            Some("/data".into())
        );
        assert_eq!(at(Pick::Folder, "/data/new").file_name, None);
    }

    #[test]
    fn a_dialog_starts_at_home_without_a_folder_to_show() {
        let home = format::home_dir().map(PathBuf::from);
        let nowhere = |_: &Path| false;
        assert_eq!(start_at(Pick::Folder, "  ", nowhere).directory, home);
        assert_eq!(
            start_at(Pick::Folder, "/gone/away", nowhere).directory,
            home
        );
        assert_eq!(start_at(Pick::Save, "out.txt", nowhere).directory, home);
        assert_eq!(
            start_at(Pick::Save, "out.txt", nowhere)
                .file_name
                .as_deref(),
            Some("out.txt")
        );
    }

    #[test]
    fn a_typed_tilde_is_the_home_folder() {
        let Some(home) = format::home_dir() else {
            return;
        };
        let is_home = |p: &Path| p == Path::new(&home);
        assert_eq!(
            start_at(Pick::Save, "~/out.txt", is_home),
            Start {
                directory: Some(PathBuf::from(&home)),
                file_name: Some("out.txt".into())
            }
        );
    }
}
