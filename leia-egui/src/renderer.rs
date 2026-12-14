//! How the window is drawn: wgpu's backend and, on DX12, how a frame reaches the screen.
//!
//! Over Remote Desktop, a DX12 swapchain made from the window's HWND, waited on through its
//! frame-latency object, flickers on every frame; locally it doesn't. In a remote session the GUI
//! therefore presents through DirectComposition, the path browsers take, without the waitable
//! object, and with a frame latency of 1: wgpu's swapchain has one buffer more than the latency,
//! and a buffer that RDP picks up after a newer one shows an older frame again, the screen left
//! for a moment after a switch. `--renderer` (or `LEIA_GUI_RENDERER`) chooses another path,
//! `--frame-latency` (or `LEIA_GUI_FRAME_LATENCY`) another latency, and wgpu's own `WGPU_BACKEND`,
//! `WGPU_DX12_PRESENTATION_SYSTEM` and `WGPU_DX12_USE_FRAME_LATENCY_WAITABLE_OBJECT` still win over
//! the field they name.

use std::sync::OnceLock;

use eframe::egui_wgpu::{WgpuConfiguration, WgpuSetup};
use eframe::wgpu::{Backends, Dx12SwapchainKind, Dx12UseFrameLatencyWaitableObject};

/// The renderer chosen on the command line.
#[derive(Clone, Copy, Debug, Default, PartialEq, Eq)]
pub enum Choice {
    /// wgpu's own choice locally; in a remote session, DX12 through DirectComposition.
    #[default]
    Auto,
    /// DX12, its swapchain from the window, waited on: wgpu's default.
    Dx12,
    /// DX12, its swapchain from the window, not waited on.
    Dx12NoWait,
    /// DX12 through DirectComposition, not waited on.
    Dx12Visual,
    Vulkan,
    Gl,
}

impl Choice {
    pub const ALL: [Choice; 6] = [
        Choice::Auto,
        Choice::Dx12,
        Choice::Dx12NoWait,
        Choice::Dx12Visual,
        Choice::Vulkan,
        Choice::Gl,
    ];

    pub fn slug(self) -> &'static str {
        match self {
            Choice::Auto => "auto",              // not words: the command line's name
            Choice::Dx12 => "dx12",              // not words: the command line's name
            Choice::Dx12NoWait => "dx12-nowait", // not words: the command line's name
            Choice::Dx12Visual => "dx12-visual", // not words: the command line's name
            Choice::Vulkan => "vulkan",          // not words: the command line's name
            Choice::Gl => "gl",                  // not words: the command line's name
        }
    }

    pub fn from_slug(slug: &str) -> Option<Self> {
        Self::ALL.into_iter().find(|c| c.slug() == slug)
    }

    /// What this choice sets, in a remote session or not; `None` leaves wgpu's default.
    fn plan(self, remote: bool) -> Plan {
        let dx12 = |presentation, waitable| Plan {
            backends: Some(Backends::DX12),
            presentation: Some(presentation),
            waitable: Some(waitable),
            latency: None,
        };
        match self {
            Choice::Auto if remote => Plan {
                backends: None,
                presentation: Some(Dx12SwapchainKind::DxgiFromVisual),
                waitable: Some(Dx12UseFrameLatencyWaitableObject::None),
                latency: Some(1),
            },
            Choice::Auto => Plan::default(),
            Choice::Dx12 => dx12(
                Dx12SwapchainKind::DxgiFromHwnd,
                Dx12UseFrameLatencyWaitableObject::Wait,
            ),
            Choice::Dx12NoWait => dx12(
                Dx12SwapchainKind::DxgiFromHwnd,
                Dx12UseFrameLatencyWaitableObject::None,
            ),
            Choice::Dx12Visual => dx12(
                Dx12SwapchainKind::DxgiFromVisual,
                Dx12UseFrameLatencyWaitableObject::None,
            ),
            Choice::Vulkan => Plan {
                backends: Some(Backends::VULKAN),
                ..Plan::default()
            },
            Choice::Gl => Plan {
                backends: Some(Backends::GL),
                ..Plan::default()
            },
        }
    }
}

/// The fields a choice sets.
#[derive(Debug, Default)]
struct Plan {
    backends: Option<Backends>,
    presentation: Option<Dx12SwapchainKind>,
    waitable: Option<Dx12UseFrameLatencyWaitableObject>,
    /// The frames queued at most, and one less than the swapchain's buffers.
    latency: Option<u32>,
}

/// The frame latencies `--frame-latency` takes: wgpu's DX12 allows up to 15.
pub const LATENCIES: std::ops::RangeInclusive<u32> = 1..=3;

/// wgpu's options for a choice, in a remote session or not, with the frame latency of
/// `--frame-latency`; `env` reads an environment variable, whose `WGPU_*` keep the field they
/// name.
pub fn wgpu_options(
    choice: Choice,
    remote: bool,
    latency: Option<u32>,
    env: impl Fn(&str) -> Option<String>,
) -> WgpuConfiguration {
    let mut options = WgpuConfiguration::default();
    let plan = choice.plan(remote);
    if let Some(latency) = latency.or(plan.latency) {
        options.surface.desired_maximum_frame_latency = Some(latency);
    }
    if let WgpuSetup::CreateNew(create) = &mut options.wgpu_setup {
        let instance = &mut create.instance_descriptor;
        if let Some(backends) = plan.backends
            && env("WGPU_BACKEND").is_none()
        {
            instance.backends = backends;
        }
        let dx12 = &mut instance.backend_options.dx12;
        if let Some(presentation) = plan.presentation
            && env("WGPU_DX12_PRESENTATION_SYSTEM").is_none()
        {
            dx12.presentation_system = presentation;
        }
        if let Some(waitable) = plan.waitable
            && env("WGPU_DX12_USE_FRAME_LATENCY_WAITABLE_OBJECT").is_none()
        {
            dx12.latency_waitable_object = waitable;
        }
    }
    options
}

/// Whether the GUI runs in a Remote Desktop session.
#[cfg(windows)]
pub fn remote_session() -> bool {
    const SM_REMOTESESSION: i32 = 0x1000;
    #[link(name = "user32")]
    #[rustfmt::skip]
    unsafe extern "system" { // not words: the ABI
        fn GetSystemMetrics(index: i32) -> i32;
    }
    // SAFETY: GetSystemMetrics takes an index and reads nothing else.
    unsafe { GetSystemMetrics(SM_REMOTESESSION) != 0 }
}

/// Whether the GUI runs in a Remote Desktop session: never, off Windows.
#[cfg(not(windows))]
pub fn remote_session() -> bool {
    false
}

/// What draws the window, as About shows it.
#[derive(Clone, Debug)]
pub struct Used {
    /// wgpu's backend: `Dx12`, `Vulkan`, `Gl`.
    pub backend: String,
    /// The adapter's name.
    pub adapter: String,
    pub choice: Choice,
    pub remote: bool,
    /// The frame latency asked for; `None` leaves wgpu's.
    pub latency: Option<u32>,
}

static USED: OnceLock<Used> = OnceLock::new();
static CHOSEN: OnceLock<(Choice, bool, Option<u32>)> = OnceLock::new();

/// Keeps the choice made at start, for About.
pub fn chose(choice: Choice, remote: bool, options: &WgpuConfiguration) {
    let _ = CHOSEN.set((
        choice,
        remote,
        options.surface.desired_maximum_frame_latency,
    ));
}

/// Keeps what draws the window, once the first frame knows it.
pub fn note(frame: &eframe::Frame) {
    if USED.get().is_some() {
        return;
    }
    let Some(state) = frame.wgpu_render_state() else {
        return;
    };
    let info = state.adapter.get_info();
    let (choice, remote, latency) = CHOSEN.get().copied().unwrap_or_default();
    let _ = USED.set(Used {
        backend: format!("{:?}", info.backend),
        adapter: info.name,
        choice,
        remote,
        latency,
    });
}

/// What draws the window, once known.
pub fn used() -> Option<&'static Used> {
    USED.get()
}

#[cfg(test)]
mod tests {
    use super::*;

    fn none(_: &str) -> Option<String> {
        None
    }

    fn setup(options: &WgpuConfiguration) -> &eframe::wgpu::InstanceDescriptor {
        match &options.wgpu_setup {
            WgpuSetup::CreateNew(create) => &create.instance_descriptor,
            WgpuSetup::Existing(_) => panic!("a new instance"),
        }
    }

    #[test]
    fn slugs_round_trip() {
        for choice in Choice::ALL {
            assert_eq!(Choice::from_slug(choice.slug()), Some(choice));
        }
        assert_eq!(Choice::from_slug("metal"), None);
    }

    #[test]
    fn auto_locally_is_wgpus_default() {
        assert_eq!(
            format!("{:?}", Choice::Auto.plan(false)),
            format!("{:?}", Plan::default())
        );
        let default = WgpuConfiguration::default();
        let options = wgpu_options(Choice::Auto, false, None, none);
        assert_eq!(setup(&options).backends, setup(&default).backends);
    }

    #[test]
    fn auto_remotely_presents_through_directcomposition_without_waiting() {
        let options = wgpu_options(Choice::Auto, true, None, none);
        let instance = setup(&options);
        let dx12 = &instance.backend_options.dx12;
        assert_eq!(dx12.presentation_system, Dx12SwapchainKind::DxgiFromVisual);
        assert!(matches!(
            dx12.latency_waitable_object,
            Dx12UseFrameLatencyWaitableObject::None
        ));
        // The other backends stay, should DX12 not be there.
        let default = WgpuConfiguration::default();
        assert_eq!(instance.backends, setup(&default).backends);
    }

    #[test]
    fn a_backend_chosen_is_the_only_one() {
        for (choice, backends) in [
            (Choice::Dx12, Backends::DX12),
            (Choice::Dx12NoWait, Backends::DX12),
            (Choice::Dx12Visual, Backends::DX12),
            (Choice::Vulkan, Backends::VULKAN),
            (Choice::Gl, Backends::GL),
        ] {
            for remote in [false, true] {
                let options = wgpu_options(choice, remote, None, none);
                assert_eq!(setup(&options).backends, backends, "{choice:?}");
            }
        }
        let options = wgpu_options(Choice::Dx12NoWait, false, None, none);
        let dx12 = &setup(&options).backend_options.dx12;
        assert_eq!(dx12.presentation_system, Dx12SwapchainKind::DxgiFromHwnd);
        assert!(matches!(
            dx12.latency_waitable_object,
            Dx12UseFrameLatencyWaitableObject::None
        ));
    }

    #[test]
    fn wgpus_variables_keep_their_field() {
        let env = |name: &str| (name == "WGPU_BACKEND").then(|| "vulkan".to_owned());
        let default = WgpuConfiguration::default();
        let options = wgpu_options(Choice::Gl, false, None, env);
        // The default read WGPU_BACKEND as this process has it; the choice left it alone.
        assert_eq!(setup(&options).backends, setup(&default).backends);
        let env = |name: &str| {
            (name == "WGPU_DX12_USE_FRAME_LATENCY_WAITABLE_OBJECT").then(|| "wait".to_owned())
        };
        let options = wgpu_options(Choice::Auto, true, None, env);
        let dx12 = &setup(&options).backend_options.dx12;
        assert_eq!(dx12.presentation_system, Dx12SwapchainKind::DxgiFromVisual);
        assert_eq!(
            format!("{:?}", dx12.latency_waitable_object),
            format!(
                "{:?}",
                setup(&default).backend_options.dx12.latency_waitable_object
            )
        );
    }

    #[test]
    fn the_frame_latency_is_one_remotely_else_wgpus() {
        let default = WgpuConfiguration::default();
        let local = wgpu_options(Choice::Auto, false, None, none);
        assert_eq!(
            local.surface.desired_maximum_frame_latency,
            default.surface.desired_maximum_frame_latency
        );
        let remote = wgpu_options(Choice::Auto, true, None, none);
        assert_eq!(remote.surface.desired_maximum_frame_latency, Some(1));
        let chosen = wgpu_options(Choice::Auto, true, Some(3), none);
        assert_eq!(chosen.surface.desired_maximum_frame_latency, Some(3));
        let chosen = wgpu_options(Choice::Dx12, false, Some(1), none);
        assert_eq!(chosen.surface.desired_maximum_frame_latency, Some(1));
    }
}
