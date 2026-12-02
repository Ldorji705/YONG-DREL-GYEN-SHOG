package com.yongdrel.lotterydraw.adapter.out.persistence;

import jakarta.persistence.*;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

@Entity
@Table(
    name = "lottery_draws",
    uniqueConstraints = @UniqueConstraint(
        name = "uk_draw_event",
        columnNames = "event_id"
    )
)
public class DrawEntity {

    /** Results stay hidden for this long after the draw runs, so everyone watches the same countdown. */
    public static final java.time.Duration REVEAL_DELAY = java.time.Duration.ofMinutes(5);

    @Id
    private UUID id;

    @Column(name = "event_id", nullable = false, unique = true)
    private UUID eventId;

    @Column(name = "executed_by", nullable = false)
    private String executedBy;

    @Column(name = "executed_at")
    private Instant executedAt;

    @Column(name = "scheduled_at")
    private Instant scheduledAt;

    @Column(name = "eligible_ticket_count", nullable = false)
    private int eligibleTicketCount;

    @Column(name = "winner_count", nullable = false)
    private int winnerCount;

    @Column(nullable = false)
    private String status;
    @Column(name = "seed_commitment", length = 64)
    private String seedCommitment;
    @Column(name = "revealed_seed", length = 64)
    private String revealedSeed;
    @Column(name = "ticket_snapshot_hash", length = 64)
    private String ticketSnapshotHash;
    @Column(name = "ticket_snapshot", columnDefinition = "TEXT")
    private String ticketSnapshot;
    @Column(name = "algorithm_version", length = 64)
    private String algorithmVersion;

    @OneToMany(
        mappedBy = "draw",
        cascade = CascadeType.ALL,
        orphanRemoval = true
    )
    @OrderBy("selectionOrder ASC")
    private List<DrawWinnerEntity> winners = new ArrayList<>();

    protected DrawEntity() {}

    public DrawEntity(
            UUID eventId,
            String executedBy,
            int eligibleTicketCount,
            int winnerCount,
            String seedCommitment,
            String revealedSeed,
            String ticketSnapshotHash,
            String ticketSnapshot,
            String algorithmVersion) {

        this.id = UUID.randomUUID();
        this.eventId = eventId;
        this.executedBy = executedBy;
        this.executedAt = Instant.now();
        this.eligibleTicketCount = eligibleTicketCount;
        this.winnerCount = winnerCount;
        this.status = revealedSeed == null ? "COMMITTED" : "COMPLETED";
        this.seedCommitment = seedCommitment;
        this.revealedSeed = revealedSeed;
        this.ticketSnapshotHash = ticketSnapshotHash;
        this.ticketSnapshot = ticketSnapshot;
        this.algorithmVersion = algorithmVersion;
    }

    public static DrawEntity scheduled(UUID eventId, String organizer, Instant scheduledAt) {
        DrawEntity draw = new DrawEntity(eventId, organizer, 0, 0,
                null, null, null, null, null);
        draw.status = "SCHEDULED";
        draw.executedAt = null;
        draw.scheduledAt = scheduledAt;
        return draw;
    }

    public boolean isScheduled() {
        return "SCHEDULED".equals(status);
    }

    public void complete(String revealedSeed, List<Result> results) {
        this.revealedSeed = revealedSeed;
        this.status = "COMPLETED";
        this.executedAt = Instant.now();
        for (int i = 0; i < results.size(); i++) {
            Result result = results.get(i);
            winners.add(new DrawWinnerEntity(this, result.ticketId(), i + 1, result.userId(), result.prizeId()));
        }
    }

    public record Result(UUID ticketId, UUID userId, UUID prizeId) {}

    public UUID getId() { return id; }
    public UUID getEventId() { return eventId; }
    public String getExecutedBy() { return executedBy; }
    public Instant getExecutedAt() { return executedAt; }
    /** When the winners may be shown; null until the draw has run. */
    public Instant getRevealAt() {
        return "COMPLETED".equals(status) && executedAt != null ? executedAt.plus(REVEAL_DELAY) : null;
    }
    public boolean isRevealed(Instant now) {
        Instant revealAt = getRevealAt();
        return revealAt != null && !now.isBefore(revealAt);
    }
    public Instant getScheduledAt() { return scheduledAt; }
    public int getEligibleTicketCount() { return eligibleTicketCount; }
    public int getWinnerCount() { return winnerCount; }
    public String getStatus() { return status; }
    public String getSeedCommitment() { return seedCommitment; }
    public String getRevealedSeed() { return revealedSeed; }
    public String getTicketSnapshotHash() { return ticketSnapshotHash; }
    public String getTicketSnapshot() { return ticketSnapshot; }
    public String getAlgorithmVersion() { return algorithmVersion; }
    public void completeSchedule(int eligibleTicketCount, String seedCommitment,
            String revealedSeed, String ticketSnapshotHash, String ticketSnapshot,
            String algorithmVersion, List<Result> results) {
        this.eligibleTicketCount = eligibleTicketCount;
        this.winnerCount = results.size();
        this.seedCommitment = seedCommitment;
        this.ticketSnapshotHash = ticketSnapshotHash;
        this.ticketSnapshot = ticketSnapshot;
        this.algorithmVersion = algorithmVersion;
        complete(revealedSeed, results);
    }
    public List<DrawWinnerEntity> getWinners() {
        return List.copyOf(winners);
    }
}
