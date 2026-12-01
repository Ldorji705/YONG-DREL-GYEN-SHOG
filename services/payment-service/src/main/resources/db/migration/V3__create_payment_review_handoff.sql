CREATE TABLE payment_review_handoff (
    payment_id BINARY(16) NOT NULL PRIMARY KEY,
    order_id BINARY(16) NOT NULL,
    proof_id BINARY(16) NOT NULL,
    buyer_id BINARY(16) NOT NULL,
    tenant_id BINARY(16) NOT NULL,
    status VARCHAR(16) NOT NULL,
    due_at TIMESTAMP(6) NOT NULL,
    lease_token BINARY(16) NULL,
    failures INT NOT NULL DEFAULT 0,
    failure_code VARCHAR(40) NULL,
    CONSTRAINT fk_review_payment FOREIGN KEY (payment_id) REFERENCES payments (id),
    CONSTRAINT uk_review_proof UNIQUE (proof_id),
    INDEX ix_review_due (status, due_at, payment_id)
);
