package com.yongdrel.lotterydraw.adapter.out.winner;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.yongdrel.lotterydraw.adapter.out.persistence.DrawEntity;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import org.springframework.web.server.ResponseStatusException;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

@Component
public class DrawWinnerClient {
    private final RestClient winners;
    private final RestClient prizes;
    private final String key;

    public DrawWinnerClient(RestClient.Builder builder,
            @Value("${app.services.winner-url}") String winnerUrl,
            @Value("${app.services.prize-url}") String prizeUrl,
            @Value("${app.internal.draw-winner-api-key}") String key) {
        winners = builder.clone().baseUrl(winnerUrl).build();
        prizes = builder.clone().baseUrl(prizeUrl).build();
        this.key = key;
    }

    public void requireConfigured() {
        if (key.isBlank()) {
            throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE, "Draw winner credential unavailable");
        }
    }

    public void verifyPrizes(List<UUID> prizeIds, String organizer, String accessToken) {
        Map<UUID, Integer> required = new HashMap<>();
        prizeIds.forEach(id -> required.merge(id, 1, Integer::sum));
        for (var entry : required.entrySet()) {
            Prize prize;
            try {
                prize = prizes.get().uri("/api/prizes/{id}", entry.getKey())
                        .headers(headers -> headers.setBearerAuth(accessToken))
                        .retrieve().body(Prize.class);
            } catch (HttpClientErrorException.NotFound | HttpClientErrorException.Forbidden ex) {
                throw new ResponseStatusException(HttpStatus.CONFLICT, "Prize is unavailable for this draw");
            } catch (RestClientException ex) {
                throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE, "Prize Catalog unavailable");
            }
            if (prize == null || !entry.getKey().equals(prize.id()) || !organizer.equals(prize.createdBy())
                    || !"AVAILABLE".equals(prize.status()) || prize.quantity() < entry.getValue()) {
                throw new ResponseStatusException(HttpStatus.CONFLICT, "Prize is unavailable for this draw");
            }
        }
    }

    public void publish(DrawEntity draw) {
        var request = new DrawResults(draw.getId(), draw.getEventId(), draw.getRevealAt(), draw.getWinners().stream()
                .map(w -> new Winner(w.getTicketId(), w.getUserId(), w.getPrizeId(), w.getSelectionOrder())).toList());
        try {
            var response = winners.post().uri("/internal/winners/draw-results")
                    .header("X-Internal-API-Key", key).body(request).retrieve().toBodilessEntity();
            if (response.getStatusCode().value() != 204) {
                throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE, "Winner Service did not acknowledge results");
            }
        } catch (HttpClientErrorException.Conflict ex) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Winner Service has conflicting results");
        } catch (RestClientException ex) {
            throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE,
                    "Draw is saved; retry the same request to publish winners");
        }
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    private record Prize(UUID id, String createdBy, String status, int quantity) {}
    private record DrawResults(UUID drawId, UUID eventId, java.time.Instant revealAt, List<Winner> winners) {}
    private record Winner(UUID ticketId, UUID userId, UUID prizeId, int prizeTier) {}
}
