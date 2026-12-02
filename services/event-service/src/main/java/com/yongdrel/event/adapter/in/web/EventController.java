package com.yongdrel.event.adapter.in.web;

import com.yongdrel.event.adapter.in.web.dto.EventRequest;
import com.yongdrel.event.adapter.out.persistence.EventEntity;
import com.yongdrel.event.adapter.out.persistence.EventRepository;
import com.yongdrel.event.application.service.EventApplicationService;
import com.yongdrel.event.application.service.TenantOwnershipClient;

import jakarta.validation.Valid;

import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/events")
public class EventController {

    private final EventApplicationService service;
    private final EventRepository repository;
    private final TenantOwnershipClient tenantOwnershipClient;

    public EventController(
            EventApplicationService service,
            EventRepository repository,
            TenantOwnershipClient tenantOwnershipClient) {
        this.service = service;
        this.repository = repository;
        this.tenantOwnershipClient = tenantOwnershipClient;
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public EventEntity create(
            @AuthenticationPrincipal Jwt jwt,
            @Valid @RequestBody EventRequest request) {

        tenantOwnershipClient.verifyOwnership(
                request.tenantId(),
                jwt.getTokenValue()
        );

        return service.create(
                request,
                jwt.getSubject(),
                request.tenantId()
        );
    }

    @GetMapping
    public List<EventEntity> list(
            @AuthenticationPrincipal Jwt jwt,
            @RequestParam UUID tenantId) {

        tenantOwnershipClient.verifyOwnership(
                tenantId,
                jwt.getTokenValue()
        );

        return repository.findByTenantId(tenantId);
    }

    @GetMapping("/{id}")
    public EventEntity get(
            @PathVariable UUID id,
            @AuthenticationPrincipal Jwt jwt) {

        EventEntity event = service.findById(id);
        verifyEventOwnership(event, jwt);

        return event;
    }

    @PutMapping("/{id}")
    public EventEntity update(
            @PathVariable UUID id,
            @AuthenticationPrincipal Jwt jwt,
            @Valid @RequestBody EventRequest request) {

        EventEntity existing = service.findById(id);
        verifyEventOwnership(existing, jwt);

        if (!existing.getTenantId().equals(request.tenantId())) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "Cannot change an event's tenant"
            );
        }

        return service.update(
                id,
                request,
                jwt.getSubject()
        );
    }

    /**
     * Events are never deleted: their tickets, payments, draws and audit trail must stay
     * verifiable. Organizers complete (or cancel) an event instead.
     */
    @DeleteMapping("/{id}")
    public void delete(@PathVariable UUID id) {
        throw new ResponseStatusException(
                HttpStatus.METHOD_NOT_ALLOWED,
                "Events cannot be deleted. Mark the event as completed instead."
        );
    }

    @PostMapping("/{id}/complete")
    public EventEntity complete(
            @PathVariable UUID id,
            @AuthenticationPrincipal Jwt jwt) {

        EventEntity existing = service.findById(id);
        verifyEventOwnership(existing, jwt);

        return service.complete(id, jwt.getSubject());
    }

    private void verifyEventOwnership(EventEntity event, Jwt jwt) {
        if (event.getTenantId() == null) {
            throw new ResponseStatusException(
                    HttpStatus.FORBIDDEN,
                    "Legacy event has no tenant"
            );
        }

        tenantOwnershipClient.verifyOwnership(
                event.getTenantId(),
                jwt.getTokenValue()
        );
    }
}
