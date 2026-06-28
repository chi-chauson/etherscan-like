# Blockchain Indexer / Etherscan-Equivalent — Project Handoff Context

> **Purpose of this document:** complete design + decision history for a multi-chain, multi-provider blockchain indexer and API platform. Written to be pasted into a fresh conversation as full context. Nothing summarized away.

---

## 1. What is being built

A production-grade, **Etherscan-equivalent** blockchain indexer and API platform.

- **No UI.** Output is a **REST API backed by Oracle DB**, plus a **Kafka event stream** for subscribers.
- **Multi-chain:** Ethereum first, then other EVM chains, plus Bitcoin (UTXO) and Solana.
- **Multi-provider:** Blockdaemon (incl. Ubiquity), Alchemy, QuickNode — more later.
- Goal stated as "support all Etherscan functionalities."

---

## 2. The core problem that justifies the system

A raw node via **JSON-RPC can only do point lookups** keyed by block number or transaction hash. It **cannot** answer *"all transactions for address X"* — there is no such method and no address index. Doing it on raw RPC means scanning all ~21M blocks (infeasible), and still misses internal transactions (which live only in traces).

An **indexer** pre-scans the whole chain once and builds **reverse indexes** (address → history) in a database, turning that query into a fast indexed lookup. **That single capability is the reason the system exists.** Normalization and aggregation are secondary benefits.

### JSON-RPC vs. Ubiquity (reference table — used throughout)

| | JSON-RPC (native node) | Ubiquity (indexed) |
|---|---|---|
| **What it is** | Raw node RPC, fixed method set | Blockdaemon's indexer + normalizer over nodes |
| **Abstraction** | Chain-specific (`eth_*`, Bitcoin RPC…) | One REST schema across ~15 chains |
| **Keyed by** | Block number / tx hash | Address, plus block/tx |
| **Data model** | Stateless node view (block, tx, current balance) | Indexed view (address history, transfers, positions) |
| **"All txs for address X"** | ❌ impossible — no such method | ✅ one call — its reason to exist |
| **Format** | Hex-encoded, per-chain | Normalized (decimal, unified fields) |
| **Speed** | Node-bound | ~10x faster (pre-indexed) |
| **Both?** | — | Ubiquity also wraps raw RPC passthrough |

---

## 3. Both JSON-RPC AND Ubiquity are used (important — and deliberate)

The design uses **both**, with JSON-RPC as the primary backbone and Ubiquity as a secondary enrichment/reconciliation surface.

**JSON-RPC is used for:**
- Primitive ingestion — full blocks, receipts, logs (`eth_getBlockByNumber`, `eth_getBlockReceipts`) — the raw material for the indexer.
- Traces — internal transactions via `trace_*` / `debug_*` (Ubiquity doesn't expose these normalized).
- Contract primitives — `eth_call` (totalSupply, balanceOf), `eth_getCode` (bytecode), `eth_getStorageAt` (proxy implementation slot).
- The `/rpc` proxy passthrough endpoint.
- WebSocket `newHeads` as the new-block trigger.

**Ubiquity is used for:**
- Indexed reads it serves well — address tx history, token transfers, balances, positions.
- Cross-chain normalization (one schema vs. per-chain RPC dialects).
- A **reconciliation cross-check**, not the source of truth.

**Resolved stance (RPC-first):** because the design has multiple providers, its own Oracle read model, and cross-provider reconciliation, **JSON-RPC is the canonical ingestion backbone behind the provider adapter**, and **Ubiquity sits behind a separate enriched-data port** so its abstraction never pollutes the canonical models or becomes the sole core dependency. Ubiquity accelerates non-core/standardized reads and serves as a reconciliation reference.

---

## 4. Ingestion architecture — provider × chain

Two concerns kept **orthogonal**:
- **Provider = HOW you fetch** (transport, auth, rate limits, metering). Doesn't change meaning.
- **Chain = WHAT the data means** (EVM account model vs. UTXO inputs/outputs vs. Solana instructions).

**Compose them like Lego:** a data source = `(provider transport × chain codec)`. Write each chain's meaning **once**, reuse across every provider speaking that chain. This keeps the design at **N + M, not N×M**.

- Standard RPC primitives → composed transport × codec (kills the matrix).
- Enriched/indexed endpoints → standardized into **your own port**; each adapter satisfies the contract (native endpoint, or raw-RPC + your decoding, or declares unsupported). Collapses the M×N corner back to N + M. One-time cost: pin down exact semantics (which categories count, pagination, finality), enforced by a shared contract test every adapter must pass.

**Anti-corruption layer:** each provider gets an adapter normalizing its wire format into your canonical model. Providers never leak past that boundary. Decode ERC-20/SPL transfers yourself from raw logs; treat provider-decoded data as a cross-check (the more a provider interprets for you, the less you trust it as source of truth).

**Capability registry:** `(provider × chain → capabilities)` is 2D and data-driven (config, not branches). A router reasons over it for routing, fallback, and per-provider CU/credit budgeting.

**Cross-provider reconciliation:** sample the same query across two providers, diff the canonical output, surface indexing lag / reorg differences / provider bugs before they corrupt the DB.

---

## 5. DDD structure

**Families = bounded contexts**, because "transaction" genuinely means different things:
- **EVM** (Ethereum, Polygon, Arbitrum, BSC, Avalanche-C…) — account-based: from/to/gas/logs.
- **UTXO** (Bitcoin, Litecoin, Dogecoin…) — inputs → outputs, scripts. "Balance" is *derived* by summing UTXOs.
- **Solana** — programs, accounts, instructions, lamports, SPL tokens.

**One canonical model per family** — NOT one universal (becomes mush), NOT one per chain (explodes). Adding a new EVM chain ≈ free (new URL + chain ID, reuse model). Adding a provider = one transport class. Adding a family = the only genuinely large job.

**DDD mapping:**
- Bounded Context = each family.
- Ubiquitous Language = the canonical model (domain terms; Wei, Confirmations, Finality — never wire terms like pageKey, 0x-hex).
- Anti-Corruption Layer = provider adapters.
- Value Objects = TxHash, Address, Wei, BlockRef, Cursor (immutable, self-validating; most of the model, since chain data is immutable fact).
- Entity (stateful) = the chain tip (unconfirmed → confirmed → finalized, or reorged out).
- Aggregate Root = Block (owns its txs → logs/transfers; unit of consistency for the Oracle write).
- Domain Events = BlockFinalized, TransferDetected, ReorgOccurred = the Kafka messages.
- Domain Services = reorg resolution, finality policy, cross-provider reconciliation.
- Repository / Ports = BlockchainDataProvider (inbound read port), Oracle writer (repository), Kafka publisher (outbound event port).

**Caution:** chain data is mostly immutable value objects, the opposite of rich-mutable-entity DDD. The real payoff is **strategic** (bounded contexts + ACL ≈ 90% of value); apply tactical DDD lightly — don't force aggregates/entities where a plain immutable record is honest.

**Deployment:** start as a **modular monolith with hard internal family boundaries**; split to **service-per-family** when load/team structure demands. Boundaries drawn now (family-keyed models, family Kafka topics) make the split mechanical, not a rewrite.

---

## 6. Dual-Kafka topology (a deliberate two-bus decision)

**Bus 1 — Ingestion (internal):** normalized-but-unreconciled data from provider listeners; carries provenance (`provider`, `ingestedAt`, `confidence`). Keyed by **block** (`chainId:blockNum`) so all of a block's data lands together and the same block from 3 providers collides on one partition for dedup. Provider deliberately NOT in key. Short retention (24–48h); it's a working buffer, Oracle is the system of record.

```
ingest.evm.blocks         32 parts   key chainId:blockNum
ingest.evm.transactions   64 parts   key chainId:blockNum
ingest.evm.logs           64 parts   key chainId:blockNum
ingest.evm.traces         32 parts   key chainId:blockNum
```

**Bus 2 — Distribution (external, public contract):** clean, reconciled, finalized domain events. Keyed by **address** for activity. Long retention (7–30d) or compacted. Every event has `eventId` (uuid, client idempotency) + `finality`.

```
evm.blocks.v1            32 parts   key chainId:blockNum
evm.address-activity.v1  64 parts   key chainId:address
evm.transfers.v1         64 parts   key chainId:tokenAddr
evm.reorgs.v1             8 parts   key chainId
```

**Why two buses (not over-engineering):** different trust (Bus 1 has duplicates/reorg-prone tip data clients must never see), different schema (provenance vs. clean public contract), different lifecycle (provider churn/replay on Bus 1; Bus 2 stable). **The processor sits between them as the reorg arbiter** — providers disagree at the tip; someone must resolve it before clients see anything. That is *why* you can't publish provider output straight to clients.

**Two-party problem:** a tx has both `from` and `to`; can't key by both. Since clients subscribe by address, emit **two** AddressActivity events per tx (one keyed by `from` = sent, one by `to` = received) so each watched address gets an ordered partition stream. Intentional duplication.

**Transactional outbox:** processor writes Oracle state and the Bus 2 event in the **same DB transaction** (event → `outbox` table); a relay publishes from outbox and marks sent. Guarantee: if it's in Oracle, it was published. Read model and event stream never diverge.

---

## 7. Storage — serving vs. analytics (two stores, both fed from Bus 2)

Two fundamentally different read patterns (OLTP vs OLAP); no single store does both well.

**Oracle (serving / OLTP):** point lookups for the API — address history, balances, tx/block/log lookups, token metadata. Single-digit ms, high concurrency, indexed.
- Heavy tables **range-partitioned by block number** (interval 1M).
- **Reverse indexes on from/to are the whole point** — `ix_tx_from`, `ix_tx_to` on `(chainId, address, blockNum)`.
- **uint256 stored as `VARCHAR2(78)` decimal strings** — the #1 schema trap; a uint256 max is ~78 digits, `NUMBER(38)` can't hold it. (Consequence: balances don't sort numerically — relevant to holder ranking, see open decisions.)
- `chainId` in every PK (keeps contexts isolated, multi-chain safe).
- `is_canonical` flag on blocks for reorg (mark orphaned, don't delete).
- Tables: blocks, transactions, internal_txs, logs, token_transfers, native_balances, token_balances, tokens, contracts, verification_jobs, daily_stats, outbox, ingest_checkpoints.

**Snowflake (analytics / lake / OLAP):** time-series + full-population aggregations — daily stats, gas history, the entire holder-analytics dashboard. Columnar, scans billions of rows.
- Fed from **Bus 2** (reconciled truth, not Bus 1 duplicates), micro-batch (Snowpipe).
- **Pre-aggregated** via scheduled tasks into summary tables; endpoints read the small summary, not raw history. (Etherscan's "snapshot taken N mins ago" confirms this pattern.)
- RAW landing tables double as the **replay/reprocessing source**.
- **ClickHouse** is a strong alternative (lower-latency analytics, common in crypto stacks). Tiebreaker: **what the org already operates**.

**Hard rules:** never serve point lookups from Snowflake (latency floor, warehouse concurrency, no point indexes); never run heavy aggregations on Oracle's API path.

**Endpoint routing:**
- **Oracle serves:** address history/internal-txs, current balances, tx/block/log lookups, token metadata + holders (point reads), token transfers, contract info/ABI/source.
- **Snowflake serves:** daily stats, supply/address growth, gas *history*, chain size/utilization, holder analytics/rankings, ad-hoc/BI/reconciliation.
- **Gray area:** live `/gas/oracle` (model over recent blocks) → Oracle/cache; only historical gas → Snowflake.

---

## 8. The REST API (~50 endpoints, 5 subsystems → Etherscan EVM parity)

1. **Indexer-backed core** (Oracle): Accounts (`/address/{a}/txs`, `/internal-txs`, `/balance`, `/token-balances`, `/token-transfers`, `/nfts`…), Transactions (`/tx/{h}` + `/receipt`/`/logs`/`/internal`/`/transfers`), Blocks, Logs, Tokens (`/token/{c}` + `/supply`/`/holders`/`/transfers`).
2. **Contract subsystem** (verification service + bytecode tooling): `/contract/{a}/abi`, `/source`, `/bytecode`, `/decompiled`, `/creation`, `POST /verify`, `/verify/{id}`.
3. **Analytics** (Snowflake): `/stats/*` (supply, daily-txs, daily-fees, new-addresses, chain-size), `/gas/*`.
4. **Proxy** (raw RPC passthrough): `POST /rpc` — includes writes (`eth_sendRawTransaction`); changes posture to read-write.
5. **Cross-cutting:** `/chains`, `/{chain}/status`, `/health`.

UTXO and Solana contexts are **superset scope beyond Etherscan** (Etherscan is EVM-only).

---

## 9. What can/can't be produced — the clarifying lesson (from auditing the USDC token page)

Every page element falls into one of three buckets. This is the durable mental model.

- **Provider-direct** (Blockdaemon/Ubiquity or trivial RPC serves it): token metadata, supply, transfers, individual balances. The factual backbone.
- **You-derive** (provider gives raw material; YOU compute & store): holder count, rankings, percentages, **all analytics** (concentration, Gini score, whale/shark/.../shrimp tiers, wallet-depth histograms), time-series deltas/sparklines, 24H rolling counts, proxy→implementation resolution (read EIP-1967 slot via `eth_getStorageAt`). **This is MOST of a token page.** No provider computes a Gini score or whale tier for you.
- **Off-chain** (NO provider can supply — separate integration): price, market cap, every `$` value (incl. holder "Value" column, USD wallet-depth buckets), address labels ("Binance 91", "Exchange", "Sky: PSM"), token tags ("Circle", "Stablecoin"), logos, project links, DEX Trades.

**Key reframe:** "can my provider support it" splits into provider-*direct* (small set) vs. provider-*derivable* (most of the page). The provider's job ends at supplying clean normalized on-chain primitives; **everything analytical is your engine on top.** The hard ceiling — price, labels, tags — is off-chain for ALL providers (a property of what's on-chain, not which provider).

**One-line takeaway:** the indexer produces on-chain **truth**; an Etherscan page is mostly **analytics + human-curated labeling layered on top** of that truth — and that layer is most of what makes a page look complete.

**Verified contract source specifically:** original source is destroyed at compile time and lives off-chain (user uploads). **ABI** is largely recoverable (selectors from bytecode + reverse via signature DB like 4byte). **Decompiled** source is approximation only (like dropping a stripped `.class` into IntelliJ — structure yes, names no). Verified original source = build verification service OR proxy Sourcify OR scope out.

**Scope decision applied:** header price/gas strip (ETH price + %, gas Gwei) — **dropped** as garnish. But price returns as a real requirement elsewhere ($ values), so it's deferred, not eliminated.

---

## 10. Open decisions — with recommendations

1. **Verification: build vs. proxy Sourcify.**
   *Recommendation:* **Start by proxying Sourcify** behind `/source` and `/abi` (near-zero build, identical endpoint contract), internalize a solc+bytecode-match service later only if coverage/control demands. Offer best-effort ABI (bytecode selectors + 4byte) immediately with no verification infra.

2. **Holder ranking (sorted, paginated "Top N holders").**
   *Problem:* `token_balances.balance` is `VARCHAR2` → won't sort numerically; no rank index. Holders is a high-traffic *default* tab, so Snowflake latency may be too slow.
   *Recommendation:* **Maintain a ranking in Oracle** — add a numerically-sortable column (zero-padded fixed-width string, or scaled NUMBER with accepted precision limits) refreshed periodically, rather than serving the default tab live from Snowflake. Use Snowflake for the deeper analytics tiles, not the basic ranked list.

3. **Holder-analytics dashboard** (concentration, Gini, tiers, wallet-depth) — large new scope the screenshot revealed.
   *Recommendation:* **Build as Snowflake summary tables refreshed on a schedule** (matches Etherscan's "snapshot taken N mins ago"). It's a pre-computed analytics product, not on-the-fly endpoints. Single biggest in-scope new workstream.

4. **Off-chain price feed** (market cap, $ values).
   *Recommendation:* **Buy/integrate** (CoinGecko/CMP or DEX-derived). Model as a small off-chain-data context with its own cache; never on the point-lookup critical path. Defer until $ values are actually needed.

5. **Address labels** ("Binance 91", "Exchange").
   *Recommendation:* **Buy/seed from public label datasets** + allow submissions later. Off-chain; Etherscan built this over years. Load-bearing for readability, so don't reflexively cut — but it's build-vs-buy, not a design problem.

6. **Proxy → implementation modeling** (new schema need).
   *Recommendation:* Add `proxy_impl_addr` to `contracts` + EIP-1967 slot detection during contract ingestion. Small, clearly in-scope.

7. **Balance history** (historical-balance-at-block endpoints).
   *Recommendation:* Add a `balance_history` table only if those endpoints are in v1; otherwise derive on demand and defer.

8. **Snowflake summaries: mirror back to Oracle vs. read Snowflake directly.**
   *Recommendation:* **Mirror summaries into Oracle** so the API touches one store (simplicity, latency) — accept the small freshness lag. Read Snowflake directly only for genuinely ad-hoc/BI queries.

9. **Deployment shape.**
   *Recommendation:* **Modular monolith now** with hard family boundaries; split to service-per-family when load/teams demand.

10. **Ubiquity weighting** (resolved, recorded here): RPC-first ingestion backbone; Ubiquity behind a separate enriched-data port as accelerator + reconciliation reference, not the sole backbone.

---

## 11. Artifacts already produced

- Architecture reference doc (provider×chain, DDD, families).
- Data-layer design doc (Oracle DDL + dual-Kafka + serving/analytics split).
- Oracle schema SQL (`schema_oracle.sql`).
- Avro message schemas for both Kafka buses (`kafka_schemas.avsc`).

---

## 12. Suggested next steps

- Lock a **v1 in-scope / explicitly out-of-scope** list (pin scope; avoid creep back into price/label/DEX rabbit holes).
- Spec the **holder-analytics engine** (Snowflake summary tables + rollup queries for concentration / Gini / tier-distribution / wallet-depth + refresh cadence).
- Fully model the **EVM bounded context** in DDD terms (it's built first; the template for UTXO/Solana).

---

*End of handoff context.*
