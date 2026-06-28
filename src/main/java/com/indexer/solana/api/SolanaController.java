package com.indexer.solana.api;

import com.indexer.common.domain.PagedResult;
import com.indexer.operational.ApiResponse;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

/**
 * Solana context — scaffolded (superset beyond Etherscan scope).
 *
 * Solana's data model differs from EVM:
 *   - Accounts hold state (programs, token accounts, data accounts).
 *   - Transactions carry instructions (not method calls).
 *   - Tokens are SPL (Solana Program Library), not ERC-20.
 *   - Native currency is SOL, denominated in lamports (10^-9 SOL).
 *
 * Implement by adding a SolanaDataProvider port and building the
 * Solana ingestion pipeline (distinct from the EVM family).
 */
@RestController
@RequestMapping("/v1/solana")
public class SolanaController {

    @GetMapping("/account/{addr}/txs")
    public ResponseEntity<ApiResponse<?>> accountTxs(
            @PathVariable String addr,
            @RequestParam(defaultValue = "25") int limit,
            @RequestParam(required = false) String cursor) {
        return stub();
    }

    @GetMapping("/account/{addr}/balance")
    public ResponseEntity<ApiResponse<?>> balance(@PathVariable String addr) {
        return ResponseEntity.ok(ApiResponse.ok(Map.of(
            "address",  addr,
            "lamports", "0",
            "sol",      "0",
            "note",     "Solana context not yet indexed"
        )));
    }

    @GetMapping("/account/{addr}/token-accounts")
    public ResponseEntity<ApiResponse<?>> tokenAccounts(@PathVariable String addr) {
        return ResponseEntity.ok(ApiResponse.ok(List.of()));
    }

    @GetMapping("/tx/{signature}")
    public ResponseEntity<ApiResponse<?>> getTransaction(@PathVariable String signature) {
        return stub();
    }

    @GetMapping("/tx/{signature}/instructions")
    public ResponseEntity<ApiResponse<?>> txInstructions(@PathVariable String signature) {
        return ResponseEntity.ok(ApiResponse.ok(List.of()));
    }

    @GetMapping("/token/{mint}")
    public ResponseEntity<ApiResponse<?>> getToken(@PathVariable String mint) {
        return stub();
    }

    @GetMapping("/block/{slot}/txs")
    public ResponseEntity<ApiResponse<?>> blockTxs(@PathVariable long slot) {
        return ResponseEntity.ok(ApiResponse.ok(List.of()));
    }

    private ResponseEntity<ApiResponse<?>> stub() {
        return ResponseEntity.ok(ApiResponse.ok(PagedResult.empty()));
    }
}
