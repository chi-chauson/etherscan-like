package com.indexer.evm.repository;

import com.indexer.common.domain.PagedResult;
import com.indexer.evm.domain.EvmLog;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Repository;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.List;

@Repository
@RequiredArgsConstructor
public class LogRepository {

    private final NamedParameterJdbcTemplate jdbc;

    private static EvmLog mapRow(ResultSet rs, int i) throws SQLException {
        return new EvmLog(
            rs.getLong("chain_id"),
            rs.getString("id"),
            rs.getString("tx_hash"),
            rs.getLong("block_num"),
            rs.getInt("log_index"),
            rs.getString("address"),
            rs.getString("topic0"),
            rs.getString("topic1"),
            rs.getString("topic2"),
            rs.getString("topic3"),
            rs.getString("data")
        );
    }

    public void upsert(EvmLog l) {
        String sql = """
            MERGE INTO logs t
            USING (SELECT :chainId AS chain_id, :id AS id FROM DUAL) s
            ON (t.chain_id = s.chain_id AND t.id = s.id)
            WHEN MATCHED THEN UPDATE SET
              tx_hash = :txHash, block_num = :blockNum, log_index = :logIndex,
              address = :address, topic0 = :topic0, topic1 = :topic1,
              topic2  = :topic2, topic3 = :topic3, data = :data
            WHEN NOT MATCHED THEN INSERT
              (chain_id, id, tx_hash, block_num, log_index,
               address, topic0, topic1, topic2, topic3, data)
            VALUES
              (:chainId, :id, :txHash, :blockNum, :logIndex,
               :address, :topic0, :topic1, :topic2, :topic3, :data)
            """;
        jdbc.update(sql, new MapSqlParameterSource()
            .addValue("chainId",  l.chainId())
            .addValue("id",       l.id())
            .addValue("txHash",   l.txHash())
            .addValue("blockNum", l.blockNum())
            .addValue("logIndex", l.logIndex())
            .addValue("address",  l.address())
            .addValue("topic0",   l.topic0())
            .addValue("topic1",   l.topic1())
            .addValue("topic2",   l.topic2())
            .addValue("topic3",   l.topic3())
            .addValue("data",     l.data()));
    }

    public List<EvmLog> findByTxHash(long chainId, String txHash) {
        String sql = """
            SELECT * FROM logs
            WHERE chain_id = :chainId AND tx_hash = :txHash
            ORDER BY log_index
            """;
        return jdbc.query(sql,
            new MapSqlParameterSource("chainId", chainId).addValue("txHash", txHash),
            LogRepository::mapRow);
    }

    public PagedResult<EvmLog> findByFilter(long chainId, String address, String topic0,
                                             Long fromBlock, Long toBlock, int limit, String cursor) {
        long cursorBlock = cursor != null
            ? Long.parseLong(new String(java.util.Base64.getDecoder().decode(cursor)))
            : (fromBlock != null ? fromBlock : 0L);

        var params = new MapSqlParameterSource()
            .addValue("chainId",    chainId)
            .addValue("cursorBlock", cursorBlock)
            .addValue("limit",      limit + 1);

        var conditions = new ArrayList<String>();
        conditions.add("chain_id = :chainId");
        conditions.add("block_num >= :cursorBlock");

        if (address != null && !address.isBlank()) {
            conditions.add("address = :address");
            params.addValue("address", address.toLowerCase());
        }
        if (topic0 != null && !topic0.isBlank()) {
            conditions.add("topic0 = :topic0");
            params.addValue("topic0", topic0.toLowerCase());
        }
        if (toBlock != null) {
            conditions.add("block_num <= :toBlock");
            params.addValue("toBlock", toBlock);
        }

        String where = String.join(" AND ", conditions);
        String sql = "SELECT * FROM logs WHERE " + where +
            " ORDER BY block_num, log_index FETCH FIRST :limit ROWS ONLY";

        List<EvmLog> rows = jdbc.query(sql, params, LogRepository::mapRow);
        boolean hasMore = rows.size() > limit;
        List<EvmLog> page = hasMore ? rows.subList(0, limit) : rows;
        String nextCursor = hasMore
            ? java.util.Base64.getEncoder().encodeToString(
                  String.valueOf(page.getLast().blockNum()).getBytes())
            : null;
        return PagedResult.of(page, nextCursor, page.size());
    }
}
