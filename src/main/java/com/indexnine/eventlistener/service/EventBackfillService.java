package com.indexnine.eventlistener.service;

import com.indexnine.eventlistener.config.EthereumProperties;
import com.indexnine.eventlistener.dto.BackfillRequest;
import com.indexnine.eventlistener.dto.BackfillResponse;
import com.indexnine.eventlistener.exception.InvalidBlockRangeException;
import com.indexnine.eventlistener.model.EventSource;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.util.List;

/**
 * Dispatches all historical contract logs for a block range via {@code eth_getLogs}.
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class EventBackfillService {

    private final EthereumProperties properties;
    private final LogBatchProcessor batchProcessor;

    public BackfillResponse backfill(BackfillRequest request) {
        long fromBlock = request.getFromBlock();
        long toBlock = request.getToBlock();

        if (fromBlock > toBlock) {
            throw new InvalidBlockRangeException("fromBlock must be <= toBlock");
        }

        List<String> addresses = (request.getContractAddresses() != null && !request.getContractAddresses().isEmpty())
                ? request.getContractAddresses()
                : properties.contractAddressList();

        if (addresses.isEmpty()) {
            throw new InvalidBlockRangeException(
                    "No contract address provided and ethereum.contract-addresses is not configured");
        }

        long maxRange = properties.getBackfill().getMaxBlockRange();
        long logsFetched = 0;
        long saved = 0;
        long alreadyPresent = 0;
        long skippedUndecodable = 0;

        for (long chunkStart = fromBlock; chunkStart <= toBlock; chunkStart += maxRange) {
            long chunkEnd = Math.min(chunkStart + maxRange - 1, toBlock);

            log.info("Fetching logs for blocks [{}, {}] across {} contract(s)", chunkStart, chunkEnd, addresses.size());
            LogBatchProcessor.Result result =
                    batchProcessor.process(addresses, chunkStart, chunkEnd, EventSource.BACKFILL);

            logsFetched += result.logsFetched();
            saved += result.eventsSaved();
            alreadyPresent += result.eventsAlreadyPresent();
            skippedUndecodable += result.eventsSkippedUndecodable();
        }

        return BackfillResponse.builder()
                .fromBlock(fromBlock)
                .toBlock(toBlock)
                .contractAddresses(addresses)
                .logsFetched(logsFetched)
                .eventsSaved(saved)
                .eventsAlreadyPresent(alreadyPresent)
                .eventsSkippedUndecodable(skippedUndecodable)
                .build();
    }
}
