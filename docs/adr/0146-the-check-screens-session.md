# ADR 0146 — The check screen's session: its output as a window the frontend scrolls

- **Status:** Accepted
- **Date:** 2026-12-02
- **Amends:** ADR 0140 (§2: a session started when its screen is first shown), ADR 0141 (§1 and its rejected alternative: a list without a selection scrolls by an operation)

## Context

The check screen is the seventh screen to become a screen session (ADR 0140), after the commits screen (ADR 0145). Its model, `CheckModel`, holds:
- the indexes of the open path, each with the segments of its latest commit (`getCheckTargets`, ADR 0093);
- which indexes and segments are marked, to check those alone;
- the level and the threads of the next check (ADR 0022, ADR 0093);
- the check, as a job (`startCheckIndex`, `getCheckIndex`), with its output as it arrives and its outcome joined to what is listed.

Like the commits screen, it works without a reader (ADR 0021). Unlike the screens before it, it has a list without a selection: Lucene's `CheckIndex` report. It runs to thousands of lines on a big index, and grows while a check runs, every 100 ms poll adding some.

## Decision

1. **The session.** `CheckSession` in `…client.check` holds a `CheckModel`, lists the targets, starts the check and polls it on the client's thread at `PollCadence`'s pace. Its view is `CheckView` in `…protocol.app.check`, which `CheckViews` makes. It has ten methods: `startCheckScreen`, `getCheckScreen`, and an operation per thing the screen does: `toggleCheck`, `toggleCheckAll`, `setCheckLevel`, `setCheckThreads`, `runCheck`, `cancelCheck`, `listCheckTargetsAgain` and `scrollCheckOutput`. None clashes with the server's `getCheckTargets`, `startCheckIndex` and `getCheckIndex`, which stay for frontends that want them, such as MCP's `check_index`.
2. **It needs an index, not a reader,** as the commits screen's does (ADR 0145 §2). It ends with the index. On a reopen, the server has already cancelled the check; the session says it stopped, and lists the targets again at once. Closing the session cancels its check.
3. **It starts when its screen is first shown,** not with each index (amends ADR 0140 §2 as ADR 0145 practised it). Nothing jumps into the check screen, so no other screen needs it started. The start lists the targets, as the first showing did before.
4. **What the view carries, whole.**
   - The indexes, each with its name below the opened path, its target, its mark (`NONE`, `SOME`, `ALL`), its outcome and the problems worded, and its segments, each with its target, whether it is marked and its outcome. They are bounded by the index's structure (ADR 0141 §3).
   - What a check found of indexes not listed, worded.
   - The check's state as an enum (`IDLE`, `RUNNING`, `DONE`, `FAILED`, `STOPPED`), with its status line and its tone (`PLAIN`, `OK`, `BAD`).
   - The levels with their names and the thread counts to choose from, each empty without its feature. A frontend cycles through them and sends the value chosen: the operations are absolute.
5. **The cursor is the frontend's.** The marks are toggled by an index's position and a segment's name, so the session keeps no cursor, and moving it costs no call.
6. **The output is a window around an anchor, moved by `scrollCheckOutput(top, follow)`** (amends ADR 0141). The view carries:
   - `lineCount`, and `widest`, the widest line in code points, for a sideways scroll;
   - `follow` and `anchor`: following, the anchor is the last line; otherwise it is the frontend's top line;
   - `offset` and the lines from `max(0, anchor − window)` to `min(lineCount, anchor + window + 1)`, as shown (tabs as spaces, control characters dropped), each with its tone (`PLAIN`, `WARNING`, `ERROR`).

   `window` comes with the start, from 1 to 1000, by default 100. `runCheck` starts the output anew, following.
7. **Out of range is `INVALID_PARAMS`, without the feature `NOT_SUPPORTED`:** a level, a thread count, an index position. A segment the index doesn't list toggles nothing. While a check runs, the marks, the level and the threads stay as they are, as the TUI kept them.

## Alternatives considered

- **Every line in each view.** Rejected: while a check runs, each poll would make a frontend fetch the whole output again, up to a few hundred KB of JSON ten times a second over `--rpc`.
- **A stateless read of lines,** `getCheckOutput(session, from, count)`, with only the count in the view. This keeps the scroll wholly the frontend's, as ADR 0141 wants. Rejected: every change takes two calls, and each frontend needs a cache of lines and a rule for what to fetch. ADR 0141 rejected scroll operations for lists with a selection, because a window around the selection covers the scroll. The output has no selection, so its top line stands in for one.
- **The cursor in the session,** as the commits screen's selection is. Rejected: nothing but the marks depends on it, and every arrow key would be a call.
- **Starting the session with each index,** as the commits screen's. Rejected: it lists the targets on every open, for a screen seldom shown.

## Consequences

- A frontend over `--rpc` gets the check screen without a model of its own, also for an index opened without a reader.
- The golden copy of the schema grows by ten methods and their records.
- The TUI's check screen draws a `CheckView`. Its requests, its polls in `App` and `Session`, and the actions to start, poll and cancel a check are gone. Each scroll of the output waits for its answer, as the terms screen's keys do.
