CREATE TABLE user_trophy (
    user_id     BIGINT      NOT NULL REFERENCES app_user (id),
    trophy_code VARCHAR(30) NOT NULL,
    claimed_at  TIMESTAMPTZ NOT NULL DEFAULT now(),
    PRIMARY KEY (user_id, trophy_code)
);
