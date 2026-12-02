package com.yongdrel.ticket_inventory_service.adapter.out.persistence;

import com.yongdrel.ticket_inventory_service.domain.model.ReservationStatus;
import jakarta.persistence.*;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "ticket_reservations", uniqueConstraints = @UniqueConstraint(name = "uk_reservation_idempotency", columnNames = {"tenant_id", "idempotency_key"}))
public class ReservationEntity {
    @Id private UUID id;
    @Column(name="tenant_id", nullable=false) private UUID tenantId;
    @Column(name="event_id", nullable=false) private UUID eventId;
    @Column(nullable=false) private UUID userId;
    @Column(nullable=false) private int quantity;
    @Column(name = "unit_price", precision = 15, scale = 2, updatable = false)
    private BigDecimal unitPrice;
    @Column(precision=15,scale=2,updatable=false) private BigDecimal amount;
    @Column(length=3,updatable=false) private String currency;
    @Column(name="idempotency_key", nullable=false) private String idempotencyKey;
    @Enumerated(EnumType.STRING) @Column(nullable=false) private ReservationStatus status;
    @Column(nullable=false) private Instant expiresAt;
    @Column(nullable=false) private Instant createdAt;
    @Column private UUID paymentId;
    @Column(name="review_hold", nullable=false) private boolean reviewHold;
    protected ReservationEntity() {}
    public ReservationEntity(UUID tenantId, UUID eventId, UUID userId, int quantity, String key, Instant expiresAt) {
        this(tenantId, eventId, userId, quantity, key, expiresAt, null, null, null);
    }
    public ReservationEntity(UUID tenantId, UUID eventId, UUID userId, int quantity, String key, Instant expiresAt,
            BigDecimal unitPrice, BigDecimal amount, String currency) {
        this.unitPrice = unitPrice;
        this.amount = amount;
        this.currency = currency;
        id=UUID.randomUUID(); this.tenantId=tenantId; this.eventId=eventId; this.userId=userId; this.quantity=quantity;
        idempotencyKey=key; this.expiresAt=expiresAt; createdAt=Instant.now(); status=ReservationStatus.RESERVED;
    }
    public UUID getId(){return id;} public UUID getTenantId(){return tenantId;} public UUID getEventId(){return eventId;}
    public BigDecimal getUnitPrice(){return unitPrice;}
    public BigDecimal getAmount(){return amount;} public String getCurrency(){return currency;}
    public UUID getUserId(){return userId;} public int getQuantity(){return quantity;} public String getIdempotencyKey(){return idempotencyKey;}
    public ReservationStatus getStatus(){return status;} public Instant getExpiresAt(){return expiresAt;} public UUID getPaymentId(){return paymentId;}
    public void confirm(UUID payment){paymentId=payment; status=ReservationStatus.CONFIRMED;}
    public boolean isReviewHold(){return reviewHold;}
    /** Payment proof is under organizer review: the hold no longer expires until confirmed or released. */
    public void holdForReview(){reviewHold=true;}
    public void release(){status=ReservationStatus.RELEASED;} public void expire(){status=ReservationStatus.EXPIRED;}
}
