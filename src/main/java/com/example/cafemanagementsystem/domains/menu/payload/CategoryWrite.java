package com.example.cafemanagementsystem.domains.menu.payload;

import com.example.cafemanagementsystem.common.entity.BaseEntity;
import com.fasterxml.jackson.annotation.JsonCreator;
import tools.jackson.databind.JsonNode;

import java.util.UUID;

public record CategoryWrite(String categoryName, UUID parentId) {
    public CategoryWrite {
        if (categoryName == null || categoryName.isBlank() || categoryName.codePointCount(0, categoryName.length()) > 100) {
            throw new IllegalArgumentException("Invalid category name");
        }
        categoryName = categoryName.strip();
    }

    @JsonCreator(mode = JsonCreator.Mode.DELEGATING)
    static CategoryWrite read(JsonNode node) {
        if (!node.isObject() || node.size() != 2 || !node.path("categoryName").isString() || !node.has("parentId")) {
            throw new IllegalArgumentException("Expected categoryName and parentId");
        }
        JsonNode parent = node.path("parentId");
        if (!parent.isNull() && !parent.isString()) throw new IllegalArgumentException("Invalid parentId");
        UUID parentId = parent.isNull() ? null : BaseEntity.parseId(parent.asString())
                .orElseThrow(() -> new IllegalArgumentException("Invalid parentId"));
        return new CategoryWrite(node.path("categoryName").asString(), parentId);
    }
}
