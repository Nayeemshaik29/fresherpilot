-- DPDP consent (versioned privacy notice) and token revocation ("sign out everywhere", account deletion).
ALTER TABLE users
    ADD COLUMN privacy_version      VARCHAR(20),
    ADD COLUMN privacy_accepted_at  TIMESTAMPTZ,
    ADD COLUMN tokens_valid_after   TIMESTAMPTZ;

-- LLM cache entries are now owned by a user so "delete my account" removes cached AI output about them too.
-- Existing entries are unowned; drop them (it is only a cache).
DELETE FROM llm_cache;
ALTER TABLE llm_cache ADD COLUMN user_id UUID NOT NULL REFERENCES users (id) ON DELETE CASCADE;
CREATE INDEX idx_llm_cache_user ON llm_cache (user_id);
