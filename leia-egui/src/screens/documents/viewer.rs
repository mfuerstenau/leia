//! The value viewer (feature DO-2 of leia's `docs/ui/features.md`): a field's stored values, doc
//! values and vector, one at a time and whole, in a dialog over the documents. A stored value the
//! document's fetch cut is fetched whole with `getStoredValue` once it is shown. It shows a value as
//! text, as a hex dump of its bytes, as JSON pretty-printed, or split into items at delimiters, and
//! marks the matches of a search hit. It is the frontend's, as leia's ADR 0142 §5 says: the TUI's
//! `Viewer` in Rust. It steps through the documents as the documents screen does, past its
//! field's last or first value too, and shows its field in each document that comes (§6).

use std::ops::Range;

use egui::{
    Align, Color32, CursorIcon, Event, FontId, Frame, Key, Layout, Margin, Modifiers, Pos2, Rect,
    ScrollArea, Sense, Stroke, Ui, Vec2,
    containers::scroll_area::{DragScroll, ScrollSource},
    text::{CCursor, LayoutJob},
    vec2,
};

use crate::{
    i18n::{Arg, Lang, Tr},
    methods::GetStoredValue,
    protocol::{
        BytesValue, DocumentField, FieldMatches, Float32, GetStoredValueParams,
        GetStoredValueResult, KnnVector, StoredType, StoredValue, ValueHighlight, VectorEncoding,
    },
    rpc::{Call, Pending},
    shell,
};
use leia_widgets::{
    button::Size,
    field::TextField,
    icons,
    popover::{FormAnswer, form_row, popover_button, popover_form},
    states,
    text_select::{Selection, Spot, select_by_pointer},
    theme::{self, Variant, c},
};

/// The size of a value's text that `getDocument` sends at most: its cut (leia's ADR 0117).
const CUT: i64 = 65_536;
/// The widest key that the delimited mode aligns the values after.
const MAX_KEY_WIDTH: usize = 32;
/// The viewer's size at most, and its margins in the window.
const WIDTH: f32 = 1000.0;
const HEIGHT: f32 = 660.0;
/// Below this many columns, a hex row has 8 bytes, else 16.
const WIDE_HEX: usize = 78;

// --- What a value holds ------------------------------------------------------------------------

#[derive(Clone, Copy, Debug, PartialEq, Eq)]
pub enum ContentKind {
    /// Text, whose hex dump shows its UTF-8.
    Text,
    /// Bytes that are not UTF-8, whose text shows them with replacement characters.
    Bytes,
    /// A number: its text, and the big-endian bytes of its type.
    Number,
}

#[derive(Clone, Debug, PartialEq)]
pub struct Content {
    pub kind: ContentKind,
    pub text: String,
    pub bytes: Vec<u8>,
}

impl Content {
    pub fn text(text: impl Into<String>) -> Self {
        let text = text.into();
        Self {
            kind: ContentKind::Text,
            bytes: text.as_bytes().to_vec(),
            text,
        }
    }

    pub fn bytes(bytes: Vec<u8>) -> Self {
        match String::from_utf8(bytes) {
            Ok(text) => Self::text(text),
            Err(e) => {
                let bytes = e.into_bytes();
                Self {
                    kind: ContentKind::Bytes,
                    text: String::from_utf8_lossy(&bytes).into_owned(),
                    bytes,
                }
            }
        }
    }

    /// A byte string from leia: text, or hex if `binary`.
    pub fn from_wire(value: &str, binary: bool) -> Self {
        if binary && let Some(bytes) = parse_hex(value) {
            return Self::bytes(bytes);
        }
        Self::text(value)
    }

    fn number(text: &str, bytes: Option<Vec<u8>>) -> Self {
        Self {
            kind: ContentKind::Number,
            bytes: bytes.unwrap_or_else(|| text.as_bytes().to_vec()),
            text: text.to_owned(),
        }
    }
}

fn parse_hex(hex: &str) -> Option<Vec<u8>> {
    if !hex.len().is_multiple_of(2) {
        return None;
    }
    (0..hex.len())
        .step_by(2)
        .map(|i| u8::from_str_radix(hex.get(i..i + 2)?, 16).ok())
        .collect()
}

/// One value of the field.
#[derive(Clone, Debug)]
pub struct Value {
    /// The stored value's index, as `getStoredValue` counts them; none for a doc value or vector.
    pub stored: Option<i32>,
    /// The type: `string`, `long`, `sorted set doc value`, …
    pub kind: String,
    pub content: Content,
    /// The whole value's length in bytes, while only the cut value is in.
    pub full_length: Option<i64>,
    pub fetching: bool,
    /// Why the whole value couldn't be fetched.
    pub error: Option<String>,
    /// A search hit's matches, UTF-8 byte ranges of the whole value, in order.
    pub matches: Vec<Range<usize>>,
    /// How many matches the value has; more than `matches` if not all are known.
    pub match_count: usize,
}

impl Value {
    fn new(stored: Option<i32>, kind: String, content: Content) -> Self {
        Self {
            stored,
            kind,
            content,
            full_length: None,
            fetching: false,
            error: None,
            matches: Vec::new(),
            match_count: 0,
        }
    }

    /// The stored value with this index.
    pub fn stored(index: i32, value: &StoredValue) -> Self {
        let text = value.value.as_str();
        let content = match value.type_ {
            StoredType::String | StoredType::Binary => Content::from_wire(text, value.binary),
            StoredType::Int => Content::number(
                text,
                text.parse::<i32>().ok().map(|n| n.to_be_bytes().into()),
            ),
            StoredType::Long => Content::number(
                text,
                text.parse::<i64>().ok().map(|n| n.to_be_bytes().into()),
            ),
            StoredType::Float => {
                Content::number(text, parse_float(text).map(|n| n.to_be_bytes().into()))
            }
            StoredType::Double => {
                Content::number(text, parse_double(text).map(|n| n.to_be_bytes().into()))
            }
        };
        let mut shown = Self::new(Some(index), stored_type(value.type_).into(), content);
        shown.full_length = value.full_length;
        shown
    }

    /// A byte string of doc values of type `kind`.
    pub fn doc_value(tr: &Tr, kind: &str, value: &BytesValue) -> Self {
        Self::new(
            None,
            doc_value_kind(tr, kind),
            Content::from_wire(&value.value, value.binary),
        )
    }

    /// A number of doc values of type `kind`, shown as `text`; its bytes are the long's.
    pub fn doc_value_number(tr: &Tr, kind: &str, number: i64, text: &str) -> Self {
        Self::new(
            None,
            doc_value_kind(tr, kind),
            Content::number(text, Some(number.to_be_bytes().into())),
        )
    }

    /// A KNN vector: a component to a line, and the bytes of each component, big-endian.
    pub fn vector(tr: &Tr, vector: &KnnVector) -> Self {
        let (texts, bytes): (Vec<String>, Vec<u8>) = match vector.encoding {
            VectorEncoding::Float32 => {
                let floats: Vec<f32> = vector.floats.iter().map(float32).collect();
                (
                    vector.floats.iter().map(ToString::to_string).collect(),
                    floats.iter().flat_map(|f| f.to_be_bytes()).collect(),
                )
            }
            VectorEncoding::Byte => (
                vector.bytes.iter().map(ToString::to_string).collect(),
                vector.bytes.iter().map(|b| b.to_be_bytes()[0]).collect(),
            ),
        };
        let kind = tr.t(match vector.encoding {
            VectorEncoding::Float32 => "gui-viewer-float32-vector",
            VectorEncoding::Byte => "gui-viewer-byte-vector",
        });
        Self::new(None, kind, Content::number(&texts.join("\n"), Some(bytes)))
    }

    /// The whole value's size in bytes.
    pub fn size(&self) -> i64 {
        self.full_length
            .unwrap_or_else(|| i64::try_from(self.content.bytes.len()).unwrap_or(i64::MAX))
    }

    /// Whether the value is a JSON object or array, or the beginning of one if it is cut.
    fn looks_like_json(&self) -> bool {
        if self.content.kind != ContentKind::Text {
            return false;
        }
        let start = self.content.text.trim_start();
        (start.starts_with('{') || start.starts_with('['))
            && (self.full_length.is_some() || json_error(&self.content.text).is_none())
    }
}

fn parse_float(text: &str) -> Option<f32> {
    match text {
        "NaN" => Some(f32::NAN),
        "Infinity" => Some(f32::INFINITY),
        "-Infinity" => Some(f32::NEG_INFINITY),
        _ => text.parse().ok(),
    }
}

fn parse_double(text: &str) -> Option<f64> {
    match text {
        "NaN" => Some(f64::NAN),
        "Infinity" => Some(f64::INFINITY),
        "-Infinity" => Some(f64::NEG_INFINITY),
        _ => text.parse().ok(),
    }
}

fn float32(f: &Float32) -> f32 {
    match f {
        Float32::Float(x) => *x,
        Float32::String(s) => parse_float(&s.to_string()).unwrap_or(f32::NAN),
    }
}

fn doc_value_kind(tr: &Tr, kind: &str) -> String {
    tr.t_args("gui-viewer-doc-value", &[Arg::text("kind", kind)])
}

/// Lucene's names of the stored types.
pub fn stored_type(t: StoredType) -> &'static str {
    match t {
        StoredType::String => "string", // not words: Lucene's name
        StoredType::Binary => "binary", // not words: Lucene's name
        StoredType::Int => "int",       // not words: Lucene's name
        StoredType::Long => "long",     // not words: Lucene's name
        StoredType::Float => "float",   // not words: Lucene's name
        StoredType::Double => "double", // not words: Lucene's name
    }
}

/// A field's stored values, doc values and vector, as the viewer shows them; `number` is a doc
/// values' number's text in the format chosen.
pub fn values_of(
    tr: &crate::i18n::Tr,
    field: &DocumentField,
    number: impl Fn(i64) -> String,
) -> Vec<Value> {
    let mut values: Vec<Value> = field
        .stored
        .iter()
        .zip(0..)
        .map(|(v, i)| Value::stored(i, v))
        .collect();
    if let Some(dv) = &field.doc_values {
        let kind = crate::format::doc_values(tr, dv.type_);
        for n in &dv.numbers {
            values.push(Value::doc_value_number(tr, &kind, *n, &number(*n)));
        }
        for v in &dv.values {
            values.push(Value::doc_value(tr, &kind, v));
        }
    }
    if let Some(vector) = &field.vector {
        values.push(Value::vector(tr, vector));
    }
    values
}

// --- How a value is shown -------------------------------------------------------------------------

#[derive(Clone, Copy, Debug, PartialEq, Eq)]
pub enum Mode {
    Text,
    Hex,
    /// Pretty-printed, as text if it isn't JSON.
    Json,
    /// One item per line, split at the delimiters.
    Delimited,
}

impl Mode {
    pub const ALL: [Mode; 4] = [Mode::Text, Mode::Hex, Mode::Json, Mode::Delimited];

    pub fn title(self, tr: &Tr) -> String {
        match self {
            Mode::Text => tr.t("gui-viewer-text"),
            Mode::Hex => tr.t("gui-viewer-hex"),
            Mode::Json => "JSON".into(), // not words: the format's name
            Mode::Delimited => tr.t("common-viewer-delimited"),
        }
    }

    /// The mode mid-sentence, as what was copied.
    fn word(self, tr: &Tr) -> String {
        match self {
            Mode::Text => tr.t("gui-viewer-copied-text"),
            Mode::Hex => tr.t("gui-viewer-copied-hex"),
            Mode::Json => "JSON".into(), // not words: the format's name
            Mode::Delimited => tr.t("gui-viewer-copied-items"),
        }
    }
}

/// The mode a value opens in: bytes that aren't UTF-8 as hex, JSON pretty-printed, else text.
pub fn initial_mode(value: &Value) -> Mode {
    if value.content.kind == ContentKind::Bytes {
        Mode::Hex
    } else if value.looks_like_json() {
        Mode::Json
    } else {
        Mode::Text
    }
}

/// The delimiters of the delimited mode, as typed: `\t`, `\n`, `\r`, `\0`, `\\`, `\xHH` and
/// `\u{H…}` stand for characters.
#[derive(Clone, Debug, PartialEq, Eq)]
pub struct Delimiters {
    /// Between two items; never empty.
    pub items: String,
    /// Between an item's key and its value; empty if items have no keys.
    pub key_value: String,
}

impl Default for Delimiters {
    fn default() -> Self {
        Self {
            items: ",".into(),
            key_value: String::new(),
        }
    }
}

/// The delimiters with their escapes resolved.
#[derive(Clone, Debug, PartialEq, Eq)]
pub struct Split {
    pub items: String,
    pub key_value: Option<String>,
}

impl Delimiters {
    /// The delimiters with their escapes resolved, or what is wrong with them.
    pub fn split(&self, tr: &Tr) -> Result<Split, String> {
        let wrong = |key: &str, why: String| tr.t_args(key, &[Arg::text("why", why)]);
        let items = unescape(tr, &self.items).map_err(|e| wrong("gui-viewer-items-wrong", e))?;
        if items.is_empty() {
            return Err(tr.t("common-viewer-items-empty"));
        }
        let key_value =
            unescape(tr, &self.key_value).map_err(|e| wrong("gui-viewer-key-value-wrong", e))?;
        Ok(Split {
            items,
            key_value: (!key_value.is_empty()).then_some(key_value),
        })
    }
}

/// `typed` with its escapes resolved, or what is wrong with it.
pub fn unescape(tr: &Tr, typed: &str) -> Result<String, String> {
    let mut out = String::new();
    let mut chars = typed.chars().peekable();
    while let Some(ch) = chars.next() {
        if ch != '\\' {
            out.push(ch);
            continue;
        }
        let Some(escape) = chars.next() else {
            return Err(tr.t("gui-viewer-escape-end"));
        };
        match escape {
            't' => out.push('\t'),
            'n' => out.push('\n'),
            'r' => out.push('\r'),
            '0' => out.push('\0'),
            '\\' => out.push('\\'),
            'x' => {
                let hex: String = chars.by_ref().take(2).collect();
                match u8::from_str_radix(&hex, 16) {
                    Ok(b) if hex.len() == 2 && b <= 0x7f => out.push(char::from(b)),
                    _ => return Err(tr.t("gui-viewer-escape-hex")),
                }
            }
            'u' => {
                let bad = || tr.t("gui-viewer-escape-unicode");
                if chars.next() != Some('{') {
                    return Err(bad());
                }
                let hex: String = chars.by_ref().take_while(|&c| c != '}').collect();
                let code = u32::from_str_radix(&hex, 16).ok().and_then(char::from_u32);
                match code {
                    Some(c) if !hex.is_empty() => out.push(c),
                    _ => return Err(bad()),
                }
            }
            other => {
                return Err(tr.t_args(
                    "gui-viewer-escape-unknown",
                    &[Arg::text("char", other.to_string())],
                ));
            }
        }
    }
    Ok(out)
}

/// How a piece of a line is drawn.
#[derive(Clone, Copy, Debug, PartialEq, Eq)]
pub enum Style {
    Plain,
    Muted,
    Key,
    Str,
    Number,
    Literal,
    Accent,
    Match,
}

pub type Line = Vec<(Style, String)>;

/// A value in a mode other than hex, before it is wrapped.
#[derive(Clone, Debug, PartialEq)]
pub struct Formatted {
    pub lines: Vec<Line>,
    /// What the mode adds, such as the number of items.
    pub detail: Option<String>,
    /// Why the value isn't shown in the mode, such as JSON that doesn't parse.
    pub notice: Option<String>,
}

impl Formatted {
    fn text(text: &str, notice: Option<String>) -> Self {
        Self {
            lines: text
                .split('\n')
                .map(|l| vec![(Style::Plain, strip_cr(l).to_owned())])
                .collect(),
            detail: None,
            notice,
        }
    }

    /// The lines as plain text, for the clipboard.
    pub fn plain(&self) -> String {
        self.lines
            .iter()
            .map(|l| l.iter().map(|(_, s)| s.as_str()).collect::<String>())
            .collect::<Vec<_>>()
            .join("\n")
    }
}

fn strip_cr(line: &str) -> &str {
    line.strip_suffix('\r').unwrap_or(line)
}

/// `content` in `mode` (hex as text: it is drawn by rows of its bytes).
pub fn format(tr: &Tr, content: &Content, mode: Mode, delimiters: &Delimiters) -> Formatted {
    let text = &content.text;
    match mode {
        Mode::Text | Mode::Hex => Formatted::text(text, None),
        Mode::Json => match json_error(text) {
            Some(error) => Formatted::text(
                text,
                Some(tr.t_args("common-viewer-not-json", &[Arg::text("error", error)])),
            ),
            None => Formatted {
                lines: json_lines(text),
                detail: None,
                notice: None,
            },
        },
        Mode::Delimited => match delimiters.split(tr) {
            Ok(split) => delimited(tr, text, &split),
            Err(error) => Formatted::text(text, Some(error)),
        },
    }
}

/// `text` with `matches`, UTF-8 byte ranges in order, marked; a match over a line break is marked
/// on both lines, one that isn't between characters left out.
pub fn highlighted(text: &str, matches: &[Range<usize>]) -> Formatted {
    let mut lines = Vec::new();
    let mut start = 0;
    for raw in text.split('\n') {
        let line = strip_cr(raw);
        let end = start + line.len();
        let mut pieces: Line = Vec::new();
        let mut at = start;
        for m in matches {
            let from = m.start.max(start);
            let to = m.end.min(end);
            if from >= to || from < at {
                continue;
            }
            let (Some(before), Some(inside)) = (text.get(at..from), text.get(from..to)) else {
                continue;
            };
            if !before.is_empty() {
                pieces.push((Style::Plain, before.to_owned()));
            }
            pieces.push((Style::Match, inside.to_owned()));
            at = to;
        }
        if let Some(rest) = text.get(at..end)
            && (!rest.is_empty() || pieces.is_empty())
        {
            pieces.push((Style::Plain, rest.to_owned()));
        }
        lines.push(pieces);
        start += raw.len() + 1;
    }
    Formatted {
        lines,
        detail: None,
        notice: None,
    }
}

/// Why `text` isn't one JSON value, and where; none if it is one.
pub fn json_error(text: &str) -> Option<String> {
    serde_json::from_str::<serde::de::IgnoredAny>(text)
        .err()
        .map(|e| escape_control(&e.to_string()))
}

/// `text`, which must be JSON, pretty-printed as it is written: keys stay in their order, numbers
/// and strings keep their text, and empty objects and arrays stay on one line.
pub fn json_lines(text: &str) -> Vec<Line> {
    const INDENT: &str = "  ";
    let bytes = text.as_bytes();
    let mut lines = Vec::new();
    let mut line: Line = Vec::new();
    // Whether each open container is an object.
    let mut open: Vec<bool> = Vec::new();
    let mut expect_key = false;
    let new_line = |lines: &mut Vec<Line>, line: &mut Line, depth: usize| {
        lines.push(std::mem::take(line));
        line.push((Style::Plain, INDENT.repeat(depth)));
    };
    let mut i = 0;
    while i < bytes.len() {
        let ch = bytes[i];
        if is_json_space(ch) {
            i += 1;
            continue;
        }
        match ch {
            b'{' | b'[' => {
                let close = if ch == b'{' { b'}' } else { b']' };
                let next = skip_json_space(bytes, i + 1);
                if next < bytes.len() && bytes[next] == close {
                    line.push((
                        Style::Plain,
                        format!("{}{}", char::from(ch), char::from(close)),
                    ));
                    i = next + 1;
                    continue;
                }
                line.push((Style::Plain, char::from(ch).to_string()));
                open.push(ch == b'{');
                expect_key = ch == b'{';
                new_line(&mut lines, &mut line, open.len());
                i += 1;
            }
            b'}' | b']' => {
                open.pop();
                new_line(&mut lines, &mut line, open.len());
                line.push((Style::Plain, char::from(ch).to_string()));
                i += 1;
            }
            b',' => {
                line.push((Style::Plain, ",".into()));
                expect_key = open.last().copied().unwrap_or(false);
                new_line(&mut lines, &mut line, open.len());
                i += 1;
            }
            b':' => {
                line.push((Style::Plain, ": ".into()));
                expect_key = false;
                i += 1;
            }
            b'"' => {
                let end = json_string_end(bytes, i);
                let style = if expect_key { Style::Key } else { Style::Str };
                line.push((style, text[i..=end].to_owned()));
                i = end + 1;
            }
            _ => {
                let end = json_literal_end(bytes, i);
                let style = if ch == b'-' || ch.is_ascii_digit() {
                    Style::Number
                } else {
                    Style::Literal
                };
                line.push((style, text[i..end].to_owned()));
                i = end.max(i + 1);
            }
        }
    }
    lines.push(line);
    lines
}

fn is_json_space(b: u8) -> bool {
    matches!(b, b' ' | b'\t' | b'\n' | b'\r')
}

fn skip_json_space(bytes: &[u8], from: usize) -> usize {
    let mut next = from;
    while next < bytes.len() && is_json_space(bytes[next]) {
        next += 1;
    }
    next
}

/// The index of the quote that closes the string at `start`, or of the last byte.
fn json_string_end(bytes: &[u8], start: usize) -> usize {
    let mut end = start + 1;
    while end < bytes.len() && bytes[end] != b'"' {
        end += if bytes[end] == b'\\' { 2 } else { 1 };
    }
    end.min(bytes.len() - 1)
}

/// The index after the number or literal at `start`.
fn json_literal_end(bytes: &[u8], start: usize) -> usize {
    let mut end = start;
    while end < bytes.len() && !is_json_space(bytes[end]) && !b",:]}".contains(&bytes[end]) {
        end += 1;
    }
    end
}

/// `text` split at the delimiters, an item a line: numbered, or with its key aligned if items
/// have keys. Control characters in items are escaped, so that an item stays on its line.
pub fn delimited(tr: &Tr, text: &str, split: &Split) -> Formatted {
    let items: Vec<&str> = text.split(split.items.as_str()).collect();
    let detail = Some(crate::format::counted(
        tr,
        "common-count-items",
        items.len(),
    ));
    let Some(kv) = &split.key_value else {
        let width = items.len().to_string().len();
        let lines = items
            .iter()
            .zip(1..)
            .map(|(item, n)| {
                vec![
                    (Style::Muted, format!("{n:>width$}  ")),
                    (Style::Plain, escape_control(item)),
                ]
            })
            .collect();
        return Formatted {
            lines,
            detail,
            notice: None,
        };
    };
    let pairs: Vec<(String, Option<String>)> = items
        .iter()
        .map(|item| match item.split_once(kv.as_str()) {
            Some((k, v)) => (escape_control(k), Some(escape_control(v))),
            None => (escape_control(item), None),
        })
        .collect();
    let key_width = pairs
        .iter()
        .filter(|(_, v)| v.is_some())
        .map(|(k, _)| k.chars().count())
        .filter(|w| *w <= MAX_KEY_WIDTH)
        .max()
        .unwrap_or(0);
    let separator = format!(" {} ", escape_control(kv));
    let lines = pairs
        .into_iter()
        .map(|(k, v)| match v {
            None => vec![(Style::Plain, k)],
            Some(v) => {
                let pad = " ".repeat(key_width.saturating_sub(k.chars().count()));
                vec![
                    (Style::Accent, k),
                    (Style::Plain, pad),
                    (Style::Muted, separator.clone()),
                    (Style::Plain, v),
                ]
            }
        })
        .collect();
    Formatted {
        lines,
        detail,
        notice: None,
    }
}

/// Control characters as escapes, so that a text stays on its line: `\t`, `\n`, `\r`, else
/// `\u{H}`.
pub fn escape_control(s: &str) -> String {
    let mut out = String::with_capacity(s.len());
    for ch in s.chars() {
        match ch {
            '\t' => out.push_str("\\t"),
            '\n' => out.push_str("\\n"),
            '\r' => out.push_str("\\r"),
            c if c.is_control() => out.push_str(&format!("\\u{{{:x}}}", u32::from(c))),
            c => out.push(c),
        }
    }
    out
}

/// One row of the hex dump: the offset, the bytes in hex (a gap after 8), and the printable ASCII
/// ones.
pub fn hex_row(bytes: &[u8], row: usize, per_row: usize) -> (String, String, String) {
    let start = row * per_row;
    let mut hex = String::new();
    let mut ascii = String::new();
    for i in 0..per_row {
        if i == 8 {
            hex.push(' ');
        }
        match bytes.get(start + i) {
            Some(&b) => {
                hex.push_str(&format!("{b:02x} "));
                ascii.push(if (0x20..0x7f).contains(&b) {
                    char::from(b)
                } else {
                    '.'
                });
            }
            None => hex.push_str("   "),
        }
    }
    (format!("{start:08x}"), hex, ascii)
}

/// Lines wrapped at `columns` characters, and the rows the matches start on.
#[derive(Clone, Debug, Default, PartialEq)]
pub struct Wrapped {
    pub rows: Vec<Line>,
    pub match_rows: Vec<usize>,
    /// Whether a row's line goes on in the next row: the wrap broke it, not the value.
    pub continued: Vec<bool>,
}

pub fn wrap(lines: &[Line], columns: usize) -> Wrapped {
    let columns = columns.max(8);
    let mut out = Wrapped::default();
    for line in lines {
        let mut row: Line = Vec::new();
        let mut used = 0;
        for (style, piece) in line {
            if *style == Style::Match {
                out.match_rows.push(out.rows.len());
            }
            let mut rest = piece.as_str();
            while !rest.is_empty() {
                let room = columns - used;
                let take = rest
                    .char_indices()
                    .nth(room)
                    .map_or(rest.len(), |(at, _)| at);
                if take > 0 {
                    row.push((*style, rest[..take].to_owned()));
                    used += rest[..take].chars().count();
                    rest = &rest[take..];
                }
                if used >= columns && !rest.is_empty() {
                    out.rows.push(std::mem::take(&mut row));
                    out.continued.push(true);
                    used = 0;
                }
            }
        }
        out.rows.push(row);
        out.continued.push(false);
    }
    out
}

/// A hex row as it shows: its offset, its bytes in hex and as ASCII.
pub fn hex_text(bytes: &[u8], row: usize, per_row: usize) -> String {
    let (offset, hex, ascii) = hex_row(bytes, row, per_row);
    format!("{offset}  {hex} {ascii}")
}

/// The text from `from` to `to` of `rows`, each row's line ending after it unless it is
/// `continued`: a copy of the selection has the value's line ends, not the wrap's.
pub fn selected_text(rows: &[String], continued: &[bool], from: Spot, to: Spot) -> String {
    let mut out = String::new();
    let Some(last) = rows.len().checked_sub(1) else {
        return out;
    };
    let end_line = to.line.min(last);
    for (i, row) in rows.iter().enumerate().take(end_line + 1).skip(from.line) {
        let len = row.chars().count();
        let start = if i == from.line {
            from.column.min(len)
        } else {
            0
        };
        let end = if i == to.line {
            to.column.min(len)
        } else {
            len
        };
        out.extend(row.chars().skip(start).take(end.saturating_sub(start)));
        if i < end_line && !continued.get(i).copied().unwrap_or(false) {
            out.push('\n');
        }
    }
    out
}

/// The rows of the body, in the mode shown: hex rows made as they are drawn, or the text's.
enum Rows<'a> {
    Hex { bytes: &'a [u8], per_row: usize },
    Text(&'a [Line]),
}

impl Rows<'_> {
    fn count(&self) -> usize {
        match self {
            Rows::Hex { bytes, per_row } => bytes.len().div_ceil(*per_row).max(1),
            Rows::Text(rows) => rows.len(),
        }
    }

    /// Row `row` laid out in its colours.
    fn job(&self, row: usize, font: &FontId) -> LayoutJob {
        let mut job = LayoutJob::default();
        match self {
            Rows::Hex { bytes, per_row } => {
                let (offset, hex, ascii) = hex_row(bytes, row, *per_row);
                append(&mut job, &offset, c().faint_fg, font);
                append(&mut job, "  ", c().fg, font);
                append(&mut job, &hex, c().fg, font);
                append(&mut job, " ", c().fg, font);
                append(&mut job, &ascii, c().muted_fg, font);
            }
            Rows::Text(rows) => {
                for (style, piece) in rows.get(row).map_or(&[][..], Vec::as_slice) {
                    append(&mut job, piece, color(*style), font);
                    if *style == Style::Match
                        && let Some(last) = job.sections.last_mut()
                    {
                        last.format.background = c().amber.gamma_multiply(0.35);
                    }
                }
            }
        }
        job
    }
}

/// The characters of row `line`, `len` long, that the selection from `from` to `to` covers, and
/// whether it goes on past the row's end, into the rows below.
fn row_band(line: usize, from: Spot, to: Spot, len: usize) -> Option<(usize, usize, bool)> {
    if line < from.line || line > to.line {
        return None;
    }
    let start = if line == from.line {
        from.column.min(len)
    } else {
        0
    };
    let (end, past) = if line == to.line {
        (to.column.min(len), false)
    } else {
        (len, true)
    };
    (end > start || past).then_some((start, end, past))
}

/// What the viewer's foot says of the shown value: why it can't be shown whole, why not in the
/// mode, or the match it is at.
pub fn status(
    tr: &Tr,
    value: &Value,
    mode: Mode,
    notice: Option<&str>,
    match_index: usize,
) -> String {
    if let Some(error) = &value.error {
        return tr.t_args("gui-viewer-cut-failed", &[Arg::text("error", error)]);
    }
    if let Some(full) = value.full_length {
        return tr.t_args(
            "gui-viewer-cut-fetching",
            &[
                Arg::size(
                    "at",
                    i64::try_from(value.content.bytes.len()).unwrap_or(CUT),
                ),
                Arg::size("size", full),
            ],
        );
    }
    if let Some(notice) = notice {
        return notice.to_owned();
    }
    if value.matches.is_empty() {
        return String::new();
    }
    let marked = value.matches.len();
    let mut text = tr.t_args(
        "gui-viewer-match",
        &[
            Arg::number("index", (match_index + 1) as i64),
            Arg::number("count", marked as i64),
        ],
    );
    if value.match_count > marked {
        text.push(' ');
        text.push_str(&tr.t_args(
            "common-viewer-marked",
            &[
                Arg::number("marked", marked as i64),
                Arg::number("count", value.match_count as i64),
            ],
        ));
    }
    if mode != Mode::Text {
        text.push_str("; ");
        text.push_str(&tr.t("gui-viewer-text-shows"));
    }
    text
}

/// The shown value as it is shown, for the clipboard: the text, the bytes in hex, the JSON
/// pretty-printed or the items a line; or why not.
pub fn copy_text(
    tr: &Tr,
    value: &Value,
    mode: Mode,
    delimiters: &Delimiters,
) -> Result<String, String> {
    if value.full_length.is_some() {
        return Err(tr.t("gui-viewer-not-copied"));
    }
    Ok(match mode {
        Mode::Text => value.content.text.clone(),
        Mode::Hex => value
            .content
            .bytes
            .iter()
            .map(|b| format!("{b:02x}"))
            .collect(),
        Mode::Json | Mode::Delimited => {
            let formatted = format(tr, &value.content, mode, delimiters);
            if formatted.notice.is_some() {
                value.content.text.clone()
            } else {
                formatted.plain()
            }
        }
    })
}

// --- The viewer ------------------------------------------------------------------------------------

/// What a frame of the viewer asks of the screen.
#[derive(Default)]
pub struct Answer {
    pub close: bool,
    /// The delimiters applied, for the next viewer to open with.
    pub delimiters: Option<Delimiters>,
    /// A step through the documents, as the documents screen's own keys ask it.
    pub step: Option<ViewerStep>,
}

/// A step through the documents that the viewer asks of the documents screen.
#[derive(Clone, Copy, Debug, PartialEq, Eq)]
pub enum ViewerStep {
    /// The next or the previous document, through the filter and the pinned segment: ←/→ past
    /// the field's last or first value.
    Document(bool),
    /// The next or previous posting of the hit's term, or hit of the search.
    Walk(bool),
    /// The first document of the next or the previous segment.
    Segment(bool),
    /// The segment pinned, or unpinned.
    Pin(bool),
    /// A document by its number.
    Show(i32),
}

/// How the documents screen steps through the documents, as its view says.
#[derive(Clone, Debug, Default, PartialEq)]
pub struct Browse {
    /// What the head says about it, such as the filter's position; may be empty.
    pub place: String,
    /// Whether Ctrl+[ and Ctrl+] walk a term's postings or a search's hits.
    pub walk: bool,
    /// Whether the index has segments to step through and pin.
    pub segments: bool,
    pub pinned: bool,
    /// Whether the steps go through a filter's matches.
    pub filtered: bool,
    pub max_doc: i32,
}

pub struct Viewer {
    doc_id: i32,
    field: String,
    /// The field's values in the document shown; empty if it has none.
    values: Vec<Value>,
    current: usize,
    mode: Mode,
    delimiters: Delimiters,
    /// The delimiters as typed in the form, while it is open.
    draft: Delimiters,
    /// What the last action did, such as copying; cleared by the next.
    message: Option<String>,
    match_index: usize,
    /// Whether the next frame scrolls to the match at `match_index`.
    to_match: bool,
    /// A row to scroll to, once.
    scroll_to: Option<usize>,
    fetch: Option<(i32, Pending<GetStoredValueResult>)>,
    /// The shown value formatted and wrapped, for its key.
    cache: Option<(CacheKey, Wrapped, Option<String>, Option<String>)>,
    browse: Browse,
    /// A step through the documents that a key or a button asked for this frame.
    asked: Option<ViewerStep>,
    /// The Go to line as typed, and why it can't go there.
    go_to: String,
    go_to_error: Option<String>,
    /// Whether the next frame puts the focus on the Go to line: Ctrl+G.
    focus_go_to: bool,
    /// The matches marked, by value: what `highlight` compares the view's with.
    marked: Vec<Marked>,
    /// The text selected, by row and column of the rows shown.
    selection: Option<Selection>,
    /// The columns the rows were wrapped at last, and the body's scroll after the last frame.
    columns: usize,
    offset: Vec2,
    /// A scroll the drag of a selection past the body's edge asks for.
    scroll_by: Option<f32>,
    /// Where the rows were drawn last, and how high one is.
    pane: Rect,
    row_height: f32,
}

/// A value's matches as marked: its index, its count of matches and the spans.
type Marked = (i32, i32, Vec<(i32, i32)>);

#[derive(Clone, Debug, PartialEq)]
struct CacheKey {
    /// The language of the notices cached.
    lang: Lang,
    current: usize,
    mode: Mode,
    delimiters: Delimiters,
    columns: usize,
    length: usize,
}

impl Viewer {
    /// Views `values`, which must not be empty, from the one at `index` on.
    pub fn new(
        doc_id: i32,
        field: String,
        values: Vec<Value>,
        index: usize,
        delimiters: Delimiters,
    ) -> Self {
        let current = index.min(values.len().saturating_sub(1));
        let mode = values.get(current).map_or(Mode::Text, initial_mode);
        Self {
            doc_id,
            field,
            draft: delimiters.clone(),
            delimiters,
            values,
            current,
            mode,
            message: None,
            match_index: 0,
            to_match: false,
            scroll_to: None,
            fetch: None,
            cache: None,
            browse: Browse::default(),
            asked: None,
            go_to: doc_id.to_string(),
            go_to_error: None,
            focus_go_to: false,
            marked: Vec::new(),
            selection: None,
            columns: 80,
            offset: Vec2::ZERO,
            scroll_by: None,
            pane: Rect::NOTHING,
            row_height: 0.0,
        }
    }

    /// The document, the value shown and how many there are.
    #[cfg(test)]
    pub fn shows(&self) -> (i32, usize, usize) {
        (self.doc_id, self.current, self.values.len())
    }

    /// The field whose values are shown.
    pub fn field(&self) -> &str {
        &self.field
    }

    /// How the documents screen steps through the documents now.
    pub fn browse(&mut self, browse: Browse) {
        self.browse = browse;
    }

    /// Puts the focus on the Go to line, which the documents screen's Ctrl+G asks for.
    pub fn focus_go_to(&mut self) {
        self.focus_go_to = true;
    }

    /// Shows the field in document `doc_id`, which another step brought: its `values`, which may
    /// be empty, from the first on, or the last with `at_last`, with the matches of `found`
    /// marked, from the first value that has one on. The mode and the delimiters stay; a fetch of
    /// the document before is dropped.
    pub fn follow(
        &mut self,
        doc_id: i32,
        values: Vec<Value>,
        at_last: bool,
        found: Option<&FieldMatches>,
    ) {
        self.doc_id = doc_id;
        self.values = values;
        self.fetch = None;
        self.cache = None;
        self.selection = None;
        self.marked = Vec::new();
        self.go_to = doc_id.to_string();
        self.go_to_error = None;
        self.mark(found);
        let first_match = self.values.iter().position(|v| !v.matches.is_empty());
        let current = match (at_last, first_match) {
            (true, _) => self.values.len().saturating_sub(1),
            (false, Some(at)) => at,
            (false, None) => 0,
        };
        if self.values.is_empty() {
            self.current = 0;
            self.scroll_to = Some(0);
            self.match_index = 0;
            self.to_match = false;
            self.message = None;
        } else {
            self.show(current);
        }
    }

    /// Marks the matches of `found`, which came after the document; the same matches again do
    /// nothing.
    pub fn highlight(&mut self, found: Option<&FieldMatches>) {
        if self.mark(found) {
            self.cache = None;
            self.match_index = 0;
            self.to_match = self
                .values
                .get(self.current)
                .is_some_and(|v| !v.matches.is_empty());
        }
    }

    /// Takes `found` as the matches it was opened with, so that `highlight` marks only others.
    pub fn marked_as(mut self, found: Option<&FieldMatches>) -> Self {
        self.marked = marked(found);
        self
    }

    /// Marks the matches of `found` on the values; answers whether they differ from those marked.
    fn mark(&mut self, found: Option<&FieldMatches>) -> bool {
        let highlights: &[ValueHighlight] = found.map_or(&[], |f| &f.values);
        let marked = marked(found);
        if marked == self.marked {
            return false;
        }
        for value in &mut self.values {
            value.matches = Vec::new();
            value.match_count = 0;
        }
        for highlight in highlights {
            if let Some(value) = self
                .values
                .iter_mut()
                .find(|v| v.stored == Some(highlight.value_index))
            {
                value.matches = highlight
                    .spans
                    .iter()
                    .filter_map(|s| {
                        Some(usize::try_from(s.start).ok()?..usize::try_from(s.end).ok()?)
                    })
                    .collect();
                value.match_count = usize::try_from(highlight.match_count).unwrap_or(0);
            }
        }
        self.marked = marked;
        true
    }

    /// Views `values` from the stored value with index `stored` on, as text with `spans`, byte
    /// ranges, marked, scrolled to the first; `match_count` counts every match of the value.
    pub fn with_matches(
        mut self,
        stored: i32,
        spans: Vec<Range<usize>>,
        match_count: usize,
    ) -> Self {
        if let Some(at) = self.values.iter().position(|v| v.stored == Some(stored)) {
            self.current = at;
            let value = &mut self.values[at];
            value.matches = spans;
            value.match_count = match_count;
            self.mode = Mode::Text;
            self.to_match = true;
        }
        self
    }

    pub fn busy(&self) -> bool {
        self.fetch.is_some()
    }

    /// Fetches the shown value whole, if it is cut and not fetched yet.
    pub fn fetch(&mut self, client: &impl Call) {
        if self.fetch.is_some() {
            return;
        }
        let Some(value) = self.values.get_mut(self.current) else {
            return;
        };
        let Some(index) = value.stored else {
            return;
        };
        if value.full_length.is_none() || value.fetching || value.error.is_some() {
            return;
        }
        value.fetching = true;
        let call = client.call::<GetStoredValue>(GetStoredValueParams {
            doc_id: self.doc_id,
            field: self.field.clone(),
            index,
            offset: None,
            length: None,
        });
        self.fetch = Some((index, call));
    }

    /// Takes the whole value, once it is in.
    pub fn poll(&mut self) {
        let Some((index, call)) = &self.fetch else {
            return;
        };
        let Some(answer) = call.poll() else {
            return;
        };
        let index = *index;
        self.fetch = None;
        let Some(value) = self.values.iter_mut().find(|v| v.stored == Some(index)) else {
            return;
        };
        value.fetching = false;
        match answer {
            Ok(result) => {
                let whole = Value::stored(index, &result.value);
                value.content = whole.content;
                value.full_length = whole.full_length;
                self.cache = None;
            }
            Err(error) => value.error = Some(error.message),
        }
    }

    fn set_mode(&mut self, mode: Mode) {
        self.mode = mode;
        self.scroll_to = Some(0);
        self.message = None;
        self.selection = None;
    }

    fn show(&mut self, index: usize) {
        self.current = index;
        self.selection = None;
        self.scroll_to = Some(0);
        self.match_index = 0;
        self.to_match = !self.values[index].matches.is_empty();
        self.message = None;
    }

    fn step(&mut self, forward: bool) {
        let next = if forward {
            self.current + 1
        } else {
            self.current.wrapping_sub(1)
        };
        if next < self.values.len() {
            self.show(next);
        } else {
            self.asked = Some(ViewerStep::Document(forward));
        }
    }

    fn step_match(&mut self, forward: bool) {
        let count = self.values.get(self.current).map_or(0, |v| v.matches.len());
        if count == 0 {
            return;
        }
        self.match_index = if forward {
            (self.match_index + 1) % count
        } else {
            (self.match_index + count - 1) % count
        };
        if self.mode != Mode::Text {
            self.set_mode(Mode::Text);
        }
        self.to_match = true;
    }

    fn copy(&mut self, ctx: &egui::Context) {
        let tr = &crate::words::tr(ctx);
        let Some(value) = self.values.get(self.current) else {
            return;
        };
        self.message = Some(match copy_text(tr, value, self.mode, &self.delimiters) {
            Ok(text) => {
                let said = tr.t_args(
                    "gui-viewer-copied",
                    &[
                        Arg::size("size", text.len() as i64),
                        Arg::text("as", self.mode.word(tr)),
                    ],
                );
                ctx.copy_text(text);
                said
            }
            Err(why) => why,
        });
    }

    /// Selects every row of the value shown.
    fn select_all(&mut self) {
        // As many rows as there are: a copy takes those it finds.
        self.selection = Some(Selection::all(usize::MAX));
    }

    /// The text selected, if any.
    fn selected(&mut self, tr: &Tr) -> Option<String> {
        let (from, to) = self.selection.filter(|s| !s.is_empty())?.ordered();
        if self.values.is_empty() {
            return None;
        }
        let (rows, continued) = self.rows_text(tr);
        let text = selected_text(&rows, &continued, from, to);
        (!text.is_empty()).then_some(text)
    }

    /// The rows of the value shown as text, and which of them go on in the next.
    fn rows_text(&mut self, tr: &Tr) -> (Vec<String>, Vec<bool>) {
        if self.mode == Mode::Hex {
            let per_row = if self.columns >= WIDE_HEX { 16 } else { 8 };
            let bytes = &self.values[self.current].content.bytes;
            let rows: Vec<String> = (0..bytes.len().div_ceil(per_row).max(1))
                .map(|row| hex_text(bytes, row, per_row))
                .collect();
            let continued = vec![false; rows.len()];
            return (rows, continued);
        }
        let columns = self.columns;
        let (wrapped, ..) = self.wrapped(tr, columns);
        let rows = wrapped
            .rows
            .iter()
            .map(|row| row.iter().map(|(_, piece)| piece.as_str()).collect())
            .collect();
        (rows, wrapped.continued.clone())
    }

    /// Ctrl+C: the text selected, else the whole value as it is shown.
    fn copy_selected(&mut self, ctx: &egui::Context) {
        let tr = &crate::words::tr(ctx);
        match self.selected(tr) {
            Some(text) => {
                self.message = Some(tr.t_args(
                    "gui-viewer-copied-selection",
                    &[Arg::size("size", text.len() as i64)],
                ));
                ctx.copy_text(text);
            }
            None => self.copy(ctx),
        }
    }

    /// The shown value formatted in the mode and wrapped at `columns`, formatted again only when
    /// it changed.
    fn wrapped(&mut self, tr: &Tr, columns: usize) -> (&Wrapped, Option<&str>, Option<&str>) {
        let value = &self.values[self.current];
        let key = CacheKey {
            lang: tr.lang().clone(),
            current: self.current,
            mode: self.mode,
            delimiters: self.delimiters.clone(),
            columns,
            length: value.content.bytes.len(),
        };
        if self.cache.as_ref().is_none_or(|(k, ..)| *k != key) {
            let formatted = if self.mode == Mode::Text && !value.matches.is_empty() {
                highlighted(&value.content.text, &value.matches)
            } else {
                format(tr, &value.content, self.mode, &self.delimiters)
            };
            let wrapped = wrap(&formatted.lines, columns);
            self.cache = Some((key, wrapped, formatted.detail, formatted.notice));
        }
        let (_, wrapped, detail, notice) = self.cache.as_ref().expect("formatted above");
        (wrapped, detail.as_deref(), notice.as_deref())
    }

    /// Draws the viewer over everything; answers whether it closes.
    pub fn show_modal(&mut self, ctx: &egui::Context, client: &impl Call) -> Answer {
        self.fetch(client);
        // Esc lets go of a selection first, before the dialog reads it as its close.
        if self.selection.is_some_and(|s| !s.is_empty())
            && !egui::Popup::is_any_open(ctx)
            && !leia_widgets::keys::typing(ctx)
            && ctx.input_mut(|i| i.consume_key(Modifiers::NONE, Key::Escape))
        {
            self.selection = None;
        }
        let mut answer = Answer::default();
        let content = ctx.content_rect();
        let width = WIDTH.min(content.width() - 96.0);
        let height = HEIGHT.min(content.height() - 80.0);
        let frame = Frame::new()
            .fill(c().card)
            .stroke(Stroke::new(1.0, c().border))
            .corner_radius(10)
            .inner_margin(Margin::same(20))
            .shadow(ctx.global_style().visuals.window_shadow);
        let modal = egui::Modal::new(egui::Id::unique("leia-documents-viewer"))
            .frame(frame)
            .backdrop_color(c().backdrop)
            .show(ctx, |ui| {
                ui.set_width(width - 40.0);
                ui.set_height(height - 40.0);
                ui.spacing_mut().item_spacing.y = 14.0;
                self.head(ui, &mut answer);
                let foot = 32.0;
                let body = ui.available_height() - foot - 14.0;
                if self.values.is_empty() {
                    self.nothing(ui, body);
                    self.foot(ui, None, None);
                } else {
                    let (notice, detail) = self.body(ui, body);
                    self.foot(ui, notice.as_deref(), detail.as_deref());
                }
            });
        if modal.should_close() && !egui::Popup::is_any_open(ctx) {
            answer.close = true;
        }
        if !answer.close {
            self.keys(ctx);
        }
        answer.step = self.asked.take();
        answer
    }

    /// The document has nothing in the field: says so, and that the steps go on.
    fn nothing(&mut self, ui: &mut Ui, height: f32) {
        let tr = &crate::words::tr(ui.ctx());
        Frame::new()
            .fill(c().bg)
            .stroke(Stroke::new(1.0, c().border))
            .corner_radius(8)
            .inner_margin(Margin::symmetric(14, 12))
            .show(ui, |ui| {
                ui.set_height(height - 24.0);
                ui.set_width(ui.available_width());
                ui.add_space((height / 2.0 - 90.0).max(0.0));
                states::empty_state(
                    ui,
                    icons::INBOX,
                    &tr.t_args(
                        "gui-viewer-nothing-title",
                        &[Arg::text("field", &self.field)],
                    ),
                    &tr.t_args(
                        "gui-viewer-nothing-body",
                        &[
                            Arg::text("doc", self.doc_id.to_string()),
                            Arg::key("before", "←"),
                            Arg::key("next", "→"),
                        ],
                    ),
                    &[],
                );
            });
    }

    fn head(&mut self, ui: &mut Ui, answer: &mut Answer) {
        let tr = &crate::words::tr(ui.ctx());
        let mut detail = match self.values.get(self.current) {
            Some(value) => {
                let mut detail = tr.t_args(
                    "gui-viewer-detail",
                    &[
                        Arg::text("doc", self.doc_id.to_string()),
                        Arg::text("kind", &value.kind),
                        Arg::size("size", value.size()),
                    ],
                );
                if value.full_length.is_some() {
                    detail.push_str(", ");
                    detail.push_str(&tr.t("gui-viewer-cut"));
                }
                detail
            }
            None => tr.t_args(
                "gui-viewer-detail-nothing",
                &[Arg::text("doc", self.doc_id.to_string())],
            ),
        };
        if !self.browse.place.is_empty() {
            detail.push_str(" · ");
            detail.push_str(&self.browse.place);
        }
        let any = !self.values.is_empty();
        theme::row(ui, 40.0, |ui| {
            ui.vertical(|ui| {
                ui.spacing_mut().item_spacing.y = 2.0;
                theme::truncated(ui, &self.field, 16.0, c().fg, true);
                theme::label(ui, detail, 12.0, c().muted_fg, false);
            });
            ui.with_layout(Layout::right_to_left(Align::Center), |ui| {
                ui.spacing_mut().item_spacing.x = 10.0;
                if shell::icon_button(ui, icons::X)
                    .on_hover_text(tr.t_args("gui-dialog-close", &[Arg::key("key", "Esc")]))
                    .clicked()
                {
                    answer.close = true;
                }
                if !any {
                    return;
                }
                if theme::small_button(ui, &tr.t("gui-action-copy"), Variant::Ghost)
                    .on_hover_text(tr.t_args("gui-viewer-copy-tip", &[Arg::key("key", "Ctrl+C")]))
                    .clicked()
                {
                    self.copy(ui.ctx());
                }
                if self.mode == Mode::Delimited {
                    let button = popover_button(ui, &tr.t("gui-viewer-delimiters"));
                    let mut draft = self.draft.clone();
                    let form = popover_form(
                        ui,
                        &button,
                        &tr.t("common-viewer-delimited"),
                        &tr.t_args(
                            "gui-viewer-delimiters-body",
                            &[Arg::text("escapes", r"\t \n \r \0 \\ \xHH \u{H…}")],
                        ),
                        320.0,
                        false,
                        |ui| {
                            form_row(ui, &tr.t("common-viewer-items"), |ui| {
                                TextField::new("viewer-items", &mut draft.items)
                                    .width(120.0)
                                    .show(ui);
                            });
                            form_row(ui, &tr.t("common-viewer-key-value"), |ui| {
                                TextField::new("viewer-kv", &mut draft.key_value)
                                    .hint(&tr.t("common-flag-none"))
                                    .width(120.0)
                                    .show(ui);
                            });
                        },
                    );
                    self.draft = draft;
                    match form {
                        Some(FormAnswer::Apply) => {
                            self.selection = None;
                            self.delimiters = self.draft.clone();
                            answer.delimiters = Some(self.delimiters.clone());
                            self.scroll_to = Some(0);
                        }
                        Some(FormAnswer::Cancel) => self.draft = self.delimiters.clone(),
                        None => {}
                    }
                }
                // Drawn right to left: the modes in reverse, so that they read Text to Delimited.
                let last = Mode::ALL.len() - 1;
                let active = Mode::ALL.iter().position(|m| *m == self.mode).unwrap_or(0);
                let titles: Vec<String> = Mode::ALL.iter().rev().map(|m| m.title(tr)).collect();
                let titles: Vec<&str> = titles.iter().map(String::as_str).collect();
                if let Some(chosen) = theme::segmented(ui, &titles, last - active) {
                    self.set_mode(Mode::ALL[last - chosen]);
                }
            });
        });
    }

    /// The value in its mode, a page of rows at a time, its text selected by the pointer; answers
    /// what the mode couldn't do.
    fn body(&mut self, ui: &mut Ui, height: f32) -> (Option<String>, Option<String>) {
        let font = FontId::monospace(13.0);
        let row_height = ui.fonts_mut(|f| f.row_height(&font)) + 3.0;
        let char_width = ui.fonts_mut(|f| f.glyph_width(&font, 'M')).max(1.0);
        let mut notice = None;
        let mut detail = None;
        Frame::new()
            .fill(c().bg)
            .stroke(Stroke::new(1.0, c().border))
            .corner_radius(8)
            .inner_margin(Margin::symmetric(14, 12))
            .show(ui, |ui| {
                ui.set_height(height - 24.0);
                ui.set_width(ui.available_width());
                ui.spacing_mut().item_spacing.y = 0.0;
                let columns = ((ui.available_width() - 16.0) / char_width) as usize;
                if columns != self.columns {
                    // The rows wrap anew: what was selected is elsewhere.
                    self.columns = columns;
                    self.selection = None;
                }
                let pane_rect =
                    Rect::from_min_size(ui.cursor().min, vec2(ui.available_width(), height - 24.0));
                self.pane = pane_rect;
                self.row_height = row_height;
                let pane = ui.interact(
                    pane_rect,
                    egui::Id::unique(("leia-viewer-text", self.current)),
                    Sense::click_and_drag(),
                );
                let text_rows;
                let bytes;
                let mut target = None;
                let rows = if self.mode == Mode::Hex {
                    bytes = self.values[self.current].content.bytes.clone();
                    let per_row = if columns >= WIDE_HEX { 16 } else { 8 };
                    Rows::Hex {
                        bytes: &bytes,
                        per_row,
                    }
                } else {
                    let match_index = self.match_index;
                    let tr = &crate::words::tr(ui.ctx());
                    let (wrapped, found, said) = self.wrapped(tr, columns);
                    notice = said.map(str::to_owned);
                    detail = found.map(str::to_owned);
                    target = wrapped.match_rows.get(match_index).copied();
                    text_rows = wrapped.rows.clone();
                    Rows::Text(&text_rows)
                };
                let count = rows.count().max(1);

                // The selection, by the pointer, in characters of the rows as they are laid out.
                if pane.hovered() || pane.dragged() {
                    ui.ctx().set_cursor_icon(CursorIcon::Text);
                }
                let ctx = ui.ctx().clone();
                let offset = self.offset;
                let to_spot = |p: Pos2| {
                    let y = p.y - pane_rect.top() + offset.y;
                    let line = ((y / row_height).floor().max(0.0) as usize).min(count - 1);
                    let galley = ctx.fonts_mut(|f| f.layout_job(rows.job(line, &font)));
                    let x = p.x - pane_rect.left() + offset.x;
                    let column = galley
                        .cursor_from_pos(vec2(x, galley.size().y / 2.0))
                        .index
                        .0;
                    Spot { line, column }
                };
                let pointed = select_by_pointer(ui, &pane, &mut self.selection, to_spot);
                if let Some(p) = pointed.dragged_to {
                    if p.y < pane_rect.top() {
                        self.scroll_by = Some(-row_height);
                    } else if p.y > pane_rect.bottom() {
                        self.scroll_by = Some(row_height);
                    }
                    if self.scroll_by.is_some() {
                        ui.ctx().request_repaint();
                    }
                }

                let mut area = ScrollArea::both()
                    .id_salt(("viewer", self.current))
                    .auto_shrink([false, false])
                    // A drag selects.
                    .scroll_source(ScrollSource {
                        drag: DragScroll::Never,
                        ..ScrollSource::default()
                    });
                if let Some(row) = self.scroll_to.take() {
                    area = area.vertical_scroll_offset(row as f32 * row_height);
                } else if let Some(by) = self.scroll_by.take() {
                    area = area.vertical_scroll_offset((self.offset.y + by).max(0.0));
                }
                if self.to_match
                    && let Some(row) = target
                {
                    area = area.vertical_scroll_offset(row.saturating_sub(2) as f32 * row_height);
                    self.to_match = false;
                }
                let selection = self
                    .selection
                    .filter(|s| !s.is_empty())
                    .map(Selection::ordered);
                let fill = ui.visuals().selection.bg_fill;
                let output = area.show_rows(ui, row_height, rows.count(), |ui, range| {
                    for row in range {
                        let band = selection.map(|(from, to)| (row, from, to));
                        paint_row(ui, rows.job(row, &font), row_height, band, fill, char_width);
                    }
                });
                self.offset = output.state.clamped_offset();
            });
        (notice, detail)
    }

    fn foot(&mut self, ui: &mut Ui, notice: Option<&str>, detail: Option<&str>) {
        let tr = &crate::words::tr(ui.ctx());
        let status = match (&self.message, self.values.get(self.current)) {
            (Some(message), _) => message.clone(),
            (None, Some(value)) => status(tr, value, self.mode, notice, self.match_index),
            (None, None) => String::new(),
        };
        // What the mode found, such as the items, when nothing else needs saying.
        let status = match detail {
            Some(detail) if status.is_empty() => detail.to_owned(),
            _ => status,
        };
        let count = self.values.len();
        let browse = self.browse.clone();
        theme::row(ui, 32.0, |ui| {
            theme::truncated(ui, &status, 12.0, c().muted_fg, false);
            ui.with_layout(Layout::right_to_left(Align::Center), |ui| {
                ui.spacing_mut().item_spacing.x = 8.0;
                // Past the last or the first value, the next or the previous document.
                let last = self.current + 1 >= count;
                let next_tip = match (last, browse.filtered) {
                    (false, _) => "gui-viewer-next",
                    (true, false) => "gui-documents-next",
                    (true, true) => "gui-documents-filter-next",
                };
                if shell::icon_button(ui, icons::CHEVRON_RIGHT)
                    .on_hover_text(tr.t_args(next_tip, &[Arg::key("key", "→")]))
                    .clicked()
                {
                    self.step(true);
                }
                if count > 1 {
                    theme::label(
                        ui,
                        tr.t_args(
                            "gui-viewer-value-of",
                            &[
                                Arg::number("index", (self.current + 1) as i64),
                                Arg::number("count", count as i64),
                            ],
                        ),
                        12.0,
                        c().muted_fg,
                        false,
                    );
                }
                let previous_tip = match (self.current > 0, browse.filtered) {
                    (true, _) => "gui-viewer-previous",
                    (false, false) => "gui-documents-before",
                    (false, true) => "gui-documents-filter-before",
                };
                if shell::icon_button(ui, icons::CHEVRON_LEFT)
                    .on_hover_text(tr.t_args(previous_tip, &[Arg::key("key", "←")]))
                    .clicked()
                {
                    self.step(false);
                }
                ui.add_space(8.0);
                if browse.segments {
                    let pin = super::outline_icon(ui, icons::PIN, browse.pinned, true)
                        .on_hover_text(tr.t_args(
                            if browse.pinned {
                                "gui-documents-unpin"
                            } else {
                                "gui-documents-pin"
                            },
                            &[Arg::key("key", "Ctrl+P")],
                        ));
                    if pin.clicked() {
                        self.asked = Some(ViewerStep::Pin(!browse.pinned));
                    }
                    if super::outline_icon(ui, icons::CHEVRONS_RIGHT, false, true)
                        .on_hover_text(
                            tr.t_args("gui-documents-segment-next", &[Arg::key("key", "Ctrl+.")]),
                        )
                        .clicked()
                    {
                        self.asked = Some(ViewerStep::Segment(true));
                    }
                    if super::outline_icon(ui, icons::CHEVRONS_LEFT, false, true)
                        .on_hover_text(
                            tr.t_args("gui-documents-segment-before", &[Arg::key("key", "Ctrl+,")]),
                        )
                        .clicked()
                    {
                        self.asked = Some(ViewerStep::Segment(false));
                    }
                    ui.add_space(8.0);
                }
                self.go_to_line(ui, browse.max_doc);
                theme::label(ui, tr.t("gui-documents-go-to"), 12.0, c().muted_fg, false);
            });
        });
    }

    /// The Go to line: Enter shows the document typed, or says which numbers there are.
    fn go_to_line(&mut self, ui: &mut Ui, max_doc: i32) {
        let tr = &crate::words::tr(ui.ctx());
        let line = TextField::new("viewer-go-to", &mut self.go_to)
            .size(Size::Small)
            .width(78.0)
            .error(self.go_to_error.is_some())
            .show(ui);
        let line = match self.go_to_error.as_deref() {
            Some(error) => line.on_hover_text(error),
            None => line
                .on_hover_text(tr.t_args("gui-documents-go-to-tip", &[Arg::key("key", "Ctrl+G")])),
        };
        if std::mem::take(&mut self.focus_go_to) {
            line.request_focus();
        }
        if line.lost_focus() && ui.input(|i| i.key_pressed(Key::Enter)) {
            match go_to(tr, &self.go_to, max_doc) {
                Ok(doc) => {
                    self.go_to_error = None;
                    self.asked = Some(ViewerStep::Show(doc));
                }
                Err(why) => self.go_to_error = Some(why),
            }
        }
    }

    /// ←/→ the values, and past their ends the documents; Ctrl+[ and Ctrl+] the walk, Ctrl+, and
    /// Ctrl+. the segments, Ctrl+P pins one, as on the documents screen; Ctrl+C copies, M and
    /// Shift+M the matches; T, H, J and D the modes.
    fn keys(&mut self, ctx: &egui::Context) {
        if leia_widgets::keys::typing(ctx) || egui::Popup::is_any_open(ctx) {
            return;
        }
        let pressed = |key, modifiers| ctx.input_mut(|i| i.consume_key(modifiers, key));
        // Ctrl+C comes as a copy, not as a key.
        if !self.values.is_empty()
            && ctx.input(|i| i.events.iter().any(|e| matches!(e, Event::Copy)))
        {
            self.copy_selected(ctx);
        }
        if pressed(Key::ArrowRight, Modifiers::NONE) {
            self.step(true);
        } else if pressed(Key::ArrowLeft, Modifiers::NONE) {
            self.step(false);
        } else if pressed(Key::OpenBracket, Modifiers::CTRL) {
            if self.browse.walk {
                self.asked = Some(ViewerStep::Walk(false));
            }
        } else if pressed(Key::CloseBracket, Modifiers::CTRL) {
            if self.browse.walk {
                self.asked = Some(ViewerStep::Walk(true));
            }
        } else if pressed(Key::Comma, Modifiers::CTRL) {
            if self.browse.segments {
                self.asked = Some(ViewerStep::Segment(false));
            }
        } else if pressed(Key::Period, Modifiers::CTRL) {
            if self.browse.segments {
                self.asked = Some(ViewerStep::Segment(true));
            }
        } else if pressed(Key::P, Modifiers::CTRL) {
            if self.browse.segments {
                self.asked = Some(ViewerStep::Pin(!self.browse.pinned));
            }
        } else if pressed(Key::G, Modifiers::CTRL) {
            self.focus_go_to = true;
        } else if !self.values.is_empty() {
            self.value_keys(ctx);
        }
    }

    /// The keys of a value shown: Ctrl+A selects it all, M and Shift+M the matches; T, H, J and D
    /// the modes.
    fn value_keys(&mut self, ctx: &egui::Context) {
        let pressed = |key, modifiers| ctx.input_mut(|i| i.consume_key(modifiers, key));
        if pressed(Key::A, Modifiers::COMMAND) {
            self.select_all();
        } else if pressed(Key::M, Modifiers::SHIFT) {
            self.step_match(false);
        } else if pressed(Key::M, Modifiers::NONE) {
            self.step_match(true);
        } else if pressed(Key::T, Modifiers::NONE) {
            self.set_mode(Mode::Text);
        } else if pressed(Key::H, Modifiers::NONE) {
            self.set_mode(Mode::Hex);
        } else if pressed(Key::J, Modifiers::NONE) {
            self.set_mode(Mode::Json);
        } else if pressed(Key::D, Modifiers::NONE) {
            self.set_mode(Mode::Delimited);
        }
    }
}

/// The matches of `found` by value, to tell them from others.
fn marked(found: Option<&FieldMatches>) -> Vec<Marked> {
    found
        .map_or(&[][..], |f| &f.values)
        .iter()
        .map(|h| {
            let spans = h.spans.iter().map(|s| (s.start, s.end)).collect();
            (h.value_index, h.match_count, spans)
        })
        .collect()
}

/// The document that the Go to line asks for, or why not.
fn go_to(tr: &Tr, typed: &str, max_doc: i32) -> Result<i32, String> {
    match typed.trim().parse::<i32>() {
        Ok(doc) if (0..max_doc).contains(&doc) => Ok(doc),
        _ => Err(tr.t_args(
            "common-documents-enter-number",
            &[Arg::number("last", i64::from(max_doc - 1))],
        )),
    }
}

/// A row of the value, `height` high, as wide as its text: the area scrolls sideways to it.
/// With `band`, its row and the selection's start and end, the characters selected are behind a
/// band of `fill`, a character more where the selection goes on below.
fn paint_row(
    ui: &mut Ui,
    job: LayoutJob,
    height: f32,
    band: Option<(usize, Spot, Spot)>,
    fill: Color32,
    char_width: f32,
) {
    let galley = ui.fonts_mut(|f| f.layout_job(job));
    let width = galley.size().x.max(ui.available_width());
    let (rect, _) = ui.allocate_exact_size(egui::vec2(width, height), egui::Sense::hover());
    let len = galley.text().chars().count();
    if let Some((row, from, to)) = band
        && let Some((start, end, past)) = row_band(row, from, to, len)
    {
        let left = rect.left() + galley.pos_from_cursor(CCursor::new(start)).min.x;
        let right = rect.left()
            + galley.pos_from_cursor(CCursor::new(end)).min.x
            + if past { char_width } else { 0.0 };
        ui.painter().rect_filled(
            Rect::from_min_max(
                egui::pos2(left, rect.top()),
                egui::pos2(right, rect.bottom()),
            ),
            0.0,
            fill,
        );
    }
    let top = rect.top() + (height - galley.size().y) / 2.0;
    ui.painter()
        .galley(egui::pos2(rect.left(), top), galley, c().fg);
}

fn append(job: &mut LayoutJob, text: &str, color: Color32, font: &FontId) {
    job.append(text, 0.0, egui::TextFormat::simple(font.clone(), color));
}

fn color(style: Style) -> Color32 {
    match style {
        Style::Plain | Style::Match => c().fg,
        Style::Muted => c().faint_fg,
        Style::Key | Style::Accent => c().blue,
        Style::Str => c().green,
        Style::Number => c().amber,
        Style::Literal => c().red,
    }
}

#[cfg(test)]
mod tests {
    use super::*;

    fn stored(value: &str, type_: StoredType, binary: bool) -> StoredValue {
        StoredValue {
            binary,
            full_chars: None,
            full_length: None,
            type_,
            value: value.into(),
        }
    }

    fn plain(lines: &[Line]) -> Vec<String> {
        lines
            .iter()
            .map(|l| l.iter().map(|(_, s)| s.as_str()).collect())
            .collect()
    }

    #[test]
    fn bytes_that_are_not_utf8_open_as_hex_and_json_pretty_printed() {
        let blob = Value::stored(0, &stored("ff000180", StoredType::Binary, true));
        assert_eq!(blob.content.kind, ContentKind::Bytes);
        assert_eq!(blob.content.bytes, vec![0xff, 0, 1, 0x80]);
        assert_eq!(initial_mode(&blob), Mode::Hex);
        let utf8 = Value::stored(0, &stored("7b7d", StoredType::Binary, true));
        assert_eq!(utf8.content.kind, ContentKind::Text);
        assert_eq!(initial_mode(&utf8), Mode::Json);
        let text = Value::stored(0, &stored("{not json", StoredType::String, false));
        assert_eq!(initial_mode(&text), Mode::Text);
        // Cut JSON can't parse, but it is JSON's beginning.
        let mut cut = Value::stored(0, &stored("{\"a\":[1,", StoredType::String, false));
        cut.full_length = Some(100_000);
        assert_eq!(initial_mode(&cut), Mode::Json);
    }

    #[test]
    fn numbers_hold_the_bytes_of_their_type() {
        let int = Value::stored(0, &stored("302", StoredType::Int, false));
        assert_eq!(int.content.bytes, vec![0, 0, 1, 0x2e]);
        let double = Value::stored(0, &stored("313.97", StoredType::Double, false));
        assert_eq!(double.content.bytes, 313.97f64.to_be_bytes());
        let nan = Value::stored(0, &stored("NaN", StoredType::Float, false));
        assert_eq!(nan.content.bytes.len(), 4);
        let tr = &crate::words::english();
        let dv = Value::doc_value_number(tr, "numeric", 1, "1.0E-323");
        assert_eq!(dv.content.text, "1.0E-323");
        assert_eq!(dv.content.bytes, 1i64.to_be_bytes());
    }

    #[test]
    fn a_vector_has_a_component_a_line() {
        let vector = KnnVector {
            bytes: vec![-113, 24],
            encoding: VectorEncoding::Byte,
            floats: Vec::new(),
        };
        let value = Value::vector(&crate::words::english(), &vector);
        assert_eq!(value.content.text, "-113\n24");
        assert_eq!(value.content.bytes, vec![0x8f, 0x18]);
        assert_eq!(value.kind, "byte vector");
    }

    #[test]
    fn escapes_stand_for_characters_and_wrong_ones_say_why() {
        let tr = &crate::words::english();
        assert_eq!(unescape(tr, "\\t;\\n\\\\").unwrap(), "\t;\n\\");
        assert_eq!(unescape(tr, "\\x1f\\u{1e}").unwrap(), "\u{1f}\u{1e}");
        assert!(unescape(tr, "\\").unwrap_err().contains("at the end"));
        assert!(unescape(tr, "\\x8f").unwrap_err().contains("00 to 7f"));
        assert!(unescape(tr, "\\u1e").unwrap_err().contains("braces"));
        assert!(
            unescape(tr, "\\q")
                .unwrap_err()
                .contains("unknown escape \\q")
        );
        let none = Delimiters {
            items: String::new(),
            key_value: String::new(),
        };
        assert_eq!(none.split(tr).unwrap_err(), "Items: enter a delimiter.");
    }

    #[test]
    fn json_is_pretty_printed_as_written() {
        let lines = json_lines(r#"{"a":[1,2.50],"b":{},"c":null,"d":"x"}"#);
        assert_eq!(
            plain(&lines),
            vec![
                "{",
                "  \"a\": [",
                "    1,",
                "    2.50",
                "  ],",
                "  \"b\": {},",
                "  \"c\": null,",
                "  \"d\": \"x\"",
                "}"
            ]
        );
        assert_eq!(lines[1][1], (Style::Key, "\"a\"".into()));
        assert_eq!(lines[3][1], (Style::Number, "2.50".into()));
        assert_eq!(lines[6][3], (Style::Literal, "null".into()));
        assert_eq!(lines[7][3], (Style::Str, "\"x\"".into()));
    }

    #[test]
    fn what_isnt_json_says_where() {
        let tr = &crate::words::english();
        let f = format(
            tr,
            &Content::text(r#"{"trailing":"comma",}"#),
            Mode::Json,
            &Delimiters::default(),
        );
        let notice = f.notice.unwrap();
        assert!(notice.starts_with("Not JSON: "), "{notice}");
        assert!(notice.contains("line 1 column"), "{notice}");
        assert_eq!(plain(&f.lines), vec![r#"{"trailing":"comma",}"#]);
    }

    #[test]
    fn items_split_with_their_keys_aligned() {
        let split = Delimiters {
            items: ";".into(),
            key_value: "=".into(),
        }
        .split(&crate::words::english())
        .unwrap();
        let f = delimited(
            &crate::words::english(),
            "id=doc-1;city=Köln;formula=a=b+c;flag",
            &split,
        );
        assert_eq!(f.detail.as_deref(), Some("4 items"));
        assert_eq!(
            plain(&f.lines),
            vec![
                "id      = doc-1",
                "city    = Köln",
                "formula = a=b+c",
                "flag"
            ]
        );
        let numbered = delimited(
            &crate::words::english(),
            "a\tb",
            &Delimiters {
                items: ",".into(),
                key_value: String::new(),
            }
            .split(&crate::words::english())
            .unwrap(),
        );
        assert_eq!(plain(&numbered.lines), vec!["1  a\\tb"]);
    }

    #[test]
    fn a_hex_row_has_its_offset_bytes_and_ascii() {
        let bytes: Vec<u8> = (0x41..0x41 + 18).collect();
        let (offset, hex, ascii) = hex_row(&bytes, 1, 16);
        assert_eq!(offset, "00000010");
        assert!(hex.starts_with("51 52 "));
        assert_eq!(ascii, "QR");
        let (_, hex, _) = hex_row(&[0, 1], 0, 8);
        assert_eq!(hex, "00 01                   ");
    }

    #[test]
    fn matches_are_marked_and_wrapped_rows_know_where() {
        let f = highlighted("the fox\nthe dog", &[0..3, 8..11]);
        assert_eq!(
            f.lines,
            vec![
                vec![(Style::Match, "the".into()), (Style::Plain, " fox".into())],
                vec![(Style::Match, "the".into()), (Style::Plain, " dog".into())],
            ]
        );
        let wrapped = wrap(&f.lines, 8);
        assert_eq!(wrapped.match_rows, vec![0, 1]);
        let long = wrap(&[vec![(Style::Plain, "abcdefghij".into())]], 8);
        assert_eq!(plain(&long.rows), vec!["abcdefgh", "ij"]);
    }

    #[test]
    fn the_status_says_what_is_cut_and_which_match() {
        let tr = &crate::words::english();
        let mut value = Value::stored(0, &stored("abc", StoredType::String, false));
        value.full_length = Some(110_303);
        assert_eq!(
            status(tr, &value, Mode::Text, None, 0),
            "Cut at 3 B of 107.7 KiB; fetching it whole…"
        );
        value.full_length = None;
        value.matches = vec![0..1, 2..3];
        value.match_count = 5;
        assert_eq!(
            status(tr, &value, Mode::Json, None, 1),
            "Match 2 of 2 (2 of 5 marked); Text shows them"
        );
        assert!(copy_text(tr, &value, Mode::Hex, &Delimiters::default()).unwrap() == "616263");
    }
    fn texts(texts: &[&str]) -> Vec<Value> {
        texts
            .iter()
            .zip(0..)
            .map(|(t, i)| Value::stored(i, &stored(t, StoredType::String, false)))
            .collect()
    }

    #[test]
    fn the_steps_roll_over_into_the_next_and_the_previous_document() {
        let mut viewer = Viewer::new(
            4,
            "body".into(),
            texts(&["a", "b"]),
            0,
            Delimiters::default(),
        );
        viewer.step(false);
        assert_eq!(viewer.asked.take(), Some(ViewerStep::Document(false)));
        viewer.step(true);
        assert_eq!((viewer.current, viewer.asked.take()), (1, None));
        viewer.step(true);
        assert_eq!(viewer.asked.take(), Some(ViewerStep::Document(true)));
    }

    #[test]
    fn another_document_keeps_how_the_values_show() {
        let mut viewer = Viewer::new(4, "body".into(), texts(&["a"]), 0, Delimiters::default());
        viewer.set_mode(Mode::Hex);
        viewer.message = Some("Copied".into());
        viewer.follow(7, texts(&["x", "y", "z"]), true, None);
        assert_eq!(
            (viewer.doc_id, viewer.current, viewer.mode),
            (7, 2, Mode::Hex)
        );
        assert_eq!(viewer.message, None);
        viewer.follow(8, texts(&["x", "y"]), false, None);
        assert_eq!(viewer.current, 0);
    }

    #[test]
    fn a_document_with_nothing_in_the_field_keeps_the_viewer_open() {
        let mut viewer = Viewer::new(4, "body".into(), texts(&["a"]), 0, Delimiters::default());
        viewer.follow(9, Vec::new(), false, None);
        assert!(viewer.values.is_empty());
        viewer.step_match(true);
        viewer.step(true);
        assert_eq!(viewer.asked.take(), Some(ViewerStep::Document(true)));
        viewer.step(false);
        assert_eq!(viewer.asked.take(), Some(ViewerStep::Document(false)));
        viewer.follow(10, texts(&["back"]), false, None);
        assert_eq!(viewer.values.len(), 1);
    }

    #[test]
    fn matches_mark_the_value_that_has_them_once_they_come() {
        let mut viewer = Viewer::new(4, "body".into(), texts(&["a"]), 0, Delimiters::default());
        let found = |index: i32| FieldMatches {
            field: "body".into(),
            offset_source: crate::protocol::OffsetSource::Analysis,
            truncated: false,
            values: vec![ValueHighlight {
                match_count: 1,
                spans: vec![crate::protocol::MatchSpan { start: 0, end: 3 }],
                value_index: index,
            }],
        };
        viewer.follow(5, texts(&["none", "red"]), false, Some(&found(1)));
        assert_eq!(viewer.current, 1);
        assert_eq!(viewer.values[1].matches, vec![0..3]);
        viewer.follow(6, texts(&["red"]), false, None);
        assert!(viewer.values[0].matches.is_empty());
        viewer.highlight(Some(&found(0)));
        assert_eq!(viewer.values[0].matches, vec![0..3]);
        assert!(viewer.to_match);
    }

    #[test]
    fn the_go_to_line_says_which_numbers_there_are() {
        let tr = &crate::words::english();
        assert_eq!(go_to(tr, " 3 ", 5), Ok(3));
        assert_eq!(go_to(tr, "5", 5), Err("Enter a number from 0 to 4.".into()));
    }
    fn spot(line: usize, column: usize) -> Spot {
        Spot { line, column }
    }

    #[test]
    fn a_wrapped_row_says_that_its_line_goes_on() {
        let lines = vec![
            vec![(Style::Plain, "abcdefghij".to_owned())],
            vec![(Style::Plain, "xy".to_owned())],
        ];
        let wrapped = wrap(&lines, 8);
        assert_eq!(plain(&wrapped.rows), vec!["abcdefgh", "ij", "xy"]);
        assert_eq!(wrapped.continued, vec![true, false, false]);
    }

    #[test]
    fn a_selection_copies_the_value_without_the_wraps_newlines() {
        let rows: Vec<String> = ["abcdefgh", "ij", "xy"].map(String::from).to_vec();
        let continued = [true, false, false];
        assert_eq!(
            selected_text(&rows, &continued, spot(0, 6), spot(2, 1)),
            "ghij\nx"
        );
        assert_eq!(
            selected_text(&rows, &continued, spot(1, 0), spot(1, 1)),
            "i"
        );
        // The end of a row, or past it, takes its line's end.
        assert_eq!(
            selected_text(&rows, &continued, spot(1, 1), spot(2, usize::MAX)),
            "j\nxy"
        );
    }

    #[test]
    fn a_hex_rows_text_is_what_the_row_shows() {
        let bytes: Vec<u8> = (0x41..0x41 + 18).collect();
        let (offset, hex, ascii) = hex_row(&bytes, 1, 16);
        assert_eq!(hex_text(&bytes, 1, 16), format!("{offset}  {hex} {ascii}"));
    }

    #[test]
    fn the_selection_goes_with_what_it_selected() {
        let tr = &crate::words::english();
        let mut viewer = Viewer::new(
            4,
            "body".into(),
            texts(&["first line\nsecond", "b"]),
            0,
            Delimiters::default(),
        );
        viewer.columns = 80;
        viewer.select_all();
        assert_eq!(viewer.selected(tr), Some("first line\nsecond".to_owned()));
        viewer.selection = Some(Selection {
            anchor: spot(0, 6),
            cursor: spot(1, 3),
        });
        assert_eq!(viewer.selected(tr), Some("line\nsec".to_owned()));
        viewer.set_mode(Mode::Hex);
        assert_eq!(viewer.selection, None);
        viewer.select_all();
        viewer.show(1);
        assert_eq!(viewer.selection, None);
        viewer.select_all();
        viewer.follow(5, texts(&["c"]), false, None);
        assert_eq!(viewer.selection, None);
        // Nothing selected copies nothing of its own: the copy takes the whole value.
        assert_eq!(viewer.selected(tr), None);
    }
    mod dialog {
        use super::*;
        use crate::rpc::Method;
        use egui::{OutputCommand, PointerButton, RawInput};
        use leia_widgets::theme::Theme;

        /// Answers nothing: the values shown aren't cut, so the viewer calls nothing.
        struct Silent;

        impl Call for Silent {
            fn call<M: Method>(&self, _: M::Params) -> Pending<M::Result> {
                Pending::channel().1
            }
        }

        struct Harness {
            ctx: egui::Context,
            time: f64,
            viewer: Viewer,
        }

        impl Harness {
            fn new(values: Vec<Value>) -> Self {
                let ctx = egui::Context::default();
                theme::apply(&ctx, Theme::ZincDark, true);
                let viewer = Viewer::new(4, "body".into(), values, 0, Delimiters::default());
                Self {
                    ctx,
                    time: 0.0,
                    viewer,
                }
            }

            /// A frame with `events`; answers the viewer's answer and what was copied.
            fn frame(&mut self, events: Vec<Event>) -> (Answer, Option<String>) {
                self.time += 0.05;
                let input = RawInput {
                    screen_rect: Some(Rect::from_min_size(Pos2::ZERO, vec2(1200.0, 800.0))),
                    time: Some(self.time),
                    events,
                    ..RawInput::default()
                };
                let mut answer = None;
                let viewer = &mut self.viewer;
                let mut output = self.ctx.run_ui(input, |ui| {
                    answer = Some(viewer.show_modal(ui.ctx(), &Silent));
                });
                output.textures_delta.clear();
                let copied = output
                    .platform_output
                    .commands
                    .iter()
                    .find_map(|c| match c {
                        OutputCommand::CopyText(text) => Some(text.clone()),
                        _ => None,
                    });
                (answer.unwrap_or_default(), copied)
            }

            /// Frames until the dialog has its place: its first ones size it.
            fn settle(&mut self) {
                for _ in 0..5 {
                    self.frame(vec![]);
                }
            }

            /// The point before column `column` of row `row`, in characters of the monospace font.
            fn at(&self, row: usize, column: usize) -> Pos2 {
                let font = FontId::monospace(13.0);
                let width = self.ctx.fonts_mut(|f| f.glyph_width(&font, 'M'));
                let pane = self.viewer.pane;
                let height = self.viewer.row_height;
                egui::pos2(
                    pane.left() + column as f32 * width,
                    pane.top() + (row as f32 + 0.5) * height,
                )
            }
        }

        fn button(at: Pos2, pressed: bool) -> Event {
            Event::PointerButton {
                pos: at,
                button: PointerButton::Primary,
                pressed,
                modifiers: Modifiers::NONE,
            }
        }

        fn key(key: Key) -> Event {
            Event::Key {
                key,
                physical_key: Some(key),
                pressed: true,
                repeat: false,
                modifiers: Modifiers::NONE,
            }
        }

        fn escape() -> Event {
            key(Key::Escape)
        }

        #[test]
        fn a_drag_selects_ctrl_c_copies_it_and_esc_lets_go_before_it_closes() {
            let mut h = Harness::new(texts(&["first line\nsecond"]));
            h.settle();
            let (from, to) = (h.at(0, 6), h.at(1, 3));
            h.frame(vec![Event::PointerMoved(from), button(from, true)]);
            h.frame(vec![Event::PointerMoved(from + vec2(0.0, 10.0))]);
            h.frame(vec![Event::PointerMoved(to)]);
            h.frame(vec![button(to, false)]);
            let (_, copied) = h.frame(vec![Event::Copy]);
            assert_eq!(copied.as_deref(), Some("line\nsec"));

            let (answer, _) = h.frame(vec![escape()]);
            assert!(!answer.close);
            // Without a selection, Ctrl+C copies the whole value, and Esc closes.
            let (_, copied) = h.frame(vec![Event::Copy]);
            assert_eq!(copied.as_deref(), Some("first line\nsecond"));
            let (answer, _) = h.frame(vec![escape()]);
            assert!(answer.close);
        }

        #[test]
        fn a_selection_in_hex_copies_its_rows_as_they_show() {
            let blob = Value::stored(0, &stored("4142430a", StoredType::Binary, true));
            let mut h = Harness::new(vec![blob]);
            h.frame(vec![Event::Text("h".into()), key(Key::H)]);
            h.settle();
            let at = h.at(0, 10);
            for _ in 0..2 {
                h.frame(vec![Event::PointerMoved(at), button(at, true)]);
                h.frame(vec![button(at, false)]);
            }
            let (_, copied) = h.frame(vec![Event::Copy]);
            assert_eq!(copied, Some(hex_text(&[0x41, 0x42, 0x43, 0x0a], 0, 16)));
        }
    }
}
