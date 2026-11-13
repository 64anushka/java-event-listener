package com.indexnine.eventlistener.model;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.math.BigInteger;
import java.time.Instant;

@Entity
@Table(name = "erc20_events", uniqueConstraints = {
        @UniqueConstraint(name = "uq_erc20_events_tx_log", columnNames = {"transaction_hash", "log_index"})
})
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class Erc20Event {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Enumerated(EnumType.STRING)
    @Column(name = "event_type", nullable = false, length = 20)
    private EventType eventType;

    @Column(name = "contract_address", nullable = false, length = 42)
    private String contractAddress;

    /** `from` for Transfer events, `owner` for Approval events. */
    @Column(name = "from_address", nullable = false, length = 42)
    private String fromAddress;

    /** `to` for Transfer events, `spender` for Approval events. */
    @Column(name = "to_address", nullable = false, length = 42)
    private String toAddress;

    @Column(name = "value", nullable = false, precision = 78, scale = 0)
    private BigInteger value;

    @Column(name = "block_number", nullable = false)
    private Long blockNumber;

    @Column(name = "block_hash", nullable = false, length = 66)
    private String blockHash;

    @Column(name = "transaction_hash", nullable = false, length = 66)
    private String transactionHash;

    @Column(name = "log_index", nullable = false)
    private Integer logIndex;

    @Column(name = "removed", nullable = false)
    private boolean removed;

    /** How this event was discovered: live poll, startup sync, or a manual backfill call. */
    @Enumerated(EnumType.STRING)
    @Column(name = "source", nullable = false, length = 20)
    private EventSource source;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @jakarta.persistence.PrePersist
    void onCreate() {
        if (createdAt == null) {
            createdAt = Instant.now();
        }
    }
}
