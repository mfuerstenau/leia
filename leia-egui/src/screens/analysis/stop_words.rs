//! The auto stop words dialog (feature AN-5): the threshold and the fields to look in, the search
//! as a job while it runs, and the words it found per field. The search is the session's, which
//! keeps it whether the dialog is open or not (leia's ADR 0144 §5); the dialog keeps only what is
//! being chosen.

use egui::{Align, Key, Layout, Modifiers, Ui};

use crate::{
    i18n::Arg,
    protocol::{AnalysisView, AutoStopWords},
    shell,
    widgets::jobs::{Job, job_row},
    words,
};
use leia_widgets::{
    field::TextField,
    icons,
    theme::{self, Variant, c},
};

const WIDTH: f32 = 600.0;
/// How many of a field's words are listed, before "…".
const SHOWN_WORDS: usize = 200;

/// What the dialog asks of the session in a frame.
#[derive(Debug, Default, PartialEq)]
pub struct Answer {
    /// Find the stop words of these fields (all indexed ones for none), over a threshold: a
    /// document frequency, or a fraction of the documents.
    pub start: Option<Start>,
    pub stop: bool,
    pub clear: bool,
    pub closed: bool,
}

#[derive(Debug, PartialEq)]
pub struct Start {
    pub fields: Vec<String>,
    pub max_doc_freq: Option<i32>,
    pub max_fraction: Option<f64>,
}

pub struct StopWordsForm {
    /// The threshold as a percentage of the documents, else as a document frequency.
    percent: bool,
    value: String,
    /// The fields chosen; none for every indexed field.
    chosen: Vec<String>,
    error: Option<String>,
}

impl StopWordsForm {
    /// The dialog, the fields that the last search found words in chosen if they weren't all.
    pub fn new(view: &AnalysisView) -> Self {
        let chosen = view
            .stop_words
            .found
            .as_ref()
            .map(|found| {
                found
                    .fields
                    .iter()
                    .map(|f| f.field.clone())
                    .collect::<Vec<_>>()
            })
            .filter(|found| found.len() < view.fields.len())
            .unwrap_or_default();
        Self {
            percent: true,
            value: "40".into(),
            chosen,
            error: None,
        }
    }

    /// The search to start, as chosen; or why the threshold can't be read.
    pub fn start(&self, tr: &crate::i18n::Tr) -> Result<Start, String> {
        let value = self.value.trim();
        let fields = self.chosen.clone();
        if self.percent {
            match value.parse::<f64>() {
                Ok(p) if (0.0..=100.0).contains(&p) => Ok(Start {
                    fields,
                    max_doc_freq: None,
                    max_fraction: Some(p / 100.0),
                }),
                _ => Err(tr.t("gui-stop-words-percentage")),
            }
        } else {
            match value.parse::<i32>() {
                Ok(n) if n >= 0 => Ok(Start {
                    fields,
                    max_doc_freq: Some(n),
                    max_fraction: None,
                }),
                _ => Err(tr.t("gui-stop-words-number")),
            }
        }
    }

    pub fn show(&mut self, ctx: &egui::Context, view: &AnalysisView) -> Answer {
        let tr = &crate::words::tr(ctx);
        let mut answer = Answer::default();
        let stop_words = &view.stop_words;
        let running = stop_words.running;
        let modal = egui::Modal::new(egui::Id::unique("leia-analysis-stop-words"))
            .frame(
                egui::Frame::new()
                    .fill(c().card)
                    .stroke(egui::Stroke::new(1.0, c().border))
                    .corner_radius(10)
                    .inner_margin(egui::Margin::same(24))
                    .shadow(ctx.global_style().visuals.window_shadow),
            )
            .backdrop_color(c().backdrop)
            .show(ctx, |ui| {
                ui.set_width(WIDTH.min(ctx.content_rect().width() - 96.0));
                ui.spacing_mut().item_spacing.y = 16.0;
                self.head(ui, &mut answer);
                if let Some(why) = &view.stop_words_unsupported {
                    theme::paragraph(
                        ui,
                        tr.t_args(
                            "gui-analysis-auto-unsupported",
                            &[Arg::text("why", words::text(tr, why))],
                        ),
                        13.0,
                        c().muted_fg,
                    );
                } else {
                    ui.add_enabled_ui(!running, |ui| {
                        ui.spacing_mut().item_spacing.y = 16.0;
                        self.threshold(ui);
                        self.fields(ui, &view.fields);
                    });
                }
                if let Some(error) = &self.error {
                    theme::paragraph(ui, error.as_str(), 12.0, c().red);
                }
                theme::rule(ui);
                if running {
                    let job = Job {
                        label: tr.t("gui-stop-words-finding"),
                        fraction: None,
                        detail: tr.t_args(
                            "gui-stop-words-scanned",
                            &[Arg::number("count", stop_words.scanned)],
                        ),
                        place: None,
                        failed: false,
                        link: None,
                        done: false,
                    };
                    if job_row(ui, &job, &[(&tr.t("gui-action-stop"), Variant::Ghost)]).is_some() {
                        answer.stop = true;
                    }
                } else if let Some(message) = &stop_words.message {
                    theme::paragraph(ui, words::text(tr, message), 12.0, c().red);
                } else if let Some(found) = &stop_words.found
                    && found_words(ui, found)
                {
                    answer.clear = true;
                }
                theme::row(ui, 34.0, |ui| {
                    ui.with_layout(Layout::right_to_left(Align::Center), |ui| {
                        ui.spacing_mut().item_spacing.x = 8.0;
                        if running {
                            if theme::small_button(ui, &tr.t("gui-action-stop"), Variant::Outline)
                                .clicked()
                            {
                                answer.stop = true;
                            }
                        } else {
                            let find = ui
                                .add_enabled_ui(view.stop_words_unsupported.is_none(), |ui| {
                                    theme::small_button(
                                        ui,
                                        &tr.t("gui-stop-words-find"),
                                        Variant::Primary,
                                    )
                                })
                                .inner;
                            if find.clicked() {
                                self.find(tr, &mut answer);
                            }
                        }
                        if theme::small_button(ui, &tr.t("gui-action-close"), Variant::Ghost)
                            .clicked()
                        {
                            answer.closed = true;
                        }
                    });
                });
            });
        if !running
            && view.stop_words_unsupported.is_none()
            && ctx.input_mut(|i| i.consume_key(Modifiers::CTRL, Key::Enter))
        {
            self.find(tr, &mut answer);
        }
        if modal.should_close() {
            // Esc stops a search that runs, else closes.
            if running {
                answer.stop = true;
            } else {
                answer.closed = true;
            }
        }
        answer
    }

    fn find(&mut self, tr: &crate::i18n::Tr, answer: &mut Answer) {
        match self.start(tr) {
            Ok(start) => {
                self.error = None;
                answer.start = Some(start);
            }
            Err(error) => self.error = Some(error),
        }
    }

    fn head(&self, ui: &mut Ui, answer: &mut Answer) {
        let tr = &crate::words::tr(ui.ctx());
        theme::row(ui, 44.0, |ui| {
            ui.vertical(|ui| {
                ui.set_width(ui.available_width() - 40.0);
                ui.spacing_mut().item_spacing.y = 2.0;
                theme::label(ui, tr.t("common-stop-words-title"), 16.0, c().fg, true);
                theme::paragraph(ui, tr.t("gui-stop-words-body"), 12.0, c().muted_fg);
            });
            ui.with_layout(Layout::right_to_left(Align::Min), |ui| {
                if shell::icon_button(ui, icons::X)
                    .on_hover_text(tr.t_args("gui-dialog-close", &[Arg::key("key", "Esc")]))
                    .clicked()
                {
                    answer.closed = true;
                }
            });
        });
    }

    fn threshold(&mut self, ui: &mut Ui) {
        let tr = &crate::words::tr(ui.ctx());
        theme::row(ui, 34.0, |ui| {
            ui.spacing_mut().item_spacing.x = 8.0;
            theme::label(ui, tr.t("gui-stop-words-more-than"), 13.0, c().fg, false);
            ui.with_layout(Layout::right_to_left(Align::Center), |ui| {
                ui.spacing_mut().item_spacing.x = 8.0;
                // Drawn right to left: the choices in reverse.
                let active = usize::from(self.percent);
                let choices = [
                    tr.t("gui-stop-words-documents"),
                    tr.t("common-stop-words-percent"),
                ];
                if let Some(i) = theme::segmented(ui, &[&choices[0], &choices[1]], active) {
                    self.percent = i == 1;
                }
                TextField::new("analysis-stop-threshold", &mut self.value)
                    .width(72.0)
                    .show(ui);
            });
        });
    }

    fn fields(&mut self, ui: &mut Ui, fields: &[String]) {
        let tr = &crate::words::tr(ui.ctx());
        theme::row(ui, 28.0, |ui| {
            ui.spacing_mut().item_spacing.x = 8.0;
            theme::label(ui, tr.t("common-column-fields"), 13.0, c().fg, false);
            let note = if self.chosen.is_empty() {
                tr.t("gui-stop-words-none-chosen")
            } else {
                tr.t_args(
                    "gui-terms-of",
                    &[
                        Arg::number("shown", self.chosen.len() as i64),
                        Arg::number("count", fields.len() as i64),
                    ],
                )
            };
            theme::label(ui, note, 12.0, c().muted_fg, false);
            ui.with_layout(Layout::right_to_left(Align::Center), |ui| {
                if theme::small_button(ui, &tr.t("gui-stop-words-none"), Variant::Ghost).clicked() {
                    self.chosen.clear();
                }
                if theme::small_button(ui, &tr.t("gui-stop-words-all"), Variant::Ghost).clicked() {
                    self.chosen = fields.to_vec();
                }
            });
        });
        egui::ScrollArea::vertical()
            .max_height(120.0)
            .id_salt("analysis-stop-fields")
            .show(ui, |ui| {
                ui.horizontal_wrapped(|ui| {
                    ui.spacing_mut().item_spacing = egui::vec2(8.0, 8.0);
                    for field in fields {
                        let on = self.chosen.contains(field);
                        ui.allocate_ui(egui::vec2(130.0, 20.0), |ui| {
                            ui.horizontal(|ui| {
                                ui.spacing_mut().item_spacing.x = 8.0;
                                if theme::checkbox(ui, on).clicked() {
                                    toggle(&mut self.chosen, field, fields);
                                }
                                theme::truncated(ui, field.as_str(), 13.0, c().fg, false);
                            });
                        });
                    }
                });
            });
    }
}

/// Chooses the field, or unchooses it; the chosen ones in the fields' order.
fn toggle(chosen: &mut Vec<String>, field: &str, fields: &[String]) {
    if let Some(at) = chosen.iter().position(|f| f == field) {
        chosen.remove(at);
    } else {
        chosen.push(field.to_owned());
        chosen.sort_by_key(|f| fields.iter().position(|g| g == f));
    }
}

/// The words found, per field that has some; answers whether Clear was clicked.
fn found_words(ui: &mut Ui, found: &AutoStopWords) -> bool {
    let tr = &crate::words::tr(ui.ctx());
    let with: Vec<_> = found
        .fields
        .iter()
        .filter(|f| !f.words.is_empty())
        .collect();
    let words: usize = with.iter().map(|f| f.words.len()).sum();
    let clear = theme::row(ui, 28.0, |ui| {
        ui.spacing_mut().item_spacing.x = 8.0;
        theme::label(ui, tr.t("gui-stop-words-found"), 13.0, c().fg, true);
        theme::label(
            ui,
            tr.t_args(
                "gui-stop-words-found-summary",
                &[
                    Arg::text(
                        "words",
                        crate::format::counted(tr, "common-count-words", words),
                    ),
                    Arg::text(
                        "fields",
                        crate::format::counted(tr, "gui-count-fields-in", with.len()),
                    ),
                    Arg::number("max", i64::from(found.max_doc_freq)),
                ],
            ),
            12.0,
            c().muted_fg,
            false,
        );
        ui.with_layout(Layout::right_to_left(Align::Center), |ui| {
            theme::small_button(ui, &tr.t("gui-action-clear"), Variant::Ghost)
                .on_hover_text(tr.t("gui-stop-words-clear-tip"))
                .clicked()
        })
        .inner
    });
    egui::ScrollArea::vertical()
        .max_height(200.0)
        .id_salt("analysis-stop-found")
        .show(ui, |ui| {
            ui.spacing_mut().item_spacing.y = 10.0;
            for field in with {
                ui.horizontal_top(|ui| {
                    ui.spacing_mut().item_spacing.x = 8.0;
                    ui.allocate_ui(egui::vec2(96.0, 18.0), |ui| {
                        theme::truncated(ui, field.field.as_str(), 12.0, c().fg, true);
                    });
                    ui.allocate_ui(egui::vec2(28.0, 18.0), |ui| {
                        theme::label(ui, field.words.len().to_string(), 12.0, c().muted_fg, false);
                    });
                    theme::paragraph(ui, words_text(&field.words), 12.0, c().muted_fg);
                });
            }
        });
    clear
}

/// The words, separated by commas, the first 200 and then "…".
pub fn words_text(words: &[String]) -> String {
    let mut text = words
        .iter()
        .take(SHOWN_WORDS)
        .map(String::as_str)
        .collect::<Vec<_>>()
        .join(", ");
    if words.len() > SHOWN_WORDS {
        text.push_str(", …");
    }
    text
}

#[cfg(test)]
impl StopWordsForm {
    pub(super) fn set_for_test(&mut self, percent: bool, value: &str) {
        self.percent = percent;
        self.value = value.to_owned();
    }
}
