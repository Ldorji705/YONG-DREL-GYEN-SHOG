package com.yongdrel.payment_service.adapter.in.web;

import com.yongdrel.payment_service.application.port.EventOwnershipVerificationPort;
import com.yongdrel.payment_service.application.port.EventOwnershipVerificationRequest;
import com.yongdrel.payment_service.application.service.PaymentApplicationService;
import com.yongdrel.payment_service.domain.model.PaymentStatus;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.http.*;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.server.ResponseStatusException;

import javax.imageio.ImageIO;
import javax.imageio.stream.MemoryCacheImageInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.util.UUID;

@RestController
@RequestMapping("/api/payments")
public class PaymentQrController {
    private static final int MAX_BYTES = 512 * 1024;
    private final JdbcTemplate jdbc;
    private final EventOwnershipVerificationPort ownership;
    private final PaymentApplicationService payments;

    public PaymentQrController(JdbcTemplate jdbc, EventOwnershipVerificationPort ownership,
                               PaymentApplicationService payments) {
        this.jdbc = jdbc;
        this.ownership = ownership;
        this.payments = payments;
    }

    @PostMapping(value = "/events/{eventId}/payment-qr", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @ResponseStatus(HttpStatus.CREATED)
    public void upload(@PathVariable UUID eventId, @RequestParam UUID tenantId,
                       @RequestParam("file") MultipartFile file, @AuthenticationPrincipal Jwt jwt) {
        UUID organizer = subject(jwt, "ORGANIZER");
        if (!ownership.ownsEvent(new EventOwnershipVerificationRequest(eventId, organizer, tenantId))) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Event ownership required");
        }
        byte[] image = normalize(file);
        try {
            jdbc.update("INSERT INTO event_payment_qr (event_id, image_png) VALUES (UUID_TO_BIN(?), ?)",
                    eventId.toString(), image);
        } catch (DuplicateKeyException exception) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "This event already has a payment QR");
        }
    }

    @GetMapping("/{paymentId}/payment-qr")
    public ResponseEntity<byte[]> get(@PathVariable UUID paymentId, @AuthenticationPrincipal Jwt jwt) {
        var payment = payments.getPayment(paymentId, subject(jwt, "USER"));
        if (payment.status() != PaymentStatus.PENDING) throw new ResponseStatusException(HttpStatus.NOT_FOUND);
        byte[] image = jdbc.query("SELECT image_png FROM event_payment_qr WHERE event_id = UUID_TO_BIN(?)",
                (row, i) -> row.getBytes(1), payment.lotteryEventId().toString())
                .stream().findFirst().orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));
        return ResponseEntity.ok().cacheControl(CacheControl.noStore())
                .contentType(MediaType.IMAGE_PNG).header("X-Content-Type-Options", "nosniff").body(image);
    }

    private static UUID subject(Jwt jwt, String role) {
        if (jwt == null) throw new ResponseStatusException(HttpStatus.UNAUTHORIZED);
        if (!role.equals(jwt.getClaimAsString("role"))) throw new ResponseStatusException(HttpStatus.FORBIDDEN);
        try {
            return UUID.fromString(jwt.getSubject());
        } catch (IllegalArgumentException | NullPointerException exception) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED);
        }
    }

    private static byte[] normalize(MultipartFile file) {
        if (!file.isEmpty() && file.getSize() <= MAX_BYTES) {
            try (var raw = file.getInputStream(); var input = new MemoryCacheImageInputStream(raw);
                 var output = new ByteArrayOutputStream()) {
                var readers = ImageIO.getImageReaders(input);
                if (readers.hasNext()) {
                    var reader = readers.next();
                    try {
                        if ("png".equalsIgnoreCase(reader.getFormatName()) || "jpeg".equalsIgnoreCase(reader.getFormatName())) {
                            reader.setInput(input, true, true);
                            if (reader.getWidth(0) <= 1024 && reader.getHeight(0) <= 1024
                                    && ImageIO.write(reader.read(0), "png", output) && output.size() <= MAX_BYTES) {
                                return output.toByteArray();
                            }
                        }
                    } finally {
                        reader.dispose();
                    }
                }
            } catch (IOException exception) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Unreadable payment QR image");
            }
        }
        throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Use a PNG or JPEG up to 512 KB and 1024 × 1024 pixels");
    }
}
