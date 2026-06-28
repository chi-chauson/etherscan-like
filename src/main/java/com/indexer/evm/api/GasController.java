package com.indexer.evm.api;

import com.indexer.operational.ApiResponse;
import com.indexer.operational.ChainRegistry;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/v1/evm/{chain}/gas")
@RequiredArgsConstructor
public class GasController {

    private final ChainRegistry chainRegistry;

    /**
     * Live gas oracle — in production this runs a model over recent blocks
     * (typically 20 most-recent blocks) stored in Oracle/cache.
     * Stub returns fixed tiers.
     */
    @GetMapping("/oracle")
    public ResponseEntity<ApiResponse<?>> gasOracle(@PathVariable String chain) {
        chainRegistry.requireBySlug(chain);
        return ResponseEntity.ok(ApiResponse.ok(Map.of(
            "safe",       "20",   // Gwei
            "propose",    "25",
            "fast",       "35",
            "baseFee",    "19",
            "unit",       "Gwei",
            "note",       "Stub — wire recent-block model from Oracle/cache"
        )));
    }

    /**
     * Given a gas price in Gwei, estimate confirmation time.
     * Stub: inverse-linear heuristic.
     */
    @GetMapping("/estimate")
    public ResponseEntity<ApiResponse<?>> estimate(
            @PathVariable String chain,
            @RequestParam double gasPrice) {
        chainRegistry.requireBySlug(chain);
        int estimatedSeconds = gasPrice >= 35 ? 15
            : gasPrice >= 25 ? 30
            : gasPrice >= 20 ? 60
            : 120;
        return ResponseEntity.ok(ApiResponse.ok(Map.of(
            "gasPriceGwei",      gasPrice,
            "estimatedSeconds",  estimatedSeconds,
            "estimatedBlocks",   estimatedSeconds / 12
        )));
    }

    @GetMapping("/daily-avg")
    public ResponseEntity<ApiResponse<?>> dailyAvg(
            @PathVariable String chain,
            @RequestParam(required = false) String from,
            @RequestParam(required = false) String to) {
        chainRegistry.requireBySlug(chain);
        return stubTimeSeries("daily-avg-gas-price", from, to);
    }

    @GetMapping("/daily-limit")
    public ResponseEntity<ApiResponse<?>> dailyLimit(
            @PathVariable String chain,
            @RequestParam(required = false) String from,
            @RequestParam(required = false) String to) {
        chainRegistry.requireBySlug(chain);
        return stubTimeSeries("daily-gas-limit", from, to);
    }

    private ResponseEntity<ApiResponse<?>> stubTimeSeries(String metric, String from, String to) {
        return ResponseEntity.ok(ApiResponse.ok(Map.of(
            "metric", metric,
            "from",   from != null ? from : "",
            "to",     to   != null ? to   : "",
            "data",   List.of(),
            "note",   "Stub — integrate Snowflake daily_stats table"
        )));
    }
}
