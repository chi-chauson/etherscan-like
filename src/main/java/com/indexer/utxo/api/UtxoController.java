package com.indexer.utxo.api;

import com.indexer.common.domain.PagedResult;
import com.indexer.operational.ApiResponse;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

/**
 * UTXO context (Bitcoin, Litecoin, Dogecoin) — scaffolded.
 *
 * UTXO chains differ fundamentally from EVM:
 *   - No account model; addresses are tied to unspent outputs.
 *   - "Balance" = sum of UTXOs, not a stored balance.
 *   - Transactions have inputs[] (UTXOs spent) and outputs[] (recipients + scripts).
 *
 * Implement by:
 *   1. Adding a UTXODataProvider port (analogous to BlockchainDataProvider).
 *   2. Adding Oracle tables: utxo_blocks, utxo_transactions, utxos.
 *   3. Implementing the ingestion pipeline for UTXO blocks.
 *
 * All endpoints return empty stub responses until the UTXO context is built.
 */
@Slf4j
@RestController
@RequestMapping("/v1/utxo/{chain}")
public class UtxoController {

    @GetMapping("/address/{addr}/txs")
    public ResponseEntity<ApiResponse<?>> addressTxs(
            @PathVariable String chain, @PathVariable String addr,
            @RequestParam(defaultValue = "25") int limit,
            @RequestParam(required = false) String cursor) {
        return stub();
    }

    @GetMapping("/address/{addr}/utxos")
    public ResponseEntity<ApiResponse<?>> utxos(
            @PathVariable String chain, @PathVariable String addr) {
        return ResponseEntity.ok(ApiResponse.ok(List.of()));
    }

    @GetMapping("/address/{addr}/balance")
    public ResponseEntity<ApiResponse<?>> balance(
            @PathVariable String chain, @PathVariable String addr) {
        return ResponseEntity.ok(ApiResponse.ok(Map.of(
            "address", addr, "balance", "0", "unit", "satoshis",
            "note", "UTXO context not yet indexed"
        )));
    }

    @GetMapping("/tx/{txid}")
    public ResponseEntity<ApiResponse<?>> getTransaction(
            @PathVariable String chain, @PathVariable String txid) {
        return stub();
    }

    @GetMapping("/tx/{txid}/inputs")
    public ResponseEntity<ApiResponse<?>> txInputs(
            @PathVariable String chain, @PathVariable String txid) {
        return ResponseEntity.ok(ApiResponse.ok(List.of()));
    }

    @GetMapping("/tx/{txid}/outputs")
    public ResponseEntity<ApiResponse<?>> txOutputs(
            @PathVariable String chain, @PathVariable String txid) {
        return ResponseEntity.ok(ApiResponse.ok(List.of()));
    }

    @GetMapping("/block/{n}/txs")
    public ResponseEntity<ApiResponse<?>> blockTxs(
            @PathVariable String chain, @PathVariable long n) {
        return ResponseEntity.ok(ApiResponse.ok(List.of()));
    }

    private ResponseEntity<ApiResponse<?>> stub() {
        return ResponseEntity.ok(ApiResponse.ok(PagedResult.empty()));
    }
}
