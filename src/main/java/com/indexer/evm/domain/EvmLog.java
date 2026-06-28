package com.indexer.evm.domain;

/**
 * Decoded event log from an EVM transaction receipt.
 * id = txHash + ':' + logIndex  (PK in Oracle logs table).
 */
public record EvmLog(
        long chainId,
        String id,
        String txHash,
        long blockNum,
        int logIndex,
        String address,  // emitting contract
        String topic0,   // event signature hash (e.g. Transfer keccak256)
        String topic1,
        String topic2,
        String topic3,
        String data      // ABI-encoded non-indexed params
) {}
