package com.example.cafemanagementsystem.domains.menu.payload;

import com.example.cafemanagementsystem.common.entity.BaseEntity;
import com.example.cafemanagementsystem.domains.menu.entity.MenuStatus;
import com.fasterxml.jackson.annotation.JsonCreator;
import tools.jackson.databind.JsonNode;

import java.net.URI;
import java.util.HashSet;
import java.util.List;
import java.util.UUID;

public record MenuWrite(UUID categoryId, String name, String description, String imageUrl, long basePrice,
                        long sellPrice, MenuStatus status, boolean isPopular, List<Group> optionGroups) {
    private static final long MAX_MONEY = 9_007_199_254_740_991L;

    @JsonCreator(mode = JsonCreator.Mode.DELEGATING)
    static MenuWrite read(JsonNode node) {
        fields(node, "categoryId", "name", "description", "imageUrl", "basePrice", "sellPrice", "status", "isPopular", "optionGroups");
        return new MenuWrite(id(node, "categoryId"), name(node), description(node), imageUrl(node),
                price(node, "basePrice", 0), price(node, "sellPrice", 0), MenuStatus.valueOf(node.path("status").asString()),
                bool(node, "isPopular"), array(node, "optionGroups").stream().map(Group::read).toList());
    }

    public record Group(UUID id, String name, String description, String imageUrl,
                        boolean required, boolean multiple, List<Item> items) {
        static Group read(JsonNode node) {
            fields(node, "id", "name", "description", "imageUrl", "required", "multiple", "items");
            var choices = array(node, "items").stream().map(Item::read).toList();
            if (choices.isEmpty()) throw invalid();
            return new Group(node.has("id") ? MenuWrite.id(node, "id") : null, MenuWrite.name(node),
                    MenuWrite.description(node), MenuWrite.imageUrl(node), bool(node, "required"), bool(node, "multiple"), choices);
        }
    }

    public record Item(UUID id, String name, String description, String imageUrl, long basePrice, long sellPrice) {
        static Item read(JsonNode node) {
            fields(node, "id", "name", "description", "imageUrl", "basePrice", "sellPrice");
            return new Item(node.has("id") ? MenuWrite.id(node, "id") : null, MenuWrite.name(node),
                    MenuWrite.description(node), MenuWrite.imageUrl(node), price(node, "basePrice", -MAX_MONEY),
                    price(node, "sellPrice", -MAX_MONEY));
        }
    }

    public record StatusUpdate(MenuStatus status) {
        @JsonCreator(mode = JsonCreator.Mode.DELEGATING)
        static StatusUpdate read(JsonNode node) {
            fields(node, "status");
            return new StatusUpdate(MenuStatus.valueOf(node.path("status").asString()));
        }
    }

    public record Reorder(UUID categoryId, List<UUID> menuIds) {
        @JsonCreator(mode = JsonCreator.Mode.DELEGATING)
        static Reorder read(JsonNode node) {
            fields(node, "categoryId", "menuIds");
            var ids = array(node, "menuIds").stream()
                    .map(value -> BaseEntity.parseId(value.asString()).orElseThrow(MenuWrite::invalid)).toList();
            if (new HashSet<>(ids).size() != ids.size()) throw invalid();
            return new Reorder(id(node, "categoryId"), ids);
        }
    }

    private static void fields(JsonNode node, String... allowed) {
        if (!node.isObject() || !List.of(allowed).containsAll(node.propertyNames())) throw invalid();
    }
    private static UUID id(JsonNode node, String key) {
        return BaseEntity.parseId(node.path(key).asString()).orElseThrow(MenuWrite::invalid);
    }
    private static java.util.Collection<JsonNode> array(JsonNode node, String key) {
        if (!node.path(key).isArray()) throw invalid();
        return node.path(key).values();
    }
    private static String text(JsonNode node, String key, int length) {
        JsonNode value = node.path(key);
        if (!value.isString()) throw invalid();
        String text = value.asString();
        if (text.codePointCount(0, text.length()) > length) throw invalid();
        return text;
    }
    private static String name(JsonNode node) {
        String value = text(node, "name", 100);
        if (value.isBlank()) throw invalid();
        return value;
    }
    private static String description(JsonNode node) {
        return node.path("description").isNull() ? null : text(node, "description", 255);
    }
    private static String imageUrl(JsonNode node) {
        if (node.path("imageUrl").isNull()) return null;
        String value = text(node, "imageUrl", 255);
        URI uri = URI.create(value);
        if (uri.getHost() == null || !("https".equalsIgnoreCase(uri.getScheme()) || "http".equalsIgnoreCase(uri.getScheme()))) throw invalid();
        return value;
    }
    private static boolean bool(JsonNode node, String key) {
        if (!node.path(key).isBoolean()) throw invalid();
        return node.path(key).asBoolean();
    }
    private static long price(JsonNode node, String key, long minimum) {
        var value = node.path(key);
        if (!value.isIntegralNumber() || !value.canConvertToLong()) throw invalid();
        long amount = value.asLong();
        if (amount < minimum || amount > MAX_MONEY) throw invalid();
        return amount;
    }
    private static IllegalArgumentException invalid() {
        return new IllegalArgumentException("Invalid menu");
    }
}
