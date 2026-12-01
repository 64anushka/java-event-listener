package com.indexnine.eventlistener.web3;

import com.indexnine.eventlistener.contracts.ERC20;
import com.indexnine.eventlistener.model.Erc20Event;
import org.junit.jupiter.api.Test;
import org.web3j.abi.EventEncoder;
import org.web3j.protocol.core.methods.response.Log;

import java.math.BigInteger;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class Erc20EventMapperTest {

    private final Erc20EventMapper mapper = new Erc20EventMapper();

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
        Log log = buildLog(EventEncoder.encode(ERC20.TRANSFER_EVENT), value);

        Optional<Erc20Event> decoded = mapper.map(log);

        assertTrue(decoded.isPresent());
        Erc20Event event = decoded.get();
        assertEquals("TRANSFER", event.getEventType());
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
        Log log = buildLog(EventEncoder.encode(ERC20.APPROVAL_EVENT), value);

        Optional<Erc20Event> decoded = mapper.map(log);

        assertTrue(decoded.isPresent());
        assertEquals("APPROVAL", decoded.get().getEventType());
        assertEquals(FROM, decoded.get().getFromAddress());
        assertEquals(TO, decoded.get().getToAddress());
        assertEquals(value, decoded.get().getValue());
    }

    @Test
    void ignoresUnknownEventTopic() {
        Log log = buildLog("0x" + "9".repeat(64), BigInteger.TEN);

        Optional<Erc20Event> decoded = mapper.map(log);

        assertTrue(decoded.isEmpty());
    }

    @Test
    void exposesTopicsFromGeneratedAbiDefinitions() {
        assertEquals(2, mapper.supportedTopics().size());
        assertTrue(mapper.supportedTopics().contains(EventEncoder.encode(ERC20.TRANSFER_EVENT)));
        assertTrue(mapper.supportedTopics().contains(EventEncoder.encode(ERC20.APPROVAL_EVENT)));
        assertEquals("0xddf252ad1be2c89b69c2b068fc378daa952ba7f163c4a11628f55a4df523b3ef",
                EventEncoder.encode(ERC20.TRANSFER_EVENT));
        assertEquals("0x8c5be1e5ebec7d5bd14f71427d1e84f3dd0314c0f7b2291e5b200ac8c7c3b925",
                EventEncoder.encode(ERC20.APPROVAL_EVENT));
    }

    @Test
    void rejectsMissingValueInsteadOfPersistingZero() {
        Log log = buildLog(EventEncoder.encode(ERC20.TRANSFER_EVENT), BigInteger.TEN);
        log.setData("0x");

        assertThrows(IllegalArgumentException.class, () -> mapper.map(log));
    }

    @Test
    void rejectsMissingIndexedParameter() {
        Log log = buildLog(EventEncoder.encode(ERC20.APPROVAL_EVENT), BigInteger.TEN);
        log.setTopics(log.getTopics().subList(0, 2));

        assertThrows(IllegalArgumentException.class, () -> mapper.map(log));
    }

    @Test
    void decodesZeroValueAndPreservesRemovedFlag() {
        Log log = buildLog(EventEncoder.encode(ERC20.TRANSFER_EVENT), BigInteger.ZERO);
        log.setRemoved(true);

        Erc20Event event = mapper.map(log).orElseThrow();

        assertEquals(BigInteger.ZERO, event.getValue());
        assertTrue(event.isRemoved());
        assertEquals(log.getTransactionHash(), event.getTransactionHash());
        assertEquals(log.getBlockHash(), event.getBlockHash());
    }

    @Test
    void decodesFullUint256Range() {
        BigInteger maximum = BigInteger.ONE.shiftLeft(256).subtract(BigInteger.ONE);
        Log log = buildLog(EventEncoder.encode(ERC20.APPROVAL_EVENT), maximum);

        assertEquals(maximum, mapper.map(log).orElseThrow().getValue());
    }

    @Test
    void ignoresLogsWithoutTopics() {
        Log log = new Log();
        assertTrue(mapper.map(log).isEmpty());

        log.setTopics(List.of());
        assertTrue(mapper.map(log).isEmpty());
    }
}
