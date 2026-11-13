package com.indexnine.eventlistener.web3;

import com.indexnine.eventlistener.model.Erc20Event;
import com.indexnine.eventlistener.model.EventType;
import org.springframework.stereotype.Component;
import org.web3j.abi.FunctionReturnDecoder;
import org.web3j.abi.datatypes.Address;
import org.web3j.abi.datatypes.generated.Uint256;
import org.web3j.protocol.core.methods.response.Log;

import java.math.BigInteger;
import java.util.List;
import java.util.Optional;

/**
 * Decodes raw {@link Log} entries from {@code eth_getLogs} into
 * {@link Erc20Event} rows, for the standard ERC-20 {@code Transfer} and
 * {@code Approval} events.
 */
@Component
public class Erc20EventDecoder {

    public Optional<Erc20Event> decode(Log log) {
        List<String> topics = log.getTopics();
        if (topics == null || topics.isEmpty()) {
            return Optional.empty();
        }

        EventType eventType = resolveEventType(topics.get(0));
        if (eventType == null || topics.size() < 3) {
            return Optional.empty();
        }

        String from = extractAddress(topics.get(1));
        String to = extractAddress(topics.get(2));
        BigInteger value = decodeValue(log.getData());

        Erc20Event event = Erc20Event.builder()
                .eventType(eventType)
                .contractAddress(log.getAddress())
                .fromAddress(from)
                .toAddress(to)
                .value(value)
                .blockNumber(log.getBlockNumber() != null ? log.getBlockNumber().longValue() : null)
                .blockHash(log.getBlockHash())
                .transactionHash(log.getTransactionHash())
                .logIndex(log.getLogIndex() != null ? log.getLogIndex().intValue() : null)
                .removed(log.isRemoved())
                .build();

        return Optional.of(event);
    }

    private EventType resolveEventType(String topic0) {
        if (topic0 == null) {
            return null;
        }
        if (topic0.equalsIgnoreCase(Erc20Events.TRANSFER_TOPIC)) {
            return EventType.TRANSFER;
        }
        if (topic0.equalsIgnoreCase(Erc20Events.APPROVAL_TOPIC)) {
            return EventType.APPROVAL;
        }
        return null;
    }

    private String extractAddress(String topic) {
        Address address = (Address) FunctionReturnDecoder.decodeIndexedValue(
                topic, new org.web3j.abi.TypeReference<Address>() {});
        return address.getValue();
    }

    private BigInteger decodeValue(String data) {
        if (data == null || data.equals("0x")) {
            return BigInteger.ZERO;
        }
        List<org.web3j.abi.datatypes.Type> decoded = FunctionReturnDecoder.decode(
                data, Erc20Events.TRANSFER.getNonIndexedParameters());
        if (decoded.isEmpty()) {
            return BigInteger.ZERO;
        }
        return ((Uint256) decoded.get(0)).getValue();
    }
}
