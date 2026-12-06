//! The parser of leia's subset of Fluent (ADR 0155 §3), the same as leia-i18n's `FtlParser` in Java,
//! in two steps per entry:
//!
//! 1. Fluent's grammar, ported from the structure of `fluent-syntax` 0.12's parser, so that what it
//!    reads as Junk is broken here too, with the line where its Junk starts: the entry's;
//! 2. the subset's own checks, in this order: the id twice, an attribute twice, the patterns (the
//!    value, then each attribute, each in document order), then a `language-plural-*` as a rule.
//!
//! The first problem breaks the file whole. The fixture `i18n-cases.json` keeps the two alike.

use super::{Reason, plural};

/// The prefix of a plural rule's message in `language.ftl` (ADR 0155 §5).
pub(crate) const PLURAL_PREFIX: &str = "language-plural-";

/// A file's messages and terms, in the file's order.
#[derive(Debug, Default)]
pub(crate) struct Resource {
    pub messages: Vec<Message>,
    pub terms: Vec<Term>,
}

/// A message: a value, attributes, or both.
#[derive(Debug)]
pub(crate) struct Message {
    pub id: String,
    pub value: Option<Pattern>,
    pub attributes: Vec<(String, Pattern)>,
}

impl Message {
    pub fn attribute(&self, name: &str) -> Option<&Pattern> {
        self.attributes
            .iter()
            .find(|(id, _)| id == name)
            .map(|(_, pattern)| pattern)
    }
}

/// A term, whose attributes are notes that nothing can reference, so they aren't kept.
#[derive(Debug)]
pub(crate) struct Term {
    pub id: String,
    pub value: Pattern,
}

/// A text with its placeables, dedented as Fluent does.
#[derive(Debug)]
pub(crate) struct Pattern(pub Vec<Element>);

#[derive(Debug)]
pub(crate) enum Element {
    Text(String),
    Placeable(Expression),
}

/// What a placeable holds. The parser takes all of Fluent's; the subset refuses some.
#[derive(Debug)]
pub(crate) enum Expression {
    /// `"text"`, its escapes as written.
    StringLiteral(String),
    /// `5`, `-1.5`: refused but as an integer variant key.
    NumberLiteral,
    Variable(String),
    Message {
        id: String,
        attribute: Option<String>,
    },
    Term {
        id: String,
        attribute: Option<String>,
        arguments: bool,
    },
    /// `FUNCTION(...)`: refused.
    Function,
    Nested(Box<Expression>),
    Select {
        selector: Box<Expression>,
        variants: Vec<Variant>,
    },
}

/// A variant of a select: its key as written, whether that is a number literal, and whether it is
/// the default.
#[derive(Debug)]
pub(crate) struct Variant {
    pub key: String,
    pub number: bool,
    pub value: Pattern,
    pub fallback: bool,
}

/// The resource of a file's text, or the line where the entry starts that breaks it, and why.
pub(crate) fn parse(text: &str) -> Result<Resource, (usize, Reason)> {
    let text = text.strip_prefix('\u{feff}').unwrap_or(text);
    let source = text.replace("\r\n", "\n");
    Parser {
        src: source.as_bytes(),
        text: &source,
        ptr: 0,
    }
    .resource()
}

/// What Fluent reads as Junk: the entry is broken, for the reason given.
type Junk<T> = Result<T, Reason>;

struct Parser<'a> {
    src: &'a [u8],
    text: &'a str,
    ptr: usize,
}

#[derive(Clone, Copy, PartialEq)]
enum Role {
    InitialLineStart,
    LineStart,
    Continuation,
}

enum Placeholder {
    Text {
        start: usize,
        end: usize,
        indent: usize,
        role: Role,
    },
    Placeable(Expression),
}

impl Parser<'_> {
    fn resource(&mut self) -> Result<Resource, (usize, Reason)> {
        let mut resource = Resource::default();
        self.skip_blank_block();
        while self.ptr < self.src.len() {
            let entry_start = self.ptr;
            let text = self.text;
            match self.entry(&mut resource) {
                Err(reason) | Ok(Some(reason)) => {
                    return Err((text[..entry_start].matches('\n').count() + 1, reason));
                }
                Ok(None) => {}
            }
            self.skip_blank_block();
        }
        Ok(resource)
    }

    /// Parses an entry, and adds it unless the subset refuses it: then the reason.
    fn entry(&mut self, resource: &mut Resource) -> Junk<Option<Reason>> {
        if self.peek() == Some(b'#') {
            self.comment()?;
            return Ok(None);
        }
        let term = self.take(b'-');
        let id = self.identifier()?;
        self.skip_blank_inline();
        self.expect(b'=')?;
        if term {
            self.skip_blank_inline();
        }
        let value = self.pattern()?;
        self.skip_blank_block();
        let attributes = self.attributes();
        if value.is_none() && (term || attributes.is_empty()) {
            return Err(Reason::Syntax);
        }
        let duplicate = if term {
            resource.terms.iter().any(|t| t.id == id)
        } else {
            resource.messages.iter().any(|m| m.id == id)
        };
        if duplicate {
            return Ok(Some(Reason::Duplicate));
        }
        for (i, (name, _)) in attributes.iter().enumerate() {
            if attributes[..i].iter().any(|(other, _)| other == name) {
                return Ok(Some(Reason::Duplicate));
            }
        }
        let refused = value
            .iter()
            .chain(attributes.iter().map(|(_, p)| p))
            .find_map(check_pattern);
        if refused.is_some() {
            return Ok(refused);
        }
        if !term
            && let Some(category) = id.strip_prefix(PLURAL_PREFIX)
            && let Some(reason) = check_plural_rule(category, value.as_ref())
        {
            return Ok(Some(reason));
        }
        if term {
            // Checked above: a term without a value is Junk.
            let value = value.ok_or(Reason::Syntax)?;
            resource.terms.push(Term { id, value });
        } else {
            resource.messages.push(Message {
                id,
                value,
                attributes,
            });
        }
        Ok(None)
    }

    fn comment(&mut self) -> Junk<()> {
        let mut level = 0;
        let mut first = true;
        while self.ptr < self.src.len() {
            let line_start = self.ptr;
            let mut line_level = 0;
            while line_level < 3 && self.peek() == Some(b'#') {
                self.ptr += 1;
                line_level += 1;
            }
            if line_level == 0 || (level != 0 && line_level != level) {
                self.ptr = line_start;
                return Ok(());
            }
            level = line_level;
            if self.ptr == self.src.len() {
                return Ok(());
            }
            if self.peek() != Some(b'\n') {
                if self.peek() != Some(b' ') {
                    if first {
                        return Err(Reason::Syntax);
                    }
                    self.ptr = line_start;
                    return Ok(());
                }
                while self.ptr < self.src.len() && self.peek() != Some(b'\n') {
                    self.ptr += 1;
                }
            }
            first = false;
            self.take(b'\n');
        }
        Ok(())
    }

    fn attributes(&mut self) -> Vec<(String, Pattern)> {
        let mut attributes = Vec::new();
        loop {
            let line_start = self.ptr;
            self.skip_blank_inline();
            if !self.take(b'.') {
                self.ptr = line_start;
                return attributes;
            }
            match self.attribute() {
                Ok(attribute) => attributes.push(attribute),
                Err(_) => {
                    // As Fluent does: the attribute's line then starts an entry of its own, Junk.
                    self.ptr = line_start;
                    return attributes;
                }
            }
        }
    }

    fn attribute(&mut self) -> Junk<(String, Pattern)> {
        let id = self.identifier()?;
        self.skip_blank_inline();
        self.expect(b'=')?;
        let value = self.pattern()?.ok_or(Reason::Syntax)?;
        Ok((id, value))
    }

    fn pattern(&mut self) -> Junk<Option<Pattern>> {
        let mut elements = Vec::new();
        let mut last_non_blank = None;
        let mut common_indent: Option<usize> = None;
        self.skip_blank_inline();
        let mut role = if self.take(b'\n') {
            self.skip_blank_block();
            Role::LineStart
        } else {
            Role::InitialLineStart
        };
        while self.ptr < self.src.len() {
            if self.take(b'{') {
                if role == Role::LineStart {
                    common_indent = Some(0);
                }
                let expression = self.placeable()?;
                last_non_blank = Some(elements.len());
                elements.push(Placeholder::Placeable(expression));
                role = Role::Continuation;
                continue;
            }
            let slice_start = self.ptr;
            let mut indent = 0;
            if role == Role::LineStart {
                indent = self.skip_blank_inline();
                let Some(b) = self.peek() else { break };
                if indent == 0 {
                    if b != b'\r' && b != b'\n' {
                        break;
                    }
                } else if matches!(b, b'.' | b'}' | b'[' | b'*') {
                    self.ptr = slice_start;
                    break;
                }
            }
            let start = self.ptr;
            let stop = self.src[start..]
                .iter()
                .position(|b| matches!(b, b'\n' | b'{' | b'}'))
                .map_or(self.src.len(), |p| start + p);
            if self.src.get(stop) == Some(&b'}') {
                return Err(Reason::Syntax);
            }
            let blank = self.src[start..stop].iter().all(|&b| b == b' ');
            let line_feed = self.src.get(stop) == Some(&b'\n');
            let end = if line_feed { stop + 1 } else { stop };
            self.ptr = end;
            if start != end {
                if role == Role::LineStart && !blank {
                    common_indent = Some(common_indent.map_or(indent, |c| c.min(indent)));
                }
                if role != Role::LineStart || !blank || line_feed {
                    if !blank {
                        last_non_blank = Some(elements.len());
                    }
                    elements.push(Placeholder::Text {
                        start: slice_start,
                        end,
                        indent,
                        role,
                    });
                }
            }
            role = if line_feed {
                Role::LineStart
            } else {
                Role::Continuation
            };
        }
        let Some(last_non_blank) = last_non_blank else {
            return Ok(None);
        };
        let pattern = elements
            .into_iter()
            .take(last_non_blank + 1)
            .enumerate()
            .map(|(i, element)| match element {
                Placeholder::Placeable(expression) => Element::Placeable(expression),
                Placeholder::Text {
                    start,
                    end,
                    indent,
                    role,
                } => {
                    let from = if role == Role::LineStart {
                        start + common_indent.map_or(indent, |c| indent.min(c))
                    } else {
                        start
                    };
                    let value = &self.text[from..end];
                    let value = if i == last_non_blank {
                        value.trim_end_matches([' ', '\r', '\n'])
                    } else {
                        value
                    };
                    Element::Text(value.to_owned())
                }
            })
            .collect();
        Ok(Some(Pattern(pattern)))
    }

    fn placeable(&mut self) -> Junk<Expression> {
        self.skip_blank();
        let expression = self.expression()?;
        self.skip_blank_inline();
        self.expect(b'}')?;
        if matches!(
            expression,
            Expression::Term {
                attribute: Some(_),
                ..
            }
        ) {
            return Err(Reason::TermAttribute);
        }
        Ok(expression)
    }

    fn expression(&mut self) -> Junk<Expression> {
        let expression = self.inline_expression(false)?;
        self.skip_blank();
        if self.peek() != Some(b'-') || self.src.get(self.ptr + 1) != Some(&b'>') {
            if matches!(
                expression,
                Expression::Term {
                    attribute: Some(_),
                    ..
                }
            ) {
                return Err(Reason::TermAttribute);
            }
            return Ok(expression);
        }
        match expression {
            Expression::Message { .. }
            | Expression::Term {
                attribute: None, ..
            }
            | Expression::Nested(_) => return Err(Reason::Selector),
            _ => {}
        }
        self.ptr += 2;
        self.skip_blank_inline();
        if !self.take(b'\n') {
            return Err(Reason::Syntax);
        }
        self.skip_blank();
        Ok(Expression::Select {
            selector: Box::new(expression),
            variants: self.variants()?,
        })
    }

    fn inline_expression(&mut self, only_literal: bool) -> Junk<Expression> {
        match self.peek() {
            Some(b'"') => {
                self.ptr += 1;
                let start = self.ptr;
                while let Some(b) = self.peek() {
                    match b {
                        b'\\' => match self.src.get(self.ptr + 1) {
                            Some(b'\\' | b'{' | b'"') => self.ptr += 2,
                            Some(b'u') => {
                                self.ptr += 2;
                                self.skip_hex(4)?;
                            }
                            Some(b'U') => {
                                self.ptr += 2;
                                self.skip_hex(6)?;
                            }
                            _ => return Err(Reason::Syntax),
                        },
                        b'"' => break,
                        b'\n' => return Err(Reason::Syntax),
                        _ => self.ptr += 1,
                    }
                }
                self.expect(b'"')?;
                Ok(Expression::StringLiteral(
                    self.text[start..self.ptr - 1].to_owned(),
                ))
            }
            Some(b) if b.is_ascii_digit() => {
                self.number_literal()?;
                Ok(Expression::NumberLiteral)
            }
            Some(b'-') if !only_literal => {
                self.ptr += 1;
                if self.peek().is_some_and(|b| b.is_ascii_alphabetic()) {
                    let id = self.identifier()?;
                    let attribute = self.attribute_accessor()?;
                    let arguments = self.call_arguments()?;
                    Ok(Expression::Term {
                        id,
                        attribute,
                        arguments,
                    })
                } else {
                    self.ptr -= 1;
                    self.number_literal()?;
                    Ok(Expression::NumberLiteral)
                }
            }
            Some(b'$') if !only_literal => {
                self.ptr += 1;
                Ok(Expression::Variable(self.identifier()?))
            }
            Some(b) if b.is_ascii_alphabetic() => {
                let id = self.identifier()?;
                if self.call_arguments()? {
                    let callee = id.bytes().all(|c| {
                        c.is_ascii_uppercase() || c.is_ascii_digit() || c == b'_' || c == b'-'
                    });
                    if !callee {
                        return Err(Reason::Function);
                    }
                    return Ok(Expression::Function);
                }
                let attribute = self.attribute_accessor()?;
                Ok(Expression::Message { id, attribute })
            }
            Some(b'{') if !only_literal => {
                self.ptr += 1;
                Ok(Expression::Nested(Box::new(self.placeable()?)))
            }
            _ => Err(Reason::Syntax),
        }
    }

    /// Fluent's call arguments, if any, parsed only to find their end: the subset refuses every call.
    fn call_arguments(&mut self) -> Junk<bool> {
        self.skip_blank();
        if !self.take(b'(') {
            return Ok(false);
        }
        let mut named: Vec<String> = Vec::new();
        self.skip_blank();
        while self.ptr < self.src.len() {
            if self.peek() == Some(b')') {
                break;
            }
            let argument = self.inline_expression(false)?;
            let mut is_named = false;
            if let Expression::Message {
                id,
                attribute: None,
            } = argument
            {
                self.skip_blank();
                if self.peek() == Some(b':') {
                    if named.contains(&id) {
                        return Err(Reason::Syntax);
                    }
                    named.push(id);
                    self.ptr += 1;
                    self.skip_blank();
                    self.inline_expression(true)?;
                    is_named = true;
                }
            }
            if !is_named && !named.is_empty() {
                return Err(Reason::Syntax);
            }
            self.skip_blank();
            self.take(b',');
            self.skip_blank();
        }
        self.expect(b')')?;
        Ok(true)
    }

    fn variants(&mut self) -> Junk<Vec<Variant>> {
        let mut variants = Vec::new();
        let mut has_default = false;
        loop {
            let fallback = self.take(b'*');
            if fallback {
                if has_default {
                    return Err(Reason::NoDefault);
                }
                has_default = true;
            }
            if !self.take(b'[') {
                break;
            }
            self.skip_blank();
            let number = self.peek().is_some_and(|b| b.is_ascii_digit() || b == b'-');
            let key = if number {
                self.number_literal()?
            } else {
                self.identifier()?
            };
            self.skip_blank();
            self.expect(b']')?;
            let value = self.pattern()?.ok_or(Reason::Syntax)?;
            variants.push(Variant {
                key,
                number,
                value,
                fallback,
            });
            self.skip_blank();
        }
        if !has_default {
            return Err(Reason::NoDefault);
        }
        Ok(variants)
    }

    fn number_literal(&mut self) -> Junk<String> {
        let start = self.ptr;
        self.take(b'-');
        self.skip_digits()?;
        if self.take(b'.') {
            self.skip_digits()?;
        }
        Ok(self.text[start..self.ptr].to_owned())
    }

    fn skip_digits(&mut self) -> Junk<()> {
        let start = self.ptr;
        while self.peek().is_some_and(|b| b.is_ascii_digit()) {
            self.ptr += 1;
        }
        if start == self.ptr {
            return Err(Reason::Syntax);
        }
        Ok(())
    }

    fn skip_hex(&mut self, count: usize) -> Junk<()> {
        for _ in 0..count {
            if !self.peek().is_some_and(|b| b.is_ascii_hexdigit()) {
                return Err(Reason::Syntax);
            }
            self.ptr += 1;
        }
        Ok(())
    }

    fn attribute_accessor(&mut self) -> Junk<Option<String>> {
        if self.take(b'.') {
            Ok(Some(self.identifier()?))
        } else {
            Ok(None)
        }
    }

    fn identifier(&mut self) -> Junk<String> {
        if !self.peek().is_some_and(|b| b.is_ascii_alphabetic()) {
            return Err(Reason::Syntax);
        }
        let start = self.ptr;
        self.ptr += 1;
        while self
            .peek()
            .is_some_and(|b| b.is_ascii_alphanumeric() || b == b'-' || b == b'_')
        {
            self.ptr += 1;
        }
        Ok(self.text[start..self.ptr].to_owned())
    }

    fn expect(&mut self, b: u8) -> Junk<()> {
        if self.take(b) {
            Ok(())
        } else {
            Err(Reason::Syntax)
        }
    }

    fn take(&mut self, b: u8) -> bool {
        if self.peek() == Some(b) {
            self.ptr += 1;
            true
        } else {
            false
        }
    }

    fn peek(&self) -> Option<u8> {
        self.src.get(self.ptr).copied()
    }

    fn skip_blank_inline(&mut self) -> usize {
        let start = self.ptr;
        while self.peek() == Some(b' ') {
            self.ptr += 1;
        }
        self.ptr - start
    }

    fn skip_blank_block(&mut self) {
        loop {
            let start = self.ptr;
            self.skip_blank_inline();
            if !self.take(b'\n') {
                self.ptr = start;
                return;
            }
        }
    }

    fn skip_blank(&mut self) {
        while matches!(self.peek(), Some(b' ' | b'\n')) {
            self.ptr += 1;
        }
    }
}

/// The first construct of the pattern that the subset refuses, in document order.
fn check_pattern(pattern: &Pattern) -> Option<Reason> {
    pattern.0.iter().find_map(|element| match element {
        Element::Placeable(expression) => check_expression(expression, false),
        Element::Text(_) => None,
    })
}

fn check_expression(expression: &Expression, selector: bool) -> Option<Reason> {
    match expression {
        Expression::Function => Some(Reason::Function),
        Expression::NumberLiteral => Some(Reason::NumberLiteral),
        Expression::Term {
            attribute,
            arguments,
            ..
        } => {
            if *arguments {
                Some(Reason::TermArguments)
            } else if selector && attribute.is_some() {
                Some(Reason::TermAttribute)
            } else {
                None
            }
        }
        Expression::StringLiteral(raw) => {
            if unescape(raw).is_none() {
                Some(Reason::Syntax)
            } else if selector {
                Some(Reason::Selector)
            } else {
                None
            }
        }
        Expression::Variable(_) | Expression::Message { .. } => None,
        Expression::Nested(inner) => check_expression(inner, false),
        Expression::Select { selector, variants } => {
            if let Some(reason) = check_expression(selector, true) {
                return Some(reason);
            }
            if !variants.iter().any(|v| v.fallback) {
                return Some(Reason::NoDefault);
            }
            variants.iter().find_map(|variant| {
                if variant.number && integer(&variant.key).is_none() {
                    Some(Reason::NumberLiteral)
                } else {
                    check_pattern(&variant.value)
                }
            })
        }
    }
}

/// An integer's value: `-?[0-9]+` that an `i64` holds. No plus sign and no digits but ASCII's, as
/// leia-i18n reads them too; a variant key and an argument's value alike.
pub(crate) fn integer(text: &str) -> Option<i64> {
    let digits = text.strip_prefix('-').unwrap_or(text);
    if digits.is_empty() || !digits.bytes().all(|b| b.is_ascii_digit()) {
        return None;
    }
    text.parse().ok()
}

/// A string literal's value, or `None` for an escape the subset doesn't take: `\{`, which Fluent still
/// parses, and a code point that is a surrogate or beyond Unicode. The parser refused every other.
pub(crate) fn unescape(raw: &str) -> Option<String> {
    let mut value = String::with_capacity(raw.len());
    let mut chars = raw.chars();
    while let Some(c) = chars.next() {
        if c != '\\' {
            value.push(c);
            continue;
        }
        match chars.next()? {
            escaped @ ('\\' | '"') => value.push(escaped),
            escaped @ ('u' | 'U') => {
                let digits = if escaped == 'u' { 4 } else { 6 };
                let hex: String = chars.by_ref().take(digits).collect();
                value.push(char::from_u32(u32::from_str_radix(&hex, 16).ok()?)?);
            }
            _ => return None,
        }
    }
    Some(value)
}

/// Whether a `language-plural-*` is a rule of its category (ADR 0155 §5): `other` is ignored, and any
/// other category than CLDR's, a value with a placeable, or a rule that doesn't parse breaks the file.
fn check_plural_rule(category: &str, value: Option<&Pattern>) -> Option<Reason> {
    if category == plural::OTHER {
        return None;
    }
    if !plural::CATEGORIES.contains(&category) {
        return Some(Reason::PluralRule);
    }
    match value.and_then(text) {
        Some(rule) if plural::Condition::parse(&rule).is_some() => None,
        _ => Some(Reason::PluralRule),
    }
}

/// A pattern of text alone as its text, or `None` if it has a placeable.
pub(crate) fn text(pattern: &Pattern) -> Option<String> {
    pattern
        .0
        .iter()
        .map(|element| match element {
            Element::Text(value) => Some(value.as_str()),
            Element::Placeable(_) => None,
        })
        .collect()
}
