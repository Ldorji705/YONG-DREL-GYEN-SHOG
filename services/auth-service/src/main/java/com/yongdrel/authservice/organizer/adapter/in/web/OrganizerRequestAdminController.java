package com.yongdrel.authservice.organizer.adapter.in.web;

import com.yongdrel.authservice.organizer.application.port.in.OrganizerRequestUseCase;
import com.yongdrel.authservice.organizer.domain.OrganizerApplication;
import com.yongdrel.authservice.organizer.domain.OrganizerApplicationStatus;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Size;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/admin/organizer-requests")
public class OrganizerRequestAdminController {
    private final OrganizerRequestUseCase requests;

    public OrganizerRequestAdminController(OrganizerRequestUseCase requests) {
        this.requests = requests;
    }

    @GetMapping
    public RequestPageResponse list(
            @RequestParam(defaultValue = "PENDING") OrganizerApplicationStatus status,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size,
            @RequestParam(required = false) String email
    ) {
        var result = requests.list(status, email, page, size);
        return new RequestPageResponse(
                result.items().stream().map(RequestItem::from).toList(),
                result.page(), result.size(), result.totalElements(),
                result.totalPages(), result.hasNext()
        );
    }

    @PostMapping("/{id}/approve")
    public RequestItem approve(
            @PathVariable UUID id,
            @AuthenticationPrincipal Jwt jwt
    ) {
        return RequestItem.from(requests.approve(id, actorId(jwt)));
    }

    @PostMapping("/{id}/reject")
    public RequestItem reject(
            @PathVariable UUID id,
            @AuthenticationPrincipal Jwt jwt,
            @Valid @RequestBody(required = false) RejectRequest request
    ) {
        return RequestItem.from(requests.reject(
                id, actorId(jwt), request == null ? null : request.reason()));
    }

    private static UUID actorId(Jwt jwt) {
        try {
            return UUID.fromString(jwt.getSubject());
        } catch (IllegalArgumentException exception) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Invalid administrator identity");
        }
    }

    public record RejectRequest(@Size(max = 500) String reason) {
    }

    public record RequestPageResponse(
            List<RequestItem> items,
            int page,
            int size,
            long totalElements,
            int totalPages,
            boolean hasNext
    ) {
    }

    public record RequestItem(
            UUID id,
            String email,
            String fullName,
            String organizationName,
            String organizationType,
            String contactNumber,
            String organizationDescription,
            OrganizerApplicationStatus status,
            Instant requestedAt,
            Instant reviewedAt,
            String rejectionReason
    ) {
        static RequestItem from(OrganizerApplication application) {
            return new RequestItem(
                    application.id(), application.email(), application.fullName(),
                    application.organizationName(), application.organizationType(),
                    application.contactNumber(), application.organizationDescription(),
                    application.status(), application.submittedAt(), application.reviewedAt(),
                    application.rejectionReason()
            );
        }
    }
}
