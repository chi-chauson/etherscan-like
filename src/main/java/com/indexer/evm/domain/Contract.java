package com.indexer.evm.domain;

import java.time.Instant;

/** On-chain contract record, including verification state. */
public record Contract(
        long chainId,
        String address,
        String creatorAddr,
        String creationTx,
        long creationBlock,
        String bytecode,
        boolean isVerified,
        String abiJson,
        String sourceCode,
        String compilerVer,
        String optimization,
        Instant verifiedAt,
        String verifySource    // user / sourcify / besteffort
) {}
