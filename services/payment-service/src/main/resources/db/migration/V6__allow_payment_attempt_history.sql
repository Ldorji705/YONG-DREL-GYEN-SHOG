ALTER TABLE payments
    DROP INDEX uk_payment_order,
    ADD COLUMN attempt_number INT NOT NULL DEFAULT 1 AFTER order_id,
    ADD CONSTRAINT uk_payment_order_attempt UNIQUE (order_id, attempt_number);
