# ADR 0138 — `leia --rpc`: leia's methods on stdin and stdout

- **Status:** Accepted
- **Date:** 2026-11-30
- **Amends:** AGENTS.md, the TUI CLI contract (`--rpc`); ADR 0136 §4 (`leia-rpc` is a frontend), ADR 0137 §2 (a client's method waits for the server's calls before it), ADR 0137 §5 (`leia-app` builds an `AppBackend` for `--rpc`)

## Context

ADR 0136 layers the modules so that a second GUI, such as egui in Rust in a repository of its own, needs no logic of its own beyond drawing, input and view state, and talks to leia over `leia --rpc`. ADR 0137 made the client's services methods too (`AppMethods`), behind `AppBackend`, which hands every other method to the server's `Backend`. What is missing is the wire: a process that a frontend in another language starts, and that answers every method of `Methods` and `AppMethods` with its records.

MCP mode (ADR 0100) already speaks JSON-RPC 2.0 on stdio, but its messages are MCP's (`initialize`, `tools/call`) and its tools are made for agents, a few with their own records. A frontend needs the methods themselves, one request per method, with the protocol's records unchanged.

## Decision

1. **A frontend module, `leia-rpc`,** in the frontend layer (`LAYERS`), on `leia-client` alone, with Jackson 3 for the JSON. `RpcServer` serves any `Backend`. `leia-app` hands it an `AppBackend` over the `LeiaBackend` it starts, with the history that the TUI keeps (`History.of(platform)`) and the runtimes' install that the window of `D` has, so that both frontends share them.
2. **The framing:**
   - Newline-delimited JSON-RPC 2.0, in UTF-8, one message per line.
   - A request has `"jsonrpc": "2.0"`, a string `method` and an `id` that is a string or an integer. The `method` is the name of an `RpcMethod` of `Methods` or `AppMethods`, such as `openIndex` or `getHistory`.
   - A batch, an array, is refused (`-32600`).
   - A notification, a request without an `id`, isn't run, since every method has a result that it couldn't get; it is logged.
   - There is no handshake: a client starts with `version`. What the methods are is Stage 3.3's schema.
3. **The binding:**
   - `params` is the method's params record as a JSON object, and the result is its result record. A missing `params`, or `null`, is `{}`.
   - A property is named as its record component. An enum is the name of its constant.
   - A component that is `Optional`, `OptionalInt`, `OptionalLong` or `OptionalDouble` may be left out or be `null`, and an empty one is left out of a result. Every other component is required (hard rule 3). A required component that is missing or `null` fails with `-32602`, whose message names their paths, such as `Missing params: numbers[1].encoding`, before Jackson binds anything: Jackson would take one as `null` or `0`.
   - An unknown property, `null` for a primitive, or a wrong type fails with `-32602` as well.
   - A record with convenience constructors binds through its canonical one.
   - A float or double that isn't finite is the string `"NaN"`, `"Infinity"` or `"-Infinity"`, as Jackson writes it, and reads back.
4. **The errors:**
   - JSON-RPC's own codes cover what isn't a call of a method that leia has: `-32700` for a line that isn't JSON (with `id` `null`), `-32600` for one that isn't a request, `-32601` for an unknown method, and `-32602` for bad params.
   - An `RpcException` is answered with `ErrorCode.code()` as `code`, its message, and the code's name as `data.error`, such as `{"code": -32004, "message": "No index is open", "data": {"error": "NO_INDEX_OPEN"}}`. leia's codes count down from `-32000`, in the range JSON-RPC leaves to a server.
   - Any other failure is `-32603`, `INTERNAL_ERROR`, and goes into the log.
5. **The order:**
   - The reading thread binds a request and hands it to the backend at once. `Backend.call` never blocks: the server runs its calls in order on its thread, and `AppBackend` the client's on `leia-client`. A request is answered when its future completes, so answers may come in another order than the requests, matched by their `id`.
   - A client's method waits for the server's calls made before it through the same `AppBackend`, so that a `startDocumentExport` sent right after an `openIndex`, without waiting for its answer, finds the index open. `AppBackend` keeps the last server call, after it has taken the reply, and the client's thread waits for it before it runs the next method. The server never waits for the client, so this can't deadlock. A server's method doesn't wait for the client's: none depends on what the client keeps.
   - The thread `leia-rpc-out` turns the results into JSON and writes them, so neither of the two threads waits for stdout.
   - An `id` that is still in flight is refused (`-32600`). It is free again once its answer is out.
   - A request can't be cancelled. A job can, with `cancelJob` (ADR 0005, ADR 0137 §3).
6. **Nothing is pushed.** leia sends answers only, no notifications: a frontend polls a job's `get<Op>`, as the TUI does (`PollCadence`). Events pushed to a frontend are for Stage 3.5, the screen models on the wire. *Amended by ADR 0140: the screen sessions' `sessionChanged` is a JSON-RPC notification, without an `id`, written on `leia-rpc-out` in order with the answers; a frontend fetches the view it announces. A job's progress is still polled.*
7. **The command line:**
   - `--rpc` goes with `--jar`, `--server` and `--no-default-jars`. It goes neither with an `INDEX_PATH` nor with `--directory`, `--mcp`, `--convert`, `--download-runtimes`, `--runtime`, `--download-url`, `--theme` or `--no-reader` (exit 2).
   - Without an `INDEX_PATH`, the client opens an index with `openIndex` and gets its `OpenIndexResult`, which it needs anyway. `AppBackend` learns of the open index only through that reply, and the document export needs it.
   - `openIndex` carries its own `directoryImpl`, so `--directory` would have nothing to set.
   - stdout carries protocol messages only. `System.out` and `System.err` go into `leia.log` from the start, as in MCP mode (hard rule 4).
   - A backend that can't start is reported on stderr, with exit status 1.
   - At the end of stdin, leia waits up to a minute for the answers in flight, then closes `AppBackend`, which stops the client's jobs, and the backend, which stops the server's and closes the index. It exits with 0.

## Alternatives considered

- **MCP mode with a tool per method.** Rejected: MCP wraps every result in its content, and its tools are described for agents. A frontend wants the records as they are, with their types.
- **Positional params and batches.** Rejected: the records have names, and batches gain nothing for one client on a pipe.
- **Answers in the order of the requests.** Rejected: a slow client's method, such as `planRuntimes` hashing the jars, would hold back the server's answers.
- **`INDEX_PATH` opened at the start, as in MCP mode.** Rejected: the client wouldn't get the `OpenIndexResult`, and the export would have no index to go by.
- **A pool of workers, as in MCP mode.** Not needed: MCP's tools block on their calls, and `Backend.call` doesn't.

## Consequences

- A frontend in any language starts `leia --rpc` and gets what the Java TUI gets from `leia-client`, except the screen models (Stage 3.5).
- Stage 3.3's schema describes this binding, and Stage 3.4's contract tests pin it. Until then, `EveryMethodBindsTest` checks that every method's params bind from their required components and write back to the same JSON.
- The TUI and a frontend over `--rpc` may write the same history file. `History` writes it whole through a temporary file, so the last write wins.
