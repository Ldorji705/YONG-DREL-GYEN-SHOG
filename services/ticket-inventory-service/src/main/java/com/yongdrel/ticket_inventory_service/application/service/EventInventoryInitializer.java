package com.yongdrel.ticket_inventory_service.application.service;

import com.yongdrel.ticket_inventory_service.adapter.out.persistence.InventoryEntity;
import com.yongdrel.ticket_inventory_service.adapter.out.persistence.InventoryRepository;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.UUID;

@Service
public class EventInventoryInitializer {

    private final InventoryRepository inventoryRepository;

    public EventInventoryInitializer(
            InventoryRepository inventoryRepository
    ) {
        this.inventoryRepository = inventoryRepository;
    }

    @Transactional
    public void initialize(
            UUID eventId,
            UUID tenantId,
            int capacity
    ) {
        if (eventId == null || tenantId == null) {
            throw new IllegalArgumentException(
                    "Event ID and tenant ID are required"
            );
        }

        if (capacity < 1) {
            throw new IllegalArgumentException(
                    "Event capacity must be greater than zero"
            );
        }

        // Duplicate messages must not overwrite existing inventory.
        if (inventoryRepository.existsById(eventId)) {
            return;
        }

        InventoryEntity inventory = new InventoryEntity(
                eventId,
                tenantId,
                capacity
        );

        inventoryRepository.saveAndFlush(inventory);
    }
}
