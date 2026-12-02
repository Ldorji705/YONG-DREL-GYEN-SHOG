-- Display name shown to organizers (e.g. on their winners list). Optional: older accounts have none.
-- auth_users is created by Hibernate on a fresh local database, so only alter it when it already exists.
SET @has_table = (SELECT COUNT(*) FROM information_schema.TABLES
                  WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'auth_users');
SET @has_column = (SELECT COUNT(*) FROM information_schema.COLUMNS
                   WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'auth_users' AND COLUMN_NAME = 'full_name');

SET @ddl = IF(@has_table = 1 AND @has_column = 0,
              'ALTER TABLE auth_users ADD COLUMN full_name VARCHAR(150) NULL', 'DO 0');
PREPARE add_full_name FROM @ddl;
EXECUTE add_full_name;
DEALLOCATE PREPARE add_full_name;

-- Organizer applicants already gave their name on the application form.
SET @has_applications = (SELECT COUNT(*) FROM information_schema.TABLES
                         WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'organizer_applications');
SET @backfill = IF(@has_table = 1 AND @has_applications = 1,
                   'UPDATE auth_users u JOIN organizer_applications a ON a.email = u.email SET u.full_name = a.full_name WHERE u.full_name IS NULL',
                   'DO 0');
PREPARE backfill_full_name FROM @backfill;
EXECUTE backfill_full_name;
DEALLOCATE PREPARE backfill_full_name;
