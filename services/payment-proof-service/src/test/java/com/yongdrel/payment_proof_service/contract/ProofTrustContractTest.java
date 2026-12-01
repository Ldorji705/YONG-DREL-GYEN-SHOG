package com.yongdrel.payment_proof_service.contract;

import com.yongdrel.payment_proof_service.adapter.out.order.HttpOrderOwnershipAdapter;
import com.yongdrel.payment_proof_service.adapter.out.tenant.TenantOwnershipClient;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;
import org.springframework.web.server.ResponseStatusException;

import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.*;
import static org.springframework.test.web.client.response.MockRestResponseCreators.*;

class ProofTrustContractTest {
    @Test
    void consumesProtectedOrderPaymentDetailsWithoutClientTenant() {
        UUID order = UUID.randomUUID();
        UUID buyer = UUID.randomUUID();
        UUID tenant = UUID.randomUUID();
        var builder = RestClient.builder();
        var server = MockRestServiceServer.bindTo(builder).build();
        var client = new HttpOrderOwnershipAdapter(builder, "http://order.test", "isolated-order");
        server.expect(requestTo("http://order.test/internal/orders/" + order + "/payment-details"))
                .andExpect(header("X-Internal-API-Key", "isolated-order"))
                .andRespond(withSuccess("""
                        {"orderId":"%s","userId":"%s","tenantId":"%s","status":"AWAITING_PAYMENT",
                         "eventId":"%s","quantity":2,"amount":50.00,"currency":"BTN","reference":"ref"}
                        """.formatted(order, buyer, tenant, UUID.randomUUID()), MediaType.APPLICATION_JSON));

        var details = client.find(order);
        assertEquals(order, details.orderId());
        assertEquals(buyer, details.userId());
        assertEquals(tenant, details.tenantId());
        assertEquals("AWAITING_PAYMENT", details.status());
        server.verify();
    }

    @Test
    void tenantResponseMustConfirmTheRequestedTenantAndOrganizer() {
        UUID tenant = UUID.randomUUID();
        UUID organizer = UUID.randomUUID();
        var builder = RestClient.builder();
        var server = MockRestServiceServer.bindTo(builder).build();
        var client = new TenantOwnershipClient(builder, "http://tenant.test");
        server.expect(requestTo("http://tenant.test/api/tenants/" + tenant))
                .andExpect(header("Authorization", "Bearer isolated-auth"))
                .andRespond(withSuccess("""
                        {"tenantId":"%s","ownerUserId":"%s","status":"ACTIVE"}
                        """.formatted(tenant, organizer), MediaType.APPLICATION_JSON));
        server.expect(requestTo("http://tenant.test/api/tenants/" + tenant))
                .andRespond(withSuccess("""
                        {"tenantId":"%s","ownerUserId":"%s","status":"ACTIVE"}
                        """.formatted(tenant, UUID.randomUUID()), MediaType.APPLICATION_JSON));

        client.requireOwnership(tenant, organizer, "isolated-auth");
        assertEquals(HttpStatus.FORBIDDEN, assertThrows(ResponseStatusException.class,
                () -> client.requireOwnership(tenant, organizer, "isolated-auth")).getStatusCode());
        server.verify();
    }
}
