package com.yongdrel.ticket_inventory_service.adapter.out.persistence;

import jakarta.persistence.*;
import java.util.UUID;

@Entity
@Table(name = "ticket_inventory")
public class InventoryEntity {
    @Id private UUID eventId;
    @Column(nullable = false) private UUID tenantId;
    @Column(nullable = false) private int capacity;
    @Column(nullable = false) private int reserved;
    @Version private long version;
    protected InventoryEntity() {}
    public InventoryEntity(UUID eventId, UUID tenantId, int capacity) {
        this.eventId = eventId; this.tenantId = tenantId; this.capacity = capacity;
    }
    public UUID getEventId() { return eventId; }
    public UUID getTenantId() { return tenantId; }
    public int getCapacity() { return capacity; }
    public int getReserved() { return reserved; }
    public void reserve(int quantity) { reserved += quantity; }
    public void release(int quantity) { reserved -= quantity; }
}
