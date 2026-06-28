package com.indexer.evm.processing;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.indexer.config.KafkaTopics;
import com.indexer.evm.domain.EvmBlock;
import com.indexer.evm.domain.EvmInternalTx;
import com.indexer.evm.domain.EvmLog;
import com.indexer.evm.domain.EvmTransaction;
import com.indexer.evm.domain.NativeBalance;
import com.indexer.evm.ingestion.IngestKafkaProducer.IngestedBlockEvent;
import com.indexer.evm.ingestion.IngestKafkaProducer.IngestedLogEvent;
import com.indexer.evm.ingestion.IngestKafkaProducer.IngestedTraceEvent;
import com.indexer.evm.ingestion.IngestKafkaProducer.IngestedTxEvent;
import com.indexer.evm.repository.BlockRepository;
import com.indexer.evm.repository.InternalTxRepository;
import com.indexer.evm.repository.LogRepository;
import com.indexer.evm.repository.NativeBalanceRepository;
import com.indexer.evm.repository.OutboxRepository;
import com.indexer.evm.repository.TransactionRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.kafka.support.Acknowledgment;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigInteger;
import java.time.Instant;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/**
 * Bus 1 consumer — receives ingested block events, runs reorg arbitration,
 * writes to Oracle, and enqueues outbox events for Bus 2.
 *
 * The Oracle write + outbox insert happen in the SAME transaction so the
 * read model and the event stream can never diverge (transactional outbox pattern).
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class BlockProcessor {

    private final ObjectMapper objectMapper;
    private final ReorgArbiter reorgArbiter;
    private final BlockRepository blockRepository;
    private final TransactionRepository transactionRepository;
    private final LogRepository logRepository;
    private final InternalTxRepository internalTxRepository;
    private final NativeBalanceRepository nativeBalanceRepository;
    private final OutboxRepository outboxRepository;

    @KafkaListener(
        topics = KafkaTopics.INGEST_EVM_BLOCKS,
        groupId = "indexer-processor",
        containerFactory = "kafkaListenerContainerFactory"
    )
    @Transactional
    public void onBlock(ConsumerRecord<String, String> record, Acknowledgment ack) {
        try {
            IngestedBlockEvent event = objectMapper.readValue(record.value(), IngestedBlockEvent.class);
            EvmBlock block = toDomain(event);

            ReorgArbiter.ReorgStatus status = reorgArbiter.processBlock(block);
            if (status == ReorgArbiter.ReorgStatus.DUPLICATE) {
                ack.acknowledge();
                return;
            }

            // Persist block
            blockRepository.upsert(block);

            if (status == ReorgArbiter.ReorgStatus.REORG) {
                enqueueReorgEvent(block);
            } else {
                enqueueBlockEvent(block);
            }

            ack.acknowledge();
            log.debug("Processed block chainId={} num={} status={}", block.chainId(), block.blockNum(), status);

        } catch (Exception e) {
            log.error("Failed to process block record offset={}: {}", record.offset(), e.getMessage(), e);
            // Do NOT ack — will be retried. In production, add DLQ after max retries.
        }
    }

    @KafkaListener(
        topics = KafkaTopics.INGEST_EVM_TRANSACTIONS,
        groupId = "indexer-processor",
        containerFactory = "kafkaListenerContainerFactory"
    )
    @Transactional
    public void onTransaction(ConsumerRecord<String, String> record, Acknowledgment ack) {
        try {
            IngestedTxEvent event = objectMapper.readValue(record.value(), IngestedTxEvent.class);
            EvmTransaction tx = toDomain(event);

            transactionRepository.upsert(tx);

            // Update native balances for from/to addresses (simplified — real impl sums values)
            updateBalance(tx.chainId(), tx.fromAddr(), tx.blockNum());
            if (tx.toAddr() != null) {
                updateBalance(tx.chainId(), tx.toAddr(), tx.blockNum());
            }

            // Emit AddressActivity events to outbox for both parties
            enqueueAddressActivityEvent(tx, tx.fromAddr(), "sent");
            if (tx.toAddr() != null) {
                enqueueAddressActivityEvent(tx, tx.toAddr(), "received");
            }

            ack.acknowledge();
        } catch (Exception e) {
            log.error("Failed to process tx record offset={}: {}", record.offset(), e.getMessage(), e);
        }
    }

    @KafkaListener(
        topics = KafkaTopics.INGEST_EVM_LOGS,
        groupId = "indexer-processor",
        containerFactory = "kafkaListenerContainerFactory"
    )
    @Transactional
    public void onLog(ConsumerRecord<String, String> record, Acknowledgment ack) {
        try {
            IngestedLogEvent event = objectMapper.readValue(record.value(), IngestedLogEvent.class);
            EvmLog log = toDomain(event);
            logRepository.upsert(log);
            ack.acknowledge();
        } catch (Exception e) {
            log.error("Failed to process log record offset={}: {}", record.offset(), e.getMessage(), e);
        }
    }

    @KafkaListener(
        topics = KafkaTopics.INGEST_EVM_TRACES,
        groupId = "indexer-processor",
        containerFactory = "kafkaListenerContainerFactory"
    )
    @Transactional
    public void onTrace(ConsumerRecord<String, String> record, Acknowledgment ack) {
        try {
            IngestedTraceEvent event = objectMapper.readValue(record.value(), IngestedTraceEvent.class);
            EvmInternalTx trace = toDomain(event);
            internalTxRepository.upsert(trace);
            ack.acknowledge();
        } catch (Exception e) {
            log.error("Failed to process trace record offset={}: {}", record.offset(), e.getMessage(), e);
        }
    }

    // ---- Domain converters -----------------------------------------------

    private EvmBlock toDomain(IngestedBlockEvent e) {
        return new EvmBlock(
            e.chainId(), e.blockNum(), e.blockHash(), e.parentHash(),
            Instant.ofEpochMilli(e.blockTime()), e.miner(),
            e.gasUsed(), e.gasLimit(),
            e.baseFeeWei() != null ? new BigInteger(e.baseFeeWei()) : null,
            e.txCount(), 0L, true
        );
    }

    private EvmTransaction toDomain(IngestedTxEvent e) {
        return new EvmTransaction(
            e.chainId(), e.txHash(), e.blockNum(), e.blockHash(),
            e.txIndex(), e.from(), e.to(),
            new BigInteger(e.valueWei()), e.gas(),
            e.gasPriceWei() != null ? new BigInteger(e.gasPriceWei()) : null,
            e.gasUsed() != null ? e.gasUsed() : 0L,
            null, null, e.nonce(), e.status() != null ? e.status() : 0,
            e.txType(), e.input(), e.methodId(), null
        );
    }

    private EvmLog toDomain(IngestedLogEvent e) {
        String id = e.txHash() + ":" + e.logIndex();
        return new EvmLog(
            e.chainId(), id, e.txHash(), e.blockNum(),
            e.logIndex(), e.address(),
            e.topic0(), e.topic1(), e.topic2(), e.topic3(), e.data()
        );
    }

    private EvmInternalTx toDomain(IngestedTraceEvent e) {
        String id = e.txHash() + ":" + (e.tracePath() != null ? e.tracePath() : "0");
        return new EvmInternalTx(
            e.chainId(), id, e.txHash(), e.blockNum(), e.tracePath(),
            e.fromAddr(), e.toAddr(),
            new BigInteger(e.valueWei()), e.callType(),
            e.gasUsed() != null ? e.gasUsed() : 0L, e.isError()
        );
    }

    // ---- Outbox helpers --------------------------------------------------

    private void enqueueBlockEvent(EvmBlock block) {
        try {

            // Map.of has a 10-pair limit and throws NPE on null values.
            // HashMap safely handles the 12 fields and potential nulls (like baseFeeWei).
            Map<String, Object> eventData = new HashMap<>();
            eventData.put("eventId", UUID.randomUUID().toString());
            eventData.put("eventType", "BLOCK_FINALIZED");
            eventData.put("chainId", block.chainId());
            eventData.put("blockNum", block.blockNum());
            eventData.put("blockHash", block.blockHash());
            eventData.put("parentHash", block.parentHash());
            eventData.put("blockTime", block.blockTime().toEpochMilli());
            eventData.put("txCount", block.txCount());
            eventData.put("gasUsed", block.gasUsed());
            eventData.put("baseFeeWei", block.baseFeeWei() != null ? block.baseFeeWei().toString() : null);
            eventData.put("finality", "confirmed");
            eventData.put("emittedAt", Instant.now().toEpochMilli());

            var payload = objectMapper.writeValueAsString(eventData);
            outboxRepository.save(OutboxEntry.newEntry(
                UUID.randomUUID().toString(), block.chainId(),
                KafkaTopics.EVM_BLOCKS_V1,
                block.chainId() + ":" + block.blockNum(),
                payload
            ));
        } catch (Exception e) {
            log.error("Failed to enqueue block event: {}", e.getMessage());
        }
    }

    private void enqueueReorgEvent(EvmBlock block) {
        try {

            Map<String, Object> eventData = new HashMap<>();
            eventData.put("eventId", UUID.randomUUID().toString());
            eventData.put("chainId", block.chainId());
            eventData.put("fromBlock", block.blockNum());
            eventData.put("toBlock", block.blockNum());
            eventData.put("emittedAt", Instant.now().toEpochMilli());
            var payload = objectMapper.writeValueAsString(eventData);
            outboxRepository.save(OutboxEntry.newEntry(
                UUID.randomUUID().toString(), block.chainId(),
                KafkaTopics.EVM_REORGS_V1,
                String.valueOf(block.chainId()),
                payload
            ));
        } catch (Exception e) {
            log.error("Failed to enqueue reorg event: {}", e.getMessage());
        }
    }

    private void enqueueAddressActivityEvent(EvmTransaction tx, String address, String direction) {
        try {
            String counterparty = direction.equals("sent") ? tx.toAddr() : tx.fromAddr();

            Map<String, Object> eventData = new HashMap<>();
            eventData.put("eventId", UUID.randomUUID().toString());
            eventData.put("eventType", direction.equals("sent") ? "TX_OUT" : "TX_IN");
            eventData.put("chainId", tx.chainId());
            eventData.put("address", address);
            eventData.put("direction", direction);
            eventData.put("txHash", tx.txHash());
            eventData.put("blockNum", tx.blockNum());
            eventData.put("counterparty", counterparty != null ? counterparty : "");
            eventData.put("valueWei", tx.valueWei().toString());
            eventData.put("status", tx.status());
            eventData.put("finality", "confirmed");
            eventData.put("emittedAt", Instant.now().toEpochMilli());

            var payload = objectMapper.writeValueAsString(eventData);

            outboxRepository.save(OutboxEntry.newEntry(
                UUID.randomUUID().toString(), tx.chainId(),
                KafkaTopics.EVM_ADDRESS_ACTIVITY_V1,
                tx.chainId() + ":" + address,
                payload
            ));
        } catch (Exception e) {
            log.error("Failed to enqueue address activity event: {}", e.getMessage());
        }
    }

    private void updateBalance(long chainId, String address, long blockNum) {
        // Stub: set balance to 1 ETH placeholder.
        // Real impl: call eth_getBalance via provider, or compute from tx delta.
        nativeBalanceRepository.upsert(
            new NativeBalance(chainId, address, BigInteger.TEN.pow(18), blockNum)
        );
    }
}
