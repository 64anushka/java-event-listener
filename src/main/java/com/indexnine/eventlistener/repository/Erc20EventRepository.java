package com.indexnine.eventlistener.repository;

import com.indexnine.eventlistener.model.Erc20Event;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;

public interface Erc20EventRepository extends JpaRepository<Erc20Event, Long>,
        JpaSpecificationExecutor<Erc20Event> {

    boolean existsByTransactionHashAndLogIndex(String transactionHash, Integer logIndex);
}
