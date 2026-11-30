-- Application tracker (Kanban). Stages only move forward automatically; users can move them anywhere.
CREATE TABLE applications (
    id                BIGSERIAL    PRIMARY KEY,
    user_id           UUID         NOT NULL REFERENCES users (id) ON DELETE CASCADE,
    job_id            BIGINT       REFERENCES jobs (id) ON DELETE SET NULL,
    company           VARCHAR(200) NOT NULL,
    role              VARCHAR(200) NOT NULL,
    apply_url         VARCHAR(1000),
    stage             VARCHAR(16)  NOT NULL,
    source            VARCHAR(16)  NOT NULL,
    notes             VARCHAR(2000),
    created_at        TIMESTAMPTZ  NOT NULL DEFAULT now(),
    stage_changed_at  TIMESTAMPTZ  NOT NULL DEFAULT now()
);
CREATE UNIQUE INDEX uq_applications_user_job ON applications (user_id, job_id) WHERE job_id IS NOT NULL;
CREATE INDEX idx_applications_user ON applications (user_id, stage_changed_at DESC);

-- Timeline: every stage change, and which email caused it (if any).
CREATE TABLE application_events (
    id              BIGSERIAL   PRIMARY KEY,
    application_id  BIGINT      NOT NULL REFERENCES applications (id) ON DELETE CASCADE,
    from_stage      VARCHAR(16),
    to_stage        VARCHAR(16) NOT NULL,
    cause           VARCHAR(16) NOT NULL,
    email_id        BIGINT      REFERENCES inbox_emails (id) ON DELETE SET NULL,
    created_at      TIMESTAMPTZ NOT NULL DEFAULT now()
);

-- Daily digest preferences. Email is opt-in (DPDP: explicit consent).
CREATE TABLE notification_settings (
    user_id           UUID        PRIMARY KEY REFERENCES users (id) ON DELETE CASCADE,
    digest_push       BOOLEAN     NOT NULL DEFAULT true,
    digest_email      BOOLEAN     NOT NULL DEFAULT false,
    digest_hour       SMALLINT    NOT NULL DEFAULT 8 CHECK (digest_hour BETWEEN 0 AND 23),
    last_digest_on    DATE,
    last_digest_at    TIMESTAMPTZ
);

CREATE TABLE push_subscriptions (
    id               BIGSERIAL     PRIMARY KEY,
    user_id          UUID          NOT NULL REFERENCES users (id) ON DELETE CASCADE,
    endpoint         VARCHAR(1000) NOT NULL UNIQUE,
    p256dh           VARCHAR(200)  NOT NULL,
    auth             VARCHAR(100)  NOT NULL,
    created_at       TIMESTAMPTZ   NOT NULL DEFAULT now(),
    last_success_at  TIMESTAMPTZ
);
CREATE INDEX idx_push_subscriptions_user ON push_subscriptions (user_id);
