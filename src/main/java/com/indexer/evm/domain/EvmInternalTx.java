package com.indexer.evm.domain;

import java.math.BigInteger;

/**
 * Internal transaction from EVM trace (call tree node).
 * id = txHash + ':' + tracePath  (PK in Oracle internal_txs table).
 * tracePath = call-tree position, e.g. "0_2_1".
 */
public record EvmInternalTx(
        long chainId,
        String id,
        String txHash,
        long blockNum,
        String tracePath,
        String fromAddr,
        String toAddr,
        BigInteger valueWei,
        String callType,   // call / delegatecall / staticcall / create / create2
        long gasUsed,
        boolean isError
) {}
