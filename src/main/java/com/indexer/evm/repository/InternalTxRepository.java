package com.indexer.evm.repository;

import com.indexer.common.domain.PagedResult;
import com.indexer.evm.domain.EvmInternalTx;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Repository;

import java.math.BigInteger;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.Base64;
import java.util.List;

@Repository
@RequiredArgsConstructor
public class InternalTxRepository {

    private final NamedParameterJdbcTemplate jdbc;

    private static EvmInternalTx mapRow(ResultSet rs, int i) throws SQLException {
        String v = rs.getString("value_wei");
        return new EvmInternalTx(
            rs.getLong("chain_id"),
            rs.getString("id"),
            rs.getString("tx_hash"),
            rs.getLong("block_num"),
            rs.getString("trace_path"),
            rs.getString("from_addr"),
            rs.getString("to_addr"),
            v != null ? new BigInteger(v) : BigInteger.ZERO,
            rs.getString("call_type"),
            rs.getLong("gas_used"),
            "Y".equals(rs.getString("is_error"))
        );
    }

    public void upsert(EvmInternalTx t) {
        String sql = """
            MERGE INTO internal_txs tt
            USING (SELECT :chainId AS chain_id, :id AS id FROM DUAL) s
            ON (tt.chain_id = s.chain_id AND tt.id = s.id)
            WHEN MATCHED THEN UPDATE SET
              tx_hash = :txHash, block_num = :blockNum, trace_path = :tracePath,
              from_addr = :fromAddr, to_addr = :toAddr, value_wei = :valueWei,
              call_type = :callType, gas_used = :gasUsed, is_error = :isError
            WHEN NOT MATCHED THEN INSERT
              (chain_id, id, tx_hash, block_num, trace_path,
               from_addr, to_addr, value_wei, call_type, gas_used, is_error)
            VALUES
              (:chainId, :id, :txHash, :blockNum, :tracePath,
               :fromAddr, :toAddr, :valueWei, :callType, :gasUsed, :isError)
            """;
        jdbc.update(sql, new MapSqlParameterSource()
            .addValue("chainId",   t.chainId())
            .addValue("id",        t.id())
            .addValue("txHash",    t.txHash())
            .addValue("blockNum",  t.blockNum())
            .addValue("tracePath", t.tracePath())
            .addValue("fromAddr",  t.fromAddr())
            .addValue("toAddr",    t.toAddr())
            .addValue("valueWei",  t.valueWei().toString())
            .addValue("callType",  t.callType())
            .addValue("gasUsed",   t.gasUsed())
            .addValue("isError",   t.isError() ? "Y" : "N"));
    }

    public List<EvmInternalTx> findByTxHash(long chainId, String txHash) {
        return jdbc.query(
            "SELECT * FROM internal_txs WHERE chain_id = :c AND tx_hash = :h ORDER BY id",
            new MapSqlParameterSource("c", chainId).addValue("h", txHash),
            InternalTxRepository::mapRow);
    }

    public PagedResult<EvmInternalTx> findByAddress(long chainId, String address, int limit, String cursor) {
        long cursorBlock = cursor != null
            ? Long.parseLong(new String(Base64.getDecoder().decode(cursor)))
            : Long.MAX_VALUE;
        String sql = """
            SELECT * FROM internal_txs
            WHERE chain_id = :c AND (from_addr = :a OR to_addr = :a) AND block_num < :cursor
            ORDER BY block_num DESC FETCH FIRST :limit ROWS ONLY
            """;
        List<EvmInternalTx> rows = jdbc.query(sql,
            new MapSqlParameterSource("c", chainId)
                .addValue("a", address).addValue("cursor", cursorBlock).addValue("limit", limit + 1),
            InternalTxRepository::mapRow);
        boolean hasMore = rows.size() > limit;
        List<EvmInternalTx> page = hasMore ? rows.subList(0, limit) : rows;
        String next = hasMore
            ? Base64.getEncoder().encodeToString(String.valueOf(page.getLast().blockNum()).getBytes())
            : null;
        return PagedResult.of(page, next, page.size());
    }
}
