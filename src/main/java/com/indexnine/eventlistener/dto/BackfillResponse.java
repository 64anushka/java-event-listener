package com.indexnine.eventlistener.dto;

import lombok.Builder;
import lombok.Value;

import java.util.List;

@Value
@Builder
public class BackfillResponse {

    long fromBlock;
    long toBlock;
    List<String> contractAddresses;
    long logsFetched;
    long eventsSaved;
    long eventsAlreadyPresent;
    long eventsSkippedUndecodable;
}
