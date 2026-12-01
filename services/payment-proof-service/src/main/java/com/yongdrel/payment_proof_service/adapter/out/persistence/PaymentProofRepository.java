package com.yongdrel.payment_proof_service.adapter.out.persistence;

import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Optional;
import java.util.UUID;

public interface PaymentProofRepository extends JpaRepository<PaymentProofEntity, UUID> {
    Optional<PaymentProofEntity> findByTenantIdAndUserIdAndIdempotencyKey(UUID tenant, UUID user, String key);

    Optional<PaymentProofEntity> findByOrderIdAndTenantIdAndIdempotencyKey(UUID order, UUID tenant, String key);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select p from PaymentProofEntity p where p.id = :id")
    Optional<PaymentProofEntity> findForUpdate(@Param("id") UUID id);
}
