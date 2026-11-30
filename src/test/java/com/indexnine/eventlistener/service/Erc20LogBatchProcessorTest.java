package com.indexnine.eventlistener.service;

import com.indexnine.eventlistener.model.EventSource;
import com.indexnine.eventlistener.web3.Erc20EventMapper;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.web3j.protocol.ObjectMapperFactory;
import org.web3j.protocol.core.methods.request.EthFilter;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class Erc20LogBatchProcessorTest {

    @Test
    void filtersRpcLogsUsingTheMappersAbiEventTopics() {
        EthLogFetcher fetcher = mock(EthLogFetcher.class);
        Erc20EventMapper eventMapper = new Erc20EventMapper();
        Erc20LogBatchProcessor processor = new Erc20LogBatchProcessor(
                fetcher, eventMapper, mock(Erc20EventPersistenceService.class));
        when(fetcher.fetchLogs(any(EthFilter.class))).thenReturn(List.of());

        Erc20LogBatchProcessor.Result result = processor.process(
                List.of("0x123"), 10L, 20L, EventSource.LIVE_POLL);

        ArgumentCaptor<EthFilter> filter = ArgumentCaptor.forClass(EthFilter.class);
        verify(fetcher).fetchLogs(filter.capture());
        assertEquals(1, filter.getValue().getTopics().size());
        var mapper = ObjectMapperFactory.getObjectMapper();
        assertEquals(mapper.valueToTree(List.of(eventMapper.supportedTopics())),
                mapper.valueToTree(filter.getValue()).get("topics"));
        assertEquals(0, result.logsFetched());
    }
}
