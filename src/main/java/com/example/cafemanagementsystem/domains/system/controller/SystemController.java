package com.example.cafemanagementsystem.domains.system.controller;

import com.example.cafemanagementsystem.domains.audit.service.AuditService;
import com.example.cafemanagementsystem.domains.system.service.BackupService;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** 시스템 관리 API (매니저만 접근) */
@RestController
@RequestMapping("/api/staff/system")
@RequiredArgsConstructor
public class SystemController {

    public record BackupResponse(String file) {}

    private final BackupService backupService;
    private final AuditService auditService;

    /** SYS-04 수동 백업 실행 */
    @PostMapping("/backup")
    public BackupResponse backup(Authentication auth) {
        String file = backupService.backup().toString();
        auditService.record(auth.getName(), "BACKUP", "SYSTEM", null, file);
        return new BackupResponse(file);
    }
}