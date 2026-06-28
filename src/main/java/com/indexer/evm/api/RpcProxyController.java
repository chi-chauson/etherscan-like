package com.indexer.evm.api;

import com.indexer.evm.provider.BlockchainDataProvider;
import com.indexer.operational.ApiResponse;
import com.indexer.operational.ChainRegistry;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

/**
 * Raw JSON-RPC passthrough — routes directly to the provider.
 *
 * This is the one write path (eth_sendRawTransaction).
 * Security posture: validate request structure but do not inspect payload content.
 * Rate limiting / authentication should be applied at the API gateway layer.
 */
@Slf4j
@RestController
@RequestMapping("/v1/evm/{chain}/rpc")
@RequiredArgsConstructor
public class RpcProxyController {

    private final ChainRegistry chainRegistry;
    private final BlockchainDataProvider provider;

    @PostMapping
    public ResponseEntity<?> proxy(
            @PathVariable String chain,
            @RequestBody Map<String, Object> rpcRequest) {

        long chainId = chainRegistry.requireBySlug(chain).chainId();

        String method = (String) rpcRequest.get("method");
        if (method == null || method.isBlank()) {
            return ResponseEntity.badRequest().body(Map.of(
                "jsonrpc", "2.0",
                "error",   Map.of("code", -32600, "message", "Invalid Request: missing method"),
                "id",      rpcRequest.get("id")
            ));
        }

        Object paramsRaw = rpcRequest.getOrDefault("params", List.of());
        Object[] params = (paramsRaw instanceof List<?> list)
            ? list.toArray()
            : new Object[]{paramsRaw};

        log.debug("RPC proxy chain={} method={}", chain, method);

        try {
            Map<String, Object> result = provider.callRpc(chainId, method, params);
            return ResponseEntity.ok(result);
        } catch (Exception e) {
            log.error("RPC proxy error chain={} method={}: {}", chain, method, e.getMessage());
            return ResponseEntity.ok(Map.of(
                "jsonrpc", "2.0",
                "error",   Map.of("code", -32603, "message", "Provider error: " + e.getMessage()),
                "id",      rpcRequest.getOrDefault("id", 1)
            ));
        }
    }
}
