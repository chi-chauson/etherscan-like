package com.indexer.evm.api;

import com.indexer.evm.repository.*;
import com.indexer.operational.ApiResponse;
import com.indexer.operational.ChainRegistry;
import com.indexer.operational.ResourceNotFoundException;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.Map;

@RestController
@RequestMapping("/v1/evm/{chain}/tx/{hash}")
@RequiredArgsConstructor
public class TransactionController {

    private final ChainRegistry chainRegistry;
    private final TransactionRepository txRepo;
    private final LogRepository logRepo;
    private final InternalTxRepository internalTxRepo;
    private final TokenTransferRepository tokenTransferRepo;

    @GetMapping
    public ResponseEntity<ApiResponse<?>> getTransaction(
            @PathVariable String chain, @PathVariable String hash) {
        long chainId = chainRegistry.requireBySlug(chain).chainId();
        var tx = txRepo.findByHash(chainId, hash.toLowerCase())
            .orElseThrow(() -> ResourceNotFoundException.of("Transaction", hash));
        return ResponseEntity.ok(ApiResponse.ok(tx));
    }

    @GetMapping("/receipt")
    public ResponseEntity<ApiResponse<?>> getReceipt(
            @PathVariable String chain, @PathVariable String hash) {
        long chainId = chainRegistry.requireBySlug(chain).chainId();
        var tx = txRepo.findByHash(chainId, hash.toLowerCase())
            .orElseThrow(() -> ResourceNotFoundException.of("Transaction", hash));
        var logs = logRepo.findByTxHash(chainId, hash.toLowerCase());
        return ResponseEntity.ok(ApiResponse.ok(Map.of(
            "txHash",          tx.txHash(),
            "blockNum",        tx.blockNum(),
            "blockHash",       tx.blockHash(),
            "transactionIndex", tx.txIndex(),
            "from",            tx.fromAddr(),
            "to",              tx.toAddr() != null ? tx.toAddr() : "",
            "gasUsed",         tx.gasUsed(),
            "status",          tx.status(),
            "logs",            logs,
            "logsCount",       logs.size()
        )));
    }

    @GetMapping("/status")
    public ResponseEntity<ApiResponse<?>> getStatus(
            @PathVariable String chain, @PathVariable String hash) {
        long chainId = chainRegistry.requireBySlug(chain).chainId();
        var tx = txRepo.findByHash(chainId, hash.toLowerCase())
            .orElseThrow(() -> ResourceNotFoundException.of("Transaction", hash));
        return ResponseEntity.ok(ApiResponse.ok(Map.of(
            "txHash",  tx.txHash(),
            "isError", tx.status() == 0,
            "status",  tx.status()
        )));
    }

    @GetMapping("/logs")
    public ResponseEntity<ApiResponse<?>> getLogs(
            @PathVariable String chain, @PathVariable String hash) {
        long chainId = chainRegistry.requireBySlug(chain).chainId();
        return ResponseEntity.ok(ApiResponse.ok(
            logRepo.findByTxHash(chainId, hash.toLowerCase())));
    }

    @GetMapping("/internal")
    public ResponseEntity<ApiResponse<?>> getInternal(
            @PathVariable String chain, @PathVariable String hash) {
        long chainId = chainRegistry.requireBySlug(chain).chainId();
        return ResponseEntity.ok(ApiResponse.ok(
            internalTxRepo.findByTxHash(chainId, hash.toLowerCase())));
    }

    @GetMapping("/transfers")
    public ResponseEntity<ApiResponse<?>> getTransfers(
            @PathVariable String chain, @PathVariable String hash) {
        long chainId = chainRegistry.requireBySlug(chain).chainId();
        return ResponseEntity.ok(ApiResponse.ok(
            tokenTransferRepo.findByTxHash(chainId, hash.toLowerCase())));
    }
}
