package com.example.cafemanagementsystem.domains.order.payload;

import com.example.cafemanagementsystem.domains.order.entity.KitchenStatus;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

public record KitchenBoard(List<KitchenTicket> items, String nextCursor) {
    public sealed interface Detail permits KitchenTicket, CheckoutPayload.OrderDetail {}

    public record KitchenTicket(UUID id, KitchenStatus status, long version, Instant createdAt,
                                long totalSellAmount, List<KitchenItem> items) implements Detail {}

    public record KitchenItem(String menuName, int quantity, String optionSummary) {}
}
