package example.consumer;

import com.indexnine.eventlistener.dto.BackfillRequest;
import com.indexnine.eventlistener.EventListenerApplication;
import com.indexnine.eventlistener.contracts.ERC20;
import com.indexnine.eventlistener.handler.erc20.Erc20LogEventHandler;
import com.indexnine.eventlistener.handler.LogEventHandler;
import com.indexnine.eventlistener.model.EventSource;
import com.indexnine.eventlistener.repository.Erc20EventRepository;
import com.indexnine.eventlistener.service.CatchUpService;
import com.indexnine.eventlistener.service.EthLogFetcher;
import com.indexnine.eventlistener.service.EventBackfillService;
import com.indexnine.eventlistener.service.LogEventDispatcher;
import com.indexnine.eventlistener.service.SyncCheckpointService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.SpringBootConfiguration;
import org.springframework.boot.autoconfigure.EnableAutoConfiguration;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.context.annotation.Bean;
import org.web3j.protocol.core.methods.request.EthFilter;
import org.web3j.protocol.core.methods.response.EthLog;
import org.web3j.protocol.core.methods.response.Log;
import org.web3j.abi.EventEncoder;

import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;

@SpringBootTest(classes = HandlerDependencyIntegrationTest.ConsumerApplication.class,
        webEnvironment = SpringBootTest.WebEnvironment.NONE,
        properties = {
                "spring.datasource.url=jdbc:h2:mem:consumer;DB_CLOSE_DELAY=-1;NON_KEYWORDS=VALUE",
                "spring.datasource.driver-class-name=org.h2.Driver",
                "spring.jpa.hibernate.ddl-auto=create-drop",
                "spring.jpa.properties.hibernate.hbm2ddl.halt_on_error=true",
                "spring.flyway.enabled=false",
                "ethereum.listener.enabled=false",
                "ethereum.rpc-url=http://localhost:1",
                "ethereum.contract-addresses=0x123"
        })
class HandlerDependencyIntegrationTest {

    @Test
    void standaloneApplicationRegistersEachListenerBeanOnlyOnce() {
        new ApplicationContextRunner()
                .withUserConfiguration(EventListenerApplication.class)
                .withPropertyValues(
                        "spring.datasource.url=jdbc:h2:mem:standalone;NON_KEYWORDS=VALUE",
                        "spring.jpa.hibernate.ddl-auto=create-drop",
                        "spring.jpa.properties.hibernate.hbm2ddl.halt_on_error=true",
                        "spring.flyway.enabled=false",
                        "ethereum.listener.enabled=false",
                        "ethereum.rpc-url=http://localhost:1")
                .run(context -> {
                    org.assertj.core.api.Assertions.assertThat(context)
                            .hasSingleBean(LogEventDispatcher.class)
                            .hasSingleBean(Erc20LogEventHandler.class)
                            .hasSingleBean(com.indexnine.eventlistener.service.ContractEventListenerService.class);
                });
    }

    @SpringBootConfiguration
    @EnableAutoConfiguration
    static class ConsumerApplication {
        @Bean
        CustomHandler customHandler() {
            return new CustomHandler();
        }
    }

    static class CustomHandler implements LogEventHandler {
        final List<EventSource> received = new CopyOnWriteArrayList<>();

        @Override
        public boolean supports(Log log) {
            return log.getTopics().equals(List.of("0xcustom"));
        }

        @Override
        public HandlingResult handle(Log log, EventSource source) {
            received.add(source);
            return HandlingResult.HANDLED;
        }
    }

    @Autowired private CustomHandler handler;
    @Autowired private LogEventDispatcher dispatcher;
    @Autowired private Erc20LogEventHandler erc20Handler;
    @Autowired private EventBackfillService backfill;
    @Autowired private CatchUpService catchUp;
    @Autowired private SyncCheckpointService checkpoint;
    @Autowired private ConsumerRecordRepository consumerRepository;
    @Autowired private Erc20EventRepository erc20Repository;
    @MockBean private EthLogFetcher fetcher;

    @Test
    void autoConfiguresLibraryAndConsumerHandlerWithoutLibraryComponentScanning() {
        assertNotNull(erc20Handler);
        assertEquals(0, consumerRepository.count());
        Log log = new Log();
        log.setAddress("0x123");
        log.setTopics(List.of("0xcustom"));
        EthLog.LogObject rpcLog = new EthLog.LogObject();
        rpcLog.setAddress(log.getAddress());
        rpcLog.setTopics(log.getTopics());
        when(fetcher.fetchLogs(any(EthFilter.class))).thenReturn(List.of(rpcLog));
        when(fetcher.fetchLatestBlockNumber()).thenReturn(20L);

        assertEquals(1, dispatcher.dispatch(log, EventSource.WEBSOCKET).eventsHandled());
        BackfillRequest request = new BackfillRequest();
        request.setFromBlock(10L);
        request.setToBlock(20L);
        assertEquals(1, backfill.backfill(request).getEventsSaved());
        assertEquals(20L, catchUp.catchUpFrom(List.of("0x123"), 10L, EventSource.STARTUP_SYNC).orElseThrow());
        assertEquals(20L, checkpoint.getLastProcessedBlock().orElseThrow());
        catchUp.catchUpFrom(List.of("0x123"), 20L, EventSource.LIVE_POLL);

        assertEquals(List.of(EventSource.WEBSOCKET, EventSource.BACKFILL,
                        EventSource.STARTUP_SYNC, EventSource.LIVE_POLL),
                handler.received);

        Log transfer = new Log();
        transfer.setAddress("0x" + "1".repeat(40));
        transfer.setTopics(List.of(EventEncoder.encode(ERC20.TRANSFER_EVENT),
                "0x" + "0".repeat(64), "0x" + "0".repeat(64)));
        transfer.setData("0x" + "0".repeat(63) + "a");
        transfer.setBlockNumber("0x10");
        transfer.setBlockHash("0x" + "b".repeat(64));
        transfer.setTransactionHash("0x" + "c".repeat(64));
        transfer.setLogIndex("0x1");
        assertEquals(1, dispatcher.dispatch(transfer, EventSource.BACKFILL).eventsHandled());
        assertEquals(1, dispatcher.dispatch(transfer, EventSource.BACKFILL).eventsAlreadyHandled());
        assertEquals(1, erc20Repository.count());
        assertEquals(EventSource.BACKFILL, erc20Repository.findAll().get(0).getSource());
    }
}
