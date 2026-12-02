package com.yongdrel.ticket_issuance_service.adapter.in.web;

import com.yongdrel.ticket_issuance_service.application.service.TicketIssuanceService;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.List;
import java.util.UUID;
import java.time.Instant;

@RestController
@RequestMapping("/internal/tickets")
public class InternalTicketController {

    private final TicketIssuanceService service;
    private final byte[] expectedKey;

    public InternalTicketController(
            TicketIssuanceService service,
            @Value("${app.internal.api-key}") String apiKey) {

        if (apiKey == null || apiKey.isBlank()) {
            throw new IllegalStateException(
                    "Internal API key must be configured"
            );
        }

        this.service = service;
        this.expectedKey = apiKey.getBytes(StandardCharsets.UTF_8);
    }

    @GetMapping("/eligible")
    public List<UUID> eligibleTickets(
            @RequestParam UUID eventId,
            @RequestHeader(
                    value = "X-Internal-API-Key",
                    required = false
            ) String suppliedKey) {

        authorize(suppliedKey);
        return service.getEligibleTicketIds(eventId);
    }

    @GetMapping("/draw-candidates")
    public List<TicketIssuanceService.DrawCandidate> drawCandidates(@RequestParam UUID eventId,
            @RequestHeader(value = "X-Internal-API-Key", required = false) String suppliedKey) {
        authorize(suppliedKey);
        return service.getDrawCandidates(eventId);
    }

    @GetMapping("/numbers")
    public List<TicketIssuanceService.TicketNumber> ticketNumbers(@RequestParam List<UUID> ids,
            @RequestHeader(value = "X-Internal-API-Key", required = false) String suppliedKey) {
        authorize(suppliedKey);
        if (ids.size() > 200) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Too many ticket ids");
        }
        return service.getTicketNumbers(ids);
    }

    @GetMapping("/user-events")
    public List<UUID> userEventIds(@RequestParam UUID userId,
            @RequestHeader(value = "X-Internal-API-Key", required = false) String suppliedKey) {
        authorize(suppliedKey);
        return service.getUserEventIds(userId);
    }

    public record DrawMetadataRequest(@NotNull UUID eventId, @NotNull UUID drawId,
            @NotNull Instant drawDate, @NotNull String status) {}

    @PutMapping("/draw-metadata")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void updateDrawMetadata(@Valid @RequestBody DrawMetadataRequest request,
            @RequestHeader(value = "X-Internal-API-Key", required = false) String suppliedKey) {
        authorize(suppliedKey);
        service.updateDrawMetadata(request.eventId(), request.drawId(), request.drawDate(), request.status());
    }

    private void authorize(String suppliedKey) {
        if (suppliedKey == null ||
                !MessageDigest.isEqual(
                        expectedKey,
                        suppliedKey.getBytes(StandardCharsets.UTF_8))) {

            throw new ResponseStatusException(
                    HttpStatus.UNAUTHORIZED,
                    "Invalid internal credentials"
            );
        }

    }
}
