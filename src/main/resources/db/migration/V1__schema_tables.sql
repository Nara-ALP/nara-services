-- =============================================================================
-- V1__schema_tables.sql
-- NARA (Sahabat Wondr) — Oracle 23ai Schema (24 Tables, 43 Foreign Keys)
-- Aligned with docs/04_DATABASE_GUIDE.md & docs/erd/ERD_SAHABAT_WONDR_ORACLE.drawio
-- Plus RBAC column USERS.role (CUSTOMER | ADMIN) and USER_CREDENTIALS.biometric_token_hash
-- =============================================================================

-- 1. USERS (Domain 1 - Latif)
CREATE TABLE USERS (
    id                  VARCHAR2(36)              NOT NULL,
    cif_number          VARCHAR2(20)              NOT NULL,
    email_or_identifier VARCHAR2(120)             NOT NULL,
    full_name           VARCHAR2(120 CHAR)        NOT NULL,
    display_name        VARCHAR2(60 CHAR),
    poin_wondr          NUMBER(10) DEFAULT 0      NOT NULL,
    role                VARCHAR2(20) DEFAULT 'CUSTOMER' NOT NULL,
    status              VARCHAR2(16) DEFAULT 'ACTIVE'   NOT NULL,
    created_at          TIMESTAMP WITH TIME ZONE DEFAULT SYSTIMESTAMP NOT NULL,
    updated_at          TIMESTAMP WITH TIME ZONE DEFAULT SYSTIMESTAMP NOT NULL,
    CONSTRAINT pk_users PRIMARY KEY (id),
    CONSTRAINT uq_users_cif UNIQUE (cif_number),
    CONSTRAINT uq_users_identifier UNIQUE (email_or_identifier),
    CONSTRAINT chk_users_poin CHECK (poin_wondr >= 0),
    CONSTRAINT chk_users_role CHECK (role IN ('CUSTOMER', 'ADMIN')),
    CONSTRAINT chk_users_status CHECK (status IN ('ACTIVE', 'LOCKED', 'CLOSED'))
);

-- 2. USER_CREDENTIALS (Domain 1 - Latif, FK #1)
CREATE TABLE USER_CREDENTIALS (
    user_id              VARCHAR2(36)             NOT NULL,
    pin_hash             VARCHAR2(255)            NOT NULL,
    pin_hash_algo        VARCHAR2(20) DEFAULT 'BCRYPT' NOT NULL,
    pin_failed_count     NUMBER(2)    DEFAULT 0   NOT NULL,
    pin_locked_until     TIMESTAMP WITH TIME ZONE,
    biometric_token_hash VARCHAR2(64),
    pin_changed_at       TIMESTAMP WITH TIME ZONE DEFAULT SYSTIMESTAMP NOT NULL,
    updated_at           TIMESTAMP WITH TIME ZONE DEFAULT SYSTIMESTAMP NOT NULL,
    CONSTRAINT pk_user_credentials PRIMARY KEY (user_id),
    CONSTRAINT fk_user_credentials_user FOREIGN KEY (user_id) REFERENCES USERS(id),
    CONSTRAINT chk_user_cred_failed CHECK (pin_failed_count >= 0)
);

-- 3. AUTH_SESSIONS (Domain 1 - Latif, FK #2)
CREATE TABLE AUTH_SESSIONS (
    id                 VARCHAR2(36) NOT NULL,
    user_id            VARCHAR2(36) NOT NULL,
    device_id          VARCHAR2(64) NOT NULL,
    refresh_token_hash VARCHAR2(64) NOT NULL,
    created_at         TIMESTAMP WITH TIME ZONE DEFAULT SYSTIMESTAMP NOT NULL,
    expires_at         TIMESTAMP WITH TIME ZONE NOT NULL,
    revoked_at         TIMESTAMP WITH TIME ZONE,
    CONSTRAINT pk_auth_sessions PRIMARY KEY (id),
    CONSTRAINT uq_auth_sessions_refresh UNIQUE (refresh_token_hash),
    CONSTRAINT fk_auth_sessions_user FOREIGN KEY (user_id) REFERENCES USERS(id)
);

-- 4. USER_PRIVACY_CONSENTS (Domain 1 - Latif, FK #3)
CREATE TABLE USER_PRIVACY_CONSENTS (
    user_id                     VARCHAR2(36)         NOT NULL,
    allow_anomaly_analysis      NUMBER(1) DEFAULT 1  NOT NULL,
    allow_wrapped_analytics     NUMBER(1) DEFAULT 1  NOT NULL,
    allow_quest_personalization NUMBER(1) DEFAULT 1  NOT NULL,
    consent_version             VARCHAR2(20) DEFAULT 'UU-PDP-v1.0' NOT NULL,
    memory_cleared_at           TIMESTAMP WITH TIME ZONE,
    updated_at                  TIMESTAMP WITH TIME ZONE DEFAULT SYSTIMESTAMP NOT NULL,
    CONSTRAINT pk_user_privacy_consents PRIMARY KEY (user_id),
    CONSTRAINT fk_privacy_consents_user FOREIGN KEY (user_id) REFERENCES USERS(id),
    CONSTRAINT chk_priv_anomaly CHECK (allow_anomaly_analysis IN (0, 1)),
    CONSTRAINT chk_priv_wrapped CHECK (allow_wrapped_analytics IN (0, 1)),
    CONSTRAINT chk_priv_quest CHECK (allow_quest_personalization IN (0, 1))
);

-- 5. BANKS (Domain 2 - Dwi)
CREATE TABLE BANKS (
    bank_code        VARCHAR2(8)         NOT NULL,
    bank_name        VARCHAR2(100)       NOT NULL,
    short_name       VARCHAR2(40)        NOT NULL,
    bic_code         VARCHAR2(11),
    is_home_bank     NUMBER(1) DEFAULT 0 NOT NULL,
    supports_bi_fast NUMBER(1) DEFAULT 1 NOT NULL,
    supports_online  NUMBER(1) DEFAULT 1 NOT NULL,
    is_active        NUMBER(1) DEFAULT 1 NOT NULL,
    updated_at       TIMESTAMP WITH TIME ZONE DEFAULT SYSTIMESTAMP NOT NULL,
    CONSTRAINT pk_banks PRIMARY KEY (bank_code),
    CONSTRAINT chk_banks_home CHECK (is_home_bank IN (0, 1)),
    CONSTRAINT chk_banks_bifast CHECK (supports_bi_fast IN (0, 1)),
    CONSTRAINT chk_banks_online CHECK (supports_online IN (0, 1)),
    CONSTRAINT chk_banks_active CHECK (is_active IN (0, 1))
);

-- 6. TRANSFER_METHODS (Domain 2 - Dwi)
CREATE TABLE TRANSFER_METHODS (
    method_code VARCHAR2(20)                  NOT NULL,
    method_name VARCHAR2(60)                  NOT NULL,
    fee_amount  NUMBER(18,2)                  NOT NULL,
    min_amount  NUMBER(18,2) DEFAULT 10000    NOT NULL,
    max_amount  NUMBER(18,2) DEFAULT 250000000 NOT NULL,
    is_active   NUMBER(1)    DEFAULT 1        NOT NULL,
    updated_at  TIMESTAMP WITH TIME ZONE DEFAULT SYSTIMESTAMP NOT NULL,
    CONSTRAINT pk_transfer_methods PRIMARY KEY (method_code),
    CONSTRAINT chk_tx_method_fee CHECK (fee_amount >= 0),
    CONSTRAINT chk_tx_method_min CHECK (min_amount > 0),
    CONSTRAINT chk_tx_method_max CHECK (max_amount >= min_amount),
    CONSTRAINT chk_tx_method_active CHECK (is_active IN (0, 1))
);

-- 7. RECIPIENTS (Domain 2 - Dwi, FK #4, #5)
CREATE TABLE RECIPIENTS (
    id                  VARCHAR2(36)        NOT NULL,
    user_id             VARCHAR2(36)        NOT NULL,
    bank_code           VARCHAR2(8)         NOT NULL,
    account_number      VARCHAR2(32)        NOT NULL,
    account_holder_name VARCHAR2(140 CHAR)  NOT NULL,
    alias_name          VARCHAR2(25 CHAR),
    is_saved            NUMBER(1) DEFAULT 0 NOT NULL,
    is_favorite         NUMBER(1) DEFAULT 0 NOT NULL,
    name_verified_at    TIMESTAMP WITH TIME ZONE DEFAULT SYSTIMESTAMP NOT NULL,
    last_transferred_at TIMESTAMP WITH TIME ZONE,
    created_at          TIMESTAMP WITH TIME ZONE DEFAULT SYSTIMESTAMP NOT NULL,
    updated_at          TIMESTAMP WITH TIME ZONE DEFAULT SYSTIMESTAMP NOT NULL,
    deleted_at          TIMESTAMP WITH TIME ZONE,
    CONSTRAINT pk_recipients PRIMARY KEY (id),
    CONSTRAINT fk_recipients_user FOREIGN KEY (user_id) REFERENCES USERS(id),
    CONSTRAINT fk_recipients_bank FOREIGN KEY (bank_code) REFERENCES BANKS(bank_code),
    CONSTRAINT chk_recipients_saved CHECK (is_saved IN (0, 1)),
    CONSTRAINT chk_recipients_fav CHECK (is_favorite IN (0, 1))
);

-- 8. EWALLET_ACCOUNTS (Domain 2 - Latif, FK #6)
CREATE TABLE EWALLET_ACCOUNTS (
    id                VARCHAR2(36)          NOT NULL,
    user_id           VARCHAR2(36)          NOT NULL,
    provider_code     VARCHAR2(20)          NOT NULL,
    provider_name     VARCHAR2(40)          NOT NULL,
    phone_number      VARCHAR2(20)          NOT NULL,
    label_hint        VARCHAR2(40 CHAR),
    is_linked         NUMBER(1) DEFAULT 1   NOT NULL,
    cached_balance    NUMBER(18,2) DEFAULT 0 NOT NULL,
    last_topped_up_at TIMESTAMP WITH TIME ZONE,
    created_at        TIMESTAMP WITH TIME ZONE DEFAULT SYSTIMESTAMP NOT NULL,
    updated_at        TIMESTAMP WITH TIME ZONE DEFAULT SYSTIMESTAMP NOT NULL,
    CONSTRAINT pk_ewallet_accounts PRIMARY KEY (id),
    CONSTRAINT fk_ewallet_user FOREIGN KEY (user_id) REFERENCES USERS(id),
    CONSTRAINT uq_ewallet_user_prov_phone UNIQUE (user_id, provider_code, phone_number),
    CONSTRAINT chk_ewallet_linked CHECK (is_linked IN (0, 1)),
    CONSTRAINT chk_ewallet_bal CHECK (cached_balance >= 0)
);

-- 9. ACCOUNTS (Domain 3 - Dwi, FK #7)
CREATE TABLE ACCOUNTS (
    id                   VARCHAR2(36)                  NOT NULL,
    user_id              VARCHAR2(36)                  NOT NULL,
    account_number       VARCHAR2(32)                  NOT NULL,
    product_name         VARCHAR2(80)                  NOT NULL,
    currency             CHAR(3)      DEFAULT 'IDR'    NOT NULL,
    status               VARCHAR2(16) DEFAULT 'ACTIVE' NOT NULL,
    is_primary           NUMBER(1)    DEFAULT 0        NOT NULL,
    card_theme           VARCHAR2(16) DEFAULT 'orange' NOT NULL,
    effective_balance    NUMBER(18,2) DEFAULT 0        NOT NULL,
    daily_transfer_limit NUMBER(18,2) DEFAULT 100000000 NOT NULL,
    version              NUMBER(10)   DEFAULT 0        NOT NULL,
    created_at           TIMESTAMP WITH TIME ZONE DEFAULT SYSTIMESTAMP NOT NULL,
    updated_at           TIMESTAMP WITH TIME ZONE DEFAULT SYSTIMESTAMP NOT NULL,
    CONSTRAINT pk_accounts PRIMARY KEY (id),
    CONSTRAINT uq_accounts_number UNIQUE (account_number),
    CONSTRAINT fk_accounts_user FOREIGN KEY (user_id) REFERENCES USERS(id),
    CONSTRAINT chk_accounts_status CHECK (status IN ('ACTIVE', 'FROZEN', 'CLOSED')),
    CONSTRAINT chk_accounts_primary CHECK (is_primary IN (0, 1)),
    CONSTRAINT chk_accounts_theme CHECK (card_theme IN ('orange', 'teal', 'dark')),
    CONSTRAINT chk_accounts_balance CHECK (effective_balance >= 0),
    CONSTRAINT chk_accounts_limit CHECK (daily_transfer_limit >= 0)
);

-- 10. ASSISTANT_INTENT_LOGS (Domain 4 - Latif, FK #8, #9)
CREATE TABLE ASSISTANT_INTENT_LOGS (
    id                VARCHAR2(36)  NOT NULL,
    user_id           VARCHAR2(36)  NOT NULL,
    parent_intent_id  VARCHAR2(36),
    session_id        VARCHAR2(64)  NOT NULL,
    input_channel     VARCHAR2(10)  NOT NULL,
    detected_action   VARCHAR2(24)  NOT NULL,
    outcome_code      VARCHAR2(30)  NOT NULL,
    extracted_alias   VARCHAR2(80 CHAR),
    extracted_amount  NUMBER(18,2),
    amount_text       VARCHAR2(60 CHAR),
    candidates_json   CLOB,
    message_redacted  VARCHAR2(500 CHAR),
    nlu_model_version VARCHAR2(40)  NOT NULL,
    routing_tier      VARCHAR2(20)  NOT NULL,
    latency_ms        NUMBER(7),
    created_at        TIMESTAMP WITH TIME ZONE DEFAULT SYSTIMESTAMP NOT NULL,
    CONSTRAINT pk_assistant_intent_logs PRIMARY KEY (id),
    CONSTRAINT fk_intent_logs_user FOREIGN KEY (user_id) REFERENCES USERS(id),
    CONSTRAINT fk_intent_logs_parent FOREIGN KEY (parent_intent_id) REFERENCES ASSISTANT_INTENT_LOGS(id),
    CONSTRAINT chk_intent_channel CHECK (input_channel IN ('TEXT', 'VOICE')),
    CONSTRAINT chk_intent_tier CHECK (routing_tier IN ('TIER_0_GATEWAY', 'TIER_1_SLM', 'TIER_2_LLM')),
    CONSTRAINT chk_intent_cand_json CHECK (candidates_json IS JSON)
);

-- 11. TRANSFER_DRAFTS (Domain 4 - Latif, FK #10, #11, #12, #13, #14, #15)
CREATE TABLE TRANSFER_DRAFTS (
    id                       VARCHAR2(36)       NOT NULL,
    token_hash               VARCHAR2(64)       NOT NULL,
    user_id                  VARCHAR2(36)       NOT NULL,
    intent_id                VARCHAR2(36),
    recipient_id             VARCHAR2(36),
    source_account_id        VARCHAR2(36),
    dest_bank_code           VARCHAR2(8)        NOT NULL,
    method_code              VARCHAR2(20),
    dest_account_number      VARCHAR2(32)       NOT NULL,
    dest_account_holder_name VARCHAR2(140 CHAR) NOT NULL,
    switch_inquiry_ref       VARCHAR2(64),
    amount                   NUMBER(18,2),
    fee_amount               NUMBER(18,2),
    expires_at               TIMESTAMP WITH TIME ZONE NOT NULL,
    cancelled_at             TIMESTAMP WITH TIME ZONE,
    created_at               TIMESTAMP WITH TIME ZONE DEFAULT SYSTIMESTAMP NOT NULL,
    CONSTRAINT pk_transfer_drafts PRIMARY KEY (id),
    CONSTRAINT uq_transfer_drafts_token UNIQUE (token_hash),
    CONSTRAINT fk_tx_drafts_user FOREIGN KEY (user_id) REFERENCES USERS(id),
    CONSTRAINT fk_tx_drafts_intent FOREIGN KEY (intent_id) REFERENCES ASSISTANT_INTENT_LOGS(id),
    CONSTRAINT fk_tx_drafts_recipient FOREIGN KEY (recipient_id) REFERENCES RECIPIENTS(id),
    CONSTRAINT fk_tx_drafts_source_acc FOREIGN KEY (source_account_id) REFERENCES ACCOUNTS(id),
    CONSTRAINT fk_tx_drafts_bank FOREIGN KEY (dest_bank_code) REFERENCES BANKS(bank_code),
    CONSTRAINT fk_tx_drafts_method FOREIGN KEY (method_code) REFERENCES TRANSFER_METHODS(method_code)
);

-- 12. SECURITY_EVENTS (Domain 1 - Latif, FK #16, #17, #18)
CREATE TABLE SECURITY_EVENTS (
    id          NUMBER(19) GENERATED ALWAYS AS IDENTITY NOT NULL,
    user_id     VARCHAR2(36) NOT NULL,
    session_id  VARCHAR2(36),
    draft_id    VARCHAR2(36),
    event_type  VARCHAR2(30) NOT NULL,
    ip_address  VARCHAR2(45),
    detail_json CLOB,
    created_at  TIMESTAMP WITH TIME ZONE DEFAULT SYSTIMESTAMP NOT NULL,
    CONSTRAINT pk_security_events PRIMARY KEY (id),
    CONSTRAINT fk_sec_events_user FOREIGN KEY (user_id) REFERENCES USERS(id),
    CONSTRAINT fk_sec_events_session FOREIGN KEY (session_id) REFERENCES AUTH_SESSIONS(id),
    CONSTRAINT fk_sec_events_draft FOREIGN KEY (draft_id) REFERENCES TRANSFER_DRAFTS(id),
    CONSTRAINT chk_sec_detail_json CHECK (detail_json IS JSON)
);

-- 13. TRANSFERS (Domain 4 - Dwi, FK #19, #20, #21, #22)
CREATE TABLE TRANSFERS (
    id                VARCHAR2(36)                         NOT NULL,
    ref_id            VARCHAR2(40)                         NOT NULL,
    user_id           VARCHAR2(36)                         NOT NULL,
    draft_id          VARCHAR2(36)                         NOT NULL,
    source_account_id VARCHAR2(36)                         NOT NULL,
    method_code       VARCHAR2(20)                         NOT NULL,
    amount            NUMBER(18,2)                         NOT NULL,
    fee_amount        NUMBER(18,2)                         NOT NULL,
    total_amount      NUMBER(18,2) GENERATED ALWAYS AS (amount + fee_amount) VIRTUAL,
    currency          CHAR(3)      DEFAULT 'IDR'           NOT NULL,
    purpose_code      VARCHAR2(30) DEFAULT 'OTHERS'        NOT NULL,
    category_code     VARCHAR2(32) DEFAULT 'OUTGOING_TRANSFER' NOT NULL,
    note              VARCHAR2(50 CHAR),
    status            VARCHAR2(12)                         NOT NULL,
    switch_ref        VARCHAR2(64),
    idempotency_key   VARCHAR2(64)                         NOT NULL,
    pin_verified_at   TIMESTAMP WITH TIME ZONE             NOT NULL,
    created_at        TIMESTAMP WITH TIME ZONE DEFAULT SYSTIMESTAMP NOT NULL,
    updated_at        TIMESTAMP WITH TIME ZONE DEFAULT SYSTIMESTAMP NOT NULL,
    version           NUMBER(10)   DEFAULT 0               NOT NULL,
    CONSTRAINT pk_transfers PRIMARY KEY (id),
    CONSTRAINT uq_transfers_ref UNIQUE (ref_id),
    CONSTRAINT uq_transfers_draft UNIQUE (draft_id),
    CONSTRAINT uq_transfers_user_idem UNIQUE (user_id, idempotency_key),
    CONSTRAINT fk_transfers_user FOREIGN KEY (user_id) REFERENCES USERS(id),
    CONSTRAINT fk_transfers_draft FOREIGN KEY (draft_id) REFERENCES TRANSFER_DRAFTS(id),
    CONSTRAINT fk_transfers_source_acc FOREIGN KEY (source_account_id) REFERENCES ACCOUNTS(id),
    CONSTRAINT fk_transfers_method FOREIGN KEY (method_code) REFERENCES TRANSFER_METHODS(method_code),
    CONSTRAINT chk_transfers_amount CHECK (amount > 0),
    CONSTRAINT chk_transfers_fee CHECK (fee_amount >= 0),
    CONSTRAINT chk_transfers_status CHECK (status IN ('PROCESSING', 'SUCCESS', 'FAILED'))
);

-- 14. TRANSFER_STATUS_HISTORY (Domain 4 - Dwi, FK #23)
CREATE TABLE TRANSFER_STATUS_HISTORY (
    id          NUMBER(19) GENERATED ALWAYS AS IDENTITY NOT NULL,
    transfer_id VARCHAR2(36)       NOT NULL,
    from_status VARCHAR2(12),
    to_status   VARCHAR2(12)       NOT NULL,
    reason_code VARCHAR2(30),
    detail      VARCHAR2(400 CHAR),
    changed_by  VARCHAR2(40)       NOT NULL,
    created_at  TIMESTAMP WITH TIME ZONE DEFAULT SYSTIMESTAMP NOT NULL,
    CONSTRAINT pk_transfer_status_history PRIMARY KEY (id),
    CONSTRAINT fk_tx_hist_transfer FOREIGN KEY (transfer_id) REFERENCES TRANSFERS(id),
    CONSTRAINT chk_tx_hist_status CHECK (to_status IN ('PROCESSING', 'SUCCESS', 'FAILED')),
    CONSTRAINT chk_tx_hist_fail_reason CHECK (to_status <> 'FAILED' OR reason_code IS NOT NULL)
);

-- 15. EWALLET_TOPUP_DRAFTS (Domain 4 - Latif, FK #24, #25, #26, #27)
CREATE TABLE EWALLET_TOPUP_DRAFTS (
    id                 VARCHAR2(36) NOT NULL,
    token_hash         VARCHAR2(64) NOT NULL,
    user_id            VARCHAR2(36) NOT NULL,
    intent_id          VARCHAR2(36),
    ewallet_account_id VARCHAR2(36) NOT NULL,
    source_account_id  VARCHAR2(36),
    amount             NUMBER(18,2),
    fee_amount         NUMBER(18,2) DEFAULT 1500 NOT NULL,
    expires_at         TIMESTAMP WITH TIME ZONE NOT NULL,
    cancelled_at       TIMESTAMP WITH TIME ZONE,
    created_at         TIMESTAMP WITH TIME ZONE DEFAULT SYSTIMESTAMP NOT NULL,
    CONSTRAINT pk_ewallet_topup_drafts PRIMARY KEY (id),
    CONSTRAINT uq_ewallet_drafts_token UNIQUE (token_hash),
    CONSTRAINT fk_ew_drafts_user FOREIGN KEY (user_id) REFERENCES USERS(id),
    CONSTRAINT fk_ew_drafts_intent FOREIGN KEY (intent_id) REFERENCES ASSISTANT_INTENT_LOGS(id),
    CONSTRAINT fk_ew_drafts_wallet FOREIGN KEY (ewallet_account_id) REFERENCES EWALLET_ACCOUNTS(id),
    CONSTRAINT fk_ew_drafts_source_acc FOREIGN KEY (source_account_id) REFERENCES ACCOUNTS(id)
);

-- 16. EWALLET_TOPUPS (Domain 4 - Latif, FK #28, #29, #30, #31, #32)
CREATE TABLE EWALLET_TOPUPS (
    id                 VARCHAR2(36) NOT NULL,
    ref_id             VARCHAR2(40) NOT NULL,
    user_id            VARCHAR2(36) NOT NULL,
    draft_id           VARCHAR2(36) NOT NULL,
    ewallet_account_id VARCHAR2(36) NOT NULL,
    source_account_id  VARCHAR2(36) NOT NULL,
    intent_id          VARCHAR2(36),
    amount             NUMBER(18,2) NOT NULL,
    fee_amount         NUMBER(18,2) NOT NULL,
    total_amount       NUMBER(18,2) GENERATED ALWAYS AS (amount + fee_amount) VIRTUAL,
    status             VARCHAR2(12) NOT NULL,
    idempotency_key    VARCHAR2(64) NOT NULL,
    pin_verified_at    TIMESTAMP WITH TIME ZONE NOT NULL,
    created_at         TIMESTAMP WITH TIME ZONE DEFAULT SYSTIMESTAMP NOT NULL,
    updated_at         TIMESTAMP WITH TIME ZONE DEFAULT SYSTIMESTAMP NOT NULL,
    CONSTRAINT pk_ewallet_topups PRIMARY KEY (id),
    CONSTRAINT uq_ew_topups_ref UNIQUE (ref_id),
    CONSTRAINT uq_ew_topups_draft UNIQUE (draft_id),
    CONSTRAINT uq_ew_topups_user_idem UNIQUE (user_id, idempotency_key),
    CONSTRAINT fk_ew_topups_user FOREIGN KEY (user_id) REFERENCES USERS(id),
    CONSTRAINT fk_ew_topups_draft FOREIGN KEY (draft_id) REFERENCES EWALLET_TOPUP_DRAFTS(id),
    CONSTRAINT fk_ew_topups_wallet FOREIGN KEY (ewallet_account_id) REFERENCES EWALLET_ACCOUNTS(id),
    CONSTRAINT fk_ew_topups_source_acc FOREIGN KEY (source_account_id) REFERENCES ACCOUNTS(id),
    CONSTRAINT fk_ew_topups_intent FOREIGN KEY (intent_id) REFERENCES ASSISTANT_INTENT_LOGS(id),
    CONSTRAINT chk_ew_topups_amount CHECK (amount > 0),
    CONSTRAINT chk_ew_topups_fee CHECK (fee_amount >= 0),
    CONSTRAINT chk_ew_topups_status CHECK (status IN ('PROCESSING', 'SUCCESS', 'FAILED'))
);

-- 17. ACCOUNT_LEDGER_ENTRIES (Domain 3 - Dwi, FK #33, #34, #35)
CREATE TABLE ACCOUNT_LEDGER_ENTRIES (
    id               NUMBER(19) GENERATED ALWAYS AS IDENTITY NOT NULL,
    account_id       VARCHAR2(36)                  NOT NULL,
    transfer_id      VARCHAR2(36),
    ewallet_topup_id VARCHAR2(36),
    entry_type       VARCHAR2(6)                   NOT NULL,
    entry_code       VARCHAR2(24)                  NOT NULL,
    category_code    VARCHAR2(32)                  NOT NULL,
    merchant_name    VARCHAR2(120 CHAR),
    description      VARCHAR2(200 CHAR),
    amount           NUMBER(18,2)                  NOT NULL,
    balance_after    NUMBER(18,2)                  NOT NULL,
    status           VARCHAR2(12) DEFAULT 'SUCCESS' NOT NULL,
    created_at       TIMESTAMP WITH TIME ZONE DEFAULT SYSTIMESTAMP NOT NULL,
    CONSTRAINT pk_account_ledger_entries PRIMARY KEY (id),
    CONSTRAINT fk_ledger_account FOREIGN KEY (account_id) REFERENCES ACCOUNTS(id),
    CONSTRAINT fk_ledger_transfer FOREIGN KEY (transfer_id) REFERENCES TRANSFERS(id),
    CONSTRAINT fk_ledger_ewallet FOREIGN KEY (ewallet_topup_id) REFERENCES EWALLET_TOPUPS(id),
    CONSTRAINT chk_ledger_type CHECK (entry_type IN ('DEBIT', 'CREDIT')),
    CONSTRAINT chk_ledger_amount CHECK (amount > 0),
    CONSTRAINT chk_ledger_bal_after CHECK (balance_after >= 0),
    CONSTRAINT chk_ledger_status CHECK (status IN ('PENDING', 'SUCCESS', 'FAILED'))
);

-- 18. RECAP_SETTINGS (Domain 5 - Dwi, FK #36)
CREATE TABLE RECAP_SETTINGS (
    user_id                 VARCHAR2(36)        NOT NULL,
    start_day_of_month      NUMBER(2) DEFAULT 1 NOT NULL,
    weekly_highlight_notif  NUMBER(1) DEFAULT 1 NOT NULL,
    monthly_highlight_notif NUMBER(1) DEFAULT 1 NOT NULL,
    updated_at              TIMESTAMP WITH TIME ZONE DEFAULT SYSTIMESTAMP NOT NULL,
    CONSTRAINT pk_recap_settings PRIMARY KEY (user_id),
    CONSTRAINT fk_recap_settings_user FOREIGN KEY (user_id) REFERENCES USERS(id),
    CONSTRAINT chk_recap_start_day CHECK (start_day_of_month BETWEEN 1 AND 28),
    CONSTRAINT chk_recap_weekly CHECK (weekly_highlight_notif IN (0, 1)),
    CONSTRAINT chk_recap_monthly CHECK (monthly_highlight_notif IN (0, 1))
);

-- 19. CATEGORY_MONTHLY_BASELINES (Domain 5 - Dwi, FK #37)
CREATE TABLE CATEGORY_MONTHLY_BASELINES (
    id                  VARCHAR2(36)        NOT NULL,
    user_id             VARCHAR2(36)        NOT NULL,
    category_code       VARCHAR2(32)        NOT NULL,
    baseline_avg_amount NUMBER(18,2)        NOT NULL,
    window_periods      NUMBER(2) DEFAULT 4 NOT NULL,
    updated_at          TIMESTAMP WITH TIME ZONE DEFAULT SYSTIMESTAMP NOT NULL,
    CONSTRAINT pk_cat_monthly_baselines PRIMARY KEY (id),
    CONSTRAINT uq_cat_baseline_user_cat UNIQUE (user_id, category_code),
    CONSTRAINT fk_cat_baseline_user FOREIGN KEY (user_id) REFERENCES USERS(id),
    CONSTRAINT chk_cat_baseline_amt CHECK (baseline_avg_amount >= 0),
    CONSTRAINT chk_cat_baseline_win CHECK (window_periods > 0)
);

-- 20. WRAPPED_MONTHLY_SNAPSHOTS (Domain 5 - Dwi, FK #38)
CREATE TABLE WRAPPED_MONTHLY_SNAPSHOTS (
    id           VARCHAR2(36) NOT NULL,
    user_id      VARCHAR2(36) NOT NULL,
    period_ym    CHAR(7)      NOT NULL,
    payload_json CLOB         NOT NULL,
    generated_at TIMESTAMP WITH TIME ZONE DEFAULT SYSTIMESTAMP NOT NULL,
    CONSTRAINT pk_wrapped_snapshots PRIMARY KEY (id),
    CONSTRAINT uq_wrapped_user_period UNIQUE (user_id, period_ym),
    CONSTRAINT fk_wrapped_user FOREIGN KEY (user_id) REFERENCES USERS(id),
    CONSTRAINT chk_wrapped_payload_json CHECK (payload_json IS JSON)
);

-- 21. RPG_PROFILES (Domain 6 - Dwi, FK #39)
CREATE TABLE RPG_PROFILES (
    user_id              VARCHAR2(36)                           NOT NULL,
    rpg_level            NUMBER(4)    DEFAULT 1                 NOT NULL,
    xp                   NUMBER(10)   DEFAULT 0                 NOT NULL,
    next_level_xp        NUMBER(10)   DEFAULT 200               NOT NULL,
    streak_days          NUMBER(5)    DEFAULT 0                 NOT NULL,
    financial_class_code VARCHAR2(32) DEFAULT 'THE_STRATEGIST'  NOT NULL,
    pinned_badge_ids_json CLOB        DEFAULT '[]'              NOT NULL,
    updated_at           TIMESTAMP WITH TIME ZONE DEFAULT SYSTIMESTAMP NOT NULL,
    CONSTRAINT pk_rpg_profiles PRIMARY KEY (user_id),
    CONSTRAINT fk_rpg_profiles_user FOREIGN KEY (user_id) REFERENCES USERS(id),
    CONSTRAINT chk_rpg_level CHECK (rpg_level >= 1),
    CONSTRAINT chk_rpg_xp CHECK (xp >= 0),
    CONSTRAINT chk_rpg_next_xp CHECK (next_level_xp > 0),
    CONSTRAINT chk_rpg_streak CHECK (streak_days >= 0),
    CONSTRAINT chk_rpg_pinned_json CHECK (pinned_badge_ids_json IS JSON)
);

-- 22. USER_QUESTS (Domain 6 - Dwi, FK #40)
CREATE TABLE USER_QUESTS (
    id                     VARCHAR2(36)          NOT NULL,
    user_id                VARCHAR2(36)          NOT NULL,
    quest_type             VARCHAR2(16)          NOT NULL,
    category_code          VARCHAR2(32)          NOT NULL,
    title                  VARCHAR2(160 CHAR)    NOT NULL,
    description            VARCHAR2(300 CHAR),
    target_limit           NUMBER(18,2),
    current_spend          NUMBER(18,2) DEFAULT 0 NOT NULL,
    target_count           NUMBER(4),
    current_count          NUMBER(4)    DEFAULT 0 NOT NULL,
    status                 VARCHAR2(12)          NOT NULL,
    reward_badge_code      VARCHAR2(32),
    reward_voucher_title   VARCHAR2(120 CHAR)    NOT NULL,
    reward_discount_amount NUMBER(18,2)          NOT NULL,
    expires_at             TIMESTAMP WITH TIME ZONE NOT NULL,
    claimed_at             TIMESTAMP WITH TIME ZONE,
    created_at             TIMESTAMP WITH TIME ZONE DEFAULT SYSTIMESTAMP NOT NULL,
    CONSTRAINT pk_user_quests PRIMARY KEY (id),
    CONSTRAINT fk_user_quests_user FOREIGN KEY (user_id) REFERENCES USERS(id),
    CONSTRAINT chk_quests_type CHECK (quest_type IN ('SPEND_CAP', 'ACTION_COUNT')),
    CONSTRAINT chk_quests_status CHECK (status IN ('OFFERED', 'ACTIVE', 'COMPLETED', 'CLAIMED')),
    CONSTRAINT chk_quests_discount CHECK (reward_discount_amount >= 0)
);

-- 23. USER_VOUCHERS (Domain 6 - Dwi, FK #41, #42)
CREATE TABLE USER_VOUCHERS (
    id              VARCHAR2(36)       NOT NULL,
    user_id         VARCHAR2(36)       NOT NULL,
    source_quest_id VARCHAR2(36),
    title           VARCHAR2(120 CHAR) NOT NULL,
    merchant_scope  VARCHAR2(120 CHAR) NOT NULL,
    discount_amount NUMBER(18,2)       NOT NULL,
    status          VARCHAR2(12)       NOT NULL,
    expires_at      TIMESTAMP WITH TIME ZONE NOT NULL,
    used_at         TIMESTAMP WITH TIME ZONE,
    created_at      TIMESTAMP WITH TIME ZONE DEFAULT SYSTIMESTAMP NOT NULL,
    CONSTRAINT pk_user_vouchers PRIMARY KEY (id),
    CONSTRAINT uq_user_vouchers_quest UNIQUE (source_quest_id),
    CONSTRAINT fk_user_vouchers_user FOREIGN KEY (user_id) REFERENCES USERS(id),
    CONSTRAINT fk_user_vouchers_quest FOREIGN KEY (source_quest_id) REFERENCES USER_QUESTS(id),
    CONSTRAINT chk_vouchers_discount CHECK (discount_amount >= 0),
    CONSTRAINT chk_vouchers_status CHECK (status IN ('AVAILABLE', 'USED'))
);

-- 24. USER_BADGES (Domain 6 - Dwi, FK #43)
CREATE TABLE USER_BADGES (
    id               VARCHAR2(36)                NOT NULL,
    user_id          VARCHAR2(36)                NOT NULL,
    badge_code       VARCHAR2(32)                NOT NULL,
    title            VARCHAR2(80 CHAR)           NOT NULL,
    description      VARCHAR2(240 CHAR),
    icon_key         VARCHAR2(40) DEFAULT 'sparkles' NOT NULL,
    tier             VARCHAR2(10)                NOT NULL,
    category         VARCHAR2(20)                NOT NULL,
    progress_current NUMBER(6)    DEFAULT 0      NOT NULL,
    progress_target  NUMBER(6)    DEFAULT 1      NOT NULL,
    is_unlocked      NUMBER(1)    DEFAULT 0      NOT NULL,
    unlocked_at      TIMESTAMP WITH TIME ZONE,
    CONSTRAINT pk_user_badges PRIMARY KEY (id),
    CONSTRAINT uq_user_badges_user_code UNIQUE (user_id, badge_code),
    CONSTRAINT fk_user_badges_user FOREIGN KEY (user_id) REFERENCES USERS(id),
    CONSTRAINT chk_badges_tier CHECK (tier IN ('BRONZE', 'SILVER', 'GOLD')),
    CONSTRAINT chk_badges_category CHECK (category IN ('HEMAT', 'DISIPLIN', 'SOSIAL', 'GROWTH')),
    CONSTRAINT chk_badges_unlocked CHECK (is_unlocked IN (0, 1))
);
