//! The jars (features EX-1 and EX-2 of leia's `docs/ui/features.md`): jars with analysis
//! components, codecs or formats of their own, added as `--jar` adds them at startup
//! (`addJars`), and the jars loaded, in the order leia loaded them (`getJars`): those of Lucene 10's
//! runtime first, as they lead the jar chain, then those added.
//!
//! No session: the two methods answer at once. The line's button browses for a jar or a folder of
//! jars (SH-10). Jars loaded keep Lucene 10's runtime from
//! loading in place (RT-5), which the place says while that runtime isn't installed.

use std::path::Path;

use egui::{Key, Modifiers, Ui};

use crate::widgets::browser::Browse;
use crate::{
    format::{expand_tilde, tilde},
    i18n::{Arg, Tr},
    methods::{AddJars, GetJars},
    protocol::{
        AddJarsParams, AddJarsResult, GetJarsParams, GetJarsResult, JarComponents, PathFileKind,
        RuntimeFolder, RuntimeState,
    },
    rpc::{Call, Client, Pending, RpcError},
    screens::Nav,
    widgets::path::{PathField, PathLook},
};
use leia_widgets::{
    alert::{Kind, alert},
    icons, keys,
    states::empty_state,
    table::{Column, Height, SortKey, Table, WholeRows, Width},
    theme::{self, Variant, c},
};

/// What the jars' button picks: a jar, or a folder of them.
const JAR: Browse = Browse::Open {
    files: PathFileKind::Jar,
    folders: true,
    filter: "gui-jars-filter",
};

/// The runtime whose jars lead the chain.
const CHAIN: &str = "lucene10"; // not words: a runtime's folder

pub struct JarsScreen {
    path: PathField,
    list: Option<Pending<GetJarsResult>>,
    /// The jars loaded, as the last `getJars` answered.
    jars: Option<Vec<String>>,
    list_error: Option<RpcError>,
    add: Option<Pending<AddJarsResult>>,
    /// The path sent last, as typed.
    sent: Option<String>,
    /// How the last add went, once it answered.
    outcome: Option<Result<AddJarsResult, RpcError>>,
    /// Lucene 10's runtime's jars shown, not folded.
    unfolded: bool,
}

impl Default for JarsScreen {
    fn default() -> Self {
        Self {
            path: PathField::new("jars"),
            list: None,
            jars: None,
            list_error: None,
            add: None,
            sent: None,
            outcome: None,
            unfolded: false,
        }
    }
}

/// What the place tells the app.
#[derive(Clone, Copy, Debug, PartialEq, Eq)]
pub enum Out {
    /// Jars were loaded: the runtimes' states may have changed.
    Loaded,
}

/// A jar of the list: its place in the chain, its name and its folder.
#[derive(Clone, Debug, PartialEq, Eq)]
pub struct Jar {
    pub number: usize,
    pub name: String,
    pub folder: String,
}

impl JarsScreen {
    /// Asks for the jars loaded as the place is shown, unless it is asking.
    pub fn refresh(&mut self, client: &impl Call) {
        if self.list.is_none() {
            self.list = Some(client.call::<GetJars>(GetJarsParams {}));
        }
    }

    pub fn busy(&self) -> bool {
        self.list.is_some() || self.add.is_some()
    }

    /// Whether the first list is still to come.
    pub fn waiting(&self) -> bool {
        self.jars.is_none() && self.list_error.is_none()
    }

    /// Takes the answers; answers whether jars were loaded, which asks for the list again.
    pub fn poll(&mut self, client: &impl Call) -> Option<Out> {
        if let Some(answer) = self.list.as_ref().and_then(Pending::poll) {
            self.list = None;
            match answer {
                Ok(result) => {
                    self.jars = Some(result.jars);
                    self.list_error = None;
                }
                Err(e) => self.list_error = Some(e),
            }
        }
        let answer = self.add.as_ref().and_then(Pending::poll)?;
        self.add = None;
        let loaded = answer.as_ref().is_ok_and(|r| !r.jars.is_empty());
        self.outcome = Some(answer);
        if loaded {
            self.refresh(client);
            return Some(Out::Loaded);
        }
        None
    }

    /// Adds the jars of the line: a jar, or a folder of jars.
    fn send(&mut self, client: &impl Call) {
        let typed = self.path.text.trim().to_owned();
        if typed.is_empty() || self.add.is_some() {
            return;
        }
        self.add = Some(client.call::<AddJars>(AddJarsParams {
            paths: vec![expand_tilde(&typed)],
        }));
        self.sent = Some(typed);
        self.outcome = None;
    }

    /// Draws the place; answers a place to go to.
    /// Draws the place, `host` the machine leia runs on in remote mode, where it loads the jars;
    /// answers a place to go to.
    pub fn ui(
        &mut self,
        ui: &mut Ui,
        client: &Client,
        runtimes: &[RuntimeFolder],
        host: Option<&str>,
    ) -> Option<Nav> {
        let mut nav = None;
        let tr = &crate::words::tr(ui.ctx());
        theme::page_header(ui, &Nav::Jars.title(tr), &tr.t("gui-jars-description"));
        if let Some((title, body)) = chain_note(tr, runtimes) {
            let runtimes_title = Nav::Runtimes.title(tr);
            if alert(
                ui,
                Kind::Neutral,
                &title,
                &body,
                &[(&runtimes_title, Variant::Outline)],
            )
            .is_some()
            {
                nav = Some(Nav::Runtimes);
            }
        }
        self.form(ui, client, host);
        let chain = runtimes
            .iter()
            .find(|r| r.folder == CHAIN)
            .and_then(|r| r.path.clone());
        match (&self.jars, &self.list_error) {
            (Some(jars), _) => {
                let (from_chain, added) = split(jars, chain.as_deref());
                added_list(ui, &added);
                if !from_chain.is_empty() {
                    self.chain_list(ui, &from_chain, chain.as_deref().unwrap_or(""));
                }
            }
            (None, Some(error)) => {
                if alert(
                    ui,
                    Kind::Error,
                    &tr.t("gui-jars-list-failed"),
                    &error.text(tr),
                    &[(&tr.t("gui-action-list-again"), Variant::Outline)],
                )
                .is_some()
                {
                    self.list_error = None;
                    self.refresh(client);
                }
            }
            (None, None) => theme::spinner(ui, 16.0),
        }
        nav
    }

    /// The line with Add beside it, and how the last add went.
    fn form(&mut self, ui: &mut Ui, client: &Client, host: Option<&str>) {
        let tr = &crate::words::tr(ui.ctx());
        let machine = crate::widgets::path::on_host(tr, host);
        if ui.memory(|m| m.focused()).is_none() {
            self.path.focus();
        }
        let adding = self.add.is_some();
        let failed = self
            .outcome
            .as_ref()
            .and_then(|r| r.as_ref().err())
            .filter(|_| self.sent.as_deref() == Some(self.path.text.trim()))
            .cloned();
        let mut go = false;
        ui.vertical(|ui| {
            ui.spacing_mut().item_spacing.y = 8.0;
            theme::label(ui, tr.t("gui-jars-add"), 13.0, c().fg, true);
            let (adding_label, example, pick_title) = (
                tr.t("gui-jars-adding"),
                tr.t("gui-jars-path-example"),
                tr.t("gui-jars-pick-title"),
            );
            ui.horizontal_top(|ui| {
                ui.spacing_mut().item_spacing.x = 12.0;
                let button_width =
                    leia_widgets::button::Button::new(&adding_label).width(ui) + 12.0;
                let asked = ui
                    .allocate_ui(
                        egui::vec2(ui.available_width() - button_width, 40.0),
                        |ui| {
                            self.path.show(
                                ui,
                                client,
                                PathLook {
                                    hint: &example,
                                    lead: Some(icons::PUZZLE),
                                    error: failed.is_some(),
                                    arrows: false,
                                    pick: Some((JAR, &pick_title)),
                                    empty_from: None,
                                    machine: machine.as_deref(),
                                    here: host.is_none(),
                                },
                            )
                        },
                    )
                    .inner;
                go |= asked.submitted;
                let label = if adding {
                    adding_label.clone()
                } else {
                    tr.t("gui-jars-add-button")
                };
                let add = ui
                    .add_enabled_ui(!adding && !self.path.text.trim().is_empty(), |ui| {
                        theme::button(ui, &label, Variant::Primary)
                    })
                    .inner;
                keys::cap(&add, "⏎");
                go |= add.clicked();
            });
            match &failed {
                Some(error) => {
                    ui.horizontal(|ui| {
                        ui.spacing_mut().item_spacing.x = 8.0;
                        theme::icon(ui, icons::ALERT_CIRCLE, 14.0, c().red);
                        theme::paragraph(ui, error.text(tr), 12.0, c().red);
                    });
                }
                None => {
                    theme::label(ui, tr.t("gui-jars-hint"), 12.0, c().muted_fg, false);
                }
            }
        });
        if ui.input_mut(|i| i.consume_key(Modifiers::CTRL, Key::Enter)) {
            go = true;
        }
        if go {
            self.send(client);
        }
        if let Some(Ok(result)) = &self.outcome {
            outcome_card(ui, result);
        }
    }

    /// Lucene 10's runtime's jars, folded until asked for.
    fn chain_list(&mut self, ui: &mut Ui, jars: &[Jar], folder: &str) {
        let tr = &crate::words::tr(ui.ctx());
        let head = ui
            .horizontal(|ui| {
                ui.spacing_mut().item_spacing.x = 8.0;
                let glyph = if self.unfolded {
                    icons::CHEVRON_DOWN
                } else {
                    icons::CHEVRON_RIGHT
                };
                let chevron = theme::icon(ui, glyph, 14.0, c().muted_fg);
                let title = theme::label(ui, tr.t("gui-jars-chain-title"), 14.0, c().fg, true);
                theme::label(
                    ui,
                    tr.t_args(
                        "gui-jars-chain-summary",
                        &[
                            Arg::text(
                                "jars",
                                crate::format::counted(tr, "common-count-jars", jars.len()),
                            ),
                            Arg::text("folder", tilde(folder)),
                        ],
                    ),
                    12.0,
                    c().muted_fg,
                    false,
                );
                chevron.union(title)
            })
            .inner
            .interact(egui::Sense::CLICK);
        if head.clicked() {
            self.unfolded = !self.unfolded;
        }
        if self.unfolded {
            jar_table(ui, "jars-chain", jars, Height::Auto);
        }
    }
}

/// The jars of `chain`'s folder, which lead the chain, and the others, each with its place in it.
pub fn split(jars: &[String], chain: Option<&str>) -> (Vec<Jar>, Vec<Jar>) {
    let mut from_chain = Vec::new();
    let mut added = Vec::new();
    for (i, path) in jars.iter().enumerate() {
        let path = Path::new(path);
        let jar = Jar {
            number: i + 1,
            name: path
                .file_name()
                .map_or_else(String::new, |n| n.to_string_lossy().into_owned()),
            folder: tilde(
                &path
                    .parent()
                    .map_or_else(String::new, |p| p.to_string_lossy().into_owned()),
            ),
        };
        if chain.is_some_and(|c| path.starts_with(c)) {
            from_chain.push(jar);
        } else {
            added.push(jar);
        }
    }
    (from_chain, added)
}

/// The jars added, or what shows there before any is.
fn added_list(ui: &mut Ui, jars: &[Jar]) {
    let tr = &crate::words::tr(ui.ctx());
    ui.horizontal(|ui| {
        ui.spacing_mut().item_spacing.x = 10.0;
        theme::label(ui, tr.t("gui-jars-added"), 14.0, c().fg, true);
        if !jars.is_empty() {
            theme::label(
                ui,
                tr.t_args(
                    "gui-jars-added-summary",
                    &[Arg::text(
                        "jars",
                        crate::format::counted(tr, "common-count-jars", jars.len()),
                    )],
                ),
                12.0,
                c().muted_fg,
                false,
            );
        }
    });
    if jars.is_empty() {
        ui.vertical_centered(|ui| {
            empty_state(
                ui,
                icons::PUZZLE,
                &tr.t("gui-jars-none-title"),
                &tr.t("gui-jars-none-body"),
                &[],
            );
        });
    } else {
        jar_table(ui, "jars-added", jars, Height::Auto);
    }
}

fn jar_table(ui: &mut Ui, id: &str, jars: &[Jar], height: Height) {
    let compact = theme::compact(ui);
    let tr = &crate::words::tr(ui.ctx());
    let (jar, folder) = (tr.t("gui-jars-col-jar"), tr.t("gui-jars-col-folder"));
    let full = [
        Column::left("#", Width::Fixed(44.0)),
        Column::left(&jar, Width::Fixed(360.0)),
        Column::left(&folder, Width::Fill(1.0)),
    ];
    let narrow = [
        Column::left(&jar, Width::Fill(1.2)),
        Column::left(&folder, Width::Fill(1.0)),
    ];
    let columns: &[Column<'_>] = if compact { &narrow } else { &full };
    let mut rows = WholeRows::new(jars, move |jar: &Jar, column| {
        match if compact { column + 1 } else { column } {
            0 => SortKey::int(jar.number),
            1 => SortKey::text(jar.name.as_str()),
            _ => SortKey::text(jar.folder.as_str()),
        }
    });
    Table::new(id, columns)
        .height(height)
        .static_rows()
        .show_copyable(
            ui,
            &mut rows,
            &mut (),
            |ui, jar, column, _| {
                let column = if compact { column + 1 } else { column };
                match column {
                    0 => {
                        theme::label(ui, jar.number.to_string(), 12.0, c().faint_fg, false);
                    }
                    1 => {
                        theme::truncated(ui, &jar.name, 13.0, c().fg, false);
                    }
                    _ => {
                        theme::truncated(ui, &jar.folder, 12.0, c().muted_fg, false);
                    }
                }
            },
            |jar| {
                let mut texts = vec![jar.name.clone(), jar.folder.clone()];
                if !compact {
                    texts.insert(0, jar.number.to_string());
                }
                texts
            },
        );
}

/// How the last add went: the jars loaded and what they added, or that nothing was.
fn outcome_card(ui: &mut Ui, result: &AddJarsResult) {
    let tr = &crate::words::tr(ui.ctx());
    let (title, lines) = outcome(tr, result);
    let loaded = !result.jars.is_empty();
    theme::card(ui, |ui| {
        ui.horizontal_top(|ui| {
            ui.spacing_mut().item_spacing.x = 12.0;
            let (glyph, color) = if loaded {
                (icons::CHECK, c().green)
            } else {
                (icons::INFO, c().muted_fg)
            };
            theme::icon(ui, glyph, 16.0, color);
            ui.vertical(|ui| {
                ui.spacing_mut().item_spacing.y = 6.0;
                theme::label(ui, &title, 13.0, c().fg, true);
                for (kind, names) in &lines {
                    ui.horizontal_top(|ui| {
                        ui.spacing_mut().item_spacing.x = 8.0;
                        ui.allocate_ui(egui::vec2(110.0, 16.0), |ui| {
                            theme::label(ui, kind, 12.0, c().muted_fg, false);
                        });
                        theme::paragraph(ui, names, 12.0, c().fg);
                    });
                }
            });
        });
    });
}

/// The outcome's title, and its lines: what the jars added by kind, and those loaded before.
pub fn outcome(tr: &Tr, result: &AddJarsResult) -> (String, Vec<(String, String)>) {
    let mut lines: Vec<(String, String)> = components(&result.added)
        .into_iter()
        .filter(|(_, names)| !names.is_empty())
        .map(|(kind, names)| (tr.t(kind), names.join(", ")))
        .collect();
    let before: Vec<String> = result
        .already_loaded
        .iter()
        .map(|p| {
            Path::new(p)
                .file_name()
                .map_or_else(|| p.clone(), |n| n.to_string_lossy().into_owned())
        })
        .collect();
    let title = if result.jars.is_empty() {
        tr.t("gui-jars-nothing-loaded")
    } else {
        crate::format::counted(tr, "gui-jars-loaded", result.jars.len())
    };
    if !before.is_empty() {
        lines.push((tr.t("gui-jars-loaded-before"), before.join(", ")));
    }
    if !result.jars.is_empty() && lines.is_empty() {
        lines.push((tr.t("gui-jars-added"), tr.t("gui-jars-nothing-own")));
    }
    (title, lines)
}

fn components(added: &JarComponents) -> [(&'static str, &[String]); 8] {
    [
        ("gui-jars-kind-analyzers", &added.analyzers),
        ("common-analyzer-char-filters", &added.char_filters),
        ("gui-jars-kind-tokenizers", &added.tokenizers),
        ("common-analyzer-token-filters", &added.token_filters),
        ("gui-jars-kind-codecs", &added.codecs),
        ("gui-jars-kind-postings-formats", &added.postings_formats),
        (
            "gui-jars-kind-doc-values-formats",
            &added.doc_values_formats,
        ),
        ("gui-jars-kind-vectors-formats", &added.knn_vectors_formats),
    ]
}

/// What the place says while Lucene 10's runtime can't load in place: before it is installed,
/// jars loaded would keep it from loading until a restart; once they did, it waits for one.
pub fn chain_note(tr: &Tr, runtimes: &[RuntimeFolder]) -> Option<(String, String)> {
    let folder = [Arg::text("folder", CHAIN)];
    match runtimes.iter().find(|r| r.folder == CHAIN)?.state {
        RuntimeState::Missing | RuntimeState::Incomplete => Some((
            tr.t_args("gui-jars-chain-missing-title", &folder),
            tr.t("gui-jars-chain-missing-body"),
        )),
        RuntimeState::Restart => Some((
            tr.t_args("gui-jars-chain-restart-title", &folder),
            tr.t("gui-jars-chain-restart-body"),
        )),
        RuntimeState::Loaded | RuntimeState::Refused => None,
    }
}

#[cfg(test)]
mod tests;
