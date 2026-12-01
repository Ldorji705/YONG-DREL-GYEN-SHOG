package com.yongdrel.payment_service.adapter.in.web;

import com.yongdrel.payment_service.application.port.EventOwnershipVerificationPort;
import com.yongdrel.payment_service.application.port.EventOwnershipVerificationRequest;
import com.yongdrel.payment_service.application.service.PaymentApplicationService;
import org.junit.jupiter.api.Test;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.server.ResponseStatusException;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class PaymentQrControllerTest {
    private final JdbcTemplate jdbc = mock(JdbcTemplate.class);
    private final EventOwnershipVerificationPort ownership = mock(EventOwnershipVerificationPort.class);
    private final PaymentApplicationService payments = mock(PaymentApplicationService.class);
    private final PaymentQrController controller = new PaymentQrController(jdbc, ownership, payments);
    private final UUID event = UUID.randomUUID(), tenant = UUID.randomUUID(), user = UUID.randomUUID();

    @Test
    void rejectsNonOwnerBeforeStorage() {
        assertEquals(403, assertThrows(ResponseStatusException.class,
                () -> controller.upload(event, tenant, image(), jwt("ORGANIZER"))).getStatusCode().value());
        verifyNoInteractions(jdbc);
    }

    @Test
    void rejectsInvalidImageAndDuplicateQr() throws Exception {
        when(ownership.ownsEvent(new EventOwnershipVerificationRequest(event, user, tenant))).thenReturn(true);
        assertEquals(400, assertThrows(ResponseStatusException.class,
                () -> controller.upload(event, tenant, new MockMultipartFile("file", new byte[]{1}), jwt("ORGANIZER")))
                .getStatusCode().value());
        String insert = "INSERT INTO event_payment_qr (event_id, image_png) VALUES (UUID_TO_BIN(?), ?)";
        when(jdbc.update(eq(insert), eq(event.toString()), any(byte[].class))).thenReturn(1)
                .thenThrow(new DuplicateKeyException("already exists"));
        controller.upload(event, tenant, image(), jwt("ORGANIZER"));
        assertEquals(409, assertThrows(ResponseStatusException.class,
                () -> controller.upload(event, tenant, image(), jwt("ORGANIZER"))).getStatusCode().value());
    }

    @Test
    void onlyAuthorizedBuyerCanReachQrLookup() {
        UUID payment = UUID.randomUUID();
        assertEquals(403, assertThrows(ResponseStatusException.class,
                () -> controller.get(payment, jwt("ORGANIZER"))).getStatusCode().value());
        when(payments.getPayment(payment, user)).thenThrow(new ResponseStatusException(org.springframework.http.HttpStatus.NOT_FOUND));
        assertEquals(404, assertThrows(ResponseStatusException.class,
                () -> controller.get(payment, jwt("USER"))).getStatusCode().value());
        verifyNoInteractions(jdbc);
    }

    @Test
    void buyerReadsPngForTheirPendingPaymentEvent() {
        UUID payment = UUID.randomUUID();
        when(payments.getPayment(payment, user)).thenReturn(new com.yongdrel.payment_service.dto.PaymentResponse(
                payment, UUID.randomUUID(), event, user, 1, java.math.BigDecimal.ONE, "BTN",
                com.yongdrel.payment_service.domain.model.PaymentStatus.PENDING, null, null, null));
        byte[] png = {1, 2, 3};
        when(jdbc.query(eq("SELECT image_png FROM event_payment_qr WHERE event_id = UUID_TO_BIN(?)"),
                org.mockito.ArgumentMatchers.<org.springframework.jdbc.core.RowMapper<byte[]>>any(),
                eq(event.toString()))).thenReturn(java.util.List.of(png));
        var response = controller.get(payment, jwt("USER"));
        assertEquals(org.springframework.http.MediaType.IMAGE_PNG, response.getHeaders().getContentType());
        assertArrayEquals(png, response.getBody());
    }

    private Jwt jwt(String role) {
        return Jwt.withTokenValue("fixture").header("alg", "RS256").subject(user.toString()).claim("role", role).build();
    }

    private static MockMultipartFile image() throws Exception {
        var output = new ByteArrayOutputStream();
        ImageIO.write(new BufferedImage(16, 16, BufferedImage.TYPE_INT_RGB), "png", output);
        return new MockMultipartFile("file", "qr.png", "image/png", output.toByteArray());
    }
}
