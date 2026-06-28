package com.indexer.evm.domain;

import java.math.BigInteger;

/** Current ERC-20/721/1155 token balance snapshot. */
public record TokenBalance(
        long chainId,
        String address,
        String tokenAddr,
        BigInteger balance,
        String tokenId,      // '0' for ERC-20; actual ID for 721/1155
        long updatedBlock
) {}
