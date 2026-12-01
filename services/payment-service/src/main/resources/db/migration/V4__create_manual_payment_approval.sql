CREATE TABLE manual_payment_approval (
    payment_id BINARY(16) NOT NULL PRIMARY KEY,
    order_id BINARY(16) NOT NULL,
    proof_id BINARY(16) NOT NULL,
    buyer_id BINARY(16) NOT NULL,
    tenant_id BINARY(16) NOT NULL,
    organizer_id BINARY(16) NOT NULL,
    verification_method VARCHAR(32) NOT NULL,
    attested_at TIMESTAMP(6) NOT NULL,
    CONSTRAINT fk_manual_approval_payment FOREIGN KEY (payment_id) REFERENCES payments (id),
    CONSTRAINT uk_manual_approval_order UNIQUE (order_id)
);
