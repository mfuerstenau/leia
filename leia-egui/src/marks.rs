//! A text with a search's matches marked, as the viewer marks them: the amber at a third behind
//! each match. The matches are UTF-8 byte ranges (leia's ADR 0027, ADR 0042), of the whole value;
//! a snippet starts at a byte offset into it.

use std::ops::Range;

use egui::{
    Color32, FontId, TextFormat,
    text::{LayoutJob, TextWrapping},
};

use crate::protocol::{MatchSpan, Snippet};
use leia_widgets::theme::c;

/// The byte ranges of `spans` in a text that starts at byte `start` of its value and is `len`
/// bytes long: cut to the text, the ones outside it left out, in order.
pub fn ranges(spans: &[MatchSpan], start: usize, len: usize) -> Vec<Range<usize>> {
    let mut out: Vec<Range<usize>> = spans
        .iter()
        .filter_map(|s| {
            let a = usize::try_from(s.start).ok()?.checked_sub(start)?;
            let b = usize::try_from(s.end).ok()?.saturating_sub(start).min(len);
            (a < b).then_some(a..b)
        })
        .collect();
    out.sort_by_key(|r| r.start);
    out
}

/// `text` with `marks` marked, on one line cut with an ellipsis where it doesn't fit, or wrapped.
pub fn job(text: &str, marks: &[Range<usize>], size: f32, color: Color32, wrap: bool) -> LayoutJob {
    let mut job = LayoutJob::default();
    let font = FontId::proportional(size);
    let plain = TextFormat::simple(font.clone(), color);
    let marked = TextFormat {
        background: c().amber.gamma_multiply(0.35),
        ..TextFormat::simple(font, c().fg)
    };
    let mut at = 0;
    for mark in marks {
        let (a, b) = (floor(text, mark.start.max(at)), floor(text, mark.end));
        if a >= b {
            continue;
        }
        if a > at {
            job.append(&text[at..a], 0.0, plain.clone());
        }
        job.append(&text[a..b], 0.0, marked.clone());
        at = b;
    }
    if at < text.len() {
        job.append(&text[at..], 0.0, plain);
    }
    if !wrap {
        job.wrap = TextWrapping::truncate_at_width(f32::INFINITY);
    }
    job
}

/// A snippet of a value with its matches marked, and `…` where the value goes on: before it unless
/// it starts the value, after it if it ends before `value_len` (in bytes; none if unknown). Its line
/// breaks and tabs show as `↵` and `→`, so that it stays one line.
pub fn snippet(
    snippet: &Snippet,
    spans: &[MatchSpan],
    value_len: Option<usize>,
    size: f32,
    color: Color32,
) -> LayoutJob {
    let start = usize::try_from(snippet.start).unwrap_or(0);
    let text = one_line(&snippet.text);
    let marks = ranges(spans, start, text.len());
    let mut job = LayoutJob::default();
    let dim = TextFormat::simple(FontId::proportional(size), c().faint_fg);
    if start > 0 {
        job.append("…", 0.0, dim.clone());
    }
    append(&mut job, self::job(&text, &marks, size, color, false));
    if value_len.is_some_and(|len| start + snippet.text.len() < len) {
        job.append("…", 0.0, dim);
    }
    job.wrap = TextWrapping::truncate_at_width(f32::INFINITY);
    job
}

/// A text on one line: a line break or a tab becomes a space, each one byte as they are, so that
/// the matches' byte offsets still fit.
fn one_line(text: &str) -> String {
    text.chars()
        .map(|ch| {
            if ch == '\n' || ch == '\r' || ch == '\t' {
                ' '
            } else {
                ch
            }
        })
        .collect()
}

/// Appends the text of `from` to `job`, each section with its format.
pub fn append(job: &mut LayoutJob, from: LayoutJob) {
    for section in &from.sections {
        job.append(text_of(&from, section), 0.0, section.format.clone());
    }
}

/// A section's text.
pub fn text_of<'a>(job: &'a LayoutJob, section: &egui::text::LayoutSection) -> &'a str {
    &job.text[section.byte_range.start.0..section.byte_range.end.0]
}

/// The nearest character boundary at or before `at`.
fn floor(text: &str, at: usize) -> usize {
    let mut at = at.min(text.len());
    while !text.is_char_boundary(at) {
        at -= 1;
    }
    at
}

#[cfg(test)]
mod tests {
    use super::*;

    fn span(start: i32, end: i32) -> MatchSpan {
        MatchSpan { start, end }
    }

    #[test]
    fn the_ranges_are_cut_to_the_text_and_in_order() {
        let spans = [span(30, 34), span(10, 14), span(2, 6), span(18, 40)];
        assert_eq!(ranges(&spans, 8, 20), vec![2..6, 10..20]);
    }

    #[test]
    fn a_mark_is_found_by_bytes_in_text_with_wide_characters() {
        // "東京 the lamp": 東 and 京 are three bytes each, so lamp is at bytes 11 to 15.
        let lamp = vec![Range { start: 11, end: 15 }];
        let job = job("東京 the lamp", &lamp, 12.0, Color32::WHITE, false);
        let texts: Vec<&str> = job.sections.iter().map(|s| text_of(&job, s)).collect();
        assert_eq!(texts, vec!["東京 the ", "lamp"]);
    }

    #[test]
    fn a_snippet_says_where_its_value_goes_on() {
        let snip = Snippet {
            start: 4,
            text: "red\nlamp".into(),
        };
        let job = snippet(&snip, &[span(8, 12)], Some(40), 12.0, Color32::WHITE);
        assert_eq!(job.text, "…red lamp…");
        assert_eq!(job.sections.len(), 4);
        let at_end = snippet(&snip, &[], Some(12), 12.0, Color32::WHITE);
        assert_eq!(at_end.text, "…red lamp");
    }

    #[test]
    fn a_mark_inside_a_character_is_moved_to_its_start() {
        let inside = vec![Range { start: 1, end: 3 }];
        let job = job("ä lamp", &inside, 12.0, Color32::WHITE, false);
        assert_eq!(job.sections.len(), 2);
        assert_eq!(text_of(&job, &job.sections[0]), "ä ");
    }
}
