package com.indexer.evm.repository;

import com.indexer.common.domain.PagedResult;
import com.indexer.evm.domain.EvmBlock;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Repository;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.Instant;
import java.math.BigInteger;
import java.util.List;
import java.util.Optional;

@Repository
@RequiredArgsConstructor
public class BlockRepository {

    private final NamedParameterJdbcTemplate jdbc;

    private static EvmBlock mapRow(ResultSet rs, int i) throws SQLException {
        String baseFee = rs.getString("base_fee_wei");
        return new EvmBlock(
            rs.getLong("chain_id"),
            rs.getLong("block_num"),
            rs.getString("block_hash"),
            rs.getString("parent_hash"),
            rs.getTimestamp("block_time").toInstant(),
            rs.getString("miner"),
            rs.getLong("gas_used"),
            rs.getLong("gas_limit"),
            baseFee != null ? new BigInteger(baseFee) : null,
            rs.getInt("tx_count"),
            rs.getLong("size_bytes"),
            "Y".equals(rs.getString("is_canonical"))
        );
    }

    public void upsert(EvmBlock b) {
        String sql = """
            MERGE INTO blocks t
            USING (SELECT :chainId AS chain_id, :blockNum AS block_num FROM DUAL) s
            ON (t.chain_id = s.chain_id AND t.block_num = s.block_num)
            WHEN MATCHED THEN UPDATE SET
              block_hash  = :blockHash,
              parent_hash = :parentHash,
              block_time  = :blockTime,
              miner       = :miner,
              gas_used    = :gasUsed,
              gas_limit   = :gasLimit,
              base_fee_wei= :baseFeeWei,
              tx_count    = :txCount,
              size_bytes  = :sizeBytes,
              is_canonical= :isCanonical
            WHEN NOT MATCHED THEN INSERT
              (chain_id, block_num, block_hash, parent_hash, block_time,
               miner, gas_used, gas_limit, base_fee_wei, tx_count, size_bytes, is_canonical)
            VALUES
              (:chainId, :blockNum, :blockHash, :parentHash, :blockTime,
               :miner, :gasUsed, :gasLimit, :baseFeeWei, :txCount, :sizeBytes, :isCanonical)
            """;

        jdbc.update(sql, new MapSqlParameterSource()
            .addValue("chainId",     b.chainId())
            .addValue("blockNum",    b.blockNum())
            .addValue("blockHash",   b.blockHash())
            .addValue("parentHash",  b.parentHash())
            .addValue("blockTime",   Timestamp.from(b.blockTime()))
            .addValue("miner",       b.miner())
            .addValue("gasUsed",     b.gasUsed())
            .addValue("gasLimit",    b.gasLimit())
            .addValue("baseFeeWei",  b.baseFeeWei() != null ? b.baseFeeWei().toString() : null)
            .addValue("txCount",     b.txCount())
            .addValue("sizeBytes",   b.sizeBytes())
            .addValue("isCanonical", b.isCanonical() ? "Y" : "N")
        );
    }

    public Optional<EvmBlock> findByNumber(long chainId, long blockNum) {
        String sql = """
            SELECT * FROM blocks
            WHERE chain_id = :chainId AND block_num = :blockNum
            """;
        List<EvmBlock> results = jdbc.query(sql,
            new MapSqlParameterSource("chainId", chainId).addValue("blockNum", blockNum),
            BlockRepository::mapRow);
        return results.isEmpty() ? Optional.empty() : Optional.of(results.getFirst());
    }

    public Optional<EvmBlock> findByHash(long chainId, String hash) {
        String sql = """
            SELECT * FROM blocks
            WHERE chain_id = :chainId AND block_hash = :hash
            """;
        List<EvmBlock> results = jdbc.query(sql,
            new MapSqlParameterSource("chainId", chainId).addValue("hash", hash),
            BlockRepository::mapRow);
        return results.isEmpty() ? Optional.empty() : Optional.of(results.getFirst());
    }

    public Optional<EvmBlock> findLatestCanonical(long chainId) {
        String sql = """
            SELECT * FROM blocks
            WHERE chain_id = :chainId AND is_canonical = 'Y'
            ORDER BY block_num DESC
            FETCH FIRST 1 ROWS ONLY
            """;
        List<EvmBlock> results = jdbc.query(sql,
            new MapSqlParameterSource("chainId", chainId),
            BlockRepository::mapRow);
        return results.isEmpty() ? Optional.empty() : Optional.of(results.getFirst());
    }

    public void markOrphaned(long chainId, long blockNum, String blockHash) {
        String sql = """
            UPDATE blocks SET is_canonical = 'N'
            WHERE chain_id = :chainId AND block_num = :blockNum AND block_hash = :blockHash
            """;
        jdbc.update(sql, new MapSqlParameterSource()
            .addValue("chainId",   chainId)
            .addValue("blockNum",  blockNum)
            .addValue("blockHash", blockHash));
    }
}
