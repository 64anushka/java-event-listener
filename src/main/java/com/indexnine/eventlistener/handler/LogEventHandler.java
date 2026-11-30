package com.indexnine.eventlistener.handler;

import com.indexnine.eventlistener.model.EventSource;
import org.web3j.protocol.core.methods.response.Log;

/**
 * Extension point for contract logs. Register implementations as Spring beans.
 * All matching handlers are invoked, including for logs without topics.
 *
 * <p>Implementations must be thread-safe and idempotent: WebSocket delivery,
 * catch-up and backfill can overlap. Throw on failure so RPC batches are not
 * checkpointed as complete. Handlers own decoding, persistence and side effects.
 */
public interface LogEventHandler {

    boolean supports(Log log);

    HandlingResult handle(Log log, EventSource source);

    enum HandlingResult {
        HANDLED,
        ALREADY_HANDLED
    }
}
