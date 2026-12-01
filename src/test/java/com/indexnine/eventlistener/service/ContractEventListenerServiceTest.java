package com.indexnine.eventlistener.service;

import com.indexnine.eventlistener.config.EthereumProperties;
import com.indexnine.eventlistener.model.EventSource;
import io.reactivex.Flowable;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.web3j.protocol.ObjectMapperFactory;
import org.web3j.protocol.core.Request;
import org.web3j.protocol.websocket.WebSocketService;
import org.web3j.protocol.websocket.events.LogNotification;

import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class ContractEventListenerServiceTest {

    @Test
    @SuppressWarnings({"rawtypes", "unchecked"})
    void websocketSubscribesToAllLogsForOnlyTheConfiguredAddresses() {
        EthereumProperties properties = new EthereumProperties();
        properties.setContractAddresses("0x123,0x456");
        WebSocketService socket = mock(WebSocketService.class);
        when(socket.subscribe(any(Request.class), eq("eth_unsubscribe"), eq(LogNotification.class)))
                .thenReturn(Flowable.never());
        ContractEventListenerService listener = new ContractEventListenerService(properties,
                mock(LogEventDispatcher.class), mock(CatchUpService.class),
                mock(SyncCheckpointService.class), mock(EthLogFetcher.class));

        try {
            var subscription = listener.subscribe(socket);
            ArgumentCaptor<Request> request = ArgumentCaptor.forClass(Request.class);
            verify(socket).subscribe(request.capture(), eq("eth_unsubscribe"), eq(LogNotification.class));
            assertEquals("eth_subscribe", request.getValue().getMethod());
            assertEquals(List.of("logs", Map.of("address", List.of("0x123", "0x456"))),
                    request.getValue().getParams());
            assertFalse(subscription.isDisposed());
            subscription.dispose();
        } finally {
            listener.stop();
        }
    }

    @Test
    void websocketDispatchesUnknownLogsAndAdvancesCheckpoint() throws Exception {
        EthereumProperties properties = new EthereumProperties();
        LogEventDispatcher dispatcher = mock(LogEventDispatcher.class);
        SyncCheckpointService checkpoint = mock(SyncCheckpointService.class);
        ContractEventListenerService listener = new ContractEventListenerService(properties,
                dispatcher, mock(CatchUpService.class), checkpoint, mock(EthLogFetcher.class));
        LogNotification notification = ObjectMapperFactory.getObjectMapper().readValue("""
                {"jsonrpc":"2.0","method":"eth_subscription","params":{"subscription":"0x1","result":{
                  "address":"0x123","blockHash":"0xabc","blockNumber":"0x10","data":"0x1234",
                  "logIndex":"0x2","transactionHash":"0xdef","transactionIndex":"0x0",
                  "topics":["0xcustom"]}}}
                """, LogNotification.class);

        try {
            listener.handleNotification(notification);
        } finally {
            listener.stop();
        }

        ArgumentCaptor<org.web3j.protocol.core.methods.response.Log> entry =
                ArgumentCaptor.forClass(org.web3j.protocol.core.methods.response.Log.class);
        verify(dispatcher).dispatch(entry.capture(), eq(EventSource.WEBSOCKET));
        assertEquals(List.of("0xcustom"), entry.getValue().getTopics());
        assertEquals("0x1234", entry.getValue().getData());
        assertEquals("0x123", entry.getValue().getAddress());
        verify(checkpoint).advance(15L);
    }

    @Test
    void pollingStartsFromCurrentHeadWhenThereIsNoCheckpointOrStartBlock() {
        EthereumProperties properties = new EthereumProperties();
        properties.setRpcUrl("https://ethereum.example");
        properties.setContractAddresses("0x123");

        CatchUpService catchUpService = mock(CatchUpService.class);
        SyncCheckpointService checkpointService = mock(SyncCheckpointService.class);
        EthLogFetcher logFetcher = mock(EthLogFetcher.class);
        when(checkpointService.getLastProcessedBlock()).thenReturn(Optional.empty());
        when(logFetcher.fetchLatestBlockNumber()).thenReturn(100L);

        ContractEventListenerService listener = new ContractEventListenerService(
                properties,
                mock(LogEventDispatcher.class),
                catchUpService,
                checkpointService,
                logFetcher);

        try {
            listener.pollLiveEvents();
        } finally {
            listener.stop();
        }

        verify(checkpointService).advance(100L);
        verify(catchUpService).catchUpToLatest(List.of("0x123"), null, EventSource.LIVE_POLL);
    }

    @Test
    void pollingResumesFromCheckpointWithoutResettingBaseline() {
        EthereumProperties properties = new EthereumProperties();
        properties.setRpcUrl("https://ethereum.example");
        properties.setContractAddresses("0x123");
        properties.setStartBlock(10L);

        CatchUpService catchUpService = mock(CatchUpService.class);
        SyncCheckpointService checkpointService = mock(SyncCheckpointService.class);
        EthLogFetcher logFetcher = mock(EthLogFetcher.class);
        when(checkpointService.getLastProcessedBlock()).thenReturn(Optional.of(99L));

        ContractEventListenerService listener = new ContractEventListenerService(
                properties,
                mock(LogEventDispatcher.class),
                catchUpService,
                checkpointService,
                logFetcher);

        try {
            listener.pollLiveEvents();
        } finally {
            listener.stop();
        }

        verify(logFetcher, never()).fetchLatestBlockNumber();
        verify(checkpointService, never()).advance(anyLong());
        verify(catchUpService).catchUpToLatest(List.of("0x123"), 10L, EventSource.LIVE_POLL);
    }
}
