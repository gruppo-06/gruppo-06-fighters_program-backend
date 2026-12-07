CREATE TABLE processed_match (
                                 consumer VARCHAR(30) NOT NULL,
                                 match_id BIGINT      NOT NULL REFERENCES match (id),
                                 PRIMARY KEY (consumer, match_id)
);

CREATE TABLE player_stats (
                              user_id        BIGINT      PRIMARY KEY REFERENCES app_user (id),
                              matches_played INTEGER     NOT NULL DEFAULT 0 CHECK (matches_played >= 0),
                              matches_won    INTEGER     NOT NULL DEFAULT 0 CHECK (matches_won >= 0),
                              updated_at     TIMESTAMPTZ NOT NULL DEFAULT now()
);