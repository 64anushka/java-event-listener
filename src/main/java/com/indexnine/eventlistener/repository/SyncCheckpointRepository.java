package com.indexnine.eventlistener.repository;

import com.indexnine.eventlistener.model.SyncCheckpoint;
import org.springframework.data.jpa.repository.JpaRepository;

public interface SyncCheckpointRepository extends JpaRepository<SyncCheckpoint, String> {
}
