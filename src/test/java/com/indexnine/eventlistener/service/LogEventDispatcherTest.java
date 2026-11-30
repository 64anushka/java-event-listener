package com.indexnine.eventlistener.service;

import com.indexnine.eventlistener.handler.LogEventHandler;
import com.indexnine.eventlistener.model.EventSource;
import org.junit.jupiter.api.Test;
import org.web3j.protocol.core.methods.response.Log;

import java.util.List;

import static com.indexnine.eventlistener.handler.LogEventHandler.HandlingResult.ALREADY_HANDLED;
import static com.indexnine.eventlistener.handler.LogEventHandler.HandlingResult.HANDLED;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class LogEventDispatcherTest {

    @Test
    void invokesEveryMatchingHandlerAndPreservesSourceAndRawLog() {
        Log log = new Log();
        LogEventHandler first = mock(LogEventHandler.class);
        LogEventHandler second = mock(LogEventHandler.class);
        LogEventHandler unrelated = mock(LogEventHandler.class);
        when(first.supports(log)).thenReturn(true);
        when(second.supports(log)).thenReturn(true);
        when(first.handle(log, EventSource.BACKFILL)).thenReturn(HANDLED);
        when(second.handle(log, EventSource.BACKFILL)).thenReturn(ALREADY_HANDLED);

        var result = new LogEventDispatcher(List.of(first, unrelated, second))
                .dispatch(log, EventSource.BACKFILL);

        assertEquals(new LogEventDispatcher.Result(1, 1), result);
        verify(unrelated, never()).handle(any(), any());
    }

    @Test
    void acceptsNoHandlersAndUnknownOrAnonymousLogs() {
        assertTrue(new LogEventDispatcher(List.of())
                .dispatch(new Log(), EventSource.LIVE_POLL).unhandled());

        LogEventHandler handler = mock(LogEventHandler.class);
        Log anonymous = new Log();
        anonymous.setTopics(List.of());
        when(handler.supports(anonymous)).thenReturn(true);
        when(handler.handle(anonymous, EventSource.WEBSOCKET)).thenReturn(HANDLED);

        assertEquals(1, new LogEventDispatcher(List.of(handler))
                .dispatch(anonymous, EventSource.WEBSOCKET).eventsHandled());
    }

    @Test
    void propagatesHandlerFailuresInsteadOfReportingSuccess() {
        Log log = new Log();
        LogEventHandler handler = mock(LogEventHandler.class);
        when(handler.supports(log)).thenReturn(true);
        when(handler.handle(log, EventSource.STARTUP_SYNC)).thenThrow(new IllegalStateException("failed"));

        assertThrows(IllegalStateException.class, () -> new LogEventDispatcher(List.of(handler))
                .dispatch(log, EventSource.STARTUP_SYNC));
    }
}
