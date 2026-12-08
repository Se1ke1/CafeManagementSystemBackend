package com.example.cafemanagementsystem.domains.order.entity;

import com.example.cafemanagementsystem.domains.cart.payload.CartPayload.PricedLine;
import com.example.cafemanagementsystem.domains.order.payload.CheckoutPayload.*;
import com.example.cafemanagementsystem.domains.users.entity.User;
import jakarta.persistence.*;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import java.time.Instant;
import java.util.Date;
import java.util.List;
import java.util.UUID;

@Entity
@Table(name = "checkout_attempt", check = @CheckConstraint(name = "ck_checkout_owner",
        constraint = "(user_id is null) <> (kiosk_session_id is null)"), uniqueConstraints = {
        @UniqueConstraint(name = "uk_checkout_owner_key", columnNames = {"user_id", "request_key"}),
        @UniqueConstraint(name = "uk_checkout_kiosk_key", columnNames = {"kiosk_session_id", "request_key"}),
        @UniqueConstraint(name = "uk_checkout_paid_quote", columnNames = "paid_quote_id"),
        @UniqueConstraint(name = "uk_checkout_order", columnNames = "order_id"),
        @UniqueConstraint(name = "uk_checkout_receipt", columnNames = "receipt_id")
})
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class CheckoutAttempt {
    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    @JdbcTypeCode(SqlTypes.BINARY)
    @Column(length = 16)
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "user_id")
    private User owner;

    @JdbcTypeCode(SqlTypes.BINARY)
    @Column(name = "kiosk_session_id", length = 16, updatable = false)
    private UUID kioskSessionId;

    @JdbcTypeCode(SqlTypes.BINARY)
    @Column(name = "request_key", nullable = false, length = 16)
    private UUID requestKey;

    @Getter
    @Column(nullable = false, length = 64)
    private String digest;

    @OneToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "order_id")
    private Order order;

    // A declined attempt reserves its request key, while the quote remains available to retry.
    @JdbcTypeCode(SqlTypes.BINARY)
    @Column(name = "paid_quote_id", length = 16)
    private UUID paidQuoteId;

    @JdbcTypeCode(SqlTypes.BINARY)
    @Column(length = 16)
    private UUID receiptId;

    @Enumerated(EnumType.STRING)
    @JdbcTypeCode(SqlTypes.VARCHAR)
    @Column(length = 16)
    private OrderType orderType;

    @Enumerated(EnumType.STRING)
    @JdbcTypeCode(SqlTypes.VARCHAR)
    @Column(length = 16)
    private PaymentMethod paymentMethod;

    @Enumerated(EnumType.STRING)
    @JdbcTypeCode(SqlTypes.VARCHAR)
    @Column(length = 16)
    private PaymentProvider paymentProvider;

    @Enumerated(EnumType.STRING)
    @JdbcTypeCode(SqlTypes.VARCHAR)
    @Column(length = 16)
    private NotificationChannel notificationChannel;

    @Column(length = 16)
    private String phoneNumber;

    private Date paidAt;
    private Date refundedAt;

    public CheckoutAttempt(User owner, UUID kioskSessionId, UUID requestKey, String digest) {
        this.owner = owner;
        this.kioskSessionId = kioskSessionId;
        this.requestKey = requestKey;
        this.digest = digest;
    }

    public void approve(Order order, CreateOrder request) {
        this.order = order;
        paidQuoteId = request.quoteId();
        receiptId = UUID.randomUUID();
        orderType = request.orderType();
        paymentMethod = request.payment().method();
        paymentProvider = request.payment().provider();
        notificationChannel = request.notification().channel();
        phoneNumber = request.notification().phoneNumber();
        paidAt = order.getCreatedAt();
    }

    public UUID orderId() {
        return order == null ? null : order.getId();
    }

    public OrderDetail detail(boolean original) {
        Instant paid = paidAt.toInstant();
        Instant refunded = original || refundedAt == null ? null : refundedAt.toInstant();
        var payment = new PaymentView(id, new PaymentSelection(paymentMethod, paymentProvider),
                refunded == null ? "PAID" : "REFUNDED", order.getSellPrice(), paid, refunded);
        List<PricedLine> lines = order.getOrderItems().stream().map(OrderItem::snapshot).toList();
        long version = original ? 1 : order.getKitchenVersion();
        // The original order table may store whole seconds. Payment events retain milliseconds.
        Instant updated = version == 1 ? paid : order.getUpdatedAt().toInstant();
        if (refunded != null) updated = refunded;
        return new OrderDetail(order.getId(), Order.displayNumber(order.getId()), orderType, original ? KitchenStatus.RECEIVED : order.getKitchenStatus(),
                version, paid, updated,
                lines, order.getBasePrice(), order.getSellPrice(), payment, notificationChannel);
    }

    public OrderReceipt receipt() {
        return new OrderReceipt(receiptId, paidAt.toInstant(), detail(false));
    }
}
