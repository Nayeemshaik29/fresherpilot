-- Contact details used only to fill job applications (Chrome extension). Optional; deleted with the account.
CREATE TABLE profile_contacts (
    user_id        UUID         PRIMARY KEY REFERENCES users (id) ON DELETE CASCADE,
    phone          VARCHAR(20),
    current_city   VARCHAR(60),
    linkedin_url   VARCHAR(300),
    github_url     VARCHAR(300),
    portfolio_url  VARCHAR(300),
    updated_at     TIMESTAMPTZ  NOT NULL DEFAULT now()
);
