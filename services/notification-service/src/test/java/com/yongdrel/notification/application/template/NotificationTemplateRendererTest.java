package com.yongdrel.notification.application.template;

import com.yongdrel.notification.domain.model.NotificationTemplate;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

import java.util.Map;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.header;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.method;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;
import static org.springframework.http.HttpMethod.POST;

class NotificationTemplateRendererTest {
    @Test
    void callsProtectedEmailTemplateHttpAdapter() {
        RestClient.Builder builder = RestClient.builder();
        MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();
        server.expect(requestTo("http://email-template/internal/functions/email-template/render"))
                .andExpect(method(POST))
                .andExpect(header("X-Internal-API-Key", "internal-test-key"))
                .andRespond(withSuccess("""
                        {"subject":"Ticket confirmation","htmlBody":"<p>Ready</p>","plainTextBody":"Ready"}
                        """, MediaType.APPLICATION_JSON));

        var renderer = new NotificationTemplateRenderer(
                builder, "http://email-template", "internal-test-key");
        var result = renderer.render(
                NotificationTemplate.TICKET_CONFIRMATION,
                Map.of("orderId", "order-1"),
                UUID.randomUUID());

        assertEquals("Ticket confirmation", result.subject());
        assertEquals("Ready", result.plainTextBody());
        server.verify();
    }
}
