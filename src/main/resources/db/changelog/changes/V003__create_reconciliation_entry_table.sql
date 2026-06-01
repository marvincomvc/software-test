--liquibase formatted sql

--changeset settlement:3
CREATE TABLE reconciliation_entry
(
    id               UUID PRIMARY KEY,
    run_id           UUID           NOT NULL REFERENCES reconciliation_run (id),
    transaction_id   VARCHAR(255)   NOT NULL,
    category         VARCHAR(50)    NOT NULL,
    processor_amount NUMERIC(19, 2),
    internal_amount  NUMERIC(19, 2),
    difference       NUMERIC(19, 2),
    processor_status VARCHAR(50)
);

CREATE INDEX idx_reconciliation_entry_run_id ON reconciliation_entry (run_id);
CREATE INDEX idx_reconciliation_entry_transaction_id ON reconciliation_entry (transaction_id);
CREATE INDEX idx_reconciliation_entry_category ON reconciliation_entry (category);
