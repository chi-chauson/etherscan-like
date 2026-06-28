package com.indexer.evm.domain;

import java.math.BigInteger;

/**
 * Canonical EVM transaction.
 * to_addr is null for contract-creation transactions.
 */
public record EvmTransaction(
        long chainId,
        String txHash,
        long blockNum,
        String blockHash,
        int txIndex,
        String fromAddr,
        String toAddr,            // null = contract creation
        BigInteger valueWei,
        long gas,
        BigInteger gasPriceWei,   // null for EIP-1559 type-2 txs
        long gasUsed,
        BigInteger maxFeeWei,     // EIP-1559
        BigInteger maxPrioWei,    // EIP-1559
        long nonce,
        int status,               // 1 = success, 0 = reverted
        int txType,               // 0 = legacy, 1 = EIP-2930, 2 = EIP-1559
        String inputData,         // hex-encoded calldata
        String methodId,          // first 4 bytes of input (0x + 8 hex)
        String contractCreated    // address of contract if creation tx
) {}
