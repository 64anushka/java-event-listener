package com.indexnine.eventlistener.handler.erc20;

import com.indexnine.eventlistener.contracts.ERC20;
import com.indexnine.eventlistener.model.Erc20Event;
import com.indexnine.eventlistener.web3.Erc20EventMapper;
import com.indexnine.eventlistener.model.EventSource;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.web3j.abi.EventEncoder;
import org.web3j.protocol.core.methods.response.Log;

import java.math.BigInteger;
import java.util.List;

import static com.indexnine.eventlistener.handler.LogEventHandler.HandlingResult.ALREADY_HANDLED;
import static com.indexnine.eventlistener.handler.LogEventHandler.HandlingResult.HANDLED;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

class Erc20LogEventHandlerTest {

    private final Erc20EventPersistenceService persistence = mock(Erc20EventPersistenceService.class);
    private final Erc20LogEventHandler handler = new Erc20LogEventHandler(new Erc20EventMapper(), persistence);

    @Test
    void decodesPersistsAndReportsDuplicatesWithTheOriginalSource() {
        Log log = transfer();
        when(persistence.saveIfAbsent(any())).thenReturn(true, false);

        assertTrue(handler.supports(log));
        assertEquals(HANDLED, handler.handle(log, EventSource.STARTUP_SYNC));
        assertEquals(ALREADY_HANDLED, handler.handle(log, EventSource.STARTUP_SYNC));

        ArgumentCaptor<Erc20Event> event = ArgumentCaptor.forClass(Erc20Event.class);
        verify(persistence, times(2)).saveIfAbsent(event.capture());
        assertEquals("TRANSFER", event.getValue().getEventType());
        assertEquals(BigInteger.TEN, event.getValue().getValue());
        assertEquals(EventSource.STARTUP_SYNC, event.getValue().getSource());
    }

    @Test
    void ignoresUnknownAnonymousAndErc721Logs() {
        assertFalse(handler.supports(new Log()));
        Log unknown = transfer();
        unknown.setTopics(List.of("0xunknown"));
        assertFalse(handler.supports(unknown));
        Log nft = transfer();
        nft.setTopics(List.of(nft.getTopics().get(0), "0x1", "0x2", "0x3"));
        assertFalse(handler.supports(nft));
        verifyNoInteractions(persistence);
    }

    @Test
    void propagatesMalformedKnownEventsWithoutPersistingThem() {
        Log malformed = transfer();
        malformed.setData("0x");
        assertThrows(IllegalArgumentException.class,
                () -> handler.handle(malformed, EventSource.BACKFILL));
        verifyNoInteractions(persistence);
    }

    private Log transfer() {
        Log log = new Log();
        log.setTopics(List.of(EventEncoder.encode(ERC20.TRANSFER_EVENT),
                "0x" + "0".repeat(64), "0x" + "0".repeat(64)));
        log.setData("0x" + String.format("%064x", BigInteger.TEN));
        return log;
    }
}
