package com.indexnine.eventlistener.model;

/** How an event was discovered. */
public enum EventSource {
    /** Pushed over the native WebSocket eth_subscribe("logs", ...) subscription. */
    WEBSOCKET,
    /** Picked up by the RPC gap-fill catch-up run on every WebSocket (re)connect. */
    LIVE_POLL,
    /** Picked up during the one-time startup historical catch-up. */
    STARTUP_SYNC,
    /** Picked up via a manual POST /api/v1/events/backfill call. */
    BACKFILL
}
