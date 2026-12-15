//! leia's own path browser (SH-10 of leia's `docs/ui/features.md`, ADR 0156): the folders of the
//! machine leia runs on, listed through leia's `listDirectory`, to choose a folder, a file to read
//! or a file to write, and with `createDirectory` a new folder where something is written. Every
//! path field's button opens one (`widgets::path`), and any screen may hold one of its own.
//!
//! It is a modal over whatever asked for it: the location line, Up, the folder as breadcrumbs, the places (the home and the roots),
//! the entries as a table that sorts by its headers, and at the bottom the name of a file to
//! write and the action. Enter or a double click opens a folder or chooses a file, Backspace or
//! Alt+↑ goes up, Ctrl+H shows the hidden entries, Esc closes it.

use egui::{Align, Context, Id, Key, Layout, Modifiers, TextEdit, Ui, vec2};

use crate::i18n::{Arg, Tr};
use crate::{
    format,
    methods::{CreateDirectory, ListDirectory},
    protocol::{
        CreateDirectoryParams, CreateDirectoryResult, DirectoryEntry, ListDirectoryParams,
        ListDirectoryResult, Message, PathFileKind,
    },
    rpc::{Call, Pending, RpcError},
};
use leia_widgets::{
    icons, keys,
    theme::{self, Variant, c},
};

use super::path::{PathField, PathLook};
use leia_widgets::{
    alert::{Kind, alert, field_error},
    button::{Button, IconButton, MenuItem, Size},
    dialog, field,
    states::empty_state,
    table::{Column, HEADER, Height, ROW, Sort, Table, TableResponse, Width, Windowed},
};

/// The dialog's width.
const WIDTH: f32 = 780.0;
/// The size of the sizes' and the times' text.
const SMALL: f32 = 12.0;

/// The places' column.
const PLACES: f32 = 150.0;
/// The rows the entries' table shows, as many as the window's height leaves room for.
const ROWS: std::ops::RangeInclusive<usize> = 4..=14;
/// The height the dialog takes besides the table's rows: its margins, title, toolbar, path,
/// the file's name and the actions.
const AROUND: f32 = 420.0;
/// The room between the toolbar's parts.
const GAP: f32 = 8.0;

/// The columns, by index: the icon, the name, when it was modified, the size.
const NAME: usize = 1;
const MODIFIED: usize = 2;
const SIZE: usize = 3;

/// Why a new folder wasn't created: leia's words, or the call's failure.
#[derive(Debug)]
enum Refused {
    Words(Message),
    Failed(RpcError),
}

/// What a browser chooses.
#[derive(Clone, Copy, Debug, PartialEq, Eq)]
pub enum Browse {
    /// A folder, such as an index's or a copy's; `create` offers New folder, where a folder is
    /// written into.
    Folder { create: bool },
    /// A file to read, of the kind `files`, or with `folders` a folder too, as the jars take a
    /// folder of jars; `filter` is the key of the files' name, which the dialog says it lists.
    Open {
        files: PathFileKind,
        folders: bool,
        filter: &'static str,
    },
    /// A file to write, new or not; every file shows, and New folder is offered.
    Save,
}

impl Browse {
    /// The files listed besides the folders: a folder's every file, which shows what is in it,
    /// such as an index's, but isn't chosen.
    fn files(self) -> Option<PathFileKind> {
        match self {
            Browse::Folder { .. } => Some(PathFileKind::All),
            Browse::Open { files, .. } => Some(files),
            Browse::Save => Some(PathFileKind::All),
        }
    }

    /// Whether a file is chosen, not only shown.
    fn chooses_files(self) -> bool {
        !matches!(self, Browse::Folder { .. })
    }

    /// Whether New folder is offered.
    fn creates(self) -> bool {
        match self {
            Browse::Folder { create } => create,
            Browse::Open { .. } => false,
            Browse::Save => true,
        }
    }
}

/// A path browser: closed until [`open`](Browser::open), then shown by [`show`](Browser::show)
/// each frame until a path is chosen or it is closed.
pub struct Browser {
    salt: String,
    browse: Browse,
    open: bool,
    /// The folder shown, as leia listed it last.
    listing: Option<ListDirectoryResult>,
    /// Counts the listings: the table's list, whose scroll starts anew with each.
    serial: i64,
    /// The listing asked for; one asked later drops it, and its answer with it.
    pending: Option<Pending<ListDirectoryResult>>,
    /// Why the last listing's call failed.
    failed: Option<RpcError>,
    /// The next listing is the first since `open`: a file to write takes its name.
    first: bool,
    /// The entries' indexes in the order shown.
    order: Vec<usize>,
    /// The row selected, in the order shown.
    selected: Option<usize>,
    /// The column sorted by, and whether descending.
    sort: (usize, bool),
    hidden: bool,
    /// The name of the file to write.
    name: String,
    location: PathField,
    /// The new folder's name, while it is asked for.
    new_folder: Option<String>,
    creating: Option<Pending<CreateDirectoryResult>>,
    /// Why the new folder wasn't created.
    refused: Option<Refused>,
    /// The entry to select once the next listing is in: the folder created, or the one gone up
    /// from.
    select_name: Option<String>,
    /// The table takes the focus when it is next drawn.
    focus_table: bool,
    /// The new folder's line takes the focus when it is next drawn.
    focus_new: bool,
}

impl Browser {
    pub fn new(id_salt: &str) -> Self {
        Self {
            salt: id_salt.to_owned(),
            browse: Browse::Folder { create: false },
            open: false,
            listing: None,
            serial: 0,
            pending: None,
            failed: None,
            first: true,
            order: Vec::new(),
            selected: None,
            sort: (NAME, false),
            hidden: false,
            name: String::new(),
            location: PathField::new(&format!("{id_salt}-location")), // not words: an id
            new_folder: None,
            creating: None,
            refused: None,
            select_name: None,
            focus_table: false,
            focus_new: false,
        }
    }

    /// Whether it shows.
    pub fn is_open(&self) -> bool {
        self.open
    }

    /// Opens it for `browse` at the path typed: the folder it names, else the one it is in, whose
    /// last component a file to write is proposed under, else leia's home.
    pub fn open(&mut self, client: &impl Call, browse: Browse, from: &str) {
        self.browse = browse;
        self.open = true;
        self.first = true;
        self.name.clear();
        self.new_folder = None;
        self.refused = None;
        self.select_name = None;
        self.list(client, from);
    }

    /// Closes it; what it listed goes.
    pub fn close(&mut self) {
        self.open = false;
        self.listing = None;
        self.pending = None;
        self.creating = None;
        self.failed = None;
        self.new_folder = None;
        self.order.clear();
        self.selected = None;
    }

    /// Asks leia for the folder `path` leads to.
    fn list(&mut self, client: &impl Call, path: &str) {
        self.pending = Some(client.call::<ListDirectory>(ListDirectoryParams {
            path: path.to_owned(),
            files: self.browse.files(),
            hidden: self.hidden,
        }));
        self.failed = None;
    }

    /// Takes the answers that came in.
    fn poll(&mut self, client: &impl Call) {
        if let Some(pending) = &self.pending
            && let Some(answer) = pending.poll()
        {
            self.pending = None;
            match answer {
                Ok(listing) => self.take(listing),
                Err(error) => self.failed = Some(error),
            }
        }
        if let Some(creating) = &self.creating
            && let Some(answer) = creating.poll()
        {
            self.creating = None;
            match answer {
                Ok(CreateDirectoryResult {
                    path: Some(path), ..
                }) => {
                    self.new_folder = None;
                    self.refused = None;
                    self.select_name = last_component(&path).map(str::to_owned);
                    if let Some(listing) = &self.listing {
                        let at = listing.path.clone();
                        self.list(client, &at);
                    }
                }
                Ok(result) => self.refused = result.refused.map(Refused::Words),
                Err(error) => self.refused = Some(Refused::Failed(error)),
            }
        }
    }

    fn take(&mut self, listing: ListDirectoryResult) {
        self.serial += 1;
        if std::mem::take(&mut self.first) && self.browse == Browse::Save {
            self.name = listing.name.clone().unwrap_or_default();
        }
        self.location
            .set(tilde_at(&listing.path, listing.home.as_deref()));
        self.order = order(&listing.entries, self.sort);
        self.selected = self.select_name.take().and_then(|name| {
            self.order
                .iter()
                .position(|&i| listing.entries[i].name == name)
        });
        self.listing = Some(listing);
        self.focus_table = true;
    }

    /// The entry of the row selected.
    fn selected_entry(&self) -> Option<&DirectoryEntry> {
        let listing = self.listing.as_ref()?;
        let index = *self.order.get(self.selected?)?;
        listing.entries.get(index)
    }

    /// Selects the row `row`; a file to write takes a file's name.
    fn select(&mut self, row: usize) {
        self.selected = Some(row);
        if self.browse == Browse::Save
            && let Some(entry) = self.selected_entry()
            && !entry.directory
        {
            self.name = entry.name.clone();
        }
    }

    /// Opens the folder of the row `row`, or chooses its file: answers the path chosen. A file
    /// that only shows, as where a folder is chosen, is neither.
    fn enter(&mut self, client: &impl Call, row: usize) -> Option<String> {
        self.select(row);
        let listing = self.listing.as_ref()?;
        let entry = self.selected_entry()?;
        if entry.directory {
            let path = join(&listing.path, &entry.name);
            self.list(client, &path);
            None
        } else if self.browse.chooses_files() {
            self.choice()
        } else {
            None
        }
    }

    /// Whether the folder shown is an index's, which a folder to open takes as it is.
    fn shows_index(&self) -> bool {
        self.browse == (Browse::Folder { create: false })
            && self
                .listing
                .as_ref()
                .is_some_and(|l| l.error.is_none() && is_index(&l.entries))
    }

    /// Lists the folder above, with the one left selected.
    fn up(&mut self, client: &impl Call) {
        let Some(listing) = &self.listing else {
            return;
        };
        if let Some(parent) = listing.parent.clone() {
            self.select_name = last_component(&listing.path).map(str::to_owned);
            self.list(client, &parent);
        }
    }

    /// Lists the folder again, the hidden entries shown or not.
    fn toggle_hidden(&mut self, client: &impl Call) {
        self.hidden = !self.hidden;
        if let Some(listing) = &self.listing {
            let at = listing.path.clone();
            self.select_name = self.selected_entry().map(|e| e.name.clone());
            self.list(client, &at);
        }
    }

    /// Sorts as the table asks, by a title or the keys; the selection stays on its entry.
    fn sort_by(&mut self, sort: Sort) {
        let Some(listing) = &self.listing else {
            return;
        };
        let entry = self.selected.and_then(|row| self.order.get(row).copied());
        self.sort = (sort.column, sort.descending);
        self.order = order(&listing.entries, self.sort);
        self.selected = entry.and_then(|e| self.order.iter().position(|&i| i == e));
    }

    /// Shows the new folder's line, with the focus.
    fn ask_new_folder(&mut self) {
        self.new_folder = Some(String::new());
        self.refused = None;
        self.focus_new = true;
    }

    /// Asks leia to create the new folder in the folder shown.
    fn create(&mut self, client: &impl Call) {
        let (Some(listing), Some(name)) = (&self.listing, &self.new_folder) else {
            return;
        };
        self.refused = None;
        self.creating = Some(client.call::<CreateDirectory>(CreateDirectoryParams {
            parent: listing.path.clone(),
            name: name.trim().to_owned(),
        }));
    }

    /// The path the action chooses now, as leia has it: none while nothing can be chosen.
    fn choice(&self) -> Option<String> {
        let listing = self.listing.as_ref()?;
        let entry = self.selected_entry();
        let at = |name: &str| join(&listing.path, name);
        match self.browse {
            Browse::Folder { .. } => Some(match entry {
                Some(entry) if entry.directory => at(&entry.name),
                _ => listing.path.clone(),
            }),
            Browse::Open { folders, .. } => match entry {
                Some(entry) if !entry.directory || folders => Some(at(&entry.name)),
                None if folders => Some(listing.path.clone()),
                _ => None,
            },
            Browse::Save => {
                let name = self.name.trim();
                (!name.is_empty()).then(|| at(name))
            }
        }
    }

    /// `path` as the line shows it, with `~` for leia's home.
    fn shown(&self, path: &str) -> String {
        tilde_at(path, self.listing.as_ref().and_then(|l| l.home.as_deref()))
    }

    /// Draws it while it is open, titled `title`, with `machine` saying which machine it lists
    /// where that isn't plain, as in remote mode (leia's ADR 0158); answers the path chosen, once,
    /// with `~` for the listing's home, and closes.
    pub fn show(
        &mut self,
        ctx: &Context,
        client: &impl Call,
        title: &str,
        machine: Option<&str>,
    ) -> Option<String> {
        if !self.open {
            return None;
        }
        self.poll(client);
        let tr = crate::words::tr(ctx);
        let filter = match self.browse {
            Browse::Open { filter, .. } => {
                tr.t_args("gui-browser-filter", &[Arg::text("filter", tr.t(filter))])
            }
            _ => String::new(),
        };
        let body = match machine {
            Some(machine) if filter.is_empty() => machine.to_owned(),
            Some(machine) => tr.t_args(
                "gui-browser-machine-filter",
                &[Arg::text("machine", machine), Arg::text("filter", &filter)],
            ),
            None => filter,
        };
        let mut chosen = None;
        let salt = format!("browser-{}", self.salt); // not words: an id
        let closed = dialog::window(ctx, &salt, WIDTH, title, &body, |ui| {
            chosen = self.body(ui, client);
        });
        let typing = keys::typing(ctx);
        if ctx.input_mut(|i| i.consume_key(Modifiers::NONE, Key::Escape)) {
            if self.new_folder.is_some() {
                self.new_folder = None;
                self.refused = None;
            } else {
                self.close();
                return None;
            }
        }
        if closed {
            self.close();
            return None;
        }
        if keys::consume_exact(ctx, Modifiers::CTRL | Modifiers::SHIFT, Key::N)
            && self.browse.creates()
            && self.listing.is_some()
        {
            self.ask_new_folder();
        }
        if !typing {
            let (up, hidden) = ctx.input_mut(|i| {
                (
                    i.consume_key(Modifiers::NONE, Key::Backspace)
                        || i.consume_key(Modifiers::ALT, Key::ArrowUp),
                    i.consume_key(Modifiers::CTRL, Key::H),
                )
            });
            if up {
                self.up(client);
            }
            if hidden {
                self.toggle_hidden(client);
            }
        }
        let chosen = chosen.map(|path| self.shown(&path));
        if chosen.is_some() {
            self.close();
        }
        chosen
    }

    fn body(&mut self, ui: &mut Ui, client: &impl Call) -> Option<String> {
        ui.spacing_mut().item_spacing.y = 12.0;
        // The dialog's width, which the parts share: what they take, not what is left, which a
        // row of them would widen.
        let full = ui.available_width();
        self.toolbar(ui, client, full);
        self.crumbs(ui, client);
        let mut chosen = None;
        let room = ui.ctx().content_rect().height() - AROUND;
        let rows = ((room / ROW).floor().max(0.0) as usize).clamp(*ROWS.start(), *ROWS.end());
        let height = HEADER + 1.0 + rows as f32 * ROW;
        ui.horizontal_top(|ui| {
            ui.spacing_mut().item_spacing.x = 16.0;
            ui.allocate_ui_with_layout(vec2(PLACES, height), Layout::top_down(Align::Min), |ui| {
                ui.set_min_size(vec2(PLACES, height));
                self.places(ui, client);
            });
            let width = full - PLACES - 16.0;
            ui.allocate_ui_with_layout(vec2(width, height), Layout::top_down(Align::Min), |ui| {
                ui.set_min_size(vec2(width, height));
                chosen = self.entries(ui, client, height);
            });
        });
        if let Some(entries) = self.listing.as_ref().filter(|l| l.truncated) {
            let tr = &crate::words::tr(ui.ctx());
            theme::label(
                ui,
                tr.t_args(
                    "gui-browser-truncated",
                    &[Arg::number("count", entries.entries.len() as i64)],
                ),
                12.0,
                c().muted_fg,
                false,
            );
        }
        if self.new_folder.is_some() {
            self.new_folder_row(ui, client, full);
        }
        chosen.or_else(|| self.footer(ui))
    }

    /// Up, the location line, the hidden entries and New folder.
    fn toolbar(&mut self, ui: &mut Ui, client: &impl Call, full: f32) {
        let tr = &crate::words::tr(ui.ctx());
        let side = Size::Regular.height();
        // Up, the hidden entries and New folder, each with its gap.
        let buttons = if self.browse.creates() { 3.0 } else { 2.0 };
        ui.horizontal_top(|ui| {
            ui.spacing_mut().item_spacing.x = GAP;
            let can_up = self.listing.as_ref().is_some_and(|l| l.parent.is_some());
            let up = ui
                .add_enabled_ui(can_up, |ui| {
                    IconButton::new(icons::ARROW_UP)
                        .variant(Variant::Outline)
                        .size(Size::Regular)
                        .show(ui)
                })
                .inner
                .on_hover_text(tr.t_args("gui-browser-up", &[Arg::key("key", "Alt+↑")]));
            if up.clicked() {
                self.up(client);
            }
            let width = full - buttons * (side + GAP);
            let hint = tr.t("gui-browser-location-hint");
            let asked = ui
                .allocate_ui(vec2(width, side), |ui| {
                    self.location.show(
                        ui,
                        client,
                        PathLook {
                            hint: &hint,
                            lead: Some(icons::FOLDER),
                            ..PathLook::default()
                        },
                    )
                })
                .inner;
            if asked.submitted {
                let typed = self.location.text.clone();
                self.list(client, &typed);
            }
            let hidden = IconButton::new(if self.hidden {
                icons::EYE
            } else {
                icons::EYE_OFF
            })
            .variant(Variant::Outline)
            .size(Size::Regular)
            .on(self.hidden)
            .show(ui)
            .on_hover_text(tr.t_args(
                if self.hidden {
                    "gui-browser-hidden-hide"
                } else {
                    "gui-browser-hidden-show"
                },
                &[Arg::key("key", "Ctrl+H")],
            ));
            if hidden.clicked() {
                self.toggle_hidden(client);
            }
            if self.browse.creates() {
                let new = ui
                    .add_enabled_ui(self.listing.is_some(), |ui| {
                        IconButton::new(icons::FOLDER_PLUS)
                            .variant(Variant::Outline)
                            .size(Size::Regular)
                            .on(self.new_folder.is_some())
                            .show(ui)
                    })
                    .inner
                    .on_hover_text(
                        tr.t_args("gui-browser-new-folder", &[Arg::key("key", "Ctrl+Shift+N")]),
                    );
                if new.clicked() {
                    self.ask_new_folder();
                }
            }
        });
    }

    /// The folder shown as its path's parts, each a link to it.
    fn crumbs(&mut self, ui: &mut Ui, client: &impl Call) {
        let Some(listing) = &self.listing else {
            return;
        };
        let parts = crumbs(&listing.path, &listing.roots, listing.home.as_deref());
        let last = parts.len().saturating_sub(1);
        let mut go = None;
        ui.horizontal_wrapped(|ui| {
            ui.spacing_mut().item_spacing = vec2(2.0, 4.0);
            for (i, (label, path)) in parts.iter().enumerate() {
                if i > 0 {
                    theme::icon(ui, icons::CHEVRON_RIGHT, 12.0, c().faint_fg);
                }
                let color = if i == last { c().fg } else { c().muted_fg };
                let response = ui
                    .add(
                        egui::Button::new(theme::text(label, 12.0, color, i == last))
                            .frame(false)
                            .small(),
                    )
                    .on_hover_text(path)
                    .on_hover_cursor(egui::CursorIcon::PointingHand);
                if response.clicked() && i != last {
                    go = Some(path.clone());
                }
            }
        });
        if let Some(path) = go {
            self.list(client, &path);
        }
    }

    /// The home and the roots.
    fn places(&mut self, ui: &mut Ui, client: &impl Call) {
        let tr = &crate::words::tr(ui.ctx());
        theme::label(ui, tr.t("gui-browser-places"), 11.0, c().faint_fg, true);
        let Some(listing) = &self.listing else {
            return;
        };
        ui.spacing_mut().item_spacing.y = 2.0;
        let mut go = None;
        if let Some(home) = &listing.home
            && MenuItem::new(&tr.t("gui-browser-home"))
                .icon(icons::HOME)
                .show(ui)
                .on_hover_text(home)
                .clicked()
        {
            go = Some(home.clone());
        }
        for root in &listing.roots {
            if MenuItem::new(root)
                .icon(icons::HARD_DRIVE)
                .show(ui)
                .clicked()
            {
                go = Some(root.clone());
            }
        }
        if let Some(path) = go {
            self.list(client, &path);
        }
    }

    /// The entries as a table, or why there are none; answers a file chosen with Enter.
    fn entries(&mut self, ui: &mut Ui, client: &impl Call, height: f32) -> Option<String> {
        let tr = &crate::words::tr(ui.ctx());
        if let Some(failed) = &self.failed {
            alert(
                ui,
                Kind::Error,
                &tr.t("gui-browser-cannot-list"),
                &failed.text(tr),
                &[],
            );
            return None;
        }
        let Some(listing) = &self.listing else {
            theme::spinner(ui, 16.0);
            return None;
        };
        if let Some(error) = &listing.error {
            let body = crate::words::text(tr, error);
            alert(
                ui,
                Kind::Error,
                &tr.t("gui-browser-cannot-list"),
                &body,
                &[],
            );
            return None;
        }
        if listing.entries.is_empty() {
            ui.add_space(height / 4.0);
            let (title, body) = if self.browse.chooses_files() {
                ("gui-browser-empty-title", "gui-browser-empty-body")
            } else {
                (
                    "gui-browser-empty-folder-title",
                    "gui-browser-empty-folder-body",
                )
            };
            empty_state(ui, icons::INBOX, &tr.t(title), &tr.t(body), &[]);
            return None;
        }
        let (name, size, modified) = (
            tr.t("common-column-name"),
            tr.t("common-column-size"),
            tr.t("gui-browser-column-modified"),
        );
        let columns = [
            Column::spacer(Width::Fixed(32.0)),
            Column::left(&name, Width::Fill(1.0)),
            Column::left(&modified, Width::Fixed(150.0)),
            Column::right(&size, Width::Fixed(96.0)),
        ];
        let rows: Vec<&DirectoryEntry> = self.order.iter().map(|&i| &listing.entries[i]).collect();
        let chooses_files = self.browse.chooses_files();
        // The browser sorts its entries itself, the folders first in either direction.
        let mut window = Windowed::new(self.serial, 0, &rows, rows.len())
            .selection(self.selected)
            .sorted(
                Some(Sort {
                    column: self.sort.0,
                    descending: self.sort.1,
                }),
                None,
            );
        let table = Table::new(("leia-browser-table", self.salt.as_str()), &columns)
            .height(Height::Fixed(height))
            .pointing();
        let id = table.id();
        let mut response = TableResponse::default();
        table.show_copyable(
            ui,
            &mut window,
            &mut response,
            |ui, entry, column, _| cell(ui, tr, entry, column, chooses_files),
            |entry| {
                vec![
                    String::new(),
                    entry.name.clone(),
                    entry.modified.map(|m| tr.date(m)).unwrap_or_default(),
                    entry.size.map(|s| tr.size(s)).unwrap_or_default(),
                ]
            },
        );
        if std::mem::take(&mut self.focus_table) && !self.focus_new {
            ui.memory_mut(|m| m.request_focus(id));
        }
        if let Some(row) = response.select {
            self.select(row);
        }
        if let Some(sort) = response.sort {
            self.sort_by(sort);
        }
        response.activate.and_then(|row| self.enter(client, row))
    }

    /// The new folder's name, Create and Cancel, and why it wasn't created.
    fn new_folder_row(&mut self, ui: &mut Ui, client: &impl Call, full: f32) {
        let tr = &crate::words::tr(ui.ctx());
        let (create, cancel) = (tr.t("gui-browser-create"), tr.t("gui-action-cancel"));
        let busy = self.creating.is_some();
        let mut asked = None;
        theme::row(ui, field::HEIGHT, |ui| {
            ui.spacing_mut().item_spacing.x = GAP;
            theme::icon(ui, icons::FOLDER_PLUS, 14.0, c().muted_fg);
            let small = |label: &str| Button::new(label).size(Size::Small).width(ui);
            let buttons = small(&create) + small(&cancel) + 3.0 * GAP + 14.0;
            let width = full - buttons;
            let id = Id::unique(("leia-browser-new", self.salt.as_str()));
            let name = self.new_folder.get_or_insert_with(String::new);
            let line = line(ui, id, name, &tr.t("gui-browser-new-folder-hint"), width);
            if std::mem::take(&mut self.focus_new) {
                line.request_focus();
            }
            let enter = line.lost_focus() && ui.input(|i| i.key_pressed(Key::Enter));
            let blank = name.trim().is_empty();
            let go = ui
                .add_enabled_ui(!busy && !blank, |ui| {
                    theme::small_button(ui, &create, Variant::Outline)
                })
                .inner;
            if (go.clicked() || enter) && !busy && !blank {
                asked = Some(true);
            }
            if theme::small_button(ui, &cancel, Variant::Ghost).clicked() {
                asked = Some(false);
            }
        });
        match asked {
            Some(true) => self.create(client),
            Some(false) => {
                self.new_folder = None;
                self.refused = None;
            }
            None => {}
        }
        match &self.refused {
            Some(Refused::Words(message)) => field_error(ui, &crate::words::text(tr, message)),
            Some(Refused::Failed(error)) => field_error(ui, &error.text(tr)),
            None => {}
        }
    }

    /// The file's name to write, Cancel and the action; answers the path chosen.
    fn footer(&mut self, ui: &mut Ui) -> Option<String> {
        let tr = &crate::words::tr(ui.ctx());
        let mut chosen = None;
        if self.browse == Browse::Save {
            ui.vertical(|ui| {
                ui.spacing_mut().item_spacing.y = 6.0;
                theme::label(ui, tr.t("gui-browser-file-name"), 13.0, c().fg, true);
                let id = Id::unique(("leia-browser-name", self.salt.as_str()));
                let width = ui.available_width();
                let line = line(
                    ui,
                    id,
                    &mut self.name,
                    &tr.t("gui-browser-file-name-hint"),
                    width,
                );
                if line.lost_focus() && ui.input(|i| i.key_pressed(Key::Enter)) {
                    chosen = self.choice();
                }
            });
        }
        let choice = self.choice();
        let label = tr.t(match self.browse {
            Browse::Folder { .. } => "gui-browser-choose-folder",
            Browse::Open { .. } => "gui-browser-choose",
            Browse::Save => "gui-browser-save",
        });
        let index = self.shows_index();
        theme::row(ui, 36.0, |ui| {
            if index {
                theme::icon(ui, icons::DATABASE, 14.0, c().muted_fg);
                theme::label(ui, tr.t("gui-browser-index"), 12.0, c().muted_fg, false);
            }
            ui.with_layout(Layout::right_to_left(Align::Center), |ui| {
                ui.spacing_mut().item_spacing.x = GAP;
                let go = ui
                    .add_enabled_ui(choice.is_some(), |ui| {
                        theme::small_button(ui, &label, Variant::Primary)
                    })
                    .inner;
                let go = match &choice {
                    Some(path) => go.on_hover_text(self.shown(path)),
                    None => go,
                };
                if go.clicked() {
                    chosen = choice.clone();
                }
                if theme::small_button(ui, &tr.t("gui-action-cancel"), Variant::Ghost).clicked() {
                    self.close();
                }
            });
        });
        chosen
    }
}

/// A cell of an entry's row; a file that is not chosen, only shown, is faded.
fn cell(ui: &mut Ui, tr: &Tr, entry: &DirectoryEntry, column: usize, chooses_files: bool) {
    let shown_only = !entry.directory && !chooses_files;
    let faded = if entry.hidden || shown_only {
        c().faint_fg
    } else {
        c().muted_fg
    };
    match column {
        0 => {
            let glyph = if entry.directory {
                icons::FOLDER
            } else {
                icons::FILE
            };
            theme::icon(ui, glyph, 14.0, faded);
        }
        1 => {
            let color = if entry.hidden || shown_only {
                c().muted_fg
            } else {
                c().fg
            };
            let shown = theme::truncated(ui, &entry.name, 13.0, color, false);
            if entry.directory {
                shown.on_hover_text(tr.t_args(
                    "gui-browser-entry-folder",
                    &[Arg::text("name", &entry.name)],
                ));
            }
        }
        SIZE => {
            if let Some(size) = entry.size {
                size_cell(ui, &format::size(tr, size), faded);
            }
        }
        MODIFIED => {
            if let Some(modified) = entry.modified {
                tabular(ui, &tr.date(modified), faded);
            }
        }
        _ => {}
    }
}

/// A size in its right-aligned cell: the number right-aligned, a space, and its unit left-aligned
/// in a slot as wide as the widest unit's, so that the numbers end in one column whatever their unit.
fn size_cell(ui: &mut Ui, size: &str, color: egui::Color32) {
    let (number, unit) = size.rsplit_once(' ').unwrap_or((size, ""));
    let font = egui::FontId::proportional(SMALL);
    let (space, slot) = ui.fonts_mut(|f| {
        let mut width = |s: &str| s.chars().map(|c| f.glyph_width(&font, c)).sum::<f32>();
        let units = ["B", "KiB", "MiB", "GiB"]; // not words: units
        (width(" "), units.into_iter().map(width).fold(0.0, f32::max))
    });
    ui.spacing_mut().item_spacing.x = space;
    ui.allocate_ui_with_layout(
        vec2(slot, ui.available_height()),
        Layout::left_to_right(Align::Center),
        |ui| {
            ui.set_width(slot);
            ui.label(theme::text(unit, SMALL, color, false));
        },
    );
    tabular(ui, number, color);
}

/// `s` in Inter with its digits each in a cell as wide as the widest digit, as tabular figures
/// would set them, so that the digits of a column's rows line up; egui sets no font features.
fn tabular(ui: &mut Ui, s: &str, color: egui::Color32) -> egui::Response {
    let font = egui::FontId::proportional(SMALL);
    let (digit, widths, height) = ui.fonts_mut(|f| {
        let digit = ('0'..='9')
            .map(|d| f.glyph_width(&font, d))
            .fold(0.0, f32::max);
        let widths: Vec<f32> = s
            .chars()
            .map(|c| {
                if c.is_ascii_digit() {
                    digit
                } else {
                    f.glyph_width(&font, c)
                }
            })
            .collect();
        (digit, widths, f.row_height(&font))
    });
    let (rect, response) =
        ui.allocate_exact_size(vec2(widths.iter().sum(), height), egui::Sense::hover());
    let painter = ui.painter();
    let mut x = rect.left();
    for (c, w) in s.chars().zip(&widths) {
        let (at, align) = if c.is_ascii_digit() {
            (
                egui::pos2(x + digit / 2.0, rect.center().y),
                egui::Align2::CENTER_CENTER,
            )
        } else {
            (egui::pos2(x, rect.center().y), egui::Align2::LEFT_CENTER)
        };
        painter.text(at, align, c, font.clone(), color);
        x += w;
    }
    response
}

/// A line of text in a field's outline, `width` wide.
fn line(ui: &mut Ui, id: Id, text: &mut String, hint: &str, width: f32) -> egui::Response {
    let focused = ui.memory(|m| m.has_focus(id));
    let stroke = if focused { c().muted_fg } else { c().input };
    let shown = field::frame(ui, width, field::HEIGHT, stroke, |ui| {
        ui.add(
            TextEdit::singleline(text)
                .id(id)
                .frame(egui::Frame::NONE)
                .margin(egui::Margin::ZERO)
                .font(egui::FontId::proportional(13.0))
                .hint_text(theme::text(hint, 13.0, c().faint_fg, false))
                .desired_width(ui.available_width())
                .min_size(egui::vec2(0.0, ui.available_height()))
                .align(egui::Align2::LEFT_CENTER),
        )
    });
    theme::focus_ring_at(ui, &shown.inner, shown.response.rect, theme::RADIUS);
    shown.inner
}

/// The entries' indexes in the order shown: the folders first, then by `sort`'s column, the
/// name's whatever the case, and descending if asked.
fn order(entries: &[DirectoryEntry], sort: (usize, bool)) -> Vec<usize> {
    let mut order: Vec<usize> = (0..entries.len()).collect();
    let by_name = |a: &DirectoryEntry, b: &DirectoryEntry| {
        a.name
            .to_lowercase()
            .cmp(&b.name.to_lowercase())
            .then_with(|| a.name.cmp(&b.name))
    };
    order.sort_by(|&a, &b| {
        let (a, b) = (&entries[a], &entries[b]);
        let within = match sort.0 {
            SIZE => a.size.cmp(&b.size).then_with(|| by_name(a, b)),
            MODIFIED => a.modified.cmp(&b.modified).then_with(|| by_name(a, b)),
            _ => by_name(a, b),
        };
        let within = if sort.1 { within.reverse() } else { within };
        b.directory.cmp(&a.directory).then(within)
    });
    order
}

/// The separator `path` is written with: `\` on Windows, else `/`.
fn separator(path: &str) -> char {
    if path.contains('\\') && !path.contains('/') {
        '\\'
    } else {
        '/'
    }
}

/// Whether `entries` are an index's: a commit's `segments_N`, or Lucene 2's `segments`.
fn is_index(entries: &[DirectoryEntry]) -> bool {
    entries.iter().any(|e| {
        !e.directory
            && (e.name == "segments" // not words: a file name
                || e.name.strip_prefix("segments_").is_some_and(|generation| { // not words: a file name
                    !generation.is_empty() && generation.chars().all(|c| c.is_ascii_alphanumeric())
                }))
    })
}

/// `name` in the folder `dir`.
fn join(dir: &str, name: &str) -> String {
    if dir.ends_with(['/', '\\']) {
        format!("{dir}{name}")
    } else {
        format!("{dir}{}{name}", separator(dir))
    }
}

/// A path's last component, none for a root: `/`, a drive's or a UNC share's (`\\\\srv\\share\\`).
fn last_component(path: &str) -> Option<&str> {
    let trimmed = path.trim_end_matches(['/', '\\']);
    if let Some(unc) = trimmed.strip_prefix("\\\\")
        && unc.split(['/', '\\']).filter(|p| !p.is_empty()).count() <= 2
    {
        return None;
    }
    trimmed
        .rsplit(['/', '\\'])
        .next()
        .filter(|name| !name.is_empty() && !name.ends_with(':'))
}

/// Whether `path` is `home` or below it.
fn under(path: &str, home: &str) -> bool {
    home.len() > 1
        && path.starts_with(home)
        && (path.len() == home.len() || path[home.len()..].starts_with(['/', '\\']))
}

/// `path` with `~` for `home`, leia's.
fn tilde_at(path: &str, home: Option<&str>) -> String {
    match home {
        Some(home) if under(path, home) => format!("~{}", &path[home.len()..]),
        _ => path.to_owned(),
    }
}

/// The parts of `path` to show, each with the path it leads to: from `~` if it is below the
/// home, else from its root.
fn crumbs(path: &str, roots: &[String], home: Option<&str>) -> Vec<(String, String)> {
    let (mut parts, rest, mut at) = match home {
        Some(home) if under(path, home) => (
            vec![("~".to_owned(), home.to_owned())],
            &path[home.len()..],
            home.to_owned(),
        ),
        _ => {
            let Some(root) = roots
                .iter()
                .filter(|root| path.starts_with(root.as_str()))
                .max_by_key(|root| root.len())
            else {
                return vec![(path.to_owned(), path.to_owned())];
            };
            (
                vec![(root.clone(), root.clone())],
                &path[root.len()..],
                root.clone(),
            )
        }
    };
    for part in rest.split(['/', '\\']).filter(|part| !part.is_empty()) {
        at = join(&at, part);
        parts.push((part.to_owned(), at.clone()));
    }
    parts
}

#[cfg(test)]
mod tests;
