package com.indexnine.eventlistener.service;

import com.indexnine.eventlistener.model.SyncCheckpoint;
import com.indexnine.eventlistener.repository.SyncCheckpointRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Optional;

/**
 * Tracks the last Ethereum block number fully processed (via either the
 * startup historical sync or the live listener), so a restart can resume
 * from where it left off instead of re-scanning from the configured
 * {@code ETHEREUM_START_BLOCK} every time.
 */
@Service
@RequiredArgsConstructor
public class SyncCheckpointService {

    // Keep the existing key so upgrading does not discard the stored checkpoint.
    private static final String KEY = "erc20-listener";

    private final SyncCheckpointRepository repository;

    @Transactional(readOnly = true)
    public Optional<Long> getLastProcessedBlock() {
        return repository.findById(KEY).map(SyncCheckpoint::getLastProcessedBlock);
    }

    @Transactional
    public void advance(long block) {
        SyncCheckpoint checkpoint = repository.findById(KEY)
                .orElseGet(() -> SyncCheckpoint.builder().syncKey(KEY).lastProcessedBlock(block).build());
        if (block > checkpoint.getLastProcessedBlock()) {
            checkpoint.setLastProcessedBlock(block);
        }
        repository.save(checkpoint);
    }
}
