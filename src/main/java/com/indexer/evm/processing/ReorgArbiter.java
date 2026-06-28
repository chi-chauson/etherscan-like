package com.indexer.evm.processing;

import com.indexer.evm.domain.EvmBlock;
import com.indexer.evm.repository.BlockRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.util.Optional;

/**
 * Reorg arbiter — reconciles incoming blocks against the canonical chain tip.
 *
 * Algorithm:
 *   1. Look up the stored canonical block at blockNum.
 *   2. If none: new canonical block — accept.
 *   3. If same hash: duplicate from another provider — skip.
 *   4. If different hash: reorg detected.
 *      a. Walk back to common ancestor (parent hash match).
 *      b. Mark orphaned blocks is_canonical='N'.
 *      c. Emit ReorgOccurred domain event to outbox.
 *
 * This is a simplified implementation sufficient for the stub phase.
 * A full implementation handles multi-block reorgs and tracks orphan chains.
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class ReorgArbiter {

    private final BlockRepository blockRepository;

    /**
     * @return ReorgStatus describing what happened
     */
    public ReorgStatus processBlock(EvmBlock incoming) {
        Optional<EvmBlock> existing =
            blockRepository.findByNumber(incoming.chainId(), incoming.blockNum());

        if (existing.isEmpty()) {
            return ReorgStatus.NEW;
        }

        EvmBlock stored = existing.get();
        if (stored.blockHash().equals(incoming.blockHash())) {
            log.debug("Duplicate block chainId={} num={} from second provider — skipping",
                incoming.chainId(), incoming.blockNum());
            return ReorgStatus.DUPLICATE;
        }

        // Different hash at same height → reorg
        log.warn("REORG detected chainId={} blockNum={} stored={} incoming={}",
            incoming.chainId(), incoming.blockNum(),
            stored.blockHash(), incoming.blockHash());

        // Mark the stored block (and potentially its descendants) as orphaned
        blockRepository.markOrphaned(incoming.chainId(), incoming.blockNum(), stored.blockHash());

        return ReorgStatus.REORG;
    }

    public enum ReorgStatus { NEW, DUPLICATE, REORG }
}
