package com.indexnine.eventlistener.service;

import com.indexnine.eventlistener.model.EventSource;
import com.indexnine.eventlistener.handler.LogEventHandler;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.web3j.protocol.ObjectMapperFactory;
import org.web3j.protocol.core.methods.request.EthFilter;
import org.web3j.protocol.core.methods.response.EthLog;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.when;

class LogBatchProcessorTest {

    @Test
    void dispatchesCustomAndAnonymousLogsAndCountsUnmatchedLogs() {
        EthLogFetcher fetcher = mock(EthLogFetcher.class);
        LogEventHandler handler = mock(LogEventHandler.class);
        EthLog.LogObject custom = new EthLog.LogObject();
        custom.setTopics(List.of("0xcustom"));
        EthLog.LogObject anonymous = new EthLog.LogObject();
        anonymous.setTopics(List.of());
        EthLog.LogObject unknown = new EthLog.LogObject();
        unknown.setTopics(List.of("0xunknown"));
        when(handler.supports(custom)).thenReturn(true);
        when(handler.supports(anonymous)).thenReturn(true);
        when(handler.handle(custom, EventSource.BACKFILL))
                .thenReturn(LogEventHandler.HandlingResult.HANDLED);
        when(handler.handle(anonymous, EventSource.BACKFILL))
                .thenReturn(LogEventHandler.HandlingResult.ALREADY_HANDLED);
        when(fetcher.fetchLogs(any())).thenReturn(List.of(custom, anonymous, unknown));

        var result = new LogBatchProcessor(fetcher, new LogEventDispatcher(List.of(handler)))
                .process(List.of("0x123"), 10L, 20L, EventSource.BACKFILL);

        assertEquals(new LogBatchProcessor.Result(3, 1, 1, 1), result);
    }

    @Test
    void handlerFailurePreventsCatchUpCheckpointAdvancement() {
        EthLogFetcher fetcher = mock(EthLogFetcher.class);
        LogEventHandler handler = mock(LogEventHandler.class);
        EthLog.LogObject log = new EthLog.LogObject();
        when(fetcher.fetchLatestBlockNumber()).thenReturn(20L);
        when(fetcher.fetchLogs(any())).thenReturn(List.of(log));
        when(handler.supports(log)).thenReturn(true);
        when(handler.handle(log, EventSource.LIVE_POLL)).thenThrow(new IllegalStateException("failed"));
        SyncCheckpointService checkpoint = mock(SyncCheckpointService.class);
        CatchUpService catchUp = new CatchUpService(new com.indexnine.eventlistener.config.EthereumProperties(),
                fetcher, new LogBatchProcessor(fetcher, new LogEventDispatcher(List.of(handler))), checkpoint);

        assertThrows(IllegalStateException.class,
                () -> catchUp.catchUpFrom(List.of("0x123"), 10L, EventSource.LIVE_POLL));
        verify(checkpoint, never()).advance(org.mockito.ArgumentMatchers.anyLong());
    }

    @Test
    void fetchesAllContractLogsWithoutTopicFiltering() {
        EthLogFetcher fetcher = mock(EthLogFetcher.class);
        LogBatchProcessor processor = new LogBatchProcessor(
                fetcher, new LogEventDispatcher(List.of()));
        when(fetcher.fetchLogs(any(EthFilter.class))).thenReturn(List.of());

        LogBatchProcessor.Result result = processor.process(
                List.of("0x123"), 10L, 20L, EventSource.LIVE_POLL);

        ArgumentCaptor<EthFilter> filter = ArgumentCaptor.forClass(EthFilter.class);
        verify(fetcher).fetchLogs(filter.capture());
        assertEquals(0, filter.getValue().getTopics().size());
        var mapper = ObjectMapperFactory.getObjectMapper();
        assertEquals(mapper.valueToTree(List.of()),
                mapper.valueToTree(filter.getValue()).get("topics"));
        assertEquals(List.of("0x123"), filter.getValue().getAddress());
        assertEquals(0, result.logsFetched());
    }
}
