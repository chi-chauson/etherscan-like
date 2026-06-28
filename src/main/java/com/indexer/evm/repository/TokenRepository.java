package com.indexer.evm.repository;

import com.indexer.evm.domain.Token;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Repository;

import java.math.BigInteger;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.List;
import java.util.Optional;

@Repository
@RequiredArgsConstructor
public class TokenRepository {

    private final NamedParameterJdbcTemplate jdbc;

    private static Token mapRow(ResultSet rs, int i) throws SQLException {
        String supply = rs.getString("total_supply");
        return new Token(
            rs.getLong("chain_id"),
            rs.getString("token_addr"),
            rs.getString("token_standard"),
            rs.getString("name"),
            rs.getString("symbol"),
            rs.getInt("decimals"),
            supply != null ? new BigInteger(supply) : BigInteger.ZERO,
            rs.getLong("holder_count")
        );
    }

    public void upsert(Token t) {
        String sql = """
            MERGE INTO tokens tt
            USING (SELECT :chainId AS chain_id, :tokenAddr AS token_addr FROM DUAL) s
            ON (tt.chain_id=s.chain_id AND tt.token_addr=s.token_addr)
            WHEN MATCHED THEN UPDATE SET
              token_standard = :tokenStandard, name = :name, symbol = :symbol,
              decimals = :decimals, total_supply = :totalSupply, holder_count = :holderCount
            WHEN NOT MATCHED THEN INSERT
              (chain_id, token_addr, token_standard, name, symbol, decimals, total_supply, holder_count)
            VALUES
              (:chainId, :tokenAddr, :tokenStandard, :name, :symbol, :decimals, :totalSupply, :holderCount)
            """;
        jdbc.update(sql, new MapSqlParameterSource()
            .addValue("chainId",       t.chainId())
            .addValue("tokenAddr",     t.tokenAddr())
            .addValue("tokenStandard", t.tokenStandard())
            .addValue("name",          t.name())
            .addValue("symbol",        t.symbol())
            .addValue("decimals",      t.decimals())
            .addValue("totalSupply",   t.totalSupply() != null ? t.totalSupply().toString() : "0")
            .addValue("holderCount",   t.holderCount()));
    }

    public Optional<Token> findByAddress(long chainId, String tokenAddr) {
        List<Token> r = jdbc.query(
            "SELECT * FROM tokens WHERE chain_id=:c AND token_addr=:a",
            new MapSqlParameterSource("c", chainId).addValue("a", tokenAddr),
            TokenRepository::mapRow);
        return r.isEmpty() ? Optional.empty() : Optional.of(r.getFirst());
    }
}
