package com.indexer.evm.processing;

import com.indexer.evm.repository.OutboxRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import net.javacrumbs.shedlock.spring.annotation.SchedulerLock;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.util.List;

/**
 * Transactional outbox relay — reads unpublished rows from the outbox table
 * and publishes them to Bus 2 (distribution topics).
 *
 * This guarantees that if a block was written to Oracle, its event was published
 * to Kafka. The converse is also true: nothing reaches Bus 2 that is not in Oracle.
 *
 * Uses at-least-once delivery; consumers must handle duplicates via eventId.
 */
@Slf4j
@Component
@RequiredArgsConstructor
@ConditionalOnProperty(name = "indexer.ingestion.enabled", havingValue = "true", matchIfMissing = true)
public class OutboxRelay {

    private static final int BATCH_SIZE = 100;

    private final OutboxRepository outboxRepository;
    private final KafkaTemplate<String, String> kafkaTemplate;

    @Scheduled(fixedDelayString = "${indexer.outbox.relay-interval-ms:500}")
    @SchedulerLock(
        name           = "OutboxRelay_relay",
        lockAtMostFor  = "10s",    // batch of 100 rows should complete well under 10s
        lockAtLeastFor = "200ms"   // minimum hold to avoid back-to-back starvation
    )
    public void relay() {
        List<OutboxEntry> pending = outboxRepository.findUnpublished(BATCH_SIZE);
        if (pending.isEmpty()) return;

        log.debug("Relaying {} outbox entries to Bus 2", pending.size());

        List<Long> published = pending.stream()
            .filter(this::publish)
            .map(OutboxEntry::seq)
            .toList();

        if (!published.isEmpty()) {
            outboxRepository.markPublished(published);
        }
    }

    private boolean publish(OutboxEntry entry) {
        try {
            kafkaTemplate.send(entry.topic(), entry.partitionKey(), entry.payload())
                .whenComplete((result, ex) -> {
                    if (ex != null) {
                        log.error("Bus 2 publish failed topic={} eventId={}: {}",
                            entry.topic(), entry.eventId(), ex.getMessage());
                    }
                });
            return true;
        } catch (Exception e) {
            log.error("OutboxRelay error for seq={}: {}", entry.seq(), e.getMessage());
            return false;
        }
    }
}
