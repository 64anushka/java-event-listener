CREATE TABLE sync_checkpoint (
    sync_key              VARCHAR(100) PRIMARY KEY,
    last_processed_block  BIGINT      NOT NULL,
    updated_at            TIMESTAMPTZ NOT NULL DEFAULT now()
);
