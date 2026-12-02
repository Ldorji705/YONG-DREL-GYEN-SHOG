package com.yongdrel.order_service.adapter.in.web;

import com.yongdrel.order_service.adapter.out.persistence.OrderEntity;
import com.yongdrel.order_service.adapter.out.tenant.TenantOwnershipClient;
import com.yongdrel.order_service.application.service.OrderApplicationService;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/orders")
public class OrderController {
    private final OrderApplicationService service;
    private final TenantOwnershipClient tenantOwnership;

    public OrderController(OrderApplicationService service, TenantOwnershipClient tenantOwnership) {
        this.service = service;
        this.tenantOwnership = tenantOwnership;
    }

    @PostMapping
    public ResponseEntity<Response> create(@Valid @RequestBody CreateRequest request, @AuthenticationPrincipal Jwt jwt) {
        OrderEntity order = service.create(UUID.fromString(jwt.getSubject()), request.reservationId());
        return ResponseEntity.status(HttpStatus.CREATED).body(Response.of(order));
    }

    @GetMapping("/me")
    public List<Response> own(@AuthenticationPrincipal Jwt jwt) {
        return service.own(UUID.fromString(jwt.getSubject())).stream().map(Response::of).toList();
    }

    @GetMapping("/tenant")
    public List<Response> tenant(@RequestParam(required = false) UUID tenantId, @AuthenticationPrincipal Jwt jwt) {
        return service.tenant(verifiedTenant(tenantId, jwt)).stream().map(Response::of).toList();
    }

    @GetMapping("/tenant/summary")
    public OrderApplicationService.TenantSummary tenantSummary(
            @RequestParam(required = false) UUID tenantId, @AuthenticationPrincipal Jwt jwt) {
        return service.tenantSummary(verifiedTenant(tenantId, jwt));
    }

    @PostMapping("/{id}/payment-proof")
    public Response submit(@PathVariable UUID id, @Valid @RequestBody ProofRequest request,
            @AuthenticationPrincipal Jwt jwt) {
        return Response.of(service.submitProofForBuyer(id, UUID.fromString(jwt.getSubject()), request.proofReference()));
    }

    @PostMapping("/{id}/confirm")
    public Response confirm(@PathVariable UUID id, @RequestParam(required = false) UUID tenantId,
            @AuthenticationPrincipal Jwt jwt) {
        return Response.of(service.confirmedOrder(id, verifiedTenant(tenantId, jwt)));
    }

    @PostMapping("/{id}/fail")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void fail(@PathVariable UUID id, @AuthenticationPrincipal Jwt jwt) {
        service.failForBuyer(id, UUID.fromString(jwt.getSubject()));
    }

    private UUID verifiedTenant(UUID requestedTenantId, Jwt jwt) {
        if (!"ORGANIZER".equals(jwt.getClaimAsString("role"))) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Organizer role required");
        }
        UUID tenantId = requestedTenantId;
        if (tenantId == null) {
            try {
                String legacyTenant = jwt.getClaimAsString("tenant_id");
                tenantId = legacyTenant == null ? null : UUID.fromString(legacyTenant);
            } catch (IllegalArgumentException ex) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Invalid tenant ID");
            }
        }
        if (tenantId == null) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Tenant ID is required");
        }
        tenantOwnership.requireOwnership(tenantId, UUID.fromString(jwt.getSubject()), jwt.getTokenValue());
        return tenantId;
    }

    public record CreateRequest(@NotNull UUID reservationId) {}
    public record ProofRequest(@NotBlank String proofReference) {}
    public record Response(UUID id, UUID userId, UUID tenantId, UUID eventId, UUID reservationId,
                           String status, Instant createdAt, int quantity, java.math.BigDecimal totalAmount,
                           String currency, String eventTitle, Instant expiresAt) {
        static Response of(OrderEntity order) {
            return new Response(order.getId(), order.getUserId(), order.getTenantId(), order.getEventId(),
                    order.getReservationId(), order.getStatus().name(), order.getCreatedAt(), order.getQuantity(),
                    order.getAmount(), order.getCurrency(), order.getEventTitle(), order.getExpiresAt());
        }
    }
}
