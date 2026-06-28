package com.indexer.evm.repository;

import com.indexer.evm.domain.Contract;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Repository;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.List;
import java.util.Optional;

@Repository
@RequiredArgsConstructor
public class ContractRepository {

    private final NamedParameterJdbcTemplate jdbc;

    private static Contract mapRow(ResultSet rs, int i) throws SQLException {
        Timestamp verifiedAt = rs.getTimestamp("verified_at");
        return new Contract(
            rs.getLong("chain_id"),
            rs.getString("address"),
            rs.getString("creator_addr"),
            rs.getString("creation_tx"),
            rs.getLong("creation_block"),
            rs.getString("bytecode"),
            "Y".equals(rs.getString("is_verified")),
            rs.getString("abi_json"),
            rs.getString("source_code"),
            rs.getString("compiler_ver"),
            rs.getString("optimization"),
            verifiedAt != null ? verifiedAt.toInstant() : null,
            rs.getString("verify_source")
        );
    }

    public void upsert(Contract c) {
        String sql = """
            MERGE INTO contracts t
            USING (SELECT :chainId AS chain_id, :address AS address FROM DUAL) s
            ON (t.chain_id=s.chain_id AND t.address=s.address)
            WHEN MATCHED THEN UPDATE SET
              creator_addr  = :creatorAddr, creation_tx = :creationTx,
              creation_block= :creationBlock, bytecode = :bytecode,
              is_verified   = :isVerified,  abi_json = :abiJson,
              source_code   = :sourceCode, compiler_ver = :compilerVer,
              optimization  = :optimization, verified_at = :verifiedAt,
              verify_source = :verifySource
            WHEN NOT MATCHED THEN INSERT
              (chain_id, address, creator_addr, creation_tx, creation_block,
               bytecode, is_verified, abi_json, source_code, compiler_ver,
               optimization, verified_at, verify_source)
            VALUES
              (:chainId, :address, :creatorAddr, :creationTx, :creationBlock,
               :bytecode, :isVerified, :abiJson, :sourceCode, :compilerVer,
               :optimization, :verifiedAt, :verifySource)
            """;
        jdbc.update(sql, new MapSqlParameterSource()
            .addValue("chainId",       c.chainId())
            .addValue("address",       c.address())
            .addValue("creatorAddr",   c.creatorAddr())
            .addValue("creationTx",    c.creationTx())
            .addValue("creationBlock", c.creationBlock())
            .addValue("bytecode",      c.bytecode())
            .addValue("isVerified",    c.isVerified() ? "Y" : "N")
            .addValue("abiJson",       c.abiJson())
            .addValue("sourceCode",    c.sourceCode())
            .addValue("compilerVer",   c.compilerVer())
            .addValue("optimization",  c.optimization())
            .addValue("verifiedAt",    c.verifiedAt() != null ? Timestamp.from(c.verifiedAt()) : null)
            .addValue("verifySource",  c.verifySource()));
    }

    public Optional<Contract> findByAddress(long chainId, String address) {
        List<Contract> r = jdbc.query(
            "SELECT * FROM contracts WHERE chain_id=:c AND address=:a",
            new MapSqlParameterSource("c", chainId).addValue("a", address),
            ContractRepository::mapRow);
        return r.isEmpty() ? Optional.empty() : Optional.of(r.getFirst());
    }
}
