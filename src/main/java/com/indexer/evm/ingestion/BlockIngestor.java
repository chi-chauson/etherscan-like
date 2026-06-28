package com.indexer.evm.ingestion;

import com.indexer.evm.domain.*;
import com.indexer.evm.provider.BlockchainDataProvider;
import com.indexer.evm.repository.IngestCheckpointRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import net.javacrumbs.shedlock.spring.annotation.SchedulerLock;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.util.List;

/**
 * Block ingestor — polls the provider for new blocks and pushes to Bus 1.
 *
 * Cadence: ~12 s (Ethereum mainnet slot time).  Other chains can be supported
 * by injecting a list of configured chain IDs and iterating over them.
 *
 * Disable scheduling in tests by setting indexer.ingestion.enabled=false.
 */
@Slf4j
@Component
@RequiredArgsConstructor
@ConditionalOnProperty(name = "indexer.ingestion.enabled", havingValue = "true", matchIfMissing = true)
public class BlockIngestor {

    private final BlockchainDataProvider provider;
    private final IngestKafkaProducer producer;
    private final IngestCheckpointRepository checkpointRepo;

    @Value("${indexer.ingestion.chain-id:1}")
    private long chainId;

    @Value("${indexer.ingestion.max-batch:50}")
    private int maxBatch;

    @Scheduled(fixedDelayString = "${indexer.ingestion.poll-interval-ms:12000}")
    @SchedulerLock(
        name            = "BlockIngestor_poll",
        lockAtMostFor   = "55s",   // max batch (50 blocks) can take ~50s; releases on crash
        lockAtLeastFor  = "5s"    // minimum hold so a fast pod doesn't monopolise back-to-back
    )
    public void poll() {
        try {
            EvmBlock latest = provider.getLatestBlock(chainId);
            long latestNum  = latest.blockNum();
            long checkpoint = checkpointRepo.findLastBlock(chainId, provider.providerName())
                .orElse(latestNum - 1);

            if (latestNum <= checkpoint) {
                log.debug("No new blocks. tip={} checkpoint={}", latestNum, checkpoint);
                return;
            }

            long from = checkpoint + 1;
            long to   = Math.min(latestNum, from + maxBatch - 1);
            log.info("Ingesting blocks {}–{} from provider={}", from, to, provider.providerName());

            for (long blockNum = from; blockNum <= to; blockNum++) {
                ingestBlock(blockNum);
            }

            checkpointRepo.upsert(chainId, provider.providerName(), to);

        } catch (Exception e) {
            log.error("Ingestion error for chainId={}: {}", chainId, e.getMessage(), e);
        }
    }

    private void ingestBlock(long blockNum) {
        EvmBlock block = provider.getBlock(chainId, blockNum);
        List<EvmTransaction> txs    = provider.getBlockTransactions(chainId, blockNum);
        List<EvmLog> logs            = provider.getBlockLogs(chainId, blockNum);
        List<EvmInternalTx> traces   = provider.getBlockTraces(chainId, blockNum);

        producer.sendBlock(block, provider.providerName());
        producer.sendTransactions(txs, provider.providerName());
        producer.sendLogs(logs, provider.providerName());
        producer.sendTraces(traces, provider.providerName());

        log.debug("Queued block={} txs={} logs={} traces={}",
            blockNum, txs.size(), logs.size(), traces.size());
    }
}
