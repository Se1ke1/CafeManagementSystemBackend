package com.example.cafemanagementsystem.domains.cart.payload;

import com.example.cafemanagementsystem.common.entity.BaseEntity;
import com.fasterxml.jackson.annotation.JsonCreator;
import com.fasterxml.jackson.annotation.JsonInclude;
import tools.jackson.databind.JsonNode;

import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.UUID;

public final class CartPayload {
    private CartPayload() {}

    public record CartItemInput(UUID menuId, Integer quantity, List<UUID> optionItemIds) {
        @JsonCreator(mode = JsonCreator.Mode.DELEGATING)
        static CartItemInput read(JsonNode node) {
            fields(node, "menuId", "quantity", "optionItemIds");
            JsonNode quantity = node.path("quantity");
            if (!quantity.isIntegralNumber() || !quantity.canConvertToInt()) throw invalidInput();
            return new CartItemInput(id(node.path("menuId")), quantity.intValue(),
                    array(node, "optionItemIds").stream().map(CartPayload::id).toList());
        }
    }

    public record CartReplace(Long expectedVersion, List<CartItemInput> items) {
        @JsonCreator(mode = JsonCreator.Mode.DELEGATING)
        static CartReplace read(JsonNode node) {
            fields(node, "expectedVersion", "items");
            return new CartReplace(version(node.path("expectedVersion")), CartPayload.items(node));
        }
    }

    public record QuoteRequest(List<CartItemInput> items, Long cartVersion) {
        @JsonCreator(mode = JsonCreator.Mode.DELEGATING)
        static QuoteRequest read(JsonNode node) {
            fields(node, "items", "cartVersion");
            return new QuoteRequest(CartPayload.items(node), node.has("cartVersion") ? version(node.path("cartVersion")) : null);
        }
    }

    // Checkout input follows the JSON schema exactly, including integer types and allowed properties.
    private static void fields(JsonNode node, String... allowed) {
        if (!node.isObject() || !List.of(allowed).containsAll(node.propertyNames())) throw invalidInput();
    }

    private static List<CartItemInput> items(JsonNode node) {
        return array(node, "items").stream().map(CartItemInput::read).toList();
    }

    private static Collection<JsonNode> array(JsonNode node, String field) {
        JsonNode value = node.path(field);
        if (!value.isArray()) throw invalidInput();
        return value.values();
    }

    private static UUID id(JsonNode value) {
        if (!value.isString()) throw invalidInput();
        return BaseEntity.parseId(value.asString()).orElseThrow(CartPayload::invalidInput);
    }

    private static long version(JsonNode node) {
        if (!node.isIntegralNumber() || !node.canConvertToLong()) throw invalidInput();
        return node.longValue();
    }

    private static IllegalArgumentException invalidInput() {
        return new IllegalArgumentException("Invalid cart request");
    }

    public enum Availability { AVAILABLE, SOLD_OUT, UNAVAILABLE, OPTIONS_CHANGED }

    public record OptionPriceSnapshot(UUID groupId, String groupName, UUID optionItemId,
                                      String optionItemName, long basePrice, long sellPrice) {}

    public record PricedLine(UUID menuId, String menuName, int quantity, long basePrice, long sellPrice,
                             List<OptionPriceSnapshot> selectedOptions, long unitBaseAmount, long unitSellAmount,
                             long lineBaseAmount, long lineSellAmount) {}

    public record CartLine(CartItemInput selection, Availability availability, PricedLine pricing,
                           @JsonInclude(JsonInclude.Include.NON_NULL) String lastSelectionLabel) {}

    public record CartView(long version, List<CartLine> items, Long totalBaseAmount, Long totalSellAmount) {}

    public record PriceQuote(UUID quoteId, Instant expiresAt, List<PricedLine> items,
                             long totalBaseAmount, long totalSellAmount) {}
}
