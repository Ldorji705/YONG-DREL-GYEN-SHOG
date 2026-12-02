package com.yongdrel.payment_service.adapter.out.persistence;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface PaymentRepository
        extends JpaRepository<PaymentEntity, UUID> {

    Optional<PaymentEntity> findFirstByOrderIdOrderByAttemptNumberDesc(UUID orderId);

    Optional<PaymentEntity> findFirstByOrderIdAndUserIdOrderByAttemptNumberDesc(UUID orderId, UUID userId);

    List<PaymentEntity> findAllByOrderIdAndUserIdOrderByAttemptNumberAsc(UUID orderId, UUID userId);

    @Query("SELECT COALESCE(MAX(p.attemptNumber), 0) FROM PaymentEntity p WHERE p.orderId = :orderId")
    int findMaxAttemptNumberByOrderId(@Param("orderId") UUID orderId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT p FROM PaymentEntity p WHERE p.id = :id")
    Optional<PaymentEntity> findByIdForProofUpdate(@Param("id") UUID id);

    Optional<PaymentEntity> findByProviderReference(
            String providerReference
    );

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT p FROM PaymentEntity p WHERE p.id = :id")
    Optional<PaymentEntity> findByIdForUpdate(@Param("id") UUID id);
}
