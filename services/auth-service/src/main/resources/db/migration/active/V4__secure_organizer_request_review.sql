CREATE TABLE IF NOT EXISTS organizer_applications (
    email VARCHAR(254) NOT NULL PRIMARY KEY,
    full_name VARCHAR(150) NOT NULL,
    organization_name VARCHAR(150) NOT NULL,
    organization_type VARCHAR(80) NOT NULL,
    contact_number VARCHAR(32) NOT NULL,
    organization_description VARCHAR(1000) NOT NULL,
    status ENUM('PENDING', 'APPROVED', 'REJECTED') NOT NULL,
    submitted_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    reviewed_at DATETIME(6) NULL,
    INDEX idx_organizer_applications_pending (status, submitted_at, email)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

ALTER TABLE organizer_applications
    ADD COLUMN id BINARY(16) NULL,
    ADD COLUMN reviewed_by BINARY(16) NULL,
    ADD COLUMN rejection_reason VARCHAR(500) NULL;

UPDATE organizer_applications
SET id = UUID_TO_BIN(UUID())
WHERE id IS NULL;

ALTER TABLE organizer_applications
    DROP PRIMARY KEY,
    MODIFY COLUMN id BINARY(16) NOT NULL,
    ADD PRIMARY KEY (id),
    ADD UNIQUE KEY uk_organizer_applications_email (email),
    ADD INDEX idx_organizer_applications_status_submitted_id (status, submitted_at, id);

CREATE TABLE organizer_application_audit (
    id BINARY(16) NOT NULL,
    application_id BINARY(16) NOT NULL,
    actor_id BINARY(16) NOT NULL,
    decision ENUM('APPROVED', 'REJECTED') NOT NULL,
    rejection_reason VARCHAR(500) NULL,
    occurred_at DATETIME(6) NOT NULL,
    PRIMARY KEY (id),
    INDEX idx_organizer_application_audit_request (application_id, occurred_at),
    INDEX idx_organizer_application_audit_actor (actor_id, occurred_at)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE organizer_approval_outbox (
    event_id BINARY(16) NOT NULL,
    event_type VARCHAR(80) NOT NULL,
    payload JSON NOT NULL,
    created_at DATETIME(6) NOT NULL,
    published_at DATETIME(6) NULL,
    attempts INT NOT NULL DEFAULT 0,
    last_error VARCHAR(1000) NULL,
    PRIMARY KEY (event_id),
    INDEX idx_organizer_approval_outbox_pending (published_at, created_at)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE IF NOT EXISTS auth_admin_bootstrap_guard (
    id TINYINT NOT NULL PRIMARY KEY
) ENGINE=InnoDB;

INSERT INTO auth_admin_bootstrap_guard (id)
VALUES (1)
ON DUPLICATE KEY UPDATE id = 1;
