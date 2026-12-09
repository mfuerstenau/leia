//! The connection's log: what the GUI itself saw of the leia it talks to, which the Log place shows
//! beside leia's own records (its Connection source). The ssh command line, the connection made and
//! ended, leia's version, what ssh asked for (never what was answered), the exit status, and every
//! line of the script's or ssh's stderr: ssh's `debug1:` lines at FINE, the others at INFO.
//!
//! It is the GUI's, not leia's: it outlives each leia, a switch to a remote one or back included,
//! and keeps the last [`CAPACITY`] records. Its texts are English, as leia.log's are.

use std::{
    collections::VecDeque,
    sync::{Arc, Mutex},
    time::{SystemTime, UNIX_EPOCH},
};

use super::endpoint::Endpoint;
use crate::protocol::LogLevel;

/// Whether a line of ssh's stderr is one of its debug lines, of `-v`.
pub fn is_debug(line: &str) -> bool {
    ["debug1:", "debug2:", "debug3:"]
        .iter()
        .any(|prefix| line.starts_with(prefix))
}

/// How many records the log keeps; older ones are dropped and counted.
pub const CAPACITY: usize = 10_000;

/// A record: its level, its time (seconds since the epoch, UTC) and its text, a line.
#[derive(Clone, Debug, PartialEq, Eq)]
pub struct Record {
    pub level: LogLevel,
    pub at: u64,
    pub text: String,
}

impl Record {
    /// The record as a line: `12:04:33Z INFO connected to host`.
    pub fn line(&self) -> String {
        let day = self.at % 86_400;
        format!(
            "{:02}:{:02}:{:02}Z {:<7} {}",
            day / 3600,
            day / 60 % 60,
            day % 60,
            self.level.to_string(),
            self.text
        )
    }
}

#[derive(Default)]
struct Inner {
    records: VecDeque<Record>,
    dropped: u64,
}

/// The log, shared by the threads that read the stderr of each leia and by the UI.
#[derive(Clone, Default)]
pub struct ConnectionLog(Arc<Mutex<Inner>>);

impl ConnectionLog {
    pub fn push(&self, level: LogLevel, text: impl Into<String>) {
        let at = SystemTime::now()
            .duration_since(UNIX_EPOCH)
            .map_or(0, |d| d.as_secs());
        let mut inner = self.0.lock().unwrap();
        if inner.records.len() == CAPACITY {
            inner.records.pop_front();
            inner.dropped += 1;
        }
        inner.records.push_back(Record {
            level,
            at,
            text: text.into(),
        });
    }

    pub fn info(&self, text: impl Into<String>) {
        self.push(LogLevel::Info, text);
    }

    pub fn warning(&self, text: impl Into<String>) {
        self.push(LogLevel::Warning, text);
    }

    pub fn severe(&self, text: impl Into<String>) {
        self.push(LogLevel::Severe, text);
    }

    /// A line of a leia's stderr, or of ssh's: ssh's debug lines at FINE, any other at INFO.
    pub fn stderr(&self, line: &str) {
        let level = if is_debug(line) {
            LogLevel::Fine
        } else {
            LogLevel::Info
        };
        self.push(level, line);
    }

    /// A leia is started: the command line.
    pub fn starting(&self, endpoint: &Endpoint) {
        self.info(format!("starting {endpoint}"));
    }

    /// The GUI leaves the remote leia.
    pub fn disconnecting(&self, host: &str) {
        self.info(format!("disconnecting from {host}"));
    }

    /// The leia ended, or the connection to it did.
    pub fn ended(&self, endpoint: &Endpoint, status: &str) {
        match endpoint.remote() {
            Some(target) => self.severe(format!(
                "the connection to {} ended: ssh {status}",
                target.destination
            )),
            None => self.severe(format!("leia ended: {status}")),
        }
    }

    /// The records from `level` on (as leia's levels go: SEVERE is the least verbose), oldest first.
    pub fn records(&self, level: LogLevel) -> Vec<Record> {
        self.0
            .lock()
            .unwrap()
            .records
            .iter()
            .filter(|r| r.level <= level)
            .cloned()
            .collect()
    }

    /// How many records were dropped to keep the log within [`CAPACITY`].
    pub fn dropped(&self) -> u64 {
        self.0.lock().unwrap().dropped
    }

    /// The last `n` lines of a leia's or ssh's stderr and the GUI's own failures, for the window
    /// that says why the connection ended.
    #[cfg(test)]
    pub fn last(&self, n: usize) -> Vec<String> {
        let inner = self.0.lock().unwrap();
        let skip = inner.records.len().saturating_sub(n);
        inner
            .records
            .iter()
            .skip(skip)
            .map(|r| r.text.clone())
            .collect()
    }
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn keeps_the_last_records_and_counts_the_dropped() {
        let log = ConnectionLog::default();
        for i in 0..CAPACITY + 5 {
            log.info(format!("line {i}"));
        }
        let records = log.records(LogLevel::Finest);
        assert_eq!(records.len(), CAPACITY);
        assert_eq!(records[0].text, "line 5");
        assert_eq!(log.dropped(), 5);
        assert_eq!(log.last(2), ["line 10003", "line 10004"]);
    }

    #[test]
    fn sorts_ssh_s_lines_by_level_and_shows_from_a_level_on() {
        let log = ConnectionLog::default();
        log.stderr("debug1: Connecting to host [10.0.0.1] port 22.");
        log.stderr("Permission denied (publickey).");
        log.warning("leia 1.0.0 differs from leia-gui 1.1.0");
        log.severe("the connection ended");
        let levels: Vec<_> = log
            .records(LogLevel::Finest)
            .iter()
            .map(|r| r.level)
            .collect();
        assert_eq!(
            levels,
            [
                LogLevel::Fine,
                LogLevel::Info,
                LogLevel::Warning,
                LogLevel::Severe
            ]
        );
        assert_eq!(log.records(LogLevel::Info).len(), 3);
        assert_eq!(log.records(LogLevel::Warning).len(), 2);
        assert_eq!(log.records(LogLevel::Severe).len(), 1);
    }

    #[test]
    fn a_record_reads_as_a_line_with_its_time_and_level() {
        let record = Record {
            level: LogLevel::Info,
            at: 86_400 * 3 + 12 * 3600 + 4 * 60 + 33,
            text: "connected".into(),
        };
        assert_eq!(record.line(), "12:04:33Z INFO    connected");
    }
}
