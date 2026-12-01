package com.indexnine.eventlistener.service;

import com.indexnine.eventlistener.handler.LogEventHandler;
import com.indexnine.eventlistener.model.EventSource;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.web3j.protocol.core.methods.response.Log;

import java.util.List;
import java.util.Objects;

@Service
@RequiredArgsConstructor
@Slf4j
public class LogEventDispatcher {

    private final List<LogEventHandler> handlers;

    public record Result(long eventsHandled, long eventsAlreadyHandled) {
        public boolean unhandled() {
            return eventsHandled == 0 && eventsAlreadyHandled == 0;
        }
    }

    public Result dispatch(Log entry, EventSource source) {
        long handled = 0;
        long alreadyHandled = 0;
        for (LogEventHandler handler : handlers) {
            if (handler.supports(entry)) {
                var result = Objects.requireNonNull(handler.handle(entry, source),
                        "LogEventHandler must return a HandlingResult");
                switch (result) {
                    case HANDLED -> handled++;
                    case ALREADY_HANDLED -> alreadyHandled++;
                }
            }
        }
        if (handled == 0 && alreadyHandled == 0) {
            log.debug("No handler for log {}#{} from {}",
                    entry.getTransactionHash(), entry.getLogIndex(), entry.getAddress());
        }
        return new Result(handled, alreadyHandled);
    }
}
