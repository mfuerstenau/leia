# ADR 0139 — The schema of leia's methods

- **Status:** Accepted
- **Date:** 2026-11-30
- **Amends:** ADR 0138 §2 (`rpc.discover` describes the methods)

## Context

`leia --rpc` (ADR 0138) serves every method of `Methods` and `AppMethods` with the protocol's records as JSON. A frontend in another language, such as `leia-egui` in Rust (Stage 4), needs those records as types of its own, and generating them by hand from the Java would drift. It needs a description that a machine reads, of the methods and of exactly the binding that `Wire` does, and a guarantee that the records keep to it.

## Decision

1. **An OpenRPC 1.3 document,** the standard description of a JSON-RPC API. `RpcSchema` in `leia-rpc` generates it by reflection from `Methods.ALL` and `AppMethods.ALL`:
   - `info` has `title` `leia` and leia's `version`;
   - `methods[]` lists every method in the order of the two lists. Each has `paramStructure: "by-name"` and a param per component of its params record, with `required` exactly when the component isn't `Optional*`. The `result` names the result record.
   - Two extensions: `x-leia-params`, the params record as one type, for a generator that makes a type of each, and `x-leia-side`, `server` or `client`.
   - *Amended by ADR 0140: a third, `x-leia-notifications` at the root, lists the client's notifications, each with its `name`, its params as a `$ref` into `components.schemas`, and `x-leia-side`; `RecordContractTest` writes and reads their params too.*
2. **The records and enums are JSON Schemas** in `components.schemas`, one definition per type, keyed by its simple name. Definitions are sorted by name, so that a new record changes the document in one place. Two types of one simple name fail the generation. A record holds a `$ref` to the definition of a record or enum, also its own, as `Explanation` does.

   | Java | Schema |
   |---|---|
   | record | `type: object`, its components as `properties`, the non-`Optional*` ones as `required`, `additionalProperties: false` |
   | enum | `type: string`, the names of its constants as `enum` |
   | `Optional<X>` | X's schema, not required |
   | `byte`, `short`, `int`, `long` (and `OptionalInt`, `OptionalLong`) | `type: integer`, `format` `int8`, `int16`, `int32`, `int64` |
   | `float`, `double` (and `OptionalDouble`) | a `$ref` to `Float32` or `Float64`: `oneOf` a number of `format` `float` or `double`, or the string `NaN`, `Infinity` or `-Infinity`, as Jackson writes it (ADR 0138 §3) |
   | `boolean`, `String` | `boolean`, `string` |
   | `List<X>`, `Set<X>` | `type: array` of X; a set has `uniqueItems: true` |
   | `Map<String, X>` | `type: object` with `additionalProperties` X |

   Any other type fails the generation, and a test generates the whole document, so a record with an unknown type fails the build.
3. **The error codes, once for the document,** in `components.errors`:
   - every `ErrorCode`, with its number as `code`, its name as `message` and `{"error": <name>}` as `data`;
   - JSON-RPC's own `PARSE_ERROR`, `INVALID_REQUEST` and `METHOD_NOT_FOUND`.

   No method lists the codes it can fail with. Only the javadoc says which handler throws which code, and nothing could check a list per method against the handlers, so it would drift.
4. **No descriptions yet.** The javadoc of the records isn't there at runtime. Carrying it into the schema would need a doclet or an annotation processor, and can come once a frontend wants doc comments on its types.
5. **`rpc.discover`,** OpenRPC's reserved method, answers the document with leia's version, which `RpcServer` asks the backend for once. Like MCP's `initialize`, it belongs to the wire, not to `Methods` or `AppMethods`, so `Handlers` and `AppBackend` don't know it (hard rule 3 is about the backend's methods).
6. **A golden copy, `docs/rpc/leia.openrpc.json`,** generated with version `0`, which `RpcSchemaTest` compares with the document. On a mismatch it writes the new one to `leia-rpc/build/leia.openrpc.json`, as `ToolsListTest` does for MCP. A change to a record shows in its diff, and the egui repository vendors the file.
7. **Contract tests** (`RecordContractTest`) take the params and the result record of every method and build each twice by reflection:
   - the fullest, with every optional present, an element in each list, set and map, numbers that count up, a long beyond an int, and a `NaN`;
   - the smallest, with the required components alone.

   Each is written by `Wire`'s mapper and checked against its definition by `SchemaCheck`, a test-only checker of exactly the keywords the document uses. It is then read back, through `Wire.params` for params, and must equal what was written. They replace `EveryMethodBindsTest`.

## Alternatives considered

- **A bundle of JSON Schemas with a table of methods of leia's own.** Rejected: OpenRPC is that table, standard, and its schemas are JSON Schemas.
- **Error codes per method,** a set in `RpcMethod`. Rejected for now: 65 lists without a check would drift; the codes are few and the same for all.
- **A JSON Schema library in the tests.** Rejected: it would be a dependency to verify (ADR 0089), perhaps with a JSON stack of its own beside Jackson 3. A checker of the few keywords the document uses is under 200 lines, and refuses any other keyword, so it can't silently pass one it doesn't know.
- **The schema written at build time by a Gradle task.** Rejected: the document is made from the same classes at runtime for `rpc.discover`, and the golden test keeps the copy in step.

## Consequences

- A frontend generates its types from `components.schemas`, such as with `typify` for Rust, and checks what it runs against with `rpc.discover`.
- A change to a protocol record changes `docs/rpc/leia.openrpc.json`, which the build demands to be regenerated and reviewed.
- A component type the generator doesn't know fails the build until the mapping, this ADR's table and `SchemaCheck` learn it.
