package com.indexer.operational;

import com.indexer.evm.provider.BlockchainDataProvider;
import com.indexer.evm.repository.BlockRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.time.Instant;
import java.util.Map;

@RestController
@RequestMapping("/v1")
@RequiredArgsConstructor
public class OperationalController {

    private final ChainRegistry chainRegistry;
    private final BlockchainDataProvider provider;
    private final BlockRepository blockRepository;

    @GetMapping("/chains")
    public ResponseEntity<ApiResponse<?>> listChains() {
        return ResponseEntity.ok(ApiResponse.ok(
            chainRegistry.allEnabled().stream()
                .map(c -> Map.of(
                    "chainId", c.chainId(),
                    "slug",    c.slug(),
                    "nativeSymbol", c.nativeSymbol()
                ))
                .toList()
        ));
    }

    @GetMapping("/{chain}/status")
    public ResponseEntity<ApiResponse<?>> chainStatus(@PathVariable String chain) {
        var info = chainRegistry.requireBySlug(chain);
        long latestProvider = provider.getLatestBlock(info.chainId()).blockNum();
        long latestIndexed  = blockRepository.findLatestCanonical(info.chainId())
            .map(b -> b.blockNum()).orElse(0L);
        long lag = latestProvider - latestIndexed;
        return ResponseEntity.ok(ApiResponse.ok(Map.of(
            "chain",               info.slug(),
            "chainId",             info.chainId(),
            "latestIndexedBlock",  latestIndexed,
            "latestProviderBlock", latestProvider,
            "isSynced",            lag <= 2,
            "lag",                 lag
        )));
    }

    @GetMapping("/health")
    public ResponseEntity<ApiResponse<?>> health() {
        return ResponseEntity.ok(ApiResponse.ok(Map.of(
            "status",    "UP",
            "timestamp", Instant.now().toString()
        )));
    }
}
