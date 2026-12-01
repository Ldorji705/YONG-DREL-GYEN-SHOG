ALTER TABLE lottery_draws
    ADD COLUMN seed_commitment VARCHAR(64) NULL,
    ADD COLUMN revealed_seed VARCHAR(64) NULL,
    ADD COLUMN ticket_snapshot_hash VARCHAR(64) NULL,
    ADD COLUMN ticket_snapshot TEXT NULL,
    ADD COLUMN algorithm_version VARCHAR(64) NULL;

ALTER TABLE draw_winners
    ADD COLUMN winner_user_id BINARY(16) NULL,
    ADD COLUMN prize_id BINARY(16) NULL;
