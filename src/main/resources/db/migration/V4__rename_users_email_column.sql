-- =============================================================================
-- V4__rename_users_email_column.sql
-- Rename column USERS.email_or_identifier -> USERS.email & unique constraint
-- =============================================================================

ALTER TABLE USERS RENAME COLUMN email_or_identifier TO email;

ALTER TABLE USERS RENAME CONSTRAINT uq_users_identifier TO uq_users_email;
