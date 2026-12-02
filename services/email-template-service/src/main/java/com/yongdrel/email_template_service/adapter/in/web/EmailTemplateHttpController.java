package com.yongdrel.email_template_service.adapter.in.web;

import com.yongdrel.email_template_service.function.EmailTemplateFunction;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.function.Function;

@RestController
@RequestMapping("/internal/functions/email-template")
public class EmailTemplateHttpController {
    private final Function<EmailTemplateFunction.EmailRequest,
            EmailTemplateFunction.EmailResponse> function;
    private final byte[] apiKey;

    public EmailTemplateHttpController(
            @Qualifier("renderEmailTemplate")
            Function<EmailTemplateFunction.EmailRequest,
                    EmailTemplateFunction.EmailResponse> function,
            @Value("${app.internal.api-key:}") String configuredKey) {
        if (configuredKey == null || configuredKey.isBlank()) {
            throw new IllegalStateException("Email template internal API key is required");
        }
        this.function = function;
        apiKey = configuredKey.getBytes(StandardCharsets.UTF_8);
    }

    @PostMapping(value = "/render", consumes = MediaType.APPLICATION_JSON_VALUE,
            produces = MediaType.APPLICATION_JSON_VALUE)
    public EmailTemplateFunction.EmailResponse render(
            @RequestHeader(value = "X-Internal-API-Key", required = false) String providedKey,
            @RequestBody EmailTemplateFunction.EmailRequest request) {
        if (providedKey == null || !MessageDigest.isEqual(
                apiKey, providedKey.getBytes(StandardCharsets.UTF_8))) {
            throw new ResponseStatusException(
                    HttpStatus.UNAUTHORIZED, "Invalid internal credentials");
        }
        return function.apply(request);
    }
}
