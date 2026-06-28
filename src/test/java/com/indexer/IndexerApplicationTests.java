package com.indexer;

import com.indexer.evm.provider.stub.StubBlockchainDataProvider;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest
@ActiveProfiles("test")
class IndexerApplicationTests {

    @Autowired
    StubBlockchainDataProvider stubProvider;

    @Test
    void contextLoads() {
        // Verifies Spring context starts successfully with the stub provider.
    }

    @Test
    void stubProviderReturnsLatestBlock() {
        var block = stubProvider.getLatestBlock(1L);
        assertThat(block).isNotNull();
        assertThat(block.chainId()).isEqualTo(1L);
        assertThat(block.blockNum()).isGreaterThan(21_000_000L);
        assertThat(block.blockHash()).startsWith("0x");
        assertThat(block.gasLimit()).isEqualTo(30_000_000L);
    }

    @Test
    void stubProviderReturnsTransactions() {
        var txs = stubProvider.getBlockTransactions(1L, 21_000_001L);
        assertThat(txs).hasSize(3);
        assertThat(txs.getFirst().chainId()).isEqualTo(1L);
        assertThat(txs.getFirst().blockNum()).isEqualTo(21_000_001L);
    }

    @Test
    void stubProviderReturnsLogs() {
        var logs = stubProvider.getBlockLogs(1L, 21_000_001L);
        assertThat(logs).isNotEmpty();
        assertThat(logs.getFirst().topic0()).startsWith("0x");
    }

    @Test
    void stubProviderReturnsBalance() {
        var balance = stubProvider.getNativeBalance(1L,
            "0xde0b295669a9fd93d5f28d9ec85e40f4cb697bae");
        assertThat(balance).isPositive();
    }
}
