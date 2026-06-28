package com.indexer.evm.api;

import com.indexer.evm.repository.*;
import com.indexer.operational.ApiResponse;
import com.indexer.operational.ChainRegistry;
import com.indexer.operational.ResourceNotFoundException;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/v1/evm/{chain}/token/{contract}")
@RequiredArgsConstructor
public class TokenController {

    private final ChainRegistry chainRegistry;
    private final TokenRepository tokenRepo;
    private final TokenTransferRepository tokenTransferRepo;
    private final TokenBalanceRepository tokenBalanceRepo;

    @GetMapping
    public ResponseEntity<ApiResponse<?>> getToken(
            @PathVariable String chain, @PathVariable String contract) {
        long chainId = chainRegistry.requireBySlug(chain).chainId();
        var token = tokenRepo.findByAddress(chainId, contract.toLowerCase())
            .orElseThrow(() -> ResourceNotFoundException.of("Token", contract));
        return ResponseEntity.ok(ApiResponse.ok(token));
    }

    @GetMapping("/supply")
    public ResponseEntity<ApiResponse<?>> totalSupply(
            @PathVariable String chain, @PathVariable String contract) {
        long chainId = chainRegistry.requireBySlug(chain).chainId();
        var token = tokenRepo.findByAddress(chainId, contract.toLowerCase())
            .orElseThrow(() -> ResourceNotFoundException.of("Token", contract));
        return ResponseEntity.ok(ApiResponse.ok(Map.of(
            "tokenAddr",   token.tokenAddr(),
            "totalSupply", token.totalSupply().toString(),
            "decimals",    token.decimals()
        )));
    }

    @GetMapping("/supply/{block}")
    public ResponseEntity<ApiResponse<?>> historicalSupply(
            @PathVariable String chain, @PathVariable String contract,
            @PathVariable long block) {
        // TODO: historical supply requires balance_history table or event replay.
        return totalSupply(chain, contract);
    }

    @GetMapping("/holders")
    public ResponseEntity<ApiResponse<?>> holders(
            @PathVariable String chain, @PathVariable String contract,
            @RequestParam(defaultValue = "25") int limit,
            @RequestParam(required = false) String cursor) {
        long chainId = chainRegistry.requireBySlug(chain).chainId();
        var result = tokenBalanceRepo.findByTokenRanked(chainId, contract.toLowerCase(),
            Math.min(limit, 100), cursor);
        return ResponseEntity.ok(ApiResponse.ok(result));
    }

    @GetMapping("/holder-count")
    public ResponseEntity<ApiResponse<?>> holderCount(
            @PathVariable String chain, @PathVariable String contract) {
        long chainId = chainRegistry.requireBySlug(chain).chainId();
        long count = tokenBalanceRepo.countByToken(chainId, contract.toLowerCase());
        return ResponseEntity.ok(ApiResponse.ok(Map.of(
            "tokenAddr",   contract.toLowerCase(),
            "holderCount", count
        )));
    }

    @GetMapping("/transfers")
    public ResponseEntity<ApiResponse<?>> transfers(
            @PathVariable String chain, @PathVariable String contract,
            @RequestParam(defaultValue = "25") int limit,
            @RequestParam(required = false) String cursor) {
        long chainId = chainRegistry.requireBySlug(chain).chainId();
        var result = tokenTransferRepo.findByToken(chainId, contract.toLowerCase(),
            Math.min(limit, 100), cursor);
        return ResponseEntity.ok(ApiResponse.ok(result));
    }

    @GetMapping("/balance/{addr}")
    public ResponseEntity<ApiResponse<?>> holderBalance(
            @PathVariable String chain, @PathVariable String contract,
            @PathVariable String addr) {
        long chainId = chainRegistry.requireBySlug(chain).chainId();
        var balance = tokenBalanceRepo.findByTokenAndAddress(chainId,
            contract.toLowerCase(), addr.toLowerCase());
        return ResponseEntity.ok(ApiResponse.ok(balance.orElse(null)));
    }

    // ---- Analytics (Snowflake-backed in production; stub here) ----------

    @GetMapping("/analytics/concentration")
    public ResponseEntity<ApiResponse<?>> concentration(
            @PathVariable String chain, @PathVariable String contract) {
        return stubAnalytics("concentration",
            "Top-N holder concentration. Requires Snowflake summary tables.");
    }

    @GetMapping("/analytics/whale")
    public ResponseEntity<ApiResponse<?>> whale(
            @PathVariable String chain, @PathVariable String contract) {
        return stubAnalytics("whale",
            "Whale concentration. Requires Snowflake summary tables.");
    }

    @GetMapping("/analytics/gini")
    public ResponseEntity<ApiResponse<?>> gini(
            @PathVariable String chain, @PathVariable String contract) {
        return stubAnalytics("gini",
            "Gini distribution score. Requires Snowflake summary tables.");
    }

    @GetMapping("/analytics/tiers")
    public ResponseEntity<ApiResponse<?>> tiers(
            @PathVariable String chain, @PathVariable String contract) {
        return stubAnalytics("tiers",
            "Tier distribution (whale/shark/fish/shrimp). Requires Snowflake summary tables.");
    }

    @GetMapping("/analytics/wallet-depth")
    public ResponseEntity<ApiResponse<?>> walletDepth(
            @PathVariable String chain, @PathVariable String contract) {
        return stubAnalytics("wallet-depth",
            "Balance-bucket histogram. Requires Snowflake + off-chain price feed.");
    }

    @GetMapping("/analytics/holders-over-time")
    public ResponseEntity<ApiResponse<?>> holdersOverTime(
            @PathVariable String chain, @PathVariable String contract) {
        return stubAnalytics("holders-over-time",
            "Holder count time-series. Requires Snowflake summary tables.");
    }

    private ResponseEntity<ApiResponse<?>> stubAnalytics(String type, String note) {
        return ResponseEntity.ok(ApiResponse.ok(Map.of(
            "type",   type,
            "status", "STUB",
            "note",   note,
            "data",   List.of()
        )));
    }
}
