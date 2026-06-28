package com.indexer.evm.ingestion;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.indexer.config.KafkaTopics;
import com.indexer.evm.domain.*;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.stereotype.Component;

import java.time.Instant;
import java.util.List;

/**
 * Bus 1 producer — sends raw ingested data to the internal ingest topics.
 *
 * Key schema: "chainId:blockNum" so all data for a block lands on the same
 * partition regardless of which provider sent it.
 *
 * NOTE: In production this should use Avro + Confluent Schema Registry.
 * The payload POJOs below match the Avro schemas in kafka_schemas.avsc.
 * JSON is used here for simplicity in the stub phase.
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class IngestKafkaProducer {

    private final KafkaTemplate<String, String> kafkaTemplate;
    private final ObjectMapper objectMapper;

    // ---- Bus 1 event POJOs (mirrors Avro schema shapes) ----------------

    public record SourceMeta(String provider, long ingestedAt, String confidence) {}

    public record IngestedBlockEvent(
        long chainId, long blockNum, String blockHash, String parentHash,
        long blockTime, String miner, long gasUsed, long gasLimit,
        String baseFeeWei, int txCount, SourceMeta source
    ) {}

    public record IngestedTxEvent(
        long chainId, String txHash, long blockNum, String blockHash,
        int txIndex, String from, String to, String valueWei,
        long gas, String gasPriceWei, Long gasUsed, long nonce,
        Integer status, int txType, String input, String methodId,
        SourceMeta source
    ) {}

    public record IngestedLogEvent(
        long chainId, String txHash, long blockNum, int logIndex,
        String address, String topic0, String topic1, String topic2, String topic3,
        String data, SourceMeta source
    ) {}

    public record IngestedTraceEvent(
        long chainId, String txHash, long blockNum, String tracePath,
        String fromAddr, String toAddr, String valueWei, String callType,
        Long gasUsed, boolean isError, SourceMeta source
    ) {}

    // ---- Send methods ---------------------------------------------------

    public void sendBlock(EvmBlock block, String providerName) {
        var source = new SourceMeta(providerName, Instant.now().toEpochMilli(), "tip");
        var event = new IngestedBlockEvent(
            block.chainId(), block.blockNum(), block.blockHash(), block.parentHash(),
            block.blockTime().toEpochMilli(), block.miner(),
            block.gasUsed(), block.gasLimit(),
            block.baseFeeWei() != null ? block.baseFeeWei().toString() : null,
            block.txCount(), source
        );
        String key = block.chainId() + ":" + block.blockNum();
        send(KafkaTopics.INGEST_EVM_BLOCKS, key, event);
    }

    public void sendTransactions(List<EvmTransaction> txs, String providerName) {
        if (txs.isEmpty()) return;
        long blockNum = txs.getFirst().blockNum();
        long chainId  = txs.getFirst().chainId();
        String key = chainId + ":" + blockNum;

        var source = new SourceMeta(providerName, Instant.now().toEpochMilli(), "tip");
        for (EvmTransaction tx : txs) {
            var event = new IngestedTxEvent(
                tx.chainId(), tx.txHash(), tx.blockNum(), tx.blockHash(),
                tx.txIndex(), tx.fromAddr(), tx.toAddr(),
                tx.valueWei().toString(),
                tx.gas(),
                tx.gasPriceWei() != null ? tx.gasPriceWei().toString() : null,
                tx.gasUsed(),
                tx.nonce(), tx.status(), tx.txType(),
                tx.inputData(), tx.methodId(), source
            );
            send(KafkaTopics.INGEST_EVM_TRANSACTIONS, key, event);
        }
    }

    public void sendLogs(List<EvmLog> logs, String providerName) {
        if (logs.isEmpty()) return;
        long blockNum = logs.getFirst().blockNum();
        long chainId  = logs.getFirst().chainId();
        String key = chainId + ":" + blockNum;

        var source = new SourceMeta(providerName, Instant.now().toEpochMilli(), "tip");
        for (EvmLog log : logs) {
            var event = new IngestedLogEvent(
                log.chainId(), log.txHash(), log.blockNum(), log.logIndex(),
                log.address(), log.topic0(), log.topic1(), log.topic2(), log.topic3(),
                log.data(), source
            );
            send(KafkaTopics.INGEST_EVM_LOGS, key, event);
        }
    }

    public void sendTraces(List<EvmInternalTx> traces, String providerName) {
        if (traces.isEmpty()) return;
        long blockNum = traces.getFirst().blockNum();
        long chainId  = traces.getFirst().chainId();
        String key = chainId + ":" + blockNum;

        var source = new SourceMeta(providerName, Instant.now().toEpochMilli(), "tip");
        for (EvmInternalTx trace : traces) {
            var event = new IngestedTraceEvent(
                trace.chainId(), trace.txHash(), trace.blockNum(), trace.tracePath(),
                trace.fromAddr(), trace.toAddr(), trace.valueWei().toString(),
                trace.callType(), trace.gasUsed(), trace.isError(), source
            );
            send(KafkaTopics.INGEST_EVM_TRACES, key, event);
        }
    }

    // ---- Internal -------------------------------------------------------

    private void send(String topic, String key, Object payload) {
        try {
            String json = objectMapper.writeValueAsString(payload);
            kafkaTemplate.send(topic, key, json)
                .whenComplete((result, ex) -> {
                    if (ex != null) {
                        log.error("Failed to send to topic={} key={}: {}", topic, key, ex.getMessage());
                    }
                });
        } catch (JsonProcessingException e) {
            log.error("Serialization failure for topic={}: {}", topic, e.getMessage());
        }
    }
}
