package com.yongdrel.lotterydraw.adapter.in.web;

import com.yongdrel.lotterydraw.application.service.LotteryDrawApplicationService;
import com.yongdrel.lotterydraw.adapter.out.persistence.DrawEntity;
import com.yongdrel.lotterydraw.adapter.out.user.UserDirectoryClient;
import com.yongdrel.lotterydraw.application.port.EligibleTicketPort;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.NotEmpty;

import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.*;

import java.time.Instant;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/draws")
public class DrawController {

    private final LotteryDrawApplicationService service;
    private final UserDirectoryClient users;
    private final EligibleTicketPort tickets;

    public DrawController(LotteryDrawApplicationService service, UserDirectoryClient users, EligibleTicketPort tickets) {
        this.service = service;
        this.users = users;
        this.tickets = tickets;
    }

    /** Public countdown/reveal view of one draw. Winners stay empty until {@code revealAt}. */
    public record RevealResponse(UUID drawId, UUID eventId, String status, Instant scheduledAt, Instant revealAt,
            boolean revealed, List<RevealedWinner> winners) {}
    public record RevealedWinner(int prizeTier, UUID ticketId, String ticketNumber, UUID prizeId) {}

    /** One row per winning ticket in the organizer's own completed draws; the name is null when unknown. */
    public record OrganizerWinnerResponse(UUID drawId, UUID eventId, Instant completedAt, int prizeTier,
            UUID ticketId, String ticketNumber, UUID prizeId, String winnerName, String winnerEmail) {}

    public record DrawRequest(
            @NotNull UUID eventId,
            @Min(1) int winnerCount,
            @NotEmpty List<@NotNull UUID> prizeIds
    ) {}

    public record ScheduleRequest(@NotNull UUID eventId, @NotNull OffsetDateTime scheduledAt) {}
    public record DrawSummaryResponse(UUID drawId, UUID eventId, Instant scheduledAt,
            Instant completedAt, String status, Instant revealAt) {}

    public record WinnerResponse(
            UUID ticketId,
            int selectionOrder,
            UUID prizeId
    ) {}

    public record DrawResponse(
            UUID id,
            UUID eventId,
            String status,
            String executedBy,
            Instant executedAt,
            int eligibleTicketCount,
            int winnerCount,
            List<WinnerResponse> winners,
            Instant scheduledAt,
            Instant completedAt,
            Instant revealAt
    ) {}
    public record VerificationEvidence(
            UUID drawId, UUID eventId, String seedCommitment, String revealedSeed,
            String randomnessEvidence, String ticketSnapshotHash, List<String> ticketIds,
            String algorithmVersion, List<String> winnerIds) {}

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public DrawResponse executeDraw(
            @AuthenticationPrincipal Jwt jwt,
            @Valid @RequestBody DrawRequest request) {

        DrawEntity draw = service.executeDraw(
                request.eventId(),
                request.winnerCount(),
                request.prizeIds(),
                jwt.getSubject(),
                jwt.getTokenValue()
        );

        return toResponse(draw);
    }

    @PostMapping("/schedules")
    @ResponseStatus(HttpStatus.CREATED)
    public DrawSummaryResponse scheduleDraw(@AuthenticationPrincipal Jwt jwt,
            @Valid @RequestBody ScheduleRequest request) {
        DrawEntity draw = service.scheduleDraw(request.eventId(), request.scheduledAt().toInstant(),
                jwt.getSubject(), jwt.getTokenValue());
        return toSummary(draw);
    }

    @GetMapping("/me")
    public List<DrawSummaryResponse> myTicketDraws(@AuthenticationPrincipal Jwt jwt) {
        return service.getStudentDraws(jwt.getSubject()).stream().map(DrawController::toSummary).toList();
    }

    @GetMapping("/organizer/me")
    public List<DrawSummaryResponse> myOrganizerDraws(@AuthenticationPrincipal Jwt jwt) {
        return service.getOrganizerDraws(jwt.getSubject()).stream().map(DrawController::toSummary).toList();
    }

    @GetMapping("/organizer/winners")
    public List<OrganizerWinnerResponse> myOrganizerWinners(@AuthenticationPrincipal Jwt jwt) {
        var completed = service.getOrganizerDraws(jwt.getSubject()).stream()
                .filter(draw -> draw.isRevealed(Instant.now())).toList();
        var names = users.names(completed.stream().flatMap(draw -> draw.getWinners().stream())
                .map(winner -> winner.getUserId()).filter(java.util.Objects::nonNull)
                .collect(java.util.stream.Collectors.toSet()));
        var numbers = tickets.getTicketNumbers(completed.stream().flatMap(draw -> draw.getWinners().stream())
                .map(winner -> winner.getTicketId()).collect(java.util.stream.Collectors.toSet()));
        return completed.stream().flatMap(draw -> draw.getWinners().stream().map(winner -> {
            var name = winner.getUserId() == null ? null : names.get(winner.getUserId());
            return new OrganizerWinnerResponse(draw.getId(), draw.getEventId(), draw.getExecutedAt(),
                    winner.getSelectionOrder(), winner.getTicketId(), numbers.get(winner.getTicketId()),
                    winner.getPrizeId(),
                    name == null ? null : name.fullName(), name == null ? null : name.email());
        })).toList();
    }

    @GetMapping("/{drawId}")
    public DrawResponse getDraw(
            @PathVariable UUID drawId, @AuthenticationPrincipal Jwt jwt) {

        return toResponse(service.getOrganizerDraw(drawId, jwt.getSubject()));
    }

    @GetMapping("/{drawId}/reveal")
    public RevealResponse reveal(@PathVariable UUID drawId) {
        DrawEntity draw = service.getDraw(drawId);
        boolean revealed = draw.isRevealed(Instant.now());
        List<RevealedWinner> winners = List.of();
        if (revealed) {
            var numbers = tickets.getTicketNumbers(draw.getWinners().stream().map(w -> w.getTicketId()).toList());
            winners = draw.getWinners().stream().map(w -> new RevealedWinner(w.getSelectionOrder(), w.getTicketId(),
                    numbers.get(w.getTicketId()), w.getPrizeId())).toList();
        }
        return new RevealResponse(draw.getId(), draw.getEventId(), draw.getStatus(), draw.getScheduledAt(),
                draw.getRevealAt(), revealed, winners);
    }

    @GetMapping("/{drawId}/verification-evidence")
    public VerificationEvidence verificationEvidence(@PathVariable UUID drawId) {
        DrawEntity draw = service.getDraw(drawId);
        if (!draw.isRevealed(Instant.now())) {
            throw new org.springframework.web.server.ResponseStatusException(HttpStatus.CONFLICT,
                    "Results are not revealed yet");
        }
        if (draw.getSeedCommitment() == null || draw.getRevealedSeed() == null
                || draw.getTicketSnapshotHash() == null || draw.getTicketSnapshot() == null
                || draw.getAlgorithmVersion() == null) {
            throw new org.springframework.web.server.ResponseStatusException(
                    HttpStatus.UNPROCESSABLE_ENTITY,
                    "Historical draw has insufficient verification evidence");
        }
        return new VerificationEvidence(
                draw.getId(), draw.getEventId(), draw.getSeedCommitment(),
                draw.getRevealedSeed(), "SHA-256(seed || counter[8-byte big-endian])",
                draw.getTicketSnapshotHash(),
                List.of(draw.getTicketSnapshot().split("\\n")),
                draw.getAlgorithmVersion(),
                draw.getWinners().stream().map(w -> w.getTicketId().toString()).toList());
    }

    private DrawResponse toResponse(DrawEntity draw) {

        List<WinnerResponse> winners = !draw.isRevealed(Instant.now()) ? List.of() : draw.getWinners()
                .stream()
                .map(winner -> new WinnerResponse(
                        winner.getTicketId(),
                        winner.getSelectionOrder(),
                        winner.getPrizeId()
                ))
                .toList();

        return new DrawResponse(
                draw.getId(),
                draw.getEventId(),
                draw.getStatus(),
                draw.getExecutedBy(),
                draw.getExecutedAt(),
                draw.getEligibleTicketCount(),
                draw.getWinnerCount(),
                winners,
                draw.getScheduledAt(),
                draw.getExecutedAt(),
                draw.getRevealAt()
        );
    }

    private static DrawSummaryResponse toSummary(DrawEntity draw) {
        return new DrawSummaryResponse(draw.getId(), draw.getEventId(), draw.getScheduledAt(),
                draw.getExecutedAt(), draw.getStatus(), draw.getRevealAt());
    }
}
