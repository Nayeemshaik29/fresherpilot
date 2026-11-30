-- Roadmaps a user has started (content itself lives in /content JSON, not the DB).
CREATE TABLE learning_plans (
    user_id           UUID        NOT NULL REFERENCES users (id) ON DELETE CASCADE,
    roadmap_id        VARCHAR(64) NOT NULL,
    started_at        TIMESTAMPTZ NOT NULL DEFAULT now(),
    last_activity_at  TIMESTAMPTZ NOT NULL DEFAULT now(),
    PRIMARY KEY (user_id, roadmap_id)
);

CREATE TABLE learning_progress (
    user_id       UUID        NOT NULL REFERENCES users (id) ON DELETE CASCADE,
    roadmap_id    VARCHAR(64) NOT NULL,
    step_id       VARCHAR(64) NOT NULL,
    completed_at  TIMESTAMPTZ NOT NULL DEFAULT now(),
    PRIMARY KEY (user_id, roadmap_id, step_id)
);

-- One row per day (IST) the user completed at least one step: drives the streak.
CREATE TABLE learning_activity (
    user_id  UUID NOT NULL REFERENCES users (id) ON DELETE CASCADE,
    day      DATE NOT NULL,
    steps    INT  NOT NULL DEFAULT 1,
    PRIMARY KEY (user_id, day)
);
