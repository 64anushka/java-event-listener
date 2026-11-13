package com.indexnine.eventlistener.web3;

import com.indexnine.eventlistener.model.Erc20Event;
import com.indexnine.eventlistener.model.EventType;
import org.junit.jupiter.api.Test;
import org.web3j.protocol.core.methods.response.Log;

import java.math.BigInteger;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class Erc20EventDecoderTest {

    private final Erc20EventDecoder decoder = new Erc20EventDecoder();

    private static final String FROM = "0x1234567890123456789012345678901234567890";
    private static final String TO = "0xabcdefabcdefabcdefabcdefabcdefabcdefabcd";
    private static final String CONTRACT = "0x00000000219ab540356cbb839cbe05303d7705fa";

    private Log buildLog(String topic0, BigInteger value) {
        Log log = new Log();
        log.setAddress(CONTRACT);
        log.setTopics(List.of(
                topic0,
                "0x" + "0".repeat(24) + FROM.substring(2),
                "0x" + "0".repeat(24) + TO.substring(2)
        ));
        log.setData("0x" + String.format("%064x", value));
        log.setBlockNumber("0x10");
        log.setLogIndex("0x1");
        log.setTransactionIndex("0x0");
        log.setTransactionHash("0x" + "a".repeat(64));
        log.setBlockHash("0x" + "b".repeat(64));
        log.setRemoved(false);
        return log;
    }

    @Test
    void decodesTransferEvent() {
        BigInteger value = BigInteger.valueOf(123456789L);
        Log log = buildLog(Erc20Events.TRANSFER_TOPIC, value);

        Optional<Erc20Event> decoded = decoder.decode(log);

        assertTrue(decoded.isPresent());
        Erc20Event event = decoded.get();
        assertEquals(EventType.TRANSFER, event.getEventType());
        assertEquals(FROM.toLowerCase(), event.getFromAddress().toLowerCase());
        assertEquals(TO.toLowerCase(), event.getToAddress().toLowerCase());
        assertEquals(value, event.getValue());
        assertEquals(16L, event.getBlockNumber());
        assertEquals(1, event.getLogIndex());
        assertFalse(event.isRemoved());
    }

    @Test
    void decodesApprovalEvent() {
        BigInteger value = BigInteger.valueOf(42L);
        Log log = buildLog(Erc20Events.APPROVAL_TOPIC, value);

        Optional<Erc20Event> decoded = decoder.decode(log);

        assertTrue(decoded.isPresent());
        assertEquals(EventType.APPROVAL, decoded.get().getEventType());
        assertEquals(value, decoded.get().getValue());
    }

    @Test
    void ignoresUnknownEventTopic() {
        Log log = buildLog("0x" + "9".repeat(64), BigInteger.TEN);

        Optional<Erc20Event> decoded = decoder.decode(log);

        assertTrue(decoded.isEmpty());
    }
}
