package com.yongdrel.payment_qr_service.adapter.in.web;

import com.yongdrel.payment_qr_service.function.PaymentQrFunction;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.function.Function;

@RestController
@RequestMapping("/internal/functions")
public class PaymentQrHttpController {
    private final Function<PaymentQrFunction.PaymentQrRequest,
            PaymentQrFunction.PaymentQrResponse> function;
    private final byte[] apiKey;

    public PaymentQrHttpController(
            @Qualifier("generatePaymentQr")
            Function<PaymentQrFunction.PaymentQrRequest,
                    PaymentQrFunction.PaymentQrResponse> function,
            @Value("${app.internal.api-key:}") String configuredKey) {
        if (configuredKey == null || configuredKey.isBlank()) {
            throw new IllegalStateException("Payment QR internal API key is required");
        }
        this.function = function;
        apiKey = configuredKey.getBytes(StandardCharsets.UTF_8);
    }

    @PostMapping("/payment-qr")
    public PaymentQrFunction.PaymentQrResponse generate(
            @RequestHeader(value = "X-Internal-API-Key", required = false) String providedKey,
            @RequestBody PaymentQrFunction.PaymentQrRequest request) {
        if (providedKey == null || !MessageDigest.isEqual(
                apiKey, providedKey.getBytes(StandardCharsets.UTF_8))) {
            throw new ResponseStatusException(
                    HttpStatus.UNAUTHORIZED, "Invalid internal credentials");
        }
        return function.apply(request);
    }
}
