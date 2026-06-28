package com.indexer.evm.domain;

import java.math.BigInteger;

/** Current native (ETH) balance snapshot for an address. */
public record NativeBalance(
        long chainId,
        String address,
        BigInteger balanceWei,
        long updatedBlock
) {}
