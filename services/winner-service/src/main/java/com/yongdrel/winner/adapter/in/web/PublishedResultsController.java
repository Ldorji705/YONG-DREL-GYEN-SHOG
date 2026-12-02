package com.yongdrel.winner.adapter.in.web;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/winners/published")
public class PublishedResultsController {
    private final JdbcTemplate jdbc;

    public PublishedResultsController(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    @GetMapping
    public List<PublishedResult> list() {
        // A non-null tier is written by the transactional Draw publication flow.
        return jdbc.query("""
                SELECT draw_id, BIN_TO_UUID(event_id) AS event_id, ticket_id,
                       BIN_TO_UUID(prize_id) AS prize_id, prize_tier
                FROM winners WHERE prize_tier IS NOT NULL AND verified_at <= UTC_TIMESTAMP(6)
                ORDER BY verified_at DESC, draw_id, prize_tier LIMIT 100
                """, (row, index) -> new PublishedResult(
                row.getString("draw_id"), row.getString("event_id"),
                row.getString("ticket_id"), row.getString("prize_id"), row.getInt("prize_tier")));
    }

    public record PublishedResult(String drawId, String eventId, String ticketId, String prizeId, int prizeTier) {}
}
