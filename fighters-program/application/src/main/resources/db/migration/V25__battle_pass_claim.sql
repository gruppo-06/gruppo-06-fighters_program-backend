CREATE TABLE battle_pass_claim (
    user_id     BIGINT      NOT NULL REFERENCES app_user (id),
    season_code VARCHAR(20) NOT NULL,
    level       SMALLINT    NOT NULL,
    claimed_at  TIMESTAMPTZ NOT NULL DEFAULT now(),
    PRIMARY KEY (user_id, season_code, level)
);
