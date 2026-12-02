package com.yongdrel.ticket_inventory_service.adapter.out.persistence;

import com.yongdrel.ticket_inventory_service.domain.model.ReservationStatus;
import jakarta.persistence.LockModeType;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface ReservationRepository extends JpaRepository<ReservationEntity, UUID> {
    Optional<ReservationEntity> findByTenantIdAndIdempotencyKey(UUID tenantId, String key);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select r from ReservationEntity r where r.id = :id")
    Optional<ReservationEntity> findForUpdate(@Param("id") UUID id);

    @Query("""
            select r.id from ReservationEntity r
            where r.status = :status and r.reviewHold = false and r.expiresAt <= :deadline
            order by r.expiresAt, r.id
            """)
    List<UUID> findExpiryCandidates(@Param("status") ReservationStatus status,
            @Param("deadline") Instant deadline, Pageable page);

    List<ReservationEntity> findTop100ByStatusAndReviewHoldFalseAndExpiresAtLessThanEqualOrderByExpiresAtAsc(
            ReservationStatus status, Instant time);
}
