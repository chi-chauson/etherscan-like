package com.indexer.evm.api;

import com.indexer.evm.repository.LogRepository;
import com.indexer.operational.ApiResponse;
import com.indexer.operational.ChainRegistry;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/v1/evm/{chain}/logs")
@RequiredArgsConstructor
public class LogController {

    private final ChainRegistry chainRegistry;
    private final LogRepository logRepo;

    @GetMapping
    public ResponseEntity<ApiResponse<?>> getLogs(
            @PathVariable String chain,
            @RequestParam(required = false) String address,
            @RequestParam(required = false) String topic0,
            @RequestParam(required = false) Long fromBlock,
            @RequestParam(required = false) Long toBlock,
            @RequestParam(defaultValue = "25") int limit,
            @RequestParam(required = false) String cursor) {
        long chainId = chainRegistry.requireBySlug(chain).chainId();
        var result = logRepo.findByFilter(chainId, address, topic0, fromBlock, toBlock,
            Math.min(limit, 1000), cursor);
        return ResponseEntity.ok(ApiResponse.ok(result));
    }
}
