package com.example.cafemanagementsystem.domains.order.entity;

import jakarta.persistence.*;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;
import java.util.UUID;

/**
 * 결제 기록 (CUS-14 ~ CUS-15).
 * 실제 카드사/PG 연동 대신 "승인 완료"로 기록하는 모의 결제입니다.
 */
@Entity
@Table(name = "payment")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class Payment {

    public enum Method {
        CASH, CARD, MOBILE
    }

    public enum Status {
        APPROVED, REFUNDED
    }

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @OneToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "order_id", unique = true)
    private CafeOrder order;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private Method method;

    private int amount;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private Status status;

    @Column(length = 20)
    private String approvalCode;   // 모의 승인번호

    private LocalDateTime approvedAt;

    public Payment(CafeOrder order, Method method, int amount) {
        this.order = order;
        this.method = method;
        this.amount = amount;
        this.status = Status.APPROVED;
        this.approvalCode = UUID.randomUUID().toString().substring(0, 8).toUpperCase();
        this.approvedAt = LocalDateTime.now();
    }

    /** CUS-18 / STF-07 취소 시 모의 환불 처리 */
    public void refund() {
        this.status = Status.REFUNDED;
    }
}