package com.indexnine.eventlistener.service;

import com.indexnine.eventlistener.model.Erc20Event;
import com.indexnine.eventlistener.model.EventSource;
import com.indexnine.eventlistener.model.EventType;
import com.indexnine.eventlistener.repository.Erc20EventRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;

@Service
@RequiredArgsConstructor
public class Erc20EventQueryService {

    private final Erc20EventRepository repository;

    public org.springframework.data.domain.Page<Erc20Event> search(
            EventType eventType,
            EventSource source,
            String contractAddress,
            String fromAddress,
            String toAddress,
            Long fromBlock,
            Long toBlock,
            Pageable pageable) {

        Specification<Erc20Event> spec = Specification.where(null);

        if (eventType != null) {
            spec = spec.and((root, query, cb) -> cb.equal(root.get("eventType"), eventType));
        }
        if (source != null) {
            spec = spec.and((root, query, cb) -> cb.equal(root.get("source"), source));
        }
        if (contractAddress != null && !contractAddress.isBlank()) {
            spec = spec.and((root, query, cb) ->
                    cb.equal(cb.lower(root.get("contractAddress")), contractAddress.toLowerCase()));
        }
        if (fromAddress != null && !fromAddress.isBlank()) {
            spec = spec.and((root, query, cb) ->
                    cb.equal(cb.lower(root.get("fromAddress")), fromAddress.toLowerCase()));
        }
        if (toAddress != null && !toAddress.isBlank()) {
            spec = spec.and((root, query, cb) ->
                    cb.equal(cb.lower(root.get("toAddress")), toAddress.toLowerCase()));
        }
        if (fromBlock != null) {
            spec = spec.and((root, query, cb) -> cb.greaterThanOrEqualTo(root.get("blockNumber"), fromBlock));
        }
        if (toBlock != null) {
            spec = spec.and((root, query, cb) -> cb.lessThanOrEqualTo(root.get("blockNumber"), toBlock));
        }

        return repository.findAll(spec, pageable);
    }
}
