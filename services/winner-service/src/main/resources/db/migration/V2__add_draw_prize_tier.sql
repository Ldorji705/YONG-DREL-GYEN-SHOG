ALTER TABLE winners
    ADD COLUMN prize_tier INT NULL,
    ADD CONSTRAINT uk_winner_draw_tier UNIQUE (draw_id, prize_tier);
