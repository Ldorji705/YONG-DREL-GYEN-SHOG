package com.yongdrel.lotterydraw.adapter.in.web;

import com.yongdrel.lotterydraw.adapter.out.persistence.DrawEntity;
import com.yongdrel.lotterydraw.application.service.LotteryDrawApplicationService;
import com.yongdrel.lotterydraw.config.SecurityConfig;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.web.server.ResponseStatusException;

import java.util.UUID;

import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(value = DrawController.class,
        properties = "spring.security.oauth2.resourceserver.jwt.public-key-location=file:/unused/public.pem")
@Import(SecurityConfig.class)
class DrawOwnershipHttpIntegrationTest {
    @Autowired MockMvc mvc;
    @MockitoBean LotteryDrawApplicationService service;
    @MockitoBean JwtDecoder jwtDecoder;
    @MockitoBean com.yongdrel.lotterydraw.adapter.out.user.UserDirectoryClient users;
    @MockitoBean com.yongdrel.lotterydraw.application.port.EligibleTicketPort tickets;

    @Test
    void organizerCannotReadAnotherOrganizersDraw() throws Exception {
        UUID drawId = UUID.randomUUID();
        String attacker = UUID.randomUUID().toString();
        when(service.getOrganizerDraw(eq(drawId), eq(attacker)))
                .thenThrow(new ResponseStatusException(org.springframework.http.HttpStatus.FORBIDDEN));

        mvc.perform(get("/api/draws/{id}", drawId)
                        .with(jwt().jwt(jwt -> jwt.subject(attacker))
                                .authorities(new org.springframework.security.core.authority.SimpleGrantedAuthority(
                                        "ROLE_ORGANIZER")))
                        .accept(MediaType.APPLICATION_JSON))
                .andExpect(status().isForbidden());
    }

    @Test
    void organizerListingIsScopedToJwtSubjectAndUsesSummaryContract() throws Exception {
        String organizerId = UUID.randomUUID().toString();
        UUID eventId = UUID.randomUUID();
        DrawEntity scheduled = DrawEntity.scheduled(eventId, organizerId, java.time.Instant.parse("2030-01-01T00:00:00Z"));
        when(service.getOrganizerDraws(organizerId)).thenReturn(java.util.List.of(scheduled));

        mvc.perform(get("/api/draws/organizer/me")
                        .with(jwt().jwt(jwt -> jwt.subject(organizerId).claim("role", "ORGANIZER"))
                                .authorities(new org.springframework.security.core.authority.SimpleGrantedAuthority(
                                        "ROLE_ORGANIZER")))
                        .accept(MediaType.APPLICATION_JSON))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].drawId").value(scheduled.getId().toString()))
                .andExpect(jsonPath("$[0].eventId").value(eventId.toString()))
                .andExpect(jsonPath("$[0].scheduledAt").value("2030-01-01T00:00:00Z"))
                .andExpect(jsonPath("$[0].completedAt").doesNotExist())
                .andExpect(jsonPath("$[0].status").value("SCHEDULED"));

        verify(service).getOrganizerDraws(organizerId);
    }

    @Test
    void studentDrawListingUsesAuthenticatedSubjectAndSummaryContract() throws Exception {
        String studentId = UUID.randomUUID().toString();
        UUID eventId = UUID.randomUUID();
        DrawEntity scheduled = DrawEntity.scheduled(eventId, UUID.randomUUID().toString(),
                java.time.Instant.parse("2030-01-01T00:00:00Z"));
        when(service.getStudentDraws(studentId)).thenReturn(java.util.List.of(scheduled));

        mvc.perform(get("/api/draws/me")
                        .with(jwt().jwt(jwt -> jwt.subject(studentId).claim("role", "USER"))
                                .authorities(new org.springframework.security.core.authority.SimpleGrantedAuthority(
                                        "ROLE_USER")))
                        .accept(MediaType.APPLICATION_JSON))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].drawId").value(scheduled.getId().toString()))
                .andExpect(jsonPath("$[0].eventId").value(eventId.toString()))
                .andExpect(jsonPath("$[0].scheduledAt").value("2030-01-01T00:00:00Z"))
                .andExpect(jsonPath("$[0].completedAt").doesNotExist())
                .andExpect(jsonPath("$[0].status").value("SCHEDULED"));

        verify(service).getStudentDraws(studentId);
    }

    @Test
    void organizerWinnersShowNamesOnlyForOwnCompletedDraws() throws Exception {
        String organizerId = UUID.randomUUID().toString();
        UUID named = UUID.randomUUID(), unnamed = UUID.randomUUID(), ticket = UUID.randomUUID(), prize = UUID.randomUUID();
        DrawEntity completed = DrawEntity.scheduled(UUID.randomUUID(), organizerId, java.time.Instant.now());
        completed.complete("seed", java.util.List.of(
                new DrawEntity.Result(ticket, named, prize),
                new DrawEntity.Result(UUID.randomUUID(), unnamed, prize)));
        revealed(completed);
        DrawEntity pending = DrawEntity.scheduled(UUID.randomUUID(), organizerId, java.time.Instant.now());
        when(service.getOrganizerDraws(organizerId)).thenReturn(java.util.List.of(completed, pending));
        when(users.names(java.util.Set.of(named, unnamed))).thenReturn(java.util.Map.of(named,
                new com.yongdrel.lotterydraw.adapter.out.user.UserDirectoryClient.UserName(named, "Dorji Wangmo", "dorji@example.com")));

        mvc.perform(get("/api/draws/organizer/winners")
                        .with(jwt().jwt(jwt -> jwt.subject(organizerId))
                                .authorities(new org.springframework.security.core.authority.SimpleGrantedAuthority(
                                        "ROLE_ORGANIZER")))
                        .accept(MediaType.APPLICATION_JSON))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(2))
                .andExpect(jsonPath("$[0].prizeTier").value(1))
                .andExpect(jsonPath("$[0].ticketId").value(ticket.toString()))
                .andExpect(jsonPath("$[0].winnerName").value("Dorji Wangmo"))
                .andExpect(jsonPath("$[0].winnerEmail").value("dorji@example.com"))
                .andExpect(jsonPath("$[1].winnerName").doesNotExist());

        mvc.perform(get("/api/draws/organizer/winners")
                        .with(jwt().jwt(jwt -> jwt.subject(UUID.randomUUID().toString()))
                                .authorities(new org.springframework.security.core.authority.SimpleGrantedAuthority(
                                        "ROLE_USER")))
                        .accept(MediaType.APPLICATION_JSON))
                .andExpect(status().isForbidden());
    }

    @Test
    void resultsStayHiddenDuringCountdownThenRevealWithTicketNumbers() throws Exception {
        UUID ticket = UUID.randomUUID(), prize = UUID.randomUUID();
        DrawEntity draw = DrawEntity.scheduled(UUID.randomUUID(), UUID.randomUUID().toString(), java.time.Instant.now());
        draw.complete("seed", java.util.List.of(new DrawEntity.Result(ticket, UUID.randomUUID(), prize)));
        when(service.getDraw(draw.getId())).thenReturn(draw);
        when(tickets.getTicketNumbers(any())).thenReturn(java.util.Map.of(ticket, "YG-07"));

        mvc.perform(get("/api/draws/{id}/reveal", draw.getId()).accept(MediaType.APPLICATION_JSON))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.revealed").value(false))
                .andExpect(jsonPath("$.revealAt").exists())
                .andExpect(jsonPath("$.winners.length()").value(0));
        mvc.perform(get("/api/draws/{id}/verification-evidence", draw.getId()).accept(MediaType.APPLICATION_JSON))
                .andExpect(status().isConflict());

        revealed(draw);
        mvc.perform(get("/api/draws/{id}/reveal", draw.getId()).accept(MediaType.APPLICATION_JSON))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.revealed").value(true))
                .andExpect(jsonPath("$.winners[0].prizeTier").value(1))
                .andExpect(jsonPath("$.winners[0].ticketNumber").value("YG-07"));
    }

    private static void revealed(DrawEntity draw) throws Exception {
        var executedAt = DrawEntity.class.getDeclaredField("executedAt");
        executedAt.setAccessible(true);
        executedAt.set(draw, java.time.Instant.now().minus(DrawEntity.REVEAL_DELAY).minusSeconds(1));
    }
}
