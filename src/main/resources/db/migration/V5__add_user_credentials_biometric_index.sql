-- =============================================================================
-- V5__add_user_credentials_biometric_index.sql
-- Index USER_CREDENTIALS.biometric_token_hash for O(log N) biometric login lookup
-- =============================================================================

CREATE INDEX idx_user_cred_bio_hash
    ON USER_CREDENTIALS (biometric_token_hash);
