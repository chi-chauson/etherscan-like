package com.indexer.common.domain;

import java.util.regex.Pattern;

/**
 * EVM address value object — 0x + 40 lowercase hex characters.
 * Immutable and self-validating.
 */
public record Address(String value) {

    private static final Pattern PATTERN = Pattern.compile("^0x[0-9a-f]{40}$");

    public Address {
        if (value == null || !PATTERN.matcher(value).matches()) {
            throw new IllegalArgumentException("Invalid EVM address: " + value);
        }
    }

    public static Address of(String raw) {
        if (raw == null) throw new IllegalArgumentException("Address must not be null");
        return new Address(raw.toLowerCase());
    }

    @Override
    public String toString() {
        return value;
    }
}
