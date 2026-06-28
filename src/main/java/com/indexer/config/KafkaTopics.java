package com.indexer.config;

/**
 * Canonical Kafka topic names for both buses.
 *
 * Bus 1 — Ingestion (internal): normalised-but-unreconciled, carries provenance.
 *   Key: chainId:blockNum  — all data for a block lands together on one partition.
 *   Retention: 24–48 h (working buffer; Oracle is system of record).
 *
 * Bus 2 — Distribution (external, public contract): clean, reconciled, finalized.
 *   Key: address (for activity topics) or chainId:blockNum (for block topics).
 *   Retention: 7–30 days.  Every event has eventId for client-side idempotency.
 */
public final class KafkaTopics {

    private KafkaTopics() {}

    // ---- Bus 1: Ingestion -----------------------------------------------
    public static final String INGEST_EVM_BLOCKS        = "ingest.evm.blocks";
    public static final String INGEST_EVM_TRANSACTIONS  = "ingest.evm.transactions";
    public static final String INGEST_EVM_LOGS          = "ingest.evm.logs";
    public static final String INGEST_EVM_TRACES        = "ingest.evm.traces";

    // ---- Bus 2: Distribution --------------------------------------------
    public static final String EVM_BLOCKS_V1            = "evm.blocks.v1";
    public static final String EVM_ADDRESS_ACTIVITY_V1  = "evm.address-activity.v1";
    public static final String EVM_TRANSFERS_V1         = "evm.transfers.v1";
    public static final String EVM_REORGS_V1            = "evm.reorgs.v1";
}
