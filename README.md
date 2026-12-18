# quack-jdbc

**A JDBC driver for [DuckDB's Quack remote protocol](https://duckdb.org/docs/current/quack/overview).**

Lets any JVM tool — DBeaver, IntelliJ DataGrip, dbt, Spark, your own
service — connect to a DuckDB server over the Quack wire protocol with a
familiar `jdbc:quack://` URL.

[![Maven Central](https://img.shields.io/maven-central/v/dev.brikk.duckdb/quack-jdbc?label=Maven%20Central&logo=apachemaven&color=blue)](https://central.sonatype.com/artifact/dev.brikk.duckdb/quack-jdbc)
[![Latest Release](https://img.shields.io/github/v/release/brikk/duckdb-quack-jdbc?label=Latest%20Release&logo=github&sort=semver)](https://github.com/brikk/duckdb-quack-jdbc/releases/latest)
[![Download latest jar](https://img.shields.io/badge/download-quack--jdbc.jar-success?logo=java&logoColor=white)](https://github.com/brikk/duckdb-quack-jdbc/releases/latest/download/quack-jdbc.jar)
[![GitHub Repo](https://img.shields.io/badge/github-brikk%2Fduckdb--quack--jdbc-181717?logo=github)](https://github.com/brikk/duckdb-quack-jdbc)
[![License: MIT](https://img.shields.io/badge/License-MIT-yellow.svg)](LICENSE)

> **Status:** Experimental / alpha. Version `0.14.1` supports both Quack v1
> for DuckDB 1.5.x and Quack v3 for released DuckDB 2.0.x.

| DuckDB server | Quack protocol | Verification |
| --- | --- | --- |
| 1.5.5 and released 1.5.6 | v1 | Full integration tests against signed core Quack; 1.5.6 also tested with native `duckdb_jdbc` 1.5.6.0 as an oracle. |
| 2.0.0-alpha45672 | v3 | Full integration tests against signed core Quack `974927a394`; **prerelease only**. |
| 2.0.0-alpha48630 | v3 | Full default suite passed against signed core Quack `e7a9be3f8c`. |
| Released 2.0.0 | v3 | Full version-matched oracle suite passes against signed core Quack `f96420ed46`; see [0.14.0 verification](dev-docs/RELEASE_0.14.0.md). |
| Released 2.0.1 | v3 | Full version-matched oracle suite passes against signed core Quack `3bc63c01f8`; CI pins this server. See [the 2.0.1 compatibility entry](dev-docs/DUCKDB_COMPATIBILITY.md). |

The v1 path remains backwards-compatible with DuckDB 1.5.x's Quack protocol;
other 1.5.x patch releases have not all been separately certified. Version
`0.6.0` supports **v1 only**; use `0.14.1` for both v1 and v3. DuckDB's native
JDBC 2.0.0.0 temporarily reports its new `TUPLE` type as `String`/`Types.OTHER`
because it does not yet map that type. This driver deliberately preserves
positional `Struct`/`Types.STRUCT` for tuples, as it did in 0.8.0; this is an
**intentional native-JDBC parity exception**, not a wire compatibility failure.
Neither protocol needs a custom server extension. See
[DuckDB release compatibility](dev-docs/DUCKDB_COMPATIBILITY.md) for exact revisions,
test scope, and remaining release checks.

The connection handshake selects Quack v1 or v3. A v3 server requires a second
handshake round trip to supply its heartbeat lease; the driver then sends
heartbeats while the connection is open. Queries, indexed FETCH responses,
and bulk `appendChunk` use the selected wire format. A server selecting an
unsupported version (including v2) fails at connect rather than executing
SQL with a mismatched message layout. The v3 implementation was verified with
DuckDB's pinned `duckdb-quack` revisions
[`974927a`](https://github.com/duckdb/duckdb/blob/f2f9329721/.github/config/extensions/quack.cmake),
[`e7a9be3`](https://github.com/duckdb/duckdb/blob/f2ba7850dd/.github/config/extensions/quack.cmake),
released 2.0.0's [`f96420ed`](https://github.com/duckdb/duckdb/blob/v2.0.0/.github/config/extensions/quack.cmake),
and released 2.0.1's [`3bc63c01`](https://github.com/duckdb/duckdb/blob/v2.0.1/.github/config/extensions/quack.cmake).
v3 batches are byte-sized and may contain more rows than the PREPARE inline-row
hint; the driver inlines a first batch to retain JDBC DML/error behavior.
The signed DuckDB 2.0.1 extension and native JDBC 2.0.1.0 oracle are covered
by CI; 2.0.0 was covered by the 0.14.0 verification suite.

## Quickstart

### 1. Start a Quack server (DuckDB v1.5.3+)

```sql
-- in any DuckDB session
INSTALL quack;
LOAD quack;
CALL quack_serve('quack:127.0.0.1:9494', token=>'my-secret-token');
```

The `quack` extension is signed and lives in the **core** repository as
of DuckDB v1.5.3, so no `-unsigned` flag and no `core_nightly` repository
are required. (Earlier `1.5.x` builds need `INSTALL quack FROM core_nightly`
with `duckdb -unsigned`.)

### 2. Add the driver to your project

The examples below use version `0.14.1` (Quack v1 and v3).

**Maven:**

```xml
<dependency>
    <groupId>dev.brikk.duckdb</groupId>
    <artifactId>quack-jdbc</artifactId>
    <version>0.14.1</version>
</dependency>
```

**Gradle:**

```groovy
implementation "dev.brikk.duckdb:quack-jdbc:0.14.1"
```

**Direct jar download** (for DBeaver, DataGrip, or any tool that takes a `.jar`):

| Asset                                                                                                          | Description                                                    |
|----------------------------------------------------------------------------------------------------------------|----------------------------------------------------------------|
| [`quack-jdbc.jar`](https://github.com/brikk/duckdb-quack-jdbc/releases/latest/download/quack-jdbc.jar)            | Latest release — un-versioned filename, always the newest jar  |
| [`quack-jdbc-sources.jar`](https://github.com/brikk/duckdb-quack-jdbc/releases/latest/download/quack-jdbc-sources.jar) | Latest sources jar                                            |
| [`quack-jdbc-javadoc.jar`](https://github.com/brikk/duckdb-quack-jdbc/releases/latest/download/quack-jdbc-javadoc.jar) | Latest javadoc jar                                            |
| [GitHub releases page](https://github.com/brikk/duckdb-quack-jdbc/releases)                                       | All versioned jars + SHA256 checksums for every release        |

### 3. Connect and query

```java
import java.sql.*;
import java.util.Properties;

public class Demo {
    public static void main(String[] args) throws SQLException {
        Properties props = new Properties();
        props.setProperty("token", "my-secret-token");

        try (Connection conn = DriverManager.getConnection(
                     "jdbc:quack://127.0.0.1:9494", props);
             Statement stmt = conn.createStatement();
             ResultSet rs = stmt.executeQuery(
                     "SELECT 42 AS answer, 'hello duckdb' AS greeting")) {
            while (rs.next()) {
                System.out.println(rs.getInt("answer") + " / " + rs.getString("greeting"));
            }
        }
    }
}
```

## Connection URL

```
jdbc:quack://host[:port][/database][?token=…&tls=…]
```

| Property             | Default | Notes                                                                    |
|----------------------|---------|--------------------------------------------------------------------------|
| `host`               | —       | Required.                                                                |
| `port`               | 9494    | Default Quack port.                                                      |
| `database`           | (none)  | URL path selects an existing server catalog with `USE`; unknown catalogs fail connection. |
| `token`              | (none)  | Authentication token. Prefer an indirect token source for shared configs. |
| `password`           | (none)  | Alias for `token`, useful for tools that expose a password field.         |
| `tokenEnv`           | (none)  | Environment variable containing the authentication token.                 |
| `tokenFile`          | (none)  | Local file containing the authentication token.                           |
| `tls`                | false   | `true` → use `https://` for the underlying HTTP transport.                |
| `useEncryption`      | false   | Alias for `tls` (matches the gizmosql-jdbc-driver convention).            |
| `connectTimeout`     | 10      | HTTP connect timeout, as seconds or an ISO-8601 duration like `PT5S`.     |
| `requestTimeout`     | 60      | Per-request HTTP timeout, as seconds or an ISO-8601 duration like `PT30S`. |
| `maxResponseBytes`   | 67108864 | Maximum HTTP response body bytes (64 MiB); positive integer. |
| `maxDecodedBytes`    | 268435456 | Per-message decoded allocation budget (256 MiB); positive long. |
| `maxNestingDepth`    | 64       | Maximum active decoder nesting frames; integer from 1 to 128. |
| `httpHeader.<Name>`  | (none)  | Extra HTTP header sent with every request (proxy/LB auth). Repeatable. Properties only — rejected on the URL. |

These options can be set on the URL or via `java.util.Properties` passed
to `DriverManager.getConnection`. URL values take precedence. Token
resolution checks `token`, then `password`, then `tokenEnv`, then
`tokenFile`.

`tokenEnv` and `tokenFile` are the exception: they are only accepted via
`Properties` (or a tool's driver-properties panel) and are rejected if
they appear on the URL. A pasted or shared URL must not be able to read
a local secret and send it to whatever host the URL names.

`tls` and its alias `useEncryption` accept `true/false`, `1/0`, `yes/no`,
or `on/off`, case-insensitively with surrounding ASCII whitespace ignored.
Unrecognized nonblank values fail connection setup rather than selecting
plaintext. Missing or blank values retain the existing `false` behavior.
The `tls` key takes precedence over `useEncryption`; URL values take precedence
over connection Properties for the same key.

### Basic timeout configuration

The built-in HTTP transport reads `connectTimeout` and `requestTimeout`
directly from the JDBC URL or connection properties:

```java
try (Connection conn = DriverManager.getConnection(
        "jdbc:quack://127.0.0.1:9494?token=my-secret-token&connectTimeout=5&requestTimeout=30")) {
    // use the connection normally
}
```

The same options can be supplied with `Properties`:

```java
Properties props = new Properties();
props.setProperty("token", "my-secret-token");
props.setProperty("connectTimeout", "5");
props.setProperty("requestTimeout", "PT30S");

try (Connection conn = DriverManager.getConnection("jdbc:quack://127.0.0.1:9494", props)) {
    // use the connection normally
}
```

### Response and decoding limits

The built-in HTTP transport bounds each response body, including chunked
responses. The decoder shares one allocation budget across all columns,
chunks, nested types, and compressed-vector expansion in that message.
Nesting frames include wire objects and inline compressed vectors, not just
SQL type depth. Oversized or malformed inputs fail instead of allocating
from unchecked lengths. Bodies close on failure and are not replayed.

`maxDecodedBytes` is conservative accounting for arrays, scalar objects,
strings, nested containers, and intermediate allocations, not an exact JVM
heap measurement. Fixed-width scalar conversion costs are type-specific and
charged only for non-null materializations; array storage is charged for every
row. Compressed projections charge their source values once, and SEQUENCE
charges its actual int64 conversion path. Valid but very large messages may
still exceed these defaults.

**Starting in 0.13.0:** INTEGER/BIGINT sequences and primitive BOOLEAN/
numeric constants now retain compact descriptors instead of expanded row arrays.
Their decode budget reflects that storage. Other encodings and object-valued
constants retain their previous eager behavior and limits; a small serialized
batch still is not a general decoded-memory bound. JDBC values/metadata remain
unchanged. Low-level DecodedVector callers must allow compact variants rather
than assume numeric array backing. See [large-result scope and remaining work](dev-docs/BIG_RESULTS_TODO.md).

Tune both byte limits for the available heap and concurrent connections;
HTTP buffering/copies and application-retained results use additional memory.
These are per-message limits, not a process-wide memory cap. They do not fix
the separate whole-response deadline limitation of `requestTimeout`.

Existing low-level constructors and `MessageCodec.decode(byte[])` use the
default limits. Low-level callers can supply a `DecodeLimits` to
`BinaryReader`, `MessageCodec.decode`, or the five-argument HTTP transport
constructor. Fully custom transports must enforce their own body limit and
pass `uri.decodeLimits()` to decoding if they want connection overrides.

### Server database invalidation

When a Quack v3 error explicitly sets `must_invalidate`, the driver marks that
session unusable and stops its heartbeats. Subsequent server operations fail
locally; `Connection.isValid(...)` returns `false` without a network probe.
The driver does not reconnect or replay SQL. Close the connection and open a
new one after the server is restarted. `isClosed()` still reflects explicit
closure, not invalidation; closing an invalidated connection sends no request.
Ordinary query errors and legacy errors without the flag do not invalidate
the session. The original `QuackServerException` (retained in the JDBC cause chain)
retains `getExceptionType()`, `getExtraInfo()`, and `mustInvalidate()`.

### Load-balancer affinity in 0.15.0

A Quack session lives on one server process, so behind a balancer with several
replicas every request of a connection must reach the replica that answered
its `CONNECTION_REQUEST`. The driver keeps that affinity itself:

- Cookies the balancer sets (`Set-Cookie`, on any response status) are stored
  per connection and returned in `Cookie` on every later request, including
  FETCH, SEND_DATA, heartbeats, CANCEL and DISCONNECT. Covers ALB, Azure
  Container Apps, Cloud Run and similar cookie-based stickiness.
- `X-Quack-Connection-Id: <id>` is sent once the id is known, for proxies that
  hash on a header.

The first request of a connection carries neither, so new connections are
placed freely. The jar is never shared between connections or persisted, and
honors a cookie's own Max-Age/Expires (at most 20 cookies, 4 KiB each). A static
`httpHeader.Cookie` is merged in; a balancer cookie of the same name wins. The
same behavior is proposed for DuckDB's own Quack client in
[duckdb-quack#297](https://github.com/duckdb/duckdb-quack/pull/297). A custom
`HttpClient` with its own `CookieHandler` would send its cookies in addition;
leave cookie handling to the driver.

### Safer address fallback in 0.13.1

Plain HTTP tries another resolved address only after a genuine connection failure
(`ConnectException` or `HttpConnectTimeoutException`). Since 0.13.1,
`ClosedChannelException` is not retried: a server may already have accepted the
POST, so retrying could execute a write twice or advance a FETCH twice. The
original failure is surfaced; do not automatically replay uncertain SQL.
HTTPS continues to use its original hostname and single candidate. Response-body
failures, CANCEL/DISCONNECT budgets and existing cleanup behavior are unchanged.

### Early result close in 0.12.1

Closing a result with an unfinished server stream now **finishes** it before
another statement or APPEND can supersede it. This fixes silent transaction
aborts after legal early closes, such as reading the first row of a `LIMIT 1`
probe. If PREPARE included all rows but reported more work, close usually needs
one terminal FETCH; `needsMoreFetch=false` needs none.

Unread batches are fetched and discarded synchronously in both commit modes,
retaining at most one batch at a time (subject to the existing per-message decode
limits). There is no aggregate drain deadline or row bound: close can take as long
as the remaining query and transfer. Normal per-request timeouts still apply;
heartbeats and explicit `Statement.cancel()` remain available while ResultSet.close
is fetching. Close itself never sends CANCEL or replays SQL. Cancel can still abort
a manual transaction and requires caller-managed rollback.

A closing FETCH failure is reported as `SQLException`, including implicit close
on statement re-execution, `getMoreResults`, and Statement.close. The result is
locally closed and a failed FETCH is not retried. Roll back after server errors;
discard the connection after an uncertain transport/decode failure rather than
automatically retrying SQL. Connection.close does not drain results and retains
its separate bounded DISCONNECT behavior.
Callers using concrete QuackResultSet/QuackStatement types may now need to handle
the declared SQLException on close/getMoreResults, as JDBC interface callers
already do.

### Lifecycle behavior in 0.11.0

These changes were added in **0.11.0** and are not present in 0.10.0:

- `Statement.cancel()` sends a UUID-targeted Quack v3 CANCEL concurrently with
  PREPARE/FETCH. Cancelled execution and result consumption fail with SQL state
  `57014`, including already-buffered rows. Cancelling an older statement cannot
  cancel a newer one. v1 explicitly reports unsupported cancellation.
- If cancellation cannot be confirmed, the session is closed, not reconnected.
  This includes a pinned-server race when CANCEL arrives before PREPARE installs
  its UUID. Confirmed cancellation normally permits reuse, but transaction commit
  or rollback remains the caller's responsibility. Concurrent execution of multiple
  statements on one connection is not a general thread-safety guarantee.
- v3 requests one initial batch using an inline-row hint of `1`. The server counts
  actual rows but drains whole batches before checking the hint. A compressed range
  can still fit millions of rows into one batch; use the server's
  `quack_target_batch_bytes` setting when smaller wire batches are required.
  The driver neither changes that setting implicitly nor raises decode limits.
- Close stops heartbeats and spends at most approximately two seconds on DISCONNECT,
  including response-body consumption, independently of the general query timeout.
  No teardown retry is made. A custom transport must honor interruption to release
  its underlying I/O; the driver's teardown worker is daemonized.

### Bounded cancellation in 0.11.1

Version 0.11.0 uses the general request timeout while waiting for a
CANCEL acknowledgement. Version 0.11.1 bounds the entire statement CANCEL
operation to approximately two seconds, including stalled response bodies and
custom transport waits. Unconfirmed cancellation closes the connection using
the separate two-second DISCONNECT budget, so both lost acknowledgements fail
closed in approximately four seconds plus scheduling overhead. No SQL or control
request is replayed, and normal query timeouts are unchanged.

Custom transports should honor interruption; otherwise their daemon control
workers may outlive the caller until the custom I/O returns. The original query's
already-in-flight response is not forcibly aborted by this control deadline and
may remain blocked until delivery resumes; general whole-body query deadlines
remain separate work. A closed client connection does not establish the final
server-side outcome of uncertain SQL, so do not automatically retry it.

### Safer token configuration

For desktop tools such as DataGrip, avoid putting `token=...` directly
in the JDBC URL. URLs and plain driver properties are easy to copy, log,
or commit by accident.

Prefer `tokenFile` or `tokenEnv`, set as driver properties (not on the
URL), for shared desktop-tool configurations:

```text
tokenFile=/Users/alice/.config/quack/prod.token
```

or:

```text
tokenEnv=QUACK_TOKEN
```

The token is read at connection time and used for the connection
handshake, but the token itself does not need to be stored in the data
source.

`QuackUri.toString()` is a redacted summary: it exposes only port and TLS
state, not arbitrary string fields or property names/values. Local URL,
timeout, token-source, and extra-header validation errors omit submitted
values and do not retain input-bearing parser exceptions. Operational
accessors still return the original configuration so authentication works.
Do not log those accessors, raw URLs/Properties, or protocol request objects.
Server/query errors and diagnostics from directly supplied custom transport
endpoints are not a general-purpose secret-redaction boundary.

### Fully custom HTTP transport

Applications that need to customize the HTTP layer can bypass
`DriverManager` and pass a transport factory to `QuackDriver`. The factory
receives the same parsed `QuackUri`, so URL parameters and connection
properties are available to custom transports too:

```java
QuackDriver driver = new QuackDriver();
try (Connection conn = driver.connect(
        "jdbc:quack://127.0.0.1:9494?token=my-secret-token&connectTimeout=5&requestTimeout=30",
        new Properties(),
        uri -> {
            HttpClient httpClient = HttpClient.newBuilder()
                    .connectTimeout(uri.connectTimeout())
                    .build();
            return new QuackHttpTransport(uri.httpUri(), httpClient, uri.requestTimeout(),
                    uri.extraHttpHeaders(), uri.decodeLimits());
        })) {
    // use the connection normally
}
```

Fully custom `QuackTransport` implementations that encode or decode messages
must override `setProtocolVersion(long)` and use the negotiated version in
`MessageCodec.encode` / `decode`. Wrappers around `QuackHttpTransport` must
forward the callback; its default no-op is only suitable for transports that
do not interpret the wire format. Otherwise v3 messages may be decoded as v1.

## Required Verification

CI uses stock signed core extensions and runs the full oracle profile with
required fixtures. To reproduce:

```bash
QUACK_IT_DUCKDB=/path/to/duckdb \
mvn --batch-mode --no-transfer-progress -Poracle -Dquack.it.required=true verify
```

Required mode fails on missing CLI or oracle dependencies;
CI also rejects missing or skipped integration reports. Fixture logs record
actual server/extension identities and verify signed core loading. Optional local
test runs retain auto-skipping when their fixture is unavailable.

Snapshots publish only after that CI run's verification succeeds, from the exact
tested commit. To retry publication manually, run the **CI** workflow on `main`;
it repeats verification before deploying. Pull requests, other branches, and
non-SNAPSHOT project versions do not publish snapshots. Stable releases remain
triggered by version-tag pushes.

## DBeaver

`quack-jdbc` implements the full JDBC `DatabaseMetaData` surface that
DBeaver uses for catalog browsing, modeled query-for-query on DuckDB's
own JDBC driver. That means:

- Catalog / schema / table / view listing
- Column types, nullability, defaults, comments
- Primary keys
- Imported / exported / cross-reference foreign keys
- Index listing (per index; column-level expansion is a DuckDB limitation)
- `getTypeInfo`, `getFunctions`

Register the driver in **DBeaver → Database → Driver Manager**:

| Field                 | Value                                                |
|-----------------------|------------------------------------------------------|
| Driver Name           | DuckDB (Quack)                                       |
| Driver Type           | Generic                                              |
| Class Name            | `com.gizmodata.quack.jdbc.sql.QuackDriver`          |
| URL Template          | `jdbc:quack://{host}[:{port}]/[{database}]`         |
| Default Port          | `9494`                                               |
| Driver Files          | `quack-jdbc-<version>.jar`                          |

Add `tokenFile` or `tokenEnv` as connection properties for safer shared
configuration. For quick local testing, `token` and `password` are also
supported.

## Building from source

```bash
mvn package
```

Produces `target/quack-jdbc-<version>.jar` with no runtime dependencies
(uses JDK 17 `java.net.http.HttpClient`). On release tags, CI also
publishes an un-versioned `quack-jdbc.jar` to the GitHub release so tools
that want "the latest jar" can fetch a stable URL.

## Testing

```bash
mvn test                       # unit + integration tests
mvn -Dtest='!*Integration*' test   # unit only (no duckdb required)
mvn -Poracle test              # also run the duckdb-jdbc parity suite
```

Integration tests spawn a real DuckDB CLI as a Quack server and exercise
the driver end-to-end: connection handshake, CRUD, multi-chunk fetches,
scalar and nested type round-trips, `DatabaseMetaData` listings, bad-token
auth, concurrent connections, and more. They auto-skip when `duckdb` is not
on PATH. Override the binary with `QUACK_IT_DUCKDB=/path/to/duckdb`.

The `oracle` profile adds `duckdb_jdbc` as a test-only dependency and runs
the parity suite that compares `ResultSetMetaData`/`getObject` behavior
against DuckDB's own JDBC driver. It is off by default so a plain
`mvn test` needs no native DuckDB JDBC library.

## Design

```
codec/      BinaryReader/Writer — DuckDB BinarySerializer (LE uint16 field ids,
            ULEB128/SLEB128 ints, length-prefixed strings/blobs/lists,
            objects terminated by FIELD_END = 0xFFFF)
type/       Logical type model and codec (full DuckDB type system)
message/    Quack message records, MessageCodec, DataChunk vector decoder
            (FLAT / CONSTANT / DICTIONARY / SEQUENCE encodings)
transport/  QuackUri parser, QuackHttpTransport (POST /quack via JDK HttpClient)
sql/        java.sql.* surface (Driver, Connection, Statement,
            PreparedStatement, ResultSet, ResultSetMetaData, DatabaseMetaData,
            with Skeletal* bases that throw SQLFeatureNotSupportedException
            for the parts we don't yet implement)
```

The `codec/type/message/transport` layers are reusable for an ADBC driver
in Go (or any other language); a companion `quack-adbc` is on the
GizmoData roadmap.

## Compatibility notes

- **Affected-row classification since 0.12.0:** triggered writes can return a
  numeric `count_star()` column. Non-RETURNING DML now reports that wire value as
  its JDBC update count. SELECT counts and RETURNING remain ResultSets regardless
  of count-like column aliases. The driver checks SQL context without executing
  probes or replaying writes. Unknown and multi-statement SQL text conservatively
  retains its wire ResultSet because Quack does not provide a statement-kind tag.
- DataChunk vector encodings supported: **FLAT**, **CONSTANT**,
  **DICTIONARY**, **SEQUENCE**. **FSST** is not yet supported.
- Integer JDBC mappings preserve the logical range: UTINYINT, USMALLINT,
  and UINTEGER use SMALLINT, INTEGER, and BIGINT respectively. UBIGINT,
  HUGEINT, and UHUGEINT use `Types.OTHER` and return `BigInteger` from
  `getObject`, including small values and elements of nested types.
  Use `getObject` or `getBigDecimal` to retain their full range; explicit
  primitive getters can narrow values. Precision reports the actual decimal
  capacity (20/39/39 digits for UBIGINT/HUGEINT/UHUGEINT), deliberately
  differing from native duckdb-jdbc 1.5.5.0's undercounts (19/38/38).
- Nested types (STRUCT / LIST / MAP / ARRAY) are wrapped for JDBC:
  `getObject` returns a `java.sql.Array` for LIST/ARRAY, a `java.sql.Struct`
  for STRUCT, and a `java.util.Map` for MAP, matching DuckDB's own JDBC
  driver. `getColumnTypeName` reports the full element type
  (`INTEGER[]`, `DECIMAL(5,2)[]`, `STRUCT(a INTEGER, b VARCHAR)`,
  `MAP(INTEGER, VARCHAR)`, `ENUM('x', 'y')`, ...).
  - Only the top-level column is wrapped: nested elements *inside* a
    LIST/ARRAY/STRUCT/MAP remain plain `java.util.List` / `java.util.Map`
    values rather than being recursively wrapped as `java.sql.Array` /
    `java.sql.Struct` the way duckdb-jdbc does.
- Unnamed STRUCTs (tuples such as `row(1, 2)`) preserve attributes by position.
  The wire layer and nested values use `java.util.List`; named STRUCTs retain
  their field-name maps. APPEND accepts exact-length lists for unnamed STRUCTs
  and maps for named STRUCTs. Top-level tuples still return `java.sql.Struct`.
- `getColumnClassName` describes the existing returned classes: `QuackArray`,
  `QuackStruct`, `LinkedHashMap`, and `Long` for packed TIMETZ values. This does
  not introduce recursive nested wrapping or an OffsetTime representation.
- Prepared-statement parameters use client-side literal substitution.
  Native parameter binding will follow once the Quack protocol surfaces
  bind parameters (`PREPARE_REQUEST` currently carries only the SQL text).
  Prepared SQL containing Unicode whitespace that DuckDB normalizes before
  lexing (such as nonbreaking spaces) is rejected to avoid ambiguous marker
  boundaries. Use ASCII whitespace in SQL; parameter values may contain
  those Unicode characters.
- Every real prepared-statement marker must be bound before execution or
  `addBatch()`. Bind SQL NULL explicitly with `setNull` or a supported null
  setter value; an unbound marker is not NULL. Indices are one-based and must
  not exceed the marker count. `clearParameters()` removes current bindings
  without changing queued batches. `getMetaData()` may probe missing values
  as NULL but does not bind them for subsequent execution.
- Length-bearing ASCII, binary, and character stream setters consume exactly
  the declared length, leave remaining input untouched, and report premature EOF.
  Negative lengths are invalid; lengths above `Integer.MAX_VALUE` are explicitly
  unsupported by the current in-memory binding implementation. Caller streams
  are not closed. Array/Blob slice indices are checked before narrowing to int.
- Statement and prepared-statement batches stop at the first SQL error.
  `BatchUpdateException.getUpdateCounts()` contains only the successful
  execution prefix, including genuine zero-row updates; the failed command
  and unattempted suffix are absent. The submitted batch is cleared after
  success or a SQL execution failure. Counts do not imply commitment: manual
  transactions still require commit or rollback.
- Non-null BIGNUM, TYPE, and AGGREGATE_STATE values are explicitly unsupported
  on decode and APPEND, including nested values. Their physical VARCHAR storage
  is binary, not text. BIGNUM reports `Types.OTHER`; nulls and empty results remain
  usable. Use `CAST(value AS VARCHAR)` in SQL to retrieve BIGNUM as decimal text.
  VARCHAR/CHAR/JSON text and BLOB/BIT/GEOMETRY raw-byte representations are unchanged.
- The `APPEND_REQUEST` fast-path encodes scalar and nested
  (STRUCT / LIST / ARRAY / MAP) DataChunks, so `QuackConnection.session()
  .appendChunk(...)` can bulk-load nested data. Appends through a JDBC
  connection's session honor its auto-commit mode and participate in its
  commit/rollback. Independently created `QuackSession` instances retain
  caller-managed transaction behavior.

### Calendar-aware temporal values

Since 0.11.0, `TIMESTAMPTZ_NS` support returns exact UTC `OffsetDateTime` values and
reports `TIMESTAMPTZ_NS` / `Types.TIMESTAMP_WITH_TIMEZONE` metadata with scale 9.
Negative nanoseconds, NULLs, finite int64 endpoints, and binary APPEND are supported;
infinities fail explicitly, as with other temporal types. This does not change the
existing microsecond precision of interpolated prepared timestamp literals.

Timestamp APPEND checks the final wire-unit value rather than an intermediate
seconds product. It rejects overflow and infinity-sentinel collisions while
preserving finite signed-min payloads and existing sub-unit truncation.

DATE and timestamp infinities are explicitly unsupported as Java temporal
values. TIME/TIME_NS outside `00:00 <= value < 24:00`, including `24:00`, and
timestamps outside Java's representable range also fail rather than normalize.
Cast such values to VARCHAR in SQL when their textual representation is needed.
Null validity is checked before payload conversion; a signed-min payload with
validity set remains finite where representable. TIMETZ still returns its
existing lossless packed `Long`, not a new OffsetTime representation.

Since 0.14.0, `ResultSet` getters never coerce silently: `getBoolean` accepts
booleans, numbers and the strings `true/t/1` and `false/f/0` (case-insensitive);
`getBigDecimal`, `getDate`, `getTime` and `getTimestamp` accept matching
temporal/numeric values or their strict textual form. Anything else throws
`SQLException` rather than returning `false` or an unchecked exception.

The `Calendar` overloads of `getDate`, `getTime`, `getTimestamp`, `setDate`,
`setTime`, and `setTimestamp` use the supplied timezone for supported temporal
conversions. Zone-less timestamps are interpreted in that timezone on reads;
timestamp instants are projected into local SQL fields on binds. Reading a
`TIMESTAMPTZ` as `Timestamp` always preserves its instant, regardless of Calendar
or server timezone. Binding a `Timestamp` still produces SQL `TIMESTAMP`, not
`TIMESTAMPTZ`; a subsequent server-side cast uses the server session timezone.

Calendar-aware Date reads use local midnight. Time reads use local 1970-01-01
as the date anchor, not the Calendar's current date. The Calendar provides its
actual timezone rules and leniency; SQL fields remain proleptic Gregorian even
with a non-Gregorian Calendar. Lenient reads advance through DST gaps; strict
Calendars reject nonexistent local times with `SQLException`. Ambiguous times
use the later occurrence. Caller-owned Calendars and values are not mutated.

Timestamp reads preserve nanoseconds, while timestamp literals retain the
driver's existing microsecond precision. Calendar-aware Time conversions retain
milliseconds; use `LocalTime` via `getObject` for full fractional precision.
A null Calendar delegates to the existing no-Calendar overload unchanged.
These semantics deliberately differ from native duckdb-jdbc 1.5.5.0's ignored
Date/Time calendars, lost timestamp bind fractions, and shifted TIMESTAMPTZ reads.

## Credits

- Wire-format codec ported clean-room from
  [`@quack-protocol/sdk`](https://github.com/tobilg/quack-protocol) by Tobi (MIT)
- `DatabaseMetaData` queries modeled on
  [`duckdb/duckdb-java`](https://github.com/duckdb/duckdb-java)'s
  `DuckDBDatabaseMetaData` (MIT)
- Many thanks to the DuckDB team for shipping a refreshingly small remote
  protocol

## License

[MIT](LICENSE) — see `LICENSE` for the full text plus attribution.

## Contributing

Issues and PRs welcome at <https://github.com/brikk/duckdb-quack-jdbc>.
See [CLAUDE.md](CLAUDE.md) for contributor notes (layout, conventions,
DBeaver-compat expectations).
