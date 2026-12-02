package com.yongdrel.ticket_issuance_service.integration;

import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.testcontainers.mysql.MySQLContainer;

import java.nio.ByteBuffer;
import java.sql.DriverManager;
import java.sql.SQLException;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

/** Existing databases: ticket numbers stop being globally unique and become unique per event; old tickets are kept. */
class TicketNumberMigrationIntegrationTest {
    private static final MySQLContainer MYSQL = new MySQLContainer("mysql:8.4");
    private static final UUID EVENT_A = UUID.randomUUID();
    private static final UUID EVENT_B = UUID.randomUUID();

    @BeforeAll
    static void migrateExistingSchema() throws Exception {
        MYSQL.start();
        try (var connection = DriverManager.getConnection(MYSQL.getJdbcUrl(), MYSQL.getUsername(), MYSQL.getPassword());
             var statement = connection.createStatement()) {
            // Shape of the live table: a named unique key plus a Hibernate-generated one on ticket_number.
            statement.execute("""
                    CREATE TABLE tickets (
                      id BINARY(16) NOT NULL PRIMARY KEY, ticket_number VARCHAR(255) NOT NULL,
                      event_id BINARY(16) NOT NULL, order_id BINARY(16) NOT NULL, user_id BINARY(16) NOT NULL,
                      ticket_index INT NOT NULL, status VARCHAR(32) NOT NULL, issued_at DATETIME(6) NOT NULL,
                      UNIQUE KEY uk_ticket_number (ticket_number),
                      UNIQUE KEY UK_generated_by_hibernate (ticket_number),
                      UNIQUE KEY uk_order_ticket_index (order_id, ticket_index))""");
            insert(connection, "YG-OLDRANDOMNUMBER", EVENT_A, 1);
        }
        Flyway.configure().dataSource(MYSQL.getJdbcUrl(), MYSQL.getUsername(), MYSQL.getPassword())
                .locations("classpath:db/migration").baselineOnMigrate(true).baselineVersion("0").load().migrate();
    }

    @AfterAll
    static void stop() {
        MYSQL.stop();
    }

    @Test
    void sameNumberIsAllowedInDifferentEventsButNotTwiceInOneEvent() throws Exception {
        try (var connection = DriverManager.getConnection(MYSQL.getJdbcUrl(), MYSQL.getUsername(), MYSQL.getPassword())) {
            try (var count = connection.createStatement().executeQuery("SELECT COUNT(*) FROM tickets WHERE ticket_number = 'YG-OLDRANDOMNUMBER'")) {
                count.next();
                assertEquals(1, count.getInt(1), "existing tickets are preserved");
            }
            insert(connection, "YG-001", EVENT_A, 2);
            insert(connection, "YG-001", EVENT_B, 3);
            assertThrows(SQLException.class, () -> insert(connection, "YG-001", EVENT_A, 4));
            try (var table = connection.createStatement().executeQuery("SELECT COUNT(*) FROM ticket_event_sequence")) {
                table.next();
                assertEquals(0, table.getInt(1));
            }
        }
    }

    private static void insert(java.sql.Connection connection, String number, UUID event, int index) throws SQLException {
        try (var insert = connection.prepareStatement("""
                INSERT INTO tickets (id, ticket_number, event_id, order_id, user_id, ticket_index, status, issued_at)
                VALUES (?, ?, ?, ?, ?, ?, 'ISSUED', NOW(6))""")) {
            insert.setBytes(1, bytes(UUID.randomUUID()));
            insert.setString(2, number);
            insert.setBytes(3, bytes(event));
            insert.setBytes(4, bytes(UUID.randomUUID()));
            insert.setBytes(5, bytes(UUID.randomUUID()));
            insert.setInt(6, index);
            insert.executeUpdate();
        }
    }

    private static byte[] bytes(UUID id) {
        return ByteBuffer.allocate(16).putLong(id.getMostSignificantBits()).putLong(id.getLeastSignificantBits()).array();
    }
}
