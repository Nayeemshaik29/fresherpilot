-- Gmail connection. refresh_token_enc is AES-256-GCM ciphertext (key from TOKEN_ENCRYPTION_KEY, never in the DB).
CREATE TABLE gmail_accounts (
    user_id            UUID         PRIMARY KEY REFERENCES users (id) ON DELETE CASCADE,
    email              VARCHAR(320) NOT NULL,
    refresh_token_enc  TEXT         NOT NULL,
    scopes             TEXT         NOT NULL,
    connected_at       TIMESTAMPTZ  NOT NULL DEFAULT now(),
    last_sync_at       TIMESTAMPTZ
);

-- One-time OAuth state + PKCE verifier for the Gmail connect flow (valid 10 minutes).
CREATE TABLE oauth_states (
    state          VARCHAR(64)  PRIMARY KEY,
    user_id        UUID         NOT NULL REFERENCES users (id) ON DELETE CASCADE,
    code_verifier  VARCHAR(128) NOT NULL,
    created_at     TIMESTAMPTZ  NOT NULL DEFAULT now()
);

-- Only job-related emails are stored (body capped, plain text). Deleted after 60 days.
CREATE TABLE inbox_emails (
    id                 BIGSERIAL    PRIMARY KEY,
    user_id            UUID         NOT NULL REFERENCES users (id) ON DELETE CASCADE,
    gmail_id           VARCHAR(64)  NOT NULL,
    thread_id          VARCHAR(64),
    message_id_header  VARCHAR(500),
    from_name          VARCHAR(200),
    from_email         VARCHAR(320),
    reply_to           VARCHAR(320),
    subject            VARCHAR(500),
    body               TEXT,
    received_at        TIMESTAMPTZ,
    category           VARCHAR(32)  NOT NULL,
    company            VARCHAR(200),
    role               VARCHAR(200),
    summary            VARCHAR(300),
    needs_reply        BOOLEAN      NOT NULL DEFAULT false,
    deadline           VARCHAR(100),
    scam_risk          VARCHAR(8)   NOT NULL DEFAULT 'NONE',
    scam_reasons       TEXT[]       NOT NULL DEFAULT '{}',
    classified_by      VARCHAR(16),
    status             VARCHAR(16)  NOT NULL DEFAULT 'NEW',
    replied_at         TIMESTAMPTZ,
    created_at         TIMESTAMPTZ  NOT NULL DEFAULT now(),
    UNIQUE (user_id, gmail_id)
);
CREATE INDEX idx_inbox_user_received ON inbox_emails (user_id, received_at DESC);

-- Gmail ids already looked at (job-related or not), so each sync only fetches new mail.
CREATE TABLE gmail_seen (
    user_id   UUID        NOT NULL REFERENCES users (id) ON DELETE CASCADE,
    gmail_id  VARCHAR(64) NOT NULL,
    seen_at   TIMESTAMPTZ NOT NULL DEFAULT now(),
    PRIMARY KEY (user_id, gmail_id)
);

-- RDAP domain registration dates (for "domain created N days ago" scam signal), cached 30 days.
CREATE TABLE domain_ages (
    domain         VARCHAR(253) PRIMARY KEY,
    registered_at  DATE,
    checked_at     TIMESTAMPTZ  NOT NULL DEFAULT now()
);
