package com.example.cafemanagementsystem.domains.audit.controller;

import com.example.cafemanagementsystem.domains.audit.entity.AuditLog;
import com.example.cafemanagementsystem.domains.audit.service.AuditService;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/** 감사 로그 조회 (매니저만 접근 가능, SecurityConfig에서 제한) */
@RestController
@RequestMapping("/api/staff/audit-logs")
@RequiredArgsConstructor
public class AuditController {

    private final AuditService auditService;

    @GetMapping
    public List<AuditLog> recent() {
        return auditService.recent();
    }
}