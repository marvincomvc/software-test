--liquibase formatted sql

--changeset settlement:001-create-internal-transaction
CREATE TABLE internal_transaction (
    transaction_id VARCHAR(64)    NOT NULL PRIMARY KEY,
    merchant_id    VARCHAR(64)    NOT NULL,
    amount         NUMERIC(19, 2) NOT NULL,
    currency       VARCHAR(3)     NOT NULL,
    created_at     TIMESTAMPTZ    NOT NULL,
    status         VARCHAR(32)    NOT NULL,
    description    VARCHAR(255)
);

CREATE INDEX idx_internal_transaction_created_at ON internal_transaction (created_at);
--rollback DROP TABLE internal_transaction;
