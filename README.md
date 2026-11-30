# java-event-listener

Java 17 / Spring Boot 3 service that tracks ERC-20 `Transfer` and `Approval`
events over a live WebSocket subscription or periodic RPC polling, persists
them to Postgres, and exposes REST APIs to query stored events and to backfill
missed ranges via RPC (`eth_getLogs`).

> **A note on how the WebSocket path got here:** this went through two
> earlier designs before landing here. First, a filter-based subscription
> (`web3j` `ethLogFlowable`, i.e. `eth_newFilter` + `eth_getFilterChanges`
> polling over the socket) — a free/public WS endpoint (publicnode.com)
> silently dropped the server-side filter after ~60 seconds with no error
> surfaced to trigger recovery, so the listener would go quiet with no way
> to detect it. That was replaced with short-interval `eth_getLogs` polling,
> which worked but isn't really "WebSocket." The current design uses a
> **native `eth_subscribe("logs", ...)` push subscription** instead — the
> mechanism WebSocket subscriptions are actually built for — which has no
> server-side filter state to lose in the first place. See "Design notes"
> below.

## Features

- **Startup historical sync** — on boot, catches up from the last processed
  block (persisted in `sync_checkpoint`), or `ETHEREUM_START_BLOCK` on a first
  run, up to the current chain head, fetching `eth_getLogs` in batches of
  `ETHEREUM_SYNC_BATCH_SIZE` (default 99) blocks at a time.
- **Live WebSocket subscription** — once caught up, opens a native
  `eth_subscribe("logs", ...)` push subscription for the configured
  contract(s); the node pushes matching logs over the socket as they happen,
  with no polling and no server-side filter state involved.
- **Configurable live strategy** — select `WEBSOCKET` (default) or `POLLING`
  with `ETHEREUM_LISTENER_STRATEGY`. Polling uses `eth_getLogs` on the HTTP
  RPC endpoint at the configured `ETHEREUM_POLLING_INTERVAL_MS`.
- **Auto-reconnect + gap-fill** — any connection or subscription failure
  reconnects with exponential backoff (`ethereum.listener.reconnect.*`).
  Since a push subscription only covers logs from the moment it's
  established, every (re)connect immediately runs an RPC gap-fill catch-up
  for whatever happened while disconnected, so nothing is missed across a
  reconnect.
- **Retry on writes/RPC calls** — DB writes and `eth_getLogs`/`eth_blockNumber`
  calls are wrapped with Spring Retry (`@Retryable`, exponential backoff, 5
  attempts).
- **Idempotent persistence** — a unique constraint on
  `(transaction_hash, log_index)` guarantees events are never duplicated,
  whether they arrive via the live subscription, a gap-fill, the startup
  sync, or a manual backfill.
- **GET API** — paginated, filterable query over stored events.
- **POST API** — backfills a block range via RPC, storing only events not
  already present in the DB (large ranges are chunked automatically).

## Requirements

- Java 17
- Maven 3.9+
- PostgreSQL 13+
- An Ethereum RPC provider with an HTTP endpoint (`https://...`) for
  `eth_getLogs`/`eth_blockNumber` and, when using `WEBSOCKET`, a WebSocket
  endpoint (`wss://...`) for the live subscription — e.g. Alchemy, Infura,
  QuickNode, publicnode.com, or your own node.

## Configuration (environment variables)

| Variable | Required | Description |
|---|---|---|
| `ETHEREUM_WS_URL` | for `WEBSOCKET` | WebSocket RPC URL used for the `eth_subscribe` push subscription, e.g. `wss://eth-mainnet.g.alchemy.com/v2/<key>` |
| `ETHEREUM_RPC_URL` | yes | HTTP RPC URL used for `eth_getLogs`/`eth_blockNumber` (sync, backfill, gap-fill, and polling), e.g. `https://eth-mainnet.g.alchemy.com/v2/<key>` |
| `ERC20_CONTRACT_ADDRESS` | yes | ERC-20 contract address to track. Comma-separate for multiple contracts. |
| `DB_URL` | yes | JDBC URL, e.g. `jdbc:postgresql://localhost:5432/event_listener` |
| `DB_USERNAME` | yes | Postgres username |
| `DB_PASSWORD` | yes | Postgres password |
| `SERVER_PORT` | no | HTTP port (default `8080`) |
| `ETHEREUM_LISTENER_ENABLED` | no | Set `false` to disable the startup sync and live listener (backfill/GET APIs still work). Default `true`. |
| `ETHEREUM_LISTENER_STRATEGY` | no | Live event strategy: `WEBSOCKET` (default) or `POLLING`. |
| `ETHEREUM_POLLING_INTERVAL_MS` | no | Delay between live RPC polling cycles when strategy is `POLLING` (default `5000`). |
| `ETHEREUM_RECONNECT_INITIAL_DELAY_MS` | no | Initial WebSocket reconnect delay (default `2000`) |
| `ETHEREUM_RECONNECT_MAX_DELAY_MS` | no | Max WebSocket reconnect delay (default `60000`) |
| `ETHEREUM_RECONNECT_MULTIPLIER` | no | Backoff multiplier (default `2.0`) |
| `ETHEREUM_BACKFILL_MAX_RANGE` | no | Max blocks fetched per `eth_getLogs` call before chunking, for the `POST /backfill` API (default `5000`) |
| `ETHEREUM_START_BLOCK` | no | Block to start the startup historical sync from **on a first run only** (no effect once a checkpoint is stored — see below). If unset and no checkpoint exists, sync is skipped and the live listener starts from the current chain head. |
| `ETHEREUM_SYNC_BATCH_SIZE` | no | Blocks fetched per `eth_getLogs` call during the startup historical sync and gap-fill (default `99`) |

Create the database first: `CREATE DATABASE event_listener;` — the schema
itself is created automatically by Flyway on startup
(`src/main/resources/db/migration/V1__create_erc20_events_table.sql`,
`V2__create_sync_checkpoint_table.sql`, `V3__add_event_source_column.sql`).

### Event source tracking + logging

Every stored event has a `source` column recording how it was discovered:
`WEBSOCKET` (pushed live), `LIVE_POLL` (periodic RPC polling or an RPC
gap-fill around a WebSocket connect/reconnect), `STARTUP_SYNC`, or `BACKFILL`.
It's returned in the `GET /api/v1/events` response and filterable via
`?source=WEBSOCKET`.

Whenever a *new* event is saved (i.e. not a duplicate of one already in the
DB), it's logged at INFO with full details, e.g.:

```
New TRANSFER event via WEBSOCKET: contract=0x... from=0x... to=0x... value=1000000 block=18950000 tx=0x... logIndex=3
```

### How the startup sync + checkpoint + live listener work together

1. On boot, the app reads `sync_checkpoint` for the last block it fully
   processed. If present, it resumes from `last_processed_block + 1`.
2. If there's no checkpoint yet (first run), it starts from
   `ETHEREUM_START_BLOCK` instead. If that's also unset, the historical sync
   is skipped entirely.
3. It pages forward to the current chain head in `ETHEREUM_SYNC_BATCH_SIZE`-block
   batches via `eth_getLogs`, saving new events and advancing the checkpoint
   after every batch (so a crash mid-sync resumes near where it left off,
   not from scratch).
4. Once caught up, the configured live strategy starts. In `WEBSOCKET` mode,
   the subscription opens and, immediately after it's confirmed active, a
   gap-fill catch-up runs for
   `[checkpoint+1, currentLatest]` to close whatever small window exists
   between the sync finishing and the subscription actually going live —
   any overlap with events the subscription itself delivers is harmless
   (de-duplicated by the unique constraint).
5. In `POLLING` mode, the listener repeatedly fetches blocks after the
   checkpoint using `eth_getLogs` at the configured polling interval. If there
   is no checkpoint or start block on the first run, it records the current
   chain head as the baseline and begins polling from the next block.
6. In `WEBSOCKET` mode, matching logs are pushed over the socket as they
   occur. If the connection drops, it reconnects with exponential backoff and
   runs another gap-fill catch-up as step 4 describes.

## Running

```bash
$env:DB_URL = "jdbc:postgresql://localhost:5432/event_listener"
$env:DB_USERNAME = "postgres"
$env:DB_PASSWORD = "password"
$env:ETHEREUM_WS_URL = "wss://ethereum-sepolia-rpc.publicnode.com"
$env:ETHEREUM_RPC_URL = "https://ethereum-sepolia-rpc.publicnode.com"
$env:ERC20_CONTRACT_ADDRESS = "0x035ffC478e29d75f4e3bBe0907a8290139EB4F8A"   # example: USDT
$env:ETHEREUM_START_BLOCK = 12124665

mvn spring-boot:run
```

or build and run the jar:

```bash
mvn -DskipTests package
java -jar target/java-event-listener-0.1.0.jar
```

## API

### `GET /api/v1/events`

List stored events, newest block first.

Query params (all optional): `eventType` (`TRANSFER` | `APPROVAL`),
`source` (`WEBSOCKET` | `LIVE_POLL` | `STARTUP_SYNC` | `BACKFILL`),
`contractAddress`, `fromAddress`, `toAddress`, `fromBlock`, `toBlock`,
`page` (default `0`), `size` (default `20`, max `200`).

```bash
curl "http://localhost:8080/api/v1/events?eventType=TRANSFER&page=0&size=50"
```

```json
{
  "content": [
    {
      "id": 1,
      "eventType": "TRANSFER",
      "contractAddress": "0xdac17f958d2ee523a2206206994597c13d831ec",
      "fromAddress": "0x...",
      "toAddress": "0x...",
      "value": "1000000",
      "blockNumber": 18950000,
      "blockHash": "0x...",
      "transactionHash": "0x...",
      "logIndex": 3,
      "removed": false,
      "source": "WEBSOCKET",
      "createdAt": "2026-01-01T12:00:00Z"
    }
  ],
  "page": 0,
  "size": 50,
  "totalElements": 1,
  "totalPages": 1,
  "last": true
}
```

### `POST /api/v1/events/backfill`

Fetches `Transfer`/`Approval` logs for a block range via `eth_getLogs` and
stores any events not already in the DB. Ranges larger than
`ETHEREUM_BACKFILL_MAX_RANGE` are chunked automatically.

```bash
curl -X POST http://localhost:8080/api/v1/events/backfill \
  -H "Content-Type: application/json" \
  -d '{"fromBlock": 18950000, "toBlock": 18950100}'
```

Optionally override the contract address(es) for this call only:

```json
{"fromBlock": 18950000, "toBlock": 18950100, "contractAddresses": ["0x..."]}
```

Response:

```json
{
  "fromBlock": 18950000,
  "toBlock": 18950100,
  "contractAddresses": ["0xdac17f958d2ee523a2206206994597c13d831ec7"],
  "logsFetched": 42,
  "eventsSaved": 40,
  "eventsAlreadyPresent": 2,
  "eventsSkippedUndecodable": 0
}
```

## Design notes

- `src/main/resources/artifacts/ERC20.json` is the source of truth for the
  ERC-20 ABI. `mvn compile` (or `mvn test` / `mvn package`) runs Web3j 4.12.3
  code generation and compiles the wrapper in
  `target/generated-sources/web3j`. No Solidity compiler is needed; the
  nonexistent `src/main/solidity-none` input is intentional.
- The generated `ERC20` wrapper decodes Transfer and Approval logs.
  `Erc20EventMapper` maps its typed responses to the existing ERC-20 model.
  The same mapping supplies topics for both WebSocket
  and RPC filters, so there are no separate handwritten ABI definitions or
  topic hashes. Approval's owner/spender map to fromAddress/toAddress.
  Event types are strings derived from ABI event names, uppercased for
  compatibility with existing stored rows and API responses; no separate
  event-type enum is maintained. The `eventType` query parameter uses these
  exact strings; an unknown name returns no matching events.
  Malformed known events fail explicitly instead of storing a zero value.
  ABI changes require rebuilding; arbitrary event storage is not supported
  by the ERC-20-specific schema.
- `Erc20EventSyncOrchestrator` runs once on `ApplicationReadyEvent`, on a
  background thread (so the HTTP API is available immediately even during a
  long catch-up). It drives the historical sync via `Erc20CatchUpService`,
  then calls `Erc20EventListenerService.start()` to launch the configured strategy.
- `Erc20EventListenerService` opens a native `eth_subscribe("logs", ...)`
  WebSocket subscription (`WebSocketService.subscribe(...)` directly, not
  web3j's filter-based `ethLogFlowable`) — the node pushes matching logs
  over the open socket as they occur, with no `eth_newFilter` state on the
  server to silently expire. With the default `WEBSOCKET` strategy, on any
  connection/subscription failure it
  reconnects with exponential backoff (`ethereum.listener.reconnect.*`,
  capped at `max-delay-ms`), and after every successful (re)connect it runs
  `Erc20CatchUpService` once more as a gap-fill, since a push subscription
  only covers logs from the moment it's active onward.
- `Erc20CatchUpService` is the shared "page forward from checkpoint to chain
  head in batches" loop, used both by the one-time startup sync and by the
  listener's gap-fill — so a large backlog is handled identically whichever
  one discovers it.
- `SyncCheckpointService` is the single source of truth for "how far we've
  processed" — updated after every sync/gap-fill batch and after every
  pushed event.
- `Erc20LogBatchProcessor` is the shared fetch→decode→persist step for one
  block range, used by `POST /backfill`, the startup sync, and gap-fills
  alike, so they can't drift apart.
- `Erc20EventPersistenceService.saveIfAbsent` is retried (`@Retryable`) on
  transient DB errors, and is idempotent via an existence check plus a
  unique-constraint fallback (handles a race between concurrent writers).
- `EthLogFetcher` wraps `eth_getLogs` and `eth_blockNumber` with the same
  retry/backoff pattern for transient RPC failures (timeouts, rate limits).
- The live subscription, the startup sync, gap-fills, and the backfill path
  all share the generated wrapper via `Erc20EventMapper` and the same persistence
  path, so an event is represented identically regardless of how it was
  discovered. The push notification's log shape
  (`org.web3j.protocol.websocket.events.Log`) differs from the one
  `eth_getLogs` returns (`org.web3j.protocol.core.methods.response.Log`), so
  `Erc20EventListenerService` adapts it before handing it to the shared
  mapper.
