package com.yongdrel.order_service.contract;

import com.yongdrel.order_service.adapter.out.inventory.HttpTicketInventoryAdapter;
import com.yongdrel.order_service.adapter.out.event.HttpEventCatalogAdapter;
import com.yongdrel.order_service.adapter.out.tenant.TenantOwnershipClient;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;
import org.springframework.web.server.ResponseStatusException;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.*;
import static org.springframework.test.web.client.response.MockRestResponseCreators.*;

class TrustedCheckoutHttpContractTest {
    @Test
    void eventTitleComesFromTheProtectedInternalEventContract() {
        UUID eventId = UUID.randomUUID();
        UUID tenantId = UUID.randomUUID();
        RestClient.Builder builder = RestClient.builder();
        var server = MockRestServiceServer.bindTo(builder).build();
        var adapter = new HttpEventCatalogAdapter(builder, "http://event.test", "isolated-event-key");
        server.expect(requestTo("http://event.test/internal/events/" + eventId))
                .andExpect(header("X-Internal-API-Key", "isolated-event-key"))
                .andRespond(withSuccess("""
                        {"id":"%s","tenantId":"%s","title":"Trusted event title"}
                        """.formatted(eventId, tenantId), MediaType.APPLICATION_JSON));

        var event = adapter.event(eventId);

        assertEquals(eventId, event.eventId());
        assertEquals(tenantId, event.tenantId());
        assertEquals("Trusted event title", event.title());
        server.verify();
    }

    @Test
    void inventoryBuyerLookupUsesTheProtectedContractAndReadsTrustedPricing() {
        UUID reservation = UUID.randomUUID();
        UUID buyer = UUID.randomUUID();
        UUID tenant = UUID.randomUUID();
        UUID event = UUID.randomUUID();
        RestClient.Builder builder = RestClient.builder();
        var server = MockRestServiceServer.bindTo(builder).build();
        var adapter = new HttpTicketInventoryAdapter(builder, "http://inventory.test", "isolated");
        server.expect(requestTo("http://inventory.test/internal/ticket-inventory/reservations/" + reservation
                        + "/buyer-lookup"))
                .andExpect(header("X-Internal-API-Key", "isolated"))
                .andExpect(header("X-User-Id", buyer.toString()))
                .andExpect(headerDoesNotExist("X-Tenant-Id"))
                .andRespond(withSuccess("""
                        {"reservationId":"%s","eventId":"%s","tenantId":"%s","buyerId":"%s","quantity":2,
                         "amount":25.75,"currency":"BTN","status":"RESERVED","expiresAt":"2030-01-01T00:00:00Z"}
                        """.formatted(reservation, event, tenant, buyer), MediaType.APPLICATION_JSON));

        var result = adapter.reservationForBuyer(reservation, buyer);
        assertEquals(reservation, result.reservationId());
        assertEquals(buyer, result.buyerId());
        assertEquals(tenant, result.tenantId());
        assertEquals(event, result.eventId());
        assertEquals(2, result.quantity());
        assertEquals(new BigDecimal("25.75"), result.amount());
        assertEquals("BTN", result.currency());
        assertEquals("RESERVED", result.status());
        assertEquals(Instant.parse("2030-01-01T00:00:00Z"), result.expiresAt());
        server.verify();
    }

    @Test
    void tenantOwnershipRequiresTheTrustedTenantAndOrganizerIds() {
        UUID tenant = UUID.randomUUID();
        UUID organizer = UUID.randomUUID();
        RestClient.Builder builder = RestClient.builder();
        var server = MockRestServiceServer.bindTo(builder).build();
        var adapter = new TenantOwnershipClient(builder, "http://tenant.test");
        server.expect(requestTo("http://tenant.test/api/tenants/" + tenant))
                .andExpect(header("Authorization", "Bearer isolated"))
                .andRespond(withSuccess("""
                        {"tenantId":"%s","ownerUserId":"%s","status":"ACTIVE"}
                        """.formatted(tenant, organizer), MediaType.APPLICATION_JSON));
        server.expect(requestTo("http://tenant.test/api/tenants/" + tenant))
                .andRespond(withSuccess("""
                        {"tenantId":"%s","ownerUserId":"%s","status":"ACTIVE"}
                        """.formatted(tenant, UUID.randomUUID()), MediaType.APPLICATION_JSON));

        adapter.requireOwnership(tenant, organizer, "isolated");
        assertEquals(HttpStatus.FORBIDDEN, assertThrows(ResponseStatusException.class,
                () -> adapter.requireOwnership(tenant, organizer, "isolated")).getStatusCode());
        server.verify();
    }
}
