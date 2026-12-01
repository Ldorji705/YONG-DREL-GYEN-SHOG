package com.yongdrel.authservice.auth;

import jakarta.validation.Valid;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;

@RestController
@RequestMapping("/internal/admin/organizers")
@ConditionalOnProperty(
        name = "app.organizer.provisioning.enabled",
        havingValue = "true"
)
public class OrganizerProvisioningController {

    private final OrganizerApplications applications;
    private final byte[] expectedKey;

    public OrganizerProvisioningController(
            OrganizerApplications applications,
            @Value("${app.organizer.provisioning.key}") String provisioningKey
    ) {
        if (provisioningKey == null || provisioningKey.isBlank()) {
            throw new IllegalStateException(
                    "Organizer provisioning key must be configured"
            );
        }

        this.applications = applications;
        this.expectedKey = provisioningKey.getBytes(StandardCharsets.UTF_8);
    }

    @PostMapping
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void provisionOrganizer(
            @RequestHeader(
                    value = "X-Admin-Provisioning-Key",
                    required = false
            ) String providedKey,
            @Valid @RequestBody OrganizerProvisioningRequest request
    ) {
        requireKey(providedKey);
        applications.provisionLegacy(request.email());
    }

    @GetMapping("/applications")
    public java.util.List<OrganizerApplications.ReviewItem> pending(
            @RequestHeader(value = "X-Admin-Provisioning-Key", required = false) String providedKey) {
        requireKey(providedKey);
        return applications.pending();
    }

    @PostMapping("/applications/decision")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void decide(@RequestHeader(value = "X-Admin-Provisioning-Key", required = false) String providedKey,
                       @Valid @RequestBody OrganizerApplications.Decision decision) {
        requireKey(providedKey);
        applications.decide(decision);
    }

    private void requireKey(String providedKey) {
        byte[] actualKey = providedKey == null
                ? new byte[0]
                : providedKey.getBytes(StandardCharsets.UTF_8);

        if (!MessageDigest.isEqual(expectedKey, actualKey)) {
            throw new ResponseStatusException(
                    HttpStatus.UNAUTHORIZED,
                    "Invalid provisioning credentials"
            );
        }


    }
}
