package com.yongdrel.lotterydraw.adapter.out.persistence;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.EntityGraph;
import java.util.Optional;
import java.util.List;
import java.util.UUID;

public interface DrawRepository extends JpaRepository<DrawEntity, UUID> {

    @EntityGraph(attributePaths = "winners")
    Optional<DrawEntity> findByEventId(UUID eventId);

    @Override
    @EntityGraph(attributePaths = "winners")
    Optional<DrawEntity> findById(UUID drawId);

    boolean existsByEventId(UUID eventId);

    @EntityGraph(attributePaths = "winners")
    List<DrawEntity> findAllByEventIdIn(List<UUID> eventIds);

    @EntityGraph(attributePaths = "winners")
    List<DrawEntity> findAllByExecutedBy(String organizerId);
}
