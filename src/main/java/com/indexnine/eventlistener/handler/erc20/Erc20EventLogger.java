package com.indexnine.eventlistener.handler.erc20;

import com.indexnine.eventlistener.model.Erc20Event;
import com.indexnine.eventlistener.model.EventSource;
import lombok.extern.slf4j.Slf4j;

/**
 * Single place that formats and logs every ERC-20 event we receive, so the
 * WebSocket push path and the RPC paths (startup sync, gap-fill, backfill)
 * produce identical output.
 */
@Slf4j
public final class Erc20EventLogger {

    private Erc20EventLogger() {
    }

    /**
     * @param saved true if the event was newly stored, false if it was already in the DB
     */
    public static void logReceived(Erc20Event event, EventSource source, boolean saved) {
        log.info("""
                        {} {} event received via {}
                          contract : {}
                          from     : {}
                          to       : {}
                          value    : {}
                          block    : {}
                          tx       : {}
                          logIndex : {}""",
                saved ? "[NEW]" : "[DUPLICATE]", event.getEventType(), source,
                event.getContractAddress(), event.getFromAddress(), event.getToAddress(),
                event.getValue(), event.getBlockNumber(), event.getTransactionHash(), event.getLogIndex());
    }
}
