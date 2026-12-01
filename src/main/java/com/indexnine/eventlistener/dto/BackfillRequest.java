package com.indexnine.eventlistener.dto;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.PositiveOrZero;
import lombok.Getter;
import lombok.Setter;

import java.util.List;

@Getter
@Setter
public class BackfillRequest {

    @NotNull
    @PositiveOrZero
    private Long fromBlock;

    @NotNull
    @PositiveOrZero
    private Long toBlock;

    /**
     * Optional contract addresses to backfill. Defaults to the addresses
     * configured via ethereum.contract-addresses when omitted.
     */
    private List<String> contractAddresses;
}
