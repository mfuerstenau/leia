# ADR 0171 — A check for updates at start

- **Status:** Accepted
- **Date:** 2026-12-17
- **Builds on:** ADR 0137 (the client's methods), ADR 0140 (the client's notifications), ADR 0155 §9 (a choice kept in the config folder, which both frontends share)

## Context

leia has no way to tell its user that a newer release is out. A user finds out only by looking at GitHub. A check at start helps, but it is a request to the internet from a tool that otherwise reaches it only for the runtimes' download, and only when asked. So it must be the user's choice, made once, and it must never get in the way. A failed check, which is common behind a proxy or without a network, must not show.

## Decision

1. **Opt-in, asked once.** `update-check` in a config folder holds `yes` or `no`, kept as `language` is: read from the first config folder that holds one, the system's included, so that an administrator can set a default, and written to the user's. While none is chosen, the TUI and the GUI ask once at start, each in a small window. Either answer is saved and not asked again. Esc, or the GUI dialog's close, saves nothing, so the next start asks again. Without a user config folder to save in, nothing is asked. The TUI's `U` on the start screen and the GUI's Settings popup (the title bar's popup of the theme and the language, called Appearance before) switch it later. The two frontends share the choice.
2. **The client checks, once per run.** `…client.update`: `UpdateSetting` is the file, and `UpdateCheck` is the request. `Updates` runs the request at most once per run, on a virtual thread of its own, after `version` named the version that runs. It runs when the backend starts if the choice is `yes`, or when `setUpdateCheck(true)` turns it on. The client's `AppBackend` has it for the TUI and `--rpc`. MCP mode, `--convert` and `--download-runtimes` never check.
3. **One request, nothing but the version.** A GET of `https://api.github.com/repos/mfuerstenau/leia/releases/latest`, which leaves out drafts and pre-releases. It sends `User-Agent: leia/<version>` and `Accept: application/vnd.github+json`, through the JVM's proxy selector, with a timeout of 10 s for the connection and 10 s for the answer, and no retry.
   - The release is its `tag_name`'s first version, such as `1.2.2` of `release/v1.2.2`, and its `html_url`, which must be `http(s)`.
   - Versions compare part by part as numbers, a missing part being 0, and a suffix such as `-SNAPSHOT` is ignored. So a development build of 1.3.0 sees nothing newer in 1.2.2, and a build without a version checks nothing.
   - `-Dleia.update.url=<url>` asks another URL, for tests and for a mirror of the API. An empty one turns the check off, whatever the file says.
4. **No error shows, every outcome is logged.** Each check logs one INFO line in `leia.log`: a newer release with its URL, up to date with the latest release's version, or failed with why (no network, a timeout, an HTTP status other than 200, an answer that is no release). A check that doesn't run says why too: the choice isn't yes, `-Dleia.update.url` is empty, or the version is none. A failure finds nothing and shows nowhere else; its stack trace is at FINE.
5. **The methods.** `getUpdateCheck` and `setUpdateCheck` answer an `UpdateCheckResult`:
   - the choice, `UNSET`, `ON` or `OFF`;
   - whether a choice can be saved;
   - the newer release found, an `UpdateInfo` of version and URL.

   The notification `updateFound` carries it once per run, when the check finds it. A frontend that listens only later still gets it once.
6. **Quiet indication.**
   - The TUI shows `↑ leia <version>` at the right of the tab line, in the `secondary` slot, after the notice or the index's marker. On the start screen it shows a line with the URL. The About tab names the choice and the release.
   - The GUI shows a compact badge, `leia <version>`, in the title bar's right group, before the remote badge. Its tooltip names the URL and its click opens the release page in the browser. About names the choice and the release.

   Neither shows a toast, a notice or a dialog for a release found.
7. **Remote mode.** The GUI asks the leia it talks to, so the host's leia checks, over the host's network, with the host's choice (ADR 0157).

## Consequences

- A user who answers no is never asked again, and leia makes no request.
- The tests never reach GitHub: `Updates.none()` is the default of `AppBackend.Services`, `UpdateCheckTest` and `UpdateHandlerTest` serve a release from a local `HttpServer`, and the GUI's wire tests start leia with `-Dleia.update.url=`.
- A GitHub API rate limit (60 requests an hour per address without a token) is far above one request per start; when hit, the check fails quietly like any other failure.
