-- Which company board a job came from ("greenhouse" + "groww"). Aggregators (Adzuna, Jooble) have no board.
ALTER TABLE jobs ADD COLUMN board VARCHAR(200) GENERATED ALWAYS AS (
    CASE WHEN source IN ('greenhouse', 'lever', 'ashby', 'smartrecruiters') THEN split_part(external_id, ':', 1) END) STORED;
CREATE INDEX idx_jobs_board ON jobs (source, board) WHERE board IS NOT NULL;

-- Team mailboxes (never a named person) that a company itself published in its job posts, with the purpose it gave.
CREATE TABLE company_contacts (
    company_id  VARCHAR(80)   NOT NULL,
    email       VARCHAR(254)  NOT NULL,
    purpose     VARCHAR(16)   NOT NULL,
    note        VARCHAR(400)  NOT NULL,
    source_url  VARCHAR(1000) NOT NULL,
    seen_at     TIMESTAMPTZ   NOT NULL DEFAULT now(),
    PRIMARY KEY (company_id, email)
);
