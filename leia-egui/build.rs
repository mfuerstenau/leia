//! Generates the protocol from leia's `docs/rpc/leia.openrpc.json` (ADR 0139), read where leia keeps
//! it, so that no record and no method name is written by hand, and a change of the protocol that
//! the GUI doesn't follow fails its build:
//!
//! - `protocol.rs`: every record as a Rust type, through typify;
//! - `methods.rs`: a type per method that names it and its params and result records;
//! - `locales.rs`: leia-i18n's bundled `.ftl` files, embedded where leia keeps them (ADR 0155 §1).
//!
//! For a Windows target it also links the exe's resource: leia's mark as its icon, the drawing of
//! the window's icon, and its version information.

use std::{env, fmt::Write, fs, path::Path};

use serde_json::Value;

#[path = "src/icon_pixels.rs"]
mod icon_pixels;

const SCHEMA: &str = "../docs/rpc/leia.openrpc.json";

/// The bundled languages' files, one folder per language, which leia.jar holds too.
const LOCALES: &str = "../leia-i18n/src/main/resources/leia/locales";

fn main() {
    println!("cargo::rerun-if-changed={SCHEMA}");
    let openrpc: Value =
        serde_json::from_str(&fs::read_to_string(SCHEMA).expect("read the schema"))
            .expect("parse the schema");
    let out = Path::new(&env::var("OUT_DIR").unwrap()).to_path_buf();
    fs::write(out.join("protocol.rs"), records(&openrpc)).expect("write the records");
    fs::write(out.join("methods.rs"), methods(&openrpc)).expect("write the methods");
    println!("cargo::rerun-if-changed={LOCALES}");
    fs::write(out.join("locales.rs"), locales()).expect("write the locales");
    if env::var("CARGO_CFG_TARGET_OS").as_deref() == Ok("windows") {
        windows_resource(&out);
    }
}

/// The sides of the exe's icon, the sizes Windows asks for at 100 % to 250 %.
const ICON_SIDES: [u32; 8] = [16, 20, 24, 32, 40, 48, 64, 256];

/// Links leia-gui.exe's icon and version information, through `rc.exe` or MinGW's `windres`.
fn windows_resource(out: &Path) {
    println!("cargo::rerun-if-changed=src/icon_pixels.rs");
    let icon = out.join("leia-gui.ico");
    fs::write(&icon, ico(&ICON_SIDES)).expect("write the icon");
    let mut resource = winresource::WindowsResource::new();
    resource
        .set_icon(icon.to_str().expect("a path in UTF-8"))
        .set("ProductName", "leia")
        .set("FileDescription", "leia-gui, the desktop GUI of leia")
        .set("CompanyName", "mfuerstenau")
        .set("LegalCopyright", "Copyright 2026 mfuerstenau")
        .set("OriginalFilename", "leia-gui.exe")
        .set("InternalName", "leia-gui");
    if let Err(error) = resource.compile() {
        panic!("compile the Windows resource of leia-gui.exe: {error}");
    }
}

/// An .ico of leia's mark at each side, each image a PNG, as Windows reads them since Vista.
fn ico(sides: &[u32]) -> Vec<u8> {
    let images: Vec<(u32, Vec<u8>)> = sides.iter().map(|&side| (side, png(side))).collect();
    let count = u16::try_from(images.len()).expect("a few sizes");
    let mut ico = Vec::new();
    // ICONDIR: reserved, type 1 (an icon), the count.
    for word in [0, 1, count] {
        ico.extend_from_slice(&word.to_le_bytes());
    }
    let mut offset = 6 + 16 * u32::from(count);
    for (side, image) in &images {
        // ICONDIRENTRY: width and height (0 is 256), no palette, reserved, one plane, 32 bits.
        let byte = if *side >= 256 { 0 } else { *side as u8 };
        ico.extend_from_slice(&[byte, byte, 0, 0]);
        ico.extend_from_slice(&1u16.to_le_bytes());
        ico.extend_from_slice(&32u16.to_le_bytes());
        let size = u32::try_from(image.len()).expect("a small image");
        ico.extend_from_slice(&size.to_le_bytes());
        ico.extend_from_slice(&offset.to_le_bytes());
        offset += size;
    }
    for (_, image) in images {
        ico.extend_from_slice(&image);
    }
    ico
}

/// leia's mark, `side` pixels square, as a PNG.
fn png(side: u32) -> Vec<u8> {
    let mut bytes = Vec::new();
    let mut encoder = png::Encoder::new(&mut bytes, side, side);
    encoder.set_color(png::ColorType::Rgba);
    encoder.set_depth(png::BitDepth::Eight);
    let mut writer = encoder.write_header().expect("a PNG header");
    writer
        .write_image_data(&icon_pixels::rgba(side))
        .expect("the PNG's pixels");
    writer.finish().expect("the PNG's end");
    bytes
}

/// `BUNDLED`: each bundled file as its language, its area and its text, through `include_str!`, so
/// that leia-gui has its texts even when leia can't start.
fn locales() -> String {
    let root = Path::new(&env::var("CARGO_MANIFEST_DIR").unwrap()).join(LOCALES);
    let mut files = Vec::new();
    for language in sorted(&root) {
        if !language.is_dir() {
            continue;
        }
        let code = language.file_name().unwrap().to_str().unwrap().to_owned();
        for file in sorted(&language) {
            if file.extension().is_some_and(|e| e == "ftl") {
                let area = file.file_stem().unwrap().to_str().unwrap().to_owned();
                files.push((code.clone(), area, file));
            }
        }
    }
    let mut code = String::from(
        "// Generated by build.rs from leia-i18n's bundled languages.\n\
         pub const BUNDLED: &[(&str, &str, &str)] = &[\n",
    );
    for (language, area, file) in files {
        writeln!(
            code,
            "    ({language:?}, {area:?}, include_str!({:?})),",
            file.to_str().unwrap()
        )
        .unwrap();
    }
    code.push_str("];\n");
    code
}

fn sorted(folder: &Path) -> Vec<std::path::PathBuf> {
    let mut entries: Vec<_> = fs::read_dir(folder)
        .expect("read the locales")
        .map(|entry| entry.expect("an entry").path())
        .collect();
    entries.sort();
    entries
}

/// The optional collections whose absence and emptiness differ: typify makes an optional array a
/// `Vec` left out when empty, which would turn a word set of no words (`[]`, as leia sends it) into
/// one of neither words nor file, which leia refuses. Each becomes an `Option`.
const KEEP_EMPTY: [(&str, &str); 2] = [("WordSet", "words"), ("StemDictionary", "entries")];

/// The records: typify reads a JSON Schema's definitions, so the components become those.
fn records(openrpc: &Value) -> String {
    let mut components = openrpc["components"]["schemas"].clone();
    for (record, property) in KEEP_EMPTY {
        let schema = &mut components[record]["properties"][property];
        let kind = schema["type"].clone();
        schema["type"] = serde_json::json!([kind, "null"]);
    }
    let schemas = components
        .to_string()
        .replace("#/components/schemas/", "#/definitions/");
    let root = serde_json::json!({
        "$schema": "http://json-schema.org/draft-07/schema#",
        "definitions": serde_json::from_str::<Value>(&schemas).expect("rewritten schemas"),
    });
    let root: schemars::schema::RootSchema = serde_json::from_value(root).expect("a JSON Schema");
    let mut types = typify::TypeSpace::new(&typify::TypeSpaceSettings::default());
    types
        .add_root_schema(root)
        .expect("typify takes the schema");
    let file = syn::parse2::<syn::File>(types.to_stream().expect("typify renders the types"))
        .expect("valid Rust");
    prettyplease::unparse(&file)
}

/// A unit struct per method, implementing `crate::rpc::Method`.
fn methods(openrpc: &Value) -> String {
    let mut code = String::from("// Generated by build.rs from docs/rpc/leia.openrpc.json.\n");
    for method in openrpc["methods"].as_array().expect("methods") {
        let name = method["name"].as_str().expect("a name");
        let params = record(&method["x-leia-params"]);
        let result = record(&method["result"]["schema"]);
        let side = method["x-leia-side"].as_str().unwrap_or("server");
        writeln!(
            code,
            "/// `{name}`, a method of the {side}.\n\
             pub struct {ty};\n\
             impl crate::rpc::Method for {ty} {{\n\
             \x20   const NAME: &'static str = \"{name}\";\n\
             \x20   type Params = super::protocol::{params};\n\
             \x20   type Result = super::protocol::{result};\n\
             }}",
            ty = upper_camel(name)
        )
        .unwrap();
    }
    code
}

fn record(schema: &Value) -> &str {
    schema["$ref"]
        .as_str()
        .and_then(|reference| reference.strip_prefix("#/components/schemas/"))
        .expect("a record")
}

fn upper_camel(name: &str) -> String {
    let mut chars = name.chars();
    chars
        .next()
        .map(|first| first.to_ascii_uppercase())
        .into_iter()
        .chain(chars)
        .collect()
}
