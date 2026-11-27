package com.example.cafemanagementsystem.domains.audit.repository;

import com.example.cafemanagementsystem.domains.audit.entity.AuditLog;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface AuditLogRepository extends JpaRepository<AuditLog, Long> {

    List<AuditLog> findTop100ByOrderByIdDesc();
}