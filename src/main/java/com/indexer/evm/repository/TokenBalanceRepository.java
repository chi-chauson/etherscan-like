package com.indexer.evm.repository;

import com.indexer.common.domain.PagedResult;
import com.indexer.evm.domain.TokenBalance;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Repository;

import java.math.BigInteger;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.Base64;
import java.util.List;
import java.util.Optional;

@Repository
@RequiredArgsConstructor
public class TokenBalanceRepository {

    private final NamedParameterJdbcTemplate jdbc;

    private static TokenBalance mapRow(ResultSet rs, int i) throws SQLException {
        return new TokenBalance(
            rs.getLong("chain_id"),
            rs.getString("address"),
            rs.getString("token_addr"),
            new BigInteger(rs.getString("balance")),
            rs.getString("token_id"),
            rs.getLong("updated_block")
        );
    }

    public void upsert(TokenBalance b) {
        String sql = """
            MERGE INTO token_balances t
            USING (SELECT :chainId AS chain_id, :address AS address,
                          :tokenAddr AS token_addr, :tokenId AS token_id FROM DUAL) s
            ON (t.chain_id=s.chain_id AND t.address=s.address
                AND t.token_addr=s.token_addr AND t.token_id=s.token_id)
            WHEN MATCHED THEN UPDATE SET
              balance = :balance, updated_block = :updatedBlock
            WHEN NOT MATCHED THEN INSERT
              (chain_id, address, token_addr, balance, token_id, updated_block)
            VALUES
              (:chainId, :address, :tokenAddr, :balance, :tokenId, :updatedBlock)
            """;
        jdbc.update(sql, new MapSqlParameterSource()
            .addValue("chainId",      b.chainId())
            .addValue("address",      b.address())
            .addValue("tokenAddr",    b.tokenAddr())
            .addValue("balance",      b.balance().toString())
            .addValue("tokenId",      b.tokenId())
            .addValue("updatedBlock", b.updatedBlock()));
    }

    public List<TokenBalance> findByAddress(long chainId, String address) {
        return jdbc.query(
            "SELECT * FROM token_balances WHERE chain_id=:c AND address=:a",
            new MapSqlParameterSource("c", chainId).addValue("a", address),
            TokenBalanceRepository::mapRow);
    }

    /**
     * Holders of a token, sorted by balance descending.
     * Open decision #2: balance is VARCHAR2(78) so numeric sort is not native.
     * Workaround: LPAD the balance to 78 chars for lexicographic sort.
     * This gives correct ordering for non-negative integer balances.
     */
    public PagedResult<TokenBalance> findByTokenRanked(long chainId, String tokenAddr,
                                                        int limit, String cursor) {
        long offset = cursor != null
            ? Long.parseLong(new String(Base64.getDecoder().decode(cursor)))
            : 0L;
        String sql = """
            SELECT * FROM token_balances
            WHERE chain_id=:c AND token_addr=:ta AND token_id='0'
            ORDER BY LPAD(balance, 78, '0') DESC
            OFFSET :offset ROWS FETCH NEXT :limit ROWS ONLY
            """;
        List<TokenBalance> rows = jdbc.query(sql,
            new MapSqlParameterSource("c", chainId)
                .addValue("ta", tokenAddr).addValue("offset", offset).addValue("limit", limit),
            TokenBalanceRepository::mapRow);
        long nextOffset = offset + rows.size();
        boolean hasMore = rows.size() == limit;
        String next = hasMore
            ? Base64.getEncoder().encodeToString(String.valueOf(nextOffset).getBytes())
            : null;
        return PagedResult.of(rows, next, nextOffset);
    }

    public Optional<TokenBalance> findByTokenAndAddress(long chainId, String tokenAddr, String address) {
        List<TokenBalance> r = jdbc.query(
            "SELECT * FROM token_balances WHERE chain_id=:c AND token_addr=:ta AND address=:a AND token_id='0'",
            new MapSqlParameterSource("c", chainId)
                .addValue("ta", tokenAddr).addValue("a", address),
            TokenBalanceRepository::mapRow);
        return r.isEmpty() ? Optional.empty() : Optional.of(r.getFirst());
    }

    public long countByToken(long chainId, String tokenAddr) {
        Long count = jdbc.queryForObject(
            "SELECT COUNT(*) FROM token_balances WHERE chain_id=:c AND token_addr=:ta AND token_id='0'",
            new MapSqlParameterSource("c", chainId).addValue("ta", tokenAddr),
            Long.class);
        return count != null ? count : 0L;
    }
}
