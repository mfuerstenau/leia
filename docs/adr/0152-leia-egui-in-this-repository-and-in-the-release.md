# ADR 0152 — leia-egui in this repository and in the release

- **Status:** Accepted
- **Date:** 2026-12-04
- **Amends:** ADR 0082 (the zip also holds `leia-gui`, `leia-gui.exe` and `THIRD-PARTY.md`), ADR 0123 (the release builds the GUI on Linux and Windows runners before it packs)
- **Amended by:** ADR 0157 (leia-gui runs leia over ssh on another machine too: `--remote`, `--ssh`, Tools → Remote), ADR 0169 (a Cargo workspace of the app and its widget library, `leia-widgets`)
- **Supersedes:** decision 3 of the architecture plan's §9 ("`leia-egui` in a repository of its own")

## Context

Stage 4 of the task list is a second frontend: a desktop GUI in Rust with egui, over `leia --rpc` (ADR 0138). The architecture plan put it in a repository of its own, so that the Rust toolchain would stay out of this build. A look-and-feel prototype was built that way in `~/Work/leia-egui`, without commits:
- the shell, the open window and the runtimes window, wired to leia's screen sessions (ADR 0140, ADR 0148, ADR 0150);
- every record and method generated from `docs/rpc/leia.openrpc.json` by its `build.rs` (ADR 0139);
- three themes, keyboard-only use, zoom and reduced motion.

The GUI is to become part of leia, shipped in its release. Two repositories would then share one schema, one version and one release:
- **The schema went by copy.** The prototype kept a copy of `leia.openrpc.json` and a script to take it again. A change of the protocol that the GUI didn't follow showed only in the other repository, later.
- **A release would need both repositories,** tagged together, with one workflow fetching the other's binaries.

ADR 0034 dropped the Rust TUI for the price of two languages:
- every DTO written twice;
- two toolchains;
- logic in both.

The first and the third don't return:
- the types are generated, never written by hand;
- the logic stays in `leia-client`, behind the wire (ADR 0126, ADR 0136), and the GUI holds presentation alone.

The second returns, for the GUI only.

## Decision

1. **The GUI lives in this repository, at `leia-egui/`, as a cargo crate.** It isn't a Gradle module: Gradle never runs cargo, and `./gradlew build` needs no Rust. `build.rs` reads `../docs/rpc/leia.openrpc.json` in place and reruns when it changes; there is no copy.
2. **Over the wire only.** The GUI reaches leia through `leia --rpc` alone, a frontend in another process, as hard rule 2 has it. It finds leia's script:
   - by `--leia`, else `$LEIA`;
   - else the one beside its own executable (`leia`, `leia.cmd` on Windows), as the release has it;
   - else, in a debug build, the one `:leia-app:leiaFolder` builds.
   A leia that can't be started, or that ends, shows a window with its last lines on stderr and what helps, such as a missing Java 25.
3. **Its own executable.** `leia-gui` for Linux and `leia-gui.exe` for Windows (the crate's `[[bin]]`), beside the `leia` script. On Windows, a release build is a window application without a console, and it starts leia's script with `CREATE_NO_WINDOW`. The TUI, the scripts and their contract don't change.
4. **One zip, both binaries.** `leiaZip` takes `-PguiDir=<dir>` and packs `leia-gui` (mode 755), `leia-gui.exe`, `leia-egui/THIRD-PARTY.md` and the fonts' licenses, `Inter-OFL.txt` and `Lucide-LICENSE.txt`, into `leia-<version>/`. Without it the zip is as before.
   - `build-dist.sh` builds the GUI where cargo is, and the `.exe` where the target `x86_64-pc-windows-gnu` and its MinGW linker are.
   - The release workflow builds `leia-gui` on `ubuntu-22.04`, for an older glibc, and `leia-gui.exe` on `windows-latest` with MSVC. It runs the GUI's wire tests against the `leiaFolder` it built, and packs the zip in a job that needs all three.
5. **Its supply chain.**
   - `Cargo.lock` is committed and every build is `--locked`. Its checksums play the part that `gradle/verification-metadata.xml` plays for Gradle (ADR 0089).
   - `cargo deny check` (`leia-egui/deny.toml`) fails the release on a crate with an advisory or with a license outside the list.
   - `cargo about` writes the crates' licenses to `leia-egui/THIRD-PARTY.md`, which the release checks against `Cargo.lock`.
   - Inter (SIL OFL 1.1) and Lucide (ISC) are named in `NOTICE`.
6. **Unchanged:** Linux and Windows on x86_64, no macOS build, no bundled Java (ADR 0004, ADR 0034). The GUI needs a Java 25 as `leia` does, because it starts it.

## Alternatives considered

- **Keep a repository of its own.** Rejected: one schema by copy, two tags for one release, and a protocol change that breaks the GUI found only later.
- **Gradle runs cargo** (a plugin, or an `Exec` task in `assemble`). Rejected: every Java build would need Rust and the GUI's system libraries, for a part most changes don't touch.
- **`leia --gui`, the script starting the binary.** Rejected by the user: a desktop application should start by itself, not through a terminal script.
- **A zip per platform.** Rejected by the user: it splits ADR 0082's single download, to save two binaries' size.
- **Cross-compile the `.exe` on Linux in the release** (MinGW or `cargo-xwin`). Rejected: a Windows runner builds it with the toolchain Windows users have, without a cross linker to maintain.

## Consequences

- A change of a protocol record fails the GUI's build in the same commit, where cargo is run.
- Contributors who touch the GUI need Rust stable. Everyone else needs nothing new.
- The zip grows by the two binaries, about 25 MB for Linux.
- `leia-egui/README.md` is the GUI's developer README; the user README of the zip has a section on the GUI.
