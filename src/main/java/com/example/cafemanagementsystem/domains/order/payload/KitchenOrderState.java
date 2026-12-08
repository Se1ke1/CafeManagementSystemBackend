package com.example.cafemanagementsystem.domains.order.payload;

import com.example.cafemanagementsystem.domains.order.entity.KitchenStatus;

import java.time.Instant;
import java.util.UUID;

public record KitchenOrderState(UUID orderId, KitchenStatus status, long version, Instant updatedAt) {
    public record Advance(Long expectedVersion, KitchenStatus status) {}
    public record Cancel(Long expectedVersion, String reason) {}
}
