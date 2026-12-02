package com.yongdrel.notification.adapter.in.messaging.event;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

/** Published by the lottery draw service when an organizer first schedules a draw. */
public record DrawScheduledEvent(UUID drawId, UUID eventId, Instant scheduledAt, List<UUID> recipientIds) {}
