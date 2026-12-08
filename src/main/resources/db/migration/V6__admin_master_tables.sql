-- =============================================================================
-- V6__admin_master_tables.sql
-- Master tables for the Web Admin portal (additive only):
--   * EWALLET_PROVIDERS  — katalog provider e-wallet (halaman E-wallet)
--   * BADGE_DEFINITIONS  — katalog badge resmi (halaman Badge)
--   * QUEST_TEMPLATES    — master quest yang dibuat & diterbitkan admin (halaman Quest)
-- Plus nullable/defaulted columns on existing tables and relations to the new masters.
-- Existing rows are backfilled before foreign keys are enabled.
-- =============================================================================

-- 25. EWALLET_PROVIDERS
CREATE TABLE EWALLET_PROVIDERS (
    provider_code    VARCHAR2(20)                   NOT NULL,
    provider_name    VARCHAR2(40)                   NOT NULL,
    admin_fee        NUMBER(18,2) DEFAULT 0         NOT NULL,
    min_topup_amount NUMBER(18,2) DEFAULT 10000     NOT NULL,
    max_topup_amount NUMBER(18,2) DEFAULT 10000000  NOT NULL,
    aliases_csv      VARCHAR2(400)                  NOT NULL,
    brand_color      VARCHAR2(7)  DEFAULT '#FF6B18' NOT NULL,
    is_active        NUMBER(1)    DEFAULT 1         NOT NULL,
    created_at       TIMESTAMP WITH TIME ZONE DEFAULT SYSTIMESTAMP NOT NULL,
    updated_at       TIMESTAMP WITH TIME ZONE DEFAULT SYSTIMESTAMP NOT NULL,
    CONSTRAINT pk_ewallet_providers PRIMARY KEY (provider_code),
    CONSTRAINT chk_ewp_fee CHECK (admin_fee >= 0),
    CONSTRAINT chk_ewp_min CHECK (min_topup_amount > 0),
    CONSTRAINT chk_ewp_max CHECK (max_topup_amount > min_topup_amount),
    CONSTRAINT chk_ewp_color CHECK (REGEXP_LIKE(brand_color, '^#[0-9A-F]{6}$')),
    CONSTRAINT chk_ewp_active CHECK (is_active IN (0, 1))
);

-- 26. BADGE_DEFINITIONS
CREATE TABLE BADGE_DEFINITIONS (
    badge_code     VARCHAR2(32)                    NOT NULL,
    title          VARCHAR2(80 CHAR)               NOT NULL,
    description    VARCHAR2(240 CHAR),
    icon_key       VARCHAR2(40) DEFAULT 'sparkles' NOT NULL,
    tier           VARCHAR2(10)                    NOT NULL,
    category       VARCHAR2(20)                    NOT NULL,
    default_target NUMBER(6)    DEFAULT 1          NOT NULL,
    xp_bonus       NUMBER(5)    DEFAULT 25         NOT NULL,
    is_active      NUMBER(1)    DEFAULT 1          NOT NULL,
    created_at     TIMESTAMP WITH TIME ZONE DEFAULT SYSTIMESTAMP NOT NULL,
    updated_at     TIMESTAMP WITH TIME ZONE DEFAULT SYSTIMESTAMP NOT NULL,
    CONSTRAINT pk_badge_definitions PRIMARY KEY (badge_code),
    CONSTRAINT chk_bdef_tier CHECK (tier IN ('BRONZE', 'SILVER', 'GOLD')),
    CONSTRAINT chk_bdef_category CHECK (category IN ('HEMAT', 'DISIPLIN', 'SOSIAL', 'GROWTH')),
    CONSTRAINT chk_bdef_target CHECK (default_target >= 1),
    CONSTRAINT chk_bdef_xp CHECK (xp_bonus >= 0),
    CONSTRAINT chk_bdef_active CHECK (is_active IN (0, 1))
);

-- 27. QUEST_TEMPLATES
CREATE TABLE QUEST_TEMPLATES (
    id                     VARCHAR2(36)              NOT NULL,
    code                   VARCHAR2(48)              NOT NULL,
    title                  VARCHAR2(160 CHAR)        NOT NULL,
    description            VARCHAR2(300 CHAR),
    quest_type             VARCHAR2(16)              NOT NULL,
    category_code          VARCHAR2(32)              NOT NULL,
    target_limit           NUMBER(18,2),
    target_count           NUMBER(4),
    reward_badge_code      VARCHAR2(32),
    reward_voucher_title   VARCHAR2(120 CHAR)        NOT NULL,
    reward_merchant_scope  VARCHAR2(120 CHAR),
    reward_discou
        CONSTRAINT chk_qtpl_discount CHECK (reward_discount_amount >= 0),
    CONSTRAINT chk_qtpl_duration CHECK (duration_days BETWEEN 1 AND 365),
    CONSTRAINT chk_qtpl_active CHECK (is_active IN (0, 1))
);

-- Existing tables: additive columns only
ALTER TABLE BANKS ADD (created_at TIMESTAMP WITH TIME ZONE DEFAULT SYSTIMESTAMP NOT NULL);

ALTER TABLE USER_QUESTS ADD (template_id VARCHAR2(36));
nt_amount NUMBER(18,2)              NOT NULL,
    duration_days          NUMBER(4)    DEFAULT 7    NOT NULL,
    is_active              NUMBER(1)    DEFAULT 1    NOT NULL,
    published_at           TIMESTAMP WITH TIME ZONE,
    created_by             VARCHAR2(36),
    created_at             TIMESTAMP WITH TIME ZONE DEFAULT SYSTIMESTAMP NOT NULL,
    updated_at             TIMESTAMP WITH TIME ZONE DEFAULT SYSTIMESTAMP NOT NULL,
    CONSTRAINT pk_quest_templates PRIMARY KEY (id),
    CONSTRAINT uq_quest_templates_code UNIQUE (code),
    CONSTRAINT fk_qtpl_badge FOREIGN KEY (reward_badge_code) REFERENCES BADGE_DEFINITIONS(badge_code),
    CONSTRAINT fk_qtpl_created_by FOREIGN KEY (created_by) REFERENCES USERS(id),
    CONSTRAINT chk_qtpl_type CHECK (quest_type IN ('SPEND_CAP', 'ACTION_COUNT')),
    CONSTRAINT chk_qtpl_target CHECK (
        (quest_type = 'SPEND_CAP' AND target_limit IS NOT NULL AND target_limit > 0 AND target_count IS NULL)
        OR (quest_type = 'ACTION_COUNT' AND target_count IS NOT NULL AND target_count > 0 AND target_limit IS NULL)
    ),
-- Backfill masters from data that already exists (no-op on a fresh database)
INSERT INTO EWALLET_PROVIDERS (provider_code, provider_name, aliases_csv)
SELECT provider_code, MAX(provider_name), LOWER(provider_code)
FROM EWALLET_ACCOUNTS
GROUP BY provider_code;

INSERT INTO BADGE_DEFINITIONS (badge_code, title, description, icon_key, tier, category, default_target)
SELECT badge_code, MAX(title), MAX(description), MAX(icon_key), MAX(tier), MAX(category), MAX(progress_target)
FROM USER_BADGES
GROUP BY badge_code;

-- Relations to the new masters
ALTER TABLE USER_QUESTS ADD CONSTRAINT fk_user_quests_template
    FOREIGN KEY (template_id) REFERENCES QUEST_TEMPLATES(id);

ALTER TABLE EWALLET_ACCOUNTS ADD CONSTRAINT fk_ewallet_provider
    FOREIGN KEY (provider_code) REFERENCES EWALLET_PROVIDERS(provider_code);

ALTER TABLE USER_BADGES ADD CONSTRAINT fk_user_badges_definition
    FOREIGN KEY (badge_code) REFERENCES BADGE_DEFINITIONS(badge_code);

-- One delivery per (template, customer): makes re-publishing idempotent.
-- Function-based so legacy quests (template_id NULL) are not indexed and never collide.
CREATE UNIQUE INDEX uq_user_quests_template_user ON USER_QUESTS (
    CASE WHEN template_id IS NOT NULL THEN template_id END,
    CASE WHEN template_id IS NOT NULL THEN user_id END
);

CREATE INDEX idx_user_quests_template ON USER_QUESTS (template_id, status);
