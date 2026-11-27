package com.example.cafemanagementsystem.domains.audit.entity;

import jakarta.persistence.*;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;

/** SYS-05 감사 로그: 누가 언제 무엇을 했는지 기록합니다. */
@Entity
@Table(name = "audit_log")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class AuditLog {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(length = 50)
    private String actor;        // 직원 아이디, 또는 CUSTOMER / SYSTEM

    @Column(length = 50)
    private String action;       // 예: LOGIN, ORDER_STATUS, MENU_UPDATE

    @Column(length = 50)
    private String targetType;   // 예: USER, ORDER, MENU

    @Column(length = 100)
    private String targetId;

    @Column(length = 500)
    private String detail;

    private LocalDateTime createdAt;

    public AuditLog(String actor, String action, String targetType, String targetId, String detail) {
        this.actor = actor;
        this.action = action;
        this.targetType = targetType;
        this.targetId = targetId;
        this.detail = detail;
        this.createdAt = LocalDateTime.now();
    }
}