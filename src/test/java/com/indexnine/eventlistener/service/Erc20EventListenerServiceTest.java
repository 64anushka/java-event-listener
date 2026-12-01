package com.indexnine.eventlistener.service;

import com.indexnine.eventlistener.config.EthereumProperties;
import com.indexnine.eventlistener.model.EventSource;
import com.indexnine.eventlistener.web3.Erc20EventMapper;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Optional;

import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class Erc20EventListenerServiceTest {

    @Test
    void pollingStartsFromCurrentHeadWhenThereIsNoCheckpointOrStartBlock() {
        EthereumProperties properties = new EthereumProperties();
        properties.setRpcUrl("https://ethereum.example");
        properties.setContractAddresses("0x123");

        Erc20CatchUpService catchUpService = mock(Erc20CatchUpService.class);
        SyncCheckpointService checkpointService = mock(SyncCheckpointService.class);
        EthLogFetcher logFetcher = mock(EthLogFetcher.class);
        when(checkpointService.getLastProcessedBlock()).thenReturn(Optional.empty());
        when(logFetcher.fetchLatestBlockNumber()).thenReturn(100L);

        Erc20EventListenerService listener = new Erc20EventListenerService(
                properties,
                mock(Erc20EventMapper.class),
                mock(Erc20EventPersistenceService.class),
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

        Erc20CatchUpService catchUpService = mock(Erc20CatchUpService.class);
        SyncCheckpointService checkpointService = mock(SyncCheckpointService.class);
        EthLogFetcher logFetcher = mock(EthLogFetcher.class);
        when(checkpointService.getLastProcessedBlock()).thenReturn(Optional.of(99L));

        Erc20EventListenerService listener = new Erc20EventListenerService(
                properties,
                mock(Erc20EventMapper.class),
                mock(Erc20EventPersistenceService.class),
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
