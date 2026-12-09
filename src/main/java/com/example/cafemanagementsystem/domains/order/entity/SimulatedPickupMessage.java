package com.example.cafemanagementsystem.domains.order.entity;

import com.example.cafemanagementsystem.domains.order.payload.CheckoutPayload.NotificationChannel;
import com.example.cafemanagementsystem.domains.order.payload.CheckoutPayload.NotificationChoice;
import jakarta.persistence.CheckConstraint;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import java.time.Instant;
import java.util.Date;
import java.util.UUID;

@Entity
@Table(name = "simulated_pickup_message", check = @CheckConstraint(
        name = "ck_pickup_message_channel", constraint = "channel in ('SMS', 'KAKAO_ALIMTALK')"))
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class SimulatedPickupMessage {
    @Id
    @JdbcTypeCode(SqlTypes.BINARY)
    @Column(name = "order_id", length = 16)
    private UUID orderId;

    @Enumerated(EnumType.STRING)
    @JdbcTypeCode(SqlTypes.VARCHAR)
    @Column(nullable = false, length = 16)
    private NotificationChannel channel;

    @Column(name = "phone_number", nullable = false, length = 16)
    private String phoneNumber;

    @Column(nullable = false, length = 160)
    private String message;

    @Column(name = "accepted_at", nullable = false)
    private Date acceptedAt;

    public SimulatedPickupMessage(UUID orderId, NotificationChoice recipient, Instant acceptedAt) {
        this.orderId = orderId;
        this.channel = recipient.channel();
        this.phoneNumber = recipient.phoneNumber();
        this.message = "주문번호 " + Order.displayNumber(orderId) + "의 메뉴가 준비되었습니다.";
        this.acceptedAt = Date.from(acceptedAt);
    }
}
