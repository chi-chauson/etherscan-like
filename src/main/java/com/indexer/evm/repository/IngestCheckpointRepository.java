package com.indexer.evm.repository;

import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
@RequiredArgsConstructor
public class IngestCheckpointRepository {

    private final NamedParameterJdbcTemplate jdbc;

    public Optional<Long> findLastBlock(long chainId, String provider) {
        List<Long> r = jdbc.query(
            "SELECT last_block FROM ingest_checkpoints WHERE chain_id=:c AND provider=:p",
            new MapSqlParameterSource("c", chainId).addValue("p", provider),
            (rs, i) -> rs.getLong("last_block"));
        return r.isEmpty() ? Optional.empty() : Optional.of(r.getFirst());
    }

    public void upsert(long chainId, String provider, long lastBlock) {
        String sql = """
            MERGE INTO ingest_checkpoints t
            USING (SELECT :chainId AS chain_id, :provider AS provider FROM DUAL) s
            ON (t.chain_id=s.chain_id AND t.provider=s.provider)
            WHEN MATCHED THEN UPDATE SET last_block = :lastBlock, updated_at = SYSTIMESTAMP
            WHEN NOT MATCHED THEN INSERT (chain_id, provider, last_block)
            VALUES (:chainId, :provider, :lastBlock)
            """;
        jdbc.update(sql, new MapSqlParameterSource()
            .addValue("chainId",   chainId)
            .addValue("provider",  provider)
            .addValue("lastBlock", lastBlock));
    }
}
