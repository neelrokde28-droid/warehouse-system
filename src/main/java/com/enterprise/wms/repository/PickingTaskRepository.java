package com.enterprise.wms.repository;

import com.enterprise.wms.domain.entity.PickingTask;
import org.springframework.data.jpa.repository.JpaRepository;

public interface PickingTaskRepository extends JpaRepository<PickingTask, Long> {
}
