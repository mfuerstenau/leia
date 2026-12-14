//! How the window is drawn: the wgpu backend preferred, chosen in Appearance or by `--renderer`.
//!
//! On Windows, wgpu chooses among DX12, Vulkan and GL, the adapter with the most power first.
//! Over Remote Desktop that may be Vulkan, whose frames flicker there, the more with a dialog
//! open; DX12 and GL don't. In a remote session, `auto` therefore prefers DX12, then GL.
//!
//! A choice is a preference, never a restriction: without an adapter of the backend preferred,
//! the GUI takes the best there is, so that a saved choice can't keep it from starting. Its
//! renderer is made once, at the start, so a choice applies from the next one. wgpu's own
//! `WGPU_BACKEND` still limits the backends there are.

use std::sync::{Arc, OnceLock};

use eframe::egui_wgpu::{WgpuConfiguration, WgpuSetup};
use eframe::wgpu::{self, Backend, DeviceType};

/// The renderer chosen.
#[derive(Clone, Copy, Debug, Default, PartialEq, Eq)]
pub enum Choice {
    /// wgpu's own choice; in a remote session, DX12, then GL.
    #[default]
    Auto,
    Dx12,
    Vulkan,
    Gl,
}

impl Choice {
    pub const ALL: [Choice; 4] = [Choice::Auto, Choice::Dx12, Choice::Vulkan, Choice::Gl];

    /// The choices this system can have: DX12 only on Windows.
    pub fn offered() -> impl Iterator<Item = Choice> {
        Self::ALL
            .into_iter()
            .filter(|c| cfg!(windows) || *c != Choice::Dx12)
    }

    pub fn slug(self) -> &'static str {
        match self {
            Choice::Auto => "auto",     // not words: the command line's name
            Choice::Dx12 => "dx12",     // not words: the command line's name
            Choice::Vulkan => "vulkan", // not words: the command line's name
            Choice::Gl => "gl",         // not words: the command line's name
        }
    }

    pub fn from_slug(slug: &str) -> Option<Self> {
        Self::ALL.into_iter().find(|c| c.slug() == slug)
    }

    /// The backend a choice names, `None` for `Auto`.
    pub fn backend(self) -> Option<Backend> {
        match self {
            Choice::Auto => None,
            Choice::Dx12 => Some(Backend::Dx12),
            Choice::Vulkan => Some(Backend::Vulkan),
            Choice::Gl => Some(Backend::Gl),
        }
    }

    /// The backends preferred, the first first, in a remote session or not; empty leaves the
    /// choice to wgpu.
    fn preferred(self, remote: bool) -> &'static [Backend] {
        match self {
            Choice::Auto if remote => &[Backend::Dx12, Backend::Gl],
            Choice::Auto => &[],
            Choice::Dx12 => &[Backend::Dx12],
            Choice::Vulkan => &[Backend::Vulkan],
            Choice::Gl => &[Backend::Gl],
        }
    }
}

/// wgpu's options for a choice, in a remote session or not.
pub fn wgpu_options(choice: Choice, remote: bool) -> WgpuConfiguration {
    let mut options = WgpuConfiguration::default();
    let preferred = choice.preferred(remote);
    if let WgpuSetup::CreateNew(create) = &mut options.wgpu_setup
        && !preferred.is_empty()
    {
        create.native_adapter_selector = Some(Arc::new(move |adapters, surface| {
            let usable: Vec<&wgpu::Adapter> = adapters
                .iter()
                .filter(|a| surface.is_none_or(|s| a.is_surface_supported(s)))
                .collect();
            let kinds: Vec<(Backend, DeviceType)> = usable
                .iter()
                .map(|a| {
                    let info = a.get_info();
                    (info.backend, info.device_type)
                })
                .collect();
            pick(&kinds, preferred)
                .map(|i| usable[i].clone())
                .ok_or_else(|| "no adapter can draw the window".to_owned()) // not words: wgpu's error, English
        }));
    }
    options
}

/// The adapter to take of `kinds`: one of the first backend preferred that has one, else of any,
/// the one with the most power first, as wgpu's default asks.
fn pick(kinds: &[(Backend, DeviceType)], preferred: &[Backend]) -> Option<usize> {
    let power = |kind: DeviceType| match kind {
        DeviceType::DiscreteGpu => 0,
        DeviceType::IntegratedGpu => 1,
        DeviceType::VirtualGpu => 2,
        DeviceType::Other => 3,
        DeviceType::Cpu => 4,
    };
    let rank = |backend: Backend| {
        preferred
            .iter()
            .position(|p| *p == backend)
            .unwrap_or(preferred.len())
    };
    (0..kinds.len()).min_by_key(|&i| (rank(kinds[i].0), power(kinds[i].1)))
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

/// What draws the window, as About and Appearance show it.
#[derive(Clone, Debug)]
pub struct Used {
    pub backend: Backend,
    /// The adapter's name.
    pub adapter: String,
    /// The choice it was made with.
    pub choice: Choice,
    pub remote: bool,
}

/// A backend as people know it: `DX12`, `Vulkan`, `OpenGL`.
pub fn backend_name(backend: Backend) -> String {
    match backend {
        Backend::Dx12 => "DX12".into(),     // not words: a product's name
        Backend::Vulkan => "Vulkan".into(), // not words: a product's name
        Backend::Gl => "OpenGL".into(),     // not words: a product's name
        Backend::Metal => "Metal".into(),   // not words: a product's name
        other => format!("{other:?}"),
    }
}

static USED: OnceLock<Used> = OnceLock::new();
static CHOSEN: OnceLock<(Choice, bool)> = OnceLock::new();

/// Keeps the choice made at start.
pub fn chose(choice: Choice, remote: bool) {
    let _ = CHOSEN.set((choice, remote));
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
    let (choice, remote) = CHOSEN.get().copied().unwrap_or_default();
    let _ = USED.set(Used {
        backend: info.backend,
        adapter: info.name,
        choice,
        remote,
    });
}

/// What draws the window, once known.
pub fn used() -> Option<&'static Used> {
    USED.get()
}

#[cfg(test)]
mod tests {
    use super::*;

    const DISCRETE: DeviceType = DeviceType::DiscreteGpu;
    const CPU: DeviceType = DeviceType::Cpu;

    fn selects(choice: Choice, remote: bool) -> bool {
        match &wgpu_options(choice, remote).wgpu_setup {
            WgpuSetup::CreateNew(create) => create.native_adapter_selector.is_some(),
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
    fn dx12_is_offered_on_windows_alone() {
        let offered: Vec<_> = Choice::offered().collect();
        assert_eq!(offered.contains(&Choice::Dx12), cfg!(windows));
        assert_eq!(offered[0], Choice::Auto);
    }

    #[test]
    fn auto_locally_leaves_the_adapter_to_wgpu() {
        assert!(!selects(Choice::Auto, false));
        assert!(selects(Choice::Auto, true));
        for choice in [Choice::Dx12, Choice::Vulkan, Choice::Gl] {
            assert!(selects(choice, false), "{choice:?}");
        }
    }

    #[test]
    fn auto_remotely_prefers_dx12_then_gl_over_vulkan() {
        let preferred = Choice::Auto.preferred(true);
        let kinds = [
            (Backend::Vulkan, DISCRETE),
            (Backend::Gl, DISCRETE),
            (Backend::Dx12, CPU),
        ];
        assert_eq!(pick(&kinds, preferred), Some(2));
        let kinds = [(Backend::Vulkan, DISCRETE), (Backend::Gl, DISCRETE)];
        assert_eq!(pick(&kinds, preferred), Some(1));
    }

    #[test]
    fn a_backend_missing_falls_back_to_the_most_powerful() {
        let kinds = [
            (Backend::Gl, CPU),
            (Backend::Vulkan, DISCRETE),
            (Backend::Vulkan, CPU),
        ];
        assert_eq!(pick(&kinds, Choice::Dx12.preferred(false)), Some(1));
        assert_eq!(pick(&[], Choice::Dx12.preferred(false)), None);
    }

    #[test]
    fn of_the_backend_preferred_the_most_powerful() {
        let kinds = [
            (Backend::Dx12, CPU),
            (Backend::Vulkan, DISCRETE),
            (Backend::Dx12, DISCRETE),
        ];
        assert_eq!(pick(&kinds, Choice::Dx12.preferred(false)), Some(2));
    }

    #[test]
    fn backends_have_their_names() {
        assert_eq!(backend_name(Backend::Gl), "OpenGL");
        assert_eq!(backend_name(Backend::Dx12), "DX12");
    }
}
