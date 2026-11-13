-- Existing rows predate source tracking; BACKFILL is the closest honest label
-- since they were captured via a batch eth_getLogs call, not live polling.
ALTER TABLE erc20_events
    ADD COLUMN source VARCHAR(20) NOT NULL DEFAULT 'BACKFILL';

ALTER TABLE erc20_events
    ALTER COLUMN source DROP DEFAULT;

CREATE INDEX idx_erc20_events_source ON erc20_events (source);
