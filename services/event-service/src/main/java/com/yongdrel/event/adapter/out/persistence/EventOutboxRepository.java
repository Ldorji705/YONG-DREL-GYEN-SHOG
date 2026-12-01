package com.yongdrel.event.adapter.out.persistence;

import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;
import java.util.UUID;

public interface EventOutboxRepository
        extends JpaRepository<EventOutboxEntity, UUID> {

    List<EventOutboxEntity>
        findTop20ByPublishedFalseOrderByCreatedAtAsc();
}
