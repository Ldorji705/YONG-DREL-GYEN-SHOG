package com.yongdrel.payment_service.contract;

import com.yongdrel.payment_service.adapter.out.event.EventOwnershipServiceAdapter;
import com.yongdrel.payment_service.application.port.EventOwnershipVerificationRequest;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.*;
import static org.springframework.test.web.client.response.MockRestResponseCreators.*;

class EventOrganizerOwnershipContractTest {
    @Test
    void readsTheExistingBooleanOwnershipResponse() {
        UUID event = UUID.randomUUID();
        UUID organizer = UUID.randomUUID();
        UUID tenant = UUID.randomUUID();
        var builder = RestClient.builder();
        var mock = MockRestServiceServer.bindTo(builder).build();
        var adapter = new EventOwnershipServiceAdapter(builder, "http://event.test", "isolated");
        String path = "http://event.test/internal/events/" + event + "/ownership?organizerId="
                + organizer + "&tenantId=" + tenant;
        mock.expect(requestTo(path)).andExpect(header("X-Internal-API-Key", "isolated"))
                .andRespond(withSuccess("true", MediaType.APPLICATION_JSON));
        mock.expect(requestTo(path)).andRespond(withSuccess("false", MediaType.APPLICATION_JSON));
        var request = new EventOwnershipVerificationRequest(event, organizer, tenant);
        assertTrue(adapter.ownsEvent(request));
        assertFalse(adapter.ownsEvent(request));
        mock.verify();
    }
}
