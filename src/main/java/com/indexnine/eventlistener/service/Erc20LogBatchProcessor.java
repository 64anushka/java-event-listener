package com.indexnine.eventlistener.service;

import com.indexnine.eventlistener.model.Erc20Event;
import com.indexnine.eventlistener.model.EventSource;
import com.indexnine.eventlistener.web3.Erc20EventDecoder;
import com.indexnine.eventlistener.web3.Erc20Events;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.web3j.protocol.core.DefaultBlockParameter;
import org.web3j.protocol.core.methods.request.EthFilter;
import org.web3j.protocol.core.methods.response.EthLog;
import org.web3j.protocol.core.methods.response.Log;

import java.math.BigInteger;
import java.util.List;
import java.util.Optional;

/**
 * Fetches logs for a single block range via {@code eth_getLogs}, decodes the
 * ERC-20 Transfer/Approval entries and persists the ones not already stored.
 * Shared by the on-demand backfill API, the startup historical sync, and live
 * polling — the {@link EventSource} argument records which of those a given
 * call came from, since that's the only thing distinguishing them (all three
 * fetch over plain RPC; there's no WebSocket path anymore).
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class Erc20LogBatchProcessor {

    private final EthLogFetcher logFetcher;
    private final Erc20EventDecoder decoder;
    private final Erc20EventPersistenceService persistenceService;

    public record Result(long logsFetched, long eventsSaved, long eventsAlreadyPresent, long eventsSkippedUndecodable) {
    }

    public Result process(List<String> addresses, long fromBlock, long toBlock, EventSource source) {
        EthFilter filter = new EthFilter(
                DefaultBlockParameter.valueOf(BigInteger.valueOf(fromBlock)),
                DefaultBlockParameter.valueOf(BigInteger.valueOf(toBlock)),
                addresses);
        filter.addOptionalTopics(Erc20Events.TRANSFER_TOPIC, Erc20Events.APPROVAL_TOPIC);

        List<EthLog.LogResult> results = logFetcher.fetchLogs(filter);

        long saved = 0;
        long alreadyPresent = 0;
        long skipped = 0;

        for (EthLog.LogResult<?> result : results) {
            Object value = result.get();
            if (!(value instanceof Log logEntry)) {
                skipped++;
                continue;
            }
            Optional<Erc20Event> decoded = decoder.decode(logEntry);
            if (decoded.isEmpty()) {
                skipped++;
                continue;
            }

            Erc20Event event = decoded.get();
            event.setSource(source);

            boolean isNew = persistenceService.saveIfAbsent(event);
            if (isNew) {
                saved++;
            } else {
                alreadyPresent++;
            }
            Erc20EventLogger.logReceived(event, source, isNew);
        }

        return new Result(results.size(), saved, alreadyPresent, skipped);
    }
}
