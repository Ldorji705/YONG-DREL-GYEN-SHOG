package com.yongdrel.email_template_service.adapter.in.web;

import com.yongdrel.email_template_service.function.EmailTemplateFunction;
import org.junit.jupiter.api.Test;

import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

class EmailTemplateHttpControllerTest {
    @Test
    void requiresInternalKeyAndDelegates() {
        var expected = new EmailTemplateFunction.EmailResponse("Welcome", "<p>Welcome</p>", "Welcome");
        var controller = new EmailTemplateHttpController(input -> expected, "secret");
        var request = new EmailTemplateFunction.EmailRequest(
                "REGISTRATION_WELCOME", "Recipient", "en", Map.of());

        assertSame(expected, controller.render("secret", request));
        assertThrows(org.springframework.web.server.ResponseStatusException.class,
                () -> controller.render("wrong", request));
    }
}
