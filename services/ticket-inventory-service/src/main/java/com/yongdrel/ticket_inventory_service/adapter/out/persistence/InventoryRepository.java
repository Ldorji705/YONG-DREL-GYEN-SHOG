package com.yongdrel.ticket_inventory_service.adapter.out.persistence;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.*;
import org.springframework.data.repository.query.Param;
import java.util.*;
public interface InventoryRepository extends JpaRepository<InventoryEntity, UUID> {
    @Lock(LockModeType.PESSIMISTIC_WRITE) @Query("select i from InventoryEntity i where i.eventId=:id")
    Optional<InventoryEntity> findForUpdate(@Param("id") UUID id);
}
