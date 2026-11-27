package com.example.cafemanagementsystem.domains.audit.service;

import com.example.cafemanagementsystem.domains.audit.entity.AuditLog;
import com.example.cafemanagementsystem.domains.audit.repository.AuditLogRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.util.List;

@Service
@RequiredArgsConstructor
public class AuditService {

    private final AuditLogRepository auditLogRepository;

    public void record(String actor, String action, String targetType, String targetId, String detail) {
        auditLogRepository.save(new AuditLog(actor, action, targetType, targetId, detail));
    }

    public List<AuditLog> recent() {
        return auditLogRepository.findTop100ByOrderByIdDesc();
    }
}