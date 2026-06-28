package com.indexer.evm.repository;

import com.indexer.evm.processing.OutboxEntry;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Repository;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.util.List;

@Repository
@RequiredArgsConstructor
public class OutboxRepository {

    private final NamedParameterJdbcTemplate jdbc;

    private static OutboxEntry mapRow(ResultSet rs, int i) throws SQLException {
        Timestamp createdAt = rs.getTimestamp("created_at");
        return new OutboxEntry(
            rs.getLong("seq"),
            rs.getString("event_id"),
            rs.getLong("chain_id"),
            rs.getString("topic"),
            rs.getString("partition_key"),
            rs.getString("payload"),
            createdAt != null ? createdAt.toInstant() : null,
            "Y".equals(rs.getString("published"))
        );
    }

    public void save(OutboxEntry entry) {
        String sql = """
            INSERT INTO outbox (event_id, chain_id, topic, partition_key, payload, published)
            VALUES (:eventId, :chainId, :topic, :partitionKey, :payload, 'N')
            """;
        jdbc.update(sql, new MapSqlParameterSource()
            .addValue("eventId",      entry.eventId())
            .addValue("chainId",      entry.chainId())
            .addValue("topic",        entry.topic())
            .addValue("partitionKey", entry.partitionKey())
            .addValue("payload",      entry.payload()));
    }

    public List<OutboxEntry> findUnpublished(int limit) {
        String sql = """
            SELECT * FROM outbox WHERE published = 'N'
            ORDER BY seq FETCH FIRST :limit ROWS ONLY
            """;
        return jdbc.query(sql, new MapSqlParameterSource("limit", limit), OutboxRepository::mapRow);
    }

    public void markPublished(List<Long> seqs) {
        if (seqs.isEmpty()) return;
        jdbc.update(
            "UPDATE outbox SET published = 'Y' WHERE seq IN (:seqs)",
            new MapSqlParameterSource("seqs", seqs));
    }
}
