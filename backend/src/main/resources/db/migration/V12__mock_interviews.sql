-- Mock interviews. Questions are stored as asked, so editing the question bank never changes past interviews.
CREATE TABLE interviews (
    id           BIGSERIAL    PRIMARY KEY,
    user_id      UUID         NOT NULL REFERENCES users (id) ON DELETE CASCADE,
    role         VARCHAR(300),
    company      VARCHAR(200),
    ai_review    JSONB,
    created_at   TIMESTAMPTZ  NOT NULL DEFAULT now(),
    finished_at  TIMESTAMPTZ
);
CREATE INDEX idx_interviews_user ON interviews (user_id, created_at DESC);

CREATE TABLE interview_questions (
    interview_id  BIGINT        NOT NULL REFERENCES interviews (id) ON DELETE CASCADE,
    position      INT           NOT NULL,
    question_id   VARCHAR(64)   NOT NULL,
    kind          VARCHAR(16)   NOT NULL,
    topic         VARCHAR(80),
    question      VARCHAR(500)  NOT NULL,
    tip           VARCHAR(300),
    points        JSONB         NOT NULL,
    sample        VARCHAR(2000),
    answer        VARCHAR(4000),
    answered_at   TIMESTAMPTZ,
    PRIMARY KEY (interview_id, position)
);
