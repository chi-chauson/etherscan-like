package com.indexer.common.domain;

import java.math.BigDecimal;
import java.math.BigInteger;
import java.math.RoundingMode;

/**
 * Wei value object — wraps BigInteger, stored in Oracle as VARCHAR2(78) decimal string.
 * uint256 max = 2^256-1 ≈ 78 decimal digits; NUMBER(38) cannot hold it.
 */
public record Wei(BigInteger value) {

    private static final BigInteger ETH = BigInteger.TEN.pow(18);

    public Wei {
        if (value == null || value.signum() < 0) {
            throw new IllegalArgumentException("Wei must be non-negative: " + value);
        }
    }

    public static Wei of(BigInteger value) {
        return new Wei(value);
    }

    public static Wei of(String decimalString) {
        if (decimalString == null || decimalString.isBlank()) return new Wei(BigInteger.ZERO);
        return new Wei(new BigInteger(decimalString.trim()));
    }

    public static Wei zero() {
        return new Wei(BigInteger.ZERO);
    }

    /** Decimal string — the Oracle storage format. */
    public String toDecimalString() {
        return value.toString();
    }

    /** Convert to ETH with 18-decimal precision. */
    public BigDecimal toEth() {
        return new BigDecimal(value).divide(new BigDecimal(ETH), 18, RoundingMode.HALF_UP);
    }

    @Override
    public String toString() {
        return value.toString();
    }
}
