package com.yongdrel.lotterydraw.application.service;

import com.yongdrel.lotterydraw.adapter.out.persistence.DrawEntity;
import com.yongdrel.lotterydraw.adapter.out.persistence.DrawRepository;
import com.yongdrel.lotterydraw.adapter.out.persistence.DrawWinnerEntity;
import com.yongdrel.lotterydraw.adapter.out.winner.DrawWinnerClient;
import com.yongdrel.lotterydraw.application.port.EligibleTicketPort;
import com.yongdrel.lotterydraw.application.port.EventEligibilityPort;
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
import java.util.*;
import java.util.stream.Collectors;

@Service
public class LotteryDrawApplicationService {
    private final DrawRepository draws;
    private final EventEligibilityPort events;
    private final EligibleTicketPort tickets;
    private final DrawWinnerClient winners;
    private final TransactionTemplate write;
    private final WinnerSelectionService selection = new WinnerSelectionService();
    private final SecureRandom random = new SecureRandom();

    public LotteryDrawApplicationService(DrawRepository draws, EventEligibilityPort events,
            EligibleTicketPort tickets, DrawWinnerClient winners, PlatformTransactionManager transactions) {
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
        DrawEntity draw = draws.findByEventId(eventId).map(existing -> requireReplay(existing, organizer, prizeIds))
                .orElseGet(() -> createDraw(eventId, prizeIds, organizer, token));

        // Publication runs after the draw transaction commits. Retries reuse the saved winners and seed.
        winners.publish(draw);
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
        if (!draw.getExecutedBy().equals(organizer)) {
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
