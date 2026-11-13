package com.indexnine.eventlistener.web3;

import org.web3j.abi.EventEncoder;
import org.web3j.abi.TypeReference;
import org.web3j.abi.datatypes.Address;
import org.web3j.abi.datatypes.Event;
import org.web3j.abi.datatypes.generated.Uint256;

import java.util.Arrays;

/**
 * Standard ERC-20 {@code Transfer} and {@code Approval} event ABI definitions
 * and their pre-computed topic0 hashes.
 */
public final class Erc20Events {

    public static final Event TRANSFER = new Event("Transfer", Arrays.asList(
            new TypeReference<Address>(true) {},
            new TypeReference<Address>(true) {},
            new TypeReference<Uint256>(false) {}
    ));

    public static final Event APPROVAL = new Event("Approval", Arrays.asList(
            new TypeReference<Address>(true) {},
            new TypeReference<Address>(true) {},
            new TypeReference<Uint256>(false) {}
    ));

    public static final String TRANSFER_TOPIC = EventEncoder.encode(TRANSFER);
    public static final String APPROVAL_TOPIC = EventEncoder.encode(APPROVAL);

    private Erc20Events() {
    }
}
