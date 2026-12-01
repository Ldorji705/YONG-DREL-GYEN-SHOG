package com.yongdrel.payment_service.config;

import org.flywaydb.core.api.MigrationVersion;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.flyway.autoconfigure.FlywayMigrationStrategy;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.sql.Connection;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.HashSet;
import java.util.Set;

@Configuration
public class PaymentFlywayConfig {
    private static final MigrationVersion LEGACY_VERSION = MigrationVersion.fromVersion("2");

    @Bean
    public FlywayMigrationStrategy paymentMigrationStrategy(
            @Value("${app.flyway.adopt-legacy-schema:false}") boolean adoptLegacySchema) {
        return flyway -> {
            if (flyway.getConfiguration().isBaselineOnMigrate()) {
                throw new IllegalStateException("Automatic Flyway baseline is disabled for Payment");
            }
            boolean baseline;
            try (Connection connection = flyway.getConfiguration().getDataSource().getConnection()) {
                String catalog = connection.getCatalog();
                if (catalog == null || catalog.isBlank()) {
                    throw new IllegalStateException("Payment Flyway requires a database catalog");
                }
                var schemas = flyway.getConfiguration().getSchemas();
                String configuredSchema = flyway.getConfiguration().getDefaultSchema();
                if ((configuredSchema != null && !catalog.equals(configuredSchema))
                        || (schemas.length > 0 && (schemas.length != 1 || !catalog.equals(schemas[0])))) {
                    throw new IllegalStateException("Payment Flyway schema must match the connection catalog");
                }
                Set<String> tables = rows(connection, catalog, """
                        SELECT table_name FROM information_schema.tables WHERE table_schema = ?
                        """);
                String historyTable = flyway.getConfiguration().getTable();
                boolean hasHistory = tables.contains(historyTable);
                baseline = !tables.isEmpty() && !hasHistory;
                if (hasHistory && tables.size() > 1) {
                    requireVersion2Marker(connection, historyTable);
                }
                if (baseline) {
                    if (!adoptLegacySchema) {
                        throw new IllegalStateException("Existing Payment schema requires verified baseline opt-in");
                    }
                    if (!LEGACY_VERSION.equals(flyway.getConfiguration().getBaselineVersion())) {
                        throw new IllegalStateException("Payment legacy baseline must be version 2");
                    }
                    verifyLegacySchema(connection, catalog);
                }
            } catch (SQLException ex) {
                throw new IllegalStateException("Unable to verify Payment schema", ex);
            }
            if (baseline) {
                flyway.baseline();
            }
            flyway.migrate();
        };
    }

    private static void requireVersion2Marker(Connection connection, String historyTable) throws SQLException {
        String identifier = "`" + historyTable.replace("`", "``") + "`";
        try (var statement = connection.prepareStatement("SELECT COUNT(*) FROM " + identifier
                + " WHERE version = ? AND success = 1 AND (type = 'BASELINE'"
                + " OR (type = 'SQL_BASELINE' AND script = 'B2__create_payment_baseline.sql'))")) {
            statement.setString(1, LEGACY_VERSION.getVersion());
            try (ResultSet results = statement.executeQuery()) {
                if (!results.next() || results.getInt(1) != 1) {
                    throw new IllegalStateException("Payment Flyway history lacks a version 2 baseline");
                }
            }
        }
    }

    private static void verifyLegacySchema(Connection connection, String catalog) throws SQLException {
        requireMatch("tables, engines or table collation", rows(connection, catalog, """
                SELECT CONCAT(table_name, '|', COALESCE(engine, ''), '|', COALESCE(table_collation, ''))
                FROM information_schema.tables WHERE table_schema = ?
                """), Set.of("payments|InnoDB|utf8mb4_0900_ai_ci", "payment_outbox|InnoDB|utf8mb4_0900_ai_ci"));

        requireMatch("columns or defaults", rows(connection, catalog, """
                SELECT CONCAT(table_name, '.', column_name, '|', column_type, '|', is_nullable, '|',
                    COALESCE(column_default, '<none>'), '|', extra)
                FROM information_schema.columns WHERE table_schema = ?
                """), Set.of(
                column("payments.id", "binary(16)", false),
                column("payments.amount", "decimal(15,2)", false),
                column("payments.confirmed_at", "datetime(6)", true),
                column("payments.created_at", "datetime(6)", false),
                column("payments.currency", "varchar(3)", false),
                column("payments.lottery_event_id", "binary(16)", false),
                column("payments.order_id", "binary(16)", false),
                column("payments.provider_reference", "varchar(255)", true),
                column("payments.quantity", "int", false),
                column("payments.status", "enum('CANCELLED','CONFIRMED','FAILED','PENDING',"
                        + "'PENDING_VERIFICATION','PROCESSING','REJECTED','REFUNDED')", false),
                column("payments.updated_at", "datetime(6)", false),
                column("payments.user_id", "binary(16)", false),
                column("payments.payment_proof_id", "binary(16)", true),
                column("payments.verified_by", "binary(16)", true),
                column("payments.verified_at", "datetime(6)", true),
                column("payments.rejection_reason", "varchar(500)", true),
                column("payments.tenant_id", "binary(16)", true),
                column("payment_outbox.id", "binary(16)", false),
                column("payment_outbox.created_at", "datetime(6)", false),
                column("payment_outbox.event_type", "varchar(255)", false),
                column("payment_outbox.payload", "longtext", false),
                column("payment_outbox.payment_id", "binary(16)", false),
                column("payment_outbox.published", "bit(1)", false),
                column("payment_outbox.published_at", "datetime(6)", true)));

        requireMatch("column collations", rows(connection, catalog, """
                SELECT CONCAT(table_name, '.', column_name, '|', collation_name)
                FROM information_schema.columns WHERE table_schema = ? AND collation_name IS NOT NULL
                """), Set.of("payments.currency|utf8mb4_0900_ai_ci",
                "payments.provider_reference|utf8mb4_0900_ai_ci", "payments.status|utf8mb4_0900_ai_ci",
                "payments.rejection_reason|utf8mb4_0900_ai_ci", "payment_outbox.event_type|utf8mb4_0900_ai_ci",
                "payment_outbox.payload|utf8mb4_0900_ai_ci"));

        requireMatch("indexes", rows(connection, catalog, """
                SELECT CONCAT(table_name, '|', CASE
                       WHEN index_name = 'PRIMARY' THEN 'primary'
                       WHEN table_name = 'payments' AND index_name = 'uk_payment_order' THEN index_name
                       ELSE 'secondary' END, '|',
                    non_unique, '|', index_type, '|', is_visible, '|',
                    GROUP_CONCAT(CONCAT(COALESCE(column_name, '<expression>'), ':',
                        COALESCE(CAST(sub_part AS CHAR), 'full'), ':', COALESCE(collation, ''))
                        ORDER BY seq_in_index))
                FROM information_schema.statistics WHERE table_schema = ?
                GROUP BY table_name, index_name, non_unique, index_type, is_visible
                """), Set.of("payments|primary|0|BTREE|YES|id:full:A",
                "payments|uk_payment_order|0|BTREE|YES|order_id:full:A",
                "payments|secondary|0|BTREE|YES|provider_reference:full:A",
                "payment_outbox|primary|0|BTREE|YES|id:full:A",
                "payment_outbox|secondary|0|BTREE|YES|payment_id:full:A"));

        requireMatch("foreign keys or check constraints", rows(connection, catalog, """
                SELECT constraint_name FROM information_schema.table_constraints
                WHERE constraint_schema = ? AND constraint_type NOT IN ('PRIMARY KEY', 'UNIQUE')
                """), Set.of());
        requireMatch("triggers", rows(connection, catalog, """
                SELECT trigger_name FROM information_schema.triggers WHERE trigger_schema = ?
                """), Set.of());
    }

    private static String column(String name, String type, boolean nullable) {
        return name + "|" + type + (nullable ? "|YES" : "|NO") + "|<none>|";
    }

    private static Set<String> rows(Connection connection, String catalog, String sql) throws SQLException {
        try (var statement = connection.prepareStatement(sql)) {
            statement.setString(1, catalog);
            try (ResultSet results = statement.executeQuery()) {
                Set<String> values = new HashSet<>();
                while (results.next()) {
                    if (!values.add(results.getString(1))) {
                        throw new IllegalStateException("Duplicate entries in Payment schema metadata");
                    }
                }
                return values;
            }
        }
    }

    private static void requireMatch(String category, Set<String> actual, Set<String> expected) {
        if (!expected.equals(actual)) {
            throw new IllegalStateException("Existing Payment schema differs at version 2: " + category);
        }
    }
}
