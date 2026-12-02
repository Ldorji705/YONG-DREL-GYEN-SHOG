package com.yongdrel.order_service.adapter.out.persistence;
import com.yongdrel.order_service.domain.model.OrderStatus;
import jakarta.persistence.*;
import java.time.Instant; import java.util.UUID;
@Entity @Table(name="orders",uniqueConstraints=@UniqueConstraint(name="uk_order_reservation",columnNames="reservation_id"))
public class OrderEntity {
 @Id private UUID id; @Column(nullable=false) private UUID userId; @Column(nullable=false) private UUID tenantId;
 @Column(nullable=false) private UUID eventId; @Column(nullable=false) private UUID reservationId;
 @Column(nullable=false) private int quantity; @Column(precision=15,scale=2) private java.math.BigDecimal amount; @Column(length=3) private String currency;
 @Enumerated(EnumType.STRING) @Column(nullable=false) private OrderStatus status;
 @Column(nullable=false) private Instant createdAt; @Column(nullable=false) private Instant updatedAt;
 @Column private String paymentProofReference;
 @Column(name="event_title", length=150) private String eventTitle;
 @Column(name="expires_at") private Instant expiresAt;
 @Column(name = "review_payment_id") private UUID reviewPaymentId;
 @Column(name = "review_proof_id") private UUID reviewProofId;
 protected OrderEntity(){}
 public OrderEntity(UUID userId,UUID tenantId,UUID eventId,UUID reservationId){this(userId,tenantId,eventId,reservationId,0,null,null);}
 public OrderEntity(UUID userId,UUID tenantId,UUID eventId,UUID reservationId,java.math.BigDecimal amount,String currency){this(userId,tenantId,eventId,reservationId,0,amount,currency);}
 public OrderEntity(UUID userId,UUID tenantId,UUID eventId,UUID reservationId,int quantity,java.math.BigDecimal amount,String currency){id=UUID.randomUUID();this.userId=userId;this.tenantId=tenantId;this.eventId=eventId;this.reservationId=reservationId;this.quantity=quantity;this.amount=amount;this.currency=currency;status=OrderStatus.AWAITING_PAYMENT;createdAt=Instant.now();updatedAt=createdAt;}
 public OrderEntity(UUID userId,UUID tenantId,UUID eventId,UUID reservationId,int quantity,java.math.BigDecimal amount,String currency,String eventTitle,Instant expiresAt){this(userId,tenantId,eventId,reservationId,quantity,amount,currency);this.eventTitle=eventTitle;this.expiresAt=expiresAt;}
 public UUID getId(){return id;} public UUID getUserId(){return userId;} public UUID getTenantId(){return tenantId;} public UUID getEventId(){return eventId;} public UUID getReservationId(){return reservationId;} public OrderStatus getStatus(){return status;} public String getPaymentProofReference(){return paymentProofReference;} public Instant getCreatedAt(){return createdAt;}
 public java.math.BigDecimal getAmount(){return amount;} public String getCurrency(){return currency;}
 public int getQuantity(){return quantity;}
 public String getEventTitle(){return eventTitle;} public Instant getExpiresAt(){return expiresAt;}
 public void submitProof(String reference){transition(OrderStatus.AWAITING_VERIFICATION);paymentProofReference=reference;}
 public UUID getReviewPaymentId(){return reviewPaymentId;}
 public UUID getReviewProofId(){return reviewProofId;}
 public void beginPaymentReview(UUID paymentId, UUID proofId) {
     transition(OrderStatus.AWAITING_VERIFICATION);
     reviewPaymentId = paymentId;
     reviewProofId = proofId;
 }
 public void confirm(){transition(OrderStatus.CONFIRMED);}
 public void fail(){if(status!=OrderStatus.CONFIRMED) transition(OrderStatus.FAILED);}
 private void transition(OrderStatus next){if(!valid(status,next)) throw new IllegalStateException("Invalid order transition: "+status+" -> "+next);status=next;updatedAt=Instant.now();}
 private static boolean valid(OrderStatus from,OrderStatus to){return from==OrderStatus.AWAITING_PAYMENT&&to==OrderStatus.AWAITING_VERIFICATION||from==OrderStatus.AWAITING_PAYMENT&&to==OrderStatus.FAILED||from==OrderStatus.AWAITING_VERIFICATION&&to==OrderStatus.CONFIRMED||from==OrderStatus.AWAITING_VERIFICATION&&to==OrderStatus.FAILED;}
}
