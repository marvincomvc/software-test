--liquibase formatted sql

--changeset settlement:002-create-reconciliation-run
CREATE TABLE reconciliation_run (
    id                UUID         NOT NULL PRIMARY KEY,
    file_name         VARCHAR(255) NOT NULL,
    file_sha256       VARCHAR(64)  NOT NULL,
    reference_date    DATE         NOT NULL,
    window_start      TIMESTAMPTZ  NOT NULL,
    window_end        TIMESTAMPTZ  NOT NULL,
    status            VARCHAR(16)  NOT NULL,
    created_at        TIMESTAMPTZ  NOT NULL,
    started_at        TIMESTAMPTZ,
    finished_at       TIMESTAMPTZ,
    total_rows        INTEGER      NOT NULL DEFAULT 0,
    invalid_rows      INTEGER      NOT NULL DEFAULT 0,
    duplicate_rows    INTEGER      NOT NULL DEFAULT 0,
    error_message     VARCHAR(1000)
);

CREATE INDEX idx_reconciliation_run_created_at ON reconciliation_run (created_at DESC);
--rollback DROP TABLE reconciliation_run;

--changeset settlement:002-create-reconciliation-result
CREATE TABLE reconciliation_result (
    id                  BIGSERIAL      NOT NULL PRIMARY KEY,
    run_id              UUID           NOT NULL REFERENCES reconciliation_run (id) ON DELETE CASCADE,
    transaction_id      VARCHAR(64)    NOT NULL,
    merchant_id         VARCHAR(64)    NOT NULL,
    category            VARCHAR(32)    NOT NULL,
    reason              VARCHAR(32),
    processor_amount    NUMERIC(19, 2),
    internal_amount     NUMERIC(19, 2),
    amount_difference   NUMERIC(19, 2),
    currency            VARCHAR(3),
    processor_status    VARCHAR(32),
    internal_status     VARCHAR(32),
    settled_at          TIMESTAMPTZ,
    internal_created_at TIMESTAMPTZ,
    processor_reference VARCHAR(64),
    duplicate_count     INTEGER        NOT NULL DEFAULT 0,
    duplicate_conflict  BOOLEAN        NOT NULL DEFAULT FALSE,
    CONSTRAINT uk_reconciliation_result_run_tx UNIQUE (run_id, transaction_id)
);

CREATE INDEX idx_reconciliation_result_run_category ON reconciliation_result (run_id, category);
CREATE INDEX idx_reconciliation_result_run_merchant ON reconciliation_result (run_id, merchant_id);
--rollback DROP TABLE reconciliation_result;

--changeset settlement:002-create-reconciliation-row-error
CREATE TABLE reconciliation_row_error (
    id          BIGSERIAL     NOT NULL PRIMARY KEY,
    run_id      UUID          NOT NULL REFERENCES reconciliation_run (id) ON DELETE CASCADE,
    line_number BIGINT        NOT NULL,
    raw_line    VARCHAR(2000),
    message     VARCHAR(500)  NOT NULL
);

CREATE INDEX idx_reconciliation_row_error_run ON reconciliation_row_error (run_id);
--rollback DROP TABLE reconciliation_row_error;
