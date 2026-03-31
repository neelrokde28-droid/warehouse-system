package com.enterprise.wms.repository;

import com.enterprise.wms.domain.entity.Alert;
import org.springframework.data.jpa.repository.JpaRepository;

public interface AlertRepository extends JpaRepository<Alert, Long> {
}
