//! A screen session on this side (leia's ADR 0140): started with its screen's `start…`, the
//! newest view any answer brought, the calls still in flight, one fetch of the view when a
//! `sessionChanged` names a newer version, and its end, by `closeSession` or by leia (`closed`,
//! once another index opens or the index closes).
//!
//! Notifications are coalesced to one until a view is taken, so none may be lost: one that comes
//! before its session's start answer is kept until the session's id is known, and a newer version
//! named while a fetch is in flight is fetched once that fetch is in.

use serde::de::DeserializeOwned;

use crate::{
    methods::{
        CloseSession, GetAnalysisScreen, GetCheckScreen, GetCommitsScreen, GetConvertWindow,
        GetDocumentsScreen, GetExportWindow, GetLogWindow, GetOpenWindow, GetOverview,
        GetRuntimesWindow, GetSearchScreen, GetTermsScreen,
    },
    protocol::{
        AnalysisView, CheckView, CommitsView, ConvertView, DocumentsView, ErrorCode, ExportView,
        LogView, OpenView, OverviewView, RuntimesView, SearchView, SessionChanged, SessionParams,
        TermsView,
    },
    rpc::{Call, Method, Pending, RpcError},
};

/// A session's view: it carries its session and its version, and its screen's `get…` fetches it.
pub trait View: DeserializeOwned {
    type Get: Method<Params = SessionParams, Result = Self>;
    fn session(&self) -> i64;
    fn version(&self) -> i64;
}

macro_rules! view {
    ($($view:ty => $get:ty),* $(,)?) => {$(
        impl View for $view {
            type Get = $get;
            fn session(&self) -> i64 { self.session }
            fn version(&self) -> i64 { self.version }
        }
    )*};
}
view!(
    OverviewView => GetOverview,
    TermsView => GetTermsScreen,
    DocumentsView => GetDocumentsScreen,
    SearchView => GetSearchScreen,
    AnalysisView => GetAnalysisScreen,
    CommitsView => GetCommitsScreen,
    CheckView => GetCheckScreen,
    ConvertView => GetConvertWindow,
    ExportView => GetExportWindow,
    OpenView => GetOpenWindow,
    RuntimesView => GetRuntimesWindow,
    LogView => GetLogWindow,
);

/// How many notifications are kept while a start is in flight.
const EARLY: usize = 64;

pub struct Session<V> {
    view: Option<V>,
    /// The start and the operations in flight; each answers a view.
    calls: Vec<Pending<V>>,
    /// The one `get…` in flight.
    fetch: Option<Pending<V>>,
    /// The newest version a notification named.
    wanted: i64,
    /// The notifications that came before the session's id was known.
    early: Vec<SessionChanged>,
    /// Starts given up while in flight: each session they answer is closed.
    abandoned: Vec<Pending<V>>,
    started: bool,
    closed: bool,
    /// The last call that failed, until a view comes in.
    pub error: Option<RpcError>,
}

impl<V> Default for Session<V> {
    fn default() -> Self {
        Self {
            view: None,
            calls: Vec::new(),
            fetch: None,
            wanted: i64::MIN,
            early: Vec::new(),
            abandoned: Vec::new(),
            started: false,
            closed: false,
            error: None,
        }
    }
}

impl<V: View> Session<V> {
    /// As though leia had ended the session, for a screen's tests.
    #[cfg(test)]
    pub fn close_for_test(&mut self) {
        self.closed = true;
    }

    /// A view as if leia had answered it, for a screen's tests.
    #[cfg(test)]
    pub fn set_view_for_test(&mut self, view: V) {
        self.view = Some(view);
        self.started = true;
    }

    /// The newest view; still the last one once the session is closed.
    pub fn view(&self) -> Option<&V> {
        self.view.as_ref()
    }

    /// The session's id, once its start answered.
    pub fn id(&self) -> Option<i64> {
        self.view.as_ref().map(View::session)
    }

    /// The session's id while it lives, for its operations.
    fn live(&self) -> Option<i64> {
        self.id().filter(|_| !self.closed)
    }

    /// Whether a call of this session is in flight.
    pub fn busy(&self) -> bool {
        !self.calls.is_empty() || self.fetch.is_some()
    }

    /// Whether leia ended the session, or doesn't know it any more.
    pub fn closed(&self) -> bool {
        self.closed
    }

    /// Never started, or ended: the screen starts it again when it is shown.
    pub fn needs_start(&self) -> bool {
        !self.started || self.closed
    }

    /// Starts the session with its screen's `start…` call, closing the one it had.
    pub fn start(&mut self, c: &impl Call, start: Pending<V>) {
        self.end(c);
        self.started = true;
        self.calls.push(start);
    }

    /// Starts the session if it [needs to](Self::needs_start), as a screen does when it is shown.
    pub fn ensure_started<C: Call>(&mut self, c: &C, start: impl FnOnce(&C) -> Pending<V>) {
        if self.needs_start() {
            let call = start(c);
            self.start(c, call);
        }
    }

    /// Keeps an operation's call, whose answer is a view of this session.
    pub fn push(&mut self, call: Pending<V>) {
        if !self.closed {
            self.calls.push(call);
        }
    }

    /// Closes the session, as its window closes: the export's and the convert window's.
    pub fn close(&mut self, c: &impl Call) {
        self.end(c);
    }

    /// Forgets the session without closing it: for one that leia has ended already, such as a
    /// screen's whose start failed before another index opened.
    pub fn forget(&mut self) {
        let abandoned = std::mem::take(&mut self.abandoned);
        *self = Self {
            abandoned,
            ..Self::default()
        };
    }

    fn end(&mut self, c: &impl Call) {
        if let Some(session) = self.live() {
            c.call::<CloseSession>(SessionParams { session });
        }
        if self.id().is_none() {
            // A start in flight: its session is closed once it answers.
            self.abandoned.append(&mut self.calls);
        }
        self.forget();
    }

    /// Takes the answers that came in and the notifications of this frame, and fetches the view
    /// when one names a newer version.
    pub fn update(&mut self, c: &impl Call, changes: &[SessionChanged]) {
        self.close_abandoned(c);
        let mut answers = Vec::new();
        self.calls.retain(|call| match call.poll() {
            None => true,
            Some(answer) => {
                answers.push(answer);
                false
            }
        });
        if let Some(answer) = self.fetch.as_ref().and_then(Pending::poll) {
            self.fetch = None;
            answers.push(answer);
        }
        for answer in answers {
            self.take(answer);
        }
        if self.closed {
            return;
        }
        let Some(id) = self.id() else {
            if self.started {
                self.early.extend(changes.iter().cloned());
                let over = self.early.len().saturating_sub(EARLY);
                self.early.drain(..over);
            }
            return;
        };
        let early = std::mem::take(&mut self.early);
        for change in early.iter().chain(changes).filter(|ch| ch.session == id) {
            if change.closed {
                self.ended();
                return;
            }
            self.wanted = self.wanted.max(change.version);
        }
        let shown = self.view.as_ref().map_or(i64::MIN, View::version);
        if self.fetch.is_none() && self.wanted > shown {
            self.fetch = Some(c.call::<V::Get>(SessionParams { session: id }));
        }
    }

    fn take(&mut self, answer: Result<V, RpcError>) {
        if self.closed {
            return;
        }
        match answer {
            Ok(view) => {
                if self
                    .view
                    .as_ref()
                    .is_none_or(|v| v.session() != view.session() || view.version() >= v.version())
                {
                    self.view = Some(view);
                    self.error = None;
                }
            }
            Err(e) if e.error == Some(ErrorCode::SessionNotFound) && self.id().is_some() => {
                self.ended();
            }
            Err(e) => self.error = Some(e),
        }
    }

    /// leia ended the session: its calls are dropped, its last view kept.
    fn ended(&mut self) {
        self.closed = true;
        self.calls.clear();
        self.fetch = None;
        self.early.clear();
    }

    fn close_abandoned(&mut self, c: &impl Call) {
        self.abandoned.retain(|call| match call.poll() {
            None => true,
            Some(Ok(view)) => {
                c.call::<CloseSession>(SessionParams {
                    session: view.session(),
                });
                false
            }
            Some(Err(_)) => false,
        });
    }
}

#[cfg(test)]
mod tests {
    use std::{cell::RefCell, sync::mpsc::Sender};

    use serde::Deserialize;
    use serde_json::{Value, json};

    use super::*;
    use crate::rpc::Answer;

    #[derive(Deserialize)]
    struct TestView {
        session: i64,
        version: i64,
    }

    struct GetTest;
    impl Method for GetTest {
        const NAME: &'static str = "getTest";
        type Params = SessionParams;
        type Result = TestView;
    }

    impl View for TestView {
        type Get = GetTest;
        fn session(&self) -> i64 {
            self.session
        }
        fn version(&self) -> i64 {
            self.version
        }
    }

    /// Records each call, and answers it when the test says so.
    #[derive(Default)]
    struct Fake {
        calls: RefCell<Vec<(&'static str, Value, Sender<Answer>)>>,
    }

    impl Call for Fake {
        fn call<M: Method>(&self, params: M::Params) -> Pending<M::Result> {
            let (sender, pending) = Pending::channel();
            let params = serde_json::to_value(params).unwrap();
            self.calls.borrow_mut().push((M::NAME, params, sender));
            pending
        }
    }

    impl Fake {
        fn names(&self) -> Vec<&'static str> {
            self.calls.borrow().iter().map(|(name, ..)| *name).collect()
        }

        fn params(&self, i: usize) -> Value {
            self.calls.borrow()[i].1.clone()
        }

        fn answer(&self, i: usize, answer: Answer) {
            self.calls.borrow()[i].2.send(answer).unwrap();
        }

        fn view(&self, i: usize, session: i64, version: i64) {
            self.answer(i, Ok(json!({ "session": session, "version": version })));
        }
    }

    fn changed(session: i64, version: i64) -> SessionChanged {
        SessionChanged {
            session,
            version,
            closed: false,
        }
    }

    fn closed(session: i64, version: i64) -> SessionChanged {
        SessionChanged {
            session,
            version,
            closed: true,
        }
    }

    fn not_found() -> Answer {
        Err(RpcError {
            message: "no session".into(),
            error: Some(ErrorCode::SessionNotFound),
            missing_method: None,
        })
    }

    /// A session started with the fake's call 0, answered as session 7, version 1.
    fn started(fake: &Fake) -> Session<TestView> {
        let mut session = Session::default();
        session.start(fake, fake.call::<GetTest>(SessionParams { session: 0 }));
        fake.view(0, 7, 1);
        session.update(fake, &[]);
        session
    }

    #[test]
    fn the_start_answer_gives_the_id() {
        let fake = Fake::default();
        let mut session = Session::<TestView>::default();
        assert!(session.needs_start());
        session.start(&fake, fake.call::<GetTest>(SessionParams { session: 0 }));
        assert!(session.busy());
        assert!(!session.needs_start());
        assert_eq!(session.id(), None);
        fake.view(0, 7, 1);
        session.update(&fake, &[]);
        assert_eq!(session.id(), Some(7));
        assert!(!session.busy());
    }

    #[test]
    fn notifications_fetch_one_view_at_a_time() {
        let fake = Fake::default();
        let mut session = started(&fake);
        session.update(&fake, &[changed(7, 2), changed(7, 3)]);
        session.update(&fake, &[changed(7, 4)]);
        assert_eq!(fake.names(), ["getTest", "getTest"]);
        assert_eq!(fake.params(1), json!({ "session": 7 }));
        // A newer version named during the fetch is fetched once it is in.
        fake.view(1, 7, 3);
        session.update(&fake, &[]);
        assert_eq!(session.view().unwrap().version, 3);
        assert_eq!(fake.names(), ["getTest", "getTest", "getTest"]);
        fake.view(2, 7, 4);
        session.update(&fake, &[]);
        assert_eq!(session.view().unwrap().version, 4);
        assert_eq!(fake.names().len(), 3);
    }

    #[test]
    fn other_sessions_and_old_versions_fetch_nothing() {
        let fake = Fake::default();
        let mut session = started(&fake);
        session.update(&fake, &[changed(8, 5), changed(7, 1)]);
        assert_eq!(fake.names().len(), 1);
    }

    #[test]
    fn an_older_answer_keeps_the_newer_view() {
        let fake = Fake::default();
        let mut session = started(&fake);
        session.push(fake.call::<GetTest>(SessionParams { session: 7 }));
        session.push(fake.call::<GetTest>(SessionParams { session: 7 }));
        fake.view(2, 7, 5);
        session.update(&fake, &[]);
        fake.view(1, 7, 3);
        session.update(&fake, &[]);
        assert_eq!(session.view().unwrap().version, 5);
    }

    #[test]
    fn a_notification_before_the_start_answer_is_kept() {
        let fake = Fake::default();
        let mut session = Session::<TestView>::default();
        session.start(&fake, fake.call::<GetTest>(SessionParams { session: 0 }));
        session.update(&fake, &[changed(7, 2)]);
        assert_eq!(fake.names().len(), 1);
        fake.view(0, 7, 1);
        session.update(&fake, &[]);
        assert_eq!(fake.names(), ["getTest", "getTest"]);
        assert_eq!(fake.params(1), json!({ "session": 7 }));
    }

    #[test]
    fn closed_ends_the_session_without_a_fetch() {
        let fake = Fake::default();
        let mut session = started(&fake);
        session.update(&fake, &[changed(7, 2), closed(7, 2)]);
        assert!(session.closed());
        assert!(session.needs_start());
        assert!(!session.busy());
        assert_eq!(fake.names().len(), 1);
        // The last view stays; its operations are dropped.
        assert_eq!(session.view().unwrap().version, 1);
        session.push(fake.call::<GetTest>(SessionParams { session: 7 }));
        assert!(!session.busy());
        // A closed session isn't closed again.
        session.close(&fake);
        assert!(!fake.names().contains(&"closeSession"));
    }

    #[test]
    fn session_not_found_ends_the_session() {
        let fake = Fake::default();
        let mut session = started(&fake);
        session.push(fake.call::<GetTest>(SessionParams { session: 7 }));
        fake.answer(1, not_found());
        session.update(&fake, &[]);
        assert!(session.closed());
        assert!(session.error.is_none());
    }

    #[test]
    fn a_failed_start_keeps_its_error_and_isnt_started_again() {
        let fake = Fake::default();
        let mut session = Session::<TestView>::default();
        session.ensure_started(&fake, |c| c.call::<GetTest>(SessionParams { session: 0 }));
        fake.answer(
            0,
            Err(RpcError {
                message: "no reader".into(),
                error: Some(ErrorCode::NoReader),
                missing_method: None,
            }),
        );
        session.update(&fake, &[]);
        assert_eq!(
            session.error.as_ref().unwrap().error,
            Some(ErrorCode::NoReader)
        );
        session.ensure_started(&fake, |c| c.call::<GetTest>(SessionParams { session: 0 }));
        assert_eq!(fake.names().len(), 1);
        // Once another index opened, the app forgets it, and it starts again.
        session.forget();
        session.ensure_started(&fake, |c| c.call::<GetTest>(SessionParams { session: 0 }));
        assert_eq!(fake.names().len(), 2);
    }

    #[test]
    fn close_sends_close_session_once() {
        let fake = Fake::default();
        let mut session = started(&fake);
        session.close(&fake);
        session.close(&fake);
        assert_eq!(fake.names(), ["getTest", "closeSession"]);
        assert_eq!(fake.params(1), json!({ "session": 7 }));
        assert!(session.needs_start());
        assert!(session.view().is_none());
    }

    #[test]
    fn start_over_a_live_session_closes_it() {
        let fake = Fake::default();
        let mut session = started(&fake);
        session.start(&fake, fake.call::<GetTest>(SessionParams { session: 0 }));
        // The new start is made first, by the caller, then the old session closed.
        assert_eq!(fake.names(), ["getTest", "getTest", "closeSession"]);
        assert_eq!(fake.params(2), json!({ "session": 7 }));
        fake.view(1, 9, 1);
        session.update(&fake, &[]);
        assert_eq!(session.id(), Some(9));
    }

    #[test]
    fn a_start_given_up_in_flight_is_closed_once_it_answers() {
        let fake = Fake::default();
        let mut session = Session::<TestView>::default();
        session.start(&fake, fake.call::<GetTest>(SessionParams { session: 0 }));
        session.close(&fake);
        assert_eq!(fake.names(), ["getTest"]);
        fake.view(0, 7, 1);
        session.update(&fake, &[]);
        assert_eq!(fake.names(), ["getTest", "closeSession"]);
        assert_eq!(fake.params(1), json!({ "session": 7 }));
        assert!(session.view().is_none());
    }

    #[test]
    fn ensure_started_starts_again_once_closed() {
        let fake = Fake::default();
        let mut session = started(&fake);
        session.ensure_started(&fake, |c| c.call::<GetTest>(SessionParams { session: 0 }));
        assert_eq!(fake.names().len(), 1);
        session.update(&fake, &[closed(7, 1)]);
        session.ensure_started(&fake, |c| c.call::<GetTest>(SessionParams { session: 0 }));
        assert_eq!(fake.names(), ["getTest", "getTest"]);
        assert!(!session.closed());
        fake.view(1, 8, 1);
        session.update(&fake, &[]);
        assert_eq!(session.id(), Some(8));
    }
}
