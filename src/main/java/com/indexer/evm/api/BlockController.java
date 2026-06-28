package com.indexer.evm.api;

import com.indexer.evm.repository.BlockRepository;
import com.indexer.evm.repository.TransactionRepository;
import com.indexer.operational.ApiResponse;
import com.indexer.operational.ChainRegistry;
import com.indexer.operational.ResourceNotFoundException;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.Map;

@RestController
@RequestMapping("/v1/evm/{chain}")
@RequiredArgsConstructor
public class BlockController {

    private final ChainRegistry chainRegistry;
    private final BlockRepository blockRepo;
    private final TransactionRepository txRepo;

    @GetMapping("/block/latest")
    public ResponseEntity<ApiResponse<?>> latestBlock(@PathVariable String chain) {
        long chainId = chainRegistry.requireBySlug(chain).chainId();
        var block = blockRepo.findLatestCanonical(chainId)
            .orElseThrow(() -> ResourceNotFoundException.of("Block", "latest"));
        return ResponseEntity.ok(ApiResponse.ok(block));
    }

    @GetMapping("/block/{numberOrHash}")
    public ResponseEntity<ApiResponse<?>> getBlock(
            @PathVariable String chain, @PathVariable String numberOrHash) {
        long chainId = chainRegistry.requireBySlug(chain).chainId();
        var block = numberOrHash.startsWith("0x")
            ? blockRepo.findByHash(chainId, numberOrHash.toLowerCase())
            : blockRepo.findByNumber(chainId, Long.parseLong(numberOrHash));
        return ResponseEntity.ok(ApiResponse.ok(
            block.orElseThrow(() -> ResourceNotFoundException.of("Block", numberOrHash))));
    }

    @GetMapping("/block/{number}/txs")
    public ResponseEntity<ApiResponse<?>> blockTransactions(
            @PathVariable String chain, @PathVariable long number) {
        long chainId = chainRegistry.requireBySlug(chain).chainId();
        return ResponseEntity.ok(ApiResponse.ok(
            txRepo.findByBlock(chainId, number)));
    }

    @GetMapping("/block/{number}/reward")
    public ResponseEntity<ApiResponse<?>> blockReward(
            @PathVariable String chain, @PathVariable long number) {
        long chainId = chainRegistry.requireBySlug(chain).chainId();
        var block = blockRepo.findByNumber(chainId, number)
            .orElseThrow(() -> ResourceNotFoundException.of("Block", number));
        // Block reward calculation requires uncle data — stub response.
        return ResponseEntity.ok(ApiResponse.ok(Map.of(
            "blockNum",   block.blockNum(),
            "miner",      block.miner() != null ? block.miner() : "",
            "reward",     "2000000000000000000",  // 2 ETH (pre-merge stub)
            "uncles",     java.util.List.of()
        )));
    }

    @GetMapping("/block-by-time")
    public ResponseEntity<ApiResponse<?>> blockByTime(
            @PathVariable String chain,
            @RequestParam long timestamp) {
        // TODO: binary search in blocks table by block_time.
        // Stub: return a synthetic block number based on Ethereum genesis time.
        long genesisTime = 1438269988L;
        long approxBlock = Math.max(0, (timestamp - genesisTime) / 12);
        return ResponseEntity.ok(ApiResponse.ok(Map.of(
            "blockNum",  approxBlock,
            "timestamp", timestamp,
            "note",      "approximate — exact lookup requires block_time index query"
        )));
    }
}
