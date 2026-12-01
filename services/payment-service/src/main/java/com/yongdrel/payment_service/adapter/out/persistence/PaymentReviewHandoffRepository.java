package com.yongdrel.payment_service.adapter.out.persistence;

import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

public interface PaymentReviewHandoffRepository extends JpaRepository<PaymentReviewHandoff, UUID> {
    @Query(value = """
            SELECT * FROM payment_review_handoff
            WHERE status IN ('PENDING', 'LEASED') AND due_at <= :now
            ORDER BY due_at, payment_id LIMIT 1 FOR UPDATE SKIP LOCKED
            """, nativeQuery = true)
    Optional<PaymentReviewHandoff> findClaimable(@Param("now") Instant now);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select h from PaymentReviewHandoff h where h.paymentId = :id")
    Optional<PaymentReviewHandoff> findForUpdate(@Param("id") UUID paymentId);
}
