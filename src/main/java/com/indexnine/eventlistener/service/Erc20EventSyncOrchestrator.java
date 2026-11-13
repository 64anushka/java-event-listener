package com.indexnine.eventlistener.service;

import com.indexnine.eventlistener.config.EthereumProperties;
import com.indexnine.eventlistener.model.EventSource;
import jakarta.annotation.PreDestroy;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * On startup, catches up on any blocks missed since the last run (or from
 * {@code ETHEREUM_START_BLOCK} on a first run) by paging through
 * {@code eth_getLogs} in small batches, then starts the live WebSocket
 * subscription so it can close any remaining gap itself before going live.
 */
@Component
@RequiredArgsConstructor
@Slf4j
public class Erc20EventSyncOrchestrator {

    private final EthereumProperties properties;
    private final Erc20CatchUpService catchUpService;
    private final Erc20EventListenerService listenerService;

    private final ExecutorService executor = Executors.newSingleThreadExecutor(r -> {
        Thread t = new Thread(r, "erc20-sync-orchestrator");
        t.setDaemon(true);
        return t;
    });

    @EventListener(ApplicationReadyEvent.class)
    public void onApplicationReady() {
        if (!properties.getListener().isEnabled()) {
            log.info("Ethereum listener is disabled (ethereum.listener.enabled=false); " +
                    "skipping historical sync and the live subscription");
            return;
        }
        executor.submit(this::runCatchUpThenStartListener);
    }

    private void runCatchUpThenStartListener() {
        try {
            List<String> addresses = properties.contractAddressList();
            if (addresses.isEmpty()) {
                log.warn("ERC20_CONTRACT_ADDRESS is not configured; skipping historical catch-up");
            } else if (properties.getRpcUrl() == null || properties.getRpcUrl().isBlank()) {
                log.warn("ETHEREUM_RPC_URL is not configured; skipping historical catch-up");
            } else {
                long batchSize = Math.max(properties.getSync().getBatchSize(), 1);
                log.info("Starting historical catch-up (batch size {})", batchSize);
                boolean caughtUp = catchUpService
                        .catchUpToLatest(addresses, properties.getStartBlock(), EventSource.STARTUP_SYNC)
                        .isPresent();
                if (!caughtUp) {
                    log.info("No stored checkpoint and no ETHEREUM_START_BLOCK configured; " +
                            "the live subscription will start from whatever is current when it connects");
                }
            }
        } catch (Exception e) {
            log.error("Historical catch-up failed; starting the live subscription anyway", e);
        }
        listenerService.start();
    }

    @PreDestroy
    public void shutdown() {
        executor.shutdownNow();
    }
}
