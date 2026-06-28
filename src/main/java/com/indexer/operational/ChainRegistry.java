package com.indexer.operational;

import org.springframework.stereotype.Component;

import java.util.Collection;
import java.util.Map;
import java.util.Optional;

/**
 * Registry of supported chains. Extend by adding entries to the map.
 * In a full implementation this would be driven by configuration properties.
 */
@Component
public class ChainRegistry {

    public record ChainInfo(long chainId, String slug, String nativeSymbol, boolean enabled) {}

    private static final Map<String, ChainInfo> CHAINS = Map.of(
        "ethereum", new ChainInfo(1L,      "ethereum", "ETH",  true),
        "polygon",  new ChainInfo(137L,    "polygon",  "MATIC", true),
        "arbitrum", new ChainInfo(42161L,  "arbitrum", "ETH",  true),
        "optimism", new ChainInfo(10L,     "optimism", "ETH",  true),
        "base",     new ChainInfo(8453L,   "base",     "ETH",  true)
    );

    public Optional<ChainInfo> findBySlug(String slug) {
        return Optional.ofNullable(CHAINS.get(slug.toLowerCase()));
    }

    public ChainInfo requireBySlug(String slug) {
        return findBySlug(slug)
            .orElseThrow(() -> new ChainNotFoundException(slug));
    }

    public Collection<ChainInfo> allEnabled() {
        return CHAINS.values().stream().filter(ChainInfo::enabled).toList();
    }

    public static class ChainNotFoundException extends RuntimeException {
        public ChainNotFoundException(String slug) {
            super("Unknown chain: " + slug);
        }
    }
}
