ALTER TABLE orders
    ADD COLUMN review_payment_id BINARY(16) NULL,
    ADD COLUMN review_proof_id BINARY(16) NULL;
