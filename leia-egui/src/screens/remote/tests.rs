//! The Remote place's words and form, and ssh's questions as dialogs, drawn headless.

use super::*;
use crate::{
    remote::{
        askpass::Kind,
        connector::{Failed, key_field},
    },
    words::english,
};
use leia_widgets::theme;

fn target() -> RemoteTarget {
    RemoteTarget::new("ana@index-host", "leia", false)
}

/// Draws `add` over a context of the English words and the dark theme, with `events`, for a few
/// frames: the answers of the last.
fn drawn<R>(events: &[egui::Event], mut add: impl FnMut(&egui::Context, &mut Ui) -> R) -> Vec<R> {
    let ctx = egui::Context::default();
    theme::apply(&ctx, theme::Theme::ZincDark, true);
    let mut answers = Vec::new();
    for frame in 0..3 {
        let input = egui::RawInput {
            screen_rect: Some(egui::Rect::from_min_size(
                egui::Pos2::ZERO,
                egui::vec2(900.0, 700.0),
            )),
            events: if frame == 2 {
                events.to_vec()
            } else {
                Vec::new()
            },
            ..egui::RawInput::default()
        };
        let mut output = ctx.run_ui(input, |ui| {
            crate::words::install(ui.ctx(), &english());
            let ctx = ui.ctx().clone();
            answers.push(add(&ctx, ui));
        });
        output.textures_delta.clear();
    }
    answers
}

fn ctrl_enter() -> egui::Event {
    egui::Event::Key {
        key: Key::Enter,
        physical_key: Some(Key::Enter),
        pressed: true,
        repeat: false,
        modifiers: Modifiers::CTRL | Modifiers::COMMAND,
    }
}

#[test]
fn ctrl_enter_connects_to_the_destination_typed_with_leia_by_default() {
    let mut form = Form {
        destination: "ana@index-host".into(),
        ..Form::default()
    };
    let outs = drawn(&[ctrl_enter()], |_, ui| {
        form_view(ui, &mut form, &[], Status::Idle, &[], true)
    });
    let target = outs[2].connect.clone().expect("a connect");
    assert_eq!(target.destination, "ana@index-host");
    assert_eq!(target.command, "leia");
}

#[test]
fn a_destination_that_cant_be_one_is_refused_with_why() {
    let mut form = Form {
        destination: "ana@index host".into(),
        ..Form::default()
    };
    let outs = drawn(&[ctrl_enter()], |_, ui| {
        form_view(ui, &mut form, &[], Status::Idle, &[], true)
    });
    assert_eq!(outs[2].connect, None);
    assert_eq!(form.problem, Some(Problem::Space));
    assert_eq!(
        problem_words(&english(), Problem::Space),
        "A destination has no spaces."
    );
}

#[test]
fn a_key_file_goes_to_ssh_and_one_not_on_this_machine_is_refused() {
    let dir = std::env::temp_dir().join(format!("leia-form-key-{}", std::process::id()));
    std::fs::create_dir_all(&dir).unwrap();
    let key = dir.join("id_ed25519");
    std::fs::write(&key, "key").unwrap();
    let mut form = Form {
        destination: "ana@index-host".into(),
        key: key_field(&key.to_string_lossy()),
        ..Form::default()
    };
    let outs = drawn(&[ctrl_enter()], |_, ui| {
        form_view(ui, &mut form, &[], Status::Idle, &[], true)
    });
    let target = outs[2].connect.clone().expect("a connect");
    assert_eq!(target.key_path(), Some(key.to_string_lossy().into_owned()));
    assert!(target.ssh_args().contains(&"IdentitiesOnly=yes".to_owned()));

    form.key.set(dir.join("missing").to_string_lossy());
    let outs = drawn(&[ctrl_enter()], |_, ui| {
        form_view(ui, &mut form, &[], Status::Idle, &[], true)
    });
    assert_eq!(outs[2].connect, None);
    assert_eq!(form.problem, Some(Problem::NoKey));
    assert_eq!(
        problem_words(&english(), Problem::NoKey),
        "There's no such file on this machine."
    );
    std::fs::remove_dir_all(&dir).unwrap();
}

#[test]
fn a_recent_host_brings_its_key_file() {
    let recents = [RecentRemote {
        destination: "ana@index-host".into(),
        command: "~/leia/leia".into(),
        key: "~/.ssh/index".into(),
    }];
    let mut form = Form {
        key: key_field("~/.ssh/other"),
        problem: Some(Problem::NoKey),
        ..Form::default()
    };
    pick_recent(&mut form, &recents[0]);
    assert_eq!(form.destination, "ana@index-host");
    assert_eq!(form.command, "~/leia/leia");
    assert_eq!(form.problem, None);
    assert_eq!(form.target().key, "~/.ssh/index");
}

#[test]
fn while_it_connects_esc_cancels_and_connect_does_nothing() {
    let mut form = Form {
        destination: "ana@index-host".into(),
        ..Form::default()
    };
    let target = target();
    let esc = egui::Event::Key {
        key: Key::Escape,
        physical_key: Some(Key::Escape),
        pressed: true,
        repeat: false,
        modifiers: Modifiers::NONE,
    };
    let status = Status::Connecting {
        target: &target,
        seconds: 3,
        asking: false,
    };
    let lines = ["debug1: Connecting to index-host".to_owned()];
    let outs = drawn(&[esc, ctrl_enter()], |_, ui| {
        form_view(ui, &mut form, &[], status, &lines, true)
    });
    assert!(outs[2].cancel);
    assert_eq!(outs[2].connect, None);
}

#[test]
fn a_recent_host_reads_with_its_command_unless_leia() {
    let recent = |command: &str| RecentRemote {
        destination: "ana@index-host".into(),
        command: command.into(),
        key: String::new(),
    };
    assert_eq!(recent_label(&recent("leia")), "ana@index-host");
    assert_eq!(recent_label(&recent("")), "ana@index-host");
    assert_eq!(
        recent_label(&recent("~/leia/leia")),
        "ana@index-host · ~/leia/leia"
    );
}

#[test]
fn a_failure_says_the_host_and_what_helps() {
    let tr = &english();
    let failed = Failed {
        target: RemoteTarget::new("ssh://ana@index-host:2222", "leia", false),
        reason: Reason::HostKeyChanged,
        lines: Vec::new(),
        status: None,
    };
    let (title, body) = failure_words(tr, &failed);
    assert_eq!(title, "Couldn't connect to ssh://ana@index-host:2222");
    assert!(body.contains("ssh-keygen -R [index-host]:2222"), "{body}");
    assert!(hint(tr, Reason::NoLeia, &target(), &[]).contains("~/leia/leia"));
    assert!(hint(tr, Reason::NoSsh, &target(), &[]).contains("--ssh"));
}

#[test]
fn a_changed_key_s_hint_is_ssh_s_own_command() {
    let tr = &english();
    let failed = Failed {
        target: RemoteTarget::new("leia-sshd", "leia", false),
        reason: Reason::HostKeyChanged,
        lines: vec![
            "  remove with:".into(),
            "  ssh-keygen -f '/home/ana/.ssh/hosts' -R '[localhost]:2222'".into(),
            "Host key verification failed.".into(),
        ],
        status: Some("exit status: 255".into()),
    };
    let (_, body) = failure_words(tr, &failed);
    assert!(
        body.contains("ssh-keygen -f '/home/ana/.ssh/hosts' -R '[localhost]:2222'"),
        "{body}"
    );
    assert!(!body.contains("-R leia-sshd"), "{body}");
}

#[test]
fn the_window_s_title_names_the_host() {
    let log = crate::remote::log::ConnectionLog::default();
    let mut remote = Remote::new(log, "ssh".into());
    assert_eq!(window_title(&remote), "leia");
    remote.current = Some(crate::remote::Current {
        target: target(),
        version: serde_json::from_value(serde_json::json!({
            "name": "leia", "version": "1.1.0", "commit": "abc", "commitTime": "2026-12-09",
            "java": { "version": "25", "vendor": "Eclipse Adoptium", "home": "/opt/java" }
        }))
        .unwrap(),
        since: std::time::SystemTime::now(),
    });
    assert_eq!(window_title(&remote), "leia — ana@index-host");
}

fn prompt(kind: Kind, text: &str) -> Prompt {
    Prompt {
        id: 7,
        kind,
        text: text.into(),
    }
}

fn enter() -> egui::Event {
    egui::Event::Key {
        key: Key::Enter,
        physical_key: Some(Key::Enter),
        pressed: true,
        repeat: false,
        modifiers: Modifiers::NONE,
    }
}

#[test]
fn a_password_typed_and_entered_is_the_answer() {
    let prompt = prompt(Kind::Secret, "ana@index-host's password:");
    let mut input = Input::default();
    let events = [egui::Event::Text("hunter2".into()), enter()];
    let answers = drawn(&events, |ctx, _| {
        prompt_dialog(ctx, "ana@index-host", &prompt, &mut input)
    });
    assert_eq!(answers[2], Some(Some("hunter2".into())));
    input.wipe();
    assert!(input.text.is_empty());
}

#[test]
fn esc_on_the_host_s_key_answers_no() {
    let prompt = prompt(
        Kind::HostKey,
        "Are you sure you want to continue connecting (yes/no/[fingerprint])?",
    );
    let mut input = Input::default();
    let esc = egui::Event::Key {
        key: Key::Escape,
        physical_key: Some(Key::Escape),
        pressed: true,
        repeat: false,
        modifiers: Modifiers::NONE,
    };
    let answers = drawn(&[esc], |ctx, _| {
        prompt_dialog(ctx, "ana@index-host", &prompt, &mut input)
    });
    assert_eq!(answers[..2], [None, None]);
    assert_eq!(answers[2], Some(Some("no".into())));
}
