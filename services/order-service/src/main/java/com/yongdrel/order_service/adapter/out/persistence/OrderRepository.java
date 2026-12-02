package com.yongdrel.order_service.adapter.out.persistence;
import com.yongdrel.order_service.domain.model.OrderStatus;
import jakarta.persistence.LockModeType;
import org.springframework.data.repository.query.Param;
import org.springframework.data.jpa.repository.*;
import java.util.*;
public interface OrderRepository extends JpaRepository<OrderEntity,UUID>{
 Optional<OrderEntity> findByReservationId(UUID reservationId);
 List<OrderEntity> findByUserId(UUID userId);

 @Lock(LockModeType.PESSIMISTIC_WRITE)
 @Query("select o from OrderEntity o where o.id = :id")
 Optional<OrderEntity> findForUpdate(@Param("id") UUID id);
 List<OrderEntity> findByTenantId(UUID tenantId);
 @Query("select coalesce(sum(o.quantity), 0) from OrderEntity o where o.tenantId = :tenantId and o.status = :status")
 Long sumQuantityByTenantIdAndStatus(@Param("tenantId") UUID tenantId, @Param("status") OrderStatus status);
 long countByTenantIdAndStatus(UUID tenantId, OrderStatus status);
 List<OrderEntity> findByStatusIn(Collection<OrderStatus> statuses);
 List<OrderEntity> findTop100ByStatusInAndCreatedAtBeforeOrderByCreatedAtAsc(Collection<OrderStatus> statuses,java.time.Instant before);
}
