package com.indexer.evm.repository;

import com.indexer.common.domain.PagedResult;
import com.indexer.evm.domain.TokenTransfer;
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
public class TokenTransferRepository {

    private final NamedParameterJdbcTemplate jdbc;

    private static TokenTransfer mapRow(ResultSet rs, int i) throws SQLException {
        String amt = rs.getString("amount");
        return new TokenTransfer(
            rs.getLong("chain_id"),
            rs.getString("id"),
            rs.getString("tx_hash"),
            rs.getLong("block_num"),
            rs.getInt("log_index"),
            rs.getString("token_addr"),
            rs.getString("token_standard"),
            rs.getString("from_addr"),
            rs.getString("to_addr"),
            amt != null ? new BigInteger(amt) : null,
            rs.getString("token_id")
        );
    }

    public void upsert(TokenTransfer t) {
        String sql = """
            MERGE INTO token_transfers tt
            USING (SELECT :chainId AS chain_id, :id AS id FROM DUAL) s
            ON (tt.chain_id = s.chain_id AND tt.id = s.id)
            WHEN MATCHED THEN UPDATE SET
              tx_hash = :txHash, block_num = :blockNum, log_index = :logIndex,
              token_addr = :tokenAddr, token_standard = :tokenStandard,
              from_addr  = :fromAddr,  to_addr = :toAddr,
              amount     = :amount,    token_id = :tokenId
            WHEN NOT MATCHED THEN INSERT
              (chain_id, id, tx_hash, block_num, log_index,
               token_addr, token_standard, from_addr, to_addr, amount, token_id)
            VALUES
              (:chainId, :id, :txHash, :blockNum, :logIndex,
               :tokenAddr, :tokenStandard, :fromAddr, :toAddr, :amount, :tokenId)
            """;
        jdbc.update(sql, new MapSqlParameterSource()
            .addValue("chainId",       t.chainId())
            .addValue("id",            t.id())
            .addValue("txHash",        t.txHash())
            .addValue("blockNum",      t.blockNum())
            .addValue("logIndex",      t.logIndex())
            .addValue("tokenAddr",     t.tokenAddr())
            .addValue("tokenStandard", t.tokenStandard())
            .addValue("fromAddr",      t.fromAddr())
            .addValue("toAddr",        t.toAddr())
            .addValue("amount",        t.amount() != null ? t.amount().toString() : null)
            .addValue("tokenId",       t.tokenId()));
    }

    public List<TokenTransfer> findByTxHash(long chainId, String txHash) {
        return jdbc.query(
            "SELECT * FROM token_transfers WHERE chain_id=:c AND tx_hash=:h ORDER BY log_index",
            new MapSqlParameterSource("c", chainId).addValue("h", txHash),
            TokenTransferRepository::mapRow);
    }

    public PagedResult<TokenTransfer> findByToken(long chainId, String tokenAddr,
                                                   int limit, String cursor) {
        return queryPaged(chainId, "token_addr", tokenAddr, null, null, limit, cursor);
    }

    public PagedResult<TokenTransfer> findByAddress(long chainId, String address,
                                                     int limit, String cursor) {
        long cursorBlock = decodeCursor(cursor);
        String sql = """
            SELECT * FROM token_transfers
            WHERE chain_id = :c AND (from_addr = :a OR to_addr = :a) AND block_num < :cursor
            ORDER BY block_num DESC FETCH FIRST :limit ROWS ONLY
            """;
        List<TokenTransfer> rows = jdbc.query(sql,
            new MapSqlParameterSource("c", chainId)
                .addValue("a", address).addValue("cursor", cursorBlock).addValue("limit", limit + 1),
            TokenTransferRepository::mapRow);
        return paginate(rows, limit);
    }

    public PagedResult<TokenTransfer> findByAddressAndStandard(long chainId, String address,
                                                                String standard, int limit, String cursor) {
        long cursorBlock = decodeCursor(cursor);
        String sql = """
            SELECT * FROM token_transfers
            WHERE chain_id=:c AND (from_addr=:a OR to_addr=:a)
              AND token_standard=:std AND block_num < :cursor
            ORDER BY block_num DESC FETCH FIRST :limit ROWS ONLY
            """;
        List<TokenTransfer> rows = jdbc.query(sql,
            new MapSqlParameterSource("c", chainId)
                .addValue("a", address).addValue("std", standard)
                .addValue("cursor", cursorBlock).addValue("limit", limit + 1),
            TokenTransferRepository::mapRow);
        return paginate(rows, limit);
    }

    private PagedResult<TokenTransfer> queryPaged(long chainId, String col, String val,
                                                   String col2, String val2,
                                                   int limit, String cursor) {
        long cursorBlock = decodeCursor(cursor);
        String extraCondition = (col2 != null) ? " AND " + col2 + " = :val2" : "";
        String sql = "SELECT * FROM token_transfers WHERE chain_id=:c AND " + col + "=:val"
            + " AND block_num < :cursor" + extraCondition
            + " ORDER BY block_num DESC FETCH FIRST :limit ROWS ONLY";
        var params = new MapSqlParameterSource("c", chainId)
            .addValue("val", val)
            .addValue("cursor", cursorBlock)
            .addValue("limit", limit + 1);
        if (col2 != null) params.addValue("val2", val2);
        List<TokenTransfer> rows = jdbc.query(sql, params, TokenTransferRepository::mapRow);
        return paginate(rows, limit);
    }

    private static long decodeCursor(String cursor) {
        if (cursor == null) return Long.MAX_VALUE;
        try { return Long.parseLong(new String(Base64.getDecoder().decode(cursor))); }
        catch (Exception e) { return Long.MAX_VALUE; }
    }

    private static PagedResult<TokenTransfer> paginate(List<TokenTransfer> rows, int limit) {
        boolean hasMore = rows.size() > limit;
        List<TokenTransfer> page = hasMore ? rows.subList(0, limit) : rows;
        String next = hasMore
            ? Base64.getEncoder().encodeToString(String.valueOf(page.getLast().blockNum()).getBytes())
            : null;
        return PagedResult.of(page, next, page.size());
    }
}
