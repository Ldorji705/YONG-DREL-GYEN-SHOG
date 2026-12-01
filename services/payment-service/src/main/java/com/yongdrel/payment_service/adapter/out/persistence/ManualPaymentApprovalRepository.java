package com.yongdrel.payment_service.adapter.out.persistence;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.UUID;

public interface ManualPaymentApprovalRepository extends JpaRepository<ManualPaymentApproval, UUID> {}
