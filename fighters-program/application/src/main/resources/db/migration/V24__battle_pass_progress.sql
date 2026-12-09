CREATE TABLE battle_pass_progress (
    user_id     BIGINT      NOT NULL REFERENCES app_user (id),
    season_code VARCHAR(20) NOT NULL,
    xp          INTEGER     NOT NULL DEFAULT 0 CHECK (xp >= 0),
    PRIMARY KEY (user_id, season_code)
);
