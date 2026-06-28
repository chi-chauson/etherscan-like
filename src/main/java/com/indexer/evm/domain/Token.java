package com.indexer.evm.domain;

import java.math.BigInteger;

/** ERC-20 / ERC-721 / ERC-1155 token metadata. */
public record Token(
        long chainId,
        String tokenAddr,
        String tokenStandard,
        String name,
        String symbol,
        int decimals,
        BigInteger totalSupply,
        long holderCount
) {}
