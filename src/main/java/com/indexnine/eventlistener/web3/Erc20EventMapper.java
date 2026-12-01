package com.indexnine.eventlistener.web3;

import com.indexnine.eventlistener.contracts.ERC20;
import com.indexnine.eventlistener.model.Erc20Event;
import org.springframework.stereotype.Component;
import org.web3j.abi.EventEncoder;
import org.web3j.abi.datatypes.Event;
import org.web3j.protocol.core.methods.response.Log;

import java.math.BigInteger;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.function.Function;
import java.util.stream.Collectors;
import java.util.stream.Stream;

/**
 * Maps the generated ERC-20 wrapper's typed event responses to persisted rows.
 */
@Component
public class Erc20EventMapper {

    private record Parameters(String from, String to, BigInteger value) {
    }

    private record EventMapping(Event definition, Function<Log, Parameters> parameters) {
    }

    private static final Map<String, EventMapping> EVENTS_BY_TOPIC = Stream.of(
                    new EventMapping(ERC20.TRANSFER_EVENT, log -> {
                        var event = ERC20.getTransferEventFromLog(log);
                        return new Parameters(event.from, event.to, event.value);
                    }),
                    new EventMapping(ERC20.APPROVAL_EVENT, log -> {
                        var event = ERC20.getApprovalEventFromLog(log);
                        return new Parameters(event.owner, event.spender, event.value);
                    }))
            .collect(Collectors.toUnmodifiableMap(
                    mapping -> EventEncoder.encode(mapping.definition()),
                    mapping -> mapping));

    public List<String> supportedTopics() {
        return List.copyOf(EVENTS_BY_TOPIC.keySet());
    }

    public Optional<Erc20Event> map(Log log) {
        List<String> topics = log.getTopics();
        if (topics == null || topics.isEmpty() || topics.get(0) == null) {
            return Optional.empty();
        }

        EventMapping mapping = EVENTS_BY_TOPIC.get(topics.get(0));
        if (mapping == null) {
            return Optional.empty();
        }
        Event definition = mapping.definition();
        if (topics.size() != definition.getIndexedParameters().size() + 1) {
            throw new IllegalArgumentException("Invalid indexed parameters for " + definition.getName());
        }
        if (log.getData() == null || !log.getData().matches("0x[0-9a-fA-F]{64}")) {
            throw new IllegalArgumentException("Invalid uint256 event data for " + definition.getName());
        }

        Parameters parameters = mapping.parameters().apply(log);

        Erc20Event event = Erc20Event.builder()
                .eventType(definition.getName().toUpperCase(Locale.ROOT))
                .contractAddress(log.getAddress())
                .fromAddress(parameters.from())
                .toAddress(parameters.to())
                .value(parameters.value())
                .blockNumber(log.getBlockNumber() != null ? log.getBlockNumber().longValue() : null)
                .blockHash(log.getBlockHash())
                .transactionHash(log.getTransactionHash())
                .logIndex(log.getLogIndex() != null ? log.getLogIndex().intValue() : null)
                .removed(log.isRemoved())
                .build();

        return Optional.of(event);
    }
}
