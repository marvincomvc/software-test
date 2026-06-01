--liquibase formatted sql

--changeset settlement:6
ALTER TABLE reconciliation_run ADD COLUMN storage_key VARCHAR(500);
