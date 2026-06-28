package com.indexer.evm.api;

import com.indexer.evm.domain.NativeBalance;
import com.indexer.evm.provider.BlockchainDataProvider;
import com.indexer.evm.repository.*;
import com.indexer.operational.ApiResponse;
import com.indexer.operational.ChainRegistry;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.math.BigDecimal;
import java.math.BigInteger;
import java.math.RoundingMode;
import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/v1/evm/{chain}/address/{addr}")
@RequiredArgsConstructor
public class AccountController {

    private final ChainRegistry chainRegistry;
    private final TransactionRepository transactionRepo;
    private final InternalTxRepository internalTxRepo;
    private final TokenTransferRepository tokenTransferRepo;
    private final NativeBalanceRepository nativeBalanceRepo;
    private final TokenBalanceRepository tokenBalanceRepo;
    private final BlockRepository blockRepo;
    private final BlockchainDataProvider provider;

    @GetMapping("/txs")
    public ResponseEntity<ApiResponse<?>> transactions(
            @PathVariable String chain, @PathVariable String addr,
            @RequestParam(defaultValue = "25") int limit,
            @RequestParam(required = false) String cursor) {
        long chainId = chainRegistry.requireBySlug(chain).chainId();
        var result = transactionRepo.findByAddress(chainId, addr.toLowerCase(),
            Math.min(limit, 100), cursor);
        return ResponseEntity.ok(ApiResponse.ok(result));
    }

    @GetMapping("/internal-txs")
    public ResponseEntity<ApiResponse<?>> internalTxs(
            @PathVariable String chain, @PathVariable String addr,
            @RequestParam(defaultValue = "25") int limit,
            @RequestParam(required = false) String cursor) {
        long chainId = chainRegistry.requireBySlug(chain).chainId();
        var result = internalTxRepo.findByAddress(chainId, addr.toLowerCase(),
            Math.min(limit, 100), cursor);
        return ResponseEntity.ok(ApiResponse.ok(result));
    }

    @GetMapping("/internal-txs/{hash}")
    public ResponseEntity<ApiResponse<?>> internalTxsByParent(
            @PathVariable String chain, @PathVariable String addr,
            @PathVariable String hash) {
        long chainId = chainRegistry.requireBySlug(chain).chainId();
        return ResponseEntity.ok(ApiResponse.ok(
            internalTxRepo.findByTxHash(chainId, hash.toLowerCase())));
    }

    @GetMapping("/token-transfers")
    public ResponseEntity<ApiResponse<?>> tokenTransfers(
            @PathVariable String chain, @PathVariable String addr,
            @RequestParam(defaultValue = "25") int limit,
            @RequestParam(required = false) String cursor) {
        long chainId = chainRegistry.requireBySlug(chain).chainId();
        return ResponseEntity.ok(ApiResponse.ok(
            tokenTransferRepo.findByAddress(chainId, addr.toLowerCase(),
                Math.min(limit, 100), cursor)));
    }

    @GetMapping("/nft-transfers")
    public ResponseEntity<ApiResponse<?>> nftTransfers(
            @PathVariable String chain, @PathVariable String addr,
            @RequestParam(defaultValue = "25") int limit,
            @RequestParam(required = false) String cursor) {
        long chainId = chainRegistry.requireBySlug(chain).chainId();
        return ResponseEntity.ok(ApiResponse.ok(
            tokenTransferRepo.findByAddressAndStandard(chainId, addr.toLowerCase(),
                "ERC721", Math.min(limit, 100), cursor)));
    }

    @GetMapping("/erc1155-transfers")
    public ResponseEntity<ApiResponse<?>> erc1155Transfers(
            @PathVariable String chain, @PathVariable String addr,
            @RequestParam(defaultValue = "25") int limit,
            @RequestParam(required = false) String cursor) {
        long chainId = chainRegistry.requireBySlug(chain).chainId();
        return ResponseEntity.ok(ApiResponse.ok(
            tokenTransferRepo.findByAddressAndStandard(chainId, addr.toLowerCase(),
                "ERC1155", Math.min(limit, 100), cursor)));
    }

    @GetMapping("/balance")
    public ResponseEntity<ApiResponse<?>> balance(
            @PathVariable String chain, @PathVariable String addr) {
        long chainId = chainRegistry.requireBySlug(chain).chainId();
        BigInteger wei = nativeBalanceRepo.findByAddress(chainId, addr.toLowerCase())
            .map(NativeBalance::balanceWei)
            .orElseGet(() -> provider.getNativeBalance(chainId, addr.toLowerCase()));

        BigDecimal eth = new BigDecimal(wei)
            .divide(BigDecimal.TEN.pow(18), 18, RoundingMode.HALF_UP);
        return ResponseEntity.ok(ApiResponse.ok(Map.of(
            "address",    addr.toLowerCase(),
            "balanceWei", wei.toString(),
            "balance",    eth.toPlainString(),
            "symbol",     chainRegistry.requireBySlug(chain).nativeSymbol()
        )));
    }

    @GetMapping("/balance/{block}")
    public ResponseEntity<ApiResponse<?>> historicalBalance(
            @PathVariable String chain, @PathVariable String addr,
            @PathVariable long block) {
        // TODO: implement balance_history table lookup or trace-based derivation.
        // For now: return current balance with a note.
        return balance(chain, addr);
    }

    @GetMapping("/token-balances")
    public ResponseEntity<ApiResponse<?>> tokenBalances(
            @PathVariable String chain, @PathVariable String addr) {
        long chainId = chainRegistry.requireBySlug(chain).chainId();
        return ResponseEntity.ok(ApiResponse.ok(
            tokenBalanceRepo.findByAddress(chainId, addr.toLowerCase())));
    }

    @GetMapping("/nfts")
    public ResponseEntity<ApiResponse<?>> nfts(
            @PathVariable String chain, @PathVariable String addr) {
        long chainId = chainRegistry.requireBySlug(chain).chainId();
        // Filter token_balances where token_id != '0'
        var all = tokenBalanceRepo.findByAddress(chainId, addr.toLowerCase());
        var nfts = all.stream().filter(b -> !"0".equals(b.tokenId())).toList();
        return ResponseEntity.ok(ApiResponse.ok(nfts));
    }

    @GetMapping("/blocks-validated")
    public ResponseEntity<ApiResponse<?>> blocksValidated(
            @PathVariable String chain, @PathVariable String addr,
            @RequestParam(defaultValue = "25") int limit,
            @RequestParam(required = false) String cursor) {
        // Requires miner index — not yet implemented. Return empty.
        return ResponseEntity.ok(ApiResponse.ok(com.indexer.common.domain.PagedResult.empty()));
    }

    @GetMapping("/beacon-withdrawals")
    public ResponseEntity<ApiResponse<?>> beaconWithdrawals(
            @PathVariable String chain, @PathVariable String addr,
            @RequestParam(defaultValue = "25") int limit,
            @RequestParam(required = false) String cursor) {
        // Beacon withdrawals require a dedicated indexing stream. Return empty stub.
        return ResponseEntity.ok(ApiResponse.ok(com.indexer.common.domain.PagedResult.empty()));
    }
}
