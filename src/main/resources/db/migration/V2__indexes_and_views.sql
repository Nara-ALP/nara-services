-- =============================================================================
-- V2__indexes_and_views.sql
-- Composite/Filtered Indexes + 3 Integration Views
-- =============================================================================

-- Filtered Unique Indexes (Oracle function-based indexes ignore all-NULL tuples)
CREATE UNIQUE INDEX uq_recipients_active
    ON RECIPIENTS (
        CASE WHEN deleted_at IS NULL THEN user_id END,
        CASE WHEN deleted_at IS NULL THEN bank_code END,
        CASE WHEN deleted_at IS NULL THEN account_number END
    );

CREATE UNIQUE INDEX uq_accounts_single_primary
    ON ACCOUNTS (CASE WHEN is_primary = 1 THEN user_id END);

CREATE UNIQUE INDEX uq_banks_single_home
    ON BANKS (CASE WHEN is_home_bank = 1 THEN 1 END);

-- Composite Performance Indexes (docs/04_DATABASE_GUIDE.md Section 5)
CREATE INDEX idx_ledger_account_created
    ON ACCOUNT_LEDGER_ENTRIES (account_id, created_at DESC);

CREATE INDEX idx_ledger_account_cat_created
    ON ACCOUNT_LEDGER_ENTRIES (account_id, category_code, created_at DESC);

CREATE INDEX idx_recipients_user_alias
    ON RECIPIENTS (user_id, LOWER(alias_name));

CREATE INDEX idx_transfers_user_created
    ON TRANSFERS (user_id, created_at DESC);

CREATE INDEX idx_ewallet_topups_user_created
    ON EWALLET_TOPUPS (user_id, created_at DESC);

CREATE INDEX idx_user_quests_active
    ON USER_QUESTS (user_id, status, expires_at);

CREATE INDEX idx_intent_logs_user_sess_created
    ON ASSISTANT_INTENT_LOGS (user_id, session_id, created_at DESC);

CREATE INDEX idx_intent_logs_tier_created
    ON ASSISTANT_INTENT_LOGS (routing_tier, created_at DESC);

CREATE INDEX idx_security_events_user_created
    ON SECURITY_EVENTS (user_id, created_at DESC);

CREATE INDEX idx_auth_sessions_user_active
    ON AUTH_SESSIONS (user_id, revoked_at, expires_at);

-- View 1: v_all_transactions (Single deterministic source for PFM, Mutasi, Quest, Wrapped, History)
CREATE OR REPLACE VIEW v_all_transactions AS
SELECT
    e.id AS ledger_entry_id,
    a.user_id,
    e.account_id,
    a.product_name AS account_product_name,
    e.transfer_id,
    e.ewallet_topup_id,
    e.entry_type,
    e.entry_code,
    e.category_code,
    e.merchant_name,
    e.description,
    e.amount,
    e.balance_after,
    e.status,
    e.created_at,
    TO_CHAR(e.created_at AT TIME ZONE 'Asia/Jakarta', 'YYYY-MM') AS period_ym,
    COALESCE(
        t.method_code,
        CASE WHEN e.ewallet_topup_id IS NOT NULL THEN 'EWALLET_TOPUP' ELSE e.entry_code END
    ) AS method_code,
    COALESCE(td.dest_account_holder_name, ew.provider_name, e.merchant_name) AS counterparty_name,
    COALESCE(b.short_name, ew.provider_code) AS counterparty_bank
FROM ACCOUNT_LEDGER_ENTRIES e
JOIN ACCOUNTS a ON a.id = e.account_id
LEFT JOIN TRANSFERS t ON t.id = e.transfer_id
LEFT JOIN TRANSFER_DRAFTS td ON td.id = t.draft_id
LEFT JOIN BANKS b ON b.bank_code = td.dest_bank_code
LEFT JOIN EWALLET_TOPUPS et ON et.id = e.ewallet_topup_id
LEFT JOIN EWALLET_ACCOUNTS ew ON ew.id = et.ewallet_account_id
WHERE e.status = 'SUCCESS';

-- View 2: v_transfer_draft_state (Single-use anti-replay draft state)
CREATE OR REPLACE VIEW v_transfer_draft_state AS
SELECT
    td.id,
    td.token_hash,
    td.user_id,
    td.intent_id,
    td.recipient_id,
    td.source_account_id,
    td.dest_bank_code,
    td.method_code,
    td.dest_account_number,
    td.dest_account_holder_name,
    td.amount,
    td.fee_amount,
    td.expires_at,
    td.cancelled_at,
    td.created_at,
    t.id AS executed_transfer_id,
    CASE
        WHEN t.id IS NOT NULL THEN 'USED'
        WHEN td.cancelled_at IS NOT NULL THEN 'CANCELLED'
        WHEN td.expires_at < SYSTIMESTAMP THEN 'EXPIRED'
        ELSE 'ACTIVE'
    END AS draft_state
FROM TRANSFER_DRAFTS td
LEFT JOIN TRANSFERS t ON t.draft_id = td.id;

-- View 3: v_ewallet_draft_state (Single-use anti-replay e-wallet topup draft state)
CREATE OR REPLACE VIEW v_ewallet_draft_state AS
SELECT
    ed.id,
    ed.token_hash,
    ed.user_id,
    ed.intent_id,
    ed.ewallet_account_id,
    ed.source_account_id,
    ed.amount,
    ed.fee_amount,
    ed.expires_at,
    ed.cancelled_at,
    ed.created_at,
    et.id AS executed_topup_id,
    CASE
        WHEN et.id IS NOT NULL THEN 'USED'
        WHEN ed.cancelled_at IS NOT NULL THEN 'CANCELLED'
        WHEN ed.expires_at < SYSTIMESTAMP THEN 'EXPIRED'
        ELSE 'ACTIVE'
    END AS draft_state
FROM EWALLET_TOPUP_DRAFTS ed
LEFT JOIN EWALLET_TOPUPS et ON et.draft_id = ed.id;
