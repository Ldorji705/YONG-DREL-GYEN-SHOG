package com.yongdrel.payment_qr_service.adapter.in.web;

import com.yongdrel.payment_qr_service.function.PaymentQrFunction;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicBoolean;

import static org.junit.jupiter.api.Assertions.*;

class PaymentQrHttpControllerTest {
    @Test
    void authenticatesThenInvokesFunction() {
        AtomicBoolean called = new AtomicBoolean();
        PaymentQrFunction.PaymentQrRequest request =
                new PaymentQrFunction.PaymentQrRequest(
                        UUID.randomUUID(), UUID.randomUUID(), UUID.randomUUID(),
                        BigDecimal.ONE, "BTN", "ref");
        var expected = new PaymentQrFunction.PaymentQrResponse(
                request.orderId(), "ref", "payload", "data:image/png;base64,",
                "Payee", "Instructions");
        var controller = new PaymentQrHttpController(
                input -> {
                    called.set(true);
                    return expected;
                }, "secret");

        assertSame(expected, controller.generate("secret", request));
        assertTrue(called.get());
        assertThrows(org.springframework.web.server.ResponseStatusException.class,
                () -> controller.generate("wrong", request));
    }
}
