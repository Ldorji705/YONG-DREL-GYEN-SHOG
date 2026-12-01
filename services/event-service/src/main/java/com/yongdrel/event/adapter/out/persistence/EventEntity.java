package com.yongdrel.event.adapter.out.persistence;

import com.yongdrel.event.domain.model.EventStatus;
import jakarta.persistence.*;
import java.time.LocalDateTime;
import java.util.UUID;

import java.math.BigDecimal;

@Entity
@Table(name = "lottery_events")
public class EventEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    public UUID id;

    @Column(nullable = false, length = 150)
    public String title;

    @Column(length = 1000)
    public String description;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    public EventStatus status = EventStatus.DRAFT;

    @Column(nullable = false)
    public LocalDateTime startDate;

    @Column(nullable = false)
    public LocalDateTime endDate;

    @Column(nullable = false, updatable = false)
    public String createdBy;

    @Column
    public UUID tenantId;

    @Column(nullable = false, updatable = false)
    public LocalDateTime createdAt;

    @Column(nullable = false)
    public LocalDateTime updatedAt;

    @Column(nullable = false)
    public int maxTickets = 0;

    @Column(precision = 15, scale = 2)
    public BigDecimal ticketPrice;

    @Column(length = 3)
    public String currency;

    @Column(nullable = false)
    public int reservedTickets = 0;

    @PrePersist
    void onCreate() {
        createdAt = LocalDateTime.now();
        updatedAt = createdAt;
    }

    @PreUpdate
    void onUpdate() {
        updatedAt = LocalDateTime.now();
    }

    public UUID getTenantId() {
        return tenantId;
    }
}
