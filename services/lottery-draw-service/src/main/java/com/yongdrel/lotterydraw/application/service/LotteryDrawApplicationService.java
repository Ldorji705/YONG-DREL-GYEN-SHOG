package com.yongdrel.lotterydraw.application.service;

import com.yongdrel.lotterydraw.adapter.out.persistence.DrawEntity;
import com.yongdrel.lotterydraw.adapter.out.persistence.DrawRepository;
import com.yongdrel.lotterydraw.adapter.out.persistence.DrawWinnerEntity;
import com.yongdrel.lotterydraw.adapter.out.notification.DrawNotificationPublisher;
import com.yongdrel.lotterydraw.adapter.out.winner.DrawWinnerClient;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import com.yongdrel.lotterydraw.application.port.EligibleTicketPort;
import com.yongdrel.lotterydraw.application.port.EventEligibilityPort;
import com.yongdrel.lotterydraw.application.port.EligibleTicketPort.DrawMetadata;
import com.yongdrel.lotterydraw.domain.service.WinnerSelectionService;

import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.server.ResponseStatusException;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.*;
import java.util.stream.Collectors;

@Service
public class LotteryDrawApplicationService {
    private final DrawRepository draws;
    private final EventEligibilityPort events;
    private final EligibleTicketPort tickets;
    private final DrawWinnerClient winners;
    private final DrawNotificationPublisher notifications;
    private static final Logger log = LoggerFactory.getLogger(LotteryDrawApplicationService.class);
    private final TransactionTemplate write;
    private final WinnerSelectionService selection = new WinnerSelectionService();
    private final SecureRandom random = new SecureRandom();

    public LotteryDrawApplicationService(DrawRepository draws, EventEligibilityPort events,
            EligibleTicketPort tickets, DrawWinnerClient winners, PlatformTransactionManager transactions,
            DrawNotificationPublisher notifications) {
        this.notifications = notifications;
        this.draws = draws;
        this.events = events;
        this.tickets = tickets;
        this.winners = winners;
        write = new TransactionTemplate(transactions);
        write.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
    }

    public DrawEntity executeDraw(UUID eventId, int winnerCount, List<UUID> prizeIds, String organizer, String token) {
        if (eventId == null || winnerCount < 1 || prizeIds == null || prizeIds.size() != winnerCount
                || prizeIds.stream().anyMatch(Objects::isNull)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Provide one prize ID per winner in tier order");
        }
        events.verifyEligibleForDraw(eventId, organizer, token);
        winners.requireConfigured();
        DrawEntity draw = draws.findByEventId(eventId).map(existing -> existing.isScheduled()
                ? completeScheduledDraw(existing, winnerCount, prizeIds, organizer, token)
                : requireReplay(existing, organizer, prizeIds))
                .orElseGet(() -> createDraw(eventId, prizeIds, organizer, token));

        // Publication runs after the draw transaction commits. Retries reuse the saved winners and seed.
        winners.publish(draw);
        tickets.updateDrawMetadata(new DrawMetadata(draw.getEventId(), draw.getId(), draw.getExecutedAt(), "COMPLETED"));
        return draw;
    }

    public DrawEntity scheduleDraw(UUID eventId, Instant scheduledAt, String organizer, String token) {
        Instant normalizedSchedule = scheduledAt == null ? null : scheduledAt.truncatedTo(ChronoUnit.MICROS);
        if (eventId == null || normalizedSchedule == null || !normalizedSchedule.isAfter(Instant.now())) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "Provide a future scheduled time");
        }
        events.verifyEventOwner(eventId, organizer, token);

        boolean[] created = {false};
        DrawEntity draw = draws.findByEventId(eventId).map(existing ->
                requireScheduleReplay(existing, organizer, normalizedSchedule))
                .orElseGet(() -> {
                    try {
                        DrawEntity saved = write.execute(status -> draws.saveAndFlush(
                                DrawEntity.scheduled(eventId, organizer, normalizedSchedule)));
                        created[0] = true;
                        return saved;
                    } catch (DataIntegrityViolationException ex) {
                        return draws.findByEventId(eventId)
                                .map(existing -> requireScheduleReplay(existing, organizer, normalizedSchedule))
                                .orElseThrow(() -> ex);
                    }
                });
        tickets.updateDrawMetadata(new DrawMetadata(eventId, draw.getId(), draw.getScheduledAt(), "SCHEDULED"));
        if (created[0]) notifyTicketHolders(draw);
        return draw;
    }

    // Only the first schedule notifies; a replayed request must not email everyone again.
    private void notifyTicketHolders(DrawEntity draw) {
        try {
            var holders = tickets.getEligibleTickets(draw.getEventId()).stream()
                    .map(EligibleTicketPort.EligibleTicket::userId).collect(Collectors.toCollection(LinkedHashSet::new));
            notifications.drawScheduled(draw.getId(), draw.getEventId(), draw.getScheduledAt(), holders);
        } catch (RuntimeException exception) {
            log.warn("Draw {} is scheduled but ticket holders could not be notified", draw.getId(), exception);
        }
    }

    public List<DrawEntity> getStudentDraws(String userId) {
        UUID user;
        try {
            user = UUID.fromString(userId);
        } catch (RuntimeException ex) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Invalid user identity");
        }
        List<UUID> eventIds = tickets.getUserEventIds(user);
        if (eventIds.isEmpty()) return List.of();
        return draws.findAllByEventIdIn(eventIds).stream()
                .filter(draw -> "SCHEDULED".equals(draw.getStatus()) || "COMPLETED".equals(draw.getStatus()))
                .sorted(Comparator.comparing(DrawEntity::getScheduledAt,
                        Comparator.nullsLast(Comparator.reverseOrder())))
                .toList();
    }

    public List<DrawEntity> getOrganizerDraws(String organizerId) {
        return draws.findAllByExecutedBy(organizerId).stream()
                .filter(draw -> "SCHEDULED".equals(draw.getStatus()) || "COMPLETED".equals(draw.getStatus()))
                .sorted(Comparator.comparing(DrawEntity::getScheduledAt,
                        Comparator.nullsLast(Comparator.reverseOrder())))
                .toList();
    }

    private DrawEntity completeScheduledDraw(DrawEntity existing, int winnerCount, List<UUID> prizeIds,
            String organizer, String token) {
        requireOwner(existing, organizer);
        if (existing.getScheduledAt().isAfter(Instant.now())) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Draw is not scheduled to run yet");
        }
        var eligible = tickets.getEligibleTickets(existing.getEventId());
        if (eligible.size() < winnerCount) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Not enough eligible issued tickets");
        }
        winners.verifyPrizes(prizeIds, organizer, token);
        var users = eligible.stream().collect(Collectors.toMap(EligibleTicketPort.EligibleTicket::ticketId,
                EligibleTicketPort.EligibleTicket::userId));
        var ids = users.keySet().stream().sorted().toList();
        String snapshot = ids.stream().map(UUID::toString).collect(Collectors.joining("\n"));
        byte[] seedBytes = new byte[32];
        random.nextBytes(seedBytes);
        String seed = HexFormat.of().formatHex(seedBytes);
        var selected = selection.selectWinners(ids, winnerCount, seed);
        var results = new ArrayList<DrawEntity.Result>(selected.size());
        for (int i = 0; i < selected.size(); i++) {
            UUID ticketId = selected.get(i);
            results.add(new DrawEntity.Result(ticketId, users.get(ticketId), prizeIds.get(i)));
        }
        return write.execute(status -> {
            DrawEntity scheduled = draws.findById(existing.getId()).orElseThrow(() ->
                    new ResponseStatusException(HttpStatus.NOT_FOUND, "Scheduled draw not found"));
            if (!scheduled.isScheduled()) return requireReplay(scheduled, organizer, prizeIds);
            scheduled.completeSchedule(ids.size(), sha256(seed), seed, sha256(snapshot), snapshot,
                    WinnerSelectionService.ALGORITHM_VERSION, results);
            return draws.saveAndFlush(scheduled);
        });
    }

    private static DrawEntity requireScheduleReplay(DrawEntity draw, String organizer, Instant scheduledAt) {
        requireOwner(draw, organizer);
        if (!draw.isScheduled() || !Objects.equals(draw.getScheduledAt(), scheduledAt)) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "A different draw already exists for this event");
        }
        return draw;
    }

    private DrawEntity createDraw(UUID eventId, List<UUID> prizeIds, String organizer, String token) {
        var eligible = tickets.getEligibleTickets(eventId);
        if (eligible.size() < prizeIds.size()) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Not enough eligible issued tickets");
        }
        winners.verifyPrizes(prizeIds, organizer, token);
        var users = eligible.stream().collect(Collectors.toMap(EligibleTicketPort.EligibleTicket::ticketId,
                EligibleTicketPort.EligibleTicket::userId));
        var ids = users.keySet().stream().sorted().toList();
        String snapshot = ids.stream().map(UUID::toString).collect(Collectors.joining("\n"));
        byte[] seedBytes = new byte[32];
        random.nextBytes(seedBytes);
        String seed = HexFormat.of().formatHex(seedBytes);
        var selected = selection.selectWinners(ids, prizeIds.size(), seed);
        var results = new ArrayList<DrawEntity.Result>(selected.size());
        for (int i = 0; i < selected.size(); i++) {
            UUID ticketId = selected.get(i);
            results.add(new DrawEntity.Result(ticketId, users.get(ticketId), prizeIds.get(i)));
        }

        try {
            return write.execute(status -> {
                DrawEntity draw = new DrawEntity(eventId, organizer, ids.size(), results.size(),
                        sha256(seed), null, sha256(snapshot), snapshot, WinnerSelectionService.ALGORITHM_VERSION);
                draw.complete(seed, results);
                return draws.saveAndFlush(draw);
            });
        } catch (DataIntegrityViolationException ex) {
            return draws.findByEventId(eventId).map(existing -> requireReplay(existing, organizer, prizeIds))
                    .orElseThrow(() -> ex);
        }
    }

    private static DrawEntity requireReplay(DrawEntity draw, String organizer, List<UUID> prizeIds) {
        requireOwner(draw, organizer);
        List<DrawWinnerEntity> results = draw.getWinners();
        if (!"COMPLETED".equals(draw.getStatus()) || results.stream().anyMatch(w -> w.getUserId() == null)
                || !results.stream().map(DrawWinnerEntity::getPrizeId).toList().equals(prizeIds)) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Draw already exists with different results");
        }
        return draw;
    }

    public DrawEntity getDraw(UUID drawId) {
        return draws.findById(drawId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Draw not found"));
    }

    public DrawEntity getOrganizerDraw(UUID drawId, String organizer) {
        DrawEntity draw = getDraw(drawId);
        requireOwner(draw, organizer);
        return draw;
    }

    private static void requireOwner(DrawEntity draw, String organizer) {
        if (!Objects.equals(draw.getExecutedBy(), organizer)) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Draw belongs to another organizer");
        }
    }

    private static String sha256(String value) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256")
                    .digest(value.getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException ex) {
            throw new IllegalStateException("SHA-256 is unavailable", ex);
        }
    }
}
