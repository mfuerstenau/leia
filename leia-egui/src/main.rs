//! leia-gui: leia's GUI, in egui, over `leia --rpc` (ADR 0152).
//!
//! ```text
//! leia-gui [--leia <script>] [--screen <place>|patterns] [--pattern <name>] [--open <path>]
//!           [--no-reader]
//!           [--screenshot <png>]
//!           [--size <w>x<h>] [--collapsed] [--hints] [--native-frame]
//!           [--theme zinc-dark|zinc-light|nord|nord-aurora|acronym] [--zoom <factor>] [--reduced-motion] [--tab <n>]
//!           [--press <key>] [--type <text>]
//!           [--remote <destination>] [--remote-leia <command>] [--remote-key <file>]
//!           [--ssh <program>] [--renderer auto|dx12|vulkan|gl] [--help]
//! ```
//!
//! With `LEIA_GUI_ASKPASS` set, it is ssh's askpass helper instead (ADR 0157): it hands ssh's
//! question to the GUI that started ssh, and prints the answer.

// A window, not a console, for the release on Windows.
#![cfg_attr(all(windows, not(debug_assertions)), windows_subsystem = "windows")]

mod app_icon;
mod appearance;
mod console;
mod failure;
mod format;
mod history;
mod i18n;
#[cfg(test)]
mod i18n_keys_test;
mod icon_pixels;
mod language;
mod list_sort;
mod marks;
mod remote;
mod renderer;
mod rpc;
mod screens;
mod session;
mod settings;
mod shell;
mod update;
mod values;
mod widgets;
mod window;
#[cfg(test)]
mod wire_test;
mod words;

#[allow(dead_code, clippy::all, clippy::pedantic)]
mod protocol {
    include!(concat!(env!("OUT_DIR"), "/protocol.rs"));
}

#[allow(dead_code)]
mod methods {
    include!(concat!(env!("OUT_DIR"), "/methods.rs"));
}

use std::{
    collections::VecDeque,
    path::PathBuf,
    sync::{
        Arc,
        atomic::{AtomicBool, Ordering},
    },
    time::{Duration, Instant},
};

use anyhow::{Context, bail};
use egui::{Frame, Key, Margin, Modifiers, Panel, Ui};

use crate::{
    history::History,
    language::Language,
    methods::{GetLanguages, GetRuntimes, ListDirectory, SetLanguage},
    protocol::{
        DocumentsWalk, GetLanguagesParams, GetLanguagesResult, GetRuntimesParams,
        GetRuntimesResult, ListDirectoryParams, ListDirectoryResult, OpenIndexResult, OpenMode,
        RuntimeFolder, ServerRuntimeInfo, SetLanguageParams,
    },
    remote::{
        Ask, Current, Remote,
        connector::Connection,
        endpoint::{Endpoint, ssh_program},
        log::ConnectionLog,
    },
    rpc::{Call, Client, Pending},
    screens::{
        HandOff, Nav,
        about::{self, AboutWindow},
        analysis::AnalysisScreen,
        check::CheckScreen,
        commits::CommitsScreen,
        convert::{self, Converter},
        documents::{self, DocumentsScreen},
        export::{Export, ExportWindow},
        index::{self, IndexMenu},
        jars::{self, JarsScreen},
        log::LogScreen,
        open::OpenScreen,
        overview::OverviewScreen,
        patterns::{Pattern, PatternsScreen},
        remote as remote_screen,
        runtimes::RuntimesScreen,
        search::SearchScreen,
        terms::TermsScreen,
    },
    settings::Settings,
    widgets::jobs,
};
use leia_widgets::{
    input, keys, states,
    theme::{self, Role, Theme},
};

#[derive(Clone)]
struct Args {
    leia: PathBuf,
    /// `--remote`: the host to connect to at start, without a local leia (ADR 0157).
    remote: Option<String>,
    /// `--remote-leia`: the command that runs leia on the host.
    remote_leia: Option<String>,
    /// `--remote-key`: the private key, on this machine, that ssh is to use.
    remote_key: Option<String>,
    /// `--ssh`: the ssh program.
    ssh: Option<PathBuf>,
    screen: Nav,
    /// `--screen` was given: the place to stay on, even as `--open` opens.
    screen_given: bool,
    pattern: Option<Pattern>,
    open: Option<String>,
    /// `--open` opens without a reader.
    no_reader: bool,
    screenshot: Option<PathBuf>,
    size: [f32; 2],
    collapsed: bool,
    hints: bool,
    native_frame: bool,
    theme: Option<Theme>,
    /// `--lang`, for this run, not saved (leia's ADR 0155 §9).
    lang: Option<String>,
    zoom: Option<f32>,
    reduced_motion: bool,
    tabs: u32,
    presses: VecDeque<Press>,
    /// `--renderer`, else `LEIA_GUI_RENDERER`, for this run; else the one saved.
    renderer: Option<renderer::Choice>,
}

/// What `--press` and `--type` give, in their order: a key, or a text typed into the focused field.
#[derive(Clone, Debug, PartialEq)]
enum Press {
    Key(Modifiers, Key),
    Text(String),
}

/// A key as `--press` names it: `ctrl+a`, `ctrl+shift+s`, `tab`, `arrowdown`, `enter`.
fn press(name: &str) -> anyhow::Result<(Modifiers, Key)> {
    let mut modifiers = Modifiers::NONE;
    let mut parts: Vec<&str> = name.split('+').collect();
    let key = parts.pop().unwrap_or_default();
    for part in parts {
        modifiers |= match part.to_lowercase().as_str() {
            // As winit has it off the Mac: Ctrl is the command key too, which TextEdit reads.
            "ctrl" => Modifiers::CTRL | Modifiers::COMMAND,
            "shift" => Modifiers::SHIFT,
            "alt" => Modifiers::ALT,
            other => bail!("--press {name}: no modifier {other}"),
        };
    }
    let key = Key::ALL
        .iter()
        .copied()
        .find(|k| {
            [k.name(), k.symbol_or_name(), &format!("{k:?}")]
                .iter()
                .any(|n| n.eq_ignore_ascii_case(key))
        })
        .with_context(|| format!("--press {name}: no key {key}"))?;
    Ok((modifiers, key))
}

fn args() -> anyhow::Result<Args> {
    let mut args = Args {
        leia: std::env::var_os("LEIA")
            .map(PathBuf::from)
            .unwrap_or_else(default_leia),
        remote: None,
        remote_leia: None,
        remote_key: None,
        ssh: None,
        screen: Nav::Open,
        screen_given: false,
        pattern: None,
        open: None,
        screenshot: None,
        size: [1280.0, 800.0],
        no_reader: false,
        collapsed: false,
        hints: false,
        native_frame: false,
        theme: None,
        lang: None,
        zoom: None,
        reduced_motion: false,
        tabs: 0,
        presses: VecDeque::new(),
        renderer: match std::env::var("LEIA_GUI_RENDERER") {
            Ok(name) => Some(renderer_choice(&name).context("LEIA_GUI_RENDERER")?),
            Err(_) => None,
        },
    };
    let mut it = std::env::args().skip(1);
    while let Some(arg) = it.next() {
        let mut value = || it.next().with_context(|| format!("{arg} needs a value"));
        match arg.as_str() {
            "--leia" => args.leia = value()?.into(),
            "--remote" => args.remote = Some(value()?),
            "--remote-leia" => args.remote_leia = Some(value()?),
            "--remote-key" => args.remote_key = Some(value()?),
            "--ssh" => args.ssh = Some(value()?.into()),
            "--screen" => {
                let name = value()?;
                let places = Nav::INDEX.iter().chain(&Nav::TOOLS).chain(&[Nav::Patterns]);
                let slug = |p: &Nav| p.slug();
                args.screen = places
                    .clone()
                    .copied()
                    .find(|p| slug(p) == name)
                    .with_context(|| {
                        let all: Vec<_> = places.map(slug).collect();
                        format!("no screen {name}: {}", all.join(", ")) // not words: the command line's error, English
                    })?;
                args.screen_given = true;
            }
            "--pattern" => {
                let name = value()?;
                let slugs: Vec<_> = Pattern::ALL.iter().map(|p| p.slug()).collect();
                args.pattern = Some(
                    Pattern::from_slug(&name)
                        .with_context(|| format!("no pattern {name}: {}", slugs.join(", ")))?,
                );
            }
            "--open" => args.open = Some(value()?),
            "--screenshot" => args.screenshot = Some(value()?.into()),
            "--size" => {
                let size = value()?;
                let (w, h) = size
                    .split_once('x')
                    .with_context(|| format!("--size {size}: <width>x<height>"))?;
                args.size = [w.parse()?, h.parse()?];
            }
            "--no-reader" => args.no_reader = true,
            "--collapsed" => args.collapsed = true,
            "--hints" => args.hints = true,
            "--native-frame" => args.native_frame = true,
            "--theme" => {
                let name = value()?;
                let slugs: Vec<_> = Theme::ALL.iter().map(|t| t.slug()).collect();
                args.theme = Some(
                    Theme::from_slug(&name)
                        .with_context(|| format!("no theme {name}: {}", slugs.join(", ")))?,
                );
            }
            "--lang" => args.lang = Some(value()?),
            "--renderer" => args.renderer = Some(renderer_choice(&value()?)?),
            "--zoom" => args.zoom = Some(settings::clamp_zoom(value()?.parse()?)),
            "--reduced-motion" => args.reduced_motion = true,
            "--tab" => args.tabs = value()?.parse()?,
            "--press" => {
                let (modifiers, key) = press(&value()?)?;
                args.presses.push_back(Press::Key(modifiers, key));
            }
            "--type" => args.presses.push_back(Press::Text(value()?)),
            other => bail!("unknown option {other}; --help lists them"), // not words: the command line's error, English
        }
    }
    Ok(args)
}

/// A renderer as `--renderer` names it.
fn renderer_choice(name: &str) -> anyhow::Result<renderer::Choice> {
    renderer::Choice::from_slug(name).with_context(|| {
        let slugs: Vec<_> = renderer::Choice::ALL.iter().map(|c| c.slug()).collect();
        format!("no renderer {name}: {}", slugs.join(", ")) // not words: the command line's error, English
    })
}

fn main() -> anyhow::Result<()> {
    // ssh's askpass helper: before anything reads the command line, which is ssh's question.
    if let Some(code) = remote::askpass::helper_from_env() {
        std::process::exit(code);
    }
    if std::env::args().skip(1).any(|a| a == "--help" || a == "-h") {
        console::attach();
        print!("{}", include_str!("usage.txt"));
        return Ok(());
    }
    let args = args().inspect_err(|_| console::attach())?;
    let remote = renderer::remote_session();
    let choice = args.renderer.unwrap_or(Settings::load().renderer);
    renderer::chose(choice, remote);
    let options = eframe::NativeOptions {
        viewport: egui::ViewportBuilder::default()
            .with_title("leia") // not words: the product's name
            // leia's own icon.
            .with_icon(std::sync::Arc::new(app_icon::app_icon()))
            .with_app_id("leia") // not words: the app's id
            .with_inner_size(args.size)
            .with_min_inner_size([560.0, 420.0])
            // The window's own title bar, unless --native-frame keeps the window manager's.
            .with_decorations(args.native_frame),
        // Over Remote Desktop, Vulkan's frames flicker (renderer.rs).
        wgpu_options: renderer::wgpu_options(choice, remote),
        ..Default::default()
    };
    eframe::run_native(
        "leia", // not words: the product's name
        options,
        Box::new(move |cc| Ok(Box::new(Root::new(&cc.egui_ctx, args)))),
    )
    .map_err(|e| {
        console::attach();
        anyhow::anyhow!("{e}")
    })
}

/// The settings, with the flags that beat them for this run.
fn settings(args: &Args) -> Settings {
    let mut settings = Settings::load();
    if let Some(theme) = args.theme {
        settings.theme = theme;
    }
    if let Some(zoom) = args.zoom {
        settings.zoom = zoom;
    }
    settings
}

/// What outlives each leia (ADR 0157): the connection's log and the connector, and the app of the
/// leia the GUI talks to, or, without one, the window that says why and connects.
struct Root {
    /// How a new app starts: the command line, whose one-off parts (`--open`, `--screenshot`,
    /// `--press`) the first app takes.
    args: Args,
    remote: Remote,
    phase: Phase,
    /// What ssh asks, as typed.
    input: remote_screen::Input,
    /// The hosts connected to last, for the window without a leia.
    recents: Vec<settings::RecentRemote>,
    /// The language of the window without a leia: the app's, once there was one.
    tr: i18n::Tr,
    /// The window's title as set last.
    title: String,
    /// The file dialog the settings chose, for the window without a leia: the app's, once there
    /// was one.
    file_dialog: widgets::picker::FileDialog,
}

enum Phase {
    Running(Box<App>),
    /// No leia: why, or, without a failure, `--remote` connecting.
    Detached(Option<failure::Failure>),
}

impl Root {
    fn new(ctx: &egui::Context, args: Args) -> Self {
        let settings = settings(&args);
        let reduced = args.reduced_motion || settings.reduced();
        theme::apply(ctx, settings.theme, reduced);
        ctx.set_zoom_factor(settings.zoom);
        input::apply(ctx);
        let log = ConnectionLog::default();
        let mut remote = Remote::new(log, ssh_program(args.ssh.as_deref()));
        // The host of --remote as it was connected to last, else the last one.
        let recent = match &args.remote {
            Some(destination) => settings
                .remotes
                .iter()
                .find(|r| &r.destination == destination),
            None => settings.remotes.first(),
        };
        let form = &mut remote.connector.form;
        let pick = |flag: &Option<String>, field: fn(&settings::RecentRemote) -> &String| {
            flag.clone()
                .or_else(|| recent.map(|r| field(r).clone()))
                .unwrap_or_default()
        };
        form.destination = pick(&args.remote, |r| &r.destination);
        form.command = pick(&args.remote_leia, |r| &r.command);
        form.key.set(pick(&args.remote_key, |r| &r.key));
        let mut root = Self {
            phase: Phase::Detached(None),
            input: remote_screen::Input::default(),
            recents: settings.remotes.clone(),
            file_dialog: settings.file_dialog,
            tr: Language::early(
                args.lang.as_deref(),
                std::env::var("LEIA_LANG").ok().as_deref(),
            )
            .tr,
            title: "leia".into(), // not words: the product's name
            remote,
            args,
        };
        if root.args.remote.is_some() {
            // A destination or key that can't be one waits in the form, saying why.
            let target = root.remote.connector.form.target();
            root.remote.connector.form.problem = target.problem();
            if root.remote.connector.form.problem.is_none() {
                root.remote.connect(ctx, target);
            }
        } else {
            root.start_local(ctx, settings);
        }
        root
    }

    /// The local leia: an app over it, or the window that says why it didn't start.
    fn start_local(&mut self, ctx: &egui::Context, settings: Settings) {
        let endpoint = Endpoint::Local {
            script: self.args.leia.clone(),
        };
        self.remote.log.starting(&endpoint);
        let repaint = ctx.clone();
        let started = Client::start(
            endpoint.command(std::path::Path::new("ssh"), &[]), // not words: unused by a local leia
            self.remote.log.clone(),
            move || repaint.request_repaint(),
        );
        self.remote.current = None;
        match started {
            Ok(client) => match &mut self.phase {
                Phase::Running(app) => app.reset(client, endpoint),
                Phase::Detached(_) => {
                    let args = self.take_args();
                    self.phase =
                        Phase::Running(Box::new(App::new(client, args, settings, endpoint)));
                }
            },
            Err(e) => {
                self.remote.log.severe(format!("{e:#}"));
                if let Phase::Running(app) =
                    std::mem::replace(&mut self.phase, Phase::Detached(None))
                {
                    self.tr = app.language.tr.clone();
                    self.recents = app.settings.remotes.clone();
                    remote::drop_later(app.client);
                }
                self.phase = Phase::Detached(Some(failure::Failure::not_started(&endpoint, &e)));
            }
        }
    }

    /// The command line for a new app: the first takes its one-off parts.
    fn take_args(&mut self) -> Args {
        let args = self.args.clone();
        self.args.open = None;
        self.args.screenshot = None;
        self.args.presses.clear();
        self.args.tabs = 0;
        args
    }

    /// The remote leia answered: the GUI switches to it, on the Open place.
    fn switch_to(&mut self, connection: Connection) {
        let Connection {
            client,
            target,
            version,
        } = connection;
        self.remote.current = Some(Current {
            target: target.clone(),
            version,
            since: std::time::SystemTime::now(),
        });
        self.remote.last = Some(target.clone());
        self.remote.form_shown = false;
        let endpoint = Endpoint::Remote(target.clone());
        match &mut self.phase {
            Phase::Running(app) => {
                app.settings
                    .add_remote(&target.destination, &target.command, &target.key);
                app.settings.save();
                app.reset(client, endpoint);
            }
            Phase::Detached(_) => {
                let mut settings = settings(&self.args);
                settings.add_remote(&target.destination, &target.command, &target.key);
                settings.save();
                self.recents = settings.remotes.clone();
                let args = self.take_args();
                self.phase = Phase::Running(Box::new(App::new(client, args, settings, endpoint)));
            }
        }
    }

    /// What the UI asked of the root, and the connection made.
    fn after_frame(&mut self, ctx: &egui::Context) {
        if let Some(connection) = self.remote.connector.poll() {
            self.switch_to(connection);
        }
        match self.remote.asked.take() {
            Some(Ask::Leave) => {
                self.remote.connector.cancel();
                if let Some(host) = self.remote.host() {
                    self.remote.log.disconnecting(host);
                }
                let settings = match &self.phase {
                    Phase::Running(app) => app.settings.clone(),
                    Phase::Detached(_) => settings(&self.args),
                };
                self.start_local(ctx, settings);
            }
            Some(Ask::Reconnect) => {
                if let Some(target) = self.remote.last.clone() {
                    self.remote.connect(ctx, target);
                }
            }
            Some(ask @ (Ask::ClearRecents | Ask::ForgetRecent(_))) => {
                let settings = match &mut self.phase {
                    Phase::Running(app) => &mut app.settings,
                    Phase::Detached(_) => &mut settings(&self.args),
                };
                match ask {
                    Ask::ForgetRecent(destination) => settings.forget_remote(&destination),
                    _ => settings.remotes.clear(),
                }
                settings.save();
                self.recents = settings.remotes.clone();
            }
            None => {}
        }
        let title = remote_screen::window_title(&self.remote);
        if title != self.title {
            ctx.send_viewport_cmd(egui::ViewportCommand::Title(title.clone()));
            self.title = title;
        }
        if self.remote.connector.busy() || !self.remote.connector.prompts.is_empty() {
            ctx.request_repaint_after(Duration::from_millis(100));
        }
    }
}

impl eframe::App for Root {
    fn raw_input_hook(&mut self, ctx: &egui::Context, raw_input: &mut egui::RawInput) {
        if let Phase::Running(app) = &mut self.phase {
            // As this frame starts: an answer of the last may have left the attempt asking nothing.
            app.connecting = self.remote.connector.connecting().is_some()
                && self.remote.connector.prompts.is_empty();
            app.raw_input(ctx, raw_input);
        }
    }

    fn ui(&mut self, ui: &mut Ui, frame: &mut eframe::Frame) {
        renderer::note(frame);
        // Before anything draws: a connection made switches before this frame.
        let ctx = ui.ctx().clone();
        if let Phase::Running(app) = &self.phase {
            self.file_dialog = app.settings.file_dialog;
        }
        // leia's window, which the system's file dialogs are parented to, and which dialog opens.
        widgets::picker::set_frame(&ctx, frame, self.file_dialog);
        if let Some(connection) = self.remote.connector.poll() {
            self.switch_to(connection);
        }
        match &mut self.phase {
            Phase::Running(app) => app.frame(ui, &mut self.remote),
            Phase::Detached(failure) => {
                words::install(&ctx, &self.tr);
                let frameless = !self.args.native_frame;
                failure::ui(
                    ui,
                    frameless,
                    failure.as_ref(),
                    &mut self.remote,
                    &self.recents,
                );
                if frameless {
                    window::outline(&ctx);
                    window::resize_edges(&ctx);
                }
            }
        }
        remote_screen::prompts(&ctx, &mut self.remote, &mut self.input);
        self.after_frame(&ctx);
    }
}

/// leia's script: the one beside leia-gui, as the release has it, else the one a build of leia in
/// this repository has.
fn default_leia() -> PathBuf {
    let script = if cfg!(windows) { "leia.cmd" } else { "leia" }; // not words: the script's name
    let beside = std::env::current_exe()
        .ok()
        .and_then(|exe| exe.parent().map(|dir| dir.join(script)));
    let built = PathBuf::from(concat!(
        env!("CARGO_MANIFEST_DIR"),
        "/../leia-app/build/leia/leia"
    ));
    match beside {
        Some(beside) if beside.is_file() => beside,
        _ if cfg!(debug_assertions) && built.is_file() => built,
        Some(beside) => beside,
        None => PathBuf::from(script),
    }
}

struct App {
    client: Client,
    /// Where the leia runs: the script, or a host over ssh (ADR 0157).
    endpoint: Endpoint,
    /// `listDirectory` of `~`, asked once for each leia: its home, which `~` stands for.
    home_call: Option<Pending<ListDirectoryResult>>,
    /// Why leia ended, once it did: the GUI shows only that from then on.
    ended: Option<failure::Failure>,
    place: Nav,
    open: OpenScreen,
    overview: OverviewScreen,
    terms: TermsScreen,
    documents: DocumentsScreen,
    search: SearchScreen,
    commits: CommitsScreen,
    check: CheckScreen,
    /// The analysis, whose session outlives the index (leia's ADR 0144).
    analysis: AnalysisScreen,
    runtimes: RuntimesScreen,
    /// The jars added and loaded (EX-1, EX-2).
    jars: JarsScreen,
    /// leia's log, whose session lives while the place is shown (leia's ADR 0151).
    log: LogScreen,
    /// The update check at start, its question and the newer release found (ADR 0171).
    updates: update::Updates,
    /// The dialog of the title bar's ⓘ (SH-1).
    about: AboutWindow,
    /// The title bar's menu of the open index: Reopen and Close (OP-4, OP-5).
    index_menu: IndexMenu,
    patterns: PatternsScreen,
    /// The export's dialog, whose session outlives it until the export ends (leia's ADR 0149).
    export: ExportWindow,
    /// The Converter, a place under Tools (leia's ADR 0147).
    convert: Converter,
    /// The places the hand-offs came from, for Back.
    history: History,
    /// A hand-off that a screen asked for in this frame.
    hand_off: Option<HandOff>,
    /// The documents' walk through a term's postings: the posting the terms stepped from, until
    /// they are at the next.
    walking: Option<i32>,
    opened: Option<OpenIndexResult>,
    runtime_states: Vec<RuntimeFolder>,
    /// The servers of `--server`, as `getRuntimes` answered.
    runtime_servers: Vec<ServerRuntimeInfo>,
    runtimes_call: Option<Pending<GetRuntimesResult>>,
    /// The language chosen: what `--lang` or `LEIA_LANG` names among the bundled ones until
    /// `getLanguages` answers (leia's ADR 0155 §9).
    language: Language,
    /// `getLanguages`, asked once for each leia, and `--lang`, which its answer is resolved with.
    languages_call: Option<(Pending<GetLanguagesResult>, Option<String>)>,
    /// The language chosen before a switch to another leia, which the switch keeps.
    carried: bool,
    /// `setLanguage`, for the language chosen in the Appearance popup (SH-9).
    language_save: Option<Pending<GetLanguagesResult>>,
    open_on_start: Option<String>,
    /// The first open stays on the Open place: `--screen open` asked for it with `--open`.
    stay_on_open: bool,
    screenshot: Option<Screenshot>,
    /// The sidebar collapsed or not, as the user chose; `None` follows the window's width.
    sidebar: Option<bool>,
    /// Whether the window was narrow in the last frame, to drop the choice when that changes.
    narrow: Option<bool>,
    hints: keys::Hints,
    frameless: bool,
    settings: Settings,
    reduced_by_flag: bool,
    /// The keys' zoom, Ctrl +/−/0, which eframe sets on egui.
    keys_zoom: appearance::KeysZoom,
    /// Ctrl and the wheel, or a touchpad's pinch, in the zoom's steps.
    wheel_zoom: appearance::WheelZoom,
    /// When the keys or the wheel last changed the zoom (egui's time), while it shows.
    zoom_shown: Option<f64>,
    /// Tab presses still to make (`--tab`, for screenshots of the focus).
    tabs: u32,
    /// Keys still to press (`--press`, for screenshots of what they lead to).
    presses: VecDeque<Press>,
    /// A connection is being made and ssh asks nothing yet: the screenshot and the keys wait.
    connecting: bool,
}

struct Screenshot {
    path: PathBuf,
    idle_since: Option<Instant>,
    requested: bool,
    saved: Arc<AtomicBool>,
}

impl App {
    fn new(client: Client, args: Args, settings: Settings, endpoint: Endpoint) -> Self {
        let mut app = Self {
            runtimes_call: Some(client.call::<GetRuntimes>(GetRuntimesParams {})),
            home_call: None,
            carried: false,
            language: Language::early(
                args.lang.as_deref(),
                std::env::var("LEIA_LANG").ok().as_deref(),
            ),
            language_save: None,
            languages_call: Some((
                client.call::<GetLanguages>(GetLanguagesParams {}),
                args.lang.clone(),
            )),
            place: args.screen,
            open: OpenScreen::default(),
            overview: OverviewScreen::default(),
            terms: TermsScreen::default(),
            documents: DocumentsScreen::default(),
            search: SearchScreen::default(),
            commits: CommitsScreen::default(),
            check: CheckScreen::default(),
            analysis: AnalysisScreen::default(),
            history: History::default(),
            hand_off: None,
            walking: None,
            runtimes: RuntimesScreen::default(),
            jars: JarsScreen::default(),
            log: LogScreen::default(),
            about: AboutWindow::default(),
            updates: update::Updates::default(),
            index_menu: IndexMenu::default(),
            patterns: PatternsScreen::new(args.pattern),
            export: ExportWindow::default(),
            convert: Converter::default(),
            opened: None,
            runtime_states: Vec::new(),
            runtime_servers: Vec::new(),
            open_on_start: args.open.clone(),
            stay_on_open: args.screen_given && args.open.is_some(),
            sidebar: args.collapsed.then_some(true),
            narrow: None,
            hints: keys::Hints::new(args.hints),
            frameless: !args.native_frame,
            endpoint,
            ended: None,
            keys_zoom: appearance::KeysZoom::default(),
            wheel_zoom: appearance::WheelZoom::default(),
            zoom_shown: None,
            tabs: args.tabs,
            presses: args.presses,
            connecting: false,
            settings,
            reduced_by_flag: args.reduced_motion,
            screenshot: args.screenshot.map(|path| Screenshot {
                path,
                idle_since: None,
                requested: false,
                saved: Arc::default(),
            }),
            client,
        };
        let mode = args.no_reader.then_some(OpenMode::DirectoryOnly);
        app.ask_home();
        app.open.start(&app.client, args.open, mode);
        app.about.start(&app.client);
        app.updates.start(&app.client);
        app.entered(app.place);
        app
    }

    /// Asks the leia's home, which `~` stands for: a remote leia's isn't the GUI's.
    fn ask_home(&mut self) {
        if self.endpoint.remote().is_some() {
            format::set_leia_home(None);
        }
        self.home_call = Some(self.client.call::<ListDirectory>(ListDirectoryParams {
            path: "~".into(),
            files: None,
            hidden: false,
        }));
    }

    /// Another leia: everything of the one before goes, its sessions, the open index, Back's
    /// places and the runtimes, and the app starts on the Open place. The look, the sidebar and the
    /// language stay. The leia before ends on a thread of its own, which waits for it.
    fn reset(&mut self, client: Client, endpoint: Endpoint) {
        let before = std::mem::replace(&mut self.client, client);
        remote::drop_later(before);
        self.endpoint = endpoint;
        self.ended = None;
        if self.place == Nav::Log {
            // The session was the leia before's.
            self.log = LogScreen::default();
        }
        self.open = OpenScreen::default();
        self.overview = OverviewScreen::default();
        self.terms = TermsScreen::default();
        self.documents = DocumentsScreen::default();
        self.search = SearchScreen::default();
        self.commits = CommitsScreen::default();
        self.check = CheckScreen::default();
        self.analysis = AnalysisScreen::default();
        self.runtimes = RuntimesScreen::default();
        self.jars = JarsScreen::default();
        self.about = AboutWindow::default();
        self.index_menu = IndexMenu::default();
        self.export = ExportWindow::default();
        self.convert = Converter::default();
        self.history = History::default();
        self.hand_off = None;
        self.walking = None;
        self.opened = None;
        self.runtime_states.clear();
        self.runtime_servers.clear();
        self.runtimes_call = Some(self.client.call::<GetRuntimes>(GetRuntimesParams {}));
        self.languages_call = Some((
            self.client.call::<GetLanguages>(GetLanguagesParams {}),
            Some(self.language.choice.lang.0.clone()),
        ));
        self.carried = true;
        self.language_save = None;
        self.open_on_start = None;
        self.ask_home();
        self.open.start(&self.client, None, None);
        self.about.start(&self.client);
        // The host's leia checks, and keeps its own choice (ADR 0171).
        self.updates.start(&self.client);
        self.place = Nav::Open;
        self.entered(self.place);
    }

    fn poll(&mut self) {
        let tr = &self.language.tr.clone();
        self.patterns.poll();
        let changes = self.client.notifications();
        if let Some(opened) = self.open.poll(tr, &self.client, &changes) {
            let next = after_open(
                self.place,
                opened.mode,
                std::mem::take(&mut self.stay_on_open),
            );
            self.opened = Some(opened);
            self.index_changed();
            if let Some(place) = next {
                self.go(place);
            }
        }
        match self.index_menu.poll(tr) {
            Some(index::Out::Reopened(result)) => {
                if let Some(opened) = &mut self.opened {
                    index::apply(opened, result);
                }
                // The marks were of the commit before (OP-4).
                self.history.clear();
                self.walking = None;
            }
            Some(index::Out::Closed(path)) => {
                self.opened = None;
                self.index_changed();
                self.open.closed(&self.client, path);
                self.go(Nav::Open);
            }
            None => {}
        }
        self.log.poll(&self.client, &changes);
        if self.jars.poll(&self.client) == Some(jars::Out::Loaded) {
            self.read_runtimes();
        }
        self.about.poll();
        self.updates.poll(self.client.updates_found());
        self.overview.poll(&self.client, &changes);
        self.terms.poll(&self.client, &changes);
        self.documents.poll(&self.client, &changes);
        self.commits.poll(&self.client, &changes);
        self.check.poll(&self.client, &changes);
        if let Some(stored) = self.overview.stored_field_names() {
            self.search.set_stored_fields(stored);
        }
        if let Some(show) = self.search.poll(&self.client, &changes) {
            if self.place == Nav::Search {
                self.hand_off = Some(HandOff::Documents(show));
            } else {
                // The documents' walk through the hits: the hit the search stepped to.
                self.documents.show(show);
            }
        }
        self.analysis.poll(tr, &self.client, &changes);
        self.export.poll(&self.client, &changes);
        self.convert.poll(&self.client, &changes);
        self.follow_walk();
        if !self.terms.calling() {
            self.terms
                .set_filter(&self.client, self.documents.filter_id());
        }
        self.start_shown();
        if let Some(states) = self.runtimes.poll(&self.client, &changes)
            && !states.is_empty()
        {
            self.runtime_states = states;
        }
        if let Some(call) = &self.runtimes_call
            && let Some(answer) = call.poll()
        {
            self.runtimes_call = None;
            if let Ok(result) = answer {
                self.runtime_states = result.runtimes;
                self.runtime_servers = result.servers;
            }
        }
        if let Some(call) = &self.home_call
            && let Some(answer) = call.poll()
        {
            self.home_call = None;
            // Without an answer, `~` stays as it is typed, for leia to read.
            format::set_leia_home(answer.ok().and_then(|listing| listing.home));
        }
        if let Some((call, _)) = &self.languages_call
            && let Some(answer) = call.poll()
            && let Some((_, flag)) = self.languages_call.take()
        {
            match answer {
                Ok(result) if std::mem::take(&mut self.carried) => {
                    // The language chosen stays, with the user's files of this leia's machine
                    // where it has them; one it hasn't stays as it was.
                    let next = Language::resolve(result, flag.as_deref(), None);
                    if next.choice.unknown.is_none() {
                        let before = std::mem::replace(&mut self.language, next);
                        self.language.choice.source = before.choice.source;
                        self.language.this_run = before.this_run;
                    } else {
                        self.language.can_save = next.can_save;
                    }
                }
                Ok(result) => {
                    let env = std::env::var("LEIA_LANG").ok();
                    self.language = Language::resolve(result, flag.as_deref(), env.as_deref());
                    if let Some(warning) = self.language.warning(&words::english()) {
                        eprintln!("leia-gui: {warning}");
                    }
                }
                Err(e) => eprintln!("leia-gui: the languages can't be read, so English: {e}"),
            }
        }
        if let Some(call) = &self.language_save
            && let Some(answer) = call.poll()
        {
            self.language_save = None;
            if let Err(e) = answer {
                // The language holds for this run: the popup says it isn't saved.
                self.language.this_run = true;
                eprintln!("leia-gui: the language can't be saved: {e}");
            }
        }
        if self.open.session().is_some() && self.open_on_start.take().is_some() {
            self.open.open_typed(&self.client);
        }
    }

    /// Another index opened, or the index closed: the index screens start anew, the marks go.
    fn index_changed(&mut self) {
        self.overview.index_changed();
        self.terms.index_changed();
        self.documents.index_changed();
        self.search.index_changed();
        self.commits.index_changed();
        self.check.index_changed();
        self.convert.index_changed();
        self.index_menu.index_changed();
        self.history.clear();
        self.walking = None;
    }

    /// Asks for the runtimes' states again, unless it is asking: jars loaded or About opened.
    fn read_runtimes(&mut self) {
        if self.runtimes_call.is_none() {
            self.runtimes_call = Some(self.client.call::<GetRuntimes>(GetRuntimesParams {}));
        }
    }

    fn go(&mut self, place: Nav) {
        if self.place == Nav::Log && place != Nav::Log {
            self.log.close(&self.client);
        }
        self.place = place;
        self.entered(place);
        self.start_shown();
    }

    /// Starts what a place that needs no index shows, as it is entered.
    fn entered(&mut self, place: Nav) {
        match place {
            Nav::Runtimes => self.runtimes.ensure_started(&self.client),
            Nav::Log => self.log.ensure_started(&self.client),
            Nav::Jars => self.jars.refresh(&self.client),
            _ => {}
        }
    }

    /// Starts the shown index screen's session once it can be used, and again once leia ended it
    /// for another index.
    fn start_shown(&mut self) {
        let tr = &self.language.tr.clone();
        if shell::blocked(tr, self.place, self.facts()).is_some() {
            return;
        }
        match self.place {
            Nav::Overview => self.overview.ensure_started(&self.client),
            Nav::Terms => self.terms.ensure_started(&self.client),
            Nav::Documents => self.documents.ensure_started(&self.client),
            Nav::Search => self.search.ensure_started(&self.client),
            Nav::Commits => self.commits.ensure_started(&self.client),
            Nav::Check => self.check.ensure_started(&self.client),
            Nav::Convert => self.convert.ensure_started(&self.client),
            Nav::Analysis => self.analysis.ensure_started(&self.client),
            _ => {}
        }
    }

    /// A hand-off to another place: the place it leaves is kept for Back, where it is now with it.
    fn hand_off(&mut self, hand_off: HandOff) {
        let from = self.place;
        let mark = self.mark(from);
        self.history.push(from, mark);
        match hand_off {
            HandOff::Terms(show) => {
                self.terms.show(show);
                self.go(Nav::Terms);
            }
            HandOff::Documents(show) => {
                self.documents.show(show);
                self.go(Nav::Documents);
            }
            HandOff::Search(show) => {
                self.search.show(show);
                self.go(Nav::Search);
            }
            HandOff::Analysis(show) => {
                self.analysis.show(show);
                self.go(Nav::Analysis);
            }
            HandOff::Commits(show) => {
                self.commits.show(show);
                self.go(Nav::Commits);
            }
        }
    }

    /// What the documents asked of the others: the terms of a field, or the walk's next posting,
    /// which the terms step to and hand back.
    fn documents_out(&mut self, out: documents::Out) {
        match out {
            documents::Out::Terms(show) => self.hand_off = Some(HandOff::Terms(show)),
            documents::Out::Search(show) => self.hand_off = Some(HandOff::Search(show)),
            documents::Out::Analysis(show) => self.hand_off = Some(HandOff::Analysis(show)),
            documents::Out::Commit(show) => self.hand_off = Some(HandOff::Commits(show)),
            documents::Out::Walk { forward } => {
                if self.documents.walk() == Some(DocumentsWalk::SearchHits) {
                    self.search.step_hit(&self.client, forward);
                    return;
                }
                if self.walking.is_some() {
                    return;
                }
                let from = self.terms.hit().map(|(hit, _)| hit.index);
                if let Some(from) = from
                    && self.terms.step_posting(&self.client, forward)
                {
                    self.walking = Some(from);
                }
            }
        }
    }

    /// The walk's step, once the terms are at the next posting: the documents show it.
    fn follow_walk(&mut self) {
        let Some(from) = self.walking else {
            return;
        };
        if self.terms.calling() {
            return;
        }
        match self.terms.hit() {
            Some((_, true)) => {}
            Some((hit, false)) => {
                if hit.index != from {
                    let hit = hit.clone();
                    self.documents.walked(&self.client, hit);
                }
                self.walking = None;
            }
            None => self.walking = None,
        }
    }

    /// Keeps where a place's view is, if the place has marks (MK-1): its mark, if it could.
    fn mark(&mut self, place: Nav) -> Option<i64> {
        match place {
            Nav::Terms => {
                let mark = self.history.next_mark();
                self.terms.mark(&self.client, mark).then_some(mark)
            }
            Nav::Documents => {
                let mark = self.history.next_mark();
                self.documents.mark(&self.client, mark).then_some(mark)
            }
            Nav::Search => {
                let mark = self.history.next_mark();
                self.search.mark(&self.client, mark).then_some(mark)
            }
            Nav::Commits => {
                let mark = self.history.next_mark();
                self.commits.mark(&self.client, mark).then_some(mark)
            }
            _ => None,
        }
    }

    /// Back to the place the last hand-off came from, where its view was.
    fn back(&mut self) {
        let Some(entry) = self.history.pop() else {
            return;
        };
        self.go(entry.place);
        if let Some(mark) = entry.mark {
            match entry.place {
                Nav::Terms => self.terms.restore(&self.client, mark),
                Nav::Documents => self.documents.restore(&self.client, mark),
                Nav::Search => self.search.restore(&self.client, mark),
                Nav::Commits => self.commits.restore(&self.client, mark),
                _ => {}
            }
        }
    }

    fn busy(&self) -> bool {
        let tr = &self.language.tr;
        self.connecting
            || self.ended.is_none()
                && (self.open.busy()
                    || self.runtimes.busy()
                    || (self.place == Nav::Overview
                        && (self.overview.busy()
                            || (self.overview.waiting()
                                && shell::blocked(tr, self.place, self.facts()).is_none())))
                    || (self.place == Nav::Terms
                        && (self.terms.busy()
                            || (self.terms.waiting()
                                && shell::blocked(tr, self.place, self.facts()).is_none())))
                    || (self.place == Nav::Documents
                        && (self.documents.busy()
                            || (self.documents.waiting()
                                && shell::blocked(tr, self.place, self.facts()).is_none())))
                    || (self.place == Nav::Search
                        && (self.search.busy()
                            || (self.search.waiting()
                                && shell::blocked(tr, self.place, self.facts()).is_none())))
                    || (self.place == Nav::Commits
                        && (self.commits.busy()
                            || (self.commits.waiting()
                                && shell::blocked(tr, self.place, self.facts()).is_none())))
                    || (self.place == Nav::Check
                        && (self.check.busy()
                            || (self.check.waiting()
                                && shell::blocked(tr, self.place, self.facts()).is_none())))
                    || (self.place == Nav::Analysis
                        && (self.analysis.busy()
                            || (self.analysis.waiting()
                                && shell::blocked(tr, self.place, self.facts()).is_none())))
                    || (self.place == Nav::Log && (self.log.busy() || self.log.waiting()))
                    || (self.place == Nav::Jars && (self.jars.busy() || self.jars.waiting()))
                    || self.about.busy()
                    || self.index_menu.busy()
                    || self.walking.is_some()
                    || self.export.busy()
                    || (self.place == Nav::Convert
                        && (self.convert.busy()
                            || (self.convert.waiting()
                                && shell::blocked(tr, self.place, self.facts()).is_none())))
                    || self.runtimes_call.is_some()
                    || self.languages_call.is_some()
                    || self.home_call.is_some()
                    || (self.place == Nav::Patterns && self.patterns.busy())
                    || self.open_on_start.is_some())
    }

    /// Restyles and saves after a change of the look: the theme, the zoom, the motion.
    fn appearance_changed(&mut self, ctx: &egui::Context) {
        let reduced = self.reduced_by_flag || self.settings.reduced();
        theme::set(ctx, self.settings.theme, reduced);
        ctx.set_zoom_factor(self.settings.zoom);
        self.settings.save();
    }

    /// The language chosen in the Appearance popup, shown from the next frame on and saved by leia,
    /// which the TUI reads too; where leia can't save it, it holds for this run (SH-9).
    fn choose_language(&mut self, lang: crate::i18n::Lang) {
        let can_save = self.language.can_save;
        if can_save {
            self.language_save = Some(self.client.call::<SetLanguage>(SetLanguageParams {
                code: Some(lang.0.clone()),
            }));
        }
        self.language.choose(lang, can_save);
    }

    /// Ctrl+T cycles the themes; Ctrl +/−/0 (eframe's) and Ctrl and the wheel zoom, kept within
    /// the limits and saved.
    fn appearance_keys(&mut self, ctx: &egui::Context) {
        if ctx.input_mut(|i| i.consume_key(Modifiers::CTRL, Key::T)) {
            self.settings.theme = self.settings.theme.next();
            self.appearance_changed(ctx);
        }
        let now = ctx.input(|i| i.time);
        let steps = self.wheel_zoom.steps(ctx.input(|i| i.zoom_delta()));
        if steps != 0 {
            // Shown at the limits too, where it stays.
            self.zoom_shown = Some(now);
            let zoom = settings::zoom_step(self.settings.zoom, steps);
            if zoom != self.settings.zoom {
                self.settings.zoom = zoom;
                self.appearance_changed(ctx);
            }
        }
        if let Some(zoom) = self.keys_zoom.adopt(ctx.zoom_factor(), self.settings.zoom) {
            self.settings.zoom = zoom;
            self.zoom_shown = Some(now);
            self.appearance_changed(ctx);
        }
        if let Some(since) = self.zoom_shown
            && !appearance::show_zoom(ctx, self.settings.zoom, since)
        {
            self.zoom_shown = None;
        }
    }

    /// The places' shortcuts, Ctrl and the TUI's key; a blocked place shows why. Shift must be as
    /// the shortcut has it, so that a screen's Ctrl+Shift+D isn't the runtimes' Ctrl+D.
    fn shortcut(ctx: &egui::Context) -> Option<Nav> {
        Nav::INDEX.iter().chain(&Nav::TOOLS).copied().find(|place| {
            let (modifiers, key) = place.shortcut();
            keys::consume_exact(ctx, modifiers, key)
        })
    }

    /// What decides whether a place can be used (SH-2).
    fn facts(&self) -> shell::Facts<'_> {
        let opened = self.opened.as_ref();
        shell::Facts {
            opened,
            remote: self.endpoint.remote().map(|t| t.destination.as_str()),
            runtimes: &self.runtime_states,
            missing_runtime: opened
                .filter(|o| o.mode == OpenMode::DirectoryOnly)
                .and_then(|o| self.open.missing_runtime(&o.path)),
        }
    }

    fn content(&mut self, ui: &mut Ui, remote: &mut Remote) -> Option<Nav> {
        let tr = &crate::words::tr(ui.ctx());
        if let Some(blocked) = shell::blocked(tr, self.place, self.facts()) {
            return self.blocked(ui, &blocked, remote);
        }
        match self.place {
            Nav::Open => {
                let current = self.opened.clone();
                let host = self.endpoint.remote().map(|t| t.destination.clone());
                let nav = self
                    .open
                    .ui(ui, &self.client, current.as_ref(), host.as_deref());
                match (self.open.take_index_ask(), &self.opened) {
                    (Some(true), Some(opened)) => self.index_menu.reopen(tr, &self.client, opened),
                    (Some(false), Some(_)) => self.index_menu.close(&self.client),
                    _ => {}
                }
                nav
            }
            Nav::Runtimes => {
                self.runtimes.ui(ui, &self.client, &self.runtime_states);
                None
            }
            Nav::Patterns => self.patterns.ui(ui),
            Nav::Overview => {
                if let Some(opened) = self.opened.clone() {
                    let blocked = self.export.blocked();
                    self.hand_off = self.overview.ui(ui, &self.client, &opened, blocked);
                }
                if let Some(field) = self.overview.take_export() {
                    self.export.start(
                        &self.client,
                        &Export::Terms(field),
                        self.endpoint.remote().map(|t| t.destination.as_str()),
                    );
                }
                None
            }
            Nav::Terms => {
                let blocked = self.export.blocked();
                if let Some(opened) = self.opened.clone()
                    && let Some(show) = self.terms.ui(ui, &self.client, &opened, blocked)
                {
                    self.hand_off = Some(HandOff::Documents(show));
                }
                if let Some(show) = self.terms.take_search() {
                    self.hand_off = Some(HandOff::Search(show));
                }
                if let Some(field) = self.terms.take_export() {
                    self.export.start(
                        &self.client,
                        &Export::Terms(field),
                        self.endpoint.remote().map(|t| t.destination.as_str()),
                    );
                }
                None
            }
            Nav::Documents => {
                self.documents.set_search_ready(self.search.can_explain());
                if let Some(opened) = self.opened.clone()
                    && let Some(out) = self.documents.ui(ui, &self.client, &opened)
                {
                    self.documents_out(out);
                }
                None
            }
            Nav::Search => {
                if let Some(opened) = self.opened.clone() {
                    self.search.ui(ui, &self.client, &opened);
                }
                if let Some(hand_off) = self.search.take_why() {
                    self.hand_off = Some(hand_off);
                }
                None
            }
            Nav::Commits => {
                if let Some(opened) = self.opened.clone() {
                    self.hand_off = self.commits.ui(ui, &self.client, &opened);
                }
                None
            }
            Nav::Check => {
                if self.opened.is_some() {
                    self.check.ui(ui, &self.client);
                }
                None
            }
            Nav::Analysis => {
                let opened = self.opened.clone();
                self.analysis.ui(ui, &self.client, opened.as_ref())
            }
            Nav::Log => {
                self.log.ui(ui, &self.client, &remote.log);
                None
            }
            Nav::Remote => {
                let recents = self.settings.remotes.clone();
                let nav = remote_screen::page(ui, remote, &recents);
                if nav == Some(Nav::Log) {
                    self.log.show_connection();
                }
                nav
            }
            Nav::Convert => match self.convert.ui(ui, &self.client)? {
                convert::Out::OpenCopy(path) => {
                    self.open.start(&self.client, Some(path.clone()), None);
                    self.open_on_start = Some(path);
                    Some(Nav::Open)
                }
                convert::Out::Runtimes => Some(Nav::Runtimes),
            },
            Nav::Jars => self.jars.ui(
                ui,
                &self.client,
                &self.runtime_states,
                self.endpoint.remote().map(|t| t.destination.as_str()),
            ),
        }
    }

    /// A place that can't be used: what it lacks, and the actions that help (SH-2).
    fn blocked(
        &mut self,
        ui: &mut Ui,
        blocked: &shell::Blocked,
        remote: &mut Remote,
    ) -> Option<Nav> {
        ui.add_space(if theme::compact(ui) { 60.0 } else { 140.0 });
        let buttons: Vec<states::Action<'_>> = blocked
            .actions
            .iter()
            .map(|(label, variant, _)| (label.as_str(), *variant))
            .collect();
        let clicked =
            states::empty_state(ui, blocked.glyph, &blocked.title, &blocked.body, &buttons)?;
        match blocked.actions[clicked].2 {
            shell::Help::Open => Some(Nav::Open),
            shell::Help::Runtimes => Some(Nav::Runtimes),
            shell::Help::Disconnect => {
                remote.ask(Ask::Leave);
                None
            }
            shell::Help::OpenWithReader => {
                if let Some(path) = self.opened.as_ref().map(|o| o.path.clone()) {
                    self.open.with_reader(&self.client, &path);
                }
                Some(Nav::Open)
            }
        }
    }

    /// With `--screenshot`: once nothing has run for a second, saves a frame and closes.
    fn screenshot(&mut self, ctx: &egui::Context) {
        let busy = self.busy() || self.tabs > 0 || !self.presses.is_empty();
        let Some(shot) = &mut self.screenshot else {
            return;
        };
        if shot.saved.load(Ordering::Acquire) {
            ctx.send_viewport_cmd(egui::ViewportCommand::Close);
            return;
        }
        if busy {
            shot.idle_since = None;
        } else if shot.idle_since.is_none() {
            shot.idle_since = Some(Instant::now());
        }
        if !shot.requested
            && shot
                .idle_since
                .is_some_and(|t| t.elapsed() > Duration::from_secs(1))
        {
            shot.requested = true;
            let path = shot.path.clone();
            let saved = Arc::clone(&shot.saved);
            let repaint = ctx.clone();
            ctx.request_screenshot(move |image| {
                if let Err(e) = save_png(&path, &image) {
                    eprintln!("can't save {}: {e}", path.display());
                }
                saved.store(true, Ordering::Release);
                repaint.request_repaint();
            });
        }
        ctx.request_repaint_after(Duration::from_millis(100));
    }
}

impl App {
    /// With `--tab`: presses Tab once a frame, once nothing runs any more, as a user would.
    /// With `--tab` and `--press`: presses a key once a frame, once nothing runs any more, as a
    /// user would; the Tabs first.
    fn raw_input(&mut self, ctx: &egui::Context, raw_input: &mut egui::RawInput) {
        if self.busy() {
            return;
        }
        let press = if self.tabs > 0 {
            self.tabs -= 1;
            Some(Press::Key(Modifiers::NONE, Key::Tab))
        } else {
            self.presses.pop_front()
        };
        match press {
            Some(Press::Key(modifiers, key)) => {
                for pressed in [true, false] {
                    raw_input.events.push(egui::Event::Key {
                        key,
                        physical_key: Some(key),
                        pressed,
                        repeat: false,
                        modifiers,
                    });
                }
                ctx.request_repaint();
            }
            Some(Press::Text(text)) => {
                raw_input.events.push(egui::Event::Text(text));
                ctx.request_repaint();
            }
            None => {}
        }
    }

    /// Draws a frame; `remote` is what outlives this leia, the connection's form and log.
    fn frame(&mut self, ui: &mut Ui, remote: &mut Remote) {
        // The language's translator, for this frame's widgets (leia's ADR 0155 §4).
        words::install(ui.ctx(), &self.language.tr);
        self.connecting =
            remote.connector.connecting().is_some() && remote.connector.prompts.is_empty();
        if self.ended.is_none()
            && let Some(ended) = self.client.ended()
        {
            remote.log.ended(&self.endpoint, &ended.status);
            self.ended = Some(failure::Failure::ended(&self.endpoint, &ended));
        }
        if let Some(failure) = &self.ended {
            let recents = self.settings.remotes.clone();
            failure::ui(ui, self.frameless, Some(failure), remote, &recents);
            let ctx = ui.ctx().clone();
            if self.frameless {
                window::outline(&ctx);
                window::resize_edges(&ctx);
            }
            self.screenshot(&ctx);
            return;
        }
        self.poll();
        // getLanguages may have answered.
        words::install(ui.ctx(), &self.language.tr);
        let tr = &self.language.tr.clone();
        let ctx = ui.ctx().clone();
        self.hints.update(&ctx);
        keys::begin_frame(&ctx);
        // The dialogs first, so that their keys (Esc, Enter) come before the page's.
        self.export.ui(&ctx, &self.client);
        let about_nav = {
            let opened = self.opened.as_ref();
            let missing = opened
                .filter(|o| o.mode == OpenMode::DirectoryOnly)
                .and_then(|o| self.open.missing_runtime(&o.path));
            self.about.ui(
                &ctx,
                &about::Facts {
                    runtimes: &self.runtime_states,
                    servers: &self.runtime_servers,
                    opened,
                    missing_runtime: missing,
                    language: &self.language,
                    remote: remote.host(),
                    update: (self.updates.enabled(), self.updates.newer()),
                },
            )
        };
        // Asked once, on the first start, over whatever shows (ADR 0171).
        self.updates.dialog(&ctx, &self.client);
        self.appearance_keys(&ctx);

        let width = ctx.content_rect().width();
        let narrow = width < shell::NARROW;
        if self.narrow.is_some_and(|was| was != narrow) {
            self.sidebar = None;
        }
        self.narrow = Some(narrow);
        let mut collapsed = self.sidebar.unwrap_or(narrow);
        if ctx.input_mut(|i| i.consume_key(Modifiers::CTRL, Key::B)) {
            collapsed = !collapsed;
            self.sidebar = Some(collapsed);
        }
        let sidebar = if collapsed {
            shell::RAIL
        } else {
            shell::SIDEBAR
        };
        let compact = width - sidebar < theme::COMPACT;
        theme::set_compact(&ctx, compact);
        let mut go = Self::shortcut(&ctx).or(about_nav);
        // The open index's shortcuts come before the screens' Ctrl+R and Ctrl+W.
        if let Some(opened) = &self.opened {
            self.index_menu.keys(&ctx, &self.client, opened);
        }

        keys::region(&ctx, keys::Region::Sidebar);
        Panel::left("sidebar") // not words: a panel's id
            .exact_size(sidebar)
            .resizable(false)
            .frame(Frame::new().fill(theme::side().bg))
            .show(ui, |ui| {
                let facts = self.facts();
                if let Some(place) = theme::in_side(|| {
                    shell::sidebar(ui, self.place, collapsed, self.frameless, facts)
                }) {
                    go = Some(place);
                }
            });
        keys::region(&ctx, keys::Region::TitleBar);
        let mut appearance = appearance::Changed::default();
        let mut going_back = ctx.input_mut(|i| i.consume_key(Modifiers::ALT, Key::ArrowLeft));
        let mut export_document = None;
        let mut jobs_action = jobs::JobsAction::default();
        let mut about_opened = false;
        let mut badge = None;
        Panel::top("titlebar") // not words: a panel's id
            .exact_size(window::BAR)
            .resizable(false)
            .frame(Frame::new().fill(theme::c().bg))
            .show(ui, |ui| {
                let place = self.place;
                let opened = self.opened.clone();
                let blocked = shell::blocked(tr, place, self.facts()).is_some();
                let settings = &mut self.settings;
                let reduced_by_flag = self.reduced_by_flag;
                let language = &self.language;
                let runtimes = &mut self.runtimes;
                let overview = &mut self.overview;
                let documents = &self.documents;
                let export = &self.export;
                let convert = &self.convert;
                let commits = &mut self.commits;
                let check = &mut self.check;
                let patterns = &mut self.patterns;
                let index_menu = &mut self.index_menu;
                let about = &mut self.about;
                let updates = &self.updates;
                let update_check = self.updates.enabled();
                let remote_ref = &*remote;
                let badge = &mut badge;
                let client = &self.client;
                let go = &mut go;
                let back = self.history.last().map(|e| e.place);
                let bar = shell::titlebar(ui, place, collapsed, self.frameless, back, |ui| {
                    match place {
                        Nav::Runtimes => runtimes.actions(ui, client),
                        Nav::Overview if !blocked => {
                            let features = opened.as_ref().map_or(&[][..], |o| &o.features[..]);
                            overview.actions(ui, client, features);
                        }
                        Nav::Documents if !blocked => {
                            let features = opened.as_ref().map_or(&[][..], |o| &o.features[..]);
                            export_document = documents.actions(ui, features, export.blocked());
                        }
                        Nav::Commits if !blocked => commits.actions(ui, client),
                        Nav::Check if !blocked => check.actions(ui, client),
                        Nav::Patterns => {
                            if let Some(place) = patterns.actions(ui) {
                                *go = Some(place);
                            }
                        }
                        _ => {
                            if let Some(opened) = &opened {
                                if !compact {
                                    theme::role(
                                        ui,
                                        Role::Secondary,
                                        shell::file_name(&opened.path),
                                    );
                                }
                            } else if !compact {
                                theme::role(ui, Role::Faint, tr.t("gui-shell-no-index"));
                            }
                        }
                    }
                    let own = match place {
                        Nav::Runtimes | Nav::Patterns => true,
                        Nav::Overview | Nav::Documents | Nav::Commits | Nav::Check => !blocked,
                        _ => false,
                    };
                    // A newer release, quietly (ADR 0171).
                    updates.badge(ui, own || compact);
                    // The remote leia's badge (ADR 0157), before the open index's.
                    *badge = remote_screen::badge(ui, remote_ref, own || compact);
                    // The open index's menu (OP-4, OP-5): brief beside a place's own actions.
                    if let Some(opened) = &opened {
                        index_menu.button(ui, client, opened, own || compact);
                    }
                    // The jobs (SH-6): the export hidden, whose dialog its link shows again, and
                    // the Converter's copy, whose link leads to it.
                    let running: Vec<jobs::Job> =
                        export.job(tr).into_iter().chain(convert.job(tr)).collect();
                    jobs_action = jobs::jobs_indicator(ui, &running, false);
                    about_opened = about.button(ui);
                    // Left to right: the appearance last, nearest the window's buttons.
                    appearance =
                        appearance::button(ui, settings, reduced_by_flag, language, update_check);
                });
                if bar.toggle_sidebar {
                    self.sidebar = Some(!collapsed);
                }
                going_back |= bar.back;
            });
        if appearance.look {
            self.appearance_changed(&ctx);
        }
        if let Some(lang) = appearance.language {
            self.choose_language(lang);
        }
        if let Some(on) = appearance.update_check {
            self.updates.set(&self.client, on);
        }
        if about_opened {
            self.read_runtimes();
        }
        match badge {
            Some(remote_screen::BadgeOut::Disconnect) => remote.ask(Ask::Leave),
            Some(remote_screen::BadgeOut::Connection) => go = Some(Nav::Remote),
            None => {}
        }
        if let Some(doc_id) = export_document {
            self.export.start(
                &self.client,
                &Export::Document(doc_id),
                self.endpoint.remote().map(|t| t.destination.as_str()),
            );
        }
        if jobs_action.open.is_some() {
            self.export.show_dialog();
        }
        // The export's job comes first, when there is one.
        let export_jobs = usize::from(self.export.job(tr).is_some());
        match jobs_action.cancel {
            Some(i) if i < export_jobs => self.export.dismiss(&self.client),
            Some(_) => self.convert.stop(&self.client),
            None => {}
        }
        if let Some(place) = jobs_action.go {
            go = Some(place);
        }
        keys::region(&ctx, keys::Region::Content);
        egui::CentralPanel::default()
            .frame(Frame::new().fill(theme::c().bg))
            .show(ui, |ui| {
                let viewport = ui.available_height();
                egui::ScrollArea::vertical()
                    .auto_shrink(false)
                    .show(ui, |ui| {
                        let (x, y) = if compact { (20, 20) } else { (40, 32) };
                        // The page's bottom edge, which moves with the scroll as the cursor does.
                        theme::set_page_bottom(
                            ui.ctx(),
                            ui.max_rect().top() + viewport - f32::from(y),
                        );
                        let max = match self.place {
                            Nav::Runtimes | Nav::Convert | Nav::Remote => 720.0,
                            Nav::Overview => 967.0,
                            Nav::Terms
                            | Nav::Documents
                            | Nav::Search
                            | Nav::Commits
                            | Nav::Check
                            | Nav::Analysis
                            | Nav::Log
                            | Nav::Jars => 1280.0,
                            Nav::Patterns => self.patterns.pattern.width(),
                            _ => 640.0,
                        };
                        let room = ui.available_width() - 2.0 * f32::from(x);
                        let width = room.min(max);
                        // Centred when there is room; a margin can't hold the offset (i8).
                        let offset = ((room - width) / 2.0).max(0.0);
                        Frame::new()
                            .inner_margin(Margin::symmetric(x, y))
                            .show(ui, |ui| {
                                ui.horizontal_top(|ui| {
                                    ui.add_space(offset);
                                    ui.vertical(|ui| {
                                        ui.set_width(width);
                                        ui.spacing_mut().item_spacing.y = 24.0;
                                        if let Some(place) = self.content(ui, remote) {
                                            go = Some(place);
                                        }
                                    });
                                });
                            });
                    });
            });
        if let Some(place) = go {
            self.go(place);
        }
        if let Some(hand_off) = self.hand_off.take() {
            self.hand_off(hand_off);
        }
        if going_back {
            self.back();
        }
        keys::legend(&ctx);
        if self.frameless {
            window::outline(&ctx);
            window::resize_edges(&ctx);
        }
        self.screenshot(&ctx);
        if self.busy() {
            ctx.request_repaint_after(Duration::from_millis(100));
        }
    }
}

fn save_png(path: &std::path::Path, image: &egui::ColorImage) -> anyhow::Result<()> {
    let file = std::io::BufWriter::new(std::fs::File::create(path)?);
    let [width, height] = image.resolution();
    let mut encoder = png::Encoder::new(file, width as u32, height as u32);
    encoder.set_color(png::ColorType::Rgba);
    encoder.set_depth(png::BitDepth::Eight);
    let mut writer = encoder.write_header()?;
    writer.write_image_data(image.as_raw())?;
    Ok(())
}

/// Where an index opened from the Open place leads (issue #3): its overview, or,
/// opened without a reader, its commits, which need none; nowhere from another place, or where the
/// Open place was asked to stay.
fn after_open(place: Nav, mode: OpenMode, stay: bool) -> Option<Nav> {
    (place == Nav::Open && !stay).then_some(match mode {
        OpenMode::Reader => Nav::Overview,
        OpenMode::DirectoryOnly => Nav::Commits,
    })
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn an_index_opened_shows_its_overview_or_without_a_reader_its_commits() {
        assert_eq!(
            after_open(Nav::Open, OpenMode::Reader, false),
            Some(Nav::Overview)
        );
        assert_eq!(
            after_open(Nav::Open, OpenMode::DirectoryOnly, false),
            Some(Nav::Commits)
        );
        // --screen open with --open stays, as do the places an open came from elsewhere.
        assert_eq!(after_open(Nav::Open, OpenMode::Reader, true), None);
        assert_eq!(after_open(Nav::Terms, OpenMode::Reader, false), None);
    }

    #[test]
    fn a_press_names_its_key_and_modifiers() {
        let ctrl = Modifiers::CTRL | Modifiers::COMMAND;
        assert_eq!(press("ctrl+a").unwrap(), (ctrl, Key::A));
        assert_eq!(
            press("ctrl+shift+s").unwrap(),
            (ctrl | Modifiers::SHIFT, Key::S)
        );
        assert_eq!(press("tab").unwrap(), (Modifiers::NONE, Key::Tab));
        assert_eq!(
            press("arrowdown").unwrap(),
            (Modifiers::NONE, Key::ArrowDown)
        );
        assert!(press("hyper+a").is_err());
        assert!(press("ctrl+nokey").is_err());
    }
}
