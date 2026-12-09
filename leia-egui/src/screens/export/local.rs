//! An export to this computer while leia runs on another (leia's ADR 0158): the file typed here,
//! resolved on this machine, and the export that leia streamed into a file of its own, fetched
//! with `readExport` a part at a time into `<file>.leia-part`, which becomes the file once whole.
//! A fetch that is dropped or fails leaves no part behind.

use std::{
    fs::{self, File},
    io::Write,
    path::{Path, PathBuf},
};

use crate::{
    format::expand_tilde_in,
    methods::ReadExport,
    protocol::{ExportReadParams, ExportReadResult},
    rpc::{Call, Pending},
};

/// The bytes one `readExport` asks for: leia's most, 1 MiB.
pub const CHUNK: i32 = 1 << 20;

/// What the part's name ends with, beside the file it becomes.
const PART: &str = ".leia-part";

/// Why a typed file can't be written here.
#[derive(Clone, Debug, PartialEq, Eq)]
pub enum Refusal {
    /// The folder it would go in isn't there.
    NoFolder(String),
    /// It is a folder.
    IsFolder(String),
}

/// The file `typed` names on this machine: `~` is `home`, and a relative path is in `home` too,
/// since the GUI has no working folder that means anything; `None` for a blank line.
pub fn resolve(typed: &str, home: Option<&str>) -> Option<Result<PathBuf, Refusal>> {
    let typed = typed.trim();
    if typed.is_empty() {
        return None;
    }
    let expanded = PathBuf::from(expand_tilde_in(typed, home));
    let path = match home {
        Some(home) if expanded.is_relative() => Path::new(home).join(expanded),
        _ => expanded,
    };
    let shown = path.to_string_lossy().into_owned();
    if path.is_dir() {
        return Some(Err(Refusal::IsFolder(shown)));
    }
    match path.parent() {
        Some(parent) if parent.is_dir() => Some(Ok(path)),
        Some(parent) => Some(Err(Refusal::NoFolder(
            parent.to_string_lossy().into_owned(),
        ))),
        None => Some(Err(Refusal::NoFolder(shown))),
    }
}

/// Where a fetch is.
#[derive(Clone, Debug, PartialEq, Eq)]
pub enum State {
    Fetching,
    Done,
    /// Why it stopped: the system's words for a write here, or leia's for a read there.
    Failed(Failure),
}

#[derive(Clone, Debug, PartialEq, Eq)]
pub enum Failure {
    /// The file here can't be written.
    Write { path: String, reason: String },
    /// leia didn't hand the export over, as it says.
    Read(String),
    /// What leia handed over isn't the export: no base64, or nothing before the end.
    Garbled,
}

/// The export of `session` fetched into `file`, a part at a time.
pub struct Fetch {
    pub file: PathBuf,
    part: PathBuf,
    out: Option<File>,
    session: i64,
    /// The bytes of the whole export.
    pub size: u64,
    /// The bytes written so far.
    pub fetched: u64,
    read: Option<Pending<ExportReadResult>>,
    pub state: State,
}

impl Fetch {
    /// Begins the fetch of `session`'s export of `size` bytes into `file`; its part is made now.
    pub fn start(file: PathBuf, session: i64, size: u64) -> Self {
        let mut name = file.file_name().unwrap_or_default().to_owned();
        name.push(PART);
        let part = file.with_file_name(name);
        let mut fetch = Self {
            file,
            part,
            out: None,
            session,
            size,
            fetched: 0,
            read: None,
            state: State::Fetching,
        };
        match File::create(&fetch.part) {
            Ok(out) => fetch.out = Some(out),
            Err(e) => fetch.fail_write(&e),
        }
        fetch
    }

    /// How far it is, from 0 to 1.
    pub fn fraction(&self) -> f32 {
        if self.size == 0 {
            return 1.0;
        }
        (self.fetched as f32 / self.size as f32).min(1.0)
    }

    /// Takes the part leia answered and asks for the next, until the export is whole.
    pub fn poll(&mut self, client: &impl Call) {
        if self.state != State::Fetching {
            return;
        }
        let Some(read) = &self.read else {
            self.ask(client);
            return;
        };
        let Some(answer) = read.poll() else {
            return;
        };
        self.read = None;
        match answer {
            Ok(part) => self.take(client, &part),
            Err(e) => self.fail(Failure::Read(e.to_string())),
        }
    }

    fn ask(&mut self, client: &impl Call) {
        self.read = Some(client.call::<ReadExport>(ExportReadParams {
            session: self.session,
            offset: i64::try_from(self.fetched).unwrap_or(i64::MAX),
            length: CHUNK,
        }));
    }

    fn take(&mut self, client: &impl Call, part: &ExportReadResult) {
        let Some(bytes) = decode(&part.data) else {
            self.fail(Failure::Garbled);
            return;
        };
        if let Some(out) = &mut self.out
            && let Err(e) = out.write_all(&bytes)
        {
            self.fail_write(&e);
            return;
        }
        self.fetched += bytes.len() as u64;
        if part.end {
            self.finish();
        } else if bytes.is_empty() {
            self.fail(Failure::Garbled);
        } else {
            self.ask(client);
        }
    }

    /// The part, whole, becomes the file.
    fn finish(&mut self) {
        let synced = self.out.take().map_or(Ok(()), |out| out.sync_all());
        match synced.and_then(|()| fs::rename(&self.part, &self.file)) {
            Ok(()) => self.state = State::Done,
            Err(e) => self.fail_write(&e),
        }
    }

    fn fail_write(&mut self, e: &std::io::Error) {
        let path = self.file.to_string_lossy().into_owned();
        self.fail(Failure::Write {
            path,
            reason: e.to_string(),
        });
    }

    fn fail(&mut self, why: Failure) {
        self.state = State::Failed(why);
        self.drop_part();
    }

    fn drop_part(&mut self) {
        self.read = None;
        self.out = None;
        let _ = fs::remove_file(&self.part);
    }
}

impl Drop for Fetch {
    fn drop(&mut self) {
        if self.state == State::Fetching {
            self.drop_part();
        }
    }
}

/// `text` as base64 (RFC 4648, with padding), as leia's `readExport` hands its bytes; `None` for
/// anything else.
pub fn decode(text: &str) -> Option<Vec<u8>> {
    let bytes = text.as_bytes();
    if !bytes.len().is_multiple_of(4) {
        return None;
    }
    let quads = bytes.len() / 4;
    let mut out = Vec::with_capacity(quads * 3);
    for (i, quad) in bytes.as_chunks::<4>().0.iter().enumerate() {
        let last = i + 1 == quads;
        let mut n = 0u32;
        let mut pad = 0;
        for (j, &c) in quad.iter().enumerate() {
            let value = match c {
                b'A'..=b'Z' => c - b'A',
                b'a'..=b'z' => c - b'a' + 26,
                b'0'..=b'9' => c - b'0' + 52,
                b'+' => 62,
                b'/' => 63,
                b'=' if last && j >= 2 => {
                    pad += 1;
                    0
                }
                _ => return None,
            };
            if pad > 0 && c != b'=' {
                return None;
            }
            n = (n << 6) | u32::from(value);
        }
        let three = n.to_be_bytes();
        out.extend_from_slice(&three[1..4 - pad]);
    }
    Some(out)
}

#[cfg(test)]
mod tests {
    use serde_json::json;

    use super::*;
    use crate::rpc::testing::Recorder;

    struct Folder(PathBuf);

    impl Folder {
        fn new(name: &str) -> Self {
            let root =
                std::env::temp_dir().join(format!("leia-fetch-{name}-{}", std::process::id()));
            let _ = fs::remove_dir_all(&root);
            fs::create_dir_all(root.join("sub")).unwrap();
            Folder(root)
        }

        fn text(&self) -> String {
            self.0.to_string_lossy().into_owned()
        }
    }

    impl Drop for Folder {
        fn drop(&mut self) {
            let _ = fs::remove_dir_all(&self.0);
        }
    }

    fn answer(calls: &Recorder, i: usize, data: &str, size: u64, end: bool) {
        calls.answer(i, json!({ "data": data, "size": size, "end": end }));
    }

    #[test]
    fn decodes_base64_with_its_padding_and_nothing_else() {
        assert_eq!(decode("").unwrap(), b"");
        assert_eq!(decode("YQ==").unwrap(), b"a");
        assert_eq!(decode("YWI=").unwrap(), b"ab");
        assert_eq!(decode("YWJj").unwrap(), b"abc");
        assert_eq!(
            decode("YWxwaGEJMQpiZXRhCTIK").unwrap(),
            b"alpha\t1\nbeta\t2\n"
        );
        assert_eq!(decode("+/8=").unwrap(), [0xfb, 0xff]);
        for bad in ["Y", "YQ=", "Y===", "YQ=a", "YQ==YWJj", "Y Q=", "YQ-_"] {
            assert!(decode(bad).is_none(), "{bad:?}");
        }
    }

    #[test]
    fn a_typed_file_is_in_the_home_unless_absolute() {
        let folder = Folder::new("resolve");
        let home = Some(folder.text());
        let home = home.as_deref();
        assert_eq!(resolve("  ", home), None);
        assert_eq!(resolve("a.out", home), Some(Ok(folder.0.join("a.out"))));
        assert_eq!(
            resolve("~/sub/a.out", home),
            Some(Ok(folder.0.join("sub/a.out")))
        );
        let absolute = folder.0.join("sub/b.out");
        assert_eq!(
            resolve(&absolute.to_string_lossy(), None),
            Some(Ok(absolute))
        );
        assert_eq!(
            resolve("sub", home),
            Some(Err(Refusal::IsFolder(
                folder.0.join("sub").to_string_lossy().into()
            )))
        );
        assert_eq!(
            resolve("none/a.out", home),
            Some(Err(Refusal::NoFolder(
                folder.0.join("none").to_string_lossy().into()
            )))
        );
    }

    #[test]
    fn the_parts_go_into_the_part_which_becomes_the_file_once_whole() {
        let folder = Folder::new("whole");
        let file = folder.0.join("terms.out");
        fs::write(&file, "old").unwrap();
        let calls = Recorder::default();
        let mut fetch = Fetch::start(file.clone(), 7, 15);
        let part = folder.0.join("terms.out.leia-part");
        assert!(part.is_file());

        fetch.poll(&calls);
        assert_eq!(calls.names(), ["readExport"]);
        assert_eq!(
            calls.params(0),
            json!({ "session": 7, "offset": 0, "length": CHUNK })
        );
        fetch.poll(&calls);
        assert_eq!(calls.names().len(), 1, "one read at a time");

        answer(&calls, 0, "YWxwaGEJ", 15, false);
        fetch.poll(&calls);
        assert_eq!(fetch.fetched, 6);
        assert_eq!(calls.params(1)["offset"], 6);
        assert_eq!(
            fs::read_to_string(&file).unwrap(),
            "old",
            "the file until it is whole"
        );

        answer(&calls, 1, "MQpiZXRhCTIK", 15, true);
        fetch.poll(&calls);
        assert_eq!(fetch.state, State::Done);
        assert_eq!(fetch.fraction(), 1.0);
        assert_eq!(fs::read_to_string(&file).unwrap(), "alpha\t1\nbeta\t2\n");
        assert!(!part.exists());
        assert_eq!(calls.names().len(), 2);
    }

    #[test]
    fn an_empty_export_is_an_empty_file() {
        let folder = Folder::new("empty");
        let file = folder.0.join("empty.out");
        let calls = Recorder::default();
        let mut fetch = Fetch::start(file.clone(), 1, 0);
        fetch.poll(&calls);
        answer(&calls, 0, "", 0, true);
        fetch.poll(&calls);
        assert_eq!(fetch.state, State::Done);
        assert_eq!(fs::read(&file).unwrap(), b"");
    }

    #[test]
    fn a_failed_read_or_a_drop_leaves_no_part() {
        let folder = Folder::new("fail");
        let part = folder.0.join("x.out.leia-part");
        let calls = Recorder::default();

        let mut failed = Fetch::start(folder.0.join("x.out"), 1, 10);
        failed.poll(&calls);
        calls.fail(0, "Session 1 not found");
        failed.poll(&calls);
        assert_eq!(
            failed.state,
            State::Failed(Failure::Read("Session 1 not found".into()))
        );
        assert!(!part.exists());
        assert!(!folder.0.join("x.out").exists());

        let dropped = Fetch::start(folder.0.join("x.out"), 1, 10);
        assert!(part.exists());
        drop(dropped);
        assert!(!part.exists());

        calls.clear();
        let mut garbled = Fetch::start(folder.0.join("x.out"), 1, 10);
        garbled.poll(&calls);
        answer(&calls, 0, "not base64!", 10, false);
        garbled.poll(&calls);
        assert_eq!(garbled.state, State::Failed(Failure::Garbled));
        assert!(!part.exists());
    }

    #[test]
    fn a_part_that_cant_be_made_fails_as_a_write() {
        let folder = Folder::new("unwritable");
        let fetch = Fetch::start(folder.0.join("none/x.out"), 1, 10);
        assert!(matches!(fetch.state, State::Failed(Failure::Write { .. })));
    }
}
