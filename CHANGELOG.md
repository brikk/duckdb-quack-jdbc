# Changelog

All notable changes to **quack-jdbc** are documented here. Format follows
[Keep a Changelog](https://keepachangelog.com/en/1.1.0/) and this project
adheres to [Semantic Versioning](https://semver.org/spec/v2.0.0.html).

## [Unreleased]

### Added

- Load-balancer affinity per connection: the HTTP transport stores the cookies a
  balancer sets (`Set-Cookie`, on any response status) and returns them in
  `Cookie` on every later request of that connection, and sends
  `X-Quack-Connection-Id` once the id is known. The first request carries
  neither. The jar is per transport, never persisted, honors Max-Age/Expires,
  holds at most 20 cookies of 4 KiB, and merges a static `httpHeader.Cookie`
  with balancer values winning. Mirrors the behavior proposed for DuckDB's own
  client in duckdb-quack#297; no server change is needed.

## [0.14.1] — 2026-11-20

Verification-only release: no production class changes from 0.14.0.

### Compatibility

- Certified against released DuckDB **2.0.1** (`8d78114e90`) and its signed core
  Quack `3bc63c01f8`, with native JDBC 2.0.1.0 as the oracle. 2.0.1's Quack
  delta over 2.0.0 (`f96420ed46`) is server-side request logging, rejection of
  `READ_ONLY`/unknown `ATTACH` options on the DuckDB-as-client path, no heartbeat
  thread on single-threaded wasm, and the nested-schema capability flag; nothing
  on the wire changed. DuckDB 1.5.6/v1 and 2.0.0/v3 remain verified.

### Testing

- The v3 CI job, `scripts/fetch-duckdb-2.sh` and the native oracle track 2.0.1.
  `TriggeredCountIntegrationTest` compares the native client's Quack revision to
  the server fixture's rather than a hardcoded string.
- Fixtures use `extension_directories` (2.0 deprecates `extension_directory`)
  and start the CLI with `DUCKDB_AGENT_MODE=0`.
- Java 17/21 x DuckDB 1.5.6/2.0.1 plus a 2.0.0 regression run: 787 tests each,
  zero failures/errors, 17/17 required integration classes. See
  [the compatibility entry](dev-docs/DUCKDB_COMPATIBILITY.md).

## [0.14.0] — 2026-11-06

### Changed

- Wire field ids are named: `WireField` plus one enum per serialized object in
  `MessageFields`, `ChunkFields` and `TypeFields`. Protocol errors for a
  mismatched required field now report the field name, e.g. `ROW_COUNT(100)`.
  The `int` overloads on `BinaryReader`/`BinaryWriter` remain. No bytes on the
  wire change.
- `ResultSet` conversions are strict: `getBoolean` accepts booleans, numbers
  and the strings `true/t/1` and `false/f/0` (case-insensitive) and throws
  `SQLException` for anything else, instead of returning `false`.
  `getBigDecimal`, `getDate`, `getTime` and `getTimestamp` throw `SQLException`
  for unconvertible values instead of leaking `NumberFormatException` or
  `IllegalArgumentException`. Their plain and `Calendar` overloads now share
  one parser, so the plain forms also trim surrounding whitespace.

### Removed

- `QuackSession.connect(QuackUri, QuackTransportFactory)`; call
  `connect(uri, factory.create(uri))`. The `QuackSession(QuackUri,
  QuackHttpTransport)` constructor is still retained for binary compatibility.

### Compatibility

- Callers that relied on `getBoolean` returning `false` for non-boolean
  columns, or that caught `IllegalArgumentException`/`NumberFormatException`
  from temporal or decimal getters, must now handle `SQLException`.
- No Quack wire format, server pin, timeout, decoded-memory default or Java 17
  bytecode-floor change is included.

### Testing

- New regressions pin the strict conversions and the named-field error text.
- The integration fixture starts the DuckDB CLI with `DUCKDB_AGENT_MODE=0`, so
  DuckDB 2.0's agent output mode (triggered by `AI_AGENT`, `CLAUDECODE` and
  similar variables in the caller's shell) cannot alter `--version` or query
  output.
- Signed-server oracle verification passes against DuckDB 1.5.6/v1 and released
  2.0.0/v3 (Quack `f96420e`, native JDBC oracle 2.0.0.0): 787 tests per
  combination, zero failures/errors, the three known optional/environment skips,
  all 17 required integration classes.

## [0.13.1] — 2026-11-06

### Fixed

- Never retry an HTTP POST at another resolved address after
  ClosedChannelException: the server may already have accepted a write or
  advanced a FETCH. Surface the original failure instead of risking duplicate
  execution. Genuine ConnectException/HttpConnectTimeoutException address fallback
  remains available. Response-body failures and CANCEL/DISCONNECT remain
  single-attempt, and their existing timeout and cleanup behavior is unchanged.

### Compatibility

- This changes the plain-HTTP multiple-address fallback path. HTTPS still keeps
  its original hostname and single candidate for TLS verification. An uncertain
  closed-channel operation now fails rather than potentially succeeding through
  a replay; do not automatically retry writes after that failure.
- No Quack wire format, server pin, server-side behavior, timeout setting,
  decoded-memory default or Java 17 bytecode-floor change is included. Upstream
  server-side proposals remain out of scope until they ship in a binary release.

### Testing

- Deterministic two-address child-JVM regressions were confirmed red before the
  fix: 7/22 cases replayed an uncertain operation. All 22 now pass, including
  preserved genuine connect-failure fallback and single-attempt control/body
  failures. No external DNS or real SQL execution is needed for these tests.
- Full release-version signed-server oracle verification passes on Java 17 and
  21 against DuckDB 1.5.6/v1 and 2.0.0/v3: 784 tests per combination, zero
  failures/errors, three known optional/environment skips, all 17 required
  integration classes and Java 17 bytecode. See
  [the release report](dev-docs/RELEASE_0.13.1.md) for evidence and scope.

## [0.13.0] — 2026-11-03

### Changed

- Keep INTEGER/BIGINT SEQUENCE and primitive BOOLEAN/numeric CONSTANT vectors
  compact during decoding, rather than allocating arrays proportional to logical
  row count. Decode budgets charge their stored representation; default limits,
  flat/object decoding, dictionary projection budgets and nesting checks remain
  unchanged. Large compressed ranges can now be read with small fixed heaps.
- JDBC types/values are unchanged, including null constants and APPEND round trips.
  The low-level sealed DecodedVector interface gains IntSequenceVec,
  LongSequenceVec and ConstantVec; callers assuming numeric vectors always have
  array backing, or exhaustively switching on variants, may need to adapt.
  See [the large-result checklist and evidence](dev-docs/BIG_RESULTS_TODO.md)
  for scope and remaining server/chunk-decoding work.

### Testing

- Desired-behavior regressions failed before the decoder changes, including a
  fixed-heap signed-server reproduction. Full 40-million-row sequence and
  primitive constant reads now pass in a 64 MiB JVM, including early-close
  transaction reuse. Synthetic extreme-cardinality vectors fit a 32 MiB JVM.
- Full release-version matched-oracle suites pass on Java 17 and 21 against
  signed DuckDB 1.5.6/v1 and 2.0.0/v3: 762 tests per combination, zero failures
  or errors, three known optional/environment skips, and 17/17 required
  integration classes. Every production class remains Java 17 bytecode. See
  [the 0.13.0 release report](dev-docs/RELEASE_0.13.0.md) for exact native hashes
  and verification evidence.

## [0.12.1] — 2026-11-03

### Fixed

- Finish unfinished result streams before closing or superseding them. Previously
  an early ResultSet close (including a one-row probe with `needsMoreFetch=true`)
  left the producer running; the next PREPARE interrupted it and silently aborted
  a manual transaction. Close now discards unread batches synchronously through
  terminal FETCH, in both commit modes, retaining at most one batch at a time.
  A completed inline result sends no extra FETCH. New statements, transaction
  commands and APPEND also finish the preceding stream before proceeding.
- Surface closing FETCH failures as SQLException, including statement re-execution,
  Statement.close and getMoreResults; clear old result/update state even if closing
  fails. Failed FETCHes are never retried. No SQL replay or implicit CANCEL is used.

### Compatibility

- Closing an unfinished result can now block for its remaining execution and
  transfer. There is no aggregate drain deadline or row limit; normal per-request
  timeouts and decode limits apply. Explicit Statement.cancel remains available
  during result closing, with its existing transaction/rollback semantics, and
  heartbeats continue. Connection.close still uses bounded best-effort DISCONNECT,
  without draining. After a server error, callers remain responsible for rollback;
  after an uncertain transport/decode failure, discard the connection rather than
  retrying SQL automatically. The Java 17 bytecode floor is unchanged.
  Concrete QuackResultSet/QuackStatement close and getMoreResults methods now
  declare SQLException, as the JDBC interfaces already do; source callers using
  the concrete types may need to handle that checked exception.

### Testing

- Regressions were confirmed red before driver changes: 8/10 scripted v1/v3 cases
  failed and the signed DuckDB 2.0.0 reproduction failed 6/6 with an aborted
  transaction. All pass after the fix. Full matched-oracle verification passes
  on Java 17 and 21 against signed DuckDB 1.5.6/v1 and 2.0.0/v3: 750 tests per
  combination, zero failures/errors, three known optional/environment skips,
  and 17/17 required integration classes. Every production class remains Java
  17 bytecode. Exact server/extension SHA256s and evidence paths are in
  [the release report](dev-docs/RELEASE_0.12.1.md).

## [0.12.0] — 2026-10-31

### Fixed

- Classify triggered INSERT/UPDATE/DELETE results named `count_star()` as affected
  row counts when the submitted SQL is non-RETURNING DML. Use SQL context as well
  as the numeric result shape, so SELECT counts and DML RETURNING stay ResultSets
  even when named `Count`, `rows_affected`, or `count_star()`. Prepared statements
  and batches share the same path; no SQL replay or metadata query is introduced.
  CTEs, nested comments, quoted identifiers and string literals are recognized;
  unknown or multi-statement contexts conservatively retain the wire ResultSet.
- Recheck cancellation after count classification before publishing success, and
  preserve the existing int-count cap without wrapping large unsigned counts.

### Testing

- Full version-matched Java 17 oracle suites pass against signed DuckDB 1.5.6/v1
  and 2.0.0/v3: 724 tests each, zero failures/errors, and no skipped required
  integration tests. Regressions verify triggered write counts and exact audit
  effects, SELECT/RETURNING classification, raw/native Quack counts, rollback,
  lazy results, and cancellation during classification. The tested
  `0.12.0-20261031.051948-3` snapshot was also confirmed by the user before release.

## [0.11.1] — 2026-10-30

### Fixed

- Give statement CANCEL its own two-second whole-operation deadline, including
  response headers, body consumption, and custom transport waits. If acknowledgement
  cannot be confirmed, close the connection using the existing separate two-second
  DISCONNECT budget and throw SQLException rather than wait for the general 30/60s
  query timeout or advertise a reusable session. Normal query deadlines, single-
  attempt controls, statement-owned UUIDs, and server invalidation diagnostics are
  unchanged. Uncooperative custom I/O may retain interrupted daemon workers until
  it returns, but cannot hold the cancellation caller indefinitely.

### Testing

- Full version-matched oracle suites pass on Java 17 against released DuckDB
  1.5.6/v1 and 2.0.0/v3 with signed core extensions: 704 tests each, zero failures
  or errors, and three known optional/environment skips. All 16 required
  integration classes ran. New regressions cover lost CANCEL headers, stalled
  response bodies, signed-server downstream response partitions, and custom I/O
  that ignores interruption, while preserving healthy cancellation and reuse.

## [0.11.0] — 2026-10-29

### Added

- Actual Quack v3 statement cancellation using message 12 and the owning query's
  UUID, including blocked PREPARE and in-flight FETCH. Cancelled buffered rows
  fail with SQL state `57014` rather than successful partial EOF. Quack v1
  cancellation now explicitly throws `SQLFeatureNotSupportedException`.
- Binary `TIMESTAMPTZ_NS` decoding and APPEND, with exact signed epoch nanoseconds,
  UTC `OffsetDateTime` values, JDBC zoned timestamp metadata, and explicit infinity
  rejection. No server text parsing is used.

### Fixed

- v3 PREPARE requests use an inline-row hint of 1 to drain only the first batch;
  APPEND keeps its required zero-inline handshake. This is not a row or decoded
  memory cap: a highly compressed result can still fit entirely in one server batch.
- Session close has a separate two-second, whole-operation DISCONNECT deadline,
  stops heartbeat resources, remains idempotent, and never retries teardown.
  Ordinary query deadlines are unchanged. Custom transports are interrupted at
  the deadline and must cooperate with interruption to release their own resources.
- New PREPARE dispatch cannot overtake an in-progress cancellation. Cancellation
  is never queued behind PREPARE/FETCH network I/O and never uses a wildcard UUID.
  If cancellation cannot be confirmed (including the pinned server's early-UUID
  startup race), the session closes explicitly rather than claiming success or
  replaying SQL. Server `must_invalidate` and caller-managed transactions are retained.

### Testing

- Full version-matched oracle suites pass on Java 17 against released DuckDB
  1.5.6/v1 and 2.0.0/v3 with signed core extensions: 698 tests each, zero failures
  or errors, and three known optional/environment skips. All 16 required
  integration classes ran. DuckBridge dependency adoption and its strict
  compressed-range streaming gate remain separate qualification work.

## [0.10.0] — 2026-10-28

### Fixed

- Honor Quack v3's `must_invalidate` error flag: invalidate the affected session,
  stop heartbeats, and reject subsequent requests locally without reconnecting
  or retrying SQL. Closing an invalidated connection remains local and idempotent.
  Preserve the server's exception type and extra diagnostic information in
  `QuackServerException`; legacy and ordinary query errors remain recoverable.

### Testing

- Full version-matched oracle suites pass against released DuckDB 1.5.6/v1
  and 2.0.0/v3 with signed core extensions: 680 tests each, zero failures or
  errors, and three known optional/environment skips. No required integration
  test was skipped. New regressions cover invalidation during handshake,
  PREPARE, FETCH, APPEND, SEND_DATA, and heartbeats, including real HTTP and
  custom transports, while preserving ordinary-error recovery.

## [0.9.0] — 2026-10-21

### Testing

- Verified released DuckDB 2.0.0 with signed core Quack `f96420ed46` against
  the full default and native JDBC 2.0.0.0 oracle profiles. TUPLE remains a
  positional JDBC Struct in this driver; native JDBC currently falls back to
  String/OTHER for the unmapped type (duckdb-java#728). Oracle tests explicitly
  cover this intentional divergence while retaining DuckDB 1.5.6 parity.
- Publication CI gates snapshots and releases on signed DuckDB 1.5.6/v1
  and 2.0.0/v3 integration and version-matched oracle runs.
- Verified the existing v3 wire implementation against signed core Quack
  `e7a9be3f8c` in DuckDB 2.0.0-alpha48630. Adjusted an invalid TIME_NS
  regression test to accept either server-side or driver-side rejection.

## [0.8.0] — 2026-10-10

### Added

- Quack v1/v3 connection negotiation, v3 indexed FETCH and data streaming,
  validated with signed core Quack in DuckDB 2.0.0-alpha45672. Final 2.0
  release verification remains pending.

### Fixed

- Required integration tests and CI now pin released DuckDB 1.5.6 with its
  signed core Quack extension and the 1.5.6.0 JDBC oracle; both full test
  profiles pass against the final release.
- v3 tuple types and nested positional APPEND values now map to the destination
  schema. Streaming tests use v3 byte-sized batches rather than removed v1
  chunk-count settings.
- **B23:** Column class metadata now matches existing Array/Struct/Map wrappers
  and packed TIMETZ Long values, without changing returned representations.
- **B24:** Column-label lookup is locale-independent and avoids multi-character
  case expansion, preserving distinct labels and JDBC's first matching column.
- **B26:** Array/Blob ranges and stream lengths are checked before integer
  narrowing. Exact-length reads no longer consume their tails or accept premature
  EOF; unsupported oversized stream lengths fail before reading caller input.
- **I2:** Snapshot publication now waits for the same CI run's successful tests
  and integration-report checks, checks out that run's exact SHA, and publishes
  only SNAPSHOT versions from main. Manual publication uses the CI workflow.
- **I3:** CI requires version-verified integration fixtures and oracle presence,
  uses stock signed core extensions, rejects missing/skipped
  integration reports, and preserves fixture diagnostics on failure.
- **I1:** CI and its dependent release job now include the oracle parity profile.
- **L4:** Driver constants, metadata, and handshake identity derive from Maven's
  version. Database version metadata uses the actual server handshake identity
  rather than hardcoded major/minor values.
- **B22:** Lazy FETCH failures become SQLException, invalidate the current row,
  and terminate the local cursor without replaying a potentially advanced fetch.
  Off-row getters now fail consistently rather than indexing stale chunks.
- **B16:** Re-execution closes and clears previous results before transaction
  startup or prepared-parameter processing can fail, preventing stale result
  sets and update counts after failed execution.
- **B1:** Prepared parameters are located with a shared SQL-aware scanner
  covering comments, quoted identifiers, escape strings, and dollar quotes.
  Literal boundaries and negative-number grouping preserve parsing semantics.
  Ambiguous DuckDB-normalized Unicode whitespace in SQL templates is rejected;
  affected bound strings are preserved using an ASCII-only UTF-8 expression.
- **B5:** Numeric APPEND rejects integer range overflow and invalid DECIMAL
  precision/scale rather than silently truncating values. Fractional and
  non-finite integer inputs are rejected before transport.
- **B9:** APPEND through a JDBC connection's session participates in that
  connection's manual transactions. Standalone sessions remain caller-managed.
- **B10:** The database in the JDBC URL is selected and validated during
  connection initialization, with disconnect cleanup if selection fails.
- **B4:** Exact integer-to-decimal conversions and decimal APPEND inputs no
  longer pass through floating point; typed BigInteger reads no longer narrow
  large values through long.
- **B6:** Signed HUGEINT encoding preserves unsigned low-word bits and rejects
  inputs outside the signed 128-bit range. Negative values and wide DECIMAL
  values now encode correctly, including signed endpoints.
- **B2:** UBIGINT consistently materializes as nonnegative `BigInteger`,
  including compressed vectors, nested values, and streamed fetch batches.
- **B3:** Unsigned integer JDBC types are widened to lossless representations;
  UBIGINT/HUGEINT/UHUGEINT report `Types.OTHER`. Numeric Java class names,
  precision, and display sizes match the represented range. Precision uses
  the actual 20/39/39-digit capacity rather than the native driver's 19/38/38.
- **B8:** Fixed-width null slots are consumed without logical conversion,
  preventing null TIME, TIME_NS, and TIMESTAMP_S values from failing on server
  sentinel bytes. Covers compressed, nested, and streamed results while
  preserving validation of payload lengths and non-null values.
- **B11:** Calendar-aware Date/Time/Timestamp getters and setters now honor the
  supplied timezone without passing through the JVM default zone. Timestamp
  reads retain nanoseconds; binds retain the existing microsecond precision.
  TIMESTAMPTZ reads preserve their instant. Custom timezone rules, DST
  leniency, epoch-anchored times, and SQL's proleptic Gregorian fields are
  respected without mutating caller objects. Null Calendar behavior is unchanged.
- **B7:** Unnamed STRUCTs preserve every attribute by position, including nested
  tuples and compressed/streamed results. The wire layer uses exact-length lists
  for tuple reads and APPEND inputs; named STRUCTs retain maps. Top-level JDBC
  tuples return `Struct` with native-compatible type names. Missing or extra
  STRUCT child vectors are rejected instead of exposing incomplete values.
- **B12/B32:** Response decoding now has configurable per-message wire-size,
  allocation, and nesting limits, including compressed-vector expansion and
  nested collections. HTTP bodies are bounded and closed on failure without
  replaying requests. Vector cardinalities, LIST bounds, ARRAY/byte products,
  and LEB128 terminal bits are validated before unsafe allocation or access.
  Existing constructors retain default limits; see README for configuration
  and memory-accounting limitations. Whole-body deadlines remain separate work.
- **B39:** Invalid nonblank `tls`/`useEncryption` values now fail before
  transport creation instead of silently selecting plaintext. Explicit boolean
  spellings, blank/missing defaults, and existing property precedence are retained.
- **B40:** `QuackUri.toString()` is redacted, and local URL, timeout,
  token-source, and extra-header validation diagnostics no longer expose raw
  configuration values or input-bearing parser causes. Authentication accessors
  and downstream server/query error messages retain their existing behavior.
- **B19:** Prepared statements distinguish unbound parameters from explicitly
  bound NULLs, reject invalid setter/metadata indices, and validate complete
  bindings before execution or batch submission. Metadata probes do not bind
  missing values; clearing parameters preserves queued batch snapshots.
- **B18:** Stopped batches report only the successfully executed prefix in
  `BatchUpdateException`, never success for unattempted commands. Original
  SQL state, vendor code, and cause are retained. Prepared batches also reject
  execution after statement closure, including empty batches.
- **B29:** Timestamp APPEND uses checked final-unit conversion for seconds,
  milliseconds, microseconds, nanoseconds, and zoned instants. Negative-boundary
  cancellation is preserved; overflow and infinity-sentinel collisions are
  rejected without changing fractional truncation or finite signed-min values.
- **B30:** DATE/timestamp infinities and TIME/TIME_NS values outside LocalTime's
  range now fail explicitly instead of becoming ordinary values. DATE writes
  and temporal sequences are range-checked; validity-masked nulls and finite
  signed-min values retain their meanings. TIMETZ's raw packed representation
  and Calendar semantics are unchanged.
- **B31:** Non-null BIGNUM, TYPE, and AGGREGATE_STATE values now fail explicitly
  on decode and APPEND rather than treating their binary storage as UTF-8.
  BIGNUM metadata reports OTHER, not VARCHAR. Null/empty values, textual aliases,
  and supported raw binary representations are preserved; cast BIGNUM to VARCHAR
  in SQL when decimal text is needed.
- **B41 / QK01-QK02:** Decode allocation accounting now charges type-specific
  conversion costs only for materialized non-null scalars. This restores wide
  decimal/array and temporal queries under the unchanged default limits, while
  retaining shared budgets, structural expansion charges, and malformed-input
  guards. CONSTANT/DICTIONARY sources are charged once, not per projected row.

Review IDs and verification details are recorded in [the archived review](dev-docs/archive/CODE_REVIEW.md).
Other findings remain open; the review records current resolution status.

## [0.6.0] — 2026-07-29

### Changed

- HTTP error messages now include the server's `EXCEPTION_WHAT` response
  header when a non-2xx reply carries it (empty body), so failures like a
  serialization mismatch report the underlying DuckDB error instead of a
  bare status code. Ported from upstream
  [gizmodata/quack-jdbc](https://github.com/gizmodata/quack-jdbc) (their
  v0.2.0-alpha.6).

## [0.5.0] — 2026-07-23

### Added

- **Extra HTTP headers**: `httpHeader.<Name>` connection properties add
  static headers to every request the driver makes (proxy/LB auth),
  mirroring the `EXTRA_HTTP_HEADERS` parameter duckdb-quack added to
  its client secret (duckdb/duckdb-quack#204). Accepted via connection
  `Properties` only — rejected on the JDBC URL so a pasted URL cannot
  inject headers; protocol-owned headers (`Content-Type`, `Accept`,
  `Host`, `Content-Length`) are reserved; an empty value omits the
  header. Same-day parity with adbc-driver-quack's
  `adbc.quack.http.header.<Name>` options.

### Changed

- Verified against DuckDB v1.5.5 (2026-07-22): full suite green with a
  v1.5.5 CLI as the integration server; wire protocol unchanged, so
  the supported server floor stays v1.5.3.

### Fixed

- Nested APPEND encoding now rejects a non-null STRUCT row that is not a
  `java.util.Map` with a `QuackProtocolException` instead of silently
  encoding every field as NULL — matching how list/map rows are validated.

## [0.4.0] — 2026-07-22

### Fixed

- `Statement.execute(...)` no longer wedges tools that drain results in a
  loop (DataGrip, DBeaver) after an INSERT/UPDATE/DELETE. `QuackStatement`
  now overrides `getMoreResults()` (and `getMoreResults(int)`) to advance
  past the current result — closing any open `ResultSet` and resetting the
  update count to `-1`. Per the JDBC contract, end-of-results is signalled
  by `getMoreResults() == false && getUpdateCount() == -1`; previously the
  update count kept reporting the affected-row count, so the tool's drain
  loop never terminated and the statement appeared to "never complete"
  even though the row had already been committed server-side. A failing
  statement (e.g. a duplicate primary key) was unaffected because it throws
  immediately. Covered by new drain-loop integration tests, including the
  reported PRIMARY KEY duplicate-then-new-insert sequence.

## [0.3.0] — 2026-07-21

First release of the brikk fork. Published under the fork coordinates
`dev.brikk.duckdb:quack-jdbc` (upstream is `com.gizmodata:quack-jdbc`).
This release focuses on full nested-type support (STRUCT / LIST / ARRAY /
MAP / ENUM) across reads, `getObject`, APPEND encoding, and
`ResultSetMetaData`, verified for parity against DuckDB's own JDBC driver.

### Changed — fork coordinates

- **groupId is now `dev.brikk.duckdb`** (was `com.gizmodata`); version
  line resets to `0.3.0`. Artifact id (`quack-jdbc`) is unchanged.

### Added — nested type support

- **`getObject` returns JDBC-standard wrappers for nested columns**,
  matching DuckDB's own driver: a `java.sql.Array` (`QuackArray`) for
  LIST / ARRAY, a `java.sql.Struct` (`QuackStruct`) whose
  `getAttributes()` are the field values in declared order for STRUCT,
  and a real `java.util.Map` for MAP. `getObject(i, Array.class)` and
  `getObject(i, Struct.class)` return the wrappers. MAP now materializes
  to a `LinkedHashMap` in `VectorCodec` instead of a list of key/value
  entry structs.
- **Nested APPEND encoding.** `VectorCodec.encodeDataChunk` now
  recursively encodes STRUCT, LIST, ARRAY, and MAP vectors (previously
  only scalar and VARCHAR/BLOB), so `QuackSession.appendChunk` can
  bulk-load nested data. Arbitrary nesting round-trips (`INTEGER[][]`,
  list-of-struct, struct-of-list, etc.). MAP rows accept a
  `java.util.Map` and are expanded into key/value entry structs on the
  wire.
- **Full element/field type names in `ResultSetMetaData`.**
  `getColumnTypeName` now reports `INTEGER[]`, `DOUBLE[2]`,
  `INTEGER[][]`, `STRUCT(name type, ...)`, `MAP(K, V)`, and
  `ENUM('a', 'b', ...)` instead of bare `LIST` / `ARRAY` / `STRUCT` /
  `MAP` / `ENUM`, recursing through nested types and double-quoting
  non-identifier field names. To match duckdb-jdbc exactly, ENUM reports
  its bare name at the top level and the expanded form only when nested.
- `getColumnType` reconciled with duckdb-jdbc: MAP now maps to
  `Types.OTHER` (was `ARRAY`) and ENUM to `Types.OTHER` (was `VARCHAR`).

### Added — duckdb-jdbc oracle parity harness

- New **`-Poracle`** profile runs a live-oracle test suite asserting that
  quack-jdbc's `ResultSetMetaData` matches DuckDB's own JDBC driver
  (`org.duckdb:duckdb_jdbc:1.5.4.0`) for a shared type matrix. The oracle
  driver is reached via `java.sql.*` + `Class.forName`, so there is **no
  compile-time dependency**; the native jar is pulled only under
  `-Poracle`. The `oracle` JUnit tag is excluded by default, so a plain
  `mvn test` stays native-free.

### Tests

- `SqlLiteralTest` — every rendered Java type, floating-point specials
  (NaN/Infinity), big-number plain formatting, and single-quote escaping /
  SQL-injection safety.
- `VectorEncodingDecodeTest` — hand-crafted wire bytes for the CONSTANT,
  DICTIONARY, and SEQUENCE decode branches plus the FSST rejection guard.
- `SqlLiteralRoundTripIntegrationTest`, `NestedReadEdgeIntegrationTest`,
  `NestedAppendIntegrationTest`, `NestedTypeIntegrationTest`,
  `GetObjectWrapperIntegrationTest`, `OracleParityIntegrationTest`, and
  `JdbcTypeMapTest` cover the nested read/encode/metadata paths end-to-end
  against a live DuckDB+Quack server and against the duckdb-jdbc oracle.

### Known gaps

- Reserved-keyword STRUCT field names are not quoted in
  `getColumnTypeName` (identifier regex only) — a rare edge case.

## [0.2.0-alpha.4] — 2026-06-12

Contributed in part by Jose Davila-Ciullo (@jdctinuiti) — thanks!

### Added

- Token provider properties for safer shared JDBC configurations:
  `tokenEnv` and `tokenFile`. Both are accepted via connection
  `Properties` only — they are rejected on the JDBC URL so that a pasted
  or shared URL cannot read a local secret and send it to an
  attacker-chosen host.

### Fixed

- Manual-commit transactions now work with DataGrip, DBeaver, and other
  tools (#4). With `autoCommit` off, the driver lazily issues
  `BEGIN TRANSACTION` before the first statement, so a later
  `Connection.commit()` no longer fails with
  "cannot commit - no transaction is active". `commit()`/`rollback()`
  with no pending transaction are harmless no-ops, and re-enabling
  auto-commit mid-transaction commits it per the JDBC spec.
- HTTPS transport now keeps the original hostname in request URIs instead
  of replacing it with a resolved IP address. This preserves TLS SNI and
  certificate hostname verification for gateways and load balancers that
  route by hostname. Plain HTTP endpoints still expand to resolved address
  candidates for the existing localhost IPv4/IPv6 fallback behavior.

## [0.2.0-alpha.3] — 2026-05-24

Supersedes the never-published `v0.2.0-alpha.2` tag (Maven Central
rejected the re-publish after the original tag's deploy was cancelled
mid-flight). Content is identical to what alpha.2 would have shipped,
plus contributor credit in the `[0.2.0-alpha.1]` notes below.

### Changed
- Integration tests now `INSTALL quack;` from the **core** repository,
  matching DuckDB v1.5.3 ("Variegata") where Quack ships as a signed
  core extension. The `-unsigned` flag and `core_nightly` repository are
  no longer required. The full 83-test suite passes against the
  `quack` extension bundled with DuckDB CLI v1.5.3 — no driver code
  changes needed, the wire format is unchanged.
- README and CLAUDE.md updated to reflect the v1.5.3 install path; the
  pre-1.5.3 `INSTALL quack FROM core_nightly` recipe is kept as a note
  for users on older builds.

## [0.2.0-alpha.1] — 2026-05-24

Thanks to **[@mwieczorkiewicz](https://github.com/mwieczorkiewicz)**
(Mikołaj Wieczorkiewicz) for contributing the pluggable transport SPI
and configurable HTTP timeouts in [#1](https://github.com/gizmodata/quack-jdbc/pull/1)
— their first contribution to the project.

### Added — Pluggable transport SPI (#1)

- **`QuackTransport` interface** and **`QuackTransportFactory`**
  (functional, takes a parsed `QuackUri`) let applications supply their
  own transport implementation — a custom `HttpClient` with proxies /
  mTLS / interceptors, or an in-process fake for testing.
- **`QuackDriver.connect(url, properties, transportFactory)`** overload
  threads the factory through `QuackConnection` and `QuackSession`. The
  no-factory `connect(url, properties)` path is unchanged and still uses
  the built-in HTTP transport.
- `QuackHttpTransport` now implements `QuackTransport`; the existing
  `QuackSession(QuackUri, QuackHttpTransport)` constructor is retained
  for binary compatibility.

### Added — Configurable HTTP timeouts

- **`connectTimeout`** and **`requestTimeout`** JDBC URL / `Properties`
  options, accepted as either a plain integer (seconds) or an ISO-8601
  duration like `PT30S`. Defaults remain 10s connect / 60s request.
  Surfaced via `Driver.getPropertyInfo` so DBeaver / DataGrip show them
  in their connection dialogs.
- Invalid / non-positive values raise a `QuackException` at parse time.

### Tests
- New `QuackDriverCustomTransportTest` exercising factory injection,
  null-factory error handling, `getPropertyInfo` shape, and binary
  compatibility of the legacy `QuackSession` constructor.
- New `QuackUriTest` cases for timeout parsing (URL, properties, invalid
  values) and a `QuackHttpTransportTest` case for `from(QuackUri)`.

Total suite: 83 tests, all green.

## [0.1.0-alpha.1] — 2026-05-13

Published to Maven Central as
`com.gizmodata:quack-jdbc:0.1.0-alpha.1` and as a GitHub Release with
both versioned and un-versioned jars at
<https://github.com/gizmodata/quack-jdbc/releases/tag/v0.1.0-alpha.1>.



First public alpha release. The Quack protocol itself is in beta until
DuckDB v2.0 ships in September 2026 — this driver is pinned to
[`duckdb/duckdb-quack@daae4826`](https://github.com/duckdb/duckdb-quack/commit/daae4826f57986fbb6cc2116316f89c673814b23)
(2026-05-10). Don't use this in production; do use it to evaluate
DBeaver / DataGrip / Spark / direct JDBC against a remote DuckDB.

All [Unreleased] entries below shipped in this release.

### Added — Release distribution

- **GitHub Release jars** are now attached to every tagged release by
  CI, in addition to the versioned artifact going to Maven Central.
  Each release gets:
  - `quack-jdbc-<version>.jar` — versioned filename
  - `quack-jdbc.jar` — un-versioned filename (always the latest), so
    DBeaver / DataGrip / curl users can fetch a stable URL:
    `https://github.com/gizmodata/quack-jdbc/releases/latest/download/quack-jdbc.jar`
  - Matching `*-sources.jar` and `*-javadoc.jar` in both forms
  - `SHA256SUMS` for every uploaded asset
- **README badges** added at the top: Maven Central version, latest
  GitHub release, direct download link to the latest un-versioned jar,
  link to the GitHub repo, MIT license.

### Added — APPEND_REQUEST encoder + `appendChunk` bulk-load API

- **`VectorCodec.encodeDataChunkWrapper` / `encodeDataChunk` /
  `encodeVector` / `encodeFlatVectorBody`** are now implemented for
  the common scalar physical types: BOOLEAN, all integer family
  (signed and unsigned, including HUGEINT / UHUGEINT), FLOAT, DOUBLE,
  DECIMAL (width 1-38), VARCHAR / CHAR / BLOB / BIT / GEOMETRY,
  DATE, TIME / TIME_NS, TIMESTAMP variants
  (sec/ms/us/ns/TZ), INTERVAL, UUID. STRUCT / LIST / MAP / ARRAY
  encoding still throws — opens an issue if you need them.
- **`QuackSession.appendChunk(schema, table, chunk)`** sends an
  `APPEND_REQUEST` to the server with a fully-encoded DataChunk.
  This is the bulk-load fast-path: it sends column-oriented binary
  data directly, bypassing per-row INSERT parsing. Typical workloads
  see an order-of-magnitude speed-up over
  `PreparedStatement.executeBatch()`.
- **5 round-trip unit tests** in `VectorCodecRoundTripTest` exercise
  encode → decode against an in-memory buffer (no server needed) for
  primitive vectors, nullable columns, and a mixed scalar payload.
- **5 integration tests** in `AppendIntegrationTest` exercise the
  full APPEND_REQUEST flow against a live DuckDB+Quack server —
  CREATE TABLE → build chunk in code → `appendChunk(...)` → SELECT
  to verify — covering INTEGER+VARCHAR, nullable BIGINT, all-scalar
  mix (BOOLEAN/INT/BIGINT/DOUBLE/DECIMAL/DATE/TIMESTAMP/VARCHAR),
  5000-row bulk, and BLOB round-trip.

Total suite: 75 tests, all green.

### Changed — Bitset validity + typed CONSTANT/DICTIONARY/SEQUENCE paths

- **Bitset-packed validity.** `DecodedVector`'s {@code boolean[] validity}
  is replaced with a {@code long[]} bitmap that holds one bit per row.
  Wire format hasn't changed (still a byte-aligned bitmap), but the
  driver-side memory footprint is now 8× smaller for the validity mask
  (1 bit/row instead of 1 byte/row from a {@code boolean[]}). The
  validity reader produces {@code long[]} directly via a packed
  little-endian read.
- **`Validity` helper** with bit-test, all-valid initializer, byte
  round-trip, and set-valid/set-null helpers — covered by 7 new unit
  tests pinning bit ordering and round-trips.
- **CONSTANT vectors** now broadcast a primitive value into the right
  typed primitive vector (e.g., `SELECT 42::INTEGER FROM range(1000)` →
  `IntVec(int[])`) instead of falling back to `ObjectVec`.
- **DICTIONARY vectors** preserve the dictionary's storage type when
  projecting through the selection vector — typed in → typed out.
- **SEQUENCE vectors** for INTEGER and BIGINT logical types
  materialize directly into `IntVec` / `LongVec` (the common
  `SELECT i FROM range(...)` case).
- 2 new integration tests in `StreamingIntegrationTest` pin the typed
  SEQUENCE and CONSTANT paths (total: 65 tests).

### Changed — Streaming cursor + typed primitive vectors (memory rewrite)

- **Streaming cursor.** `QuackSession.prepare(sql)` is replaced by
  `QuackSession.cursor(sql)`, which returns a `QuackSession.Cursor`
  that holds at most one server batch in memory at a time. The
  initial PREPARE_RESPONSE is parsed eagerly; subsequent
  FETCH_REQUESTs fire only when the local buffer drains. Peak driver
  memory for a million-row SELECT now grows with the server batch
  size (default ~12 chunks ≈ a few hundred KB), not with the total
  result-set row count.
- **Typed primitive vectors.** `DecodedVector` becomes a sealed
  interface with primitive-array records (`BoolVec`, `ByteVec`,
  `ShortVec`, `IntVec`, `LongVec`, `FloatVec`, `DoubleVec`) plus an
  `ObjectVec` fallback. Fixed-width primitive logical types
  (BOOLEAN, TINYINT..BIGINT and unsigned siblings, FLOAT, DOUBLE)
  now decode directly into `int[]`/`long[]`/`double[]`/etc. instead
  of `List<Object>` of boxed wrappers — roughly 4-8× smaller in
  memory for those columns, matching the bytes-on-the-wire footprint.
  Logical types whose materialized Java form is not a primitive
  (DECIMAL, DATE, TIME / TIME_NS / TIME_TZ, TIMESTAMP variants, UUID,
  INTERVAL, HUGEINT/UHUGEINT, ENUM, VARCHAR, BLOB, STRUCT, LIST,
  ARRAY, MAP) stay in `ObjectVec`.
- `ResultSet` getters route through the new typed accessors
  (`DecodedVector.getInt`, `getLong`, `getDouble`, etc.) so reading
  a primitive column no longer triggers an `Integer.valueOf`
  per row.
- `QuackConnection.session()` is now `public` so advanced callers
  can open a `Cursor` directly and drain chunks without going through
  the JDBC `ResultSet` surface.
- 4 new integration tests in `StreamingIntegrationTest` pin the
  lazy-fetch behavior and the typed-vector layout (total: 56 tests
  passing).

### Added — JDBC coverage parity with DuckDB's own driver

Closed the eight method-coverage gaps surfaced by a side-by-side audit
against `org.duckdb.DuckDB*` (full audit at `/tmp/jdbc-coverage-audit.md`
during development). All eight are required by at least one of
DBeaver / IntelliJ DataGrip / dbt / Spark JDBC / HikariCP.

- **`PreparedStatement.getMetaData()`** — returns
  {@link java.sql.ResultSetMetaData} for the prepared query by running
  `SELECT * FROM (<sql>) LIMIT 0` with NULL-filled placeholders.
  Returns {@code null} for non-SELECT statements per JDBC contract.
  Required by `spark.read.jdbc(...)` for schema inference.
- **`PreparedStatement.getParameterMetaData()`** — returns a
  `QuackParameterMetaData` reporting the `?`-marker count (counted
  outside single-quoted strings and double-quoted identifiers). Used
  by Hibernate / Spring JDBC / DataGrip parameter inspectors.
- **`Statement.addBatch(String)` / `clearBatch()` / `executeBatch()`**
  and **`PreparedStatement.addBatch()` / `executeBatch()`** — executed
  as a sequential loop (no native batch protocol exists in Quack today).
  Throws `BatchUpdateException` on individual failures with the partial
  counts array. Required by `dbt seed` and Spark `df.write.jdbc(...)`.
- **`ResultSet.getArray(...)`** — wraps the decoded {@code List<Object>}
  in a {@code QuackArray} (`java.sql.Array`) carrying the element's
  logical type for `getBaseType` / `getBaseTypeName`. Required by
  DBeaver's value editor for LIST / ARRAY columns.
- **`ResultSet.getBlob(...)`** — wraps the decoded {@code byte[]} in a
  {@code QuackBlob} (`java.sql.Blob`). Required by DBeaver's BLOB value
  editor.
- **`Connection.createArrayOf` / `createStruct`** — return opaque
  `QuackArray` / `QuackStruct` wrappers usable in `setObject(_, Array)`
  / `setObject(_, Struct)`. Used by dbt IN-list macros and adapter
  frameworks.
- **`Connection.setCatalog` / `setSchema`** — now emit
  `USE "catalog"."schema"` instead of silently storing a field. DBeaver
  catalog-navigator switching actually changes context server-side.
- **`Connection.isValid(int)`** — now actually runs `SELECT 1` to detect
  dead server-side connections instead of only checking the local
  `closed` flag. Required by HikariCP / pgbouncer-style pool
  health-check semantics.
- **`Connection.setTypeMap(Map)`** — silently accepts `null` and empty
  maps (the call HikariCP makes during eviction), throws only for
  non-empty mappings.
- **`Statement.cancel()`** — degraded from `SQLFeatureNotSupportedException`
  to a best-effort no-op so DBeaver / DataGrip query-timeout buttons
  don't crash the UI. Real protocol cancel will follow when Quack
  surfaces it.

Plus 15 new integration tests exercising every fix end-to-end against
a live DuckDB+Quack server (52 tests total, all green).

### Fixed
- `QuackHttpTransport` now iterates every address returned by
  `InetAddress.getAllByName(host)` instead of relying on JDK
  `HttpClient`'s first-address behavior. Hosts like `localhost` that
  resolve to both `127.0.0.1` and `::1` now succeed against a server
  bound to either family — previously a `ConnectException` on the first
  address (IPv4 by default on macOS) aborted the whole request even
  though an IPv6 listener was reachable.
- Error messages no longer say `Quack HTTP request failed: null` when
  the cause has no message; the exception class name is used as a
  fallback. The exhausted-addresses error names every address that was
  tried, including the underlying failure detail.

### Added
- First cut of the JDBC driver for DuckDB's Quack remote protocol.
- `BinaryReader` / `BinaryWriter` for DuckDB's BinarySerializer wire format
  (little-endian uint16 field ids, ULEB128/SLEB128, fixed-width primitives,
  length-prefixed strings/blobs/lists, nested objects terminated by
  `FIELD_END = 0xFFFF`).
- Logical type model and codec covering BOOLEAN, integer family
  (TINYINT…HUGEINT including unsigned), FLOAT/DOUBLE, DECIMAL, VARCHAR/CHAR,
  BLOB/BIT/GEOMETRY, DATE, TIME / TIME_NS / TIME_TZ, TIMESTAMP variants
  (SEC / MS / default µs / NS / TZ), INTERVAL, UUID, ENUM, STRUCT, LIST,
  MAP, ARRAY, plus all `ExtraTypeInfo` variants.
- `DataChunk` decoder supporting **FLAT**, **CONSTANT**, **DICTIONARY**,
  and **SEQUENCE** vector encodings with validity bitmaps. FSST is not
  yet supported.
- Quack protocol message records and `MessageCodec` for `CONNECTION_*`,
  `PREPARE_*`, `FETCH_*`, `APPEND_REQUEST`, `SUCCESS_RESPONSE`,
  `DISCONNECT_MESSAGE`, and `ERROR_RESPONSE`.
- `QuackHttpTransport` over `java.net.http.HttpClient` (JDK 17+).
- JDBC URL parser accepting `jdbc:quack://host[:port][/database][?token=…&tls=…]`.
- `QuackDriver` (auto-registered via `META-INF/services`), `QuackConnection`,
  `QuackStatement`, `QuackPreparedStatement` (client-side `?` interpolation),
  `QuackResultSet`, `QuackResultSetMetaData`.
- `QuackDatabaseMetaData` modeled directly on DuckDB's own JDBC driver so
  DBeaver and other tools that introspect via `getTables` / `getColumns` /
  `getPrimaryKeys` / `getImportedKeys` / `getExportedKeys` / `getIndexInfo` /
  `getTypeInfo` / `getFunctions` see the same shape they would from a
  native DuckDB connection.
- JUnit 5 integration suite that spawns a real `duckdb -unsigned` process,
  installs the Quack extension from `core_nightly`, calls `quack_serve` on
  a random local port, and exercises the driver end-to-end (connect,
  CRUD, multi-chunk fetch, scalar type round-trips, DatabaseMetaData,
  bad-token auth, concurrent connections).
- Unit test coverage for the BinarySerializer round-trip, URI parsing,
  and message encode/decode.

### Pinned versions
- DuckDB CLI: 1.5.2+ (tested with 1.5.2)
- Quack extension: `duckdb/duckdb-quack@daae4826f57986fbb6cc2116316f89c673814b23`
  (2026-05-10, current `main` — no release tags exist yet at the time of
  writing; will be retargeted as the protocol stabilizes for DuckDB 2.0
  in September 2026)

### Known limitations
- The Quack protocol is beta; breaking changes are expected before DuckDB 2.0.
- `PreparedStatement` parameter binding uses client-side literal
  substitution — the protocol's `PREPARE_REQUEST` does not (yet) carry
  bind parameters.
- `APPEND_REQUEST` (vector encoding) is decoder-complete but not yet
  encoder-complete; the driver does not yet expose the append fast-path.
- FSST-compressed vectors and the TIME WITH TIME ZONE wall-clock decode
  are not yet supported.
- Nested types (STRUCT/LIST/MAP/ARRAY) decode to plain Java collections;
  full `java.sql.Array` / `java.sql.Struct` wrapping is on the roadmap.

## [0.1.0] — _planned_

First public release will be tagged once integration tests have been
exercised against a production-deployed Quack server.
