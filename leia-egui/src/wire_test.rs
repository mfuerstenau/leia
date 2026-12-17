//! The wire, against a real `leia --rpc`: each view of the two windows decodes into the generated
//! types, through a whole install, and the index screens' sessions end with their index and start
//! again. Ignored unless `LEIA` names leia's script:
//!
//! ```sh
//! LEIA=../leia/leia-app/build/leia/leia JAVA_HOME=… cargo test -- --ignored
//! ```
//!
//! The install goes into a new folder of its own (`-Dleia.runtimes`), from the local caches where
//! they have the jars, so it needs no network once Gradle has fetched Lucene. The sessions open
//! the Lucene 9 test index that `./gradlew build` writes, or the index `LEIA_INDEX` names.

use std::{
    path::PathBuf,
    time::{Duration, Instant},
};

use crate::screens::export::local::{Fetch, State as FetchState};
use crate::{
    methods::{
        AnalyzeAnalysisValue, ArrangeDocuments, CancelCheck, CheckRuntimesSection,
        ClearAnalysisStopWords, ClearDocumentsFilter, CloseIndex, CloseSession,
        CompareTermsDocValues, CopyExport, CountTermsDocValues, ExplainSearchDocument,
        ExplainSearchHit, FilterDocuments, FilterSearchDocuments, FilterTerms, FocusTerms,
        FormatValues, GetRuntimesWindow, InstallRuntimes, MarkCommits, MarkDocuments, MarkSearch,
        MarkTerms, NumberTermsDocValues, OpenIndexPath, OpenSearchRow, OpenTermsRow, OrderSearch,
        OrderTerms, PinSearchExplain, ReadCommitsAgain, RebuildDocumentsField, RestoreCommits,
        RestoreDocuments, RestoreSearch, RestoreTerms, RunCheck, ScanOverviewFields,
        ScanOverviewStoredFields, ScrollAnalysis, ScrollCheckOutput, ScrollSearch, ScrollTerms,
        SearchTerm, SeekTerms, SelectAnalysisStep, SelectAnalysisToken, SelectCommitSegment,
        SelectDocumentsRow, SelectOverviewField, SelectSearchRow, SelectTermsRow, SetAnalysisField,
        SetCheckLevel, ShowCommitsSegment, ShowDocument, ShowDocumentsHit, ShowDocumentsSearchHit,
        ShowDocumentsSegment, ShowTermsField, SortOverview, StartAnalysisScreen,
        StartAnalysisStopWords, StartCheckScreen, StartCommitsScreen, StartConvertWindow,
        StartDocumentsScreen, StartExportWindow, StartOpenWindow, StartOverview,
        StartRuntimesWindow, StartSearchScreen, StartTermsScreen, StepDocument, StepSearchHit,
        StepTermsPosting, StreamExport, SubmitAnalysis, SubmitSearch, ToggleCheck,
        TryAnalysisAnalyzer, UnpinSearchExplain, Version, WalkBackTerms, WriteConvertCopy,
        WriteExport,
    },
    protocol::{
        AnalysisAnalyzer, AnalysisAnalyzerKind, AnalysisAnalyzerParams, AnalysisComponent,
        AnalysisComponentsState, AnalysisFieldParams, AnalysisRowParams, AnalysisScrollParams,
        AnalysisStepKind, AnalysisStopWordsParams, AnalysisSubmitParams, AnalysisValueParams,
        AnalysisView, BytesValue, CheckLevelParams, CheckListing, CheckMark, CheckScrollParams,
        CheckState, CheckToggleParams, CheckTone, CheckView, CloseIndexParams, CommitsFetch,
        CommitsMarkParams, CommitsRowParams, CommitsSegmentParams, CommitsView, ConvertView,
        ConvertWindowState, ConvertWriteParams, CustomAnalyzer, DocValuesNumber, DocValuesType,
        DocumentsArrangeParams, DocumentsDocParams, DocumentsFilterParams, DocumentsHitParams,
        DocumentsJumpKind, DocumentsMarkParams, DocumentsRebuildState, DocumentsRowParams,
        DocumentsSearchHitParams, DocumentsSegmentParams, DocumentsSort, DocumentsStepParams,
        DocumentsView, DocumentsWalk, ErrorCode, ExportView, ExportWindowState, ExportWriteParams,
        Feature, Float64, FormatPoint, FormatValuesParams, IndexOptions, KnnGraphRowKind,
        ListColumn, OpenMode, OpenPathParams, OpenView, OpenWindowState, OverviewRowParams,
        OverviewScanParams, OverviewSort, OverviewSortParams, OverviewView, RuntimesRowKind,
        RuntimesSectionParams, RuntimesWindowState, SearchDocParams, SearchFilterParams,
        SearchHandOffKind, SearchHitList, SearchList, SearchMarkParams, SearchMode,
        SearchOrderParams, SearchRowParams, SearchScrollParams, SearchStepParams,
        SearchSubmitParams, SearchTermParams, SearchView, SessionParams, StartAnalysisScreenParams,
        StartCheckScreenParams, StartCommitsParams, StartConvertWindowParams, StartDocumentsParams,
        StartExportWindowParams, StartFilterParams, StartOpenWindowParams, StartOverviewParams,
        StartRuntimesWindowParams, StartSearchScreenParams, StartTermsParams,
        StoredFieldsScanState, TermsColumn, TermsFilterParams, TermsFocusParams, TermsMarkParams,
        TermsNumberParams, TermsOpen, TermsOrderParams, TermsRowKind, TermsRowParams,
        TermsScrollParams, TermsSeekParams, TermsShowParams, TermsStepParams, TermsView,
        VersionParams,
    },
    rpc::{Call, Client},
    screens::{documents, search},
    session::Session,
};

const WAIT: Duration = Duration::from_secs(60);

fn leia() -> PathBuf {
    PathBuf::from(std::env::var("LEIA").expect("LEIA names leia's script"))
}

/// The leia-gui that `cargo build` wrote beside the test's own executable: in `target/debug/`,
/// above `deps/` or, in newer Cargo's layout, above `build/leia-egui/<hash>/out/`.
#[cfg(unix)]
fn built_gui() -> PathBuf {
    let exe = std::env::current_exe().unwrap();
    exe.ancestors()
        .skip(1)
        .map(|dir| dir.join("leia-gui"))
        .find(|gui| gui.is_file())
        .expect("a built leia-gui: cargo build")
}

#[test]
#[ignore = "needs LEIA, a built leia"]
fn the_open_window_answers_views_that_decode() {
    let client = Client::spawn(&leia(), || {}).unwrap();
    let version = client.call::<Version>(VersionParams {}).wait(WAIT).unwrap();
    assert!(!version.version.is_empty());

    let view = client
        .call::<StartOpenWindow>(StartOpenWindowParams {
            mode: None,
            path: None,
        })
        .wait(WAIT)
        .unwrap();
    assert_eq!(view.state, OpenWindowState::Form);
    let view = client
        .call::<OpenIndexPath>(OpenPathParams {
            session: view.session,
            path: "/nonexistent-leia-egui".into(),
        })
        .wait(WAIT)
        .unwrap();
    let view = until(&client, view.session, view, |v| {
        v.state != OpenWindowState::Opening
    });
    assert!(
        view.error.is_some(),
        "a path without an index fails in the view"
    );
    client
        .call::<CloseSession>(SessionParams {
            session: view.session,
        })
        .wait(WAIT)
        .unwrap();
}

#[test]
#[ignore = "needs LEIA, a built leia"]
fn a_recent_path_is_forgotten_alone_in_the_window_and_between_starts() {
    use crate::methods::{AddHistory, ForgetOpenPath, GetHistory};
    use crate::protocol::{AddHistoryParams, GetHistoryParams};

    // A home of its own, so that the developer's history stays as it is.
    let home = std::env::temp_dir().join(format!("leia-egui-history-{}", std::process::id()));
    std::fs::create_dir_all(&home).unwrap();
    let user_home = format!("-Duser.home={}", home.display());
    let state = home.join("state");
    let client = Client::spawn_with(
        &leia(),
        &[
            ("LEIA_OPTS", user_home.as_str()),
            ("HOME", home.to_str().unwrap()),
            ("XDG_STATE_HOME", state.to_str().unwrap()),
        ],
        || {},
    )
    .unwrap();
    for path in ["/srv/a", "/srv/b"] {
        client
            .call::<AddHistory>(AddHistoryParams { path: path.into() })
            .wait(WAIT)
            .unwrap();
    }
    let view = client
        .call::<StartOpenWindow>(StartOpenWindowParams {
            mode: None,
            path: None,
        })
        .wait(WAIT)
        .unwrap();
    assert_eq!(view.recent, ["/srv/b", "/srv/a"]);

    let view = client
        .call::<ForgetOpenPath>(OpenPathParams {
            session: view.session,
            path: "/srv/b".into(),
        })
        .wait(WAIT)
        .unwrap();
    assert_eq!(view.recent, ["/srv/a"]);
    let kept = client
        .call::<GetHistory>(GetHistoryParams {})
        .wait(WAIT)
        .unwrap();
    assert_eq!(kept.paths, ["/srv/a"]);
    drop(client);
    std::fs::remove_dir_all(&home).ok();
}

#[test]
#[ignore = "needs LEIA, a built leia"]
fn the_path_browser_lists_and_creates_folders_on_leias_machine() {
    use crate::methods::{CreateDirectory, ListDirectory};
    use crate::protocol::{CreateDirectoryParams, ListDirectoryParams, PathFileKind};

    let folder = std::env::temp_dir().join(format!("leia-egui-browser-{}", std::process::id()));
    std::fs::create_dir_all(folder.join("index")).unwrap();
    std::fs::write(folder.join("terms.txt"), "abc").unwrap();
    let path = folder.to_string_lossy().into_owned();
    let client = Client::spawn(&leia(), || {}).unwrap();

    let typed = format!("{path}/new.json");
    let listing = client
        .call::<ListDirectory>(ListDirectoryParams {
            path: typed,
            files: Some(PathFileKind::All),
            hidden: false,
        })
        .wait(WAIT)
        .unwrap();
    assert_eq!(listing.path, path);
    assert_eq!(listing.name.as_deref(), Some("new.json"));
    assert!(listing.error.is_none());
    assert!(!listing.roots.is_empty());
    let names: Vec<(&str, bool, Option<i64>)> = listing
        .entries
        .iter()
        .map(|e| (e.name.as_str(), e.directory, e.size))
        .collect();
    assert_eq!(
        names,
        [("index", true, None), ("terms.txt", false, Some(3))]
    );

    let created = client
        .call::<CreateDirectory>(CreateDirectoryParams {
            parent: path.clone(),
            name: "copy".into(),
        })
        .wait(WAIT)
        .unwrap();
    assert_eq!(created.path, Some(format!("{path}/copy")));
    assert!(folder.join("copy").is_dir());
    let again = client
        .call::<CreateDirectory>(CreateDirectoryParams {
            parent: path,
            name: "copy".into(),
        })
        .wait(WAIT)
        .unwrap();
    assert!(again.path.is_none());
    assert_eq!(
        again.refused.map(|m| m.key).as_deref(),
        Some("client-paths-exists")
    );
    std::fs::remove_dir_all(&folder).ok();
}

#[test]
#[ignore = "needs LEIA, a built leia"]
fn the_languages_bring_the_users_files_which_this_parser_reads() {
    let tr = &crate::words::english();
    use crate::i18n::{Lang, Locales};
    use crate::methods::{GetLanguages, SetLanguage};
    use crate::protocol::{GetLanguagesParams, SetLanguageParams};

    // A home of its own, so that the developer's config folders don't count.
    let home = std::env::temp_dir().join(format!("leia-egui-languages-{}", std::process::id()));
    let french = home.join("config/leia/locales/fr");
    std::fs::create_dir_all(&french).unwrap();
    std::fs::write(
        french.join("language.ftl"),
        "language-name = Français\nlanguage-plural-one = i = 0,1\n",
    )
    .unwrap();
    std::fs::write(french.join("keys.ftl"), "key-ctrl = Ctrl-fr\n").unwrap();
    let config = home.join("config");
    let none = home.join("none");
    // HOME alone isn't enough: leia's JVM takes ~ from user.home, which comes from the passwd
    // entry, so that ~/.config/leia would still be the developer's. (A Linux temp path has no
    // blanks, at which LEIA_OPTS is split.)
    let user_home = format!("-Duser.home={}", home.display());
    let client = Client::spawn_with(
        &leia(),
        &[
            ("LEIA_OPTS", user_home.as_str()),
            ("HOME", home.to_str().unwrap()),
            ("XDG_CONFIG_HOME", config.to_str().unwrap()),
            ("XDG_CONFIG_DIRS", none.to_str().unwrap()),
        ],
        || {},
    )
    .unwrap();

    let languages = client
        .call::<GetLanguages>(GetLanguagesParams {})
        .wait(WAIT)
        .unwrap();
    let codes: Vec<(&str, &str)> = languages
        .languages
        .iter()
        .map(|l| (l.code.as_str(), l.native_name.as_str()))
        .collect();
    assert_eq!(
        codes,
        [("de", "Deutsch"), ("en", "English"), ("fr", "Français")]
    );
    assert!(languages.broken.is_empty(), "{:?}", languages.broken);
    assert_eq!(languages.saved, None);
    assert!(languages.can_save);

    let files = crate::language::locale_files(languages.user_files.clone());
    assert_eq!(files.len(), 2);
    let locales = std::sync::Arc::new(Locales::with_user_files(files));
    assert!(locales.broken().is_empty(), "{:?}", locales.broken());
    let fr = locales.tr(Lang("fr".to_owned()));
    assert_eq!(fr.keys("Ctrl+Shift"), "Ctrl-fr+Shift");
    assert_eq!(locales.native_name(&Lang("fr".to_owned())), "Français");
    // As the GUI chooses its language: --lang, over the files leia read.
    let language = crate::language::Language::resolve(languages, Some("fr-CA"), None);
    assert_eq!(language.text(tr), "Français (fr, --lang)");

    let saved = client
        .call::<SetLanguage>(SetLanguageParams {
            code: Some("fr-CA".to_owned()),
        })
        .wait(WAIT)
        .unwrap();
    assert_eq!(saved.saved.as_deref(), Some("fr"));
    assert_eq!(
        std::fs::read_to_string(config.join("leia/language")).unwrap(),
        "fr\n"
    );
    let cleared = client
        .call::<SetLanguage>(SetLanguageParams { code: None })
        .wait(WAIT)
        .unwrap();
    assert_eq!(cleared.saved, None);
    drop(client);
    std::fs::remove_dir_all(&home).ok();
}

#[test]
#[ignore = "needs LEIA, a built leia, and Lucene's jars in a local cache or the network"]
fn an_install_goes_through_every_state_of_the_runtimes_window() {
    let folder = std::env::temp_dir().join(format!("leia-egui-runtimes-{}", std::process::id()));
    std::fs::create_dir_all(&folder).unwrap();
    let options = format!("-Dleia.runtimes={}", folder.display());
    let client = Client::spawn_with(&leia(), &[("LEIA_OPTS", &options)], || {}).unwrap();

    let view = client
        .call::<StartRuntimesWindow>(StartRuntimesWindowParams {})
        .wait(WAIT)
        .unwrap();
    let session = view.session;
    let view = poll_runtimes(&client, session, |v| {
        v.state != RuntimesWindowState::Planning
    });
    assert_eq!(
        view.state,
        RuntimesWindowState::Choose,
        "{:?}",
        view.plan_error
    );
    let lucene3 = view
        .rows
        .iter()
        .position(|r| r.kind == RuntimesRowKind::Offered && r.folder == "lucene3")
        .unwrap();
    // Check the section, then leave only lucene3, the smallest, checked.
    client
        .call::<CheckRuntimesSection>(RuntimesSectionParams {
            session,
            row: lucene3 as i32,
            checked: false,
        })
        .wait(WAIT)
        .unwrap();
    let view = client
        .call::<crate::methods::ToggleRuntimesRow>(crate::protocol::RuntimesRowParams {
            session,
            row: lucene3 as i32,
        })
        .wait(WAIT)
        .unwrap();
    assert_eq!(view.checked.runtimes, 1);

    client
        .call::<InstallRuntimes>(SessionParams { session })
        .wait(WAIT)
        .unwrap();
    let view = poll_runtimes(&client, session, |v| v.state == RuntimesWindowState::Done);
    let outcome = view.outcome.expect("an outcome");
    assert!(outcome.runtimes.iter().all(|r| r.folder == "lucene3"));
    assert!(folder.join("lucene3").is_dir());
    drop(client);
    let _ = std::fs::remove_dir_all(&folder);
}

/// The index the sessions open: `LEIA_INDEX`, else the Lucene 9 test index of this repository.
fn index() -> String {
    let path = std::env::var_os("LEIA_INDEX").map_or_else(
        || {
            PathBuf::from(concat!(
                env!("CARGO_MANIFEST_DIR"),
                "/../leia-core/build/test-indexes/lucene9"
            ))
        },
        PathBuf::from,
    );
    let path = path
        .canonicalize()
        .unwrap_or_else(|e| panic!("{}: {e}; ./gradlew build writes it", path.display()));
    path.to_string_lossy().into_owned()
}

#[test]
#[ignore = "needs LEIA, a built leia with its runtimes, and a Lucene 9 index"]
fn index_sessions_close_with_their_index_and_start_again() {
    let client = Client::spawn(&leia(), || {}).unwrap();
    let mut s = Screens::new(index());

    s.open_index(&client, OpenMode::Reader);
    s.start_screens(&client);
    s.settle(&client, |s| {
        s.overview.id().is_some() && s.commits.id().is_some()
    });
    let first = (s.overview.id().unwrap(), s.commits.id().unwrap());

    // Another open ends every index screen's session, with a last `closed`.
    s.open_index(&client, OpenMode::Reader);
    s.settle(&client, |s| s.overview.closed() && s.commits.closed());
    s.start_screens(&client);
    s.settle(&client, |s| {
        s.overview.id().is_some() && s.commits.id().is_some()
    });
    let again = (s.overview.id().unwrap(), s.commits.id().unwrap());
    assert!(
        again.0 > first.0 && again.1 > first.1,
        "{first:?} {again:?}"
    );

    // Without a reader, the overview can't start, and the commits can.
    s.open_index(&client, OpenMode::DirectoryOnly);
    s.settle(&client, |s| s.overview.closed() && s.commits.closed());
    s.start_screens(&client);
    s.settle(&client, |s| !s.overview.busy() && !s.commits.busy());
    assert_eq!(
        s.overview.error.as_ref().and_then(|e| e.error),
        Some(ErrorCode::NoReader)
    );
    assert!(s.commits.id().is_some_and(|id| id > again.1));
    s.commits.close(&client);
}

#[test]
#[ignore = "needs LEIA, a built leia with its runtimes, and a Lucene 9 index"]
fn the_overview_counts_a_field_sorts_and_scans_the_stored_fields() {
    let client = Client::spawn(&leia(), || {}).unwrap();
    let mut s = Screens::new(index());
    s.open_index(&client, OpenMode::Reader);
    s.start_screens(&client);
    s.settle(&client, |s| s.overview.id().is_some());
    let view = s.overview.view().unwrap().clone();
    let session = view.session;
    let (row, name) = view
        .rows
        .iter()
        .enumerate()
        .find_map(|(i, r)| {
            let field = &view.stats.fields[r.field as usize];
            crate::format::has_postings(field).then(|| (i, field.name.clone()))
        })
        .expect("a field with postings");

    // Select it and count its terms: the top terms come once its scan is done.
    s.overview
        .push(client.call::<SelectOverviewField>(OverviewRowParams {
            session,
            row: row as i32,
        }));
    s.overview
        .push(client.call::<ScanOverviewFields>(OverviewScanParams {
            session,
            fields: vec![name.clone()],
        }));
    s.settle(&client, |s| {
        s.overview
            .view()
            .is_some_and(|v| v.top_terms.is_some() && !v.busy)
    });
    let view = s.overview.view().unwrap();
    let top = view.top_terms.as_ref().unwrap();
    assert_eq!(view.stats.fields[top.field as usize].name, name);
    assert!(!top.terms.is_empty() && top.unique_terms > 0);

    // Terms start descending; the same header again turns them around.
    s.overview
        .push(client.call::<SortOverview>(OverviewSortParams {
            session,
            sort: OverviewSort::Terms,
            descending: None,
        }));
    s.settle(&client, |s| {
        s.overview
            .view()
            .is_some_and(|v| v.sort == OverviewSort::Terms && !s.overview.busy())
    });
    assert!(s.overview.view().unwrap().descending);

    s.overview
        .push(client.call::<ScanOverviewStoredFields>(SessionParams { session }));
    s.settle(&client, |s| {
        s.overview.view().is_some_and(|v| {
            v.stored_fields
                .as_ref()
                .is_some_and(|f| f.state == StoredFieldsScanState::Done)
        })
    });
    let view = s.overview.view().unwrap();
    assert!(view.rows.iter().any(|r| r.stored_docs.is_some()));
    s.overview.close(&client);
}

#[test]
#[ignore = "needs LEIA, a built leia with its runtimes, and leia-lucene7's test indexes"]
fn the_overview_says_where_the_schema_differs_across_segments() {
    let schema = PathBuf::from(concat!(
        env!("CARGO_MANIFEST_DIR"),
        "/../leia-lucene7/build/test-indexes/lucene6schema"
    ));
    let schema = schema
        .canonicalize()
        .unwrap_or_else(|e| panic!("{}: {e}; ./gradlew build writes it", schema.display()));
    let client = Client::spawn(&leia(), || {}).unwrap();
    let mut s = Screens::new(schema.to_string_lossy().into_owned());
    s.open_index(&client, OpenMode::Reader);
    s.start_screens(&client);
    s.settle(&client, |s| {
        s.overview.view().is_some_and(|v| v.schema.is_some())
    });
    let view = s.overview.view().unwrap();
    let found = view.schema.as_ref().unwrap();
    assert_eq!((found.fields, found.error.is_none()), (2, true));
    assert!(found.index.is_empty());
    let tr = crate::words::english();
    let findings = |name: &str| -> Vec<String> {
        view.rows
            .iter()
            .find(|r| view.stats.fields[r.field as usize].name == name)
            .map(|r| {
                r.schema
                    .iter()
                    .map(|m| crate::words::text(&tr, m))
                    .collect()
            })
            .unwrap_or_default()
    };
    assert_eq!(
        findings("body"),
        [
            "freqs, positions and offsets in _0, only docs in _2",
            "freqs in _1, only docs in _2"
        ]
    );
    assert_eq!(findings("title"), ["norms in _0, _2, omitted in _1"]);
    assert!(findings("id").is_empty());
    s.overview.close(&client);
}

#[test]
#[ignore = "needs LEIA, a built leia with its runtimes, and a Lucene 9 index"]
fn the_terms_show_postings_seek_open_a_tree_walk_a_graph_and_restore_a_mark() {
    let client = Client::spawn(&leia(), || {}).unwrap();
    let mut s = Screens::new(index());
    s.open_index(&client, OpenMode::Reader);
    let features = s
        .open
        .view()
        .unwrap()
        .opened
        .as_ref()
        .unwrap()
        .features
        .clone();
    s.terms.ensure_started(&client, |c| {
        c.call::<StartTermsScreen>(StartTermsParams {
            window: Some(100),
            filter: None,
        })
    });
    s.settle(&client, |s| s.terms.id().is_some());
    let session = s.terms.id().unwrap();
    let rows = s.terms.view().unwrap().rows.clone();
    let field = |kind: TermsRowKind| {
        rows.iter()
            .find(|r| r.kind == kind && r.field.terms.as_ref().is_none_or(|t| t.doc_count > 0))
            .map(|r| r.field.name.clone())
    };
    let show = |s: &mut Screens, field: &str, kind, term: Option<BytesValue>| {
        s.terms.push(client.call::<ShowTermsField>(TermsShowParams {
            session,
            field: field.into(),
            kind,
            term,
        }));
    };

    // A field's terms, then a term's postings, as the overview hands them over.
    let name = field(TermsRowKind::Terms).expect("a field with terms");
    show(&mut s, &name, TermsRowKind::Terms, None);
    s.settle(&client, |s| {
        terms_settled(s).is_some_and(|v| v.terms.as_ref().is_some_and(|t| t.entries.len() > 2))
    });
    let entries = s
        .terms
        .view()
        .unwrap()
        .terms
        .as_ref()
        .unwrap()
        .entries
        .clone();
    let term = BytesValue {
        value: entries[1].term.clone(),
        binary: entries[1].binary,
    };
    show(&mut s, &name, TermsRowKind::Terms, Some(term.clone()));
    s.settle(&client, |s| {
        terms_settled(s).is_some_and(|v| {
            v.postings
                .as_ref()
                .is_some_and(|p| p.term.value == term.value && !p.postings.is_empty())
        })
    });
    let view = s.terms.view().unwrap();
    assert_eq!(view.focus, TermsColumn::Postings);
    assert_eq!(view.open, TermsOpen::Document);
    assert_eq!(
        view.terms.as_ref().unwrap().from.as_ref().unwrap().value,
        term.value
    );
    s.terms
        .push(client.call::<MarkTerms>(TermsMarkParams { session, mark: 1 }));

    // Seek a later term: it is selected, the terms before it above (ADR 0164).
    if !entries[2].binary {
        let text = entries[2].term.clone();
        s.terms.push(client.call::<SeekTerms>(TermsSeekParams {
            session,
            text: text.clone(),
        }));
        s.settle(&client, |s| {
            terms_settled(s).is_some_and(|v| {
                v.terms.as_ref().is_some_and(|t| {
                    t.from.as_ref().is_some_and(|f| f.value == text)
                        && t.entries
                            .get((t.selected - t.offset) as usize)
                            .is_some_and(|e| e.term == text)
                        && t.entries.first().is_some_and(|e| e.term == entries[0].term)
                })
            })
        });
    }

    // Scrolled to the end of a long term's postings, the next page comes, and the selection
    // stays: the first such term of a field with more than 100 documents, if the index has one.
    let wide: Vec<String> = rows
        .iter()
        .filter(|r| r.kind == TermsRowKind::Terms)
        .filter(|r| r.field.terms.as_ref().is_some_and(|t| t.doc_count > 100))
        .map(|r| r.field.name.clone())
        .collect();
    for field in &wide {
        show(&mut s, field, TermsRowKind::Terms, None);
        s.settle(&client, |s| {
            terms_settled(s).is_some_and(|v| v.terms.as_ref().is_some_and(|t| &t.field == field))
        });
        let terms = s.terms.view().unwrap().terms.clone().unwrap();
        let Some(long) = terms.entries.iter().find(|e| e.doc_freq > 100) else {
            continue;
        };
        let long = BytesValue {
            value: long.term.clone(),
            binary: long.binary,
        };
        show(&mut s, field, TermsRowKind::Terms, Some(long.clone()));
        s.settle(&client, |s| {
            terms_settled(s).is_some_and(|v| {
                v.postings
                    .as_ref()
                    .is_some_and(|p| p.term.value == long.value && p.more)
            })
        });
        let size = s.terms.view().unwrap().postings.as_ref().unwrap().size;
        s.terms.push(client.call::<ScrollTerms>(TermsScrollParams {
            session,
            column: TermsColumn::Postings,
            row: size - 1,
        }));
        s.settle(&client, |s| {
            terms_settled(s).is_some_and(|v| v.postings.as_ref().is_some_and(|p| p.size > size))
        });
        assert_eq!(
            s.terms.view().unwrap().postings.as_ref().unwrap().selected,
            0,
            "a scroll doesn't select"
        );
        break;
    }

    // A point field's tree: a segment opened, its bounds formatted by the client.
    if let Some(points) =
        field(TermsRowKind::Points).filter(|_| features.contains(&Feature::Points))
    {
        show(&mut s, &points, TermsRowKind::Points, None);
        s.settle(&client, |s| {
            terms_settled(s)
                .is_some_and(|v| v.point_tree.as_ref().is_some_and(|t| t.tree.is_some()))
        });
        s.terms.push(client.call::<FocusTerms>(TermsFocusParams {
            session,
            column: TermsColumn::Terms,
        }));
        s.terms
            .push(client.call::<OpenTermsRow>(SessionParams { session }));
        // A segment's root cell opens its cells, or, where it is a leaf itself, its points.
        s.settle(&client, |s| {
            terms_settled(s).is_some_and(|v| {
                v.point_tree.as_ref().is_some_and(|t| {
                    (t.rows[0].expanded || t.leaf.is_some()) && !t.rows.iter().any(|r| r.loading)
                })
            })
        });
        let tree = s.terms.view().unwrap().point_tree.clone().unwrap();
        assert!(tree.rows[0].expanded || tree.leaf.as_ref().is_some_and(|l| !l.points.is_empty()));
        let formatted = client
            .call::<FormatValues>(FormatValuesParams {
                numbers: Vec::new(),
                points: vec![FormatPoint {
                    point: tree.rows[0].min.clone(),
                    encoding: None,
                }],
                infer: Vec::new(),
            })
            .wait(WAIT)
            .unwrap();
        assert!(!formatted.points[0].text.is_empty());
        assert!(
            formatted.points[0]
                .encodings
                .contains(&formatted.points[0].encoding)
        );
    }

    // A vector field's graphs: a segment opened, its entry's neighbours, a step and back.
    if let Some(vectors) =
        field(TermsRowKind::Graph).filter(|_| features.contains(&Feature::KnnGraph))
    {
        show(&mut s, &vectors, TermsRowKind::Graph, None);
        s.settle(&client, |s| {
            terms_settled(s).is_some_and(|v| v.graph.as_ref().is_some_and(|g| g.graph.is_some()))
        });
        s.terms.push(client.call::<FocusTerms>(TermsFocusParams {
            session,
            column: TermsColumn::Terms,
        }));
        s.terms
            .push(client.call::<OpenTermsRow>(SessionParams { session }));
        s.settle(&client, |s| {
            terms_settled(s).is_some_and(|v| v.graph.as_ref().is_some_and(|g| g.rows[0].expanded))
        });
        let graph = s.terms.view().unwrap().graph.clone().unwrap();
        assert_eq!(graph.rows[1].kind, KnnGraphRowKind::Entry);
        s.terms.push(client.call::<SelectTermsRow>(TermsRowParams {
            session,
            column: TermsColumn::Terms,
            row: 1,
        }));
        s.terms
            .push(client.call::<OpenTermsRow>(SessionParams { session }));
        s.settle(&client, |s| {
            terms_settled(s).is_some_and(|v| v.graph.as_ref().is_some_and(|g| g.shown.is_some()))
        });
        let view = s.terms.view().unwrap();
        assert_eq!(view.focus, TermsColumn::Postings);
        s.terms
            .push(client.call::<OpenTermsRow>(SessionParams { session }));
        s.settle(&client, |s| {
            terms_settled(s).is_some_and(|v| v.graph.as_ref().is_some_and(|g| g.walk.len() == 2))
        });
        s.terms
            .push(client.call::<WalkBackTerms>(SessionParams { session }));
        s.settle(&client, |s| {
            terms_settled(s).is_some_and(|v| v.graph.as_ref().is_some_and(|g| g.walk.len() == 1))
        });
    }

    // Back where the mark kept it: the term's postings.
    s.terms
        .push(client.call::<RestoreTerms>(TermsMarkParams { session, mark: 1 }));
    s.settle(&client, |s| {
        terms_settled(s).is_some_and(|v| {
            v.postings
                .as_ref()
                .is_some_and(|p| p.term.value == term.value)
        })
    });
    assert_eq!(s.terms.view().unwrap().focus, TermsColumn::Postings);
    s.terms.close(&client);
}

/// The demo index (`./gradlew :leia-core:demoIndex`): `LEIA_DEMO_INDEX`, else this repository's.
fn demo_index() -> String {
    let path = std::env::var_os("LEIA_DEMO_INDEX").map_or_else(
        || {
            PathBuf::from(concat!(
                env!("CARGO_MANIFEST_DIR"),
                "/../leia-core/build/test-indexes/demo"
            ))
        },
        PathBuf::from,
    );
    let path = path.canonicalize().unwrap_or_else(|e| {
        panic!(
            "{}: {e}; ./gradlew :leia-core:demoIndex writes it",
            path.display()
        )
    });
    path.to_string_lossy().into_owned()
}

#[test]
#[ignore = "needs LEIA, a built leia with its runtimes, and the demo index"]
fn the_terms_list_count_and_compare_a_fields_doc_values() {
    let client = Client::spawn(&leia(), || {}).unwrap();
    let mut s = Screens::new(demo_index());
    s.open_index(&client, OpenMode::Reader);
    s.terms.ensure_started(&client, |c| {
        c.call::<StartTermsScreen>(StartTermsParams {
            window: Some(100),
            filter: None,
        })
    });
    s.settle(&client, |s| s.terms.id().is_some());
    let session = s.terms.id().unwrap();
    let rows = s.terms.view().unwrap().rows.clone();
    let row = |sorted: bool| {
        rows.iter()
            .find(|r| {
                r.kind == TermsRowKind::DocValues
                    && matches!(
                        r.field.doc_values_type,
                        DocValuesType::Sorted | DocValuesType::SortedSet
                    ) == sorted
                    && (!sorted || r.field.terms.is_some())
                    && (sorted
                        || matches!(
                            r.field.doc_values_type,
                            DocValuesType::Numeric | DocValuesType::SortedNumeric
                        ))
            })
            .map(|r| r.field.name.clone())
    };
    let sorted = row(true).expect("a sorted doc values field with terms");
    let numeric = row(false).expect("a numeric doc values field");

    // A sorted field's values, in order, each with its segments (TE-8).
    s.terms.push(client.call::<ShowTermsField>(TermsShowParams {
        session,
        field: sorted.clone(),
        kind: TermsRowKind::DocValues,
        term: None,
    }));
    s.settle(&client, |s| {
        terms_settled(s).is_some_and(|v| {
            v.doc_values
                .as_ref()
                .and_then(|d| d.values.as_ref())
                .is_some_and(|l| l.entries.len() > 1)
        })
    });
    let docs = s.terms.view().unwrap().doc_values.clone().unwrap();
    assert!(docs.can_compare);
    let values = docs.values.unwrap();
    assert!(values.entries.iter().all(|e| e.segments > 0));
    assert!(
        values
            .entries
            .windows(2)
            .all(|w| w[0].value.value < w[1].value.value)
    );
    let search = docs.search.expect("the selected value's search");
    assert_eq!(search.field, sorted);
    assert_eq!(search.values, vec![values.entries[0].value.value.clone()]);

    // Seek the second value.
    let second = values.entries[1].value.value.clone();
    s.terms.push(client.call::<SeekTerms>(TermsSeekParams {
        session,
        text: second.clone(),
    }));
    s.settle(&client, |s| {
        terms_settled(s).is_some_and(|v| {
            v.doc_values
                .as_ref()
                .and_then(|d| d.search.as_ref())
                .is_some_and(|search| search.values == vec![second.clone()])
        })
    });

    // Counted (TE-9), then compared with its terms (TE-10), each a job.
    s.terms
        .push(client.call::<CountTermsDocValues>(SessionParams { session }));
    s.settle(&client, |s| {
        terms_settled(s).is_some_and(|v| {
            v.doc_values
                .as_ref()
                .and_then(|d| d.stats.as_ref())
                .is_some_and(|st| !st.running)
        })
    });
    let stats = s
        .terms
        .view()
        .unwrap()
        .doc_values
        .clone()
        .unwrap()
        .stats
        .unwrap();
    assert!(stats.error.is_none(), "{:?}", stats.error);
    let counted = stats.stats.expect("the count");
    assert!(counted.documents > 0 && counted.distinct >= values.entries.len() as i64);
    assert!(!counted.top.is_empty());

    s.terms
        .push(client.call::<CompareTermsDocValues>(SessionParams { session }));
    s.settle(&client, |s| {
        terms_settled(s).is_some_and(|v| {
            v.doc_values
                .as_ref()
                .and_then(|d| d.comparison.as_ref())
                .is_some_and(|c| !c.running)
        })
    });
    let comparison = s
        .terms
        .view()
        .unwrap()
        .doc_values
        .clone()
        .unwrap()
        .comparison
        .unwrap();
    assert!(comparison.error.is_none(), "{:?}", comparison.error);
    assert!(comparison.summary.is_some());
    assert!(comparison.comparison.expect("the comparison").both > 0);

    // A numeric field lists nothing, counts its numbers, and reads them as the number chosen.
    s.terms.push(client.call::<ShowTermsField>(TermsShowParams {
        session,
        field: numeric.clone(),
        kind: TermsRowKind::DocValues,
        term: None,
    }));
    s.settle(&client, |s| {
        terms_settled(s).is_some_and(|v| v.doc_values.as_ref().is_some_and(|d| d.field == numeric))
    });
    let docs = s.terms.view().unwrap().doc_values.clone().unwrap();
    assert!(!docs.can_compare && docs.values.is_none());
    s.terms
        .push(client.call::<CountTermsDocValues>(SessionParams { session }));
    s.settle(&client, |s| {
        terms_settled(s).is_some_and(|v| {
            v.doc_values
                .as_ref()
                .and_then(|d| d.stats.as_ref())
                .is_some_and(|st| !st.running)
        })
    });
    let stats = s
        .terms
        .view()
        .unwrap()
        .doc_values
        .clone()
        .unwrap()
        .stats
        .unwrap();
    assert!(stats.min.is_some() && stats.max.is_some() && !stats.numbers.is_empty());
    s.terms
        .push(client.call::<NumberTermsDocValues>(TermsNumberParams {
            session,
            number: DocValuesNumber::Double,
        }));
    s.settle(&client, |s| {
        terms_settled(s).is_some_and(|v| {
            v.doc_values
                .as_ref()
                .is_some_and(|d| d.number == DocValuesNumber::Double)
        })
    });
    s.terms.close(&client);
}

/// The documents' view, once no call is in flight and leia works on nothing for it.
fn documents_settled(s: &Screens) -> Option<&DocumentsView> {
    s.documents.view().filter(|v| {
        !s.documents.busy()
            && !v.loading
            && !v.rebuilding
            && v.filter.as_ref().is_none_or(|f| !f.building)
    })
}

#[test]
#[ignore = "needs LEIA, a built leia with its runtimes, and a Lucene 9 index"]
fn the_documents_step_rebuild_show_a_posting_walk_filter_and_restore_a_mark() {
    let tr = &crate::words::english();
    let client = Client::spawn(&leia(), || {}).unwrap();
    let mut s = Screens::new(index());
    s.open_index(&client, OpenMode::Reader);
    let features = s
        .open
        .view()
        .unwrap()
        .opened
        .as_ref()
        .unwrap()
        .features
        .clone();
    s.documents.ensure_started(&client, |c| {
        c.call::<StartDocumentsScreen>(StartDocumentsParams { doc_id: None })
    });
    s.settle(&client, |s| documents_settled(s).is_some_and(|v| v.loaded));
    let session = s.documents.id().unwrap();
    let view = s.documents.view().unwrap();
    assert_eq!(view.doc_id, 0);
    assert!(view.max_doc > 1, "the index has documents");
    assert!(!view.segments.is_empty());

    // The next document, then one by its number.
    s.documents
        .push(client.call::<StepDocument>(DocumentsStepParams {
            session,
            forward: true,
        }));
    s.settle(&client, |s| {
        documents_settled(s).is_some_and(|v| v.doc_id == 1)
    });
    s.documents
        .push(client.call::<ShowDocument>(DocumentsDocParams { session, doc_id: 0 }));
    s.settle(&client, |s| {
        documents_settled(s).is_some_and(|v| v.doc_id == 0)
    });

    // A stored field selected, sorted by name, the empty ones hidden.
    let view = s.documents.view().unwrap().clone();
    let stored = view
        .rows
        .iter()
        .position(|r| !r.field.stored.is_empty())
        .expect("a stored field");
    s.documents
        .push(client.call::<SelectDocumentsRow>(DocumentsRowParams {
            session,
            row: stored as i32,
        }));
    s.settle(&client, |s| {
        documents_settled(s).is_some_and(|v| v.selected_row == Some(stored as i32))
    });
    s.documents
        .push(client.call::<ArrangeDocuments>(DocumentsArrangeParams {
            session,
            sort: DocumentsSort::Name,
            descending: false,
            hide_empty: true,
            numbers: DocValuesNumber::Double,
        }));
    s.settle(&client, |s| {
        documents_settled(s).is_some_and(|v| v.sort == DocumentsSort::Name && v.hide_empty)
    });
    let view = s.documents.view().unwrap();
    assert!(view.rows.iter().all(|r| !r.empty));
    let names: Vec<&str> = view.rows.iter().map(|r| r.field.name.as_str()).collect();
    assert!(names.is_sorted(), "{names:?}");

    // A field with postings rebuilt, as a job of the session's.
    if features.contains(&Feature::Reconstruct) {
        let row = view
            .rows
            .iter()
            .position(|r| {
                r.indexed
                    .as_ref()
                    .is_some_and(|f| f.index_options != IndexOptions::None)
            })
            .expect("a field with postings");
        s.documents
            .push(client.call::<SelectDocumentsRow>(DocumentsRowParams {
                session,
                row: row as i32,
            }));
        s.settle(&client, |s| {
            documents_settled(s).is_some_and(|v| v.selected_row == Some(row as i32))
        });
        s.documents
            .push(client.call::<RebuildDocumentsField>(SessionParams { session }));
        s.settle(&client, |s| {
            documents_settled(s).is_some_and(|v| {
                v.rebuild.as_ref().is_some_and(|r| {
                    matches!(
                        r.state,
                        DocumentsRebuildState::Done | DocumentsRebuildState::Failed
                    )
                })
            })
        });
        let rebuild = s.documents.view().unwrap().rebuild.clone().unwrap();
        assert_eq!(rebuild.state, DocumentsRebuildState::Done, "{rebuild:?}");
        assert!(rebuild.result.is_some());
    }

    // A posting of the terms, shown with where its term occurs, then the walk to the next one.
    s.terms.ensure_started(&client, |c| {
        c.call::<StartTermsScreen>(StartTermsParams {
            window: Some(100),
            filter: None,
        })
    });
    s.settle(&client, |s| terms_settled(s).is_some());
    let terms = s.terms.id().unwrap();
    let field = s
        .terms
        .view()
        .unwrap()
        .rows
        .iter()
        .find(|r| {
            r.kind == TermsRowKind::Terms && r.field.terms.as_ref().is_some_and(|t| t.doc_count > 2)
        })
        .map(|r| r.field.name.clone())
        .expect("a field with terms");
    s.terms.push(client.call::<ShowTermsField>(TermsShowParams {
        session: terms,
        field: field.clone(),
        kind: TermsRowKind::Terms,
        term: None,
    }));
    s.settle(&client, |s| {
        terms_settled(s).is_some_and(|v| v.terms.as_ref().is_some_and(|t| !t.entries.is_empty()))
    });
    // The term in the most documents among the first, for a walk.
    let entries = s
        .terms
        .view()
        .unwrap()
        .terms
        .as_ref()
        .unwrap()
        .entries
        .clone();
    let entry = entries.iter().max_by_key(|e| e.doc_freq).unwrap();
    s.terms.push(client.call::<ShowTermsField>(TermsShowParams {
        session: terms,
        field: field.clone(),
        kind: TermsRowKind::Terms,
        term: Some(BytesValue {
            value: entry.term.clone(),
            binary: entry.binary,
        }),
    }));
    s.settle(&client, |s| {
        terms_settled(s).is_some_and(|v| v.hit.as_ref().is_some_and(|h| h.term.value == entry.term))
    });
    let hit = s.terms.view().unwrap().hit.clone().unwrap();
    s.documents
        .push(client.call::<ShowDocumentsHit>(DocumentsHitParams {
            session,
            hit: hit.clone(),
        }));
    s.settle(&client, |s| {
        documents_settled(s).is_some_and(|v| v.hit_shown && v.doc_id == hit.doc_id)
    });
    let view = s.documents.view().unwrap();
    assert_eq!(view.walk, Some(DocumentsWalk::TermDocs));
    if features.contains(&Feature::Positions) {
        s.settle(&client, |s| {
            documents_settled(s).is_some_and(|v| v.positions.is_some())
        });
    }
    if hit.doc_freq > 1 {
        s.terms
            .push(client.call::<StepTermsPosting>(TermsStepParams {
                session: terms,
                forward: true,
            }));
        s.settle(&client, |s| {
            terms_settled(s).is_some_and(|v| v.hit.as_ref().is_some_and(|h| h.index == 1))
        });
        let next = s.terms.view().unwrap().hit.clone().unwrap();
        assert!(next.doc_id > hit.doc_id);
        s.documents
            .push(client.call::<ShowDocumentsHit>(DocumentsHitParams {
                session,
                hit: next.clone(),
            }));
        s.settle(&client, |s| {
            documents_settled(s).is_some_and(|v| v.hit_shown && v.doc_id == next.doc_id)
        });
    }

    // Marked here, then the documents that store a field, a filter the terms mark postings with.
    s.documents
        .push(client.call::<MarkDocuments>(DocumentsMarkParams { session, mark: 1 }));
    let marked = s.documents.view().unwrap().doc_id;
    let stored_field = view_stored_field(&s);
    if features.contains(&Feature::Filter) {
        s.documents
            .push(client.call::<FilterDocuments>(DocumentsFilterParams {
                session,
                label: format!("stored:{stored_field}"),
                filter: StartFilterParams {
                    include_deleted: false,
                    pattern: None,
                    query: None,
                    stored_field: Some(stored_field.clone()),
                },
                start_doc: 0,
            }));
        s.settle(&client, |s| {
            documents_settled(s).is_some_and(|v| v.filter.as_ref().is_some_and(|f| f.id.is_some()))
        });
        let filter = s.documents.view().unwrap().filter.clone().unwrap();
        assert!(!filter.error, "{}", crate::words::text(tr, &filter.title));
        s.terms.push(client.call::<FilterTerms>(TermsFilterParams {
            session: terms,
            filter: filter.id,
            only_filtered: false,
        }));
        s.settle(&client, |s| {
            terms_settled(s).is_some_and(|v| v.filter == filter.id)
        });
        s.documents
            .push(client.call::<ClearDocumentsFilter>(SessionParams { session }));
        s.settle(&client, |s| {
            documents_settled(s).is_some_and(|v| v.filter.is_none())
        });
    }
    s.documents
        .push(client.call::<RestoreDocuments>(DocumentsMarkParams { session, mark: 1 }));
    s.settle(&client, |s| {
        documents_settled(s).is_some_and(|v| v.doc_id == marked)
    });
    s.documents.close(&client);
    s.terms.close(&client);
}

#[test]
#[ignore = "needs LEIA, a built leia with its runtimes, and a Lucene 9 index"]
fn the_viewer_follows_its_field_through_the_documents() {
    let tr = &crate::words::english();
    let client = Client::spawn(&leia(), || {}).unwrap();
    let mut s = Screens::new(index());
    s.open_index(&client, OpenMode::Reader);
    s.documents.ensure_started(&client, |c| {
        c.call::<StartDocumentsScreen>(StartDocumentsParams { doc_id: None })
    });
    s.settle(&client, |s| documents_settled(s).is_some_and(|v| v.loaded));
    let session = s.documents.id().unwrap();
    let view = s.documents.view().unwrap().clone();
    let stored = view
        .rows
        .iter()
        .position(|r| !r.field.stored.is_empty())
        .expect("a stored field");
    s.documents
        .push(client.call::<SelectDocumentsRow>(DocumentsRowParams {
            session,
            row: stored as i32,
        }));
    s.settle(&client, |s| {
        documents_settled(s).is_some_and(|v| v.selected_row == Some(stored as i32))
    });
    let mut screen = documents::DocumentsScreen::default();
    let (_, shows) = screen.viewing(tr, s.documents.view().unwrap(), true);
    assert_eq!(shows.map(|(doc, ..)| doc), Some(0));

    // The viewer's step past its last value: the next document, its field in the viewer.
    s.documents
        .push(client.call::<StepDocument>(DocumentsStepParams {
            session,
            forward: true,
        }));
    s.settle(&client, |s| {
        documents_settled(s).is_some_and(|v| v.doc_id == 1)
    });
    let next = s.documents.view().unwrap();
    let (select, shows) = screen.viewing(tr, next, false);
    let (doc, current, count) = shows.expect("the viewer stays open");
    assert_eq!((doc, current), (1, 0));
    let field = &view.rows[stored].field.name;
    let values = next.rows.iter().find(|r| &r.field.name == field);
    assert_eq!(count, values.map_or(0, |r| r.field.stored.len()));
    // The session kept the field selected by its name.
    assert_eq!(select, None);
    s.documents.close(&client);
}

/// A stored field of the document shown.
fn view_stored_field(s: &Screens) -> String {
    s.documents
        .view()
        .unwrap()
        .rows
        .iter()
        .find(|r| !r.field.stored.is_empty())
        .map(|r| r.field.name.clone())
        .expect("a stored field")
}

/// The terms' view, once no call is in flight and leia fetches nothing for it.
fn terms_settled(s: &Screens) -> Option<&TermsView> {
    s.terms
        .view()
        .filter(|v| !s.terms.busy() && !v.loading && !v.waiting && !v.stepping)
}

#[test]
#[ignore = "needs LEIA, a built leia with its runtimes, and a Lucene 9 index"]
fn the_terms_and_the_hits_sort_whole_in_the_client() {
    let client = Client::spawn(&leia(), || {}).unwrap();
    let mut s = Screens::new(index());
    s.open_index(&client, OpenMode::Reader);
    s.terms.ensure_started(&client, |c| {
        c.call::<StartTermsScreen>(StartTermsParams {
            window: Some(20),
            filter: None,
        })
    });
    s.search.ensure_started(&client, |c| {
        c.call::<StartSearchScreen>(StartSearchScreenParams { window: Some(20) })
    });
    s.settle(&client, |s| {
        s.terms.id().is_some() && search_settled(s).is_some()
    });
    let session = s.terms.id().unwrap();
    let name = s
        .terms
        .view()
        .unwrap()
        .rows
        .iter()
        .find(|r| {
            r.kind == TermsRowKind::Terms && r.field.terms.as_ref().is_some_and(|t| t.doc_count > 0)
        })
        .map(|r| r.field.name.clone())
        .expect("a field with terms");
    s.terms.push(client.call::<ShowTermsField>(TermsShowParams {
        session,
        field: name,
        kind: TermsRowKind::Terms,
        term: None,
    }));
    s.settle(&client, |s| {
        terms_settled(s).is_some_and(|v| v.terms.as_ref().is_some_and(|t| !t.entries.is_empty()))
    });
    let selected = {
        let terms = s.terms.view().unwrap().terms.as_ref().unwrap();
        terms.entries[(terms.selected - terms.offset) as usize]
            .term
            .clone()
    };

    // By Docs, the most first: loaded whole, the selection on its term (ADR 0170).
    s.terms.push(client.call::<OrderTerms>(TermsOrderParams {
        session,
        column: TermsColumn::Terms,
        by: Some(ListColumn::DocFreq),
        descending: true,
    }));
    s.settle(&client, |s| {
        terms_settled(s).is_some_and(|v| {
            v.terms
                .as_ref()
                .and_then(|t| t.sort.as_ref())
                .is_some_and(|sort| sort.sorting.is_none())
        })
    });
    let terms = s.terms.view().unwrap().terms.clone().unwrap();
    let sort = terms.sort.as_ref().unwrap();
    assert_eq!((sort.column, sort.descending), (ListColumn::DocFreq, true));
    assert!(!terms.more, "loaded whole");
    assert!(
        terms
            .entries
            .windows(2)
            .all(|w| w[0].doc_freq >= w[1].doc_freq),
        "the most documents first"
    );
    assert_eq!(
        terms.entries[(terms.selected - terms.offset) as usize].term,
        selected
    );
    s.terms.push(client.call::<SelectTermsRow>(TermsRowParams {
        session,
        column: TermsColumn::Terms,
        row: 0,
    }));
    s.settle(&client, |s| {
        terms_settled(s).is_some_and(|v| v.terms.as_ref().is_some_and(|t| t.selected == 0))
    });
    let first = s.terms.view().unwrap().terms.clone().unwrap();
    assert_eq!(first.offset, 0);
    assert!(
        terms
            .entries
            .iter()
            .all(|e| e.doc_freq <= first.entries[0].doc_freq),
        "the first has the most"
    );

    // A column that the terms don't show is refused, and a seek is the terms' own order again.
    let refused = client
        .call::<OrderTerms>(TermsOrderParams {
            session,
            column: TermsColumn::Terms,
            by: Some(ListColumn::Score),
            descending: false,
        })
        .wait(WAIT)
        .unwrap_err();
    assert_eq!(refused.error, Some(ErrorCode::InvalidParams));
    s.terms.push(client.call::<SeekTerms>(TermsSeekParams {
        session,
        text: selected.clone(),
    }));
    s.settle(&client, |s| {
        terms_settled(s).is_some_and(|v| {
            v.terms.as_ref().is_some_and(|t| {
                t.sort.is_none() && t.from.as_ref().is_some_and(|f| f.value == selected)
            })
        })
    });

    // The hits by document, the last first, each with its rank in the search.
    let search = s.search.id().unwrap();
    s.search
        .push(client.call::<SubmitSearch>(SearchSubmitParams {
            session: search,
            line: "*:*".into(),
            knn_filter: String::new(),
            k: None,
        }));
    s.settle(&client, |s| hits(s).is_some());
    s.search.push(client.call::<OrderSearch>(SearchOrderParams {
        session: search,
        list: SearchList::Hits,
        by: Some(ListColumn::Doc),
        descending: true,
    }));
    s.settle(&client, |s| {
        hits(s).is_some_and(|h| h.sort.as_ref().is_some_and(|sort| sort.sorting.is_none()))
    });
    let list = hits(&s).unwrap().clone();
    assert!(list.hits.windows(2).all(|w| w[0].doc_id > w[1].doc_id));
    assert_eq!(list.ranks.len(), list.hits.len());
    assert!(list.ranks.iter().all(|r| *r >= 1 && *r <= list.size));
    s.search.push(client.call::<OrderSearch>(SearchOrderParams {
        session: search,
        list: SearchList::Hits,
        by: None,
        descending: false,
    }));
    s.settle(&client, |s| hits(s).is_some_and(|h| h.sort.is_none()));
    assert!(hits(&s).unwrap().ranks.is_empty());
}

/// The sessions of the test, which take every frame's notifications together, as the app's do.
fn search_settled(s: &Screens) -> Option<&SearchView> {
    s.search.view().filter(|v| !s.search.busy() && !v.busy)
}

/// The search's hits once it settled.
fn hits(s: &Screens) -> Option<&SearchHitList> {
    search_settled(s)?.submitted.as_ref()?.hits.as_ref()
}

/// Sends what the search handed over to the documents, as the GUI does.
fn hand_over(s: &mut Screens, client: &Client, show: documents::Show) {
    let session = s.documents.id().unwrap();
    match show {
        documents::Show::SearchHit { doc_id, matches } => {
            s.documents.push(
                client.call::<ShowDocumentsSearchHit>(DocumentsSearchHitParams {
                    session,
                    doc_id,
                    matches: matches.map(|m| *m),
                }),
            );
        }
        documents::Show::Filter {
            label,
            filter,
            start_doc,
        } => {
            s.documents
                .push(client.call::<FilterDocuments>(DocumentsFilterParams {
                    session,
                    label,
                    filter: *filter,
                    start_doc,
                }));
        }
        other => panic!("not handed over here: {other:?}"),
    }
}

/// The search's newest hand-off, if newer than `after`.
fn handed(s: &Screens, after: i64) -> Option<crate::protocol::SearchHandOff> {
    s.search
        .view()?
        .hand_off
        .clone()
        .filter(|h| h.serial > after)
}

#[test]
#[ignore = "needs LEIA, a built leia with its runtimes, and a Lucene 9 index"]
fn an_explanation_that_doesnt_match_says_why() {
    use crate::protocol::{SearchHintJump, SearchHintKind};
    let client = Client::spawn(&leia(), || {}).unwrap();
    let mut s = Screens::new(index());
    s.open_index(&client, OpenMode::Reader);
    s.search.ensure_started(&client, |c| {
        c.call::<StartSearchScreen>(StartSearchScreenParams { window: Some(2) })
    });
    s.settle(&client, |s| search_settled(s).is_some());
    let session = s.search.id().unwrap();

    // Every document has number; none has zzznope.
    s.search
        .push(client.call::<SubmitSearch>(SearchSubmitParams {
            session,
            line: "+number +zzznope".into(),
            knn_filter: String::new(),
            k: None,
        }));
    s.settle(&client, |s| hits(s).is_some());
    s.search
        .push(client.call::<ExplainSearchDocument>(SearchDocParams { session, doc_id: 0 }));
    s.settle(&client, |s| {
        search_settled(s)
            .and_then(|v| v.explain.as_ref())
            .and_then(|e| e.why_not.as_ref())
            .is_some_and(|w| !w.running)
    });

    let why = s
        .search
        .view()
        .unwrap()
        .explain
        .clone()
        .unwrap()
        .why_not
        .unwrap();
    assert!(why.error.is_none(), "{:?}", why.error);
    assert_eq!(why.hints.len(), 1, "{:?}", why.hints);
    let hint = &why.hints[0];
    assert_eq!(hint.kind, SearchHintKind::TermNowhere);
    assert_eq!(hint.jump, SearchHintJump::Term);
    assert_eq!(hint.field.as_deref(), Some("body"));
    assert_eq!(hint.term.as_deref(), Some("zzznope"));
    assert!(hint.message.fallback.contains("zzznope"));
}

#[test]
#[ignore = "needs LEIA, a built leia with its runtimes, and a Lucene 9 index"]
fn the_search_submits_scrolls_explains_hands_off_walks_filters_and_restores_a_mark() {
    let client = Client::spawn(&leia(), || {}).unwrap();
    let mut s = Screens::new(index());
    s.open_index(&client, OpenMode::Reader);
    let features = s
        .open
        .view()
        .unwrap()
        .opened
        .as_ref()
        .unwrap()
        .features
        .clone();
    s.search.ensure_started(&client, |c| {
        c.call::<StartSearchScreen>(StartSearchScreenParams { window: Some(2) })
    });
    s.documents.ensure_started(&client, |c| {
        c.call::<StartDocumentsScreen>(StartDocumentsParams { doc_id: None })
    });
    s.settle(&client, |s| {
        search_settled(s).is_some() && documents_settled(s).is_some_and(|v| v.loaded)
    });
    let session = s.search.id().unwrap();
    assert_eq!(s.search.view().unwrap().mode, SearchMode::Classic);

    // Every document, a window of two around the selection.
    s.search
        .push(client.call::<SubmitSearch>(SearchSubmitParams {
            session,
            line: "*:*".into(),
            knn_filter: String::new(),
            k: None,
        }));
    s.settle(&client, |s| hits(s).is_some());
    let list = hits(&s).unwrap().clone();
    assert!(list.size >= 2, "the index has documents: {}", list.size);
    assert_eq!((list.offset, list.selected), (0, Some(0)));
    assert!(list.hits.len() <= 3);

    // Scrolled to the last hit fetched: its window, the selection where it was (ADR 0153).
    if list.size >= 5 {
        s.search
            .push(client.call::<ScrollSearch>(SearchScrollParams {
                session,
                list: SearchList::Hits,
                row: list.size - 1,
            }));
        s.settle(&client, |s| hits(s).is_some_and(|h| h.offset > 0));
        let scrolled = hits(&s).unwrap().clone();
        assert_eq!(scrolled.selected, Some(0));
        assert_eq!(scrolled.list, list.list, "a scroll keeps the list");
        // The selection moved: the window around it again.
        for row in [1, 0] {
            s.search
                .push(client.call::<SelectSearchRow>(SearchRowParams {
                    session,
                    list: SearchList::Hits,
                    row,
                }));
            s.settle(&client, |s| {
                hits(s).is_some_and(|h| h.selected == Some(row) && h.offset <= row)
            });
        }
    }
    let first = hits(&s).unwrap().hits[0].doc_id;

    if features.contains(&Feature::Explain) {
        s.search
            .push(client.call::<ExplainSearchHit>(SessionParams { session }));
        s.settle(&client, |s| {
            search_settled(s)
                .and_then(|v| v.explain.as_ref())
                .is_some_and(|e| e.explanation.is_some() || e.error.is_some())
        });
        let explain = s.search.view().unwrap().explain.clone().unwrap();
        assert_eq!(explain.doc_id, first);
        assert!(!explain.asked);
        assert!(explain.explanation.unwrap().match_);

        // Pinned (SE-14), to compare the next explanation with.
        s.search
            .push(client.call::<PinSearchExplain>(SessionParams { session }));
        s.settle(&client, |s| {
            search_settled(s).is_some_and(|v| v.pinned.as_ref().is_some_and(|p| p.doc_id == first))
        });
        assert!(s.search.view().unwrap().comparison.is_none());

        // Any document by its id (SE-10): here the second hit, while the first is selected.
        let second = hits(&s).unwrap().hits[1].doc_id;
        s.search
            .push(client.call::<ExplainSearchDocument>(SearchDocParams {
                session,
                doc_id: second,
            }));
        s.settle(&client, |s| {
            search_settled(s)
                .and_then(|v| v.explain.as_ref())
                .is_some_and(|e| e.doc_id == second && e.explanation.is_some())
        });
        let asked = s.search.view().unwrap().explain.clone().unwrap();
        assert!(asked.asked);
        assert_eq!(asked.rank, Some(2));
        assert!(asked.explanation.unwrap().match_);

        // Compared with the pinned first hit, clause by clause, then unpinned.
        let compared = s
            .search
            .view()
            .unwrap()
            .comparison
            .clone()
            .expect("a comparison");
        assert_eq!((compared.pinned_doc, compared.shown_doc), (first, second));
        assert!(!compared.clauses.is_empty());
        assert!(!compared.difference.is_empty());
        s.search
            .push(client.call::<UnpinSearchExplain>(SessionParams { session }));
        s.settle(&client, |s| {
            search_settled(s).is_some_and(|v| v.pinned.is_none())
        });
    }

    // Enter: the hit handed to the documents, which walk the hits from it.
    s.search
        .push(client.call::<OpenSearchRow>(SessionParams { session }));
    s.settle(&client, |s| handed(s, 0).is_some());
    let opened = handed(&s, 0).unwrap();
    assert_eq!(opened.kind, SearchHandOffKind::Document);
    assert_eq!(opened.doc_id, first);
    let show = search::hand_off_show(opened.clone()).unwrap();
    hand_over(&mut s, &client, show);
    s.settle(&client, |s| {
        documents_settled(s)
            .is_some_and(|v| v.doc_id == first && v.walk == Some(DocumentsWalk::SearchHits))
    });

    // The document explained for the search, as the documents' jump hands it over (SE-10).
    if features.contains(&Feature::Explain) {
        let view = documents_settled(&s).unwrap();
        let jump = view
            .jumps
            .iter()
            .find(|j| j.kind == DocumentsJumpKind::Explain)
            .expect("an explain jump");
        assert!(jump.does.is_some());
        assert_eq!(jump.doc_id, Some(first));
        s.search
            .push(client.call::<ExplainSearchDocument>(SearchDocParams {
                session,
                doc_id: first,
            }));
        s.settle(&client, |s| {
            search_settled(s)
                .and_then(|v| v.explain.as_ref())
                .is_some_and(|e| e.doc_id == first && e.explanation.is_some())
        });
        let explained = s.search.view().unwrap().explain.clone().unwrap();
        assert_eq!(explained.rank, Some(1));
    }

    // The walk: the search steps to the next hit and hands it back.
    s.search
        .push(client.call::<StepSearchHit>(SearchStepParams {
            session,
            forward: true,
        }));
    s.settle(&client, |s| handed(s, opened.serial).is_some());
    let stepped = handed(&s, opened.serial).unwrap();
    assert_ne!(stepped.doc_id, first);
    hand_over(
        &mut s,
        &client,
        search::hand_off_show(stepped.clone()).unwrap(),
    );
    s.settle(&client, |s| {
        documents_settled(s).is_some_and(|v| v.doc_id == stepped.doc_id)
    });
    assert_eq!(hits(&s).unwrap().selected, Some(1));

    // Kept under a mark, another search, then the mark restored with its selection (ADR 0054).
    s.search
        .push(client.call::<MarkSearch>(SearchMarkParams { session, mark: 7 }));
    s.search
        .push(client.call::<SubmitSearch>(SearchSubmitParams {
            session,
            line: "*:*".into(),
            knn_filter: String::new(),
            k: None,
        }));
    s.settle(&client, |s| hits(s).is_some_and(|h| h.list != list.list));
    assert_eq!(hits(&s).unwrap().selected, Some(0));
    s.search
        .push(client.call::<RestoreSearch>(SearchMarkParams { session, mark: 7 }));
    s.settle(&client, |s| hits(s).is_some_and(|h| h.list == list.list));
    assert_eq!(hits(&s).unwrap().selected, Some(1));

    // A term of the terms searched, as the terms hand it over (SE-5 from TE-2).
    if features.contains(&Feature::TermSearch) {
        s.terms.ensure_started(&client, |c| {
            c.call::<StartTermsScreen>(StartTermsParams {
                window: Some(10),
                filter: None,
            })
        });
        s.settle(&client, |s| {
            s.terms.view().is_some_and(|v| v.search.is_some())
        });
        let term = s.terms.view().unwrap().search.clone().unwrap();
        s.search.push(client.call::<SearchTerm>(SearchTermParams {
            session,
            field: term.field.clone(),
            term: term.term.clone(),
        }));
        s.settle(&client, |s| {
            search_settled(s).is_some_and(|v| v.mode == SearchMode::Term)
                && hits(s).is_some_and(|h| h.size >= 1)
        });
        assert_eq!(s.search.view().unwrap().line, term.term.value);
    }

    // The hits as the documents' filter.
    if features.contains(&Feature::Filter) {
        s.search
            .push(client.call::<FilterSearchDocuments>(SearchFilterParams {
                session,
                with_deleted: false,
            }));
        s.settle(&client, |s| handed(s, stepped.serial).is_some());
        let filter = handed(&s, stepped.serial).unwrap();
        assert_eq!(filter.kind, SearchHandOffKind::Filter);
        hand_over(&mut s, &client, search::hand_off_show(filter).unwrap());
        s.settle(&client, |s| {
            documents_settled(s).is_some_and(|v| v.filter.as_ref().is_some_and(|f| f.id.is_some()))
        });
    }
}

/// The analysis's view, once no call is in flight and leia works on nothing for it.
fn analysis_settled(s: &Screens) -> Option<&AnalysisView> {
    s.analysis.view().filter(|v| {
        !s.analysis.busy()
            && !v.running
            && !v.stop_words.running
            && v.components.state != AnalysisComponentsState::Loading
    })
}

/// A custom chain whose porter stems stack on their words, as `keywordRepeat` keeps them.
fn custom(view: &AnalysisView, stop_params: &[(&str, &str)]) -> AnalysisAnalyzer {
    let component = |name: &str, params: &[(&str, &str)]| AnalysisComponent {
        name: name.into(),
        params: params
            .iter()
            .map(|(k, v)| ((*k).to_owned(), (*v).to_owned()))
            .collect(),
    };
    let mut analyzer = view.analyzer.clone();
    analyzer.kind = AnalysisAnalyzerKind::Custom;
    analyzer.custom = CustomAnalyzer {
        char_filters: vec![component("htmlStrip", &[])],
        tokenizer: component("standard", &[]),
        token_filters: vec![
            component("lowercase", &[]),
            component("stop", stop_params),
            component("keywordRepeat", &[]),
            component("porterStem", &[]),
            component("removeDuplicates", &[]),
        ],
        config_dir: None,
    };
    analyzer
}

#[test]
#[ignore = "needs LEIA, a built leia with its runtimes, and a Lucene 9 index"]
fn the_analysis_outlives_the_index_tries_scrolls_finds_stop_words_and_analyzes_a_value() {
    let tr = &crate::words::english();
    let client = Client::spawn(&leia(), || {}).unwrap();
    let mut s = Screens::new(index());

    // Without an index: any field, the default analyzer, no stop words.
    s.analysis.ensure_started(&client, |c| {
        c.call::<StartAnalysisScreen>(StartAnalysisScreenParams { window: Some(5) })
    });
    s.settle(&client, |s| analysis_settled(s).is_some());
    let session = s.analysis.id().unwrap();
    let view = s.analysis.view().unwrap();
    assert_eq!(view.components.state, AnalysisComponentsState::Loaded);
    assert!(view.fields.is_empty() && view.stop_words_unsupported.is_some());
    s.analysis
        .push(client.call::<SubmitAnalysis>(AnalysisSubmitParams {
            session,
            text: "The Quick <b>brown</b> foxes jumped".into(),
        }));
    s.settle(&client, |s| {
        analysis_settled(s).is_some_and(|v| !v.steps.is_empty())
    });

    // A refused analyzer says why in `tried`; a good one is kept, its stems stacked.
    let refused = custom(s.analysis.view().unwrap(), &[("wrong", "x")]);
    s.analysis
        .push(client.call::<TryAnalysisAnalyzer>(AnalysisAnalyzerParams {
            session,
            analyzer: refused,
        }));
    s.settle(&client, |s| {
        analysis_settled(s).is_some_and(|v| v.tried.is_some())
    });
    let tried = s.analysis.view().unwrap().tried.clone().unwrap();
    assert!(
        crate::words::opt(tr, &tried.error).is_some_and(|e| e.contains("wrong")),
        "{tried:?}"
    );
    assert_eq!(
        crate::words::join(tr, &s.analysis.view().unwrap().analyzer_text, " · "),
        "standard analyzer"
    );
    let good = custom(s.analysis.view().unwrap(), &[("ignoreCase", "true")]);
    s.analysis
        .push(client.call::<TryAnalysisAnalyzer>(AnalysisAnalyzerParams {
            session,
            analyzer: good,
        }));
    s.settle(&client, |s| {
        analysis_settled(s)
            .is_some_and(|v| v.tried.as_ref().is_some_and(|t| t.serial > tried.serial))
    });
    let view = s.analysis.view().unwrap().clone();
    assert!(view.tried.as_ref().unwrap().error.is_none());
    assert!(
        crate::words::join(tr, &view.analyzer_text, " · ").starts_with("htmlStrip › standard"),
        "{:?}",
        view.analyzer_text
    );
    assert_eq!(view.steps.len(), 7);
    assert_eq!(view.steps[0].kind, AnalysisStepKind::CharFilter);
    s.analysis
        .push(client.call::<SelectAnalysisStep>(AnalysisRowParams { session, row: 0 }));
    s.settle(&client, |s| {
        analysis_settled(s).is_some_and(|v| v.step == Some(0))
    });
    assert!(
        s.analysis
            .view()
            .unwrap()
            .char_filter_text
            .as_deref()
            .is_some_and(|t| !t.contains('<'))
    );

    // A long text's tokens come as a window that a scroll moves, the selection kept.
    let long = (0..200)
        .map(|i| format!("word{i}"))
        .collect::<Vec<_>>()
        .join(" ");
    s.analysis
        .push(client.call::<SubmitAnalysis>(AnalysisSubmitParams {
            session,
            text: long,
        }));
    s.settle(&client, |s| {
        analysis_settled(s).is_some_and(|v| v.tokens.as_ref().is_some_and(|t| t.size >= 200))
    });
    let tokens = s.analysis.view().unwrap().tokens.clone().unwrap();
    s.analysis
        .push(client.call::<SelectAnalysisToken>(AnalysisRowParams { session, row: 2 }));
    s.analysis
        .push(client.call::<ScrollAnalysis>(AnalysisScrollParams {
            session,
            list: tokens.list,
            row: 150,
        }));
    s.settle(&client, |s| {
        analysis_settled(s).is_some_and(|v| v.tokens.as_ref().is_some_and(|t| t.offset > 100))
    });
    let scrolled = s.analysis.view().unwrap().tokens.clone().unwrap();
    assert_eq!((scrolled.selected, scrolled.offset), (2, 145));

    // An index brings its fields and its stop words; the session goes on.
    s.open_index(&client, OpenMode::Reader);
    s.settle(&client, |s| {
        analysis_settled(s).is_some_and(|v| !v.fields.is_empty())
    });
    assert_eq!(s.analysis.id(), Some(session));
    let fields = s.analysis.view().unwrap().fields.clone();
    let field = fields[0].clone();
    s.analysis
        .push(client.call::<SetAnalysisField>(AnalysisFieldParams {
            session,
            field: Some(field.clone()),
        }));
    s.analysis.push(
        client.call::<StartAnalysisStopWords>(AnalysisStopWordsParams {
            session,
            fields: Vec::new(),
            max_doc_freq: None,
            max_percent_docs: Some(Float64::Double(0.3)),
        }),
    );
    s.settle(&client, |s| {
        analysis_settled(s)
            .is_some_and(|v| v.stop_words.found.is_some() || v.stop_words.message.is_some())
    });
    let view = s.analysis.view().unwrap();
    assert_eq!(view.field.as_deref(), Some(field.as_str()));
    assert!(
        view.stop_words.message.is_none(),
        "{:?}",
        view.stop_words.message
    );
    s.analysis
        .push(client.call::<ClearAnalysisStopWords>(SessionParams { session }));
    s.settle(&client, |s| {
        analysis_settled(s).is_some_and(|v| v.stop_words.found.is_none())
    });

    // A document's value, for its field when indexed; a stored-only one keeps the field shown.
    let last = fields.last().unwrap().clone();
    s.analysis
        .push(client.call::<AnalyzeAnalysisValue>(AnalysisValueParams {
            session,
            label: "doc 0 · ".to_owned() + &last,
            value: "Fox budget".into(),
            field: Some(last.clone()),
        }));
    s.settle(&client, |s| {
        analysis_settled(s)
            .is_some_and(|v| v.origin.is_some() && v.field.as_deref() == Some(last.as_str()))
    });
    s.analysis
        .push(client.call::<AnalyzeAnalysisValue>(AnalysisValueParams {
            session,
            label: "doc 0 · stored only".into(),
            value: "Fox".into(),
            field: Some("no such field".into()),
        }));
    s.settle(&client, |s| {
        analysis_settled(s).is_some_and(|v| {
            crate::words::opt(tr, &v.origin).as_deref() == Some("doc 0 · stored only")
        })
    });
    assert_eq!(
        s.analysis.view().unwrap().field.as_deref(),
        Some(last.as_str())
    );

    // Closed, the index takes its fields along; the session and the analyzer stay.
    client
        .call::<CloseIndex>(CloseIndexParams {})
        .wait(WAIT)
        .unwrap();
    s.settle(&client, |s| {
        analysis_settled(s).is_some_and(|v| v.fields.is_empty())
    });
    assert!(!s.analysis.closed());
    let view = s.analysis.view().unwrap();
    assert!(
        crate::words::join(tr, &view.analyzer_text, " · ").starts_with("htmlStrip"),
        "{:?}",
        view.analyzer_text
    );
    assert_eq!(view.field, None);
}

/// The commits' view, once no call is in flight and the list and the selected commit are in.
fn commits_settled(s: &Screens) -> Option<&CommitsView> {
    s.commits.view().filter(|v| {
        !s.commits.busy()
            && !s.commits.closed()
            && !v.loading
            && v.list == CommitsFetch::Loaded
            && (v.details == CommitsFetch::Loaded || v.commits.is_empty())
    })
}

#[test]
#[ignore = "needs LEIA, a built leia with its runtimes, and a Lucene 9 index"]
fn the_commits_lead_to_a_segments_documents_and_back_and_need_no_reader() {
    let tr = &crate::words::english();
    let client = Client::spawn(&leia(), || {}).unwrap();
    let mut s = Screens::new(index());
    s.open_index(&client, OpenMode::Reader);
    s.commits.ensure_started(&client, |c| {
        c.call::<StartCommitsScreen>(StartCommitsParams {})
    });
    s.settle(&client, |s| commits_settled(s).is_some());
    let session = s.commits.id().unwrap();
    let view = s.commits.view().unwrap().clone();
    assert!(view.reader_open);
    let current = view
        .commits
        .iter()
        .position(|c| c.current)
        .expect("the opened commit");
    assert_eq!(
        view.commit_row, current as i32,
        "the opened commit selected"
    );
    let details = view.commit.as_ref().expect("the opened commit whole");
    assert_eq!(details.commit.generation, view.commits[current].generation);
    assert!(!details.segments.is_empty() && !details.files.is_empty());
    // The disk usage (CO-5): every file's bytes in a group, the commit's and the selected segment's.
    let disk = view.disk_usage.as_ref().expect("the commit's disk usage");
    let bytes: i64 = details.files.iter().filter_map(|f| f.size).sum();
    assert_eq!(disk.bytes, bytes);
    assert_eq!(disk.groups.iter().map(|g| g.bytes).sum::<i64>(), bytes);
    assert!(
        view.segment_disk_usage.is_some(),
        "the segment's disk usage"
    );

    // The last segment: its documents are in the reader.
    let last = details.segments.len() - 1;
    let (name, base) = (
        details.segments[last].name.clone(),
        details.segments[last].doc_base,
    );
    let select = |s: &mut Screens, row: usize| {
        s.commits
            .push(client.call::<SelectCommitSegment>(CommitsRowParams {
                session,
                row: row as i32,
            }));
        s.settle(&client, |s| {
            commits_settled(s).is_some_and(|v| v.segment_row == row as i32)
        });
    };
    select(&mut s, last);
    let jump = s
        .commits
        .view()
        .unwrap()
        .documents
        .clone()
        .expect("where its documents are");
    assert_eq!(jump.segment, name);
    assert!(jump.does.is_some(), "{:?}", jump.note);

    // A mark keeps the selection; read again keeps it too.
    s.commits
        .push(client.call::<MarkCommits>(CommitsMarkParams { session, mark: 1 }));
    select(&mut s, 0);
    s.commits
        .push(client.call::<RestoreCommits>(CommitsMarkParams { session, mark: 1 }));
    s.settle(&client, |s| {
        commits_settled(s).is_some_and(|v| v.segment_row == last as i32)
    });
    s.commits
        .push(client.call::<ReadCommitsAgain>(SessionParams { session }));
    s.settle(&client, |s| {
        commits_settled(s).is_some_and(|v| v.segment_row == last as i32)
    });

    // Its documents, the segment pinned (DO-6 from CO-2).
    s.documents.ensure_started(&client, |c| {
        c.call::<StartDocumentsScreen>(StartDocumentsParams { doc_id: None })
    });
    s.settle(&client, |s| documents_settled(s).is_some_and(|v| v.loaded));
    let documents = s.documents.id().unwrap();
    s.documents
        .push(client.call::<ShowDocumentsSegment>(DocumentsSegmentParams {
            session: documents,
            index: jump.index,
            segment: jump.segment.clone(),
        }));
    s.settle(&client, |s| {
        documents_settled(s).is_some_and(|v| v.loaded && v.doc_id == base && v.pinned.is_some())
    });

    // The document's commit, from the documents (CO-3): the opened commit, the segment selected.
    let to = s
        .documents
        .view()
        .unwrap()
        .jumps
        .iter()
        .find(|j| j.kind == DocumentsJumpKind::Commit)
        .cloned()
        .expect("the commit jump");
    assert!(to.does.is_some(), "{:?}", to.unsupported);
    assert_eq!(to.segment.as_deref(), Some(name.as_str()));
    select(&mut s, 0);
    s.commits
        .push(client.call::<ShowCommitsSegment>(CommitsSegmentParams {
            session,
            index: to.index.unwrap(),
            segment: to.segment.unwrap(),
        }));
    s.settle(&client, |s| {
        commits_settled(s)
            .is_some_and(|v| v.commit_row == current as i32 && v.segment_row == last as i32)
    });

    // Without a reader: the commits again, and no documents to show.
    s.open_index(&client, OpenMode::DirectoryOnly);
    s.settle(&client, |s| s.commits.closed() && s.documents.closed());
    s.commits.ensure_started(&client, |c| {
        c.call::<StartCommitsScreen>(StartCommitsParams {})
    });
    s.settle(&client, |s| {
        s.commits.id().is_some_and(|id| id > session) && commits_settled(s).is_some()
    });
    let view = s.commits.view().unwrap();
    assert!(!view.reader_open);
    assert!(view.commit.is_some(), "the commits whole without a reader");
    let jump = view.documents.clone().expect("why there are no documents");
    assert!(jump.does.is_none());
    assert!(crate::words::opt(tr, &jump.note).is_some_and(|n| n.contains("without a reader")));
    s.commits.close(&client);
}

fn check_settled(s: &Screens) -> Option<&CheckView> {
    s.check.view().filter(|v| {
        !s.check.busy()
            && !s.check.closed()
            && v.listing == CheckListing::Loaded
            && v.check != CheckState::Running
    })
}

#[test]
#[ignore = "needs LEIA, a built leia with its runtimes, and a Lucene 9 index"]
fn the_check_runs_on_the_marked_segment_and_its_output_scrolls_without_a_reader() {
    let tr = &crate::words::english();
    let client = Client::spawn(&leia(), || {}).unwrap();
    let mut s = Screens::new(index());
    s.open_index(&client, OpenMode::DirectoryOnly);
    // A narrow window, so that the report is longer than it.
    s.check.ensure_started(&client, |c| {
        c.call::<StartCheckScreen>(StartCheckScreenParams { window: Some(5) })
    });
    s.settle(&client, |s| check_settled(s).is_some());
    let session = s.check.id().unwrap();
    let view = s.check.view().unwrap().clone();
    assert_eq!(view.check, CheckState::Idle);
    assert!(!view.marked);
    let index = &view.indexes[0];
    let segment = index.segments[0].target.name.clone();
    assert!(
        index.target.segments_file.is_some(),
        "{:?}",
        index.target.error
    );

    // Its one segment marked: the index is marked whole, and the check is of the marked.
    s.check.push(client.call::<ToggleCheck>(CheckToggleParams {
        session,
        index: 0,
        segment: Some(segment.clone()),
    }));
    s.check
        .push(client.call::<SetCheckLevel>(CheckLevelParams { session, level: 1 }));
    s.settle(&client, |s| {
        check_settled(s).is_some_and(|v| v.marked && v.level == 1)
    });
    assert_eq!(s.check.view().unwrap().indexes[0].mark, CheckMark::All);

    s.check
        .push(client.call::<RunCheck>(SessionParams { session }));
    s.settle(&client, |s| {
        check_settled(s).is_some_and(|v| v.check != CheckState::Idle)
    });
    let done = s.check.view().unwrap().clone();
    assert_eq!(
        done.check,
        CheckState::Done,
        "{}",
        crate::words::text(tr, &done.status)
    );
    assert_eq!(
        done.tone,
        CheckTone::Ok,
        "{}",
        crate::words::text(tr, &done.status)
    );
    let outcome = done.indexes[0].outcome.as_ref().expect("its outcome");
    // Every segment of the index marked: it is checked whole.
    assert!(
        outcome.only_segments.is_empty(),
        "{:?}",
        outcome.only_segments
    );
    assert!(done.indexes[0].segments[0].outcome.is_some());

    // The output follows its end, a window of lines around the last.
    assert!(done.follow);
    assert!(done.line_count > 11, "{} lines", done.line_count);
    assert_eq!(done.anchor, done.line_count - 1);
    assert_eq!(done.offset, done.anchor - 5);
    assert_eq!(done.lines.len(), 6);
    assert!(done.widest > 0);

    // Scrolled to the top, it stops following, and the window is the top's.
    s.check
        .push(client.call::<ScrollCheckOutput>(CheckScrollParams {
            session,
            top: 0,
            follow: false,
        }));
    s.settle(&client, |s| check_settled(s).is_some_and(|v| !v.follow));
    let top = s.check.view().unwrap().clone();
    assert_eq!((top.anchor, top.offset), (0, 0));
    assert_eq!(top.lines.len(), 6);
    assert!(
        top.lines[0].text.starts_with("Checking"),
        "{}",
        top.lines[0].text
    );

    // A second check, cancelled at once: it stops, or it was done before the cancel came.
    s.check
        .push(client.call::<RunCheck>(SessionParams { session }));
    s.check
        .push(client.call::<CancelCheck>(SessionParams { session }));
    s.settle(&client, |s| {
        check_settled(s).is_some_and(|v| matches!(v.check, CheckState::Stopped | CheckState::Done))
    });
    assert!(
        s.check.view().unwrap().follow,
        "a new check follows its end"
    );
    s.check.close(&client);
}

/// A folder of its own below the temporary folder, empty, for a test to write into.
fn scratch(name: &str) -> PathBuf {
    let dir = std::env::temp_dir().join(format!("leia-egui-{name}-{}", std::process::id()));
    let _ = std::fs::remove_dir_all(&dir);
    std::fs::create_dir_all(&dir).unwrap();
    dir
}

#[test]
#[ignore = "needs LEIA, a built leia with its runtimes, and a Lucene 9 index"]
fn the_export_writes_a_fields_terms_asks_before_overwriting_and_copies_a_document() {
    let tr = &crate::words::english();
    let client = Client::spawn(&leia(), || {}).unwrap();
    let mut s = Screens::new(index());
    s.open_index(&client, OpenMode::Reader);
    s.start_screens(&client);
    s.settle(&client, |s| s.overview.view().is_some());
    let field = s
        .overview
        .view()
        .unwrap()
        .stats
        .fields
        .iter()
        .find(|f| f.terms.is_some())
        .expect("a field with terms")
        .name
        .clone();
    let dir = scratch("export");
    let file = dir.join("terms.txt").to_string_lossy().into_owned();

    let write = |s: &mut Screens, file: &str| {
        let session = s.export.id().unwrap();
        s.export.push(client.call::<WriteExport>(ExportWriteParams {
            session,
            file: file.to_owned(),
        }));
    };
    let start = |s: &mut Screens, field: Option<String>, doc_id: Option<i32>| {
        let start = client.call::<StartExportWindow>(StartExportWindowParams { field, doc_id });
        s.export.start(&client, start);
        s.settle(&client, |s| s.export.id().is_some());
    };
    let ended = |s: &Screens| {
        s.export
            .view()
            .is_some_and(|v| matches!(v.state, ExportWindowState::Done | ExportWindowState::Failed))
    };

    // The terms to a new file.
    start(&mut s, Some(field.clone()), None);
    let view = s.export.view().unwrap();
    assert_eq!(view.state, ExportWindowState::Form);
    assert!(!view.file.is_empty(), "leia proposes a file");
    write(&mut s, &file);
    s.settle(&client, ended);
    let view = s.export.view().unwrap();
    assert_eq!(view.state, ExportWindowState::Done, "{:?}", view.error);
    assert!(
        crate::words::opt(tr, &view.done_text)
            .unwrap()
            .starts_with("Exported ")
    );
    let written = std::fs::read_to_string(&file).unwrap();
    assert_eq!(written.lines().count() as i64, view.terms_written);
    s.export.close(&client);

    // The same terms streamed, as to a GUI on another machine (leia's ADR 0158), and fetched a
    // part at a time into a file here: the bytes written above.
    start(&mut s, Some(field.clone()), None);
    let session = s.export.id().unwrap();
    s.export
        .push(client.call::<StreamExport>(SessionParams { session }));
    s.settle(&client, ended);
    let view = s.export.view().unwrap();
    assert_eq!(view.state, ExportWindowState::Done, "{:?}", view.error);
    assert!(view.written_path.is_none() && view.done_text.is_none());
    let size = u64::try_from(view.streamed_size.expect("bytes to fetch")).unwrap();
    let fetched = dir.join("fetched.txt");
    let mut fetch = Fetch::start(fetched.clone(), session, size);
    let deadline = std::time::Instant::now() + std::time::Duration::from_secs(30);
    while fetch.state == FetchState::Fetching && std::time::Instant::now() < deadline {
        fetch.poll(&client);
        std::thread::sleep(std::time::Duration::from_millis(5));
    }
    assert_eq!(fetch.state, FetchState::Done);
    assert_eq!(std::fs::read(&fetched).unwrap(), written.as_bytes());
    s.export.close(&client);

    // The same file again: the question, then the same file once more overwrites it.
    start(&mut s, Some(field), None);
    write(&mut s, &file);
    s.settle(&client, |s| {
        s.export
            .view()
            .is_some_and(|v| v.state == ExportWindowState::Form && v.error.is_some())
    });
    let view = s.export.view().unwrap();
    assert!(view.overwrite_question, "{:?}", view.error);
    write(&mut s, &file);
    s.settle(&client, ended);
    assert_eq!(s.export.view().unwrap().state, ExportWindowState::Done);
    s.export.close(&client);

    // A document's JSON to the clipboard.
    start(&mut s, None, Some(0));
    let session = s.export.id().unwrap();
    s.export
        .push(client.call::<CopyExport>(SessionParams { session }));
    s.settle(&client, ended);
    let view = s.export.view().unwrap();
    assert_eq!(view.state, ExportWindowState::Done, "{:?}", view.error);
    let json: serde_json::Value =
        serde_json::from_str(view.copy.as_deref().expect("the JSON")).unwrap();
    assert_eq!(json["format"], "leia-document");
    assert_eq!(json["docId"], 0);
    s.export.close(&client);
    let _ = std::fs::remove_dir_all(dir);
}

#[test]
#[ignore = "needs LEIA, a built leia with its runtimes, and a Lucene 9 index"]
fn the_convert_window_plans_and_writes_a_copy_that_opens() {
    let tr = &crate::words::english();
    let client = Client::spawn(&leia(), || {}).unwrap();
    let mut s = Screens::new(index());
    s.open_index(&client, OpenMode::Reader);
    let start = client.call::<StartConvertWindow>(StartConvertWindowParams {});
    s.convert.start(&client, start);
    s.settle(&client, |s| {
        s.convert
            .view()
            .is_some_and(|v| v.state != ConvertWindowState::Loading && !v.busy)
    });
    let view = s.convert.view().unwrap();
    assert_eq!(view.state, ConvertWindowState::Form, "{:?}", view.error);
    assert!(
        view.targets.iter().any(|t| t.runtime == "lucene10"),
        "{:?}",
        view.targets
    );
    assert!(view.plan.is_some() && view.startable, "{:?}", view.error);
    assert!(!view.folder.is_empty(), "leia proposes a folder");

    // A folder that isn't empty is refused, about that folder.
    let dir = scratch("convert");
    std::fs::write(dir.join("keep"), "").unwrap();
    let write = |s: &mut Screens, folder: &str| {
        let session = s.convert.id().unwrap();
        s.convert
            .push(client.call::<WriteConvertCopy>(ConvertWriteParams {
                session,
                folder: folder.to_owned(),
            }));
    };
    let full = dir.to_string_lossy().into_owned();
    write(&mut s, &full);
    s.settle(&client, |s| {
        s.convert.view().is_some_and(|v| {
            v.state == ConvertWindowState::Form && !v.busy && v.start_error.is_some()
        })
    });
    assert_eq!(s.convert.view().unwrap().folder, full);

    // A new folder: the copy is written, and it opens.
    let copy = dir.join("copy").to_string_lossy().into_owned();
    write(&mut s, &copy);
    s.settle(&client, |s| {
        s.convert.view().is_some_and(|v| {
            matches!(
                v.state,
                ConvertWindowState::Done | ConvertWindowState::Failed | ConvertWindowState::Stopped
            )
        })
    });
    let view = s.convert.view().unwrap();
    assert_eq!(view.state, ConvertWindowState::Done, "{:?}", view.error);
    let path = view.result.as_ref().expect("where it is").path.clone();
    assert!(
        crate::words::opt(tr, &view.written_text)
            .unwrap()
            .starts_with("Wrote ")
    );
    s.convert.close(&client);

    s.path = path;
    s.open_index(&client, OpenMode::Reader);
    let _ = std::fs::remove_dir_all(dir);
}

struct Screens {
    path: String,
    open: Session<OpenView>,
    overview: Session<OverviewView>,
    commits: Session<CommitsView>,
    check: Session<CheckView>,
    terms: Session<TermsView>,
    documents: Session<DocumentsView>,
    search: Session<SearchView>,
    analysis: Session<AnalysisView>,
    export: Session<ExportView>,
    convert: Session<ConvertView>,
}

impl Screens {
    fn new(path: String) -> Self {
        Self {
            path,
            open: Session::default(),
            overview: Session::default(),
            commits: Session::default(),
            check: Session::default(),
            terms: Session::default(),
            documents: Session::default(),
            search: Session::default(),
            analysis: Session::default(),
            export: Session::default(),
            convert: Session::default(),
        }
    }

    /// Takes the answers and notifications, a frame at a time, until `done` holds.
    fn settle(&mut self, client: &Client, done: impl Fn(&Self) -> bool) {
        let deadline = Instant::now() + WAIT;
        loop {
            let changes = client.notifications();
            self.open.update(client, &changes);
            self.overview.update(client, &changes);
            self.commits.update(client, &changes);
            self.check.update(client, &changes);
            self.terms.update(client, &changes);
            self.documents.update(client, &changes);
            self.search.update(client, &changes);
            self.analysis.update(client, &changes);
            self.export.update(client, &changes);
            self.convert.update(client, &changes);
            if let Some(error) = self
                .open
                .error
                .as_ref()
                .or(self.terms.error.as_ref())
                .or(self.documents.error.as_ref())
                .or(self.search.error.as_ref())
                .or(self.analysis.error.as_ref())
                .or(self.check.error.as_ref())
                .or(self.export.error.as_ref())
                .or(self.convert.error.as_ref())
            {
                panic!("{error}");
            }
            if done(self) {
                return;
            }
            assert!(
                Instant::now() < deadline,
                "the sessions didn't settle: open {:?}, overview {:?} closed {}, commits {:?} \
                 closed {}, terms {}",
                self.open.view().map(|v| v.state),
                self.overview.id(),
                self.overview.closed(),
                self.commits.id(),
                self.commits.closed(),
                self.terms.view().map_or_else(String::new, |v| format!(
                    "focus {:?} loading {} waiting {} rows {} terms {:?} postings {:?} tree {:?} \
                     graph {:?} note {:?}",
                    v.focus,
                    v.loading,
                    v.waiting,
                    v.rows.len(),
                    v.terms
                        .as_ref()
                        .map(|t| (t.field.clone(), t.entries.len(), t.error.clone())),
                    v.postings
                        .as_ref()
                        .map(|p| (p.term.value.clone(), p.postings.len())),
                    v.point_tree
                        .as_ref()
                        .map(|t| (t.rows.len(), t.error.clone())),
                    v.graph
                        .as_ref()
                        .map(|g| (g.rows.len(), g.walk.clone(), g.error.clone())),
                    v.note
                ))
            );
            std::thread::sleep(Duration::from_millis(20));
        }
    }

    /// Opens the index through a new open window, as the GUI does.
    fn open_index(&mut self, client: &Client, mode: OpenMode) {
        let start = client.call::<StartOpenWindow>(StartOpenWindowParams {
            mode: Some(mode),
            path: Some(self.path.clone()),
        });
        self.open.start(client, start);
        self.settle(client, |s| s.open.id().is_some());
        let session = self.open.id().unwrap();
        self.open.push(client.call::<OpenIndexPath>(OpenPathParams {
            session,
            path: self.path.clone(),
        }));
        // The open's answer says Opening; the view of its end comes through `sessionChanged`.
        self.settle(client, |s| {
            s.open.view().is_some_and(|v| {
                !matches!(v.state, OpenWindowState::Opening | OpenWindowState::Form)
            })
        });
        let view = self.open.view().unwrap();
        assert_eq!(view.state, OpenWindowState::Opened, "{:?}", view.error);
    }

    fn start_screens(&mut self, client: &Client) {
        self.overview.ensure_started(client, |c| {
            c.call::<StartOverview>(StartOverviewParams { top_n: None })
        });
        self.commits.ensure_started(client, |c| {
            c.call::<StartCommitsScreen>(StartCommitsParams {})
        });
    }
}

fn until(
    client: &Client,
    session: i64,
    mut view: crate::protocol::OpenView,
    done: impl Fn(&crate::protocol::OpenView) -> bool,
) -> crate::protocol::OpenView {
    let deadline = Instant::now() + WAIT;
    while !done(&view) {
        assert!(Instant::now() < deadline, "the open window didn't settle");
        std::thread::sleep(Duration::from_millis(50));
        view = client
            .call::<crate::methods::GetOpenWindow>(SessionParams { session })
            .wait(WAIT)
            .unwrap();
    }
    view
}

fn poll_runtimes(
    client: &Client,
    session: i64,
    done: impl Fn(&crate::protocol::RuntimesView) -> bool,
) -> crate::protocol::RuntimesView {
    let deadline = Instant::now() + Duration::from_secs(300);
    loop {
        let view = client
            .call::<GetRuntimesWindow>(SessionParams { session })
            .wait(WAIT)
            .unwrap();
        if done(&view) {
            return view;
        }
        assert!(
            Instant::now() < deadline,
            "the runtimes window stayed {:?}",
            view.state
        );
        std::thread::sleep(Duration::from_millis(100));
    }
}

#[test]
#[ignore = "needs LEIA, a built leia"]
fn the_log_follows_records_sets_the_level_and_copies_them_once() {
    use crate::{
        methods::{CopyLog, GetLogWindow, ScrollLog, SetLogLevel, StartLogWindow},
        protocol::{LogLevel, LogLevelParams, LogScrollParams, StartLogWindowParams},
    };
    let client = Client::spawn(&leia(), || {}).unwrap();
    let view = client
        .call::<StartLogWindow>(StartLogWindowParams { window: Some(50) })
        .wait(WAIT)
        .unwrap();
    let session = view.session;
    assert!(view.line_count > 0, "leia logged its start");
    assert!(view.follow);

    let view = client
        .call::<SetLogLevel>(LogLevelParams {
            session,
            level: LogLevel::Fine,
        })
        .wait(WAIT)
        .unwrap();
    assert_eq!((view.level, view.logged), (LogLevel::Fine, LogLevel::Fine));
    let before = view.line_count;
    // At FINE, each call of leia's is a record; the log window's own aren't.
    client.call::<Version>(VersionParams {}).wait(WAIT).unwrap();
    let deadline = Instant::now() + WAIT;
    let view = loop {
        let view = client
            .call::<GetLogWindow>(SessionParams { session })
            .wait(WAIT)
            .unwrap();
        if view.line_count > before {
            break view;
        }
        assert!(Instant::now() < deadline, "no new record came");
        std::thread::sleep(Duration::from_millis(50));
    };
    assert!(
        view.lines
            .iter()
            .any(|l| l.level == LogLevel::Fine && l.text.contains("version")),
        "the call to version is a record"
    );

    let view = client
        .call::<ScrollLog>(LogScrollParams {
            session,
            top: 0,
            follow: false,
        })
        .wait(WAIT)
        .unwrap();
    assert!(!view.follow);
    assert_eq!(view.offset, 0);

    let view = client
        .call::<CopyLog>(SessionParams { session })
        .wait(WAIT)
        .unwrap();
    let copy = view.copy.expect("the copy");
    assert!(copy.records > 0);
    assert!(copy.text.contains("leia started"));
    let view = client
        .call::<GetLogWindow>(SessionParams { session })
        .wait(WAIT)
        .unwrap();
    assert!(view.copy.is_none(), "a copy is in one view");
    client
        .call::<SetLogLevel>(LogLevelParams {
            session,
            level: LogLevel::Info,
        })
        .wait(WAIT)
        .unwrap();
    client
        .call::<CloseSession>(SessionParams { session })
        .wait(WAIT)
        .unwrap();
}

#[test]
#[ignore = "needs LEIA, a built leia with its runtimes, and a Lucene 9 index"]
fn jars_add_and_list_and_the_index_reopens_unchanged_and_closes() {
    use crate::{
        methods::{AddJars, GetJars, ReopenIndex},
        protocol::{AddJarsParams, GetJarsParams, ReopenIndexParams},
    };
    let client = Client::spawn(&leia(), || {}).unwrap();
    let before = client
        .call::<GetJars>(GetJarsParams {})
        .wait(WAIT)
        .unwrap()
        .jars;
    let missing = client
        .call::<AddJars>(AddJarsParams {
            paths: vec!["/nonexistent-leia-egui/x.jar".into()],
        })
        .wait(WAIT)
        .unwrap_err();
    assert_eq!(missing.error, Some(ErrorCode::InvalidJar));

    // A jar of Lucene's analysis modules, which `./gradlew :leia-server:analysisModules` writes.
    let stempel = PathBuf::from(concat!(
        env!("CARGO_MANIFEST_DIR"),
        "/../leia-server/build/analysis-modules/stempel"
    ));
    if stempel.is_dir() {
        let folder = stempel
            .canonicalize()
            .unwrap()
            .to_string_lossy()
            .into_owned();
        let added = client
            .call::<AddJars>(AddJarsParams {
                paths: vec![folder.clone()],
            })
            .wait(WAIT)
            .unwrap();
        assert_eq!(added.jars.len(), 1);
        assert!(!added.added.token_filters.is_empty());
        let again = client
            .call::<AddJars>(AddJarsParams {
                paths: vec![folder],
            })
            .wait(WAIT)
            .unwrap();
        assert!(again.jars.is_empty());
        assert_eq!(again.already_loaded, added.jars);
        let after = client
            .call::<GetJars>(GetJarsParams {})
            .wait(WAIT)
            .unwrap()
            .jars;
        assert_eq!(after.len(), before.len() + 1);
        assert_eq!(after.last(), added.jars.first());
    }

    let mut s = Screens::new(index());
    s.open_index(&client, OpenMode::Reader);
    s.start_screens(&client);
    s.settle(&client, |s| s.commits.id().is_some());
    let reopened = client
        .call::<ReopenIndex>(ReopenIndexParams {})
        .wait(WAIT)
        .unwrap();
    assert!(!reopened.changed, "nothing wrote to the test index");
    assert!(reopened.features.contains(&Feature::Reopen));

    let closed = client
        .call::<CloseIndex>(CloseIndexParams {})
        .wait(WAIT)
        .unwrap();
    assert_eq!(closed.path.as_deref(), Some(index().as_str()));
    s.settle(&client, |s| s.commits.closed());
    let none = client
        .call::<ReopenIndex>(ReopenIndexParams {})
        .wait(WAIT)
        .unwrap_err();
    assert_eq!(none.error, Some(ErrorCode::NoIndexOpen));
}

/// What a fake ssh does (ADR 0157): it asks through `$SSH_ASKPASS` as OpenSSH does, the host's key
/// to trust and a password, and only with the answers it wants runs the command, the last
/// argument, as a host's shell would.
#[cfg(unix)]
const FAKE_SSH: &str = r#"#!/bin/sh
answer=$("$SSH_ASKPASS" "The authenticity of host 'fake-host (127.0.0.1)' can't be established.
ED25519 key fingerprint is SHA256:3dpVNkFp0hBRfSvvL5HuUUprIMsY7jZFfKVKiq0vLIM.
Are you sure you want to continue connecting (yes/no/[fingerprint])? ")
[ "$answer" = yes ] || { echo "Host key verification failed." >&2; exit 255; }
echo "Warning: Permanently added 'fake-host' (ED25519) to the list of known hosts." >&2
password=$("$SSH_ASKPASS" "ana@fake-host's password: ")
[ "$password" = s3cret ] || { echo "ana@fake-host: Permission denied (password)." >&2; exit 255; }
for command; do :; done
exec sh -c "$command"
"#;

#[cfg(unix)]
#[test]
#[ignore = "needs LEIA, a built leia, and a built leia-gui (cargo build)"]
fn a_remote_leia_answers_once_ssh_s_questions_are() {
    use std::os::unix::fs::PermissionsExt;

    use crate::remote::{
        askpass::Kind, connector::Connector, endpoint::RemoteTarget, log::ConnectionLog,
    };

    let dir = std::env::temp_dir().join(format!("leia-egui-fake-ssh-{}", std::process::id()));
    std::fs::create_dir_all(&dir).unwrap();
    let ssh = dir.join("ssh");
    std::fs::write(&ssh, FAKE_SSH).unwrap();
    std::fs::set_permissions(&ssh, std::fs::Permissions::from_mode(0o755)).unwrap();
    // leia-gui itself, as ssh's helper: the test's own binary can't be one.
    let gui = built_gui();

    let log = ConnectionLog::default();
    let mut connector = Connector::new(log.clone(), ssh);
    connector.askpass = gui.into();
    let leia = leia().display().to_string();
    connector.connect(RemoteTarget::new("ana@fake-host", &leia, false), || {});
    let deadline = Instant::now() + WAIT;
    let connection = loop {
        assert!(Instant::now() < deadline, "no connection in time");
        if let Some(connection) = connector.poll() {
            break connection;
        }
        if let Some(failed) = &connector.failed {
            panic!("the connection failed: {failed:?}");
        }
        for prompt in connector.prompts.clone() {
            let answer = match prompt.kind {
                Kind::HostKey => "yes",
                Kind::Secret => "s3cret",
                other => panic!("an unexpected question: {other:?}"),
            };
            connector.answer(prompt.id, Some(answer));
        }
        std::thread::sleep(Duration::from_millis(20));
    };
    assert!(!connection.version.version.is_empty());
    assert_eq!(connection.target.destination, "ana@fake-host");
    let records: Vec<String> = log
        .records(crate::protocol::LogLevel::Finest)
        .into_iter()
        .map(|r| r.text)
        .collect();
    let has = |what: &str| records.iter().any(|r| r.contains(what));
    assert!(
        has("ssh asked to trust the host's key: trusted"),
        "{records:#?}"
    );
    assert!(has("ssh asked for a password or passphrase: answered"));
    assert!(
        has("Permanently added 'fake-host'"),
        "ssh's stderr is logged"
    );
    assert!(has("connected to ana@fake-host"));
    assert!(!has("s3cret"), "no secret is logged");
    drop(connection);
    std::fs::remove_dir_all(&dir).ok();
}

#[cfg(unix)]
#[test]
#[ignore = "needs a built leia-gui (cargo build)"]
fn a_host_s_key_not_trusted_fails_with_ssh_s_lines() {
    use std::os::unix::fs::PermissionsExt;

    use crate::remote::{
        connector::{Connector, Reason},
        endpoint::RemoteTarget,
        log::ConnectionLog,
    };

    let dir = std::env::temp_dir().join(format!("leia-egui-fake-ssh-no-{}", std::process::id()));
    std::fs::create_dir_all(&dir).unwrap();
    let ssh = dir.join("ssh");
    std::fs::write(&ssh, FAKE_SSH).unwrap();
    std::fs::set_permissions(&ssh, std::fs::Permissions::from_mode(0o755)).unwrap();
    let gui = built_gui();
    let mut connector = Connector::new(ConnectionLog::default(), ssh);
    connector.askpass = gui.into();
    connector.connect(RemoteTarget::new("ana@fake-host", "leia", false), || {});
    let deadline = Instant::now() + WAIT;
    while connector.failed.is_none() {
        assert!(Instant::now() < deadline, "no failure in time");
        assert!(connector.poll().is_none(), "connected without trust");
        for prompt in connector.prompts.clone() {
            connector.answer(prompt.id, None);
        }
        std::thread::sleep(Duration::from_millis(20));
    }
    let failed = connector.failed.clone().unwrap();
    assert_eq!(failed.reason, Reason::HostKeyRefused, "{failed:?}");
    assert_eq!(failed.lines, ["Host key verification failed."]);
    std::fs::remove_dir_all(&dir).ok();
}

#[test]
#[ignore = "needs LEIA, a built leia"]
fn the_update_check_is_asked_once_and_saved_without_a_request() {
    use crate::methods::{GetUpdateCheck, SetUpdateCheck};
    use crate::protocol::{GetUpdateCheckParams, SetUpdateCheckParams, UpdateCheckChoice};

    // A home of its own, as for the languages, and no URL to ask: no request leaves (ADR 0171).
    let home = std::env::temp_dir().join(format!("leia-egui-updates-{}", std::process::id()));
    let config = home.join("config");
    let none = home.join("none");
    std::fs::create_dir_all(&config).unwrap();
    let options = format!("-Duser.home={} -Dleia.update.url=", home.display());
    let client = Client::spawn_with(
        &leia(),
        &[
            ("LEIA_OPTS", options.as_str()),
            ("HOME", home.to_str().unwrap()),
            ("XDG_CONFIG_HOME", config.to_str().unwrap()),
            ("XDG_CONFIG_DIRS", none.to_str().unwrap()),
        ],
        || {},
    )
    .unwrap();

    let unset = client
        .call::<GetUpdateCheck>(GetUpdateCheckParams {})
        .wait(WAIT)
        .unwrap();
    assert_eq!(unset.choice, UpdateCheckChoice::Unset);
    assert!(unset.can_save);
    assert!(unset.newer.is_none());

    let on = client
        .call::<SetUpdateCheck>(SetUpdateCheckParams { enabled: true })
        .wait(WAIT)
        .unwrap();
    assert_eq!(on.choice, UpdateCheckChoice::On);
    assert_eq!(
        std::fs::read_to_string(config.join("leia/update-check")).unwrap(),
        "yes\n"
    );
    assert!(client.updates_found().is_empty());
    drop(client);
    let _ = std::fs::remove_dir_all(&home);
}
