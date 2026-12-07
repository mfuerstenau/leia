//! A language's plural rule, from its `language.ftl` (ADR 0155 §5), as leia-i18n's `PluralRules`:
//! CLDR's syntax, restricted to integers, so that a rule copied from CLDR's chart works. For an
//! integer, the operands `n` and `i` are its absolute value and the others 0; everything from `@` on,
//! CLDR's samples, is ignored.

/// The categories a rule can be given for, in the order they are tried.
pub(crate) const CATEGORIES: [&str; 5] = ["zero", "one", "two", "few", "many"];

/// The category of every number no rule takes.
pub(crate) const OTHER: &str = "other";

const OPERANDS: [&str; 8] = ["n", "i", "v", "w", "f", "t", "c", "e"];

/// The rules of a language, by category in the order tried; none knows `other` alone.
#[derive(Debug, Default)]
pub(crate) struct PluralRules(Vec<(&'static str, Condition)>);

impl PluralRules {
    /// A language without rules, which knows `other` alone.
    pub const fn none() -> PluralRules {
        PluralRules(Vec::new())
    }

    /// The rules of the categories given, each already checked by [`Condition::parse`].
    pub fn of(rules: &[(&str, String)]) -> PluralRules {
        PluralRules(
            CATEGORIES
                .iter()
                .filter_map(|&category| {
                    let (_, rule) = rules.iter().find(|(c, _)| *c == category)?;
                    Some((category, Condition::parse(rule)?))
                })
                .collect(),
        )
    }

    /// The category of an integer: the first whose rule holds, else `other`.
    pub fn category(&self, number: i64) -> &'static str {
        let n = number.unsigned_abs();
        self.0
            .iter()
            .find(|(_, condition)| condition.test(n))
            .map_or(OTHER, |(category, _)| category)
    }
}

/// `condition = and ('or' and)*`, `and = relation ('and' relation)*`.
#[derive(Debug)]
pub(crate) struct Condition(Vec<Vec<Relation>>);

/// `relation = operand ('%' value)? ('=' | '!=') range (',' range)*`.
#[derive(Debug)]
struct Relation {
    integer: bool,
    modulus: u64,
    equal: bool,
    ranges: Vec<(u64, u64)>,
}

impl Condition {
    /// A rule's condition, or `None` if it isn't one of the grammar.
    pub fn parse(rule: &str) -> Option<Condition> {
        let rule = rule.split('@').next().unwrap_or_default();
        let tokens = tokens(rule)?;
        if tokens.is_empty() {
            return None;
        }
        let mut at = 0;
        let mut any = Vec::new();
        loop {
            let mut all = Vec::new();
            loop {
                all.push(relation(&tokens, &mut at)?);
                if !take(&tokens, &mut at, "and") {
                    break;
                }
            }
            any.push(all);
            if !take(&tokens, &mut at, "or") {
                break;
            }
        }
        (at == tokens.len()).then_some(Condition(any))
    }

    fn test(&self, n: u64) -> bool {
        self.0.iter().any(|all| all.iter().all(|r| r.test(n)))
    }
}

impl Relation {
    fn test(&self, n: u64) -> bool {
        let mut x = if self.integer { n } else { 0 };
        if self.modulus != 0 {
            x %= self.modulus;
        }
        let within = self.ranges.iter().any(|&(from, to)| from <= x && x <= to);
        within == self.equal
    }
}

fn relation(tokens: &[&str], at: &mut usize) -> Option<Relation> {
    let operand = *tokens.get(*at)?;
    *at += 1;
    if !OPERANDS.contains(&operand) {
        return None;
    }
    let mut modulus = 0;
    if take(tokens, at, "%") {
        modulus = value(tokens, at)?;
        if modulus == 0 {
            return None;
        }
    }
    let equal = if take(tokens, at, "=") {
        true
    } else if take(tokens, at, "!=") {
        false
    } else {
        return None;
    };
    let mut ranges = Vec::new();
    loop {
        let from = value(tokens, at)?;
        let to = if take(tokens, at, "..") {
            value(tokens, at)?
        } else {
            from
        };
        ranges.push((from, to));
        if !take(tokens, at, ",") {
            break;
        }
    }
    Some(Relation {
        integer: operand == "n" || operand == "i",
        modulus,
        equal,
        ranges,
    })
}

/// A value: digits that an `i64` holds, as leia-i18n's `long` does.
fn value(tokens: &[&str], at: &mut usize) -> Option<u64> {
    let token = *tokens.get(*at)?;
    *at += 1;
    if !token.bytes().next()?.is_ascii_digit() {
        return None;
    }
    token.parse::<i64>().ok().map(|v| v as u64)
}

fn take(tokens: &[&str], at: &mut usize, token: &str) -> bool {
    if tokens.get(*at) == Some(&token) {
        *at += 1;
        true
    } else {
        false
    }
}

fn tokens(rule: &str) -> Option<Vec<&str>> {
    let bytes = rule.as_bytes();
    let mut tokens = Vec::new();
    let mut i = 0;
    while i < bytes.len() {
        let c = bytes[i];
        let start = i;
        if matches!(c, b' ' | b'\t' | b'\n' | b'\r') {
            i += 1;
            continue;
        } else if c.is_ascii_digit() {
            while i < bytes.len() && bytes[i].is_ascii_digit() {
                i += 1;
            }
        } else if c.is_ascii_lowercase() {
            while i < bytes.len() && bytes[i].is_ascii_lowercase() {
                i += 1;
            }
        } else if rule[i..].starts_with("..") || rule[i..].starts_with("!=") {
            i += 2;
        } else if matches!(c, b',' | b'%' | b'=') {
            i += 1;
        } else {
            return None;
        }
        tokens.push(&rule[start..i]);
    }
    Some(tokens)
}
