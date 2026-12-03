//! A session's view on this side (leia's ADR 0140): the newest view any answer brought, the calls
//! still in flight, and whether a `sessionChanged` asks for the view again.

use serde::de::DeserializeOwned;

use crate::{
    protocol::{OpenView, RuntimesView, SessionChanged},
    rpc::{Pending, RpcError},
};

/// A view that carries its session and its version.
pub trait View {
    fn session(&self) -> i64;
    fn version(&self) -> i64;
}

macro_rules! view {
    ($($view:ty),*) => {$(
        impl View for $view {
            fn session(&self) -> i64 { self.session }
            fn version(&self) -> i64 { self.version }
        }
    )*};
}
view!(OpenView, RuntimesView);

pub struct Session<V> {
    pub view: Option<V>,
    calls: Vec<Pending<V>>,
    /// The last call that failed, until a view comes in.
    pub error: Option<RpcError>,
}

impl<V> Default for Session<V> {
    fn default() -> Self {
        Self {
            view: None,
            calls: Vec::new(),
            error: None,
        }
    }
}

impl<V: View + DeserializeOwned> Session<V> {
    /// Keeps a call whose answer is a view of this session.
    pub fn push(&mut self, call: Pending<V>) {
        self.calls.push(call);
    }

    pub fn id(&self) -> Option<i64> {
        self.view.as_ref().map(View::session)
    }

    pub fn busy(&self) -> bool {
        !self.calls.is_empty()
    }

    /// Takes the answers that came in, keeping the newest view.
    pub fn poll(&mut self) {
        let view = &mut self.view;
        let error = &mut self.error;
        self.calls.retain(|call| match call.poll() {
            None => true,
            Some(Ok(answer)) => {
                if view.as_ref().is_none_or(|v| {
                    v.session() != answer.session() || answer.version() >= v.version()
                }) {
                    *view = Some(answer);
                    *error = None;
                }
                false
            }
            Some(Err(e)) => {
                *error = Some(e);
                false
            }
        });
    }

    /// Whether a notification asks for a newer view of this session.
    pub fn outdated_by(&self, changed: &SessionChanged) -> bool {
        self.view
            .as_ref()
            .is_some_and(|v| v.session() == changed.session && changed.version > v.version())
    }

    /// Forgets the session, for a new one to start.
    pub fn reset(&mut self) {
        *self = Self::default();
    }
}
