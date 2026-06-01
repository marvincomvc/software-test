--liquibase formatted sql

--changeset settlement:2
CREATE TABLE reconciliation_run
(
    id             UUID PRIMARY KEY,
    reference_date DATE        NOT NULL,
    file_name      VARCHAR(255) NOT NULL,
    status         VARCHAR(50) NOT NULL,
    started_at     TIMESTAMPTZ NOT NULL,
    finished_at    TIMESTAMPTZ,
    CONSTRAINT uq_reconciliation_run_reference_date UNIQUE (reference_date)
);

CREATE INDEX idx_reconciliation_run_reference_date ON reconciliation_run (reference_date);
CREATE INDEX idx_reconciliation_run_status ON reconciliation_run (status);
