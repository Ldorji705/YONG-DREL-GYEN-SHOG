package com.yongdrel.authservice.auth;

import jakarta.validation.constraints.*;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.nio.charset.StandardCharsets;
import java.util.Locale;
import java.util.UUID;

@Service
public class OrganizerApplications {
    enum Status { PENDING, APPROVED, REJECTED }

    public record Application(@NotBlank @Size(max = 150) String fullName,
            @NotBlank @Email @Size(max = 254) String email,
            @NotBlank @Size(min = 12, max = 72) String password,
            @NotBlank @Size(max = 150) String organizationName,
            @NotBlank @Size(max = 80) String organizationType,
            @NotBlank @Pattern(regexp = "[+0-9() -]{5,32}") String contactNumber,
            @AssertTrue boolean terms) {}

    private final JdbcTemplate jdbc;
    private final AuthService auth;

    public OrganizerApplications(JdbcTemplate jdbc, AuthService auth) {
        this.jdbc = jdbc;
        this.auth = auth;
    }

    @Transactional
    public void apply(Application request) {
        if (request.password().getBytes(StandardCharsets.UTF_8).length > 72) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Password exceeds 72 bytes");
        }
        auth.register(new RegisterRequest(request.email(), request.password(), request.fullName()));
        jdbc.update("""
                INSERT INTO organizer_applications
                    (id, email, full_name, organization_name, organization_type, contact_number, organization_description, status)
                VALUES (UUID_TO_BIN(?), ?, ?, ?, ?, ?, '', 'PENDING')
                """, UUID.randomUUID().toString(), normalize(request.email()), request.fullName().trim(), request.organizationName().trim(),
                request.organizationType().trim(), request.contactNumber().trim());
    }

    public Status status(String email) {
        return lookup(normalize(email), false);
    }

    private Status lookup(String email, boolean lock) {
        return jdbc.query("SELECT status FROM organizer_applications WHERE email = ?" + (lock ? " FOR UPDATE" : ""),
                (row, index) -> Status.valueOf(row.getString(1)), email).stream().findFirst().orElse(null);
    }

    private static String normalize(String email) {
        return email.trim().toLowerCase(Locale.ROOT);
    }
}
