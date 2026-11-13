package com.indexnine.eventlistener.service;

import com.indexnine.eventlistener.config.EthereumProperties;
import com.indexnine.eventlistener.model.EventSource;
import com.indexnine.eventlistener.web3.Erc20EventDecoder;
import com.indexnine.eventlistener.web3.Erc20Events;
import io.reactivex.disposables.Disposable;
import jakarta.annotation.PreDestroy;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.web3j.protocol.core.Request;
import org.web3j.protocol.core.methods.response.EthSubscribe;
import org.web3j.protocol.core.methods.response.Log;
import org.web3j.protocol.websocket.WebSocketService;
import org.web3j.protocol.websocket.events.LogNotification;

import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * Subscribes to ERC-20 Transfer/Approval logs via a native WebSocket
 * {@code eth_subscribe("logs", ...)} push subscription and persists them as
 * they arrive. Unlike a filter-based subscription ({@code eth_newFilter} +
 * {@code eth_getFilterChanges} polling, web3j's {@code ethLogFlowable}),
 * there's no server-side filter state that can be silently dropped between
 * messages — the node pushes matching logs directly over the open socket.
 *
 * <p>Reconnects with exponential backoff on any connection/subscription
 * failure, and runs an RPC gap-fill catch-up (via {@link Erc20CatchUpService})
 * immediately after every successful (re)connect, since a push subscription
 * only delivers logs from the moment it's established onward — it can't
 * retroactively cover whatever happened while disconnected.
 *
 * <p>Started explicitly by {@link Erc20EventSyncOrchestrator} once the
 * startup historical catch-up (if any) has finished.
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class Erc20EventListenerService {

    private final EthereumProperties properties;
    private final Erc20EventDecoder decoder;
    private final Erc20EventPersistenceService persistenceService;
    private final Erc20CatchUpService catchUpService;
    private final SyncCheckpointService checkpointService;

    private final ScheduledExecutorService scheduler =
            Executors.newSingleThreadScheduledExecutor(r -> {
                Thread t = new Thread(r, "erc20-listener-reconnect");
                t.setDaemon(true);
                return t;
            });

    private final AtomicInteger reconnectAttempts = new AtomicInteger(0);
    private volatile WebSocketService wsService;
    private volatile Disposable subscription;
    private volatile boolean shuttingDown = false;

    public void start() {
        if (!properties.getListener().isEnabled()) {
            log.info("Ethereum event listener is disabled (ethereum.listener.enabled=false)");
            return;
        }
        if (properties.getWsUrl() == null || properties.getWsUrl().isBlank()) {
            log.warn("ETHEREUM_WS_URL is not configured; live event subscription will not start");
            return;
        }
        connect();
    }

    private synchronized void connect() {
        if (shuttingDown) {
            return;
        }
        try {
            log.info("Connecting to Ethereum WebSocket endpoint...");
            // Pin where the gap-fill must start *before* subscribing: once pushed events start
            // advancing the checkpoint, reading it later would skip blocks missed while offline.
            Long gapFillStart = checkpointService.getLastProcessedBlock()
                    .map(b -> Long.valueOf(b + 1)).orElse(null);
            WebSocketService service = new WebSocketService(properties.getWsUrl(), true);
            service.connect();

            Disposable sub = subscribe(service);

            if (sub.isDisposed()) {
                // eth_subscribe is sent synchronously on this thread as part of subscribing
                // to the returned stream, so a rejected subscription already triggered our
                // onError -> handleDisconnect() -> reconnect scheduling before this call
                // returned. This service was never published to a field, so it's ours alone
                // to close; don't touch reconnectAttempts or log success here.
                closeQuietly(service);
                return;
            }

            this.subscription = sub;
            this.wsService = service;
            reconnectAttempts.set(0);
            log.info("Subscribed to Transfer/Approval events for contract(s): {}",
                    properties.contractAddressList());

            runGapFill(gapFillStart);
        } catch (Exception e) {
            log.error("Failed to connect to Ethereum WebSocket endpoint: {}", e.getMessage());
            scheduleReconnect();
        }
    }

    private Disposable subscribe(WebSocketService service) {
        List<String> addresses = properties.contractAddressList();

        Map<String, Object> filterParams = new LinkedHashMap<>();
        if (!addresses.isEmpty()) {
            filterParams.put("address", addresses);
        }
        filterParams.put("topics", List.of(List.of(Erc20Events.TRANSFER_TOPIC, Erc20Events.APPROVAL_TOPIC)));

        Request<Object, EthSubscribe> subscribeRequest = new Request<>(
                "eth_subscribe",
                Arrays.<Object>asList("logs", filterParams),
                service,
                EthSubscribe.class);

        return service.subscribe(subscribeRequest, "eth_unsubscribe", LogNotification.class)
                .subscribe(
                        this::handleNotification,
                        throwable -> {
                            log.error("Live subscription error, scheduling reconnect", throwable);
                            handleDisconnect();
                        },
                        () -> {
                            log.warn("Live subscription completed unexpectedly, scheduling reconnect");
                            handleDisconnect();
                        }
                );
    }

    /**
     * A push subscription only covers logs from the moment it's established
     * onward, so every (re)connect closes whatever gap exists since the last
     * processed block via a plain RPC catch-up. The subscription is already
     * active by this point, so any overlap with it is harmless (de-duplicated
     * by the unique constraint on transaction hash + log index).
     */
    private void runGapFill(Long startBlock) {
        List<String> addresses = properties.contractAddressList();
        if (startBlock == null) {
            return; // no checkpoint yet: nothing to fill from
        }
        try {
            catchUpService.catchUpFrom(addresses, startBlock, EventSource.LIVE_POLL);
        } catch (Exception e) {
            log.error("Gap-fill catch-up after (re)connect failed; live subscription continues regardless", e);
        }
    }

    private void handleNotification(LogNotification notification) {
        // The push notification carries org.web3j.protocol.websocket.events.Log — a
        // slimmer type with raw String fields — not the core.methods.response.Log our
        // decoder expects, so adapt it first.
        Log log = toCoreLog(notification.getParams().getResult());
        try {
            decoder.decode(log).ifPresent(event -> {
                event.setSource(EventSource.WEBSOCKET);
                boolean isNew = persistenceService.saveIfAbsent(event);
                Erc20EventLogger.logReceived(event, EventSource.WEBSOCKET, isNew);
                advanceCheckpoint(event.getBlockNumber());
            });
        } catch (Exception e) {
            Erc20EventListenerService.log.error("Failed to process incoming log {}", log, e);
        }
    }

    /**
     * Moves the sync checkpoint forward on every pushed event. This is safe alongside
     * the post-(re)connect gap-fill because the gap-fill's start block is pinned at
     * connect time (see {@link #connect()}), not re-read from the checkpoint.
     *
     * <p>Advances to {@code blockNumber - 1}, not the block itself: more logs from
     * the same block may still be in flight, and "last processed" must mean the block
     * is complete. The next block's event (or a gap-fill) covers the rest.
     */
    private void advanceCheckpoint(Long blockNumber) {
        if (blockNumber == null || blockNumber <= 0) {
            return;
        }
        try {
            checkpointService.advance(blockNumber - 1);
        } catch (Exception e) {
            log.warn("Failed to advance sync checkpoint to block {}: {}", blockNumber - 1, e.getMessage());
        }
    }

    /**
     * The push notification's {@code org.web3j.protocol.websocket.events.Log} has no
     * "removed" flag and carries everything as raw hex strings; the core setters/constructor
     * parse those the same way as the HTTP RPC response type does.
     */
    private Log toCoreLog(org.web3j.protocol.websocket.events.Log wsLog) {
        return new Log(
                false,
                wsLog.getLogIndex(),
                wsLog.getTransactionIndex(),
                wsLog.getTransactionHash(),
                wsLog.getBlockHash(),
                wsLog.getBlockNumber(),
                wsLog.getAddress(),
                wsLog.getData(),
                null,
                wsLog.getTopics());
    }

    private synchronized void handleDisconnect() {
        if (shuttingDown) {
            return;
        }
        cleanupConnection();
        scheduleReconnect();
    }

    private void scheduleReconnect() {
        if (shuttingDown) {
            return;
        }
        int attempt = reconnectAttempts.incrementAndGet();
        long delay = computeBackoffDelayMs(attempt);
        log.info("Reconnecting to Ethereum WebSocket in {} ms (attempt {})", delay, attempt);
        scheduler.schedule(this::connect, delay, TimeUnit.MILLISECONDS);
    }

    private long computeBackoffDelayMs(int attempt) {
        EthereumProperties.Listener.Reconnect reconnect = properties.getListener().getReconnect();
        double delay = reconnect.getInitialDelayMs() * Math.pow(reconnect.getMultiplier(), attempt - 1);
        return (long) Math.min(delay, reconnect.getMaxDelayMs());
    }

    private synchronized void cleanupConnection() {
        if (subscription != null && !subscription.isDisposed()) {
            subscription.dispose();
        }
        subscription = null;
        closeQuietly(wsService);
        wsService = null;
    }

    private void closeQuietly(WebSocketService service) {
        if (service == null) {
            return;
        }
        try {
            service.close();
        } catch (Exception e) {
            log.debug("Error closing WebSocket service", e);
        }
    }

    @PreDestroy
    public void stop() {
        shuttingDown = true;
        cleanupConnection();
        scheduler.shutdownNow();
    }
}
