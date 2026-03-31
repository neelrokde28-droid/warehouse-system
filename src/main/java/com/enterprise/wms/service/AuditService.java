package com.enterprise.wms.service;

import com.enterprise.wms.domain.entity.AuditLog;
import com.enterprise.wms.repository.AuditLogRepository;
import org.springframework.stereotype.Service;

import java.util.List;

@Service
public class AuditService {
    private final AuditLogRepository auditLogRepository;

    public AuditService(AuditLogRepository auditLogRepository) {
        this.auditLogRepository = auditLogRepository;
    }

    public List<AuditLog> allLogs() {
        return auditLogRepository.findAll();
    }
}
