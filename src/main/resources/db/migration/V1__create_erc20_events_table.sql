CREATE TABLE erc20_events (
    id                BIGSERIAL PRIMARY KEY,
    event_type        VARCHAR(20)     NOT NULL,
    contract_address  VARCHAR(42)     NOT NULL,
    from_address      VARCHAR(42)     NOT NULL,
    to_address        VARCHAR(42)     NOT NULL,
    value             NUMERIC(78, 0)  NOT NULL,
    block_number      BIGINT          NOT NULL,
    block_hash        VARCHAR(66)     NOT NULL,
    transaction_hash  VARCHAR(66)     NOT NULL,
    log_index         INTEGER         NOT NULL,
    removed           BOOLEAN         NOT NULL DEFAULT FALSE,
    created_at        TIMESTAMPTZ     NOT NULL DEFAULT now(),

    CONSTRAINT uq_erc20_events_tx_log UNIQUE (transaction_hash, log_index)
);

CREATE INDEX idx_erc20_events_block_number ON erc20_events (block_number);
CREATE INDEX idx_erc20_events_contract_address ON erc20_events (contract_address);
CREATE INDEX idx_erc20_events_event_type ON erc20_events (event_type);
CREATE INDEX idx_erc20_events_from_address ON erc20_events (from_address);
CREATE INDEX idx_erc20_events_to_address ON erc20_events (to_address);
