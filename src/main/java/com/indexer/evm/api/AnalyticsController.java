package com.indexer.evm.api;

import com.indexer.operational.ApiResponse;
import com.indexer.operational.ChainRegistry;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

/**
 * Analytics / Stats endpoints — served by Snowflake in production.
 * Returns stub data until Snowflake integration is wired in.
 * <p>
 * Integration point: replace each method body with a SnowflakeService call
 * that reads from pre-aggregated summary tables refreshed on a schedule.
 */
@RestController
@RequestMapping("/v1/evm/{chain}/stats")
@RequiredArgsConstructor
public class AnalyticsController {

    private final ChainRegistry chainRegistry;

    @GetMapping("/supply")
    public ResponseEntity<ApiResponse<?>> nativeSupply(@PathVariable String chain) {
        chainRegistry.requireBySlug(chain);
        return ResponseEntity.ok(ApiResponse.ok(Map.of(
                "chain", chain,
                "supply", "120000000000000000000000000",  // 120M ETH in Wei
                "unit", "wei",
                "note", "Stub — integrate Snowflake daily_stats for accurate supply"
        )));
    }

    @GetMapping("/supply/detailed")
    public ResponseEntity<ApiResponse<?>> nativeSupplyDetailed(@PathVariable String chain) {
        chainRegistry.requireBySlug(chain);
        return ResponseEntity.ok(ApiResponse.ok(Map.of(
                "chain", chain,
                "totalSupply", "120000000000000000000000000",
                "staked", "30000000000000000000000000",
                "burnt", "3000000000000000000000000",
                "withdrawn", "0",
                "note", "Stub — integrate Snowflake for accurate breakdown"
        )));
    }

    @GetMapping("/price")
    public ResponseEntity<ApiResponse<?>> price(@PathVariable String chain) {
        chainRegistry.requireBySlug(chain);
        return ResponseEntity.ok(ApiResponse.ok(Map.of(
                "chain", chain,
                "price", null,
                "currency", "USD",
                "note", "Off-chain price feed not integrated. Wire CoinGecko/CMP or DEX oracle."
        )));
    }

    @GetMapping("/daily-txs")
    public ResponseEntity<ApiResponse<?>> dailyTxs(
            @PathVariable String chain,
            @RequestParam(required = false) String from,
            @RequestParam(required = false) String to) {
        chainRegistry.requireBySlug(chain);
        return stubTimeSeries("daily-txs", from, to);
    }

    @GetMapping("/daily-fees")
    public ResponseEntity<ApiResponse<?>> dailyFees(
            @PathVariable String chain,
            @RequestParam(required = false) String from,
            @RequestParam(required = false) String to) {
        chainRegistry.requireBySlug(chain);
        return stubTimeSeries("daily-fees", from, to);
    }

    @GetMapping("/daily-new-addresses")
    public ResponseEntity<ApiResponse<?>> dailyNewAddresses(
            @PathVariable String chain,
            @RequestParam(required = false) String from,
            @RequestParam(required = false) String to) {
        chainRegistry.requireBySlug(chain);
        return stubTimeSeries("daily-new-addresses", from, to);
    }

    @GetMapping("/chain-size")
    public ResponseEntity<ApiResponse<?>> chainSize(
            @PathVariable String chain,
            @RequestParam(required = false) String from,
            @RequestParam(required = false) String to) {
        chainRegistry.requireBySlug(chain);
        return stubTimeSeries("chain-size", from, to);
    }

    @GetMapping("/daily-net-utilization")
    public ResponseEntity<ApiResponse<?>> dailyNetUtilization(
            @PathVariable String chain,
            @RequestParam(required = false) String from,
            @RequestParam(required = false) String to) {
        chainRegistry.requireBySlug(chain);
        return stubTimeSeries("daily-net-utilization", from, to);
    }

    private ResponseEntity<ApiResponse<?>> stubTimeSeries(String metric, String from, String to) {
        return ResponseEntity.ok(ApiResponse.ok(Map.of(
                "metric", metric,
                "from", from != null ? from : "",
                "to", to != null ? to : "",
                "data", List.of(),
                "note", "Stub — integrate Snowflake pre-aggregated summary tables"
        )));
    }
}
