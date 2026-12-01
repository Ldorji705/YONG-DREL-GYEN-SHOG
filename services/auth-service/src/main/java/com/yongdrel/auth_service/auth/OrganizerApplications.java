package com.yongdrel.authservice.auth;

import com.yongdrel.authservice.user.AuthUserRepository;
import com.yongdrel.authservice.user.UserRole;
import jakarta.validation.constraints.*;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Locale;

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

    public record ReviewItem(String email, String fullName, String organizationName,
                             String organizationType, String contactNumber, String organizationDescription, Status status) {}

    public record Decision(@NotBlank @Email @Size(max = 254) String email, @NotNull Boolean approved) {}

    private final JdbcTemplate jdbc;
    private final AuthService auth;
    private final AuthUserRepository users;

    public OrganizerApplications(JdbcTemplate jdbc, AuthService auth, AuthUserRepository users) {
        this.jdbc = jdbc;
        this.auth = auth;
        this.users = users;
    }

    @Transactional
    public void apply(Application request) {
        if (request.password().getBytes(StandardCharsets.UTF_8).length > 72) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Password exceeds 72 bytes");
        }
        auth.register(new RegisterRequest(request.email(), request.password()));
        jdbc.update("""
                INSERT INTO organizer_applications
                    (email, full_name, organization_name, organization_type, contact_number, organization_description, status)
                VALUES (?, ?, ?, ?, ?, '', 'PENDING')
                """, normalize(request.email()), request.fullName().trim(), request.organizationName().trim(),
                request.organizationType().trim(), request.contactNumber().trim());
    }

    public Status status(String email) {
        return lookup(normalize(email), false);
    }

    public List<ReviewItem> pending() {
        return jdbc.query("""
                SELECT email, full_name, organization_name, organization_type, contact_number, organization_description, status
                FROM organizer_applications WHERE status = 'PENDING' ORDER BY submitted_at, email LIMIT 100
                """, (row, index) -> new ReviewItem(row.getString(1), row.getString(2), row.getString(3),
                row.getString(4), row.getString(5), row.getString(6), Status.valueOf(row.getString(7))));
    }

    @Transactional
    public void decide(Decision request) {
        String email = normalize(request.email());
        Status current = lookup(email, true);
        if (current == null) throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Application not found");
        Status target = request.approved() ? Status.APPROVED : Status.REJECTED;
        if (current == target) return;
        if (current != Status.PENDING) throw new ResponseStatusException(HttpStatus.CONFLICT, "Application already reviewed");
        var user = users.findByEmail(email)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.CONFLICT, "Applicant account missing"));
        if (user.getRole() != UserRole.USER) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Applicant role changed");
        }
        if (target == Status.APPROVED) user.setRole(UserRole.ORGANIZER);
        jdbc.update("UPDATE organizer_applications SET status = ?, reviewed_at = CURRENT_TIMESTAMP(6) WHERE email = ?",
                target.name(), email);
    }

    @Transactional
    public void provisionLegacy(String email) {
        if (lookup(normalize(email), true) != null) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Use application review for this account");
        }
        auth.provisionOrganizer(email);
    }

    private Status lookup(String email, boolean lock) {
        return jdbc.query("SELECT status FROM organizer_applications WHERE email = ?" + (lock ? " FOR UPDATE" : ""),
                (row, index) -> Status.valueOf(row.getString(1)), email).stream().findFirst().orElse(null);
    }

    private static String normalize(String email) {
        return email.trim().toLowerCase(Locale.ROOT);
    }
}
