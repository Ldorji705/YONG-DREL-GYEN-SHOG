package com.yongdrel.order_service.adapter.out.persistence;
import jakarta.persistence.*; import java.time.Instant; import java.util.UUID;
@Entity @Table(name="order_outbox")
public class OutboxEventEntity {
 @Id private UUID id; @Column(nullable=false) private UUID orderId; @Column(nullable=false) private String eventType; @Column(name="payload", columnDefinition="LONGTEXT", nullable=false) private String payload; @Column(nullable=false) private Instant createdAt; @Column(nullable=false) private boolean processed;
 protected OutboxEventEntity(){}
 public OutboxEventEntity(UUID orderId,String eventType,String payload){id=UUID.randomUUID();this.orderId=orderId;this.eventType=eventType;this.payload=payload;createdAt=Instant.now();}
 public UUID getId(){return id;} public String getEventType(){return eventType;} public String getPayload(){return payload;} public boolean isProcessed(){return processed;} public void markProcessed(){processed=true;}
}
