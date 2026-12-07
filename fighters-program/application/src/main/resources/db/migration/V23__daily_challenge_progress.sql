CREATE TABLE daily_challenge_progress (
    user_id        BIGINT      NOT NULL REFERENCES app_user (id),
    challenge_date DATE        NOT NULL,
    template_code  VARCHAR(30) NOT NULL,
    progress       INTEGER     NOT NULL DEFAULT 0 CHECK (progress >= 0),
    claimed_at     TIMESTAMPTZ,
    PRIMARY KEY (user_id, challenge_date, template_code)
);
