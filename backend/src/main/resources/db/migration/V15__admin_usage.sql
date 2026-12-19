-- Owner dashboard: one row per user per day (IST) with an estimate of time spent in the app.
-- active_seconds adds the gap between two requests when they are under 5 minutes apart; visits counts the gaps over 5 minutes.
-- No IP address, device or location is stored. Deleted with the account.
CREATE TABLE usage_days (
    user_id         UUID        NOT NULL REFERENCES users (id) ON DELETE CASCADE,
    day             DATE        NOT NULL,
    first_seen      TIMESTAMPTZ NOT NULL,
    last_seen       TIMESTAMPTZ NOT NULL,
    active_seconds  INT         NOT NULL DEFAULT 0,
    visits          INT         NOT NULL DEFAULT 1,
    PRIMARY KEY (user_id, day)
);
CREATE INDEX idx_usage_days_day ON usage_days (day);
-- The dashboard counts people per day across all users; the existing index starts with user_id.
CREATE INDEX idx_audit_log_created ON audit_log (created_at);
