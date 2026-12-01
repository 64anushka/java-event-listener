package com.indexnine.eventlistener.service;

import com.indexnine.eventlistener.model.EventSource;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.web3j.protocol.core.DefaultBlockParameter;
import org.web3j.protocol.core.methods.request.EthFilter;
import org.web3j.protocol.core.methods.response.EthLog;
import org.web3j.protocol.core.methods.response.Log;

import java.math.BigInteger;
import java.util.List;

/**
 * Fetches all contract logs for a block range and dispatches them to handlers.
 * Shared by the on-demand backfill API, the startup historical sync, and live
 * polling. The {@link EventSource} argument records which path discovered
 * the events; WebSocket notifications use the same dispatcher.
 */
@Service
@RequiredArgsConstructor
public class LogBatchProcessor {

    private final EthLogFetcher logFetcher;
    private final LogEventDispatcher dispatcher;

    public record Result(long logsFetched, long eventsSaved, long eventsAlreadyPresent, long eventsSkippedUndecodable) {
    }

    public Result process(List<String> addresses, long fromBlock, long toBlock, EventSource source) {
        EthFilter filter = new EthFilter(
                DefaultBlockParameter.valueOf(BigInteger.valueOf(fromBlock)),
                DefaultBlockParameter.valueOf(BigInteger.valueOf(toBlock)),
                addresses);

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
            LogEventDispatcher.Result dispatched = dispatcher.dispatch(logEntry, source);
            if (dispatched.unhandled()) {
                skipped++;
            }
            saved += dispatched.eventsHandled();
            alreadyPresent += dispatched.eventsAlreadyHandled();
        }

        return new Result(results.size(), saved, alreadyPresent, skipped);
    }
}
