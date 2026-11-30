package com.indexnine.eventlistener.handler.erc20;

import com.indexnine.eventlistener.model.Erc20Event;
import com.indexnine.eventlistener.repository.Erc20EventRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.retry.annotation.Backoff;
import org.springframework.retry.annotation.Retryable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Persists decoded ERC-20 events idempotently. A unique constraint on
 * (transaction_hash, log_index) is the source of truth for de-duplication;
 * the existence pre-check just avoids unnecessary constraint-violation churn
 * under normal operation.
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class Erc20EventPersistenceService {

    private final Erc20EventRepository repository;

    /**
     * @return true if a new row was saved, false if the event already existed.
     */
    @Retryable(
            retryFor = {org.springframework.dao.TransientDataAccessException.class,
                    org.springframework.dao.QueryTimeoutException.class},
            maxAttempts = 5,
            backoff = @Backoff(delay = 500, multiplier = 2.0, maxDelay = 10000)
    )
    @Transactional
    public boolean saveIfAbsent(Erc20Event event) {
        if (repository.existsByTransactionHashAndLogIndex(event.getTransactionHash(), event.getLogIndex())) {
            return false;
        }
        try {
            repository.save(event);
            return true;
        } catch (DataIntegrityViolationException duplicate) {
            log.debug("Event {}#{} already stored (race on insert), skipping",
                    event.getTransactionHash(), event.getLogIndex());
            return false;
        }
    }
}
