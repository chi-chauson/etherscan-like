package com.indexer.evm.provider.stub;

import com.indexer.evm.domain.*;
import com.indexer.evm.provider.BlockchainDataProvider;
import org.springframework.context.annotation.Primary;
import org.springframework.stereotype.Component;

import java.math.BigInteger;
import java.time.Instant;
import java.util.List;
import java.util.Map;

/**
 * Stub (test-double) blockchain data provider.
 *
 * Returns deterministic, realistic-looking fake data so the full pipeline
 * can be exercised end-to-end before real providers (Blockdaemon / Alchemy /
 * QuickNode) are wired in.
 *
 * Replace this with a real adapter by:
 *   1. Implementing BlockchainDataProvider for the real provider.
 *   2. Removing @Primary from this class (or making it conditional on
 *      `indexer.provider.name=stub`).
 *   3. Adding @ConditionalOnProperty(name="indexer.provider.name", havingValue="stub")
 *      to this class.
 */
@Primary
@Component
public class StubBlockchainDataProvider implements BlockchainDataProvider {

    // Simulate Ethereum mainnet cadence — one block every ~12 seconds.
    // Base block number so latestBlock advances with wall-clock time.
    private static final long BASE_BLOCK = 21_000_000L;
    private static final long BLOCK_TIME_SECS = 12L;

    private static final String MINER   = "0xde0b295669a9fd93d5f28d9ec85e40f4cb697bae";
    private static final BigInteger BASE_FEE = BigInteger.valueOf(20_000_000_000L); // 20 Gwei
    private static final BigInteger ONE_ETH  = BigInteger.TEN.pow(18);

    @Override
    public String providerName() {
        return "stub";
    }

    @Override
    public EvmBlock getLatestBlock(long chainId) {
        long blockNum = BASE_BLOCK + (System.currentTimeMillis() / (BLOCK_TIME_SECS * 1_000));
        return buildBlock(chainId, blockNum);
    }

    @Override
    public EvmBlock getBlock(long chainId, long blockNumber) {
        return buildBlock(chainId, blockNumber);
    }

    @Override
    public List<EvmTransaction> getBlockTransactions(long chainId, long blockNumber) {
        return List.of(
            buildTx(chainId, blockNumber, 0,
                "0xabcdef1234567890abcdef1234567890abcdef12",
                "0x1234567890abcdef1234567890abcdef12345678",
                BigInteger.valueOf(500_000_000_000_000_000L)),  // 0.5 ETH
            buildTx(chainId, blockNumber, 1,
                "0x1111111111111111111111111111111111111111",
                "0x2222222222222222222222222222222222222222",
                BigInteger.ZERO),
            buildTx(chainId, blockNumber, 2,
                "0x3333333333333333333333333333333333333333",
                null,   // contract creation
                BigInteger.ZERO)
        );
    }

    @Override
    public List<EvmLog> getBlockLogs(long chainId, long blockNumber) {
        String txHash = fakeTxHash(blockNumber, 0);
        // ERC-20 Transfer event signature
        String transferTopic = "0xddf252ad1be2c89b69c2b068fc378daa952ba7f163c4a11628f55a4df523b3ef";
        return List.of(
            new EvmLog(chainId, txHash + ":0", txHash, blockNumber, 0,
                "0xa0b86991c6218b36c1d19d4a2e9eb0ce3606eb48", // USDC
                transferTopic,
                "0x000000000000000000000000abcdef1234567890abcdef1234567890abcdef12",
                "0x0000000000000000000000001234567890abcdef1234567890abcdef12345678",
                null,
                "0x000000000000000000000000000000000000000000000000000000003b9aca00"),
            new EvmLog(chainId, txHash + ":1", txHash, blockNumber, 1,
                "0xc02aaa39b223fe8d0a0e5c4f27ead9083c756cc2", // WETH
                transferTopic,
                "0x0000000000000000000000001234567890abcdef1234567890abcdef12345678",
                "0x000000000000000000000000abcdef1234567890abcdef1234567890abcdef12",
                null,
                "0x0000000000000000000000000000000000000000000000000de0b6b3a7640000")
        );
    }

    @Override
    public List<EvmInternalTx> getBlockTraces(long chainId, long blockNumber) {
        String txHash = fakeTxHash(blockNumber, 0);
        return List.of(
            new EvmInternalTx(chainId, txHash + ":0", txHash, blockNumber,
                "0", "0xabcdef1234567890abcdef1234567890abcdef12",
                "0x1234567890abcdef1234567890abcdef12345678",
                BigInteger.valueOf(100_000_000_000_000_000L), "call", 21_000L, false),
            new EvmInternalTx(chainId, txHash + ":0_0", txHash, blockNumber,
                "0_0", "0x1234567890abcdef1234567890abcdef12345678",
                "0x5555555555555555555555555555555555555555",
                BigInteger.ZERO, "delegatecall", 5_000L, false)
        );
    }

    @Override
    public BigInteger getNativeBalance(long chainId, String address) {
        // Return 1 ETH for any address
        return ONE_ETH;
    }

    @Override
    public String getRawBytecode(long chainId, String address) {
        // Return minimal ERC-20 bytecode stub
        return "0x6080604052348015600e575f80fd5f80fd5b50603f80601b5f395ff3fe6080604052005b5f80fd";
    }

    @Override
    public String sendRawTransaction(long chainId, String signedTxHex) {
        // Stub: echo back a deterministic fake tx hash
        return "0x" + "ab".repeat(32);
    }

    @Override
    public Map<String, Object> callRpc(long chainId, String method, Object[] params) {
        return Map.of(
            "jsonrpc", "2.0",
            "id", 1,
            "result", switch (method) {
                case "eth_blockNumber"      -> "0x" + Long.toHexString(getLatestBlock(chainId).blockNum());
                case "eth_gasPrice"         -> "0x" + Long.toHexString(25_000_000_000L);
                case "eth_getBalance"       -> "0x" + ONE_ETH.toString(16);
                case "eth_sendRawTransaction" -> "0x" + "ab".repeat(32);
                default                     -> "0x1";
            }
        );
    }

    // ---- helpers --------------------------------------------------------

    private EvmBlock buildBlock(long chainId, long blockNum) {
        Instant blockTime = Instant.ofEpochSecond(
            1_700_000_000L + (blockNum - BASE_BLOCK) * BLOCK_TIME_SECS
        );
        return new EvmBlock(
            chainId,
            blockNum,
            fakeBlockHash(blockNum),
            fakeBlockHash(blockNum - 1),
            blockTime,
            MINER,
            15_000_000L,   // gasUsed
            30_000_000L,   // gasLimit
            BASE_FEE,
            150,           // txCount
            100_000L,      // sizeBytes
            true
        );
    }

    private EvmTransaction buildTx(long chainId, long blockNum, int index,
                                   String from, String to, BigInteger value) {
        String txHash = fakeTxHash(blockNum, index);
        BigInteger gasPrice = BigInteger.valueOf(25_000_000_000L); // 25 Gwei
        return new EvmTransaction(
            chainId, txHash, blockNum, fakeBlockHash(blockNum),
            index, from, to, value,
            21_000L, gasPrice, 21_000L,
            null, null,   // EIP-1559 fields absent on type-0
            1000L + index,
            1,            // status = success
            0,            // type = legacy
            to == null ? "0x60806040" : "0x",
            to == null ? null : "0x",
            to == null ? "0xdeadbeefdeadbeefdeadbeefdeadbeefdeadbeef" : null
        );
    }

    private static String fakeBlockHash(long blockNum) {
        return "0x" + String.format("%064x", blockNum);
    }

    private static String fakeTxHash(long blockNum, int txIndex) {
        // Deterministic: hash = blockNum * 1000 + txIndex, hex-padded to 64 chars
        long seed = blockNum * 1_000L + txIndex;
        return "0x" + String.format("%064x", seed);
    }
}
