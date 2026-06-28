package com.indexer.evm.processing;

import java.time.Instant;

/**
 * Row in the Oracle outbox table.
 * Written atomically with the state change; published to Bus 2 by OutboxRelay.
 */
public record OutboxEntry(
        Long seq,            // IDENTITY column — null before insert
        String eventId,      // UUID — client dedup key, also Kafka message key
        long chainId,
        String topic,        // target Bus 2 topic
        String partitionKey, // Kafka partition key (address or chainId:blockNum)
        String payload,      // JSON-serialized domain event
        Instant createdAt,
        boolean published
) {
    public static OutboxEntry newEntry(String eventId, long chainId, String topic,
                                       String partitionKey, String payload) {
        return new OutboxEntry(null, eventId, chainId, topic, partitionKey, payload,
            Instant.now(), false);
    }
}
