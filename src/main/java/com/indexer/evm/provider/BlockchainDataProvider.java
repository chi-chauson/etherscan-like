package com.indexer.evm.provider;

import com.indexer.evm.domain.*;

import java.math.BigInteger;
import java.util.List;
import java.util.Map;

/**
 * Port — blockchain data provider.
 *
 * Two concerns are kept orthogonal:
 *   - Provider = HOW you fetch (transport, auth, rate limits).
 *   - Chain    = WHAT the data means (EVM account model here).
 *
 * Each provider adapter (Blockdaemon/Alchemy/QuickNode/stub) implements
 * this interface.  The implementation either calls JSON-RPC directly,
 * wraps Ubiquity REST, or returns stub data.
 *
 * JSON-RPC is the primary ingestion backbone; Ubiquity sits behind a
 * separate enriched-data port and never pollutes this canonical interface.
 */
public interface BlockchainDataProvider {

    /** Human-readable name, used for logging and capability registry keys. */
    String providerName();

    /** Fetch the chain's current tip block. */
    EvmBlock getLatestBlock(long chainId);

    /** Fetch a specific block by number. */
    EvmBlock getBlock(long chainId, long blockNumber);

    /** Fetch all transactions in a block (eth_getBlockByNumber with full txs). */
    List<EvmTransaction> getBlockTransactions(long chainId, long blockNumber);

    /** Fetch all event logs emitted in a block (eth_getBlockReceipts). */
    List<EvmLog> getBlockLogs(long chainId, long blockNumber);

    /**
     * Fetch internal call traces for every transaction in a block.
     * Uses trace_block / debug_traceBlockByNumber depending on provider.
     */
    List<EvmInternalTx> getBlockTraces(long chainId, long blockNumber);

    /** Current native balance (eth_getBalance). */
    BigInteger getNativeBalance(long chainId, String address);

    /** Runtime bytecode (eth_getCode). */
    String getRawBytecode(long chainId, String address);

    /**
     * Forward a raw signed transaction (eth_sendRawTransaction).
     * This is the one write path — different reliability posture.
     *
     * @return transaction hash
     */
    String sendRawTransaction(long chainId, String signedTxHex);

    /**
     * Generic JSON-RPC passthrough for the /rpc proxy endpoint.
     * Returns the raw RPC response as an untyped map.
     */
    Map<String, Object> callRpc(long chainId, String method, Object[] params);
}
