package com.yongdrel.authservice.auth;

import com.yongdrel.authservice.user.UserRole;
import jakarta.validation.Valid;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

import java.util.Map;

@RestController
@RequestMapping("/api/auth")
public class OrganizerApplicationController {
    private final OrganizerApplications applications;
    private final AuthService auth;

    public OrganizerApplicationController(OrganizerApplications applications, AuthService auth) {
        this.applications = applications;
        this.auth = auth;
    }

    @PostMapping("/organizer-applications")
    @ResponseStatus(HttpStatus.CREATED)
    public Map<String, String> apply(@Valid @RequestBody OrganizerApplications.Application request) {
        try {
            applications.apply(request);
        } catch (DataIntegrityViolationException exception) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Email already registered");
        }
        return Map.of("status", "PENDING");
    }

    @PostMapping("/organizer-login")
    public ResponseEntity<?> login(@Valid @RequestBody LoginRequest request) {
        var user = auth.authenticate(request);
        if (user.getRole() == UserRole.ORGANIZER) {
            return ResponseEntity.ok(auth.issueToken(user));
        }
        var status = applications.status(user.getEmail());
        return ResponseEntity.status(HttpStatus.FORBIDDEN)
                .body(Map.of("status", status == null ? "INELIGIBLE" : status.name()));
    }
}
