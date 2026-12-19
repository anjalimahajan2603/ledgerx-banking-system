package com.vaultcore.banking.service;

import com.vaultcore.banking.domain.AuditLog;
import com.vaultcore.banking.dto.AuditLogResponse;
import com.vaultcore.banking.repository.AuditLogRepository;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

@Service
public class AuditService {

    private final AuditLogRepository auditLogRepository;

    public AuditService(AuditLogRepository auditLogRepository) {
        this.auditLogRepository = auditLogRepository;
    }

    public void record(String actorEmail, String action, String entityType, String entityId, String details) {
        auditLogRepository.save(new AuditLog(actorEmail, action, entityType, entityId, details));
    }

    @Transactional(readOnly = true)
    public List<AuditLogResponse> recent(int limit) {
        int safeLimit = Math.min(Math.max(limit, 1), 500);
        return auditLogRepository.findAllByOrderByCreatedAtDesc(PageRequest.of(0, safeLimit))
                .stream()
                .map(AuditLogResponse::from)
                .toList();
    }
}
