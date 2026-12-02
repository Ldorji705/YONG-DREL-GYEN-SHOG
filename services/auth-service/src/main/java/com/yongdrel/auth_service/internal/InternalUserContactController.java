package com.yongdrel.authservice.internal;

import com.yongdrel.authservice.user.AuthUserRepository;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.List;
import java.util.UUID;

/** Lets the notification service resolve a user's email address. Service-to-service only. */
@RestController
@RequestMapping("/internal/users")
public class InternalUserContactController {
    private final AuthUserRepository users;
    private final byte[] key;

    public InternalUserContactController(AuthUserRepository users,
            @Value("${app.internal.user-contact-api-key:}") String key) {
        this.users = users;
        this.key = key == null ? new byte[0] : key.getBytes(StandardCharsets.UTF_8);
    }

    @GetMapping("/{id}/contact")
    public Contact contact(@PathVariable UUID id,
            @RequestHeader(value = "X-Internal-API-Key", required = false) String provided) {
        requireKey(provided);
        return users.findById(id).map(user -> new Contact(user.getId(), user.getEmail()))
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "User not found"));
    }

    /** Batch name lookup for services that show winners to the organizer who owns the draw. */
    @GetMapping("/names")
    public List<Name> names(@RequestParam List<UUID> ids,
            @RequestHeader(value = "X-Internal-API-Key", required = false) String provided) {
        requireKey(provided);
        if (ids.size() > 200) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Too many ids");
        }
        return users.findAllById(ids).stream()
                .map(user -> new Name(user.getId(), user.getFullName(), user.getEmail()))
                .toList();
    }

    private void requireKey(String provided) {
        if (key.length == 0 || provided == null
                || !MessageDigest.isEqual(key, provided.getBytes(StandardCharsets.UTF_8))) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Invalid internal credentials");
        }
    }

    public record Contact(UUID id, String email) {}
    public record Name(UUID id, String fullName, String email) {}
}
