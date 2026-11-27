package com.example.cafemanagementsystem.domains.order.entity;

import jakarta.persistence.*;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

/** 주문 (CUS-13 ~ CUS-19, STF-04 ~ STF-07). 테이블 이름은 orders입니다. */
@Entity
@Table(name = "orders")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class CafeOrder {

    public enum OrderStatus {
        RECEIVED,    // 접수
        PREPARING,   // 제조 중
        READY,       // 제조 완료
        COMPLETED,   // 수령 완료
        CANCELLED    // 취소
    }

    public enum OrderType {
        DINE_IN,     // 매장
        TAKE_OUT     // 포장
    }

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, unique = true, length = 20)
    private String orderNo;      // CUS-17 주문번호 (예: 20261124-0001)

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private OrderType orderType;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private OrderStatus status;

    private int totalAmount;

    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;

    @OneToMany(mappedBy = "order", cascade = CascadeType.ALL, orphanRemoval = true)
    private List<CafeOrderItem> items = new ArrayList<>();

    @OneToOne(mappedBy = "order", cascade = CascadeType.ALL, orphanRemoval = true)
    private Payment payment;

    public CafeOrder(String orderNo, OrderType orderType, int totalAmount) {
        this.orderNo = orderNo;
        this.orderType = orderType;
        this.totalAmount = totalAmount;
        this.status = OrderStatus.RECEIVED;
        this.createdAt = LocalDateTime.now();
        this.updatedAt = this.createdAt;
    }

    public void addItem(CafeOrderItem item) {
        items.add(item);
    }

    public void attachPayment(Payment payment) {
        this.payment = payment;
    }

    public void changeStatus(OrderStatus next) {
        this.status = next;
        this.updatedAt = LocalDateTime.now();
    }
}