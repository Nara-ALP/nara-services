-- =============================================================================
-- V3__triggers.sql
-- Append-Only Immutability Guard Triggers
-- =============================================================================

CREATE OR REPLACE TRIGGER trg_security_events_append_only
BEFORE UPDATE OR DELETE ON SECURITY_EVENTS
FOR EACH ROW
BEGIN
    RAISE_APPLICATION_ERROR(-20001, 'SECURITY_EVENTS is append-only and cannot be modified or deleted.');
END;
/

CREATE OR REPLACE TRIGGER trg_ledger_entries_append_only
BEFORE UPDATE OR DELETE ON ACCOUNT_LEDGER_ENTRIES
FOR EACH ROW
BEGIN
    RAISE_APPLICATION_ERROR(-20001, 'ACCOUNT_LEDGER_ENTRIES is append-only and cannot be modified or deleted.');
END;
/

CREATE OR REPLACE TRIGGER trg_transfer_hist_append_only
BEFORE UPDATE OR DELETE ON TRANSFER_STATUS_HISTORY
FOR EACH ROW
BEGIN
    RAISE_APPLICATION_ERROR(-20001, 'TRANSFER_STATUS_HISTORY is append-only and cannot be modified or deleted.');
END;
/
