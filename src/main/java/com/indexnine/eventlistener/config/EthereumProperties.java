package com.indexnine.eventlistener.config;

import lombok.Getter;
import lombok.Setter;
import org.springframework.boot.context.properties.ConfigurationProperties;

import java.util.Arrays;
import java.util.List;

@Getter
@Setter
@ConfigurationProperties(prefix = "ethereum")
public class EthereumProperties {

    /** wss:// endpoint used for the live eth_subscribe("logs", ...) push subscription. */
    private String wsUrl;

    /** https:// JSON-RPC endpoint used for eth_getLogs / eth_blockNumber (sync, backfill, and gap-fill). */
    private String rpcUrl;

    /** Comma-separated list of contract addresses whose logs are dispatched to handlers. */
    private String contractAddresses;

    /**
     * Block to start historical sync from when no checkpoint is stored yet.
     * Ignored once a checkpoint exists in the sync_checkpoint table.
     */
    private Long startBlock;

    private Listener listener = new Listener();
    private Backfill backfill = new Backfill();
    private Sync sync = new Sync();

    public List<String> contractAddressList() {
        if (contractAddresses == null || contractAddresses.isBlank()) {
            return List.of();
        }
        return Arrays.stream(contractAddresses.split(","))
                .map(String::trim)
                .filter(s -> !s.isEmpty())
                .toList();
    }

    @Getter
    @Setter
    public static class Listener {
        /** Master switch for the startup historical sync and configured live listener. */
        private boolean enabled = true;
        private EventListenerStrategy strategy = EventListenerStrategy.WEBSOCKET;
        private long pollingIntervalMs = 5000;
        private Reconnect reconnect = new Reconnect();

        @Getter
        @Setter
        public static class Reconnect {
            private long initialDelayMs = 2000;
            private long maxDelayMs = 60000;
            private double multiplier = 2.0;
        }
    }

    @Getter
    @Setter
    public static class Backfill {
        /** Maximum block span processed per eth_getLogs call; larger ranges are chunked. */
        private long maxBlockRange = 5000;
    }

    @Getter
    @Setter
    public static class Sync {
        /** Block span processed per eth_getLogs call during the startup historical catch-up (and gap-fill). */
        private long batchSize = 99;
    }
}
