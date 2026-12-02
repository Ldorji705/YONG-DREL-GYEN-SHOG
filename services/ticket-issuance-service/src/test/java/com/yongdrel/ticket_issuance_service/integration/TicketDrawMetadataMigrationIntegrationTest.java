package com.yongdrel.ticket_issuance_service.integration;

import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.testcontainers.mysql.MySQLContainer;

import java.sql.DriverManager;
import java.util.Set;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

class TicketDrawMetadataMigrationIntegrationTest {
    private static final MySQLContainer MYSQL = new MySQLContainer("mysql:8.4");
    private static UUID preservedTicket;

    @BeforeAll
    static void prepareExistingSchema() throws Exception {
        MYSQL.start();
        preservedTicket = UUID.randomUUID();
        try (var connection = DriverManager.getConnection(
                MYSQL.getJdbcUrl(), MYSQL.getUsername(), MYSQL.getPassword());
             var statement = connection.createStatement()) {
            statement.execute("CREATE TABLE tickets (id BINARY(16) NOT NULL PRIMARY KEY, draw_id BINARY(16) NULL)");
            try (var insert = connection.prepareStatement("INSERT INTO tickets (id) VALUES (?)")) {
                insert.setBytes(1, uuidBytes(preservedTicket));
                insert.executeUpdate();
            }
        }
        Flyway.configure().dataSource(MYSQL.getJdbcUrl(), MYSQL.getUsername(), MYSQL.getPassword())
                .locations("classpath:db/migration").baselineOnMigrate(true).baselineVersion("0").load().migrate();
    }

    @AfterAll
    static void stopContainer() {
        MYSQL.stop();
    }

    @Test
    void addsOnlyMissingColumnsAndPreservesExistingTickets() throws Exception {
        try (var connection = DriverManager.getConnection(
                MYSQL.getJdbcUrl(), MYSQL.getUsername(), MYSQL.getPassword());
             var statement = connection.createStatement()) {
            try (var columns = statement.executeQuery("""
                    SELECT column_name FROM information_schema.columns
                    WHERE table_schema = DATABASE() AND table_name = 'tickets'
                    """)) {
                Set<String> names = new java.util.HashSet<>();
                while (columns.next()) names.add(columns.getString(1));
                assertTrue(names.containsAll(Set.of("id", "draw_id", "draw_date", "draw_status")));
            }
            try (var table = statement.executeQuery("""
                    SELECT COUNT(*) FROM information_schema.tables
                    WHERE table_schema = DATABASE() AND table_name = 'ticket_event_draw_metadata'
                    """)) {
                assertTrue(table.next());
                assertEquals(1, table.getInt(1));
            }
            try (var rows = statement.executeQuery("SELECT COUNT(*) FROM tickets")) {
                assertTrue(rows.next());
                assertEquals(1, rows.getInt(1));
            }
            try (var rows = statement.executeQuery("SELECT id FROM tickets")) {
                assertTrue(rows.next());
                assertArrayEquals(uuidBytes(preservedTicket), rows.getBytes(1));
            }
        }
    }

    private static byte[] uuidBytes(UUID uuid) {
        return java.nio.ByteBuffer.allocate(16).putLong(uuid.getMostSignificantBits())
                .putLong(uuid.getLeastSignificantBits()).array();
    }
}
