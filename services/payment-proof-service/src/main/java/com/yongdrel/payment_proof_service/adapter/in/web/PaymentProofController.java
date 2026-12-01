package com.yongdrel.payment_proof_service.adapter.in.web;

import com.yongdrel.payment_proof_service.adapter.out.persistence.PaymentProofEntity;
import com.yongdrel.payment_proof_service.application.service.PaymentProofService;
import jakarta.validation.constraints.NotBlank;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.server.ResponseStatusException;

import java.time.Instant;
import java.util.UUID;

@RestController
@RequestMapping("/api/payment-proofs")
public class PaymentProofController {
    private final PaymentProofService service;

    public PaymentProofController(PaymentProofService service) {
        this.service = service;
    }

    @PostMapping(consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public Response submit(@RequestPart UUID orderId, @RequestPart @NotBlank String idempotencyKey,
            @RequestPart MultipartFile file, @AuthenticationPrincipal Jwt jwt) {
        return Response.of(service.submit(orderId, subject(jwt), idempotencyKey, file));
    }

    @GetMapping("/{id}/download")
    public ResponseEntity<byte[]> download(@PathVariable UUID id, @AuthenticationPrincipal Jwt jwt) {
        return ResponseEntity.ok().contentType(MediaType.APPLICATION_OCTET_STREAM)
                .body(service.read(id, subject(jwt), organizer(jwt), jwt.getTokenValue()));
    }

    @PatchMapping("/{id}")
    public Response verify(@PathVariable UUID id, @RequestParam boolean accepted, @AuthenticationPrincipal Jwt jwt) {
        if (!organizer(jwt)) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Organizer role required");
        }
        return Response.of(service.verify(id, subject(jwt), jwt.getTokenValue(), accepted));
    }

    private static UUID subject(Jwt jwt) {
        return UUID.fromString(jwt.getSubject());
    }

    private static boolean organizer(Jwt jwt) {
        return "ORGANIZER".equals(jwt.getClaimAsString("role"));
    }

    public record Response(UUID id, UUID orderId, UUID userId, UUID tenantId, String filename, String mimeType,
                           String checksum, String status, Instant submittedAt) {
        static Response of(PaymentProofEntity proof) {
            return new Response(proof.getId(), proof.getOrderId(), proof.getUserId(), proof.getTenantId(),
                    proof.getFilename(), proof.getMimeType(), proof.getChecksum(), proof.getStatus().name(),
                    proof.getSubmittedAt());
        }
    }
}
