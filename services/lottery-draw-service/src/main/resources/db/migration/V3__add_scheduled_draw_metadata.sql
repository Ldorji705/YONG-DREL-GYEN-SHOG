ALTER TABLE lottery_draws
    MODIFY COLUMN executed_at DATETIME(6) NULL,
    ADD COLUMN scheduled_at DATETIME(6) NULL;
