package com.example.cafemanagementsystem.domains.menu.payload;

import java.time.Instant;
import java.util.UUID;

public record CatalogChanged(Scope scope, UUID id, Instant occurredAt) {
    public enum Scope { MENU, CATEGORY }

    public static CatalogChanged menu(UUID id) {
        return new CatalogChanged(Scope.MENU, id, Instant.now());
    }

    public static CatalogChanged category(UUID id) {
        return new CatalogChanged(Scope.CATEGORY, id, Instant.now());
    }
}
