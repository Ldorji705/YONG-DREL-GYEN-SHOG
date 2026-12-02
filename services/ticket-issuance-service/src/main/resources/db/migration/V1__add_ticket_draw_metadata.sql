SET @tickets_table_exists = (
    SELECT COUNT(*) FROM information_schema.tables
    WHERE table_schema = DATABASE() AND table_name = 'tickets'
);

SET @migration_sql = IF(
    @tickets_table_exists = 1 AND NOT EXISTS (
        SELECT 1 FROM information_schema.columns
        WHERE table_schema = DATABASE() AND table_name = 'tickets' AND column_name = 'draw_id'
    ),
    'ALTER TABLE tickets ADD COLUMN draw_id BINARY(16) NULL',
    'SELECT 1'
);
PREPARE ticket_draw_migration FROM @migration_sql;
EXECUTE ticket_draw_migration;
DEALLOCATE PREPARE ticket_draw_migration;

CREATE TABLE IF NOT EXISTS ticket_event_draw_metadata (
    event_id BINARY(16) NOT NULL PRIMARY KEY,
    draw_id BINARY(16) NOT NULL,
    draw_date DATETIME(6) NOT NULL,
    draw_status VARCHAR(32) NOT NULL
) ENGINE=InnoDB;

SET @migration_sql = IF(
    @tickets_table_exists = 1 AND NOT EXISTS (
        SELECT 1 FROM information_schema.columns
        WHERE table_schema = DATABASE() AND table_name = 'tickets' AND column_name = 'draw_date'
    ),
    'ALTER TABLE tickets ADD COLUMN draw_date DATETIME(6) NULL',
    'SELECT 1'
);
PREPARE ticket_draw_migration FROM @migration_sql;
EXECUTE ticket_draw_migration;
DEALLOCATE PREPARE ticket_draw_migration;

SET @migration_sql = IF(
    @tickets_table_exists = 1 AND NOT EXISTS (
        SELECT 1 FROM information_schema.columns
        WHERE table_schema = DATABASE() AND table_name = 'tickets' AND column_name = 'draw_status'
    ),
    'ALTER TABLE tickets ADD COLUMN draw_status VARCHAR(32) NULL',
    'SELECT 1'
);
PREPARE ticket_draw_migration FROM @migration_sql;
EXECUTE ticket_draw_migration;
DEALLOCATE PREPARE ticket_draw_migration;
