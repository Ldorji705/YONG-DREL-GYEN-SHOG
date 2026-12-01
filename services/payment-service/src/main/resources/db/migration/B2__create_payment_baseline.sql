-- Schema at version 2 for empty databases. Existing schemas use Flyway's verified baseline command.
CREATE TABLE payments (
    id BINARY(16) NOT NULL PRIMARY KEY,
    amount DECIMAL(15,2) NOT NULL,
    confirmed_at DATETIME(6) NULL,
    created_at DATETIME(6) NOT NULL,
    currency VARCHAR(3) NOT NULL,
    lottery_event_id BINARY(16) NOT NULL,
    order_id BINARY(16) NOT NULL,
    provider_reference VARCHAR(255) NULL,
    quantity INT NOT NULL,
    status ENUM('CANCELLED','CONFIRMED','FAILED','PENDING','PENDING_VERIFICATION',
        'PROCESSING','REJECTED','REFUNDED') NOT NULL,
    updated_at DATETIME(6) NOT NULL,
    user_id BINARY(16) NOT NULL,
    payment_proof_id BINARY(16) NULL,
    verified_by BINARY(16) NULL,
    verified_at DATETIME(6) NULL,
    rejection_reason VARCHAR(500) NULL,
    tenant_id BINARY(16) NULL,
    CONSTRAINT uk_payment_order UNIQUE (order_id),
    CONSTRAINT uk_payment_provider_reference UNIQUE (provider_reference)
) ENGINE = InnoDB DEFAULT CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci;

CREATE TABLE payment_outbox (
    id BINARY(16) NOT NULL PRIMARY KEY,
    created_at DATETIME(6) NOT NULL,
    event_type VARCHAR(255) NOT NULL,
    payload LONGTEXT NOT NULL,
    payment_id BINARY(16) NOT NULL,
    published BIT(1) NOT NULL,
    published_at DATETIME(6) NULL,
    CONSTRAINT uk_payment_outbox_payment UNIQUE (payment_id)
) ENGINE = InnoDB DEFAULT CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci;
