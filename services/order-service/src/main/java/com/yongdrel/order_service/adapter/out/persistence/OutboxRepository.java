package com.yongdrel.order_service.adapter.out.persistence;
import org.springframework.data.jpa.repository.JpaRepository; import java.util.*;
public interface OutboxRepository extends JpaRepository<OutboxEventEntity,UUID>{List<OutboxEventEntity> findTop100ByProcessedFalseOrderByCreatedAtAsc();}
