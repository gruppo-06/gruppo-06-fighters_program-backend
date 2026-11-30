CREATE TABLE effect_card (
    id           SMALLSERIAL  PRIMARY KEY,
    code         VARCHAR(10)  NOT NULL UNIQUE,
    name         VARCHAR(60)  NOT NULL,
    description  VARCHAR(500) NOT NULL,
    effect_type  VARCHAR(30)  NOT NULL UNIQUE,
    image_file   VARCHAR(100) NOT NULL
);

CREATE TABLE user_effect_card (
    user_id         BIGINT   NOT NULL REFERENCES app_user (id),
    effect_card_id  SMALLINT NOT NULL REFERENCES effect_card (id),
    PRIMARY KEY (user_id, effect_card_id)
);

CREATE TABLE deck_effect (
    deck_id         BIGINT   NOT NULL REFERENCES deck (id) ON DELETE CASCADE,
    effect_card_id  SMALLINT NOT NULL REFERENCES effect_card (id),
    PRIMARY KEY (deck_id, effect_card_id)
);

ALTER TABLE match ADD COLUMN challenger_effect_snapshot JSONB;
ALTER TABLE match ADD COLUMN opponent_effect_snapshot JSONB;

INSERT INTO effect_card (code, name, description, effect_type, image_file) VALUES
('EF01', '3 Hit Combo', 'Il primo attacco della carta diventa una raffica di 3 colpi al 70% dell''attacco: ogni colpo può essere schivato o critico.', 'HIT_COMBO_3', 'EF01.webp'),
('EF02', '6 Hit Combo', 'Il primo attacco della carta diventa una raffica di 6 colpi al 37% dell''attacco: ogni colpo può essere schivato o critico.', 'HIT_COMBO_6', 'EF02.webp'),
('EF03', '10 Hit Combo', 'Il primo attacco della carta diventa una raffica di 10 colpi al 24% dell''attacco: ogni colpo può essere schivato o critico.', 'HIT_COMBO_10', 'EF03.webp'),
('EF04', 'Time Up', 'La carta in gioco con la difesa più bassa viene sconfitta subito e il suo giocatore perde punti vita pari all''attacco della carta avversaria.', 'TIME_UP', 'EF04.webp'),
('EF05', 'Arcade Challenge', 'Ogni volta che la carta sconfigge un avversario recupera il 40% della propria difesa. Resta attivo finché la carta non viene sconfitta.', 'ARCADE_CHALLENGE', 'EF05.webp'),
('EF06', 'Final Move', 'La carta attacca direttamente i punti vita del giocatore avversario, infliggendo il 50% del danno previsto.', 'FINAL_MOVE', 'EF06.webp'),
('EF07', 'Frame Trap', 'La carta subisce soltanto il 50% del danno inflitto dall''avversario.', 'FRAME_TRAP', 'EF07.webp'),
('EF08', 'Perfect Input', 'Il prossimo attacco della carta è un colpo critico sicuro e non può essere schivato.', 'PERFECT_INPUT', 'EF08.webp'),
('EF09', 'Random Character', 'La carta in gioco viene sostituita con una carta casuale ancora nel mazzo.', 'RANDOM_CHARACTER', 'EF09.webp'),
('EF10', 'Match Up', 'I giocatori si scambiano le carte ancora da pescare.', 'MATCH_UP', 'EF10.webp'),
('EF11', 'Rematch', 'Quando la carta viene sconfitta torna in campo con il 50% della difesa, senza far perdere punti vita al giocatore. Una volta sola.', 'REMATCH', 'EF11.webp'),
('EF12', 'Combo Breaker', 'Annulla gli effetti attivi sulla carta avversaria in gioco.', 'COMBO_BREAKER', 'EF12.webp'),
('EF13', 'Punish', 'Quando la carta subisce un attacco restituisce all''attaccante il 30% del danno ricevuto.', 'PUNISH', 'EF13.webp'),
('EF14', 'Super Meter', 'Ogni round in cui la carta resta in gioco il suo attacco aumenta del 15%, fino al 75%. Si azzera quando la carta esce.', 'SUPER_METER', 'EF14.webp'),
('EF15', 'Continue?', 'Quando la carta viene sconfitta, con il 25% di probabilità torna nel mazzo invece di uscire. Una volta sola.', 'CONTINUE', 'EF15.webp');
