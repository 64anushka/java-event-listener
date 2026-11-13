package com.indexnine.eventlistener.dto;

import com.indexnine.eventlistener.model.Erc20Event;
import com.indexnine.eventlistener.model.EventSource;
import com.indexnine.eventlistener.model.EventType;
import lombok.Builder;
import lombok.Value;

import java.math.BigInteger;
import java.time.Instant;

@Value
@Builder
public class EventResponse {

    Long id;
    EventType eventType;
    String contractAddress;
    String fromAddress;
    String toAddress;
    BigInteger value;
    Long blockNumber;
    String blockHash;
    String transactionHash;
    Integer logIndex;
    boolean removed;
    EventSource source;
    Instant createdAt;

    public static EventResponse from(Erc20Event event) {
        return EventResponse.builder()
                .id(event.getId())
                .eventType(event.getEventType())
                .contractAddress(event.getContractAddress())
                .fromAddress(event.getFromAddress())
                .toAddress(event.getToAddress())
                .value(event.getValue())
                .blockNumber(event.getBlockNumber())
                .blockHash(event.getBlockHash())
                .transactionHash(event.getTransactionHash())
                .logIndex(event.getLogIndex())
                .removed(event.isRemoved())
                .source(event.getSource())
                .createdAt(event.getCreatedAt())
                .build();
    }
}
