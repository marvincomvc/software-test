--liquibase formatted sql

--changeset settlement:5
ALTER TABLE reconciliation_entry ADD COLUMN merchant_id VARCHAR(255);

CREATE INDEX idx_reconciliation_entry_merchant_id ON reconciliation_entry (merchant_id);
