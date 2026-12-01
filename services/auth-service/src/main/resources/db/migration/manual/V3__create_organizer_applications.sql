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
