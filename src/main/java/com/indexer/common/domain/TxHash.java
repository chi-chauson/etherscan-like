package com.indexer.common.domain;

import java.util.regex.Pattern;

/**
 * Transaction hash — 0x + 64 lowercase hex characters.
 */
public record TxHash(String value) {

    private static final Pattern PATTERN = Pattern.compile("^0x[0-9a-f]{64}$");

    public TxHash {
        if (value == null || !PATTERN.matcher(value).matches()) {
            throw new IllegalArgumentException("Invalid tx hash: " + value);
        }
    }

    public static TxHash of(String raw) {
        if (raw == null) throw new IllegalArgumentException("TxHash must not be null");
        return new TxHash(raw.toLowerCase());
    }

    @Override
    public String toString() {
        return value;
    }
}
