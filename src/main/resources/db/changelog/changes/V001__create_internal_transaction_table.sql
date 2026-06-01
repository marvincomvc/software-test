--liquibase formatted sql

--changeset settlement:1
CREATE TABLE internal_transaction
(
    id             UUID PRIMARY KEY,
    transaction_id VARCHAR(255)   NOT NULL UNIQUE,
    merchant_id    VARCHAR(255)   NOT NULL,
    amount         NUMERIC(19, 2) NOT NULL,
    currency       VARCHAR(3)     NOT NULL,
    created_at     TIMESTAMPTZ    NOT NULL,
    status         VARCHAR(50)    NOT NULL,
    description    TEXT,
    CONSTRAINT chk_internal_transaction_amount CHECK (amount > 0)
);

CREATE INDEX idx_internal_transaction_transaction_id ON internal_transaction (transaction_id);
CREATE INDEX idx_internal_transaction_created_at ON internal_transaction (created_at);
CREATE INDEX idx_internal_transaction_merchant_id ON internal_transaction (merchant_id);
