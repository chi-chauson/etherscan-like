# Blockchain Indexer — REST API Reference

Complete endpoint list for the Etherscan-equivalent indexer. Targets **EVM Etherscan parity**; UTXO and Solana contexts are superset scope beyond Etherscan.

**Conventions**
- Base: `/v1`
- `{chain}` = chain slug (`ethereum`, `polygon`, `arbitrum`, `bitcoin`, `solana`, …)
- Context prefix: `evm` / `utxo` / `solana`
- `{addr}` = address, `{hash}`/`{txHash}` = tx hash, `{contract}` = contract address
- All list endpoints are paginated (cursor-based) and return newest-first unless noted
- **Store** column: which backend serves it (Oracle = point lookups; Snowflake = aggregations/time-series)

---

## 1. Cross-cutting / operational

| Method | Path | Purpose | Store |
|---|---|---|---|
| GET | `/v1/chains` | supported chains + chain IDs + status | Oracle |
| GET | `/v1/{chain}/status` | sync height, last indexed block, health | Oracle |
| GET | `/v1/health` | service health | — |

---

## 2. EVM context

### 2.1 Accounts *(Etherscan: Accounts)*

| Method | Path | Purpose | Store |
|---|---|---|---|
| GET | `/v1/evm/{chain}/address/{addr}/txs` | normal transactions for address | Oracle |
| GET | `/v1/evm/{chain}/address/{addr}/internal-txs` | internal txs by address | Oracle |
| GET | `/v1/evm/{chain}/address/{addr}/internal-txs/{hash}` | internal txs by parent tx | Oracle |
| GET | `/v1/evm/{chain}/address/{addr}/token-transfers` | ERC-20 transfers in/out | Oracle |
| GET | `/v1/evm/{chain}/address/{addr}/nft-transfers` | ERC-721 transfers | Oracle |
| GET | `/v1/evm/{chain}/address/{addr}/erc1155-transfers` | ERC-1155 transfers | Oracle |
| GET | `/v1/evm/{chain}/address/{addr}/balance` | current native (ETH) balance | Oracle |
| GET | `/v1/evm/{chain}/address/{addr}/balance/{block}` | historical native balance at block | Oracle |
| GET | `/v1/evm/{chain}/address/balances?addrs=` | batch native balances (multi-address) | Oracle |
| GET | `/v1/evm/{chain}/address/{addr}/token-balances` | all ERC-20 holdings + amounts | Oracle |
| GET | `/v1/evm/{chain}/address/{addr}/nfts` | NFTs owned (721/1155) | Oracle |
| GET | `/v1/evm/{chain}/address/{addr}/blocks-validated` | blocks proposed/mined by address | Oracle |
| GET | `/v1/evm/{chain}/address/{addr}/beacon-withdrawals` | beacon chain withdrawals | Oracle |

### 2.2 Transactions *(Etherscan: Transactions)*

| Method | Path | Purpose | Store |
|---|---|---|---|
| GET | `/v1/evm/{chain}/tx/{hash}` | full transaction | Oracle |
| GET | `/v1/evm/{chain}/tx/{hash}/receipt` | receipt (logs, gas, status) | Oracle |
| GET | `/v1/evm/{chain}/tx/{hash}/status` | execution status (isError) | Oracle |
| GET | `/v1/evm/{chain}/tx/{hash}/logs` | decoded event logs | Oracle |
| GET | `/v1/evm/{chain}/tx/{hash}/internal` | internal call tree (traces) | Oracle |
| GET | `/v1/evm/{chain}/tx/{hash}/transfers` | token transfers within tx | Oracle |

### 2.3 Blocks *(Etherscan: Blocks)*

| Method | Path | Purpose | Store |
|---|---|---|---|
| GET | `/v1/evm/{chain}/block/{numberOrHash}` | block header + summary | Oracle |
| GET | `/v1/evm/{chain}/block/latest` | latest indexed block | Oracle |
| GET | `/v1/evm/{chain}/block/{number}/txs` | txs in block | Oracle |
| GET | `/v1/evm/{chain}/block/{number}/reward` | block reward + uncles | Oracle |
| GET | `/v1/evm/{chain}/block-by-time?timestamp=` | block number closest to timestamp | Oracle |

### 2.4 Logs *(Etherscan: Logs)*

| Method | Path | Purpose | Store |
|---|---|---|---|
| GET | `/v1/evm/{chain}/logs?address=&topic0=&fromBlock=&toBlock=` | event logs by filter | Oracle |

### 2.5 Tokens *(Etherscan: Tokens)*

| Method | Path | Purpose | Store |
|---|---|---|---|
| GET | `/v1/evm/{chain}/token/{contract}` | metadata (name, symbol, decimals, supply) | Oracle |
| GET | `/v1/evm/{chain}/token/{contract}/supply` | total supply | Oracle |
| GET | `/v1/evm/{chain}/token/{contract}/supply/{block}` | historical supply at block | Oracle |
| GET | `/v1/evm/{chain}/token/{contract}/holders` | ranked holder list + balances (paginated) | Oracle* |
| GET | `/v1/evm/{chain}/token/{contract}/holder-count` | number of holders | Oracle |
| GET | `/v1/evm/{chain}/token/{contract}/transfers` | all transfers of this token | Oracle |
| GET | `/v1/evm/{chain}/token/{contract}/balance/{addr}` | a specific holder's balance | Oracle |

\* Holders ranking requires the numerically-sortable balance column / maintained ranking (see open decision #2 in the handoff). Deeper holder *analytics* (below) are Snowflake.

### 2.6 Contracts *(Etherscan: Contracts)* — verification subsystem

| Method | Path | Purpose | Store |
|---|---|---|---|
| GET | `/v1/evm/{chain}/contract/{addr}` | info: is-contract, creation tx, creator, proxy impl | Oracle |
| GET | `/v1/evm/{chain}/contract/{addr}/abi` | ABI (verified, else best-effort from selectors) | Oracle |
| GET | `/v1/evm/{chain}/contract/{addr}/source` | verified source (or 404 / decompiled fallback) | Oracle |
| GET | `/v1/evm/{chain}/contract/{addr}/bytecode` | runtime bytecode (`eth_getCode`) | Oracle/RPC |
| GET | `/v1/evm/{chain}/contract/{addr}/decompiled` | best-effort decompilation | Oracle |
| GET | `/v1/evm/{chain}/contract/{addr}/creation` | creation tx hash + creator | Oracle |
| POST | `/v1/evm/{chain}/contract/{addr}/verify` | submit source for verification | — |
| GET | `/v1/evm/{chain}/contract/{addr}/verify/{id}` | verification job status | Oracle |

### 2.7 Analytics — Stats *(Etherscan: Stats)*

| Method | Path | Purpose | Store |
|---|---|---|---|
| GET | `/v1/evm/{chain}/stats/supply` | native token total supply | Snowflake |
| GET | `/v1/evm/{chain}/stats/supply/detailed` | supply incl. staking/burnt/withdrawn | Snowflake |
| GET | `/v1/evm/{chain}/stats/price` | latest native token price (off-chain feed) | Off-chain |
| GET | `/v1/evm/{chain}/stats/daily-txs?from=&to=` | daily transaction count | Snowflake |
| GET | `/v1/evm/{chain}/stats/daily-fees?from=&to=` | daily transaction fees | Snowflake |
| GET | `/v1/evm/{chain}/stats/daily-new-addresses` | daily new addresses | Snowflake |
| GET | `/v1/evm/{chain}/stats/chain-size?from=&to=` | historical chain size | Snowflake |
| GET | `/v1/evm/{chain}/stats/daily-net-utilization` | gas used / limit % | Snowflake |

### 2.8 Analytics — Gas Tracker *(Etherscan: Gas Tracker)*

| Method | Path | Purpose | Store |
|---|---|---|---|
| GET | `/v1/evm/{chain}/gas/oracle` | safe/propose/fast tiers + base fee (your model) | Oracle/cache |
| GET | `/v1/evm/{chain}/gas/estimate?gasPrice=` | confirmation-time estimate (your model) | Oracle/cache |
| GET | `/v1/evm/{chain}/gas/daily-avg?from=&to=` | historical daily avg gas price | Snowflake |
| GET | `/v1/evm/{chain}/gas/daily-limit?from=&to=` | historical daily gas limit | Snowflake |

### 2.9 Token holder analytics (the dashboard from the USDC page) — Snowflake

Pre-computed snapshot tables, refreshed on a schedule (matches Etherscan's "snapshot taken N mins ago"). All are full-population aggregations over the holder set.

| Method | Path | Purpose | Store |
|---|---|---|---|
| GET | `/v1/evm/{chain}/token/{contract}/analytics/concentration` | top-N concentration, top-5/10 market-cap share | Snowflake |
| GET | `/v1/evm/{chain}/token/{contract}/analytics/whale` | whale concentration, % of holders | Snowflake |
| GET | `/v1/evm/{chain}/token/{contract}/analytics/gini` | Gini distribution score | Snowflake |
| GET | `/v1/evm/{chain}/token/{contract}/analytics/tiers` | tier distribution (whale/shark/.../shrimp) | Snowflake |
| GET | `/v1/evm/{chain}/token/{contract}/analytics/wallet-depth` | balance-bucket histogram (USD thresholds) | Snowflake + price |
| GET | `/v1/evm/{chain}/token/{contract}/analytics/holders-over-time` | holder count time-series | Snowflake |

---

## 3. Proxy *(Etherscan: Geth/Parity Proxy)*

Raw JSON-RPC passthrough; routes straight to a provider. Includes writes.

| Method | Path | Purpose | Store |
|---|---|---|---|
| POST | `/v1/evm/{chain}/rpc` | generic JSON-RPC body (`eth_call`, `eth_getCode`, `eth_estimateGas`, `eth_sendRawTransaction`, `eth_gasPrice`, …) | Provider |

`eth_sendRawTransaction` is the one write path — different security/reliability posture than the read-only indexer.

---

## 4. UTXO context (Bitcoin, Litecoin, Dogecoin…) — superset beyond Etherscan

Different model: no accounts; addresses tied to unspent outputs. `balance` is *derived* by summing UTXOs.

| Method | Path | Purpose | Store |
|---|---|---|---|
| GET | `/v1/utxo/{chain}/address/{addr}/txs` | txs involving address | Oracle |
| GET | `/v1/utxo/{chain}/address/{addr}/utxos` | unspent outputs | Oracle |
| GET | `/v1/utxo/{chain}/address/{addr}/balance` | derived: sum of UTXOs | Oracle |
| GET | `/v1/utxo/{chain}/tx/{txid}` | tx with inputs[] and outputs[] | Oracle |
| GET | `/v1/utxo/{chain}/tx/{txid}/inputs` | input list (prev outputs spent) | Oracle |
| GET | `/v1/utxo/{chain}/tx/{txid}/outputs` | output list (recipients + scripts) | Oracle |
| GET | `/v1/utxo/{chain}/block/{n}/txs` | txs in block | Oracle |

---

## 5. Solana context — superset beyond Etherscan

Different model: accounts hold data, txs carry instructions, tokens are SPL.

| Method | Path | Purpose | Store |
|---|---|---|---|
| GET | `/v1/solana/account/{addr}/txs` | signatures/txs for account | Oracle |
| GET | `/v1/solana/account/{addr}/balance` | SOL (lamports) balance | Oracle |
| GET | `/v1/solana/account/{addr}/token-accounts` | SPL token accounts + balances | Oracle |
| GET | `/v1/solana/tx/{signature}` | tx: instructions, accounts, status | Oracle |
| GET | `/v1/solana/tx/{signature}/instructions` | decoded instruction list | Oracle |
| GET | `/v1/solana/token/{mint}` | SPL token (mint) metadata | Oracle |
| GET | `/v1/solana/block/{slot}/txs` | txs in slot | Oracle |

---

## 6. Explicitly NOT in the REST API

- **Real-time push** ("notify when address X moves") → that's the **Kafka distribution bus** (`evm.address-activity.v1`), not REST. REST answers "what has happened" (pull); Kafka answers "tell me as it happens" (push).
- **Off-chain enrichment served as truth** — price ($ values), curated address labels ("Binance 91", "Exchange"), token tags/logos — sourced from external feeds, not the indexer. Surfaced where needed but produced outside this API.
- **DEX trades / liquidity** — separate DEX-specific indexing, out of core scope.

---

## 7. Store-routing summary

- **Oracle (point lookups, low latency, high QPS):** all of §2.1–2.6, §4, §5, live gas oracle.
- **Snowflake (aggregations / time-series, pre-computed):** §2.7 stats, §2.8 historical gas, §2.9 holder analytics.
- **Off-chain feeds:** price, labels, tags, logos.
- **Provider passthrough:** §3 `/rpc`.

Hard rule: never serve a point lookup from Snowflake; never run a heavy aggregation on Oracle's API path.
