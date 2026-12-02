package com.yongdrel.winner.adapter.in.web;

import com.yongdrel.winner.application.service.DrawResultsService;
import com.yongdrel.winner.application.service.DrawResultsService.Result;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/internal/winners/draw-results")
public class DrawResultsController {
    private final DrawResultsService service;
    private final byte[] key;

    public DrawResultsController(DrawResultsService service, @Value("${app.internal.draw-winner-api-key}") String key) {
        this.service = service;
        this.key = key.isBlank() ? null : key.getBytes(StandardCharsets.UTF_8);
    }

    @PostMapping
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void record(@Valid @RequestBody DrawResults request,
            @RequestHeader(value = "X-Internal-API-Key", required = false) String provided) {
        if (key == null || provided == null || !MessageDigest.isEqual(key, provided.getBytes(StandardCharsets.UTF_8))) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Invalid draw result credentials");
        }
        service.record(request.drawId(), request.eventId(), request.revealAt(), request.winners());
    }

    /** {@code revealAt}: when the winners become public; omitted means immediately. */
    public record DrawResults(@NotNull UUID drawId, @NotNull UUID eventId, java.time.Instant revealAt,
            @NotEmpty List<@NotNull @Valid Result> winners) {}
}
