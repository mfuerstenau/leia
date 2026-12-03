#!/usr/bin/env bash
# Builds leia.jar and packs it, with the scripts leia and leia.cmd that start it, as one zip for
# Linux and Windows (x86_64): dist/leia-<version>.zip, which unpacks to the folder leia-<version>/
# with leia.jar, leia (executable), leia.cmd, the user README.md, LICENSE and NOTICE (ADR 0082,
# ADR 0083). The jar runs anywhere with Java 25 (ADR 0034). The zip has no runtimes/: the first
# `leia --download-runtimes` or `D` on the start screen installs it, with leia's own jars from
# leia.jar and Lucene's from Maven Central, into the user's data folder, not beside leia.jar
# (ADR 0073, ADR 0080, ADR 0098). The same holds for a SNAPSHOT and a release version.
#
# The GUI (ADR 0152): with cargo on PATH, it builds leia-gui, and with the Rust target
# x86_64-pc-windows-gnu and its MinGW linker also leia-gui.exe, and packs them with the licenses of
# their crates. Without cargo the zip has no GUI; the release workflow builds both on their own
# platforms.
#
# Needs: a Java 17+ runtime for the Gradle wrapper (JAVA_HOME or `java` on PATH; Gradle provisions
# the Java 25 toolchain itself). No macOS build and no bundled Java (ADR 0004).
set -euo pipefail
cd "$(dirname "$0")"

version=$(sed -n 's/^version=//p' gradle.properties)

gui=()
if command -v cargo >/dev/null; then
  echo "==> leia-gui"
  out=leia-egui/target/dist
  rm -rf "$out"
  mkdir -p "$out"
  (cd leia-egui && cargo build --locked --release --quiet)
  cp leia-egui/target/release/leia-gui "$out/"
  if rustup target list --installed 2>/dev/null | grep -qx x86_64-pc-windows-gnu &&
    command -v x86_64-w64-mingw32-gcc >/dev/null; then
    echo "==> leia-gui.exe"
    (cd leia-egui && cargo build --locked --release --quiet --target x86_64-pc-windows-gnu)
    cp leia-egui/target/x86_64-pc-windows-gnu/release/leia-gui.exe "$out/"
  else
    echo "    (no leia-gui.exe: needs the Rust target x86_64-pc-windows-gnu and x86_64-w64-mingw32-gcc)"
  fi
  gui=(-PguiDir="$out")
else
  echo "==> No cargo on PATH: the zip has no GUI"
fi

echo "==> leia-$version.zip"
./gradlew --quiet :leia-app:leiaZip "${gui[@]}"

rm -rf dist
mkdir -p dist
cp -p "leia-app/build/dist/leia-$version.zip" dist/

echo "==> Done"
ls -lh dist/*
