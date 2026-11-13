package com.indexnine.eventlistener.service;

import com.indexnine.eventlistener.config.EthereumProperties;
import com.indexnine.eventlistener.model.EventSource;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.Optional;

/**
 * Pages forward from the stored checkpoint (or an explicit fallback start
 * block, when there's no checkpoint yet) to the current chain head, in
 * {@code ethereum.sync.batch-size} block batches via {@code eth_getLogs}.
 *
 * <p>Shared by {@link Erc20EventSyncOrchestrator} (the one-time startup
 * catch-up) and {@link Erc20EventListenerService} (the gap-fill run on every
 * WebSocket connect/reconnect), so a large backlog is handled identically
 * however it's discovered.
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class Erc20CatchUpService {

    private final EthereumProperties properties;
    private final EthLogFetcher logFetcher;
    private final Erc20LogBatchProcessor batchProcessor;
    private final SyncCheckpointService checkpointService;

    /**
     * @param addresses    contract addresses to fetch logs for; a no-op if empty
     * @param fallbackStart block to start from if there's no stored checkpoint yet; if this is
     *                      also null, there's nothing to catch up from and this is a no-op
     * @param source       tag recorded on any events saved during this catch-up
     * @return the chain head block number once caught up, or empty if there was nothing to do
     */
    public Optional<Long> catchUpToLatest(List<String> addresses, Long fallbackStart, EventSource source) {
        if (addresses.isEmpty()) {
            return Optional.empty();
        }

        Long checkpoint = checkpointService.getLastProcessedBlock().orElse(null);
        // Explicitly box the "checkpoint + 1" branch: mixing a primitive long with a
        // boxed Long in a ternary forces numeric promotion to long, which would NPE
        // when unboxing a null fallbackStart instead of letting cursor stay null.
        Long cursor = checkpoint != null ? Long.valueOf(checkpoint + 1) : fallbackStart;
        if (cursor == null) {
            return Optional.empty();
        }
        return catchUpFrom(addresses, cursor, source);
    }

    /**
     * Catches up from an explicit start block, ignoring the stored checkpoint. Used by the
     * live listener's gap-fill, which pins its start block at connect time so checkpoint
     * advances caused by pushed events can't shift where the gap-fill begins.
     */
    public Optional<Long> catchUpFrom(List<String> addresses, long startBlock, EventSource source) {
        if (addresses.isEmpty()) {
            return Optional.empty();
        }
        long cursor = startBlock;

        long batchSize = Math.max(properties.getSync().getBatchSize(), 1);
        long totalSaved = 0;
        long totalLogs = 0;
        long latest;

        while (true) {
            latest = logFetcher.fetchLatestBlockNumber();
            if (cursor > latest) {
                if (totalLogs > 0) {
                    log.info("[{}] Caught up to block {} ({} log(s) fetched, {} new event(s) saved)",
                            source, latest, totalLogs, totalSaved);
                }
                return Optional.of(latest);
            }

            long batchEnd = Math.min(cursor + batchSize - 1, latest);
            Erc20LogBatchProcessor.Result result = batchProcessor.process(addresses, cursor, batchEnd, source);
            totalSaved += result.eventsSaved();
            totalLogs += result.logsFetched();
            checkpointService.advance(batchEnd);

            log.info("[{}] Synced blocks [{}, {}]: {} log(s), {} new event(s)",
                    source, cursor, batchEnd, result.logsFetched(), result.eventsSaved());
            cursor = batchEnd + 1;
        }
    }
}
