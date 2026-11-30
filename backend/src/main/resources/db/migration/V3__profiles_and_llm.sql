-- One profile per user. List fields are text[] (queryable for the skill-gap engine);
-- nested lists are jsonb. We keep the extracted resume TEXT only, never the PDF file.
CREATE TABLE profiles (
    user_id            UUID PRIMARY KEY REFERENCES users (id) ON DELETE CASCADE,
    status             VARCHAR(16)  NOT NULL,
    full_name          VARCHAR(200),
    headline           VARCHAR(300),
    experience_level   VARCHAR(32),
    skills             TEXT[]       NOT NULL DEFAULT '{}',
    target_roles       TEXT[]       NOT NULL DEFAULT '{}',
    preferred_cities   TEXT[]       NOT NULL DEFAULT '{}',
    projects           JSONB        NOT NULL DEFAULT '[]',
    education          JSONB        NOT NULL DEFAULT '[]',
    experience         JSONB        NOT NULL DEFAULT '[]',
    resume_text        TEXT,
    resume_sha256      VARCHAR(64),
    parsed_by          VARCHAR(16),
    created_at         TIMESTAMPTZ  NOT NULL DEFAULT now(),
    updated_at         TIMESTAMPTZ  NOT NULL DEFAULT now(),
    confirmed_at       TIMESTAMPTZ
);
CREATE INDEX idx_profiles_skills ON profiles USING GIN (skills);

-- LLM response cache keyed by sha256(purpose + prompt version + input).
CREATE TABLE llm_cache (
    cache_key    VARCHAR(64) PRIMARY KEY,
    purpose      VARCHAR(32) NOT NULL,
    response     TEXT        NOT NULL,
    provider     VARCHAR(16) NOT NULL,
    created_at   TIMESTAMPTZ NOT NULL DEFAULT now()
);

-- Per-user daily LLM budget.
CREATE TABLE llm_usage (
    user_id    UUID    NOT NULL REFERENCES users (id) ON DELETE CASCADE,
    day        DATE    NOT NULL,
    requests   INT     NOT NULL DEFAULT 0,
    tokens     INT     NOT NULL DEFAULT 0,
    PRIMARY KEY (user_id, day)
);
