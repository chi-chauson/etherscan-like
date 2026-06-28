package com.indexer.evm.domain;

import java.math.BigInteger;
import java.time.Instant;

/**
 * Canonical EVM block — chain-family-scoped domain model.
 * Stored in Oracle blocks table. Immutable value object.
 */
public record EvmBlock(
        long chainId,
        long blockNum,
        String blockHash,
        String parentHash,
        Instant blockTime,
        String miner,
        long gasUsed,
        long gasLimit,
        BigInteger baseFeeWei,    // null before EIP-1559 (pre-London)
        int txCount,
        long sizeBytes,
        boolean isCanonical       // false if reorged out
) {}
