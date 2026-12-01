package com.yongdrel.winner.adapter.out.persistence;

import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface WinnerRepository extends JpaRepository<WinnerEntity, UUID> {

    List<WinnerEntity> findByEventId(UUID eventId);

    List<WinnerEntity> findByUserId(String userId);

    boolean existsByDrawIdAndTicketId(String drawId, String ticketId);
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select w from WinnerEntity w where w.drawId = :draw and w.ticketId = :ticket")
    Optional<WinnerEntity> findForDrawResult(@Param("draw") String drawId, @Param("ticket") String ticketId);
}
