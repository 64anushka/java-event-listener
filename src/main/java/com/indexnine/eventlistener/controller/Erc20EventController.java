package com.indexnine.eventlistener.controller;

import com.indexnine.eventlistener.dto.BackfillRequest;
import com.indexnine.eventlistener.dto.BackfillResponse;
import com.indexnine.eventlistener.dto.EventResponse;
import com.indexnine.eventlistener.dto.PageResponse;
import com.indexnine.eventlistener.model.EventSource;
import com.indexnine.eventlistener.model.EventType;
import com.indexnine.eventlistener.service.Erc20EventBackfillService;
import com.indexnine.eventlistener.service.Erc20EventQueryService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/events")
@RequiredArgsConstructor
public class Erc20EventController {

    private final Erc20EventQueryService queryService;
    private final Erc20EventBackfillService backfillService;

    @GetMapping
    public PageResponse<EventResponse> listEvents(
            @RequestParam(required = false) EventType eventType,
            @RequestParam(required = false) EventSource source,
            @RequestParam(required = false) String contractAddress,
            @RequestParam(required = false) String fromAddress,
            @RequestParam(required = false) String toAddress,
            @RequestParam(required = false) Long fromBlock,
            @RequestParam(required = false) Long toBlock,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {

        int pageSize = Math.min(Math.max(size, 1), 200);
        PageRequest pageRequest = PageRequest.of(Math.max(page, 0), pageSize,
                Sort.by(Sort.Direction.DESC, "blockNumber").and(Sort.by(Sort.Direction.DESC, "logIndex")));

        Page<com.indexnine.eventlistener.model.Erc20Event> result = queryService.search(
                eventType, source, contractAddress, fromAddress, toAddress, fromBlock, toBlock, pageRequest);

        return PageResponse.of(result, EventResponse::from);
    }

    @PostMapping("/backfill")
    public ResponseEntity<BackfillResponse> backfill(@Valid @RequestBody BackfillRequest request) {
        return ResponseEntity.ok(backfillService.backfill(request));
    }
}
