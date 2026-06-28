package com.indexer.evm.domain;

import java.math.BigInteger;

/**
 * Decoded ERC-20 / ERC-721 / ERC-1155 transfer event.
 * id = txHash + ':' + logIndex + ':' + sub (sub=0 for ERC20, tokenId for 721/1155).
 */
public record TokenTransfer(
        long chainId,
        String id,
        String txHash,
        long blockNum,
        int logIndex,
        String tokenAddr,
        String tokenStandard,  // ERC20 / ERC721 / ERC1155
        String fromAddr,
        String toAddr,
        BigInteger amount,     // ERC-20/1155 value; null for plain ERC-721
        String tokenId         // ERC-721/1155 token ID; null for ERC-20
) {}
