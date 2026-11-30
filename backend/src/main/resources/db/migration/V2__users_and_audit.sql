CREATE TABLE users (
    id              UUID PRIMARY KEY,
    google_sub      VARCHAR(255) NOT NULL UNIQUE,
    email           VARCHAR(320) NOT NULL UNIQUE,
    name            VARCHAR(200),
    avatar_url      VARCHAR(1000),
    ai_consent_at   TIMESTAMPTZ,
    created_at      TIMESTAMPTZ NOT NULL DEFAULT now(),
    last_login_at   TIMESTAMPTZ NOT NULL DEFAULT now()
);

-- Every agent/user action (who, what, when). user_id is nulled on account deletion.
CREATE TABLE audit_log (
    id          BIGSERIAL PRIMARY KEY,
    user_id     UUID REFERENCES users (id) ON DELETE SET NULL,
    action      VARCHAR(64)  NOT NULL,
    detail      VARCHAR(500),
    created_at  TIMESTAMPTZ  NOT NULL DEFAULT now()
);
CREATE INDEX idx_audit_log_user_created ON audit_log (user_id, created_at DESC);
