//! The console the GUI was started from, for what it prints: `--help`, and a command line or a
//! start that fails. A release on Windows is a window without a console of its own, whose output
//! would otherwise go nowhere.

/// Writes to the console of the process that started the GUI, where there is one; a terminal's
/// prompt is already back, so the text follows it.
#[cfg(windows)]
pub fn attach() {
    const ATTACH_PARENT_PROCESS: u32 = u32::MAX;
    #[link(name = "kernel32")]
    #[rustfmt::skip]
    unsafe extern "system" { // not words: the ABI
        fn AttachConsole(process: u32) -> i32;
    }
    // SAFETY: AttachConsole takes a process id; without a console to attach to it fails, harmlessly.
    unsafe {
        AttachConsole(ATTACH_PARENT_PROCESS);
    }
}

/// Elsewhere the GUI writes to the terminal it was started from anyway.
#[cfg(not(windows))]
pub fn attach() {}
