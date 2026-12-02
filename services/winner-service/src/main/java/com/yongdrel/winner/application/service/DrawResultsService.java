package com.yongdrel.winner.application.service;

import com.yongdrel.winner.adapter.out.persistence.WinnerRepository;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.UUID;

@Service
public class DrawResultsService {
    private final JdbcTemplate jdbc;
    private final WinnerRepository winners;

    public DrawResultsService(JdbcTemplate jdbc, WinnerRepository winners) {
        this.jdbc = jdbc;
        this.winners = winners;
    }

    @Transactional
    public void record(UUID drawId, UUID eventId, List<Result> results) {
        record(drawId, eventId, null, results);
    }

    @Transactional
    public void record(UUID drawId, UUID eventId, java.time.Instant revealAt, List<Result> results) {
        // The verified time doubles as the public reveal time: results and claims open from then on.
        java.time.LocalDateTime verifiedAt = java.time.LocalDateTime.ofInstant(
                revealAt == null ? java.time.Instant.now() : revealAt, java.time.ZoneOffset.UTC);
        var tickets = new HashSet<UUID>();
        var tiers = new HashSet<Integer>();
        for (Result result : results) {
            if (!tickets.add(result.ticketId()) || !tiers.add(result.prizeTier())
                    || result.prizeTier() < 1 || result.prizeTier() > results.size()) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Duplicate or invalid draw tier");
            }
        }

        // A winner chosen by the sealed, replayable draw is verified when it is recorded:
        // the draw evidence is the verification, so no separate admin step is needed to claim.
        for (Result result : results.stream().sorted(Comparator.comparingInt(Result::prizeTier)).toList()) {
            jdbc.update("""
                    INSERT INTO winners (id, draw_id, event_id, ticket_id, user_id, prize_id, prize_tier, verified_at)
                    VALUES (UNHEX(REPLACE(?, '-', '')), ?, UNHEX(REPLACE(?, '-', '')), ?, ?,
                            UNHEX(REPLACE(?, '-', '')), ?, ?)
                    ON DUPLICATE KEY UPDATE id = id
                    """, UUID.randomUUID().toString(), drawId.toString(), eventId.toString(),
                    result.ticketId().toString(), result.userId().toString(), result.prizeId().toString(),
                    result.prizeTier(), verifiedAt);
            var stored = winners.findForDrawResult(drawId.toString(), result.ticketId().toString())
                    .orElseThrow(DrawResultsService::conflict);
            if (!eventId.equals(stored.getEventId()) || !result.userId().toString().equals(stored.getUserId())
                    || !result.prizeId().equals(stored.getPrizeId())
                    || !Objects.equals(result.prizeTier(), stored.getPrizeTier())) {
                throw conflict();
            }
        }
    }

    private static ResponseStatusException conflict() {
        return new ResponseStatusException(HttpStatus.CONFLICT, "Stored winner conflicts with draw result");
    }

    public record Result(@NotNull UUID ticketId, @NotNull UUID userId, @NotNull UUID prizeId,
            @Min(1) int prizeTier) {}
}
