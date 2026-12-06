//! How a language writes numbers, sizes and dates, from its `language.ftl` (ADR 0155 §5), as
//! leia-i18n's `Format`.

/// The separators and the date pattern: `yyyy`, `MM`, `dd`, `HH`, `mm` and `ss`, every other
/// character literal.
#[derive(Clone, Debug, PartialEq)]
pub(crate) struct Format {
    pub group: String,
    pub decimal: String,
    pub date_pattern: String,
}

const KIB: i64 = 1024;
const MIB: i64 = KIB * 1024;
const GIB: i64 = MIB * 1024;

impl Format {
    /// What a language without its own, and English without one, writes.
    pub fn built_in() -> Format {
        Format {
            group: ",".to_owned(),
            decimal: ".".to_owned(),
            date_pattern: "yyyy-MM-dd HH:mm:ss".to_owned(),
        }
    }

    /// An integer, in groups of 3 digits.
    pub fn count(&self, number: i64) -> String {
        let digits = number.unsigned_abs().to_string();
        let mut text = String::with_capacity(digits.len() * 2);
        if number < 0 {
            text.push('-');
        }
        for (i, d) in digits.chars().enumerate() {
            if i > 0 && (digits.len() - i).is_multiple_of(3) {
                text.push_str(&self.group);
            }
            text.push(d);
        }
        text
    }

    /// A size in bytes: under 1024 the bytes, else in the largest of KiB, MiB and GiB that keeps it
    /// at 1 or more, with one decimal rounded half up in integer arithmetic, so that every frontend
    /// rounds alike.
    pub fn size(&self, bytes: i64) -> String {
        if bytes < KIB {
            return format!("{} B", self.count(bytes));
        }
        let (unit, name) = if bytes < MIB {
            (KIB, "KiB")
        } else if bytes < GIB {
            (MIB, "MiB")
        } else {
            (GIB, "GiB")
        };
        let tenths = bytes / unit * 10 + (bytes % unit * 10 + unit / 2) / unit;
        format!(
            "{}{}{} {name}",
            self.count(tenths / 10),
            self.decimal,
            tenths % 10
        )
    }

    /// A time, in milliseconds since the epoch, in UTC.
    pub fn date(&self, millis: i64) -> String {
        let seconds = millis.div_euclid(1000);
        let (year, month, day) = civil(seconds.div_euclid(86_400));
        let of_day = seconds.rem_euclid(86_400);
        let fields = [
            ("MM", month),
            ("dd", day),
            ("HH", of_day / 3600),
            ("mm", of_day / 60 % 60),
            ("ss", of_day % 60),
        ];
        let mut text = String::new();
        let mut rest = self.date_pattern.as_str();
        'pattern: while let Some(c) = rest.chars().next() {
            if let Some(after) = rest.strip_prefix("yyyy") {
                if year < 0 {
                    text.push('-');
                }
                text.push_str(&format!("{:04}", year.unsigned_abs()));
                rest = after;
                continue;
            }
            for (token, value) in fields {
                if let Some(after) = rest.strip_prefix(token) {
                    text.push_str(&format!("{value:02}"));
                    rest = after;
                    continue 'pattern;
                }
            }
            text.push(c);
            rest = &rest[c.len_utf8()..];
        }
        text
    }
}

/// The proleptic Gregorian year, month and day of a day since the epoch (Howard Hinnant's
/// `civil_from_days`).
fn civil(days: i64) -> (i64, i64, i64) {
    let z = days + 719_468;
    let era = z.div_euclid(146_097);
    let doe = z.rem_euclid(146_097);
    let yoe = (doe - doe / 1460 + doe / 36_524 - doe / 146_096) / 365;
    let doy = doe - (365 * yoe + yoe / 4 - yoe / 100);
    let mp = (5 * doy + 2) / 153;
    let day = doy - (153 * mp + 2) / 5 + 1;
    let month = if mp < 10 { mp + 3 } else { mp - 9 };
    let year = yoe + era * 400 + i64::from(month <= 2);
    (year, month, day)
}
