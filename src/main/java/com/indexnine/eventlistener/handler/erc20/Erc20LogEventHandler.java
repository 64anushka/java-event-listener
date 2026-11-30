package com.indexnine.eventlistener.handler.erc20;

import com.indexnine.eventlistener.web3.Erc20EventMapper;
import com.indexnine.eventlistener.handler.LogEventHandler;
import com.indexnine.eventlistener.model.EventSource;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import org.web3j.protocol.core.methods.response.Log;

@Component
@RequiredArgsConstructor
public class Erc20LogEventHandler implements LogEventHandler {

    private final Erc20EventMapper eventMapper;
    private final Erc20EventPersistenceService persistenceService;

    @Override
    public boolean supports(Log log) {
        // ERC-721 shares these signatures but has an additional indexed parameter.
        return log.getTopics() != null && log.getTopics().size() == 3
                && eventMapper.supportedTopics().contains(log.getTopics().get(0));
    }

    @Override
    public HandlingResult handle(Log log, EventSource source) {
        var event = eventMapper.map(log)
                .orElseThrow(() -> new IllegalArgumentException("Unsupported ERC-20 log"));
        event.setSource(source);
        boolean saved = persistenceService.saveIfAbsent(event);
        Erc20EventLogger.logReceived(event, source, saved);
        return saved ? HandlingResult.HANDLED : HandlingResult.ALREADY_HANDLED;
    }
}
