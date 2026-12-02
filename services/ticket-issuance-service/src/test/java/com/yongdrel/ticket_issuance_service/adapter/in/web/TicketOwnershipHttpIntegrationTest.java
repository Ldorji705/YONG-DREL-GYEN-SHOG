package com.yongdrel.ticket_issuance_service.adapter.in.web;

import com.yongdrel.ticket_issuance_service.application.service.TicketIssuanceService;
import com.yongdrel.ticket_issuance_service.config.SecurityConfig;
import com.yongdrel.ticket_issuance_service.dto.TicketResponse;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@WebMvcTest(value = TicketController.class,
        properties = "spring.security.oauth2.resourceserver.jwt.public-key-location=file:/unused/public.pem")
@Import(SecurityConfig.class)
class TicketOwnershipHttpIntegrationTest {
    @Autowired MockMvc mvc;
    @MockitoBean TicketIssuanceService service;
    @MockitoBean JwtDecoder jwtDecoder;

    @Test
    void buyerCannotReadAnotherUsersTicket() throws Exception {
        UUID ticketId = UUID.randomUUID();
        UUID owner = UUID.randomUUID();
        UUID other = UUID.randomUUID();
        when(service.getTicket(ticketId)).thenReturn(Optional.of(new TicketResponse(ticketId, "YG-TEST",
                UUID.randomUUID(), UUID.randomUUID(), owner, "ISSUED", Instant.now(), null, null, null)));

        mvc.perform(get("/api/tickets/{id}", ticketId)
                        .with(jwt().jwt(jwt -> jwt.subject(other.toString())))
                        .accept(MediaType.APPLICATION_JSON))
                .andExpect(status().isNotFound());
    }

    @Test
    void buyerCanReadOwnTicketAndDrawMetadata() throws Exception {
        UUID ticketId = UUID.randomUUID();
        UUID owner = UUID.randomUUID();
        UUID drawId = UUID.randomUUID();
        Instant drawDate = Instant.parse("2030-01-01T00:00:00Z");
        when(service.getTicket(ticketId)).thenReturn(Optional.of(new TicketResponse(ticketId, "YG-TEST",
                UUID.randomUUID(), UUID.randomUUID(), owner, "ISSUED", Instant.now(), drawId, drawDate, "SCHEDULED")));

        mvc.perform(get("/api/tickets/{id}", ticketId)
                        .with(jwt().jwt(jwt -> jwt.subject(owner.toString())))
                        .accept(MediaType.APPLICATION_JSON))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.drawId").value(drawId.toString()))
                .andExpect(jsonPath("$.drawDate").value(drawDate.toString()))
                .andExpect(jsonPath("$.drawStatus").value("SCHEDULED"));
    }
}
