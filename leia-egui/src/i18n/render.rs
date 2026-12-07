//! Renders a message in a language (ADR 0155 §4, §5), as leia-i18n's `Renderer`: a key and each
//! reference it makes are looked up in the language, then in English; the plural category comes
//! from the rule of the language the message came from, and numbers, sizes and dates are written as
//! the chosen language writes them.

use super::format::Format;
use super::parse::{self, Element, Expression, Pattern, Variant};
use super::{Arg, ArgKind, Locales};

/// How deep references nest: a deeper one shows as `{id}`, as a cycle does.
pub(crate) const MAX_DEPTH: usize = 10;

pub(crate) struct Renderer<'a> {
    pub locales: &'a Locales,
    pub chain: Vec<&'a str>,
    pub format: &'a Format,
}

/// A pattern found, and the language it came from.
struct Found<'a> {
    pattern: &'a Pattern,
    code: &'a str,
}

impl<'a> Renderer<'a> {
    pub fn new(locales: &'a Locales, code: &'a str, format: &'a Format) -> Renderer<'a> {
        let chain = if code == "en" {
            vec!["en"]
        } else {
            vec![code, "en"]
        };
        Renderer {
            locales,
            chain,
            format,
        }
    }

    /// The key's text, `id` or `id.attribute`, or `None` if neither language has it.
    pub fn render(&self, key: &str, args: &[Arg]) -> Option<String> {
        let found = self.message(key)?;
        let mut stack = vec![key.to_owned()];
        let mut text = String::new();
        self.pattern(&mut text, &found, args, &mut stack);
        Some(text)
    }

    fn message(&self, key: &str) -> Option<Found<'a>> {
        let (id, attribute) = match key.split_once('.') {
            Some((id, attribute)) => (id, Some(attribute)),
            None => (key, None),
        };
        self.chain.iter().find_map(|&code| {
            let message = self.locales.message(code, id)?;
            let pattern = match attribute {
                None => message.value.as_ref()?,
                Some(attribute) => message.attribute(attribute)?,
            };
            Some(Found { pattern, code })
        })
    }

    fn term(&self, id: &str) -> Option<Found<'a>> {
        self.chain.iter().find_map(|&code| {
            let term = self.locales.term(code, id)?;
            Some(Found {
                pattern: &term.value,
                code,
            })
        })
    }

    fn pattern(&self, text: &mut String, found: &Found, args: &[Arg], stack: &mut Vec<String>) {
        for element in &found.pattern.0 {
            match element {
                Element::Text(value) => text.push_str(value),
                Element::Placeable(expression) => {
                    self.expression(text, expression, found.code, args, stack);
                }
            }
        }
    }

    fn expression(
        &self,
        text: &mut String,
        expression: &Expression,
        code: &str,
        args: &[Arg],
        stack: &mut Vec<String>,
    ) {
        match expression {
            Expression::StringLiteral(raw) => {
                text.push_str(&parse::unescape(raw).unwrap_or_default());
            }
            Expression::Variable(name) => match arg(args, name) {
                Some(arg) => text.push_str(&self.argument(arg)),
                None => text.push_str(&format!("{{${name}}}")),
            },
            Expression::Message { id, attribute } => {
                let key = match attribute {
                    Some(attribute) => format!("{id}.{attribute}"),
                    None => id.clone(),
                };
                let found = self.message(&key);
                self.reference(text, key, found, args, stack);
            }
            Expression::Term { id, .. } => {
                let found = self.term(id);
                self.reference(text, format!("-{id}"), found, &[], stack);
            }
            Expression::Nested(inner) => self.expression(text, inner, code, args, stack),
            Expression::Select { selector, variants } => {
                if let Some(variant) = self.variant(selector, variants, code, args) {
                    let found = Found {
                        pattern: &variant.value,
                        code,
                    };
                    self.pattern(text, &found, args, stack);
                }
            }
            // Refused by the subset before a resource is kept.
            Expression::NumberLiteral | Expression::Function => {}
        }
    }

    fn reference(
        &self,
        text: &mut String,
        key: String,
        found: Option<Found>,
        args: &[Arg],
        stack: &mut Vec<String>,
    ) {
        match found {
            Some(found) if !stack.contains(&key) && stack.len() <= MAX_DEPTH => {
                stack.push(key);
                self.pattern(text, &found, args, stack);
                stack.pop();
            }
            _ => text.push_str(&format!("{{{key}}}")),
        }
    }

    /// As the language shows an argument; a number that isn't an integer verbatim.
    pub fn argument(&self, arg: &Arg) -> String {
        let number = parse::integer(&arg.value);
        match (arg.kind, number) {
            (ArgKind::Number, Some(n)) => self.format.count(n),
            (ArgKind::Size, Some(n)) => self.format.size(n),
            (ArgKind::Date, Some(n)) => self.format.date(n),
            (ArgKind::Key, _) => self
                .render(&arg.value, &[])
                .unwrap_or_else(|| arg.value.clone()),
            _ => arg.value.clone(),
        }
    }

    /// The variant a select takes: on a number or size, the integer key equal to it, then its
    /// category by the rule of the message's language; on anything else, the key as written equal to
    /// it; then the default.
    fn variant<'v>(
        &self,
        selector: &Expression,
        variants: &'v [Variant],
        code: &str,
        args: &[Arg],
    ) -> Option<&'v Variant> {
        let fallback = variants.iter().find(|v| v.fallback);
        let Expression::Variable(name) = selector else {
            return fallback;
        };
        let Some(arg) = arg(args, name) else {
            return fallback;
        };
        let number = match arg.kind {
            ArgKind::Number | ArgKind::Size => parse::integer(&arg.value),
            _ => None,
        };
        let chosen = match number {
            Some(n) => variants
                .iter()
                .find(|v| v.number && parse::integer(&v.key) == Some(n))
                .or_else(|| {
                    let category = self.locales.plural(code).category(n);
                    variants.iter().find(|v| !v.number && v.key == category)
                }),
            None => variants.iter().find(|v| v.key == arg.value),
        };
        chosen.or(fallback)
    }
}

/// The first argument of the name.
fn arg<'a>(args: &'a [Arg], name: &str) -> Option<&'a Arg> {
    args.iter().find(|a| a.name == name)
}
