package com.indexer.evm.repository;

import com.indexer.common.domain.PagedResult;
import com.indexer.evm.domain.EvmTransaction;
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
public class TransactionRepository {

    private final NamedParameterJdbcTemplate jdbc;

    private static EvmTransaction mapRow(ResultSet rs, int i) throws SQLException {
        return new EvmTransaction(
            rs.getLong("chain_id"),
            rs.getString("tx_hash"),
            rs.getLong("block_num"),
            rs.getString("block_hash"),
            rs.getInt("tx_index"),
            rs.getString("from_addr"),
            rs.getString("to_addr"),
            bigInt(rs.getString("value_wei")),
            rs.getLong("gas"),
            bigInt(rs.getString("gas_price_wei")),
            rs.getLong("gas_used"),
            bigInt(rs.getString("max_fee_wei")),
            bigInt(rs.getString("max_prio_wei")),
            rs.getLong("nonce"),
            rs.getInt("status"),
            rs.getInt("tx_type"),
            rs.getString("input_data"),
            rs.getString("method_id"),
            rs.getString("contract_created")
        );
    }

    private static BigInteger bigInt(String s) {
        return (s == null || s.isBlank()) ? null : new BigInteger(s);
    }

    public void upsert(EvmTransaction tx) {
        String sql = """
            MERGE INTO transactions t
            USING (SELECT :chainId AS chain_id, :txHash AS tx_hash FROM DUAL) s
            ON (t.chain_id = s.chain_id AND t.tx_hash = s.tx_hash)
            WHEN MATCHED THEN UPDATE SET
              block_num   = :blockNum, block_hash = :blockHash, tx_index = :txIndex,
              from_addr   = :fromAddr, to_addr = :toAddr, value_wei = :valueWei,
              gas         = :gas, gas_price_wei = :gasPriceWei, gas_used = :gasUsed,
              max_fee_wei = :maxFeeWei, max_prio_wei = :maxPrioWei, nonce = :nonce,
              status      = :status, tx_type = :txType, input_data = :inputData,
              method_id   = :methodId, contract_created = :contractCreated
            WHEN NOT MATCHED THEN INSERT
              (chain_id, tx_hash, block_num, block_hash, tx_index, from_addr, to_addr,
               value_wei, gas, gas_price_wei, gas_used, max_fee_wei, max_prio_wei,
               nonce, status, tx_type, input_data, method_id, contract_created)
            VALUES
              (:chainId, :txHash, :blockNum, :blockHash, :txIndex, :fromAddr, :toAddr,
               :valueWei, :gas, :gasPriceWei, :gasUsed, :maxFeeWei, :maxPrioWei,
               :nonce, :status, :txType, :inputData, :methodId, :contractCreated)
            """;
        jdbc.update(sql, params(tx));
    }

    public Optional<EvmTransaction> findByHash(long chainId, String txHash) {
        String sql = "SELECT * FROM transactions WHERE chain_id = :c AND tx_hash = :h";
        List<EvmTransaction> r = jdbc.query(sql,
            new MapSqlParameterSource("c", chainId).addValue("h", txHash),
            TransactionRepository::mapRow);
        return r.isEmpty() ? Optional.empty() : Optional.of(r.getFirst());
    }

    /** Transactions where from_addr OR to_addr matches — the core address-history query. */
    public PagedResult<EvmTransaction> findByAddress(long chainId, String addr, int limit, String cursor) {
        long cursorBlock = decodeCursor(cursor);
        String sql = """
            SELECT * FROM transactions
            WHERE chain_id = :chainId
              AND (from_addr = :addr OR to_addr = :addr)
              AND block_num < :cursor
            ORDER BY block_num DESC, tx_index DESC
            FETCH FIRST :limit ROWS ONLY
            """;
        List<EvmTransaction> rows = jdbc.query(sql,
            new MapSqlParameterSource()
                .addValue("chainId", chainId)
                .addValue("addr", addr)
                .addValue("cursor", cursorBlock)
                .addValue("limit", limit + 1),
            TransactionRepository::mapRow);

        return paginate(rows, limit);
    }

    public List<EvmTransaction> findByBlock(long chainId, long blockNum) {
        String sql = """
            SELECT * FROM transactions
            WHERE chain_id = :chainId AND block_num = :blockNum
            ORDER BY tx_index
            """;
        return jdbc.query(sql,
            new MapSqlParameterSource("chainId", chainId).addValue("blockNum", blockNum),
            TransactionRepository::mapRow);
    }

    // ---- helpers --------------------------------------------------------

    private static long decodeCursor(String cursor) {
        if (cursor == null || cursor.isBlank()) return Long.MAX_VALUE;
        try {
            return Long.parseLong(new String(java.util.Base64.getDecoder().decode(cursor)));
        } catch (Exception e) {
            return Long.MAX_VALUE;
        }
    }

    private static String encodeCursor(EvmTransaction tx) {
        return java.util.Base64.getEncoder().encodeToString(
            String.valueOf(tx.blockNum()).getBytes()
        );
    }

    private static PagedResult<EvmTransaction> paginate(List<EvmTransaction> rows, int limit) {
        boolean hasMore = rows.size() > limit;
        List<EvmTransaction> page = hasMore ? rows.subList(0, limit) : rows;
        String nextCursor = hasMore ? encodeCursor(page.getLast()) : null;
        return PagedResult.of(page, nextCursor, page.size());
    }

    private static MapSqlParameterSource params(EvmTransaction tx) {
        return new MapSqlParameterSource()
            .addValue("chainId",         tx.chainId())
            .addValue("txHash",          tx.txHash())
            .addValue("blockNum",        tx.blockNum())
            .addValue("blockHash",       tx.blockHash())
            .addValue("txIndex",         tx.txIndex())
            .addValue("fromAddr",        tx.fromAddr())
            .addValue("toAddr",          tx.toAddr())
            .addValue("valueWei",        tx.valueWei() != null ? tx.valueWei().toString() : "0")
            .addValue("gas",             tx.gas())
            .addValue("gasPriceWei",     tx.gasPriceWei() != null ? tx.gasPriceWei().toString() : null)
            .addValue("gasUsed",         tx.gasUsed())
            .addValue("maxFeeWei",       tx.maxFeeWei() != null ? tx.maxFeeWei().toString() : null)
            .addValue("maxPrioWei",      tx.maxPrioWei() != null ? tx.maxPrioWei().toString() : null)
            .addValue("nonce",           tx.nonce())
            .addValue("status",          tx.status())
            .addValue("txType",          tx.txType())
            .addValue("inputData",       tx.inputData())
            .addValue("methodId",        tx.methodId())
            .addValue("contractCreated", tx.contractCreated());
    }
}
