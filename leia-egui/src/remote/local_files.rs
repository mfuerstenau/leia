//! The GUI's own machine as leia's `listDirectory` lists one (ADR 0156), for a browser that picks a
//! file there while leia may run on another: the key file of the remote form (ADR 0157). It
//! answers as leia's `DirectoryListing` does: the folder a typed path leads to, its folders and the
//! files asked for, folders first, then by name whatever the case, at most [`LIMIT`].
//!
//! Each listing runs on a thread of its own, and the window repaints once it is in. Nothing else of
//! leia's is answered: nothing is created on this machine.

use std::{
    fs,
    path::{Component, Path, PathBuf},
    time::UNIX_EPOCH,
};

use serde_json::Value;

use crate::{
    format::{expand_tilde_in, own_home},
    protocol::{
        DirectoryEntry, ListDirectoryParams, ListDirectoryResult, Message, MessageArg,
        MessageArgKind, PathFileKind,
    },
    rpc::{Call, Method, Pending, RpcError},
};

/// The most entries listed, as leia's `PathsHandler.LIMIT`.
pub const LIMIT: usize = 5_000;

/// This machine's folders, listed for a browser; `repaint` once a listing is in.
#[derive(Clone)]
pub struct LocalFiles {
    repaint: egui::Context,
}

impl LocalFiles {
    pub fn new(ctx: &egui::Context) -> Self {
        Self {
            repaint: ctx.clone(),
        }
    }
}

impl Call for LocalFiles {
    fn call<M: Method>(&self, params: M::Params) -> Pending<M::Result> {
        let params = serde_json::to_value(params).unwrap_or_default();
        if M::NAME != "listDirectory" {
            return Pending::ready(Err(RpcError {
                message: format!("{} isn't answered on this machine", M::NAME),
                error: None,
            }));
        }
        let ctx = self.repaint.clone();
        Pending::on_thread(
            move || {
                let params: ListDirectoryParams =
                    serde_json::from_value(params).map_err(|e| RpcError {
                        message: format!("params that don't read: {e}"),
                        error: None,
                    })?;
                let home = own_home().map(PathBuf::from);
                Ok(serde_json::to_value(list(&params, home.as_deref())).unwrap_or(Value::Null))
            },
            move || ctx.request_repaint(),
        )
    }
}

/// The folder `params`' path leads to, listed, `~` standing for `home`.
pub fn list(params: &ListDirectoryParams, home: Option<&Path>) -> ListDirectoryResult {
    let (dir, name) = resolve(&params.path, home);
    let (entries, truncated, error) = match entries(&dir, params.files, params.hidden) {
        Ok((entries, truncated)) => (entries, truncated, None),
        Err(e) => (Vec::new(), false, Some(cannot_list(&dir, &e))),
    };
    ListDirectoryResult {
        path: dir.to_string_lossy().into_owned(),
        name,
        parent: dir.parent().map(|p| p.to_string_lossy().into_owned()),
        entries,
        truncated,
        roots: roots(),
        home: home.map(|h| h.to_string_lossy().into_owned()),
        error,
    }
}

/// Where `typed` leads: the folder it names; else the folder it is in, with its last component as
/// the name; else the home, with that name too. A blank path is the home, `~` stands for it, and a
/// relative path starts in the working folder.
fn resolve(typed: &str, home: Option<&Path>) -> (PathBuf, Option<String>) {
    let cwd = std::env::current_dir().unwrap_or_default();
    let fallback = normalize(&cwd.join(home.unwrap_or(&cwd)));
    let trimmed = typed.trim();
    if trimmed.is_empty() {
        return (fallback, None);
    }
    let home_text = home.map(|h| h.to_string_lossy().into_owned());
    let path = normalize(&cwd.join(expand_tilde_in(trimmed, home_text.as_deref())));
    if path.is_dir() {
        return (path, None);
    }
    let name = path.file_name().map(|n| n.to_string_lossy().into_owned());
    match path.parent() {
        Some(parent) if parent.is_dir() => (parent.to_owned(), name),
        _ => (fallback, name),
    }
}

/// `path` without `.` and with each `..` taking the component before it, as Java's `normalize`.
fn normalize(path: &Path) -> PathBuf {
    let mut out = PathBuf::new();
    for part in path.components() {
        match part {
            Component::CurDir => {}
            Component::ParentDir => {
                if !matches!(
                    out.components().next_back(),
                    None | Some(Component::RootDir | Component::Prefix(_))
                ) {
                    out.pop();
                }
            }
            other => out.push(other),
        }
    }
    out
}

/// The folders of `dir`, and the files `files` asks for, in order; the hidden ones only with
/// `hidden`; at most [`LIMIT`], and whether there were more.
fn entries(
    dir: &Path,
    files: Option<PathFileKind>,
    hidden: bool,
) -> std::io::Result<(Vec<DirectoryEntry>, bool)> {
    let mut entries: Vec<DirectoryEntry> = fs::read_dir(dir)?
        .filter_map(Result::ok)
        .filter_map(|e| entry(&e.path(), files))
        .filter(|e| hidden || !e.hidden)
        .collect();
    entries.sort_by(|a, b| {
        b.directory
            .cmp(&a.directory)
            .then_with(|| a.name.to_lowercase().cmp(&b.name.to_lowercase()))
            .then_with(|| a.name.cmp(&b.name))
    });
    let truncated = entries.len() > LIMIT;
    entries.truncate(LIMIT);
    Ok((entries, truncated))
}

/// A folder, or a file that `files` asks for; links followed, a broken one left out.
fn entry(path: &Path, files: Option<PathFileKind>) -> Option<DirectoryEntry> {
    let name = path.file_name()?.to_string_lossy().into_owned();
    let meta = fs::metadata(path).ok()?;
    let modified = meta
        .modified()
        .ok()
        .and_then(|t| t.duration_since(UNIX_EPOCH).ok())
        .and_then(|d| i64::try_from(d.as_millis()).ok());
    let hidden = name.starts_with('.') || hidden_by_system(&meta);
    if meta.is_dir() {
        return Some(DirectoryEntry {
            name,
            directory: true,
            hidden,
            size: None,
            modified,
        });
    }
    let wanted = match files? {
        PathFileKind::All => true,
        PathFileKind::Jar => name.to_lowercase().ends_with(".jar"),
    };
    (meta.is_file() && wanted).then(|| DirectoryEntry {
        name,
        directory: false,
        hidden,
        size: i64::try_from(meta.len()).ok(),
        modified,
    })
}

/// What the system hides: on Windows, the hidden attribute.
#[cfg(windows)]
fn hidden_by_system(meta: &fs::Metadata) -> bool {
    use std::os::windows::fs::MetadataExt;
    const FILE_ATTRIBUTE_HIDDEN: u32 = 0x2;
    meta.file_attributes() & FILE_ATTRIBUTE_HIDDEN != 0
}

#[cfg(not(windows))]
fn hidden_by_system(_: &fs::Metadata) -> bool {
    false
}

/// The roots of the file system: `/`, or a drive each on Windows.
fn roots() -> Vec<String> {
    if cfg!(windows) {
        ('A'..='Z')
            .map(|d| format!("{d}:\\"))
            .filter(|root| Path::new(root).is_dir())
            .collect()
    } else {
        vec!["/".to_owned()]
    }
}

/// leia's words for a folder that can't be listed, with the system's reason.
fn cannot_list(dir: &Path, e: &std::io::Error) -> Message {
    let path = dir.to_string_lossy().into_owned();
    let text = |name: &str, value: String| MessageArg {
        name: name.to_owned(),
        kind: MessageArgKind::Text,
        value,
    };
    Message {
        key: "client-paths-cannot-list".to_owned(),
        fallback: format!("Cannot list {path}: {e}"),
        args: vec![text("path", path), text("reason", e.to_string())],
    }
}

#[cfg(test)]
mod tests {
    use super::*;

    struct Tree(PathBuf);

    impl Tree {
        fn new(name: &str) -> Self {
            let root =
                std::env::temp_dir().join(format!("leia-local-{name}-{}", std::process::id()));
            let _ = fs::remove_dir_all(&root);
            fs::create_dir_all(root.join(".ssh")).unwrap();
            fs::create_dir_all(root.join("Keys")).unwrap();
            fs::write(root.join(".ssh/id_ed25519"), "key").unwrap();
            fs::write(root.join("b.jar"), "jar").unwrap();
            fs::write(root.join("a.txt"), "text").unwrap();
            fs::write(root.join(".profile"), "").unwrap();
            Tree(root)
        }
    }

    impl Drop for Tree {
        fn drop(&mut self) {
            let _ = fs::remove_dir_all(&self.0);
        }
    }

    fn params(path: &str, files: Option<PathFileKind>, hidden: bool) -> ListDirectoryParams {
        ListDirectoryParams {
            path: path.to_owned(),
            files,
            hidden,
        }
    }

    fn names(result: &ListDirectoryResult) -> Vec<&str> {
        result.entries.iter().map(|e| e.name.as_str()).collect()
    }

    #[test]
    fn lists_folders_first_then_the_files_asked_for_the_hidden_ones_on_request() {
        let tree = Tree::new("order");
        let home = Some(tree.0.as_path());
        assert_eq!(names(&list(&params("~", None, false), home)), ["Keys"]);
        let all = list(&params("~", Some(PathFileKind::All), false), home);
        assert_eq!(names(&all), ["Keys", "a.txt", "b.jar"]);
        assert_eq!(all.entries[1].size, Some(4));
        assert_eq!(all.entries[0].size, None);
        assert!(all.entries[0].modified.is_some());
        let jars = list(&params("~", Some(PathFileKind::Jar), true), home);
        assert_eq!(names(&jars), [".ssh", "Keys", "b.jar"]);
        assert!(jars.entries[0].hidden);
        assert_eq!(all.home.as_deref(), Some(&*tree.0.to_string_lossy()));
        assert!(!all.roots.is_empty());
        assert!(all.error.is_none());
    }

    #[test]
    fn a_path_leads_to_its_folder_or_the_one_it_is_in_or_the_home() {
        let tree = Tree::new("resolve");
        let home = Some(tree.0.as_path());
        let at = |typed: &str| {
            let result = list(&params(typed, Some(PathFileKind::All), true), home);
            (result.path, result.name)
        };
        let root = tree.0.to_string_lossy().into_owned();
        let ssh = tree.0.join(".ssh").to_string_lossy().into_owned();
        assert_eq!(at(""), (root.clone(), None));
        assert_eq!(at("~/.ssh"), (ssh.clone(), None));
        assert_eq!(
            at("~/.ssh/id_ed25519"),
            (ssh.clone(), Some("id_ed25519".into()))
        );
        assert_eq!(at("~/Keys/../.ssh/new"), (ssh, Some("new".into())));
        assert_eq!(at("~/no/such/key"), (root, Some("key".into())));
        let result = list(&params("~/.ssh", None, false), home);
        assert_eq!(result.parent.as_deref(), Some(&*tree.0.to_string_lossy()));
    }

    #[test]
    fn normalize_stops_at_the_root() {
        assert_eq!(normalize(Path::new("/a/./b/../../..")), PathBuf::from("/"));
        assert_eq!(normalize(Path::new("/a/b/../c")), PathBuf::from("/a/c"));
    }

    #[test]
    fn a_folder_that_cant_be_listed_says_why_in_leia_s_words() {
        let message = cannot_list(
            Path::new("/root/secret"),
            &std::io::Error::from(std::io::ErrorKind::PermissionDenied),
        );
        assert_eq!(message.key, "client-paths-cannot-list");
        assert_eq!(message.args[0].value, "/root/secret");
        assert!(message.fallback.starts_with("Cannot list /root/secret: "));
    }

    #[test]
    fn answers_list_directory_on_a_thread_and_nothing_else() {
        use crate::{
            methods::{CreateDirectory, ListDirectory},
            protocol::CreateDirectoryParams,
        };
        let files = LocalFiles::new(&egui::Context::default());
        let listed = files
            .call::<ListDirectory>(params("/", None, false))
            .wait(std::time::Duration::from_secs(5))
            .expect("a listing");
        assert_eq!(listed.path, "/");
        let created = files.call::<CreateDirectory>(CreateDirectoryParams {
            parent: "/".into(),
            name: "x".into(),
        });
        assert!(created.poll().is_some_and(|r| r.is_err()));
    }
}
