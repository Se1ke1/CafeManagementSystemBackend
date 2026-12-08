package com.example.cafemanagementsystem.domains.order.payload;

import com.example.cafemanagementsystem.domains.order.entity.KitchenStatus;
import com.example.cafemanagementsystem.domains.order.entity.Order;

import java.time.Instant;
import java.util.UUID;

public record OrderChanged(UUID orderId, String orderNo, KitchenStatus status, long version, Instant occurredAt) {
    /** Routing information stays on the server. Only the nested change is sent to browsers. */
    public record ForOwner(UUID ownerId, OrderChanged change) {
        public ForOwner(UUID ownerId, UUID orderId, KitchenStatus status, long version, Instant occurredAt) {
            this(ownerId, new OrderChanged(orderId, Order.displayNumber(orderId), status, version, occurredAt));
        }
    }
}
