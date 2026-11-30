-- Jobs from legal public sources (Greenhouse/Lever boards, Adzuna, Jooble, Remotive). Kept 30 days after last seen.
CREATE TABLE jobs (
    id                BIGSERIAL PRIMARY KEY,
    source            VARCHAR(32)   NOT NULL,
    external_id       VARCHAR(200)  NOT NULL,
    title             VARCHAR(300)  NOT NULL,
    company           VARCHAR(200)  NOT NULL,
    location          VARCHAR(300),
    remote            BOOLEAN       NOT NULL DEFAULT false,
    apply_url         VARCHAR(1000) NOT NULL,
    description       TEXT,
    salary            VARCHAR(200),
    skills            TEXT[]        NOT NULL DEFAULT '{}',
    min_years         INT,
    fresher_friendly  BOOLEAN       NOT NULL DEFAULT false,
    posted_at         TIMESTAMPTZ,
    first_seen_at     TIMESTAMPTZ   NOT NULL DEFAULT now(),
    last_seen_at      TIMESTAMPTZ   NOT NULL DEFAULT now(),
    content_hash      VARCHAR(64)   NOT NULL,
    embedding         vector(768),
    UNIQUE (source, external_id)
);
CREATE INDEX idx_jobs_last_seen ON jobs (last_seen_at DESC);
CREATE INDEX idx_jobs_skills ON jobs USING GIN (skills);
CREATE INDEX idx_jobs_embedding ON jobs USING hnsw (embedding vector_cosine_ops);

ALTER TABLE profiles
    ADD COLUMN embedding      vector(768),
    ADD COLUMN embedding_hash VARCHAR(64);

-- Per-user match results. missing_skills feeds the Phase 3 skill-gap engine; status feeds the Phase 5 tracker.
CREATE TABLE job_matches (
    user_id         UUID         NOT NULL REFERENCES users (id) ON DELETE CASCADE,
    job_id          BIGINT       NOT NULL REFERENCES jobs (id) ON DELETE CASCADE,
    score           REAL         NOT NULL,
    matched_skills  TEXT[]       NOT NULL DEFAULT '{}',
    missing_skills  TEXT[]       NOT NULL DEFAULT '{}',
    reason          VARCHAR(300) NOT NULL,
    ai_reason       VARCHAR(300),
    status          VARCHAR(16)  NOT NULL DEFAULT 'NEW',
    matched_at      TIMESTAMPTZ  NOT NULL DEFAULT now(),
    PRIMARY KEY (user_id, job_id)
);
CREATE INDEX idx_job_matches_feed ON job_matches (user_id, status, score DESC);

-- Postgres-backed task queue (FOR UPDATE SKIP LOCKED). Behind the TaskQueue interface so Kafka can replace it.
CREATE TABLE task_queue (
    id            BIGSERIAL PRIMARY KEY,
    type          VARCHAR(32)  NOT NULL,
    payload       TEXT         NOT NULL,
    dedupe_key    VARCHAR(120),
    status        VARCHAR(16)  NOT NULL DEFAULT 'PENDING',
    attempts      INT          NOT NULL DEFAULT 0,
    max_attempts  INT          NOT NULL DEFAULT 5,
    run_after     TIMESTAMPTZ  NOT NULL DEFAULT now(),
    locked_at     TIMESTAMPTZ,
    last_error    VARCHAR(500),
    created_at    TIMESTAMPTZ  NOT NULL DEFAULT now(),
    updated_at    TIMESTAMPTZ  NOT NULL DEFAULT now()
);
CREATE INDEX idx_task_queue_ready ON task_queue (run_after, id) WHERE status = 'PENDING';
CREATE UNIQUE INDEX uq_task_queue_active_dedupe ON task_queue (dedupe_key)
    WHERE status IN ('PENDING', 'RUNNING') AND dedupe_key IS NOT NULL;

-- ShedLock: one instance runs each scheduled job.
CREATE TABLE shedlock (
    name        VARCHAR(64)  PRIMARY KEY,
    lock_until  TIMESTAMP    NOT NULL,
    locked_at   TIMESTAMP    NOT NULL,
    locked_by   VARCHAR(255) NOT NULL
);
