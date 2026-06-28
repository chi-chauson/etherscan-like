package com.indexer.evm.repository;

import com.indexer.evm.domain.NativeBalance;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Repository;

import java.math.BigInteger;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.List;
import java.util.Map;
import java.util.Optional;

@Repository
@RequiredArgsConstructor
public class NativeBalanceRepository {

    private final NamedParameterJdbcTemplate jdbc;

    private static NativeBalance mapRow(ResultSet rs, int i) throws SQLException {
        return new NativeBalance(
            rs.getLong("chain_id"),
            rs.getString("address"),
            new BigInteger(rs.getString("balance_wei")),
            rs.getLong("updated_block")
        );
    }

    public void upsert(NativeBalance b) {
        String sql = """
            MERGE INTO native_balances t
            USING (SELECT :chainId AS chain_id, :address AS address FROM DUAL) s
            ON (t.chain_id = s.chain_id AND t.address = s.address)
            WHEN MATCHED THEN UPDATE SET
              balance_wei = :balanceWei, updated_block = :updatedBlock
            WHEN NOT MATCHED THEN INSERT
              (chain_id, address, balance_wei, updated_block)
            VALUES
              (:chainId, :address, :balanceWei, :updatedBlock)
            """;
        jdbc.update(sql, new MapSqlParameterSource()
            .addValue("chainId",      b.chainId())
            .addValue("address",      b.address())
            .addValue("balanceWei",   b.balanceWei().toString())
            .addValue("updatedBlock", b.updatedBlock()));
    }

    public Optional<NativeBalance> findByAddress(long chainId, String address) {
        List<NativeBalance> r = jdbc.query(
            "SELECT * FROM native_balances WHERE chain_id=:c AND address=:a",
            new MapSqlParameterSource("c", chainId).addValue("a", address),
            NativeBalanceRepository::mapRow);
        return r.isEmpty() ? Optional.empty() : Optional.of(r.getFirst());
    }

    public List<NativeBalance> findByAddresses(long chainId, List<String> addresses) {
        if (addresses.isEmpty()) return List.of();
        return jdbc.query(
            "SELECT * FROM native_balances WHERE chain_id=:c AND address IN (:addresses)",
            new MapSqlParameterSource("c", chainId).addValue("addresses", addresses),
            NativeBalanceRepository::mapRow);
    }
}
