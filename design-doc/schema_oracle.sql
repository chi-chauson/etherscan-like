-- =====================================================================
--  EVM Indexer — Oracle Read Model (serves the REST API)
--  Conventions:
--   * chain_id   NUMBER         -- EIP-155 chain id (1=eth, 137=polygon...)
--   * *_hash     VARCHAR2(66)   -- 0x + 64 hex, lowercased
--   * address    VARCHAR2(42)   -- 0x + 40 hex, lowercased
--   * uint256    VARCHAR2(78)   -- decimal string (NUMBER(38) can't hold it)
--   * block_num  NUMBER(20)     -- partition key on heavy tables
--  Multi-chain: chain_id is part of every PK to keep contexts isolated.
-- =====================================================================

-- ---------- BLOCKS ---------------------------------------------------
CREATE TABLE blocks (
  chain_id        NUMBER          NOT NULL,
  block_num       NUMBER(20)      NOT NULL,
  block_hash      VARCHAR2(66)    NOT NULL,
  parent_hash     VARCHAR2(66)    NOT NULL,
  block_time      TIMESTAMP       NOT NULL,
  miner           VARCHAR2(42),
  gas_used        NUMBER(20),
  gas_limit       NUMBER(20),
  base_fee_wei    VARCHAR2(78),
  tx_count        NUMBER(10),
  size_bytes      NUMBER(20),
  is_canonical    CHAR(1) DEFAULT 'Y' NOT NULL,   -- 'N' if reorged out
  CONSTRAINT pk_blocks PRIMARY KEY (chain_id, block_num)
)
PARTITION BY RANGE (block_num) INTERVAL (1000000) (
  PARTITION p0 VALUES LESS THAN (1000000)
);
CREATE UNIQUE INDEX ux_blocks_hash ON blocks(chain_id, block_hash);
CREATE INDEX ix_blocks_time ON blocks(chain_id, block_time);

-- ---------- TRANSACTIONS --------------------------------------------
CREATE TABLE transactions (
  chain_id        NUMBER          NOT NULL,
  tx_hash         VARCHAR2(66)    NOT NULL,
  block_num       NUMBER(20)      NOT NULL,
  block_hash      VARCHAR2(66)    NOT NULL,
  tx_index        NUMBER(10)      NOT NULL,
  from_addr       VARCHAR2(42)    NOT NULL,
  to_addr         VARCHAR2(42),                   -- null = contract creation
  value_wei       VARCHAR2(78)    NOT NULL,
  gas             NUMBER(20),
  gas_price_wei   VARCHAR2(78),
  gas_used        NUMBER(20),
  max_fee_wei     VARCHAR2(78),
  max_prio_wei    VARCHAR2(78),
  nonce           NUMBER(20),
  status          NUMBER(1),                      -- 1 success, 0 failed
  tx_type         NUMBER(3),                      -- 0 legacy, 2 eip1559...
  input_data      CLOB,
  method_id       VARCHAR2(10),                   -- first 4 bytes selector
  contract_created VARCHAR2(42),                  -- if creation tx
  CONSTRAINT pk_tx PRIMARY KEY (chain_id, tx_hash)
)
PARTITION BY RANGE (block_num) INTERVAL (1000000) (
  PARTITION p0 VALUES LESS THAN (1000000)
);
-- the index that makes "txs for address" possible (the whole point):
CREATE INDEX ix_tx_from ON transactions(chain_id, from_addr, block_num);
CREATE INDEX ix_tx_to   ON transactions(chain_id, to_addr,   block_num);
CREATE INDEX ix_tx_block ON transactions(chain_id, block_num);

-- ---------- INTERNAL TRANSACTIONS (traces) --------------------------
CREATE TABLE internal_txs (
  chain_id        NUMBER          NOT NULL,
  id              VARCHAR2(80)    NOT NULL,       -- tx_hash + ':' + trace_path
  tx_hash         VARCHAR2(66)    NOT NULL,
  block_num       NUMBER(20)      NOT NULL,
  trace_path      VARCHAR2(64),                   -- e.g. "0_2_1" call tree position
  from_addr       VARCHAR2(42)    NOT NULL,
  to_addr         VARCHAR2(42),
  value_wei       VARCHAR2(78)    NOT NULL,
  call_type       VARCHAR2(16),                   -- call/delegatecall/create...
  gas_used        NUMBER(20),
  is_error        CHAR(1) DEFAULT 'N',
  CONSTRAINT pk_itx PRIMARY KEY (chain_id, id)
)
PARTITION BY RANGE (block_num) INTERVAL (1000000) (
  PARTITION p0 VALUES LESS THAN (1000000)
);
CREATE INDEX ix_itx_from ON internal_txs(chain_id, from_addr, block_num);
CREATE INDEX ix_itx_to   ON internal_txs(chain_id, to_addr,   block_num);
CREATE INDEX ix_itx_hash ON internal_txs(chain_id, tx_hash);

-- ---------- EVENT LOGS ----------------------------------------------
CREATE TABLE logs (
  chain_id        NUMBER          NOT NULL,
  id              VARCHAR2(80)    NOT NULL,       -- tx_hash + ':' + log_index
  tx_hash         VARCHAR2(66)    NOT NULL,
  block_num       NUMBER(20)      NOT NULL,
  log_index       NUMBER(10)      NOT NULL,
  address         VARCHAR2(42)    NOT NULL,       -- emitting contract
  topic0          VARCHAR2(66),                   -- event signature hash
  topic1          VARCHAR2(66),
  topic2          VARCHAR2(66),
  topic3          VARCHAR2(66),
  data            CLOB,
  CONSTRAINT pk_logs PRIMARY KEY (chain_id, id)
)
PARTITION BY RANGE (block_num) INTERVAL (1000000) (
  PARTITION p0 VALUES LESS THAN (1000000)
);
CREATE INDEX ix_logs_addr   ON logs(chain_id, address, block_num);
CREATE INDEX ix_logs_topic0 ON logs(chain_id, topic0, block_num);

-- ---------- TOKEN TRANSFERS (decoded; ERC20/721/1155) ---------------
CREATE TABLE token_transfers (
  chain_id        NUMBER          NOT NULL,
  id              VARCHAR2(90)    NOT NULL,       -- tx_hash + ':' + log_index + ':' + sub
  tx_hash         VARCHAR2(66)    NOT NULL,
  block_num       NUMBER(20)      NOT NULL,
  log_index       NUMBER(10),
  token_addr      VARCHAR2(42)    NOT NULL,
  token_standard  VARCHAR2(10)    NOT NULL,       -- ERC20/ERC721/ERC1155
  from_addr       VARCHAR2(42)    NOT NULL,
  to_addr         VARCHAR2(42)    NOT NULL,
  amount          VARCHAR2(78),                   -- ERC20/1155 value
  token_id        VARCHAR2(78),                   -- ERC721/1155 id
  CONSTRAINT pk_tt PRIMARY KEY (chain_id, id)
)
PARTITION BY RANGE (block_num) INTERVAL (1000000) (
  PARTITION p0 VALUES LESS THAN (1000000)
);
CREATE INDEX ix_tt_from  ON token_transfers(chain_id, from_addr, block_num);
CREATE INDEX ix_tt_to    ON token_transfers(chain_id, to_addr,   block_num);
CREATE INDEX ix_tt_token ON token_transfers(chain_id, token_addr, block_num);

-- ---------- NATIVE BALANCES (current snapshot) ----------------------
-- Current balance per address. Historical balance is derived from
-- transactions/internal_txs, or kept in a separate balance_history table.
CREATE TABLE native_balances (
  chain_id        NUMBER          NOT NULL,
  address         VARCHAR2(42)    NOT NULL,
  balance_wei     VARCHAR2(78)    NOT NULL,
  updated_block   NUMBER(20)      NOT NULL,
  CONSTRAINT pk_nb PRIMARY KEY (chain_id, address)
);

-- ---------- TOKEN BALANCES (current snapshot) -----------------------
CREATE TABLE token_balances (
  chain_id        NUMBER          NOT NULL,
  address         VARCHAR2(42)    NOT NULL,
  token_addr      VARCHAR2(42)    NOT NULL,
  balance         VARCHAR2(78)    NOT NULL,
  token_id        VARCHAR2(78) DEFAULT '0' NOT NULL,  -- for 721/1155; '0' for ERC20
  updated_block   NUMBER(20)      NOT NULL,
  CONSTRAINT pk_tb PRIMARY KEY (chain_id, address, token_addr, token_id)
);
CREATE INDEX ix_tb_token ON token_balances(chain_id, token_addr);

-- ---------- TOKENS (metadata) ---------------------------------------
CREATE TABLE tokens (
  chain_id        NUMBER          NOT NULL,
  token_addr      VARCHAR2(42)    NOT NULL,
  token_standard  VARCHAR2(10),
  name            VARCHAR2(256),
  symbol          VARCHAR2(64),
  decimals        NUMBER(3),
  total_supply    VARCHAR2(78),
  holder_count    NUMBER(20),
  CONSTRAINT pk_tokens PRIMARY KEY (chain_id, token_addr)
);

-- ---------- CONTRACTS (verification subsystem) ----------------------
CREATE TABLE contracts (
  chain_id        NUMBER          NOT NULL,
  address         VARCHAR2(42)    NOT NULL,
  creator_addr    VARCHAR2(42),
  creation_tx     VARCHAR2(66),
  creation_block  NUMBER(20),
  bytecode        CLOB,
  is_verified     CHAR(1) DEFAULT 'N' NOT NULL,
  abi_json        CLOB,                           -- verified or best-effort
  source_code     CLOB,                           -- verified only
  compiler_ver    VARCHAR2(64),
  optimization    CHAR(1),
  verified_at     TIMESTAMP,
  verify_source   VARCHAR2(20),                   -- 'user'/'sourcify'/'besteffort'
  CONSTRAINT pk_contracts PRIMARY KEY (chain_id, address)
);

-- ---------- VERIFICATION JOBS (async submit flow) -------------------
CREATE TABLE verification_jobs (
  job_id          VARCHAR2(36)    NOT NULL,       -- uuid
  chain_id        NUMBER          NOT NULL,
  address         VARCHAR2(42)    NOT NULL,
  status          VARCHAR2(16)    NOT NULL,       -- pending/compiling/matched/failed
  submitted_src   CLOB,
  compiler_ver    VARCHAR2(64),
  error_msg       VARCHAR2(2000),
  created_at      TIMESTAMP DEFAULT SYSTIMESTAMP,
  CONSTRAINT pk_vjob PRIMARY KEY (job_id)
);

-- ---------- ANALYTICS (time-series rollups) -------------------------
CREATE TABLE daily_stats (
  chain_id        NUMBER          NOT NULL,
  stat_date       DATE            NOT NULL,
  tx_count        NUMBER(20),
  total_fees_wei  VARCHAR2(78),
  new_addresses   NUMBER(20),
  avg_gas_price   VARCHAR2(78),
  avg_gas_limit   NUMBER(20),
  net_utilization NUMBER(5,4),
  CONSTRAINT pk_dstats PRIMARY KEY (chain_id, stat_date)
);

-- ---------- TRANSACTIONAL OUTBOX (drives Bus 2) ---------------------
-- Written in the SAME tx as the state change above; a relay publishes
-- these to the distribution Kafka, then marks them sent. Guarantees
-- Oracle read-model and event stream never diverge.
CREATE TABLE outbox (
  seq             NUMBER GENERATED ALWAYS AS IDENTITY,
  event_id        VARCHAR2(36)    NOT NULL,       -- uuid, = Kafka key dedup
  chain_id        NUMBER          NOT NULL,
  topic           VARCHAR2(64)    NOT NULL,       -- target distribution topic
  partition_key   VARCHAR2(66)    NOT NULL,       -- address or block-derived
  payload         CLOB            NOT NULL,       -- serialized domain event
  created_at      TIMESTAMP DEFAULT SYSTIMESTAMP,
  published       CHAR(1) DEFAULT 'N' NOT NULL,
  CONSTRAINT pk_outbox PRIMARY KEY (seq)
);
CREATE INDEX ix_outbox_unpub ON outbox(published, seq);

-- ---------- INGESTION CHECKPOINTS (per provider, Bus 1 side) --------
CREATE TABLE ingest_checkpoints (
  chain_id        NUMBER          NOT NULL,
  provider        VARCHAR2(32)    NOT NULL,
  last_block      NUMBER(20)      NOT NULL,
  updated_at      TIMESTAMP DEFAULT SYSTIMESTAMP,
  CONSTRAINT pk_ickpt PRIMARY KEY (chain_id, provider)
);
