package com.yongdrel.lotterydraw.adapter.out.ticket;

import com.yongdrel.lotterydraw.application.port.EligibleTicketPort.EligibleTicket;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;
import org.springframework.web.server.ResponseStatusException;

import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.*;
import static org.springframework.test.web.client.response.MockRestResponseCreators.*;

class TicketServiceAdapterTest {
    private final UUID event = UUID.randomUUID(), order = UUID.randomUUID(),
            buyer = UUID.randomUUID(), ticket = UUID.randomUUID();
    private final RestClient.Builder builder = RestClient.builder();
    private final MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();
    private final TicketServiceAdapter client = new TicketServiceAdapter(
            builder, "http://tickets.test", "ticket-key", "http://order.test", "order-key");

    @Test
    void usesBothInternalKeysAndReturnsTheVerifiedOwner() {
        candidates("[" + candidate() + "]");
        confirmedOrder();
        assertEquals(List.of(new EligibleTicket(ticket, buyer)), client.getEligibleTickets(event));
        server.verify();
    }

    @Test
    void duplicateTicketIdsFailInsteadOfGivingTheTicketExtraWeight() {
        candidates("[" + candidate() + "," + candidate() + "]");
        confirmedOrder();
        assertEquals(HttpStatus.SERVICE_UNAVAILABLE,
                assertThrows(ResponseStatusException.class, () -> client.getEligibleTickets(event)).getStatusCode());
        server.verify();
    }

    private void candidates(String body) {
        server.expect(requestTo("http://tickets.test/internal/tickets/draw-candidates?eventId=" + event))
                .andExpect(header("X-Internal-API-Key", "ticket-key"))
                .andRespond(withSuccess(body, MediaType.APPLICATION_JSON));
    }

    private void confirmedOrder() {
        server.expect(requestTo("http://order.test/internal/orders/" + order + "/payment-details"))
                .andExpect(header("X-Internal-API-Key", "order-key"))
                .andRespond(withSuccess("""
                        {"orderId":"%s","eventId":"%s","userId":"%s","status":"CONFIRMED","quantity":1}
                        """.formatted(order, event, buyer), MediaType.APPLICATION_JSON));
    }

    private String candidate() {
        return """
                {"ticketId":"%s","eventId":"%s","orderId":"%s","userId":"%s","ticketIndex":1}
                """.formatted(ticket, event, order, buyer);
    }
}
