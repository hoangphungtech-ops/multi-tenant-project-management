package com.project.backendapi.task;

import org.springframework.data.jpa.repository.JpaRepository;
import java.util.*;

public interface TaskRepository extends JpaRepository<Task, UUID> {
    List<Task> findAllByTenantIdAndProjectIdOrderByCreatedAtAsc(UUID tenantId, UUID projectId);
    Optional<Task> findByIdAndTenantId(UUID id, UUID tenantId);
}
